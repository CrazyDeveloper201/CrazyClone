"""Fix: the engine returned null for Crazy Clone's own app info when virtual user 0 did not exist,
which crashed ActivityThread.handleBindApplication."""
import os
import re
import sys

path = sys.argv[1] + "/Bcore/src/main/java/top/niunaijun/blackbox/fake/service/IPackageManagerProxy.java"
source = open(path, encoding="utf-8").read()
start = source.index("class GetApplicationInfo extends MethodHook")
line = "String packageName = (String) args[0];"
at = source.index(line, start) + len(line)
fix = """
            if (BlackBoxCore.getHostPkg().equals(packageName)) {
                return method.invoke(who, args);
            }"""
open(path, "w", encoding="utf-8").write(source[:at] + fix + source[at:])

# Fallback: if the engine cannot find a provider of the running cloned app (seen with Instagram and
# androidx.startup.InitializationProvider), read it from the copy installed on the phone.
source = open(path, encoding="utf-8").read()
start = source.index("class GetProviderInfo extends MethodHook")
marker = "if (AppSystemEnv.isOpenPackage(componentName)) {"
at = source.index(marker, start)
fallback = """if (componentName.getPackageName().equals(BlackBoxCore.getAppPackageName())) {
                try {
                    ProviderInfo real = (ProviderInfo) method.invoke(who, args);
                    if (real != null) {
                        android.content.pm.ApplicationInfo cloned = BlackBoxCore.getBPackageManager()
                                .getApplicationInfo(real.packageName, 0, BlackBoxCore.getUserId());
                        if (cloned != null) real.applicationInfo = cloned;
                        return real;
                    }
                } catch (Exception e) {
                    android.util.Log.w("CrazyClone", "Provider fallback failed: " + componentName, e);
                }
            }
            """
open(path, "w", encoding="utf-8").write(source[:at] + fallback + source[at:])

# Android 13+: LocaleManager rejects a cloned app's package name (READ_APP_SPECIFIC_LOCALES).
# Ask with the host package instead, and never let a clone change the host app's language.
base = sys.argv[1] + "/Bcore/src/main/java/top/niunaijun/blackbox/fake/"
proxy = """package top.niunaijun.blackbox.fake.service;

import android.os.IBinder;

import java.lang.reflect.Method;

import black.android.os.BRServiceManager;
import top.niunaijun.blackbox.fake.hook.BinderInvocationStub;
import top.niunaijun.blackbox.utils.MethodParameterUtils;

public class ILocaleManagerProxy extends BinderInvocationStub {
    public ILocaleManagerProxy() {
        super(BRServiceManager.get().getService("locale"));
    }

    @Override
    protected Object getWho() {
        try {
            IBinder service = BRServiceManager.get().getService("locale");
            return Class.forName("android.app.ILocaleManager$Stub")
                    .getMethod("asInterface", IBinder.class).invoke(null, service);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot reach the locale service", e);
        }
    }

    @Override
    protected void inject(Object baseInvocation, Object proxyInvocation) {
        replaceSystemService("locale");
    }

    @Override
    public boolean isBadEnv() {
        return false;
    }

    @Override
    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if ("setApplicationLocales".equals(method.getName())) {
            return null;
        }
        MethodParameterUtils.replaceFirstAppPkg(args);
        return super.invoke(proxy, method, args);
    }
}
"""
open(base + "service/ILocaleManagerProxy.java", "w", encoding="utf-8").write(proxy)
hooks = base + "hook/HookManager.java"
source = open(hooks, encoding="utf-8").read()
line = "addInjector(new IPackageManagerProxy());"
assert line in source
source = source.replace(line, line + """
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                addInjector(new top.niunaijun.blackbox.fake.service.ILocaleManagerProxy());
            }""", 1)
open(hooks, "w", encoding="utf-8").write(source)

# A clone's background service can start when the engine has no info for its package.
# Retry briefly, then skip that service instead of crashing the process.
path = sys.argv[1] + "/Bcore/src/main/java/top/niunaijun/blackbox/app/BActivityThread.java"
source = open(path, encoding="utf-8").read()
old = "        ApplicationInfo applicationInfo = packageInfo.applicationInfo;\n        if (packageInfo.providers == null) {"
assert source.count(old) == 1
source = source.replace(old, """        for (int i = 0; packageInfo == null && i < 3; i++) {
            android.os.SystemClock.sleep(200);
            packageInfo = BlackBoxCore.getBPackageManager().getPackageInfo(packageName, PackageManager.GET_PROVIDERS, BActivityThread.getUserId());
        }
        if (packageInfo == null || packageInfo.applicationInfo == null) {
            android.util.Log.w("CrazyClone", "No package info for " + packageName + " user " + BActivityThread.getUserId());
            return;
        }
""" + old)
old = "bindApplication(serviceInfo.packageName, serviceInfo.processName);\n        }\n"
assert source.count(old) == 2
source = source.replace(old, old + "        if (mBoundApplication == null) return null;\n")
open(path, "w", encoding="utf-8").write(source)

# The engine answers every Play Store lookup with an unsigned fake, so apps such as
# WhatsApp reject Google Play services. Return the signed package instead.
def fix_play_store(root):
    path = os.path.join(root, "Bcore/src/main/java/top/niunaijun/blackbox/fake/service/IPackageManagerProxy.java")
    with open(path, encoding="utf-8") as f:
        source = f.read()
    old = re.compile(r'if \("com\.android\.vending"\.equals\(packageName\)\) \{\s*return createFakeGooglePlayServicesPackageInfo\(\);\s*\}')
    new = """if ("com.android.vending".equals(packageName)) {
                PackageInfo store = BlackBoxCore.getBPackageManager().getPackageInfo(packageName, flags, BlackBoxCore.getUserId());
                return store != null ? store : method.invoke(who, args);
            }"""
    source, count = old.subn(lambda match: new, source)
    if count != 1:
        sys.exit("Play Store patch did not apply")
    with open(path, "w", encoding="utf-8") as f:
        f.write(source)


fix_play_store(sys.argv[1])



# Binding Google's account service throws SecurityException, which crashed the cloned
# Play services process. Report it as a failed bind so the caller gets a normal error.
def fix_account_bind(root):
    path = os.path.join(root, "Bcore/src/main/java/top/niunaijun/blackbox/core/system/accounts/BAccountManagerService.java")
    with open(path, encoding="utf-8") as f:
        source = f.read()
    old = "if (!mContext.bindService(intent, this, flags)) {"
    if source.count(old) != 1:
        sys.exit("Account bind patch did not apply")
    new = """boolean bound = false;
            try {
                bound = mContext.bindService(intent, this, flags);
            } catch (SecurityException e) {
                Log.w(TAG, "Not allowed to bind " + componentName, e);
            }
            if (!bound) {"""
    with open(path, "w", encoding="utf-8") as f:
        f.write(source.replace(old, new))


fix_account_bind(sys.argv[1])

"""Fix: the engine returned null for Crazy Clone's own app info when virtual user 0 did not exist,
which crashed ActivityThread.handleBindApplication."""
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

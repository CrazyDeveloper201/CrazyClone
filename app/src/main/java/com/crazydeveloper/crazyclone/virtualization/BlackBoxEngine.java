package com.crazydeveloper.crazyclone.virtualization;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Process;
import android.util.Log;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import com.crazydeveloper.crazyclone.utils.CloneProfile;
import com.crazydeveloper.crazyclone.utils.CrashLog;
import java.io.File;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.GmsCore;
import top.niunaijun.blackbox.entity.location.BLocation;
import top.niunaijun.blackbox.entity.pm.InstallResult;
import top.niunaijun.blackbox.fake.frameworks.BLocationManager;

/** Each clone is one virtual user inside BlackBox, so its data is separate. */
public class BlackBoxEngine implements VirtualizationEngine {
    @Override
    public String launch(Context context, CloneInfo clone) {
        try {
            String error = ensureInstalled(context, clone);
            if (error != null) return error;
            removeClonedPlayStore((int) clone.id);
            addGoogleServicesIfPossible((int) clone.id);
            applyLocation(clone);
            boolean opened = BlackBoxCore.get().launchApk(clone.originalPackage, (int) clone.id);
            return opened ? null : "The engine could not open this app.";
        } catch (Throwable e) {
            CrashLog.save("Launch " + clone.originalPackage, e);
            return "Launch failed: " + e;
        }
    }

    private void applyLocation(CloneInfo clone) {
        try {
            Properties values = CloneProfile.effective(clone.id);
            int userId = (int) clone.id;
            String latitude = values.getProperty(CloneProfile.LATITUDE, "");
            String longitude = values.getProperty(CloneProfile.LONGITUDE, "");
            BLocationManager locations = BLocationManager.get();
            if (latitude.length() == 0 || longitude.length() == 0) {
                locations.setPattern(userId, clone.originalPackage, BLocationManager.CLOSE_MODE);
            } else {
                locations.setPattern(userId, clone.originalPackage, BLocationManager.OWN_MODE);
                locations.setLocation(userId, clone.originalPackage,
                        new BLocation(Double.parseDouble(latitude), Double.parseDouble(longitude)));
            }
        } catch (Throwable t) {
            CrashLog.save("Location", t);
        }
    }

    /**
     * The Play Store crashes inside the engine. Keep it out of clones; cloned apps then see the
     * phone's own signed Play Store (see patch_engine.py).
     */
    private void removeClonedPlayStore(int userId) {
        try {
            GmsCore.remove(GmsCore.VENDING_PKG);
            BlackBoxCore core = BlackBoxCore.get();
            if (core.isInstalled(GmsCore.VENDING_PKG, userId)) {
                core.stopPackage(GmsCore.VENDING_PKG, userId);
                core.uninstallPackageAsUser(GmsCore.VENDING_PKG, userId);
            }
        } catch (Throwable e) {
            Log.w("CrazyClone", "Could not remove the cloned Play Store", e);
        }
    }

    /** Many apps need Google services. A failure here must not stop the app from opening. */
    private void addGoogleServicesIfPossible(int userId) {
        try {
            BlackBoxCore core = BlackBoxCore.get();
            if (!core.isSupportGms() || core.isInstallGms(userId)) return;
            InstallResult result = core.installGms(userId);
            if (!result.success) Log.w("CrazyClone", "Google services: " + result.msg);
        } catch (Throwable e) {
            Log.w("CrazyClone", "Google services could not be added", e);
        }
    }

    private String ensureInstalled(Context context, CloneInfo clone) throws Exception {
        BlackBoxCore core = BlackBoxCore.get();
        int userId = (int) clone.id;
        if (core.isInstalled(clone.originalPackage, userId)) return null;
        boolean fromFile = clone.apkPath.startsWith(context.getFilesDir().getAbsolutePath());
        List<String> apks = new ArrayList<>();
        if (fromFile) {
            apks.add(clone.apkPath);
        } else {
            ApplicationInfo info;
            try {
                info = context.getPackageManager().getApplicationInfo(clone.originalPackage, 0);
            } catch (PackageManager.NameNotFoundException e) {
                return "The original app is no longer installed on this phone.";
            }
            apks.add(info.sourceDir);
            if (info.splitSourceDirs != null) {
                for (String split : info.splitSourceDirs) apks.add(split);
            }
        }
        if (!abiMatches(apks)) {
            return "This app uses a different CPU type. Install the other Crazy Clone APK (armeabi-v7a or arm64-v8a).";
        }
        core.createUser(userId);
        InstallResult result = fromFile
                ? core.installPackageAsUser(new File(clone.apkPath), userId)
                : core.installPackageAsUser(clone.originalPackage, userId);
        return result.success ? null : "Install failed: " + result.msg;
    }

    @Override
    public String stop(CloneInfo clone) {
        try {
            BlackBoxCore.get().stopPackage(clone.originalPackage, (int) clone.id);
            return null;
        } catch (Throwable e) {
            CrashLog.save("Stop", e);
            return e.toString();
        }
    }

    @Override
    public String clearData(CloneInfo clone) {
        try {
            BlackBoxCore.get().stopPackage(clone.originalPackage, (int) clone.id);
            BlackBoxCore.get().clearPackage(clone.originalPackage, (int) clone.id);
            return null;
        } catch (Throwable e) {
            CrashLog.save("Clear data", e);
            return e.toString();
        }
    }

    @Override
    public String addGoogleServices(Context context, CloneInfo clone) {
        try {
            BlackBoxCore core = BlackBoxCore.get();
            if (!core.isSupportGms()) return "Google services were not found on this phone.";
            String error = ensureInstalled(context, clone);
            if (error != null) return error;
            removeClonedPlayStore((int) clone.id);
            if (core.isInstallGms((int) clone.id)) return null;
            InstallResult result = core.installGms((int) clone.id);
            return result.success ? null : result.msg;
        } catch (Throwable e) {
            CrashLog.save("Google services", e);
            return e.toString();
        }
    }

    @Override
    public void remove(CloneInfo clone) {
        try {
            BlackBoxCore.get().deleteUser((int) clone.id);
        } catch (Throwable e) {
            CrashLog.save("Delete clone", e);
        }
    }

    private static boolean abiMatches(List<String> apks) throws java.io.IOException {
        String wanted = Process.is64Bit() ? "lib/arm64-v8a/" : "lib/armeabi";
        boolean hasNative = false;
        for (String path : apks) {
            ZipFile zip = new ZipFile(path);
            try {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (name.startsWith(wanted)) return true;
                    if (name.startsWith("lib/")) hasNative = true;
                }
            } finally {
                zip.close();
            }
        }
        return !hasNative;
    }
}

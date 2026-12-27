package com.crazydeveloper.crazyclone.utils;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import com.crazydeveloper.crazyclone.models.AppInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class ApkImporter {
    private ApkImporter() {
    }

    /** Copies the picked file into private storage and validates it. Call off the main thread. */
    public static AppInfo importApk(Context context, Uri uri) throws IOException {
        File dir = new File(context.getFilesDir(), "apks");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create APK folder");
        File target = new File(dir, UUID.randomUUID().toString() + ".apk");
        boolean success = false;
        try {
            copy(context, uri, target);
            PackageManager pm = context.getPackageManager();
            PackageInfo info = pm.getPackageArchiveInfo(target.getAbsolutePath(), 0);
            if (info == null || info.applicationInfo == null) {
                throw new IOException("This is not a valid APK. Split packages (.apks, .xapk) are not supported.");
            }
            if (context.getPackageName().equals(info.packageName)) {
                throw new IOException("Crazy Clone cannot import itself.");
            }
            checkAbi(target);
            info.applicationInfo.sourceDir = target.getAbsolutePath();
            info.applicationInfo.publicSourceDir = target.getAbsolutePath();
            AppInfo app = new AppInfo();
            app.packageName = info.packageName;
            app.appName = String.valueOf(info.applicationInfo.loadLabel(pm));
            app.versionName = info.versionName == null ? "?" : info.versionName;
            app.versionCode = Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
            app.apkPath = target.getAbsolutePath();
            app.createdAt = System.currentTimeMillis();
            success = true;
            return app;
        } catch (SecurityException e) {
            throw new IOException("Permission to read this file was denied.");
        } finally {
            if (!success) FileUtils.deleteRecursively(target);
        }
    }

    private static void copy(Context context, Uri uri, File target) throws IOException {
        InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) throw new IOException("Cannot open the selected file");
        try {
            OutputStream out = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }

    private static void checkAbi(File apk) throws IOException {
        Set<String> abis = new HashSet<>();
        ZipFile zip = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String[] parts = entries.nextElement().getName().split("/");
                if (parts.length == 3 && parts[0].equals("lib")) abis.add(parts[1]);
            }
        } finally {
            zip.close();
        }
        if (abis.isEmpty()) return;
        for (String supported : Build.SUPPORTED_ABIS) {
            if (abis.contains(supported)) return;
        }
        throw new IOException("This APK has no native code for your device CPU.");
    }
}

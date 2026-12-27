package com.crazydeveloper.crazyclone.utils;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;

/** Keeps the last crash on the phone only, so the user can choose to share it. */
public final class CrashLog {
    private static File file;
    private static Thread.UncaughtExceptionHandler installed;

    private CrashLog() {
    }

    public static void init(Context base) {
        if (file == null) file = new File(base.getFilesDir(), "last_crash.txt");
    }

    public static void install() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        if (previous != null && previous == installed) return;
        installed = new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                save("Uncaught", error);
                if (previous != null) previous.uncaughtException(thread, error);
            }
        };
        Thread.setDefaultUncaughtExceptionHandler(installed);
    }

    public static void save(String where, Throwable error) {
        Log.e("CrazyClone", where, error);
        if (file == null) return;
        try {
            PrintWriter out = new PrintWriter(new FileOutputStream(file));
            try {
                out.println(where + " | " + Build.MANUFACTURER + " " + Build.MODEL + " | Android "
                        + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
                error.printStackTrace(out);
            } finally {
                out.close();
            }
        } catch (IOException e) {
            Log.e("CrazyClone", "Cannot save crash", e);
        }
    }

    public static String read() {
        if (file == null || !file.isFile()) return null;
        try {
            byte[] data = new byte[(int) Math.min(file.length(), 12000)];
            FileInputStream in = new FileInputStream(file);
            try {
                int count = in.read(data);
                return count <= 0 ? null : new String(data, 0, count, "UTF-8");
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return null;
        }
    }

    public static void clear() {
        if (file != null && file.exists() && !file.delete()) Log.w("CrazyClone", "Cannot clear crash log");
    }
}

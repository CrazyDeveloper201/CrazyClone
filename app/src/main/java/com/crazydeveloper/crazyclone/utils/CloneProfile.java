package com.crazydeveloper.crazyclone.utils;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Properties;

/** Per clone device and location settings. An empty value means "use the real phone". */
public final class CloneProfile {
    public static final String[] BUILD_FIELDS = {"BRAND", "MANUFACTURER", "MODEL", "DEVICE"};
    public static final String LATITUDE = "latitude";
    public static final String LONGITUDE = "longitude";
    /** Clone ids start at 1, so 0 is free for the settings shared by all clones. */
    public static final long ALL_CLONES = 0;
    private static File folder;

    private CloneProfile() {
    }

    /** Call before the engine starts, while getFilesDir() still points to Crazy Clone. */
    public static void init(Context base) {
        if (folder == null) folder = new File(base.getFilesDir(), "profiles");
    }

    public static Properties load(long cloneId) {
        Properties values = new Properties();
        File file = new File(folder, cloneId + ".properties");
        if (!file.isFile()) return values;
        try {
            FileInputStream in = new FileInputStream(file);
            try {
                values.load(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            Log.w("CrazyClone", "Cannot read profile", e);
        }
        return values;
    }

    /** The settings for all clones, replaced by any value set on this clone. */
    public static Properties effective(long cloneId) {
        Properties result = load(ALL_CLONES);
        Properties own = load(cloneId);
        for (String name : BUILD_FIELDS) {
            String value = own.getProperty(name, "");
            if (value.length() > 0) result.setProperty(name, value);
        }
        if (own.getProperty(LATITUDE, "").length() > 0) {
            result.setProperty(LATITUDE, own.getProperty(LATITUDE));
            result.setProperty(LONGITUDE, own.getProperty(LONGITUDE, ""));
        }
        return result;
    }

    public static void save(long cloneId, Properties values) throws IOException {
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Cannot create settings folder");
        FileOutputStream out = new FileOutputStream(new File(folder, cloneId + ".properties"));
        try {
            values.store(out, null);
        } finally {
            out.close();
        }
    }

    public static void delete(long cloneId) {
        File file = new File(folder, cloneId + ".properties");
        if (file.exists() && !file.delete()) Log.w("CrazyClone", "Cannot delete profile");
    }

    /** Runs inside the cloned app's process. Only Java Build values change. */
    public static void applyDevice(int cloneId) {
        Properties values = effective(cloneId);
        for (String name : BUILD_FIELDS) {
            String value = values.getProperty(name, "");
            if (value.length() == 0) continue;
            try {
                Field field = Build.class.getDeclaredField(name);
                field.setAccessible(true);
                field.set(null, value);
            } catch (Exception e) {
                Log.w("CrazyClone", "Cannot set " + name, e);
            }
        }
    }
}

package com.crazydeveloper.crazyclone.utils;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import java.util.HashMap;
import java.util.Map;

public final class AppIcons {
    private static final Map<String, Drawable> CACHE = new HashMap<>();

    private AppIcons() {
    }

    public static Drawable of(Context context, CloneInfo clone) {
        Drawable icon = CACHE.get(clone.originalPackage);
        if (icon != null) return icon;
        PackageManager pm = context.getPackageManager();
        try {
            icon = pm.getApplicationIcon(clone.originalPackage);
        } catch (PackageManager.NameNotFoundException e) {
            PackageInfo info = pm.getPackageArchiveInfo(clone.apkPath, 0);
            if (info != null && info.applicationInfo != null) {
                info.applicationInfo.sourceDir = clone.apkPath;
                info.applicationInfo.publicSourceDir = clone.apkPath;
                icon = info.applicationInfo.loadIcon(pm);
            }
        }
        if (icon == null) icon = pm.getDefaultActivityIcon();
        CACHE.put(clone.originalPackage, icon);
        return icon;
    }
}

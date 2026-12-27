package com.crazydeveloper.crazyclone.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.crazydeveloper.crazyclone.models.AppInfo;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import java.util.ArrayList;
import java.util.List;

public class DbHelper extends SQLiteOpenHelper {
    public DbHelper(Context context) {
        super(context.getApplicationContext(), "crazyclone.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE apps (id INTEGER PRIMARY KEY AUTOINCREMENT, packageName TEXT NOT NULL UNIQUE,"
                + " appName TEXT NOT NULL, versionName TEXT, versionCode INTEGER, apkPath TEXT NOT NULL, createdAt INTEGER)");
        db.execSQL("CREATE TABLE clones (id INTEGER PRIMARY KEY AUTOINCREMENT, originalPackage TEXT NOT NULL,"
                + " appName TEXT NOT NULL, cloneNumber INTEGER NOT NULL, apkPath TEXT, dataPath TEXT, createdAt INTEGER,"
                + " status TEXT, config TEXT, UNIQUE(originalPackage, cloneNumber))");
        db.execSQL("CREATE TABLE settings (name TEXT PRIMARY KEY, value TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    public AppInfo findApp(String packageName) {
        for (AppInfo app : getApps("")) {
            if (app.packageName.equals(packageName)) return app;
        }
        return null;
    }

    public List<AppInfo> getApps(String query) {
        List<AppInfo> list = new ArrayList<>();
        String like = "%" + query + "%";
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT a.id, a.packageName, a.appName, a.versionName, a.versionCode, a.apkPath, a.createdAt,"
                + " (SELECT COUNT(*) FROM clones c WHERE c.originalPackage = a.packageName)"
                + " FROM apps a WHERE a.appName LIKE ? OR a.packageName LIKE ? ORDER BY a.createdAt DESC",
                new String[]{like, like});
        try {
            while (c.moveToNext()) {
                AppInfo a = new AppInfo();
                a.id = c.getLong(0);
                a.packageName = c.getString(1);
                a.appName = c.getString(2);
                a.versionName = c.getString(3);
                a.versionCode = c.getLong(4);
                a.apkPath = c.getString(5);
                a.createdAt = c.getLong(6);
                a.cloneCount = c.getInt(7);
                list.add(a);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public void saveApp(AppInfo a) {
        ContentValues v = new ContentValues();
        v.put("packageName", a.packageName);
        v.put("appName", a.appName);
        v.put("versionName", a.versionName);
        v.put("versionCode", a.versionCode);
        v.put("apkPath", a.apkPath);
        v.put("createdAt", a.createdAt);
        getWritableDatabase().insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        ContentValues path = new ContentValues();
        path.put("apkPath", a.apkPath);
        getWritableDatabase().update("clones", path, "originalPackage=?", new String[]{a.packageName});
    }

    public List<CloneInfo> getClones(String query, int limit) {
        List<CloneInfo> list = new ArrayList<>();
        String like = "%" + query + "%";
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id, originalPackage, appName, cloneNumber, apkPath, dataPath, createdAt, status FROM clones"
                + " WHERE appName LIKE ? OR originalPackage LIKE ? ORDER BY createdAt DESC LIMIT " + limit,
                new String[]{like, like});
        try {
            while (c.moveToNext()) {
                CloneInfo i = new CloneInfo();
                i.id = c.getLong(0);
                i.originalPackage = c.getString(1);
                i.appName = c.getString(2);
                i.cloneNumber = c.getInt(3);
                i.apkPath = c.getString(4);
                i.dataPath = c.getString(5);
                i.createdAt = c.getLong(6);
                i.status = c.getString(7);
                list.add(i);
            }
        } finally {
            c.close();
        }
        return list;
    }

    public int nextCloneNumber(String packageName) {
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT IFNULL(MAX(cloneNumber), 0) + 1 FROM clones WHERE originalPackage=?",
                new String[]{packageName});
        try {
            return c.moveToFirst() ? c.getInt(0) : 1;
        } finally {
            c.close();
        }
    }

    public long insertClone(CloneInfo i) {
        ContentValues v = new ContentValues();
        v.put("originalPackage", i.originalPackage);
        v.put("appName", i.appName);
        v.put("cloneNumber", i.cloneNumber);
        v.put("apkPath", i.apkPath);
        v.put("createdAt", i.createdAt);
        v.put("status", i.status);
        v.put("config", "{}");
        return getWritableDatabase().insertOrThrow("clones", null, v);
    }

    public void updateClone(long id, String column, String value) {
        ContentValues v = new ContentValues();
        v.put(column, value);
        getWritableDatabase().update("clones", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void renameApp(long id, String name) {
        ContentValues v = new ContentValues();
        v.put("appName", name);
        getWritableDatabase().update("apps", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteClone(long id) {
        getWritableDatabase().delete("clones", "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteApp(long id) {
        getWritableDatabase().delete("apps", "id=?", new String[]{String.valueOf(id)});
    }

    public String getSetting(String name, String fallback) {
        Cursor c = getReadableDatabase().rawQuery("SELECT value FROM settings WHERE name=?", new String[]{name});
        try {
            return c.moveToFirst() ? c.getString(0) : fallback;
        } finally {
            c.close();
        }
    }

    public void putSetting(String name, String value) {
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("value", value);
        getWritableDatabase().insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }
}

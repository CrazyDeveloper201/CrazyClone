package com.crazydeveloper.crazyclone.managers;

import android.content.Context;
import com.crazydeveloper.crazyclone.database.DbHelper;
import com.crazydeveloper.crazyclone.models.AppInfo;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import com.crazydeveloper.crazyclone.utils.FileUtils;
import java.io.File;
import java.io.IOException;

public class CloneManager {
    private final Context context;
    private final DbHelper db;

    public CloneManager(Context context, DbHelper db) {
        this.context = context.getApplicationContext();
        this.db = db;
    }

    public CloneInfo addClone(AppInfo app) throws IOException {
        CloneInfo clone = new CloneInfo();
        clone.originalPackage = app.packageName;
        clone.cloneNumber = db.nextCloneNumber(app.packageName);
        clone.appName = app.appName + " " + clone.cloneNumber;
        clone.apkPath = app.apkPath;
        clone.createdAt = System.currentTimeMillis();
        clone.status = "Ready";
        clone.id = db.insertClone(clone);
        File dir = new File(context.getFilesDir(), "clones/" + clone.id);
        if (!dir.isDirectory() && !dir.mkdirs()) {
            db.deleteClone(clone.id);
            throw new IOException("Cannot create clone storage");
        }
        clone.dataPath = dir.getAbsolutePath();
        db.updateClone(clone.id, "dataPath", clone.dataPath);
        return clone;
    }

    public void deleteClone(CloneInfo clone) {
        FileUtils.deleteRecursively(new File(context.getFilesDir(), "clones/" + clone.id));
        db.deleteClone(clone.id);
    }

    public void deleteApp(AppInfo app) {
        for (CloneInfo clone : db.getClones("", Integer.MAX_VALUE)) {
            if (clone.originalPackage.equals(app.packageName)) deleteClone(clone);
        }
        if (app.apkPath.startsWith(context.getFilesDir().getAbsolutePath())) {
            FileUtils.deleteRecursively(new File(app.apkPath));
        }
        db.deleteApp(app.id);
    }
}

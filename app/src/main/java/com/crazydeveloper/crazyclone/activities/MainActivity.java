package com.crazydeveloper.crazyclone.activities;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import com.crazydeveloper.crazyclone.R;
import com.crazydeveloper.crazyclone.adapters.CloneAdapter;
import com.crazydeveloper.crazyclone.database.DbHelper;
import com.crazydeveloper.crazyclone.dialogs.AppPicker;
import com.crazydeveloper.crazyclone.dialogs.Dialogs;
import com.crazydeveloper.crazyclone.dialogs.ProfileDialog;
import com.crazydeveloper.crazyclone.managers.CloneManager;
import com.crazydeveloper.crazyclone.models.AppInfo;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import com.crazydeveloper.crazyclone.models.InstalledApp;
import com.crazydeveloper.crazyclone.utils.AppIcons;
import com.crazydeveloper.crazyclone.utils.ApkImporter;
import com.crazydeveloper.crazyclone.utils.CloneProfile;
import com.crazydeveloper.crazyclone.utils.CrashLog;
import com.crazydeveloper.crazyclone.virtualization.BlackBoxEngine;
import com.crazydeveloper.crazyclone.virtualization.VirtualizationEngine;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements CloneAdapter.Actions {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final int REQUEST_APK = 41;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final VirtualizationEngine engine = new BlackBoxEngine();
    private DbHelper db;
    private CloneManager manager;
    private CloneAdapter adapter;
    private EditText search;
    private TextView counter, empty, navHome, navSettings;
    private View progress, settings, grid, fab;
    private boolean inSettings;
    private boolean busy;

    private interface Job {
        String run();
    }

    @Override
    protected void onCreate(Bundle state) {
        db = new DbHelper(this);
        applyTheme(db.getSetting("theme", "system"));
        super.onCreate(state);
        manager = new CloneManager(this, db);
        setContentView(R.layout.cc_main);
        counter = findViewById(R.id.cc_counter);
        empty = findViewById(R.id.cc_empty);
        search = findViewById(R.id.cc_search);
        progress = findViewById(R.id.cc_progress);
        settings = findViewById(R.id.cc_settings);
        grid = findViewById(R.id.cc_grid);
        fab = findViewById(R.id.cc_fab);
        navHome = findViewById(R.id.cc_nav_home);
        navSettings = findViewById(R.id.cc_nav_settings);
        adapter = new CloneAdapter(this, this);
        ((GridView) grid).setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                refresh();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        bind();
        refresh();
        if (!"yes".equals(db.getSetting("asked_permissions", "no"))) {
            db.putSetting("asked_permissions", "yes");
            askPermissions();
        }
        if (state == null) {
            showLastCrash(false);
            openShortcut(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openShortcut(intent);
    }

    private void openShortcut(Intent intent) {
        long id = intent.getLongExtra("clone_id", -1);
        for (CloneInfo clone : db.getClones("", Integer.MAX_VALUE)) {
            if (clone.id == id) onOpen(clone);
        }
    }

    private void bind() {
        click(R.id.cc_fab, new Runnable() {
            @Override
            public void run() {
                chooseSource();
            }
        });
        click(R.id.cc_nav_home, new Runnable() {
            @Override
            public void run() {
                inSettings = false;
                refresh();
            }
        });
        click(R.id.cc_nav_settings, new Runnable() {
            @Override
            public void run() {
                inSettings = true;
                refresh();
            }
        });
        click(R.id.cc_theme, new Runnable() {
            @Override
            public void run() {
                chooseTheme();
            }
        });
        click(R.id.cc_device_all, new Runnable() {
            @Override
            public void run() {
                ProfileDialog.show(MainActivity.this, CloneProfile.ALL_CLONES, new Runnable() {
                    @Override
                    public void run() {
                        runJob(new Job() {
                            @Override
                            public String run() {
                                String error = null;
                                for (CloneInfo clone : db.getClones("", Integer.MAX_VALUE)) {
                                    String result = engine.stop(clone);
                                    if (result != null) error = result;
                                }
                                return error;
                            }
                        }, "Saved. Open the clones again.");
                    }
                });
            }
        });
        click(R.id.cc_files, new Runnable() {
            @Override
            public void run() {
                requestFileAccess();
            }
        });
        click(R.id.cc_permissions, new Runnable() {
            @Override
            public void run() {
                askPermissions();
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            }
        });
        click(R.id.cc_report, new Runnable() {
            @Override
            public void run() {
                showLastCrash(true);
            }
        });
        click(R.id.cc_about, new Runnable() {
            @Override
            public void run() {
                Dialogs.message(MainActivity.this, "About Crazy Clone",
                        "Version 3.7\nEngine: BlackBox (Apache 2.0).\nNot every app can run inside a clone.\n\n"
                        + "Privacy: engine log upload is turned off. Cloned apps can use the network and the "
                        + "permissions you give Crazy Clone.");
            }
        });
    }

    private void click(int id, final Runnable action) {
        findViewById(id).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
    }

    private void refresh() {
        counter.setText(db.getClones("", Integer.MAX_VALUE).size() + " clone(s)");
        List<CloneInfo> list = db.getClones(search.getText().toString().trim(), Integer.MAX_VALUE);
        adapter.setItems(list);
        settings.setVisibility(inSettings ? View.VISIBLE : View.GONE);
        search.setVisibility(inSettings ? View.GONE : View.VISIBLE);
        grid.setVisibility(inSettings ? View.GONE : View.VISIBLE);
        fab.setVisibility(inSettings ? View.GONE : View.VISIBLE);
        empty.setVisibility(!inSettings && !busy && list.isEmpty() ? View.VISIBLE : View.GONE);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        navHome.setAlpha(inSettings ? 0.5f : 1f);
        navSettings.setAlpha(inSettings ? 1f : 0.5f);
    }

    private void chooseSource() {
        if (busy) return;
        new AlertDialog.Builder(this).setTitle("Add an app")
                .setItems(new String[]{"Installed apps", "APK file"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) loadInstalled();
                        else pickFile();
                    }
                }).show();
    }

    private void loadInstalled() {
        setBusy(true);
        final PackageManager pm = getPackageManager();
        final String self = getPackageName();
        IO.execute(new Runnable() {
            @Override
            public void run() {
                final List<InstalledApp> apps = new ArrayList<>();
                Set<String> seen = new HashSet<>();
                Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
                    String name = info.activityInfo.packageName;
                    if (name.equals(self) || !seen.add(name)) continue;
                    ApplicationInfo application = info.activityInfo.applicationInfo;
                    InstalledApp app = new InstalledApp();
                    app.packageName = name;
                    app.label = String.valueOf(application.loadLabel(pm));
                    app.icon = application.loadIcon(pm);
                    apps.add(app);
                }
                Collections.sort(apps, new Comparator<InstalledApp>() {
                    @Override
                    public int compare(InstalledApp a, InstalledApp b) {
                        return a.label.compareToIgnoreCase(b.label);
                    }
                });
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        if (isFinishing() || isDestroyed()) return;
                        AppPicker.show(MainActivity.this, apps, new AppPicker.Callback() {
                            @Override
                            public void onPicked(InstalledApp app) {
                                addInstalled(app);
                            }
                        });
                    }
                });
            }
        });
    }

    private void addInstalled(InstalledApp picked) {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(picked.packageName, 0);
            AppInfo app = db.findApp(picked.packageName);
            if (app == null) {
                app = new AppInfo();
                app.packageName = picked.packageName;
                app.appName = picked.label;
                app.versionName = info.versionName == null ? "?" : info.versionName;
                app.apkPath = info.applicationInfo.sourceDir;
                app.createdAt = System.currentTimeMillis();
                db.saveApp(app);
            }
            addClone(app);
        } catch (PackageManager.NameNotFoundException e) {
            Dialogs.message(this, "Not found", "This app is no longer installed.");
        }
    }

    private void addClone(AppInfo app) {
        try {
            CloneInfo clone = manager.addClone(app);
            Toast.makeText(this, clone.appName + " added. Tap it to open.", Toast.LENGTH_SHORT).show();
        } catch (IOException e) {
            Dialogs.message(this, "Clone failed", e.getMessage());
        }
        inSettings = false;
        refresh();
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.android.package-archive");
        try {
            startActivityForResult(intent, REQUEST_APK);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker found", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_APK || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        setBusy(true);
        final Context app = getApplicationContext();
        IO.execute(new Runnable() {
            @Override
            public void run() {
                AppInfo result = null;
                String error = "Could not read this file.";
                try {
                    result = ApkImporter.importApk(app, data.getData());
                } catch (IOException e) {
                    error = e.getMessage();
                } catch (RuntimeException e) {
                    CrashLog.save("APK import", e);
                }
                final AppInfo imported = result;
                final String failure = error;
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        if (imported != null) {
                            db.saveApp(imported);
                            addClone(imported);
                        } else if (!isFinishing() && !isDestroyed()) {
                            Dialogs.message(MainActivity.this, "Import failed", failure);
                        }
                    }
                });
            }
        });
    }

    private void setBusy(boolean value) {
        busy = value;
        refresh();
    }

    private void runJob(final Job job, final String success) {
        if (busy) return;
        setBusy(true);
        IO.execute(new Runnable() {
            @Override
            public void run() {
                final String error = job.run();
                ui.post(new Runnable() {
                    @Override
                    public void run() {
                        setBusy(false);
                        if (isFinishing() || isDestroyed()) return;
                        if (error != null) Dialogs.message(MainActivity.this, "Problem", error);
                        else if (success != null) Toast.makeText(MainActivity.this, success, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    @Override
    public void onOpen(final CloneInfo clone) {
        final Context app = getApplicationContext();
        runJob(new Job() {
            @Override
            public String run() {
                return engine.launch(app, clone);
            }
        }, null);
    }

    @Override
    public void onMenu(final CloneInfo clone, View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] names = {"Open", "Add another clone", "Rename", "Add to home screen", "Add Google services",
                "Force stop", "Clear data", "Delete"};
        for (int i = 0; i < names.length; i++) menu.getMenu().add(0, i, i, names[i]);
        menu.getMenu().add(0, 8, 2, "Device and location");
        menu.getMenu().add(0, 9, 2, "File manager");
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
            @Override
            public boolean onMenuItemClick(MenuItem item) {
                handleMenu(item.getItemId(), clone);
                return true;
            }
        });
        menu.show();
    }

    private void handleMenu(int choice, final CloneInfo clone) {
        final Context app = getApplicationContext();
        if (choice == 8) {
            ProfileDialog.show(this, clone.id, new Runnable() {
                @Override
                public void run() {
                    runJob(new Job() {
                        @Override
                        public String run() {
                            return engine.stop(clone);
                        }
                    }, "Saved. Open the clone again.");
                }
            });
        } else if (choice == 9) {
            startActivity(new Intent(this, FilesActivity.class)
                    .putExtra("package", clone.originalPackage).putExtra("clone_id", clone.id));
        } else if (choice == 0) {
            onOpen(clone);
        } else if (choice == 1) {
            AppInfo info = db.findApp(clone.originalPackage);
            if (info != null) addClone(info);
        } else if (choice == 2) {
            Dialogs.rename(this, clone.appName, new Dialogs.TextCallback() {
                @Override
                public void onText(String value) {
                    db.updateClone(clone.id, "appName", value);
                    refresh();
                }
            });
        } else if (choice == 3) {
            pinShortcut(clone);
        } else if (choice == 4) {
            runJob(new Job() {
                @Override
                public String run() {
                    return engine.addGoogleServices(app, clone);
                }
            }, "Google services added");
        } else if (choice == 5) {
            runJob(new Job() {
                @Override
                public String run() {
                    return engine.stop(clone);
                }
            }, "Stopped");
        } else if (choice == 6) {
            Dialogs.confirm(this, "Clear data?", "All logins and files in this clone will be removed.", new Runnable() {
                @Override
                public void run() {
                    runJob(new Job() {
                        @Override
                        public String run() {
                            return engine.clearData(clone);
                        }
                    }, "Data cleared");
                }
            });
        } else {
            Dialogs.confirm(this, "Delete clone?", "This clone and its data will be removed.", new Runnable() {
                @Override
                public void run() {
                    deleteClone(clone);
                }
            });
        }
    }

    private void deleteClone(final CloneInfo clone) {
        IO.execute(new Runnable() {
            @Override
            public void run() {
                engine.remove(clone);
            }
        });
        manager.deleteClone(clone);
        CloneProfile.delete(clone.id);
        boolean others = false;
        for (CloneInfo other : db.getClones("", Integer.MAX_VALUE)) {
            if (other.originalPackage.equals(clone.originalPackage)) others = true;
        }
        AppInfo info = db.findApp(clone.originalPackage);
        if (!others && info != null) manager.deleteApp(info);
        refresh();
    }

    private void pinShortcut(CloneInfo clone) {
        ShortcutManager shortcuts = getSystemService(ShortcutManager.class);
        if (shortcuts == null || !shortcuts.isRequestPinShortcutSupported()) {
            Dialogs.message(this, "Not supported", "Your home screen does not accept shortcuts.");
            return;
        }
        Drawable drawable = AppIcons.of(this, clone);
        Bitmap bitmap = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, 192, 192);
        drawable.draw(canvas);
        Intent open = new Intent(this, MainActivity.class).setAction(Intent.ACTION_VIEW).putExtra("clone_id", clone.id);
        shortcuts.requestPinShortcut(new ShortcutInfo.Builder(this, "clone_" + clone.id)
                .setShortLabel(clone.appName).setIcon(Icon.createWithBitmap(bitmap)).setIntent(open).build(), null);
    }

    /** Cloned apps can only use what Crazy Clone itself is allowed to use. */
    private void askPermissions() {
        requestPermissions(new String[]{android.Manifest.permission.CAMERA,
                android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 8);
    }

    private void requestFileAccess() {
        if (Build.VERSION.SDK_INT < 30) {
            requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 7);
        } else if (Environment.isExternalStorageManager()) {
            Toast.makeText(this, "Already allowed", Toast.LENGTH_SHORT).show();
        } else {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        }
    }

    private void showLastCrash(boolean tellIfNone) {
        final String report = CrashLog.read();
        if (report == null) {
            if (tellIfNone) Dialogs.message(this, "Crash report", "No crash has been recorded.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Last crash report").setMessage(report)
                .setPositiveButton("Copy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        ClipboardManager board = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        board.setPrimaryClip(ClipData.newPlainText("crash", report));
                        CrashLog.clear();
                    }
                }).setNegativeButton("Close", null).show();
    }

    private void chooseTheme() {
        final String[] values = {"system", "light", "dark"};
        new AlertDialog.Builder(this).setTitle("Theme")
                .setItems(new String[]{"Follow system", "Light", "Dark"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        db.putSetting("theme", values[which]);
                        applyTheme(values[which]);
                    }
                }).show();
    }

    private void applyTheme(String value) {
        int mode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        if (value.equals("light")) mode = AppCompatDelegate.MODE_NIGHT_NO;
        if (value.equals("dark")) mode = AppCompatDelegate.MODE_NIGHT_YES;
        AppCompatDelegate.setDefaultNightMode(mode);
    }
}

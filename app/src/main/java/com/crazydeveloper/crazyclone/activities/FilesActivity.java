package com.crazydeveloper.crazyclone.activities;

import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.format.Formatter;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.crazydeveloper.crazyclone.R;
import com.crazydeveloper.crazyclone.dialogs.Dialogs;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import top.niunaijun.blackbox.BlackBoxCore;
import top.niunaijun.blackbox.core.env.BEnvironment;

/** Browses the private files of one clone. It never leaves the chosen clone folder. */
public class FilesActivity extends AppCompatActivity {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final int IMPORT = 1;
    private static final int EXPORT = 2;

    private final List<File> shown = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private File[] roots;
    private File root;
    private File folder;
    private File exporting;
    private ArrayAdapter<String> adapter;
    private TextView path;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String pkg = getIntent().getStringExtra("package");
        int userId = (int) getIntent().getLongExtra("clone_id", -1);
        if (pkg == null || userId < 0) {
            finish();
            return;
        }
        setContentView(R.layout.cc_files);
        setTitle(pkg);
        BlackBoxCore.get().stopPackage(pkg, userId);
        roots = new File[]{BEnvironment.getDataDir(pkg, userId), BEnvironment.getExternalDataDir(pkg, userId),
                BEnvironment.getExternalUserDir(userId)};
        if (state != null) {
            root = toFile(state.getString("root"));
            folder = toFile(state.getString("folder"));
            exporting = toFile(state.getString("exporting"));
        }
        path = findViewById(R.id.cc_path);
        ListView list = findViewById(R.id.cc_file_list);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, labels);
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                open(position);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                if (folder != null) actions(shown.get(position));
                return true;
            }
        });
        findViewById(R.id.cc_up).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                up();
            }
        });
        findViewById(R.id.cc_new_folder).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                newFolder();
            }
        });
        findViewById(R.id.cc_import).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (folder == null) {
                    toast("Open a folder first");
                    return;
                }
                pick(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), IMPORT);
            }
        });
        refresh();
    }

    private static File toFile(String value) {
        return value == null ? null : new File(value);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (folder != null) {
            out.putString("folder", folder.getPath());
            out.putString("root", root.getPath());
        }
        if (exporting != null) out.putString("exporting", exporting.getPath());
    }

    @Override
    public void onBackPressed() {
        if (folder != null) up();
        else super.onBackPressed();
    }

    private void up() {
        if (folder == null) return;
        folder = folder.equals(root) ? null : folder.getParentFile();
        refresh();
    }

    private void refresh() {
        shown.clear();
        labels.clear();
        if (folder == null) {
            String[] names = {"App data", "App external data", "Clone shared storage"};
            for (int i = 0; i < roots.length; i++) {
                shown.add(roots[i]);
                labels.add("\uD83D\uDCC1  " + names[i]);
            }
            path.setText("Long press a file or folder for options");
        } else {
            File[] children = folder.listFiles();
            if (children != null) {
                Arrays.sort(children);
                for (File child : children) {
                    shown.add(child);
                    labels.add(child.isDirectory() ? "\uD83D\uDCC1  " + child.getName()
                            : "\uD83D\uDCC4  " + child.getName() + "  (" + Formatter.formatFileSize(this, child.length()) + ")");
                }
            }
            path.setText(folder.getAbsolutePath().substring(root.getAbsolutePath().length()) + "/");
        }
        adapter.notifyDataSetChanged();
    }

    private boolean inside(File file) {
        try {
            String base = root.getCanonicalPath();
            String target = file.getCanonicalPath();
            return target.equals(base) || target.startsWith(base + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    private void open(int position) {
        File file = shown.get(position);
        if (folder == null) {
            root = file;
            if (!file.isDirectory() && !file.mkdirs()) {
                toast("Open the clone once first");
                return;
            }
            folder = file;
        } else if (!inside(file)) {
            toast("This link points outside the clone");
            return;
        } else if (file.isDirectory()) {
            folder = file;
        } else {
            actions(file);
            return;
        }
        refresh();
    }

    private void actions(final File file) {
        final String[] choices = file.isDirectory() ? new String[]{"Rename", "Delete"}
                : new String[]{"Export", "Rename", "Delete"};
        new AlertDialog.Builder(this).setTitle(file.getName()).setItems(choices, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (choices[which].equals("Export")) {
                    if (!inside(file)) return;
                    exporting = file;
                    pick(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, file.getName()), EXPORT);
                } else if (choices[which].equals("Rename")) {
                    rename(file);
                } else {
                    Dialogs.confirm(FilesActivity.this, "Delete?", file.getName(), new Runnable() {
                        @Override
                        public void run() {
                            delete(file);
                            refresh();
                        }
                    });
                }
            }
        }).show();
    }

    /** A symbolic link is removed itself; its target is never touched. */
    private void delete(File file) {
        if (!Files.isSymbolicLink(file.toPath())) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) delete(child);
            }
        }
        if (!file.delete()) toast("Could not delete " + file.getName());
    }

    private static boolean safeName(String name) {
        return name.length() > 0 && !name.contains("/") && !name.equals(".") && !name.equals("..");
    }

    private void rename(final File file) {
        Dialogs.rename(this, file.getName(), new Dialogs.TextCallback() {
            @Override
            public void onText(String value) {
                File target = new File(folder, value);
                if (!safeName(value) || target.exists() || !file.renameTo(target)) toast("Cannot use this name");
                refresh();
            }
        });
    }

    private void newFolder() {
        if (folder == null) {
            toast("Open a folder first");
            return;
        }
        Dialogs.rename(this, "New folder", new Dialogs.TextCallback() {
            @Override
            public void onText(String value) {
                if (!safeName(value) || !new File(folder, value).mkdir()) toast("Cannot create folder");
                refresh();
            }
        });
    }

    private void pick(Intent intent, int request) {
        try {
            startActivityForResult(intent, request);
        } catch (ActivityNotFoundException e) {
            toast("No file picker found");
        }
    }

    @Override
    protected void onActivityResult(final int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final File target = request == IMPORT ? importTarget(uri) : exporting;
        if (target == null) return;
        IO.execute(new Runnable() {
            @Override
            public void run() {
                String message = request == IMPORT ? "Imported" : "Exported";
                try {
                    if (request == IMPORT) {
                        copy(getContentResolver().openInputStream(uri), new FileOutputStream(target));
                    } else {
                        copy(new FileInputStream(target), getContentResolver().openOutputStream(uri));
                    }
                } catch (IOException | RuntimeException e) {
                    message = "Failed: " + e.getMessage();
                }
                final String text = message;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed()) return;
                        toast(text);
                        refresh();
                    }
                });
            }
        });
    }

    /** Never overwrites an existing file. */
    private File importTarget(Uri uri) {
        if (folder == null) return null;
        String name = "imported_file";
        Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
        if (cursor != null) {
            try {
                if (cursor.moveToFirst() && cursor.getString(0) != null) name = cursor.getString(0).replace('/', '_');
            } finally {
                cursor.close();
            }
        }
        if (!safeName(name)) name = "imported_file";
        File target = new File(folder, name);
        for (int i = 1; target.exists(); i++) target = new File(folder, i + "_" + name);
        return target;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        if (in == null || out == null) throw new IOException("Cannot open file");
        try (InputStream input = in; OutputStream output = out) {
            byte[] buffer = new byte[65536];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}

package com.crazydeveloper.crazyclone.dialogs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.widget.EditText;

public final class Dialogs {
    public interface TextCallback {
        void onText(String value);
    }

    private Dialogs() {
    }

    public static void message(Context context, String title, String body) {
        new AlertDialog.Builder(context).setTitle(title).setMessage(body)
                .setPositiveButton("OK", null).show();
    }

    public static void confirm(Context context, String title, String body, final Runnable onYes) {
        new AlertDialog.Builder(context).setTitle(title).setMessage(body)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        onYes.run();
                    }
                }).show();
    }

    public static void rename(Context context, String current, final TextCallback callback) {
        final EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setText(current);
        new AlertDialog.Builder(context).setTitle("Rename").setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String value = input.getText().toString().trim();
                        if (value.length() > 0) callback.onText(value);
                    }
                }).show();
    }
}

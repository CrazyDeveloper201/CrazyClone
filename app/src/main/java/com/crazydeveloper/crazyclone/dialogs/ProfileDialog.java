package com.crazydeveloper.crazyclone.dialogs;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Build;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;
import com.crazydeveloper.crazyclone.R;
import com.crazydeveloper.crazyclone.utils.CloneProfile;
import java.io.IOException;
import java.util.Properties;

public final class ProfileDialog {
    private ProfileDialog() {
    }

    public static void show(final Activity activity, final long cloneId, final Runnable onSaved) {
        View root = LayoutInflater.from(activity).inflate(R.layout.cc_profile, null);
        final int[] ids = {R.id.cc_brand, R.id.cc_manufacturer, R.id.cc_model, R.id.cc_device};
        String[] real = {Build.BRAND, Build.MANUFACTURER, Build.MODEL, Build.DEVICE};
        final EditText latitude = root.findViewById(R.id.cc_latitude);
        final EditText longitude = root.findViewById(R.id.cc_longitude);
        Properties saved = CloneProfile.load(cloneId);
        for (int i = 0; i < ids.length; i++) {
            EditText field = root.findViewById(ids[i]);
            field.setHint(CloneProfile.BUILD_FIELDS[i] + " (original: " + real[i] + ")");
            field.setText(saved.getProperty(CloneProfile.BUILD_FIELDS[i], ""));
        }
        latitude.setText(saved.getProperty(CloneProfile.LATITUDE, ""));
        longitude.setText(saved.getProperty(CloneProfile.LONGITUDE, ""));
        final AlertDialog dialog = new AlertDialog.Builder(activity).setTitle(cloneId == CloneProfile.ALL_CLONES ? "All clones: device and location"
                        : "This clone: device and location")
                .setView(root).setPositiveButton("Save", null).setNegativeButton("Cancel", null)
                .setNeutralButton("Use original", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CloneProfile.delete(cloneId);
                        onSaved.run();
                    }
                }).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Properties values = new Properties();
                for (int i = 0; i < ids.length; i++) {
                    EditText field = dialog.findViewById(ids[i]);
                    values.setProperty(CloneProfile.BUILD_FIELDS[i], field.getText().toString().trim());
                }
                String lat = latitude.getText().toString().trim();
                String lon = longitude.getText().toString().trim();
                if (!validLocation(lat, lon)) {
                    Toast.makeText(activity, "Enter both: latitude -90 to 90, longitude -180 to 180, or leave both empty",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                values.setProperty(CloneProfile.LATITUDE, lat);
                values.setProperty(CloneProfile.LONGITUDE, lon);
                try {
                    CloneProfile.save(cloneId, values);
                    dialog.dismiss();
                    onSaved.run();
                } catch (IOException e) {
                    Toast.makeText(activity, e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private static boolean validLocation(String lat, String lon) {
        if (lat.length() == 0 && lon.length() == 0) return true;
        try {
            return Math.abs(Double.parseDouble(lat)) <= 90 && Math.abs(Double.parseDouble(lon)) <= 180;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}

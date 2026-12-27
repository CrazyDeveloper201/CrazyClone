package com.crazydeveloper.crazyclone.dialogs;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import com.crazydeveloper.crazyclone.R;
import com.crazydeveloper.crazyclone.models.InstalledApp;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AppPicker {
    public interface Callback {
        void onPicked(InstalledApp app);
    }

    private AppPicker() {
    }

    public static void show(final Activity activity, final List<InstalledApp> all, final Callback callback) {
        View root = LayoutInflater.from(activity).inflate(R.layout.cc_picker, null);
        final List<InstalledApp> shown = new ArrayList<>(all);
        final ArrayAdapter<InstalledApp> adapter = new ArrayAdapter<InstalledApp>(activity, R.layout.cc_picker_row, shown) {
            @Override
            public View getView(int position, View view, ViewGroup parent) {
                if (view == null) view = LayoutInflater.from(activity).inflate(R.layout.cc_picker_row, parent, false);
                InstalledApp app = getItem(position);
                ((ImageView) view.findViewById(R.id.cc_icon)).setImageDrawable(app.icon);
                ((TextView) view.findViewById(R.id.cc_name)).setText(app.label);
                ((TextView) view.findViewById(R.id.cc_package)).setText(app.packageName);
                return view;
            }
        };
        ListView list = root.findViewById(R.id.cc_picker_list);
        list.setAdapter(adapter);
        final AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Choose an app to clone")
                .setView(root).setNegativeButton("Close", null).create();
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                dialog.dismiss();
                callback.onPicked(shown.get(position));
            }
        });
        EditText search = root.findViewById(R.id.cc_picker_search);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim().toLowerCase(Locale.ROOT);
                shown.clear();
                for (InstalledApp app : all) {
                    if (app.label.toLowerCase(Locale.ROOT).contains(query) || app.packageName.contains(query)) shown.add(app);
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        dialog.show();
    }
}

package com.crazydeveloper.crazyclone.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;
import com.crazydeveloper.crazyclone.R;
import com.crazydeveloper.crazyclone.models.CloneInfo;
import com.crazydeveloper.crazyclone.utils.AppIcons;
import java.util.ArrayList;
import java.util.List;

public class CloneAdapter extends BaseAdapter {
    public interface Actions {
        void onOpen(CloneInfo clone);

        void onMenu(CloneInfo clone, View anchor);
    }

    private final Context context;
    private final Actions actions;
    private final List<CloneInfo> items = new ArrayList<>();

    public CloneAdapter(Context context, Actions actions) {
        this.context = context;
        this.actions = actions;
    }

    public void setItems(List<CloneInfo> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id;
    }

    @Override
    public View getView(int position, View view, ViewGroup parent) {
        if (view == null) view = LayoutInflater.from(context).inflate(R.layout.cc_tile, parent, false);
        final CloneInfo clone = items.get(position);
        ((ImageView) view.findViewById(R.id.cc_icon)).setImageDrawable(AppIcons.of(context, clone));
        ((TextView) view.findViewById(R.id.cc_name)).setText(clone.appName);
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                actions.onOpen(clone);
            }
        });
        view.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                actions.onMenu(clone, v);
                return true;
            }
        });
        view.findViewById(R.id.cc_more).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                actions.onMenu(clone, v);
            }
        });
        return view;
    }
}

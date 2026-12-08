package com.example.stravana.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.model.Activity;
import com.example.stravana.model.GeoUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Past-activity rows: name, type, when, distance, duration and average speed. */
public class ActivityAdapter extends RecyclerView.Adapter<ActivityAdapter.Holder> {

    public interface Listener {
        void onClick(Activity activity);

        void onLongClick(Activity activity);
    }

    private final List<Activity> items = new ArrayList<>();
    private final Listener listener;
    private final SimpleDateFormat dateFormat =
            new SimpleDateFormat("EEE, d MMM · HH:mm", Locale.getDefault());

    public ActivityAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<Activity> activities) {
        items.clear();
        if (activities != null) items.addAll(activities);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_activity, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Activity a = items.get(position);

        h.name.setText(a.getName() != null ? a.getName() : a.getType().getLabel());
        if (a.getAttemptNumber() > 0) {
            h.meta.setText(String.format(Locale.US, "Attempt %d · %s · %s",
                    a.getAttemptNumber(), a.getType().getLabel(), dateFormat.format(new Date(a.getStartTime()))));
        } else {
            h.meta.setText(String.format(Locale.US, "%s · %s",
                    a.getType().getLabel(), dateFormat.format(new Date(a.getStartTime()))));
        }
        h.distance.setText(a.getDistanceLabel());
        h.duration.setText(a.getDurationLabel());
        h.speed.setText(String.format(Locale.US, "%.1f km/h",
                GeoUtils.mpsToKmh(a.getAverageSpeedMps())));

        int typeColor = Color.parseColor(a.getType().getColorHex());
        h.typeBar.setBackgroundTintList(ColorStateList.valueOf(
                Color.argb(0x26, Color.red(typeColor), Color.green(typeColor), Color.blue(typeColor))));
        if (h.typeIcon != null) h.typeIcon.setColorFilter(typeColor);

        h.itemView.setOnClickListener(v -> listener.onClick(a));
        h.itemView.setOnLongClickListener(v -> {
            listener.onLongClick(a);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View typeBar;
        final android.widget.ImageView typeIcon;
        final TextView name, meta, distance, duration, speed;

        Holder(@NonNull View itemView) {
            super(itemView);
            typeBar = itemView.findViewById(R.id.typeBar);
            typeIcon = itemView.findViewById(R.id.typeIcon);
            name = itemView.findViewById(R.id.activityName);
            meta = itemView.findViewById(R.id.activityMeta);
            distance = itemView.findViewById(R.id.activityDistance);
            duration = itemView.findViewById(R.id.activityDuration);
            speed = itemView.findViewById(R.id.activitySpeed);
        }
    }
}

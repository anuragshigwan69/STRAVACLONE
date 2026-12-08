package com.example.stravana.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Segment cards with a type filter and a live course-record line. */
public class SegmentAdapter extends RecyclerView.Adapter<SegmentAdapter.Holder> {

    public interface Listener {
        void onSegmentClick(Segment segment);

        void onRecordClick(Segment segment);
    }

    private final List<Segment> all = new ArrayList<>();
    private final List<Segment> visible = new ArrayList<>();
    private final Map<String, LeaderboardEntry> records = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private final Listener listener;
    private ActivityType filter;

    public SegmentAdapter(Listener listener) {
        this.listener = listener;
    }

    public void setSegments(List<Segment> segments) {
        all.clear();
        all.addAll(segments);
        applyFilter();
    }

    public void setFilter(ActivityType filter) {
        this.filter = filter;
        applyFilter();
    }

    public void setRecord(String segmentId, LeaderboardEntry best, int total) {
        records.put(segmentId, best);
        counts.put(segmentId, total);
        for (int i = 0; i < visible.size(); i++) {
            if (visible.get(i).getId().equals(segmentId)) {
                notifyItemChanged(i);
                return;
            }
        }
    }

    private void applyFilter() {
        visible.clear();
        for (Segment s : all) {
            if (filter == null || s.getType() == filter) {
                visible.add(s);
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_segment, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Segment s = visible.get(position);

        h.title.setText(s.getName());
        h.location.setText(s.getLocation());
        h.typeLabel.setText(String.format(Locale.US, "%s · %s",
                s.getType().getLabel().toUpperCase(Locale.US), s.getDistanceLabel()));
        h.dot.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor(s.getType().getColorHex())));

        LeaderboardEntry best = records.get(s.getId());
        Integer total = counts.get(s.getId());

        // The fastest row comes straight from heap.peek() - O(1) (only if completed).
        h.fastestTime.setText(best != null && best.isCompleted() ? best.getTimeLabel() : "--:--");
        h.leaderName.setText(best != null && best.isCompleted() ? best.getAthleteName() : "No completions yet");
        h.attempts.setText(total != null && total > 0
                ? total + (total == 1 ? " attempt" : " attempts") : "0 attempts");

        h.itemView.setOnClickListener(v -> listener.onSegmentClick(s));
    }

    @Override
    public int getItemCount() {
        return visible.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title, location, typeLabel, fastestTime, leaderName, attempts;
        final View dot;
        final ImageView chevron;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.segmentTitle);
            location = itemView.findViewById(R.id.segmentLocation);
            typeLabel = itemView.findViewById(R.id.typeLabel);
            fastestTime = itemView.findViewById(R.id.fastestTime);
            leaderName = itemView.findViewById(R.id.leaderName);
            attempts = itemView.findViewById(R.id.attemptCount);
            dot = itemView.findViewById(R.id.typeDot);
            chevron = itemView.findViewById(R.id.chevron);
        }
    }
}

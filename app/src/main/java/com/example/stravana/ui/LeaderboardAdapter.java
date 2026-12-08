package com.example.stravana.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.model.LeaderboardEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders the ordered list produced by the heap. Ordering arrives pre-sorted, so
 * this adapter does no comparison work at all - it only paints rows.
 */
public class LeaderboardAdapter extends RecyclerView.Adapter<LeaderboardAdapter.Holder> {

    public interface OnAthleteClickListener {
        void onAthleteClick(LeaderboardEntry entry);
    }

    private final List<LeaderboardEntry> rows = new ArrayList<>();
    private final OnAthleteClickListener athleteClickListener;

    public LeaderboardAdapter() {
        this(null);
    }

    public LeaderboardAdapter(OnAthleteClickListener athleteClickListener) {
        this.athleteClickListener = athleteClickListener;
    }

    public void submit(List<LeaderboardEntry> entries) {
        rows.clear();
        if (entries != null) rows.addAll(entries);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_leaderboard, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        LeaderboardEntry entry = rows.get(position);
        LeaderboardEntry best = (!rows.isEmpty() && rows.get(0).isCompleted()) ? rows.get(0) : null;
        Context context = h.itemView.getContext();

        h.name.setText(entry.getAthleteName());
        h.avatar.setText(entry.getAthleteInitials());
        h.time.setText(entry.getTimeLabel());

        if (entry.isCompleted()) {
            h.notCompletedTag.setVisibility(View.GONE);
            h.rank.setText(String.valueOf(position + 1));
            h.gap.setVisibility(View.VISIBLE);
            h.speedText.setVisibility(View.VISIBLE);
            h.speedText.setText(String.format(Locale.US, "Avg: %.1f km/h", entry.getAverageSpeedKmh()));

            // Gap to leader
            if (position == 0) {
                h.gap.setText("Course record");
                h.gap.setTextColor(ContextCompat.getColor(context, R.color.brand_orange));
                h.crown.setVisibility(View.VISIBLE);
            } else if (best != null) {
                long gapMs = entry.getElapsedMillis() - best.getElapsedMillis();
                long seconds = Math.max(0, gapMs / 1000L);
                h.gap.setText(seconds >= 60
                        ? String.format(Locale.US, "+%d:%02d", seconds / 60, seconds % 60)
                        : String.format(Locale.US, "+%ds", seconds));
                h.gap.setTextColor(ContextCompat.getColor(context, R.color.text_tertiary));
                h.crown.setVisibility(View.GONE);
            } else {
                h.gap.setText("");
                h.crown.setVisibility(View.GONE);
            }

            // Medal colours for the podium.
            int medal = 0;
            if (position == 0) medal = R.color.gold;
            else if (position == 1) medal = R.color.silver;
            else if (position == 2) medal = R.color.bronze;
            h.rank.setTextColor(medal != 0
                    ? ContextCompat.getColor(context, medal)
                    : ContextCompat.getColor(context, R.color.text_secondary));

        } else {
            // Not Completed: placed at bottom with distinct tag, avg speed, time taken
            h.notCompletedTag.setVisibility(View.VISIBLE);
            h.crown.setVisibility(View.GONE);
            h.gap.setVisibility(View.GONE);
            h.rank.setText("—");
            h.rank.setTextColor(ContextCompat.getColor(context, R.color.text_tertiary));

            h.speedText.setVisibility(View.VISIBLE);
            if (entry.getDistanceMeters() > 0) {
                String distStr = entry.getDistanceMeters() < 1000
                        ? String.format(Locale.US, "%.0f m", entry.getDistanceMeters())
                        : String.format(Locale.US, "%.2f km", entry.getDistanceMeters() / 1000.0);
                h.speedText.setText(String.format(Locale.US, "Avg: %.1f km/h · %s", entry.getAverageSpeedKmh(), distStr));
            } else {
                h.speedText.setText(String.format(Locale.US, "Avg: %.1f km/h", entry.getAverageSpeedKmh()));
            }
        }

        // Highlight the current user's row.
        if (entry.isCurrentUser()) {
            h.root.setBackgroundResource(R.drawable.bg_row_current_user);
            h.avatar.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.brand_orange)));
            h.name.setTypeface(null, android.graphics.Typeface.BOLD);
        } else {
            h.root.setBackgroundColor(Color.TRANSPARENT);
            h.avatar.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, R.color.surface_elevated)));
            h.name.setTypeface(null, android.graphics.Typeface.NORMAL);
        }

        h.itemView.setOnClickListener(v -> {
            if (athleteClickListener != null) {
                athleteClickListener.onAthleteClick(entry);
            }
        });
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View root;
        final TextView rank, avatar, name, gap, time, crown, notCompletedTag, speedText;

        Holder(@NonNull View itemView) {
            super(itemView);
            root = itemView.findViewById(R.id.rowRoot);
            rank = itemView.findViewById(R.id.rankText);
            avatar = itemView.findViewById(R.id.avatar);
            name = itemView.findViewById(R.id.athleteName);
            gap = itemView.findViewById(R.id.gapText);
            time = itemView.findViewById(R.id.timeText);
            crown = itemView.findViewById(R.id.crown);
            notCompletedTag = itemView.findViewById(R.id.notCompletedTag);
            speedText = itemView.findViewById(R.id.speedText);
        }
    }
}

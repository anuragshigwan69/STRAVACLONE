package com.example.stravana.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.model.Segment;

import java.util.List;

/** Bottom-sheet list: a "free activity" entry followed by every segment. */
public class SegmentPickerAdapter extends RecyclerView.Adapter<SegmentPickerAdapter.Holder> {

    public interface OnPick {
        void onPick(Object item);
    }

    private final List<Object> rows;
    private final OnPick onPick;

    public SegmentPickerAdapter(List<Object> rows, OnPick onPick) {
        this.rows = rows;
        this.onPick = onPick;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_segment_pick, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        Object row = rows.get(position);
        if (row instanceof Segment) {
            Segment s = (Segment) row;
            holder.title.setText(s.getName());
            holder.subtitle.setText(String.format("%s · %s · %s",
                    s.getType().getLabel(), s.getDistanceLabel(), s.getLocation()));
            holder.dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor(s.getType().getColorHex())));
        } else {
            holder.title.setText(R.string.free_ride);
            holder.subtitle.setText(R.string.free_ride_subtitle);
            holder.dot.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    android.graphics.Color.parseColor("#5F6368")));
        }
        holder.itemView.setOnClickListener(v -> onPick.onPick(row));
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView subtitle;
        final View dot;

        Holder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.title);
            subtitle = itemView.findViewById(R.id.subtitle);
            dot = itemView.findViewById(R.id.dot);
        }
    }
}

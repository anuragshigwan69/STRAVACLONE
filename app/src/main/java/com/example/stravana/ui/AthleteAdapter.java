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
import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.model.User;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Renders athlete rows in the Follow Network directory with O(1) graph relationship badges
 * and instant Follow/Following toggling.
 */
public class AthleteAdapter extends RecyclerView.Adapter<AthleteAdapter.Holder> {

    public interface Listener {
        void onAthleteClick(User athlete);
        void onFollowToggleClick(User athlete);
    }

    private final List<User> items = new ArrayList<>();
    private final Listener listener;
    private FollowGraph graph = new FollowGraph();
    private String currentUserId = "";

    public AthleteAdapter(Listener listener) {
        this.listener = listener;
    }

    public void submit(List<User> athletes, FollowGraph graph, String currentUserId) {
        items.clear();
        if (athletes != null) items.addAll(athletes);
        this.graph = graph != null ? graph : new FollowGraph();
        this.currentUserId = currentUserId != null ? currentUserId : "";
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_athlete, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        User u = items.get(position);
        Context ctx = h.itemView.getContext();

        String name = u.getName() != null && !u.getName().isEmpty() ? u.getName() : "Athlete";
        h.name.setText(name);
        h.avatar.setText(u.getInitials() != null && !u.getInitials().isEmpty()
                ? u.getInitials() : User.initialsOf(name));

        // O(1) directed graph checks
        boolean iFollow = graph.isFollowing(currentUserId, u.getId());
        boolean followsMe = graph.followsBack(currentUserId, u.getId());
        boolean mutual = iFollow && followsMe;
        int mutualCount = graph.getMutualFollows(currentUserId, u.getId()).size();

        String sport = u.getPrimarySport() != null ? u.getPrimarySport() : "RUNNING";
        String sportBadge;
        if ("CYCLING".equalsIgnoreCase(sport)) sportBadge = "🚴 Cycling";
        else if ("WALKING".equalsIgnoreCase(sport)) sportBadge = "🚶 Walking";
        else sportBadge = "🏃 Running";

        if (mutualCount > 0) {
            h.subtitle.setText(String.format(Locale.US, "%s · %d mutual %s",
                    sportBadge, mutualCount, mutualCount == 1 ? "follow" : "follows"));
        } else {
            int followers = graph.getFollowersCount(u.getId());
            h.subtitle.setText(String.format(Locale.US, "%s · %d %s",
                    sportBadge, followers, followers == 1 ? "follower" : "followers"));
        }

        if (mutual) {
            h.badge.setVisibility(View.VISIBLE);
            h.badge.setText("🤝 Mutual follow");
            h.badge.setTextColor(ContextCompat.getColor(ctx, R.color.brand_green));
            h.badge.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#262F9E44")));
        } else if (followsMe) {
            h.badge.setVisibility(View.VISIBLE);
            h.badge.setText("✓ Follows you back");
            h.badge.setTextColor(ContextCompat.getColor(ctx, R.color.brand_green));
            h.badge.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#262F9E44")));
        } else {
            h.badge.setVisibility(View.GONE);
        }

        if (iFollow) {
            h.followBtn.setText(R.string.following);
            h.followBtn.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.surface_elevated)));
            h.followBtn.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
            h.followBtn.setStrokeWidth(2);
            h.followBtn.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.divider)));
        } else {
            h.followBtn.setText(R.string.follow);
            h.followBtn.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(ctx, R.color.brand_orange)));
            h.followBtn.setTextColor(ContextCompat.getColor(ctx, R.color.white));
            h.followBtn.setStrokeWidth(0);
        }

        h.itemView.setOnClickListener(v -> listener.onAthleteClick(u));
        h.followBtn.setOnClickListener(v -> listener.onFollowToggleClick(u));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final TextView avatar, name, subtitle, badge;
        final MaterialButton followBtn;

        Holder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.athleteAvatar);
            name = itemView.findViewById(R.id.athleteName);
            subtitle = itemView.findViewById(R.id.athleteSubtitle);
            badge = itemView.findViewById(R.id.relationshipBadge);
            followBtn = itemView.findViewById(R.id.btnFollowToggle);
        }
    }
}

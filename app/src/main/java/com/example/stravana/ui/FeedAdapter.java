package com.example.stravana.ui;

import android.content.Context;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.FirebaseRepository;
import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.User;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Adapter for the dynamic Strava-style Social Activity Feed.
 * Displays activities from friends with live stats, segment pills, and kudos interactions.
 */
public class FeedAdapter extends RecyclerView.Adapter<FeedAdapter.FeedViewHolder> {

    public interface OnKudosClickListener {
        void onKudosClicked(Activity activity, int position);
    }

    public interface OnAthleteClickListener {
        void onAthleteClicked(Activity activity);
    }

    private final List<Activity> activities = new ArrayList<>();
    private final OnKudosClickListener kudosListener;
    private final OnAthleteClickListener athleteListener;

    public FeedAdapter(OnKudosClickListener kudosListener) {
        this(kudosListener, null);
    }

    public FeedAdapter(OnKudosClickListener kudosListener, OnAthleteClickListener athleteListener) {
        this.kudosListener = kudosListener;
        this.athleteListener = athleteListener;
    }

    public void submitList(List<Activity> list) {
        activities.clear();
        if (list != null) {
            activities.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public FeedViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_feed_activity, parent, false);
        return new FeedViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull FeedViewHolder holder, int position) {
        Activity item = activities.get(position);
        holder.bind(item, kudosListener, athleteListener, position);
    }

    @Override
    public int getItemCount() {
        return activities.size();
    }

    static class FeedViewHolder extends RecyclerView.ViewHolder {

        private final TextView avatar;
        private final TextView name;
        private final TextView timeAgo;
        private final TextView typeBadge;
        private final View challengeBadgePill;
        private final TextView challengeTagText;
        private final TextView title;
        private final TextView segmentBadge;
        private final TextView distance;
        private final TextView paceLabel;
        private final TextView pace;
        private final TextView duration;
        private final MaterialButton btnKudos;
        private final TextView syncStatus;

        FeedViewHolder(@NonNull View itemView) {
            super(itemView);
            avatar = itemView.findViewById(R.id.athleteAvatar);
            name = itemView.findViewById(R.id.athleteName);
            timeAgo = itemView.findViewById(R.id.activityTimeAgo);
            typeBadge = itemView.findViewById(R.id.activityTypeBadge);
            challengeBadgePill = itemView.findViewById(R.id.challengeBadgePill);
            challengeTagText = itemView.findViewById(R.id.challengeTagText);
            title = itemView.findViewById(R.id.activityTitle);
            segmentBadge = itemView.findViewById(R.id.segmentBadge);
            distance = itemView.findViewById(R.id.statDistance);
            paceLabel = itemView.findViewById(R.id.statPaceLabel);
            pace = itemView.findViewById(R.id.statPace);
            duration = itemView.findViewById(R.id.statTime);
            btnKudos = itemView.findViewById(R.id.btnKudos);
            syncStatus = itemView.findViewById(R.id.syncStatus);
        }

        void bind(Activity activity, OnKudosClickListener listener, OnAthleteClickListener athleteListener, int position) {
            Context context = itemView.getContext();

            // 1. Athlete Initials and Name
            String athleteName = activity.getUserName();
            if (athleteName == null || athleteName.isEmpty()) {
                athleteName = "Athlete";
            }
            name.setText(athleteName);

            String initials = activity.getUserInitials();
            if (initials == null || initials.isEmpty()) {
                initials = User.initialsOf(athleteName);
            }
            avatar.setText(initials);

            View.OnClickListener openProfile = v -> {
                if (athleteListener != null) {
                    athleteListener.onAthleteClicked(activity);
                }
            };
            avatar.setOnClickListener(openProfile);
            name.setOnClickListener(openProfile);

            // 2. Relative Timestamp
            long time = activity.getStartTime() > 0 ? activity.getStartTime() : activity.getEndTime();
            if (time > 0) {
                CharSequence relative = DateUtils.getRelativeTimeSpanString(
                        time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
                timeAgo.setText(relative);
            } else {
                timeAgo.setText("Recently");
            }

            // 3. Activity Type Badge
            ActivityType type = activity.getType() != null ? activity.getType() : ActivityType.RUNNING;
            String typeEmoji;
            switch (type) {
                case CYCLING:
                    typeEmoji = "🚴 Cycling";
                    break;
                case WALKING:
                    typeEmoji = "🚶 Walking";
                    break;
                case RUNNING:
                default:
                    typeEmoji = "🏃 Running";
                    break;
            }
            typeBadge.setText(typeEmoji);
            paceLabel.setText(R.string.avg_speed);

            // Challenge Tag & Attempt handling
            boolean isChallenge = activity.isChallenge();
            int attempt = activity.getAttemptNumber();

            if (isChallenge) {
                challengeBadgePill.setVisibility(View.VISIBLE);
                if (attempt > 0) {
                    challengeTagText.setText(String.format(Locale.US, "🏆 CHALLENGE ATTEMPT #%d", attempt));
                } else {
                    challengeTagText.setText("🏆 CHALLENGE ATTEMPT");
                }
            } else {
                challengeBadgePill.setVisibility(View.GONE);
            }

            // 4. Activity Title
            if (activity.getSegmentName() != null && !activity.getSegmentName().trim().isEmpty()) {
                title.setText(activity.getSegmentName());
            } else {
                title.setText(activity.getName() != null ? activity.getName() : "Workout");
            }

            // 5. Segment Badge
            if (activity.getSegmentName() != null && !activity.getSegmentName().isEmpty()) {
                segmentBadge.setVisibility(View.VISIBLE);
                if (attempt > 0) {
                    segmentBadge.setText(String.format(Locale.US, "⚡ Attempt #%d · %s", attempt, activity.getSegmentName()));
                } else {
                    segmentBadge.setText("⚡ " + activity.getSegmentName());
                }
            } else if (activity.getSegmentId() != null && !activity.getSegmentId().isEmpty()) {
                segmentBadge.setVisibility(View.VISIBLE);
                segmentBadge.setText("⚡ Segment Attempt");
            } else {
                segmentBadge.setVisibility(View.GONE);
            }

            // 6. Strava Stats Grid
            distance.setText(activity.getDistanceLabel());
            pace.setText(String.format(Locale.US, "%.1f km/h", activity.getAverageSpeedKmh()));
            duration.setText(activity.getDurationLabel());

            // 7. Kudos Button
            int kudos = activity.getKudosCount();
            btnKudos.setText(kudos > 0 ? String.format(Locale.US, "👏 %d Kudos", kudos) : "👏 Give Kudos");

            btnKudos.setOnClickListener(v -> {
                // Animate button
                v.animate().scaleX(1.2f).scaleY(1.2f).setDuration(120).withEndAction(() ->
                        v.animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()).start();

                activity.setKudosCount(activity.getKudosCount() + 1);
                btnKudos.setText(String.format(Locale.US, "👏 %d Kudos", activity.getKudosCount()));

                if (listener != null) {
                    listener.onKudosClicked(activity, position);
                }
            });

            // 8. Cloud status
            syncStatus.setText(activity.getFirebaseId() != null ? "☁️ Cloud Synced" : "📱 Local");
        }
    }
}

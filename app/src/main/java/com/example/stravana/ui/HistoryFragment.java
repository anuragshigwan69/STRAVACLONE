package com.example.stravana.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.data.UserManager;
import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.User;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Personal profile and history screen ("You" tab).
 * Shows ONLY your personal recorded workouts, lifetime totals, and verified body metrics (Age, Height, Weight, BMI).
 */
public class HistoryFragment extends Fragment {

    private ActivityAdapter adapter;
    private View emptyState;
    private TextView totalDistance, totalTime, totalCount;
    private TextView userProfileAvatar, userProfileName;
    private TextView statAge, statHeight, statWeight, statBmi, statBmiCategory, userProfileSubtitle;
    private TextView followNetworkSummaryText;
    private View followNetworkCard;
    private MaterialButton btnEditProfile;
    private TextView btnLogout;
    private AppRepository.FollowNetworkHandle networkHandle;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        userProfileAvatar = view.findViewById(R.id.userProfileAvatar);
        userProfileName = view.findViewById(R.id.userProfileName);
        btnEditProfile = view.findViewById(R.id.btnEditProfile);
        btnLogout = view.findViewById(R.id.btnLogout);

        statAge = view.findViewById(R.id.statAge);
        statHeight = view.findViewById(R.id.statHeight);
        statWeight = view.findViewById(R.id.statWeight);
        statBmi = view.findViewById(R.id.statBmi);
        statBmiCategory = view.findViewById(R.id.statBmiCategory);
        userProfileSubtitle = view.findViewById(R.id.userProfileSubtitle);
        followNetworkCard = view.findViewById(R.id.followNetworkCard);
        followNetworkSummaryText = view.findViewById(R.id.followNetworkSummaryText);

        emptyState = view.findViewById(R.id.emptyState);
        totalDistance = view.findViewById(R.id.totalDistance);
        totalTime = view.findViewById(R.id.totalTime);
        totalCount = view.findViewById(R.id.totalCount);

        RecyclerView list = view.findViewById(R.id.activityList);
        adapter = new ActivityAdapter(new ActivityAdapter.Listener() {
            @Override
            public void onClick(Activity activity) {
                openActivityTrackTrimmer(activity);
            }

            @Override
            public void onLongClick(Activity activity) {
                confirmDelete(activity);
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        updateProfileDisplay();

        // Hidden demo tools: long-press your avatar to add or clear sample athletes and workouts.
        userProfileAvatar.setOnLongClickListener(v -> {
            showDemoDataDialog();
            return true;
        });

        followNetworkCard.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openFollowNetwork();
            }
        });

        btnEditProfile.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            startActivity(intent);
        });

        btnLogout.setOnClickListener(v -> confirmLogout());

        AppRepository repo = AppRepository.get(requireContext());

        repo.observeActivities().observe(getViewLifecycleOwner(), activities -> {
            List<Activity> safe = activities == null ? new ArrayList<>() : activities;
            adapter.submit(safe);
            emptyState.setVisibility(safe.isEmpty() ? View.VISIBLE : View.GONE);
            totalCount.setText(String.valueOf(safe.size()));

            double meters = 0;
            long millis = 0;
            for (Activity a : safe) {
                meters += a.getDistanceMeters();
                millis += a.getDurationMillis();
            }
            totalDistance.setText(String.format(Locale.US, "%.1f km", meters / 1000.0));
            totalTime.setText(LeaderboardEntry.formatDuration(millis));
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (networkHandle == null && getContext() != null) {
            networkHandle = AppRepository.get(requireContext()).observeFollowNetwork(snapshot -> {
                if (!isAdded() || followNetworkSummaryText == null) return;
                FollowGraph graph = snapshot.getGraph();
                User me = UserManager.getCurrentUser();
                String myId = me != null && me.getId() != null ? me.getId() : "";
                int following = graph.getFollowingCount(myId);
                int followers = graph.getFollowersCount(myId);
                int mutuals = graph.getBidirectionalFollows(myId).size();
                followNetworkSummaryText.setText(String.format(Locale.US,
                        "%d following · %d followers · %d mutual", following, followers, mutuals));
            });
        }
    }

    @Override
    public void onStop() {
        if (networkHandle != null) {
            networkHandle.remove();
            networkHandle = null;
        }
        super.onStop();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateProfileDisplay();
    }

    private void openActivityTrackTrimmer(Activity activity) {
        AppRepository.get(requireContext()).loadRoute(activity.getId(), points -> {
            if (!isAdded()) return;
            if (points == null || points.size() < 2) {
                Toast.makeText(requireContext(),
                        "No GPS track saved for this activity. Long-press to delete, or use Draw Route to build a route.",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openTrackTrimmer(activity.getId());
            }
        });
    }

    private void updateProfileDisplay() {
        User user = UserManager.getCurrentUser();
        userProfileName.setText(user.getName());
        userProfileAvatar.setText(user.getInitials());
        UiKit.styleAvatar(userProfileAvatar, user.getId());
        if (userProfileSubtitle != null) {
            ActivityType sport = ActivityType.fromName(user.getPrimarySport());
            userProfileSubtitle.setText(sport.getLabel() + " · Stravana athlete");
        }

        statAge.setText(user.getAge() > 0 ? user.getAge() + " yrs" : "--");
        statHeight.setText(user.getHeightCm() > 0 ? String.format(Locale.US, "%.0f cm", user.getHeightCm()) : "--");
        statWeight.setText(user.getWeightKg() > 0 ? String.format(Locale.US, "%.0f kg", user.getWeightKg()) : "--");
        String bmiCategory = user.getBmiCategory();
        if (bmiCategory == null) {
            statBmi.setText("--");
            statBmiCategory.setText("BMI");
            statBmi.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        } else {
            statBmi.setText(String.format(Locale.US, "%.1f", user.getBmi()));
            statBmiCategory.setText("BMI " + bmiCategory);
            int color = "Normal".equals(bmiCategory) ? R.color.brand_green
                    : "Obese".equals(bmiCategory) ? R.color.danger : R.color.brand_amber;
            statBmi.setTextColor(ContextCompat.getColor(requireContext(), color));
        }
    }

    private void showDemoDataDialog() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Demo data")
                .setMessage("Add 7 sample athletes with workouts, segment results (finished and unfinished) "
                        + "and follow connections, including some with you. Everything is synced to the cloud "
                        + "and can be removed again from here.")
                .setNeutralButton("Cancel", null)
                .setNegativeButton("Remove", (d, w) -> runDemoAction(false))
                .setPositiveButton("Load", (d, w) -> runDemoAction(true))
                .show();
    }

    private void runDemoAction(boolean load) {
        Toast.makeText(requireContext(), load ? "Loading demo data…" : "Removing demo data…",
                Toast.LENGTH_SHORT).show();
        com.example.stravana.data.DemoData.Done done = (ok, message) -> {
            if (!isAdded()) return;
            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
        };
        if (load) {
            com.example.stravana.data.DemoData.load(requireContext(), done);
        } else {
            com.example.stravana.data.DemoData.remove(requireContext(), done);
        }
    }

    private void confirmLogout() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Switch Athlete Profile")
                .setMessage("Are you sure you want to switch or log into another athlete account?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Switch", (d, w) -> {
                    UserManager.logout();
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    if (getActivity() != null) {
                        getActivity().finish();
                    }
                })
                .show();
    }

    private void confirmDelete(Activity activity) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_activity)
                .setMessage(activity.getName() + " — " + activity.getDistanceLabel())
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        AppRepository.get(requireContext()).deleteActivity(activity, null))
                .show();
    }
}

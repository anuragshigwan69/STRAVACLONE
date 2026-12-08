package com.example.stravana.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.data.FirebaseRepository;
import com.example.stravana.data.UserManager;
import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.model.Activity;
import com.example.stravana.model.User;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Strava-style Social Activity Feed.
 * Displays dynamic, 100% real-time activities from you and your friends via Firebase Cloud Firestore,
 * with O(1) Directed Graph filtering for followed athletes.
 */
public class FeedFragment extends Fragment {

    private FeedAdapter adapter;
    private SwipeRefreshLayout swipeRefresh;
    private View emptyState;
    private TextView cloudStatusBadge, activeUserAvatar, activeUserName, followNetworkBadgeText;
    private View btnActiveUser, btnFollowNetwork;

    private ListenerRegistration feedRegistration;
    private AppRepository.FollowNetworkHandle networkHandle;
    private final List<Activity> allFeedActivities = new ArrayList<>();
    private FollowGraph currentGraph = new FollowGraph();
    private boolean followingOnly = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_feed, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        cloudStatusBadge = view.findViewById(R.id.cloudStatusBadge);
        activeUserAvatar = view.findViewById(R.id.activeUserAvatar);
        activeUserName = view.findViewById(R.id.activeUserName);
        btnActiveUser = view.findViewById(R.id.btnActiveUser);
        btnFollowNetwork = view.findViewById(R.id.btnFollowNetwork);
        followNetworkBadgeText = view.findViewById(R.id.followNetworkBadgeText);
        ChipGroup feedFilterGroup = view.findViewById(R.id.feedFilterGroup);
        swipeRefresh = view.findViewById(R.id.swipeRefresh);
        emptyState = view.findViewById(R.id.emptyState);

        RecyclerView recyclerView = view.findViewById(R.id.feedRecyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        adapter = new FeedAdapter(
                (activity, position) -> {
                    if (activity.getFirebaseId() != null) {
                        FirebaseRepository.get(requireContext()).giveKudos(activity.getFirebaseId(), null);
                    }
                },
                activity -> {
                    if (getActivity() instanceof MainActivity && activity.getUserId() != null && !activity.getUserId().isEmpty()) {
                        ((MainActivity) getActivity()).openAthleteProfile(
                                activity.getUserId(), activity.getUserName(), activity.getUserInitials());
                    }
                }
        );
        recyclerView.setAdapter(adapter);

        updateActiveUserDisplay();

        btnActiveUser.setOnClickListener(v -> {
            startActivity(new android.content.Intent(requireContext(), LoginActivity.class));
        });

        btnFollowNetwork.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openFollowNetwork();
            }
        });

        feedFilterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            followingOnly = !checkedIds.isEmpty() && checkedIds.get(0) == R.id.chipFeedFollowing;
            renderFeed();
        });

        swipeRefresh.setColorSchemeResources(R.color.brand_orange);
        swipeRefresh.setOnRefreshListener(() -> {
            FirebaseRepository.get(requireContext()).initCloud(() -> {
                if (isAdded()) {
                    swipeRefresh.setRefreshing(false);
                }
            });
        });

        // Initialize cloud (cleans legacy fake data & ensures segments exist)
        FirebaseRepository.get(requireContext()).initCloud(null);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateActiveUserDisplay();
    }

    private void updateActiveUserDisplay() {
        try {
            User current = UserManager.getCurrentUser();
            if (activeUserName != null) {
                activeUserName.setText(current != null && current.getName() != null ? current.getName() : "Athlete");
            }
            if (activeUserAvatar != null) {
                activeUserAvatar.setText(current != null && current.getInitials() != null ? current.getInitials() : "AT");
                UiKit.styleAvatar(activeUserAvatar, current != null ? current.getId() : null);
            }
        } catch (Exception e) {
            android.util.Log.e("FeedFragment", "User display error: " + e.getMessage());
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        startListeningToFeed();
    }

    @Override
    public void onStop() {
        stopListeningToFeed();
        super.onStop();
    }

    private void startListeningToFeed() {
        if (feedRegistration == null) {
            FirebaseRepository repo = FirebaseRepository.get(requireContext());
            feedRegistration = repo.listenToFriendsFeed(new FirebaseRepository.FeedListener() {
                @Override
                public void onFeedUpdated(List<Activity> activities) {
                    if (!isAdded()) return;
                    swipeRefresh.setRefreshing(false);
                    allFeedActivities.clear();
                    if (activities != null) allFeedActivities.addAll(activities);
                    renderFeed();
                    setCloudStatus(true);
                }

                @Override
                public void onError(Exception e) {
                    if (!isAdded()) return;
                    swipeRefresh.setRefreshing(false);
                    setCloudStatus(false);
                }
            });
        }

        if (networkHandle == null) {
            networkHandle = AppRepository.get(requireContext()).observeFollowNetwork(snapshot -> {
                if (!isAdded()) return;
                currentGraph = snapshot.getGraph();
                User me = UserManager.getCurrentUser();
                String myId = me != null && me.getId() != null ? me.getId() : "";
                int followingCount = currentGraph.getFollowingCount(myId);
                if (followNetworkBadgeText != null) {
                    followNetworkBadgeText.setText(followingCount > 0
                            ? String.format(Locale.US, "Network · %d", followingCount)
                            : "Network");
                }
                if (followingOnly) {
                    renderFeed();
                }
            });
        }
    }

    private void renderFeed() {
        if (!isAdded()) return;
        User me = UserManager.getCurrentUser();
        String myId = me != null && me.getId() != null ? me.getId() : "";

        List<Activity> visible;
        if (!followingOnly) {
            visible = new ArrayList<>(allFeedActivities);
        } else {
            visible = new ArrayList<>();
            for (Activity act : allFeedActivities) {
                String uid = act.getUserId();
                if (uid != null && (uid.equals(myId) || currentGraph.isFollowing(myId, uid))) {
                    visible.add(act);
                }
            }
        }
        adapter.submitList(visible);
        emptyState.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void stopListeningToFeed() {
        if (feedRegistration != null) {
            feedRegistration.remove();
            feedRegistration = null;
        }
        if (networkHandle != null) {
            networkHandle.remove();
            networkHandle = null;
        }
    }

    private void setCloudStatus(boolean live) {
        if (cloudStatusBadge == null) return;
        int color = androidx.core.content.ContextCompat.getColor(requireContext(),
                live ? R.color.brand_green : R.color.brand_amber);
        int tint = androidx.core.content.ContextCompat.getColor(requireContext(),
                live ? R.color.tint_green : R.color.tint_amber);
        cloudStatusBadge.setText(live ? "Live" : "Offline");
        cloudStatusBadge.setTextColor(color);
        androidx.core.view.ViewCompat.setBackgroundTintList(cloudStatusBadge,
                android.content.res.ColorStateList.valueOf(tint));
        android.graphics.drawable.Drawable[] d = cloudStatusBadge.getCompoundDrawablesRelative();
        if (d[0] != null) d[0].mutate().setTint(color);
    }
}

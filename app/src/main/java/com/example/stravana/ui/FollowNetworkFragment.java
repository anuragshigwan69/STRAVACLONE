package com.example.stravana.ui;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.data.UserManager;
import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.model.User;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Interactive Follow Network browser powered by {@link FollowGraph} (Directed Graph with
 * Adjacency Lists and Hash-Indexed Nodes).
 */
public class FollowNetworkFragment extends Fragment {

    private enum FilterTab { DISCOVER, FOLLOWING, FOLLOWERS, MUTUALS }

    private AthleteAdapter adapter;
    private TextView graphStatsPill, followingCountText, followersCountText, mutualCountText, emptyState;
    private EditText searchInput;

    private AppRepository.FollowNetworkHandle networkHandle;
    private AppRepository.FollowNetworkSnapshot latestSnapshot;
    private FilterTab currentTab = FilterTab.DISCOVER;
    private String searchQuery = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_follow_network, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        View backButton = view.findViewById(R.id.backButton);
        graphStatsPill = view.findViewById(R.id.graphStatsPill);
        followingCountText = view.findViewById(R.id.followingCountText);
        followersCountText = view.findViewById(R.id.followersCountText);
        mutualCountText = view.findViewById(R.id.mutualCountText);
        emptyState = view.findViewById(R.id.emptyState);
        searchInput = view.findViewById(R.id.searchAthletesInput);
        ChipGroup filterGroup = view.findViewById(R.id.networkFilterGroup);
        RecyclerView list = view.findViewById(R.id.athleteList);

        backButton.setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            }
        });

        adapter = new AthleteAdapter(new AthleteAdapter.Listener() {
            @Override
            public void onAthleteClick(User athlete) {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openAthleteProfile(
                            athlete.getId(), athlete.getName(), athlete.getInitials());
                }
            }

            @Override
            public void onFollowToggleClick(User athlete) {
                AppRepository.get(requireContext()).toggleFollow(athlete.getId(), nowFollowing -> {
                    if (isAdded()) {
                        applyFilterAndBind();
                    }
                });
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipFollowing) currentTab = FilterTab.FOLLOWING;
            else if (id == R.id.chipFollowers) currentTab = FilterTab.FOLLOWERS;
            else if (id == R.id.chipMutuals) currentTab = FilterTab.MUTUALS;
            else currentTab = FilterTab.DISCOVER;
            applyFilterAndBind();
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
                applyFilterAndBind();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (networkHandle == null && getContext() != null) {
            networkHandle = AppRepository.get(requireContext()).observeFollowNetwork(snapshot -> {
                if (!isAdded()) return;
                latestSnapshot = snapshot;
                applyFilterAndBind();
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

    private void applyFilterAndBind() {
        if (!isAdded() || latestSnapshot == null) return;

        User me = UserManager.getCurrentUser();
        String myId = me != null && me.getId() != null ? me.getId() : "";
        FollowGraph graph = latestSnapshot.getGraph();

        int followingCount = graph.getFollowingCount(myId);
        int followersCount = graph.getFollowersCount(myId);
        int mutualCount = graph.getBidirectionalFollows(myId).size();

        followingCountText.setText(String.valueOf(followingCount));
        followersCountText.setText(String.valueOf(followersCount));
        mutualCountText.setText(String.valueOf(mutualCount));
        graphStatsPill.setText(String.format(Locale.US, "%d %s",
                graph.getVertexCount(), graph.getVertexCount() == 1 ? "athlete" : "athletes"));

        List<User> filtered = new ArrayList<>();
        for (User u : latestSnapshot.getAthletes()) {
            if (u.getId() == null || u.getId().equals(myId)) continue;

            if (!searchQuery.isEmpty()) {
                String n = u.getName() != null ? u.getName().toLowerCase(Locale.US) : "";
                if (!n.contains(searchQuery)) continue;
            }

            boolean matchesTab;
            switch (currentTab) {
                case FOLLOWING:
                    matchesTab = graph.isFollowing(myId, u.getId());
                    break;
                case FOLLOWERS:
                    matchesTab = graph.followsBack(myId, u.getId());
                    break;
                case MUTUALS:
                    matchesTab = graph.isMutualFollow(myId, u.getId());
                    break;
                case DISCOVER:
                default:
                    matchesTab = true;
                    break;
            }
            if (matchesTab) {
                filtered.add(u);
            }
        }

        adapter.submit(filtered, graph, myId);
        if (filtered.isEmpty()) {
            emptyState.setVisibility(View.VISIBLE);
            switch (currentTab) {
                case FOLLOWING:
                    emptyState.setText("You are not following anyone yet. Switch to Discover to follow athletes.");
                    break;
                case FOLLOWERS:
                    emptyState.setText("No followers yet. Share workouts on Stravana to grow your network.");
                    break;
                case MUTUALS:
                    emptyState.setText("No mutual follows yet — mutual follows appear when both athletes follow each other.");
                    break;
                default:
                    emptyState.setText("No other athletes found yet. Athletes appear here automatically as they join Stravana or post workouts.");
                    break;
            }
        } else {
            emptyState.setVisibility(View.GONE);
        }
    }
}

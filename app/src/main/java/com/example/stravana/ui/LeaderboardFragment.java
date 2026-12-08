package com.example.stravana.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;
import java.util.Locale;

/**
 * Segment leaderboard ranked by the custom Max-Heap.
 *
 * <p>The whole list is produced by {@link com.example.stravana.data.AppRepository#loadLeaderboard},
 * which pushes every stored result into a {@link com.example.stravana.datastructures.LeaderboardEngine}.
 * The course record in the header comes from a single {@code peek()} (O(1)); the
 * rows come from {@code topK()} (O(k log n)).
 */
public class LeaderboardFragment extends Fragment {

    private static final String ARG_ID = "segment_id";
    private static final String ARG_NAME = "segment_name";
    private static final int TOP_K = 100;

    private String segmentId;
    private String segmentName;

    private TextView title, subtitle, topLabel, crTime, crHolder, userRank, userRankDetail, emptyState;
    private LeaderboardAdapter adapter;
    private com.google.firebase.firestore.ListenerRegistration liveRegistration;
    private Segment currentSegment;

    public static LeaderboardFragment newInstance(String segmentId, String segmentName) {
        LeaderboardFragment f = new LeaderboardFragment();
        Bundle args = new Bundle();
        args.putString(ARG_ID, segmentId);
        args.putString(ARG_NAME, segmentName);
        f.setArguments(args);
        return f;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            segmentId = getArguments().getString(ARG_ID);
            segmentName = getArguments().getString(ARG_NAME);
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_leaderboard, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        View back = view.findViewById(R.id.backButton);
        title = view.findViewById(R.id.segmentTitle);
        subtitle = view.findViewById(R.id.segmentSubtitle);
        topLabel = view.findViewById(R.id.topLabel);
        crTime = view.findViewById(R.id.crTime);
        crHolder = view.findViewById(R.id.crHolder);
        userRank = view.findViewById(R.id.userRank);
        userRankDetail = view.findViewById(R.id.userRankDetail);
        emptyState = view.findViewById(R.id.emptyState);
        MaterialButton recordButton = view.findViewById(R.id.recordButton);

        back.setOnClickListener(v -> {
            if (getParentFragmentManager().getBackStackEntryCount() > 0) {
                getParentFragmentManager().popBackStack();
            }
        });

        title.setText(segmentName);

        RecyclerView list = view.findViewById(R.id.leaderboardList);
        adapter = new LeaderboardAdapter(entry -> {
            if (getActivity() instanceof MainActivity && entry.getUserId() != null && !entry.getUserId().trim().isEmpty()) {
                ((MainActivity) getActivity()).openAthleteProfile(
                        entry.getUserId(), entry.getAthleteName(), entry.getAthleteInitials());
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        recordButton.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                MainActivity activity = (MainActivity) getActivity();
                activity.startRecordingForSegment(segmentId, segmentName, currentSegment != null ? currentSegment.getType() : null);
            }
        });

        AppRepository.get(requireContext()).loadSegment(segmentId, segment -> {
            if (segment != null && isAdded()) {
                currentSegment = segment;
                subtitle.setText(String.format(Locale.US, "%s · %s · %s",
                        segment.getType().getLabel().toUpperCase(Locale.US),
                        segment.getDistanceLabel(),
                        segment.getLocation()));
            }
        });

        refresh();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (liveRegistration == null && getContext() != null && segmentId != null) {
            liveRegistration = AppRepository.get(requireContext()).observeLiveLeaderboard(segmentId, TOP_K, this::bind);
        }
    }

    @Override
    public void onStop() {
        if (liveRegistration != null) {
            liveRegistration.remove();
            liveRegistration = null;
        }
        super.onStop();
    }

    private void refresh() {
        AppRepository.get(requireContext()).loadLeaderboard(segmentId, TOP_K, this::bind);
    }

    private void bind(AppRepository.LeaderboardResult result) {
        if (!isAdded()) return;

        // Course record: O(1) peek at the heap root (only for completed challenges).
        LeaderboardEntry best = result.getFastest();
        if (best != null && best.isCompleted()) {
            crTime.setText(best.getTimeLabel());
            crHolder.setText(best.getAthleteName());
        } else {
            crTime.setText("--:--");
            crHolder.setText("No completions yet");
        }

        List<LeaderboardEntry> rows = result.getTop();
        adapter.submit(rows);
        emptyState.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);

        int completedCount = 0;
        for (LeaderboardEntry e : rows) {
            if (e.isCompleted()) completedCount++;
        }
        topLabel.setText(String.format(Locale.US, "%d completed · %d attempts",
                completedCount, result.getTotal()));

        int rank = result.getUserRank();
        if (rank > 0) {
            userRank.setText("#" + rank);
            LeaderboardEntry mine = findCurrentUser(rows);
            if (mine != null && best != null && best != mine) {
                long gap = mine.getElapsedMillis() - best.getElapsedMillis();
                userRankDetail.setText(String.format(Locale.US, "+%ds behind CR", Math.max(0, gap / 1000L)));
            } else if (mine == best) {
                userRankDetail.setText("You hold the CR");
            } else {
                userRankDetail.setText("Personal best");
            }
        } else {
            userRank.setText("—");
            LeaderboardEntry mine = findCurrentUser(rows);
            if (mine != null) {
                userRankDetail.setText("Challenge not completed");
            } else {
                userRankDetail.setText(R.string.not_ranked);
            }
        }
    }

    private LeaderboardEntry findCurrentUser(List<LeaderboardEntry> rows) {
        LeaderboardEntry fastestCompleted = null;
        LeaderboardEntry anyAttempt = null;
        for (LeaderboardEntry e : rows) {
            if (e.isCurrentUser()) {
                if (anyAttempt == null) anyAttempt = e;
                if (e.isCompleted()) {
                    if (fastestCompleted == null || e.getElapsedMillis() < fastestCompleted.getElapsedMillis()) {
                        fastestCompleted = e;
                    }
                }
            }
        }
        return fastestCompleted != null ? fastestCompleted : anyAttempt;
    }

    @Override
    public void onDestroyView() {
        if (liveRegistration != null) {
            liveRegistration.remove();
            liveRegistration = null;
        }
        super.onDestroyView();
    }
}

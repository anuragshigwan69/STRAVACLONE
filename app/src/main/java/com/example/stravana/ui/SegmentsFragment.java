package com.example.stravana.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.Segment;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

/**
 * Browse segments. Each card already shows the course record, which is read with
 * a single O(1) {@code heap.peek()} on the leaderboard engine.
 */
public class SegmentsFragment extends Fragment {

    private SegmentAdapter adapter;
    private View emptyState;
    private ActivityType filter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_segments, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RecyclerView list = view.findViewById(R.id.segmentList);
        emptyState = view.findViewById(R.id.emptyState);
        ChipGroup filters = view.findViewById(R.id.filterGroup);
        View btnCreateCustomRoute = view.findViewById(R.id.btnCreateCustomRoute);

        btnCreateCustomRoute.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).openRouteBuilder();
            }
        });

        adapter = new SegmentAdapter(new SegmentAdapter.Listener() {
            @Override
            public void onSegmentClick(Segment segment) {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openLeaderboard(segment.getId(), segment.getName());
                }
            }

            @Override
            public void onRecordClick(Segment segment) {
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).startRecordingForSegment(segment.getId(), segment.getName(), segment.getType());
                }
            }
        });
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        filters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                filter = null;
            } else {
                int id = checkedIds.get(0);
                if (id == R.id.chipRunning) filter = ActivityType.RUNNING;
                else if (id == R.id.chipCycling) filter = ActivityType.CYCLING;
                else if (id == R.id.chipWalking) filter = ActivityType.WALKING;
                else filter = null;
            }
            adapter.setFilter(filter);
            emptyState.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        });

        AppRepository.get(requireContext()).observeSegments()
                .observe(getViewLifecycleOwner(),segments -> {
                    adapter.setSegments(segments == null ? new ArrayList<>() : segments);
                    emptyState.setVisibility(adapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
                    loadRecords(segments);
                });
    }

    private final List<ListenerRegistration> segmentListeners = new ArrayList<>();

    /** Loads the fastest entry per segment so cards can display the CR and live attempt count. */
    private void loadRecords(List<Segment> segments) {
        if (segments == null) return;
        for (ListenerRegistration reg : segmentListeners) {
            reg.remove();
        }
        segmentListeners.clear();
        AppRepository repo = AppRepository.get(requireContext());
        for (Segment s : segments) {
            ListenerRegistration reg = repo.observeLiveLeaderboard(s.getId(), 1, result -> {
                if (isAdded()) {
                    adapter.setRecord(s.getId(), result.getFastest(), result.getTotal());
                }
            });
            segmentListeners.add(reg);
        }
    }

    @Override
    public void onDestroyView() {
        for (ListenerRegistration reg : segmentListeners) {
            reg.remove();
        }
        segmentListeners.clear();
        super.onDestroyView();
    }
}

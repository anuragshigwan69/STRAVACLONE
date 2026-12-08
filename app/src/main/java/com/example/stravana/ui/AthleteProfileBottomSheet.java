package com.example.stravana.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.stravana.R;
import com.example.stravana.data.AppRepository;
import com.example.stravana.data.UserManager;
import com.example.stravana.datastructures.FollowGraph;
import com.example.stravana.model.User;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Athlete Profile sheet implementing Feature 1's core user scenario:
 * Athlete A opens Athlete B's profile, inspects whether B follows A back in O(1),
 * views mutual-follow intersections without traversing the full graph, and toggles follow status.
 */
public class AthleteProfileBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_USER_ID = "arg_user_id";
    private static final String ARG_USER_NAME = "arg_user_name";
    private static final String ARG_USER_INITIALS = "arg_user_initials";

    public static AthleteProfileBottomSheet newInstance(@NonNull String userId,
                                                        @Nullable String userName,
                                                        @Nullable String userInitials) {
        AthleteProfileBottomSheet sheet = new AthleteProfileBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        if (userName != null) args.putString(ARG_USER_NAME, userName);
        if (userInitials != null) args.putString(ARG_USER_INITIALS, userInitials);
        sheet.setArguments(args);
        return sheet;
    }

    private String targetId;
    private String fallbackName;
    private String fallbackInitials;

    private TextView avatar, name, meta, followsBackBanner,
            followingCount, followersCount, activitiesCount, mutualHeader, mutualEmpty;
    private MaterialButton followButton;
    private ChipGroup mutualChipsGroup;

    private AppRepository.FollowNetworkHandle networkHandle;
    private AppRepository.FollowNetworkSnapshot latestSnapshot;

    @Override
    public int getTheme() {
        return R.style.ThemeOverlay_Stravana_BottomSheet;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle args = getArguments();
        if (args != null) {
            targetId = args.getString(ARG_USER_ID, "");
            fallbackName = args.getString(ARG_USER_NAME, "Athlete");
            fallbackInitials = args.getString(ARG_USER_INITIALS, User.initialsOf(fallbackName));
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_athlete_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        avatar = view.findViewById(R.id.profileAvatar);
        name = view.findViewById(R.id.profileName);
        meta = view.findViewById(R.id.profileMeta);
        followsBackBanner = view.findViewById(R.id.followsBackBanner);
        followingCount = view.findViewById(R.id.profileFollowingCount);
        followersCount = view.findViewById(R.id.profileFollowersCount);
        activitiesCount = view.findViewById(R.id.profileActivitiesCount);
        mutualHeader = view.findViewById(R.id.mutualHeader);
        mutualEmpty = view.findViewById(R.id.mutualEmptyText);
        followButton = view.findViewById(R.id.btnProfileFollow);
        mutualChipsGroup = view.findViewById(R.id.mutualChipsGroup);

        name.setText(fallbackName);
        avatar.setText(fallbackInitials);
        meta.setText("Stravana Athlete");

        followButton.setOnClickListener(v -> {
            User me = UserManager.getCurrentUser();
            if (me != null && targetId.equals(me.getId())) {
                dismiss();
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).openFollowNetwork();
                }
                return;
            }
            AppRepository.get(requireContext()).toggleFollow(targetId, nowFollowing -> {
                if (isAdded()) {
                    renderSnapshot();
                }
            });
        });
    }

    @Override
    public void onStart() {
        super.onStart();
        if (networkHandle == null && getContext() != null) {
            networkHandle = AppRepository.get(requireContext()).observeFollowNetwork(snapshot -> {
                if (!isAdded()) return;
                latestSnapshot = snapshot;
                renderSnapshot();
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

    private void renderSnapshot() {
        if (!isAdded() || latestSnapshot == null) return;

        FollowGraph graph = latestSnapshot.getGraph();
        Map<String, User> byId = latestSnapshot.getAthleteById();
        User target = byId.get(targetId);
        User me = UserManager.getCurrentUser();
        String myId = me != null && me.getId() != null ? me.getId() : "";

        String displayName = target != null && target.getName() != null ? target.getName() : fallbackName;
        String displayInitials = target != null && target.getInitials() != null
                ? target.getInitials() : fallbackInitials;

        name.setText(displayName);
        avatar.setText(displayInitials);
        UiKit.styleAvatar(avatar, target != null && target.getId() != null ? target.getId() : targetId);

        if (target != null) {
            String sport = target.getPrimarySport() != null ? target.getPrimarySport() : "RUNNING";
            String sportLabel = com.example.stravana.model.ActivityType
                    .fromName(sport.toUpperCase(java.util.Locale.US)).getLabel();
            String bio = target.getBio() != null && !target.getBio().isEmpty()
                    ? target.getBio() : "Stravana Athlete";
            meta.setText(sportLabel + " · " + bio);
            activitiesCount.setText(String.valueOf(target.getActivityCount()));
        } else {
            activitiesCount.setText("0");
        }

        followingCount.setText(String.valueOf(graph.getFollowingCount(targetId)));
        followersCount.setText(String.valueOf(graph.getFollowersCount(targetId)));

        boolean isSelf = targetId.equals(myId);
        if (isSelf) {
            followsBackBanner.setText("This is your Stravana athlete profile");
            followsBackBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_orange));
            followsBackBanner.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#26FC4C02")));

            followButton.setText("Network");
            followButton.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.surface_elevated)));
            followButton.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

            List<String> bidirectional = graph.getBidirectionalFollows(myId);
            bindMutualChips(bidirectional, byId, "You have no mutual follows yet.");
            mutualHeader.setText(String.format(Locale.US, "MUTUAL FOLLOWS (%d)", bidirectional.size()));
            return;
        }

        // O(1) directed edge queries
        boolean iFollowB = graph.isFollowing(myId, targetId);
        boolean bFollowsMe = graph.followsBack(myId, targetId);
        boolean mutual = iFollowB && bFollowsMe;

        if (mutual) {
            followsBackBanner.setText("🤝 Mutual Follow · Follows you back");
            followsBackBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_green));
            followsBackBanner.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#262F9E44")));
        } else if (bFollowsMe) {
            followsBackBanner.setText("✓ Follows you back");
            followsBackBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.brand_green));
            followsBackBanner.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#262F9E44")));
        } else if (iFollowB) {
            followsBackBanner.setText("Following · Does not follow you back yet");
            followsBackBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            followsBackBanner.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.surface_card_alt)));
        } else {
            followsBackBanner.setText("Does not follow you back");
            followsBackBanner.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            followsBackBanner.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.surface_card_alt)));
        }

        if (iFollowB) {
            followButton.setText(R.string.following);
            followButton.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.surface_elevated)));
            followButton.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            followButton.setStrokeWidth(2);
            followButton.setStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.divider)));
        } else {
            followButton.setText(R.string.follow);
            followButton.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.brand_orange)));
            followButton.setTextColor(ContextCompat.getColor(requireContext(), R.color.white));
            followButton.setStrokeWidth(0);
        }

        // O(min(deg_out(A), deg_out(B))) mutual-follow intersection without full-graph traversal
        List<String> mutualIds = graph.getMutualFollows(myId, targetId);
        mutualHeader.setText(String.format(Locale.US, "MUTUAL FOLLOWS (%d)", mutualIds.size()));
        bindMutualChips(mutualIds, byId, "No mutual follows with " + displayName + " yet.");
    }

    private void bindMutualChips(List<String> ids, Map<String, User> byId, String emptyMessage) {
        mutualChipsGroup.removeAllViews();
        if (ids.isEmpty()) {
            mutualEmpty.setVisibility(View.VISIBLE);
            mutualEmpty.setText(emptyMessage);
            return;
        }
        mutualEmpty.setVisibility(View.GONE);
        for (String id : ids) {
            User mutualUser = byId.get(id);
            String label = mutualUser != null && mutualUser.getName() != null ? mutualUser.getName() : id;

            Chip chip = new Chip(requireContext());
            chip.setText(label);
            chip.setChipBackgroundColor(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.surface_card_alt)));
            chip.setChipStrokeColor(ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.divider)));
            chip.setChipStrokeWidth(1f);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            chip.setEnsureMinTouchTargetSize(false);
            chip.setOnClickListener(v -> {
                targetId = id;
                fallbackName = label;
                fallbackInitials = mutualUser != null && mutualUser.getInitials() != null
                        ? mutualUser.getInitials() : User.initialsOf(label);
                renderSnapshot();
            });
            mutualChipsGroup.addView(chip);
        }
    }
}

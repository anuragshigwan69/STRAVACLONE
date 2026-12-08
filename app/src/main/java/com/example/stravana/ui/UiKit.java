package com.example.stravana.ui;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.widget.TextView;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;

import com.example.stravana.model.ActivityType;

/** Small shared styling helpers so every screen colours things the same way. */
public final class UiKit {

    private UiKit() {
    }

    /** Muted, high-contrast avatar tones that all read well with white initials. */
    private static final int[] AVATAR_COLORS = {
            0xFFFC4C02, // brand orange
            0xFF3B8EEA, // blue
            0xFF2BA86B, // green
            0xFF8B5CF6, // violet
            0xFFE0468A, // pink
            0xFF0EA5A4, // teal
            0xFFD97706, // amber
            0xFF6366F1, // indigo
    };

    /** Stable colour for an athlete: the same id/name always gets the same tone. */
    @ColorInt
    public static int avatarColor(@Nullable String key) {
        if (key == null || key.isEmpty()) return AVATAR_COLORS[0];
        int idx = Math.abs(key.hashCode() % AVATAR_COLORS.length);
        return AVATAR_COLORS[idx];
    }

    /** Tints a circular initials avatar (its background must be a solid shape). */
    public static void styleAvatar(@Nullable TextView avatar, @Nullable String key) {
        if (avatar == null) return;
        ViewCompat.setBackgroundTintList(avatar, ColorStateList.valueOf(avatarColor(key)));
    }

    @ColorInt
    public static int typeColor(@Nullable ActivityType type) {
        ActivityType t = type != null ? type : ActivityType.RUNNING;
        return Color.parseColor(t.getColorHex());
    }

    /** Colours a pill (bg_pill background) with a soft tint of the activity's colour. */
    public static void styleTypePill(@Nullable TextView pill, @Nullable ActivityType type) {
        if (pill == null) return;
        int c = typeColor(type);
        pill.setTextColor(c);
        int tint = Color.argb(0x24, Color.red(c), Color.green(c), Color.blue(c));
        ViewCompat.setBackgroundTintList(pill, ColorStateList.valueOf(tint));
    }
}

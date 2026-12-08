package com.brouken.player;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import androidx.preference.PreferenceManager;

public final class SubtitleBox {

    public static final String PREF_BOX = "subtitleBox";
    public static final String PREF_COLOR = "subtitleBoxColor";
    public static final String PREF_SEE_THROUGH = "subtitleBoxSeeThrough";
    public static final String PREF_RADIUS = "subtitleBoxRadius";
    public static final String PREF_OUTLINE = "subtitleOutline";
    public static final String PREF_TEXT_SEE_THROUGH = "subtitleTextSeeThrough";

    public static final int SEE_THROUGH_DEFAULT = 35;
    public static final int RADIUS_DEFAULT = 8;
    public static final int RADIUS_MAX = 16;
    public static final int TEXT_SEE_THROUGH_MAX = 70;

    // Media3 draws a 2 dp outline and mpv a 3 px border; 2 keeps both as they were
    public static final String OUTLINE_DEFAULT = "2";
    private static final String[] OUTLINES = {"0", "0.5", "1", "1.5", "2", "2.5", "3", "3.5", "4"};

    public static final String COLOR_DEFAULT = "black";
    private static final String[] KEYS = {"black", "grey", "navy", "white", "yellow"};
    private static final int[] RGB = {0x000000, 0x282A30, 0x0E1A34, 0xFFFFFF, 0xFAD63C};
    private static final int DARK_TEXT = 0x111111;

    public final boolean box;
    public final String colorKey;
    public final int seeThrough;
    public final int radiusDp;
    public final float outline;
    public final int textSeeThrough;

    private SubtitleBox(final SharedPreferences preferences) {
        box = preferences.getBoolean(PREF_BOX, false);
        colorKey = preferences.getString(PREF_COLOR, COLOR_DEFAULT);
        seeThrough = clamp(preferences.getInt(PREF_SEE_THROUGH, SEE_THROUGH_DEFAULT), 0, 100);
        radiusDp = clamp(preferences.getInt(PREF_RADIUS, RADIUS_DEFAULT), 0, RADIUS_MAX);
        outline = Float.parseFloat(OUTLINES[indexOfOutline(preferences.getString(PREF_OUTLINE, OUTLINE_DEFAULT))]);
        textSeeThrough = clamp(preferences.getInt(PREF_TEXT_SEE_THROUGH, 0), 0, TEXT_SEE_THROUGH_MAX);
    }

    public static SubtitleBox read(final Context context) {
        return new SubtitleBox(PreferenceManager.getDefaultSharedPreferences(context));
    }

    private static int clamp(final int value, final int min, final int max) {
        return Math.max(min, Math.min(max, value));
    }

    public boolean outlineIsDefault() {
        return outline == Float.parseFloat(OUTLINE_DEFAULT);
    }

    public int boxArgb() {
        final int alpha = Math.round(255 * (100 - seeThrough) / 100f);
        return (alpha << 24) | RGB[indexOfColor(colorKey)];
    }

    private boolean lightBox() {
        final String key = keyAt(indexOfColor(colorKey));
        return "white".equals(key) || "yellow".equals(key);
    }

    public boolean changesText(final boolean textIsWhite) {
        return textSeeThrough > 0 || (box && textIsWhite && lightBox());
    }

    // white text goes dark on a light box to stay readable; a chosen colour is kept
    public int textArgb(final int chosen, final boolean textIsWhite) {
        if (!changesText(textIsWhite)) {
            return chosen;
        }
        final int rgb = box && textIsWhite && lightBox() ? DARK_TEXT : chosen & 0xFFFFFF;
        final int alpha = Math.round(Color.alpha(chosen) * (100 - textSeeThrough) / 100f);
        return (alpha << 24) | rgb;
    }

    public static int colorCount() {
        return KEYS.length;
    }

    public static int indexOfColor(final String key) {
        for (int i = 0; i < KEYS.length; i++) {
            if (KEYS[i].equals(key)) {
                return i;
            }
        }
        return 0;
    }

    public static String keyAt(final int index) {
        return KEYS[index >= 0 && index < KEYS.length ? index : 0];
    }

    public static int colorArgb(final String key) {
        return 0xFF000000 | RGB[indexOfColor(key)];
    }

    public static int outlineCount() {
        return OUTLINES.length;
    }

    public static int indexOfOutline(final String value) {
        for (int i = 0; i < OUTLINES.length; i++) {
            if (OUTLINES[i].equals(value)) {
                return i;
            }
        }
        return indexOfOutline(OUTLINE_DEFAULT);
    }

    public static String outlineAt(final int index) {
        return OUTLINES[index >= 0 && index < OUTLINES.length ? index : indexOfOutline(OUTLINE_DEFAULT)];
    }

    public static String[] outlineNames(final Context context) {
        final java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance();
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(1);
        final String[] names = new String[OUTLINES.length];
        for (int i = 0; i < OUTLINES.length; i++) {
            names[i] = i == 0 ? context.getString(R.string.subbox_outline_off)
                    : format.format(Double.parseDouble(OUTLINES[i]));
        }
        return names;
    }
}

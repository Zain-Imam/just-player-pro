package com.brouken.player;

import android.content.Context;

import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// keys are persisted, so never rename one; unknown keys are dropped
final class ControlOrder {

    static final String OPEN = "open";
    static final String SUBTITLE = "subtitle";
    static final String AUDIO = "audio";
    static final String SHUFFLE = "shuffle";
    static final String ASPECT = "aspect";
    static final String SETTINGS = "settings";
    static final String LOCK = "lock";
    static final String ROTATE = "rotate";
    static final String PIP = "pip";
    static final String REPEAT = "repeat";
    static final String QUALITY = "quality";
    static final String QUEUE = "queue";

    static final String[] DEFAULT = {
            OPEN, SUBTITLE, AUDIO, SHUFFLE, QUALITY, QUEUE, ASPECT, SETTINGS, LOCK, ROTATE, PIP, REPEAT,
    };

    private static final String PREF_ORDER = "controlOrder";
    private static final String PREF_HIDDEN = "controlHidden";
    private static final String PREF_ALWAYS_SLIDE = "controlAlwaysSlide";
    private static final String PREF_BAR_MODE = "controlBarMode";
    private static final String PREF_BAR_COLLAPSED = "controlBarCollapsed";

    enum BarMode {
        ALWAYS_OPEN(R.string.controls_bar_open),
        REMEMBER(R.string.controls_bar_remember),
        START_COLLAPSED(R.string.controls_bar_closed);

        final int label;

        BarMode(final int label) {
            this.label = label;
        }
    }

    private ControlOrder() {
    }

    // the gear is the way back to this screen, so it cannot be hidden
    static boolean canHide(final String key) {
        return !SETTINGS.equals(key);
    }

    static List<String> order(final Context context) {
        final String stored = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_ORDER, null);
        final List<String> known = Arrays.asList(DEFAULT);
        final List<String> out = new ArrayList<>();
        if (stored != null) {
            for (final String key : stored.split(",")) {
                final String k = key.trim();
                if (known.contains(k) && !out.contains(k)) {
                    out.add(k);
                }
            }
        }
        // buttons missing from the stored order take their default place
        for (final String key : DEFAULT) {
            if (!out.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    static Set<String> hidden(final Context context) {
        final String stored = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_HIDDEN, "");
        final Set<String> out = new LinkedHashSet<>();
        if (stored != null && !stored.isEmpty()) {
            final List<String> known = Arrays.asList(DEFAULT);
            for (final String key : stored.split(",")) {
                final String k = key.trim();
                if (known.contains(k) && canHide(k)) {
                    out.add(k);
                }
            }
        }
        return out;
    }

    static void save(final Context context, final List<String> order, final Set<String> hidden) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putString(PREF_ORDER, String.join(",", order))
                .putString(PREF_HIDDEN, String.join(",", hidden))
                .apply();
    }

    static BarMode barMode(final Context context) {
        final String stored = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_BAR_MODE, BarMode.REMEMBER.name());
        for (final BarMode mode : BarMode.values()) {
            if (mode.name().equals(stored)) {
                return mode;
            }
        }
        return BarMode.REMEMBER;
    }

    static void setBarMode(final Context context, final BarMode mode) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putString(PREF_BAR_MODE, mode.name())
                .apply();
    }

    static boolean barCollapsed(final Context context) {
        final android.content.SharedPreferences prefs =
                PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(PREF_BAR_COLLAPSED, prefs.getBoolean(PREF_ALWAYS_SLIDE, false));
    }

    static void setBarCollapsed(final Context context, final boolean collapsed) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putBoolean(PREF_BAR_COLLAPSED, collapsed).apply();
    }

    static void reset(final Context context) {
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .remove(PREF_ORDER)
                .remove(PREF_HIDDEN)
                .remove(PREF_BAR_MODE)
                .remove(PREF_BAR_COLLAPSED)
                .remove(PREF_ALWAYS_SLIDE)
                .apply();
    }

    // conditional buttons stay orderable even where they are not shown
    static boolean availableHere(final Context context, final String key) {
        switch (key) {
            case ROTATE:
                return !Utils.isTvBox(context);
            case PIP:
                return Utils.isPiPSupported(context);
            case REPEAT:
                return PreferenceManager.getDefaultSharedPreferences(context)
                        .getBoolean("repeatToggle", false);
            default:
                return true;
        }
    }

    @Nullable
    static Integer unavailableReason(final Context context, final String key) {
        if (availableHere(context, key)) {
            return null;
        }
        switch (key) {
            case ROTATE:
                return R.string.controls_unavailable_tv;
            case PIP:
                return R.string.controls_unavailable_device;
            default:
                return R.string.controls_unavailable_off;
        }
    }

    static int label(final String key) {
        switch (key) {
            case OPEN:     return R.string.controls_name_open;
            case SUBTITLE: return R.string.controls_name_subtitle;
            case AUDIO:    return R.string.controls_name_audio;
            case SHUFFLE:  return R.string.controls_name_shuffle;
            case ASPECT:   return R.string.controls_name_aspect;
            case SETTINGS: return R.string.controls_name_settings;
            case LOCK:     return R.string.controls_name_lock;
            case ROTATE:   return R.string.controls_name_rotate;
            case QUALITY:  return R.string.controls_name_quality;
            case QUEUE:    return R.string.controls_name_queue;
            case PIP:      return R.string.controls_name_pip;
            default:       return R.string.controls_name_repeat;
        }
    }

    @android.annotation.SuppressLint("PrivateResource")
    static int icon(final String key) {
        switch (key) {
            case OPEN:     return R.drawable.ic_folder_open_24dp;
            case SUBTITLE: return androidx.media3.ui.R.drawable.exo_ic_subtitle_on;
            case AUDIO:    return R.drawable.ic_audio_track_24dp;
            case SHUFFLE:  return androidx.media3.ui.R.drawable.exo_styled_controls_shuffle_on;
            case ASPECT:   return R.drawable.ic_aspect_ratio_24dp;
            case SETTINGS: return R.drawable.ic_settings_24dp;
            case LOCK:     return R.drawable.ic_lock_open_24dp;
            case ROTATE:   return R.drawable.ic_auto_rotate_24dp;
            case QUALITY:  return R.drawable.ic_hd_24dp;
            case QUEUE:    return R.drawable.ic_queue_24dp;
            case PIP:      return R.drawable.ic_picture_in_picture_alt_24dp;
            default:       return androidx.media3.ui.R.drawable.exo_styled_controls_repeat_all;
        }
    }

}

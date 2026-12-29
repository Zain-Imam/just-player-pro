package com.brouken.player.osd.look;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.ArrayRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.preference.PreferenceManager;

import com.brouken.player.Accent;
import com.brouken.player.R;
import com.brouken.player.osd.OsdSettingsAdapter;
import com.brouken.player.osd.item.BooleanOsdSettingsItem;
import com.brouken.player.osd.item.ChoiceOsdSettingsItem;
import com.brouken.player.osd.item.OsdSettingsItem;

import java.util.ArrayList;
import java.util.List;

public class LookOsdSettingsAdapter extends OsdSettingsAdapter {

    static final int[] CARD_BACKGROUNDS = {0, 10, 20, 30, 40, 50, 60, 70, 80, 90, 100};
    static final int[] CARD_DELAYS = {0, 1, 2, 3, 5, 10, 15, 20, 30, 45, 60};

    public interface Listener {
        void onLookChanged(String key);

        void onLookFocused(String key);
    }

    private String[] keys = new String[0];
    // the style and colour being tried, until the panel closes
    @androidx.annotation.Nullable
    private com.brouken.player.PlayerStyle previewStyle;
    @androidx.annotation.Nullable
    private android.view.LayoutInflater previewInflater;
    private boolean previewing;

    public void preview(@NonNull final Context themed, @androidx.annotation.Nullable final com.brouken.player.PlayerStyle style) {
        previewing = true;
        previewStyle = style;
        previewInflater = android.view.LayoutInflater.from(themed);
    }

    @Override
    protected com.brouken.player.PlayerStyle rowStyle() {
        return previewing ? previewStyle : super.rowStyle();
    }

    @Override
    protected android.view.LayoutInflater rowInflater() {
        return previewing && previewInflater != null ? previewInflater : super.rowInflater();
    }

    @Override
    public void onBindViewHolder(@NonNull final OsdSettingsViewHolder holder, final int position) {
        super.onBindViewHolder(holder, position);
        holder.itemView.setOnFocusChangeListener((view, hasFocus) -> {
            final int at = holder.getBindingAdapterPosition();
            if (hasFocus && at >= 0 && at < keys.length) {
                listener.onLookFocused(keys[at]);
            }
        });
    }

    public int indexOf(final String key) {
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].equals(key)) {
                return i;
            }
        }
        return -1;
    }

    private final Listener listener;

    public LookOsdSettingsAdapter(@NonNull final Context context, @NonNull final Listener listener) {
        super(context);
        this.listener = listener;
    }

    // read fresh each time the panel opens, as the Settings screen may have changed them
    public void refresh() {
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final List<OsdSettingsItem> items = new ArrayList<>();
        items.add(list(R.string.pref_player_style, "playerStyle", "classic",
                R.array.player_style_entries, R.array.player_style_values, prefs, false));
        items.add(list(R.string.pref_accent, "accentColor", "orange",
                R.array.accent_entries, R.array.accent_values, prefs, true));
        items.add(onOff(R.string.pref_title_logo, "titleLogo", true, prefs));
        items.add(list(R.string.set_clock, "clockMode", "off",
                R.array.corner_mode_entries, R.array.corner_mode_values, prefs, false));
        items.add(list(R.string.set_clock_format, "clockFormat", "phone",
                R.array.clock_format_entries, R.array.clock_format_values, prefs, false));
        items.add(list(R.string.set_battery, "batteryMode", "off",
                R.array.corner_mode_entries, R.array.corner_mode_values, prefs, false));
        items.add(onOff(R.string.pref_playback_ends_at, "showPlaybackEndsAt", false, prefs));
        items.add(list(R.string.pref_scrub_thumbnails, "seekPreview", "all",
                R.array.seek_preview_entries, R.array.seek_preview_values, prefs, false));
        items.add(onOff(R.string.pref_overlay, "overlayOnPause", true, prefs));
        items.add(numbers(R.string.pref_overlay_background, "overlayBackgroundOpacity", 50,
                CARD_BACKGROUNDS, "%", prefs));
        items.add(numbers(R.string.pref_overlay_delay, "overlayDelaySeconds", 3,
                CARD_DELAYS, " s", prefs));
        this.items = items.toArray(new OsdSettingsItem[0]);
        keys = new String[]{"playerStyle", "accentColor", "titleLogo", "clockMode", "clockFormat",
                "batteryMode", "showPlaybackEndsAt", "seekPreview", "overlayOnPause", "overlayBackgroundOpacity",
                "overlayDelaySeconds"};
        previewing = false;
        previewStyle = null;
        previewInflater = null;
    }

    private OsdSettingsItem list(@StringRes final int title, final String key, final String fallback,
                                 @ArrayRes final int entriesId, @ArrayRes final int valuesId,
                                 final SharedPreferences prefs, final boolean swatches) {
        final String[] entries = context.getResources().getStringArray(entriesId);
        final String[] values = context.getResources().getStringArray(valuesId);
        final int count = Math.min(entries.length, values.length);
        final ChoiceOsdSettingsItem.Element[] elements = new ChoiceOsdSettingsItem.Element[count];
        final String current = prefs.getString(key, fallback);
        int selected = 0;
        for (int i = 0; i < count; i++) {
            elements[i] = swatches
                    ? new ChoiceOsdSettingsItem.Element(entries[i], Accent.colorOf(context, values[i]))
                    : new ChoiceOsdSettingsItem.Element(entries[i]);
            if (values[i].equals(current)) {
                selected = i;
            }
        }
        return new ChoiceOsdSettingsItem(context.getString(title), elements, selected, (position, index) -> {
            prefs.edit().putString(key, values[index]).apply();
            listener.onLookChanged(key);
        }, this);
    }

    private OsdSettingsItem onOff(@StringRes final int title, final String key, final boolean fallback,
                                  final SharedPreferences prefs) {
        return new BooleanOsdSettingsItem(context.getString(title),
                context.getString(R.string.osd_item_boolean_true),
                context.getString(R.string.osd_item_boolean_false),
                prefs.getBoolean(key, fallback), (position, value) -> {
            prefs.edit().putBoolean(key, value).apply();
            listener.onLookChanged(key);
        }, this);
    }

    // the nearest step, so a value set on the Settings slider still shows
    private OsdSettingsItem numbers(@StringRes final int title, final String key, final int fallback,
                                    final int[] steps, final String unit, final SharedPreferences prefs) {
        final ChoiceOsdSettingsItem.Element[] elements = new ChoiceOsdSettingsItem.Element[steps.length];
        final int current = prefs.getInt(key, fallback);
        int selected = 0;
        for (int i = 0; i < steps.length; i++) {
            elements[i] = new ChoiceOsdSettingsItem.Element(steps[i] + unit);
            if (Math.abs(steps[i] - current) < Math.abs(steps[selected] - current)) {
                selected = i;
            }
        }
        return new ChoiceOsdSettingsItem(context.getString(title), elements, selected, (position, index) -> {
            prefs.edit().putInt(key, steps[index]).apply();
            listener.onLookChanged(key);
        }, this);
    }
}

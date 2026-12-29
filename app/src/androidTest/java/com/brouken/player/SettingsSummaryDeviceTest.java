package com.brouken.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import android.content.SharedPreferences;

import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;

import com.brouken.player.online.ApiKeys;

import org.junit.Test;

public class SettingsSummaryDeviceTest {
    @Test
    public void categorySummariesUpdateWithoutReopeningSettings() {
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(SettingsActivity.class)) {
            screen.onActivity(settings -> {
                final SettingsActivity.SettingsHeaders host = (SettingsActivity.SettingsHeaders)
                        settings.getSupportFragmentManager().findFragmentById(R.id.settings);
                final SettingsActivity.HeadersList header = (SettingsActivity.HeadersList)
                        host.getChildFragmentManager().findFragmentById(androidx.preference.R.id.preferences_header);
                final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(settings);
                verify(header, prefs, "header_appearance", "accentColor", "orange", "blue");
                verify(header, prefs, "header_appearance", "playerStyle", "classic", "glass");
                verify(header, prefs, "header_home", "homeLayout", "list", "cards");
                verify(header, prefs, "header_home", "recentCount", 10, 30);
                verify(header, prefs, "header_playback", "playbackEngine", "media3", "mpv");
                verify(header, prefs, "header_playback", SeekPreview.PREF_KEY, SeekPreview.OFF, SeekPreview.ALL);
                verify(header, prefs, "header_audio", "volumeBoost", false, true);
                verify(header, prefs, "header_audio", "languageAudio", Prefs.TRACK_ORIGINAL, Prefs.TRACK_DEVICE);
                verify(header, prefs, "header_gestures", "doubleTapSeekSeconds", 10, 20);
                verify(header, prefs, "header_gestures", "controlsTimeoutSeconds", 6, 12);
                verify(header, prefs, "header_subtitles", "subtitleLanguage", "en", "tr");
                verify(header, prefs, "header_online", ApiKeys.PREF_TMDB, null, "summary-test");
                final String tmdb = prefs.getString(ApiKeys.PREF_TMDB, null);
                try {
                    write(prefs, ApiKeys.PREF_TMDB, "summary-test");
                    verify(header, prefs, "header_online", "identifyMode", "auto", "manual");
                } finally {
                    write(prefs, ApiKeys.PREF_TMDB, tmdb);
                }
            });
        }
    }

    private static void verify(SettingsActivity.HeadersList header, SharedPreferences prefs,
                               String category, String key, Object first, Object second) {
        final Preference row = header.findPreference(category);
        final Object original = prefs.getAll().get(key);
        try {
            write(prefs, key, first);
            final String firstSummary = row.getSummary().toString();
            write(prefs, key, second);
            assertNotEquals(key, firstSummary, row.getSummary().toString());
            write(prefs, key, first);
            assertEquals(key, firstSummary, row.getSummary().toString());
        } finally {
            write(prefs, key, original);
        }
    }

    private static void write(SharedPreferences prefs, String key, Object value) {
        final SharedPreferences.Editor editor = prefs.edit();
        if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else {
            editor.putString(key, (String) value);
        }
        editor.apply();
    }
}

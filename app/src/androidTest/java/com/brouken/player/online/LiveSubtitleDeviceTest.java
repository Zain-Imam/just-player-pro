package com.brouken.player.online;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import static org.junit.Assert.assertFalse;

public class LiveSubtitleDeviceTest {
    @Test
    public void officialAddonReturnsLiveResults() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String key = SubtitleAddons.key(1);
        final String old = prefs.getString(key, null);
        prefs.edit().putString(key, "https://opensubtitles-v3.strem.io").commit();
        try {
            final Identity probe = new Identity(false, 0, "tt1375666", null, "Inception",
                    null, null, null, "2010", null, null, null, 0);
            assertFalse("The official Stremio addon returned subtitles",
                    SubtitleAddons.search(context, new Subtitles.Target(probe, "tr", null, null)).isEmpty());
        } finally {
            prefs.edit().putString(key, old).commit();
        }
    }
}

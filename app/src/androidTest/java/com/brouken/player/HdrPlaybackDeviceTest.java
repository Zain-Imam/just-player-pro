package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.dovi.DoviConvertingExtractorsFactory;
import com.brouken.player.dovi.DoviDeviceSupport;
import com.brouken.player.dovi.DoviSampleConverter;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class HdrPlaybackDeviceTest {
    @Test
    public void advancedSettingsKeepHdrOptionsOptIn() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String[] keys = {"convertDvToHdr10Plus", "mapDV7ToHevc", "tunneling"};
        final java.util.Map<String, ?> original = prefs.getAll();
        final SharedPreferences.Editor setup = prefs.edit().putString("playbackEngine", "media3");
        for (String key : keys) setup.remove(key);
        setup.commit();
        final boolean supported = DoviDeviceSupport.isDisplayHdr10Plus(context)
                && !DoviDeviceSupport.isDisplayDolbyVision(context);
        final Intent intent = new Intent(context, SettingsActivity.class)
                .putExtra(SettingsActivity.EXTRA_PAGE, "screen_advanced");
        try (ActivityScenario<SettingsActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> {
                final PreferenceFragmentCompat preferences = (PreferenceFragmentCompat) activity
                        .getSupportFragmentManager().findFragmentById(R.id.settings);
                assertNotNull(preferences);
                final SwitchPreferenceCompat conversion = preferences.findPreference(keys[0]);
                final SwitchPreferenceCompat fallback = preferences.findPreference(keys[1]);
                final SwitchPreferenceCompat tunneling = preferences.findPreference(keys[2]);
                assertFalse(conversion.isChecked());
                assertFalse(fallback.isChecked());
                assertFalse(tunneling.isChecked());
                assertEquals(supported, conversion.isEnabled());
                assertTrue(fallback.isEnabled());
                if (supported) {
                    fallback.setChecked(true);
                    conversion.performClick();
                    assertTrue(conversion.isChecked());
                    assertFalse(fallback.isEnabled());
                    assertTrue(fallback.isChecked());
                    assertEquals(activity.getString(R.string.pref_map_dv7_hdr10_plus_active), fallback.getSummary());
                    conversion.performClick();
                    assertFalse(conversion.isChecked());
                    assertTrue(fallback.isEnabled());
                    assertTrue(fallback.isChecked());
                }
            });
        } finally {
            final SharedPreferences.Editor restore = prefs.edit()
                    .putString("playbackEngine", (String) original.get("playbackEngine"));
            for (String key : keys) {
                if (original.containsKey(key)) restore.putBoolean(key, (Boolean) original.get(key));
                else restore.remove(key);
            }
            restore.commit();
        }
    }

    @Test
    public void profile81PlaysOnTheExpectedOutputPath() throws Exception {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String url = args.getString("hdrSample");
        assumeNotNull(url);
        final boolean enable = "true".equals(args.getString("hdrConvert"));
        final boolean nativeHdr = "true".equals(args.getString("nativeHdr"));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final boolean oldFlag = prefs.getBoolean("convertDvToHdr10Plus", false);
        final boolean hadFlag = prefs.contains("convertDvToHdr10Plus");
        final String oldEngine = prefs.getString("playbackEngine", null);
        final boolean supported = DoviDeviceSupport.isDisplayHdr10Plus(context)
                && !DoviDeviceSupport.isDisplayDolbyVision(context);
        final boolean convert = enable && supported && !nativeHdr;
        prefs.edit().putBoolean("convertDvToHdr10Plus", enable).putString("playbackEngine", "media3").commit();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> player = ActivityScenario.launch(intent)) {
            player.onActivity(activity -> activity.playMedia(Uri.parse(url), "video/*"));
            final long[] position = {0L};
            final long[] firstPlayingPosition = {-1L};
            final Format[] format = {null};
            final long deadline = SystemClock.elapsedRealtime() + 22_000L;
            while ((firstPlayingPosition[0] < 0 || position[0] - firstPlayingPosition[0] < 1_000
                    || format[0] == null) && SystemClock.elapsedRealtime() < deadline) {
                player.onActivity(activity -> {
                    if (PlayerActivity.player == null) return;
                    final Player active = PlayerActivity.player;
                    position[0] = active.getCurrentPosition();
                    if (firstPlayingPosition[0] < 0 && active.isPlaying()) firstPlayingPosition[0] = position[0];
                    for (final androidx.media3.common.Tracks.Group group : active.getCurrentTracks().getGroups()) {
                        if (group.getType() != androidx.media3.common.C.TRACK_TYPE_VIDEO) continue;
                        for (int i = 0; i < group.length; i++) {
                            if (group.isTrackSelected(i)) format[0] = group.getTrackFormat(i);
                        }
                    }
                });
                SystemClock.sleep(200);
            }
            assertTrue("Playback must advance", firstPlayingPosition[0] >= 0
                    && position[0] - firstPlayingPosition[0] >= 1_000);
            assertNotNull(format[0]);
            assertEquals(convert, DoviConvertingExtractorsFactory.isHdr10PlusFormat(format[0]));
            if (convert) {
                final DoviSampleConverter converter = DoviConvertingExtractorsFactory.getLastActiveConverter();
                assertNotNull(converter);
                assertTrue("At least one HDR10+ metadata block must be generated",
                        converter.getInsertedHdr10PlusSeiCount() > 0);
            }
            final String expected = args.getString("hudRange");
            if (expected != null) {
                final String label = "converted".equals(expected) ? "DV \u2192 HDR10+" : expected;
                final java.lang.reflect.Field metaView = PlayerActivity.class.getDeclaredField("metaView");
                metaView.setAccessible(true);
                player.onActivity(activity -> {
                    activity.updateMetaLine();
                    try {
                        final String hud = ((android.widget.TextView) metaView.get(activity)).getText().toString();
                        assertTrue("Expected HDR field " + label + " in " + hud,
                                java.util.Arrays.asList(hud.split("\\s*\\u00b7\\s*")).contains(label));
                    } catch (IllegalAccessException failure) {
                        throw new AssertionError(failure);
                    }
                });
            }
            android.util.Log.i("JppHdrDeviceTest", "HDR10+ display=" + supported
                    + " converted=" + convert + " playbackMs=" + position[0]);
            if ("true".equals(args.getString("inspectHdr"))) SystemClock.sleep(9_000L);
        } finally {
            final SharedPreferences.Editor editor = prefs.edit().putString("playbackEngine", oldEngine);
            if (hadFlag) editor.putBoolean("convertDvToHdr10Plus", oldFlag);
            else editor.remove("convertDvToHdr10Plus");
            editor.commit();
        }
    }
}

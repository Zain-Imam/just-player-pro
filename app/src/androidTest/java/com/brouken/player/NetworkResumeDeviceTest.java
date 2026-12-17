package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class NetworkResumeDeviceTest {
    @Test
    public void reconnectDoesNotAskWhereToStart() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("resumeFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldStart = prefs.getString(Prefs.PREF_KEY_START_PLACE, null);
        prefs.edit().putString("playbackEngine", "media3")
                .putString(Prefs.PREF_KEY_START_PLACE, Prefs.START_OVER).commit();
        final Method reconnect = PlayerActivity.class.getDeclaredMethod("reconnectBrokenStream", String.class);
        reconnect.setAccessible(true);
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            final Uri uri = Uri.parse(fixture).buildUpon()
                    .appendQueryParameter("resumeTest", Long.toString(SystemClock.elapsedRealtime())).build();
            scenario.onActivity(activity -> activity.playMedia(uri, "video/*"));
            awaitPlayback(scenario, 0, null);
            final Player[] before = {null};
            scenario.onActivity(activity -> {
                before[0] = PlayerActivity.player;
                before[0].seekTo(12_000);
            });
            awaitPlayback(scenario, 12_300, null);
            prefs.edit().putString(Prefs.PREF_KEY_START_PLACE, Prefs.START_ASK).commit();
            scenario.onActivity(activity -> {
                try {
                    assertTrue((Boolean) reconnect.invoke(activity, "device test"));
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            awaitPlayback(scenario, 12_000, before[0]);
        } finally {
            prefs.edit().putString("playbackEngine", oldEngine)
                    .putString(Prefs.PREF_KEY_START_PLACE, oldStart).commit();
        }
    }

    private static void awaitPlayback(ActivityScenario<PlayerActivity> scenario, long atLeast,
                                      Player previous) {
        final boolean[] playing = {false};
        final long deadline = SystemClock.elapsedRealtime() + 15_000;
        while (!playing[0] && SystemClock.elapsedRealtime() < deadline) {
            scenario.onActivity(activity -> {
                final Player player = PlayerActivity.player;
                playing[0] = player != null && player != previous && player.isPlaying()
                        && player.getCurrentPosition() >= atLeast;
            });
            if (!playing[0]) SystemClock.sleep(150);
        }
        assertTrue("Playback must continue automatically at " + atLeast + " ms", playing[0]);
    }
}

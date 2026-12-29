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

    @Test
    public void startupNetworkErrorReopensTheSameEngine() throws Exception {
        verifyStartupReopen("auto", true, false);
    }

    @Test
    public void startupWithoutAPictureReopensMedia3BeforeSwitching() throws Exception {
        verifyStartupReopen("auto", false, false);
    }

    @Test
    public void mpvRetriesNetworkFailureAndBlankPicture() throws Exception {
        verifyStartupReopen("mpv", true, false);
        verifyStartupReopen("mpv", false, false);
    }

    @Test
    public void experimentalMpvFallsBackForOnlyTheCurrentVideo() throws Exception {
        verifyStartupReopen("mpv", false, true);
    }

    private static void verifyStartupReopen(String engine, boolean networkFailure, boolean experimental) throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("resumeFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldStart = prefs.getString(Prefs.PREF_KEY_START_PLACE, null);
        final boolean hdr = prefs.getBoolean("mpvHdrPrototype", false);
        prefs.edit().putString("playbackEngine", engine)
                .putString(Prefs.PREF_KEY_START_PLACE, Prefs.START_OVER).commit();
        final java.lang.reflect.Field picture = PlayerActivity.class.getDeclaredField("pictureSeen");
        picture.setAccessible(true);
        final java.lang.reflect.Field listener = PlayerActivity.class.getDeclaredField("playerListener");
        listener.setAccessible(true);
        final Method noPicture = PlayerActivity.class.getDeclaredMethod("onNoPicture");
        noPicture.setAccessible(true);
        final java.lang.reflect.Field experimentalEngine =
                com.brouken.player.mpv.MpvPlayer.class.getDeclaredField("experimentalEngine");
        experimentalEngine.setAccessible(true);
        final java.lang.reflect.Field bundledForVideo =
                PlayerActivity.class.getDeclaredField("bundledMpvForCurrentVideo");
        bundledForVideo.setAccessible(true);
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            final Uri uri = Uri.parse(fixture).buildUpon()
                    .appendQueryParameter("startupTest", Long.toString(SystemClock.elapsedRealtime())).build();
            scenario.onActivity(activity -> activity.playMedia(uri, "video/*"));
            awaitPlayback(scenario, 250, null);

            final Player[] original = {null};
            scenario.onActivity(activity -> {
                original[0] = PlayerActivity.player;
                assertTrue("mpv".equals(engine)
                        == (original[0] instanceof com.brouken.player.mpv.MpvPlayer));
                try {
                    if (experimental) {
                        prefs.edit().putBoolean("mpvHdrPrototype", true).commit();
                        experimentalEngine.setBoolean(original[0], true);
                    }
                    picture.setBoolean(activity, false);
                    if (networkFailure) {
                        final Player.Listener events = (Player.Listener) listener.get(activity);
                        events.onPlayerError(new androidx.media3.common.PlaybackException(
                                "Fixture open timeout", null,
                                androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT));
                    } else {
                        noPicture.invoke(activity);
                    }
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            awaitPlayback(scenario, 250, original[0]);
            scenario.onActivity(activity -> {
                assertTrue("mpv".equals(engine)
                        == (PlayerActivity.player instanceof com.brouken.player.mpv.MpvPlayer));
                if (experimental) {
                    try {
                        assertTrue(bundledForVideo.getBoolean(activity));
                        assertTrue(prefs.getBoolean("mpvHdrPrototype", false));
                        assertTrue(!((com.brouken.player.mpv.MpvPlayer) PlayerActivity.player).usesExperimentalEngine());
                    } catch (IllegalAccessException error) {
                        throw new AssertionError(error);
                    }
                }
            });
        } finally {
            prefs.edit().putString("playbackEngine", oldEngine).putString(Prefs.PREF_KEY_START_PLACE, oldStart)
                    .putBoolean("mpvHdrPrototype", hdr).commit();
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

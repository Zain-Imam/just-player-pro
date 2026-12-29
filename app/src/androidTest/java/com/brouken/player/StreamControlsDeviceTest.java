package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class StreamControlsDeviceTest {
    @Test
    public void adaptiveQualityHasOneCheckAndTvDownFindsBottomPlayPause() {
        final String fixture = InstrumentationRegistry.getArguments().getString("adaptiveFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String engine = InstrumentationRegistry.getArguments().getString("adaptiveEngine", "media3");
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String[] keys = {"playbackEngine", "startPlace", "mediaUri", "mediaType"};
        final String[] prior = new String[keys.length];
        for (int index = 0; index < keys.length; index++) prior[index] = prefs.getString(keys[index], null);
        prefs.edit().putString("playbackEngine", engine)
                .putString("startPlace", "start").remove("mediaUri").remove("mediaType").commit();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> activity.playMedia(Uri.parse(fixture), "video/*"));
            final boolean[] ready = {false};
            final long deadline = SystemClock.elapsedRealtime() + 20_000;
            while (!ready[0] && SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity(activity -> ready[0] = activity.videoTrackCount() > 1
                        && PlayerActivity.player != null && PlayerActivity.player.getVideoSize().width > 0);
                SystemClock.sleep(200);
            }
            assertTrue("The fixture must expose multiple playable video qualities", ready[0]);
            screen.onActivity(activity -> {
                assertEquals(View.VISIBLE, activity.findViewById(R.id.playback_quality).getVisibility());
                final List<PlayerActivity.VideoChoice> choices = activity.videoChoices();
                assertTrue(choices.get(0).current());
                assertEquals(1L, choices.stream().filter(PlayerActivity.VideoChoice::current).count());
                choices.get(1).run();
            });
            if ("mpv".equals(engine)) awaitHeight(screen, 180);
            screen.onActivity(activity -> {
                final List<PlayerActivity.VideoChoice> selected = activity.videoChoices();
                assertTrue(selected.get(1).current());
                assertEquals(1L, selected.stream().filter(PlayerActivity.VideoChoice::current).count());
                selected.get(0).run();
            });
            if ("mpv".equals(engine)) awaitHeight(screen, 360);
            screen.onActivity(activity -> assertTrue(activity.videoChoices().get(0).current()));

            if (Utils.isTvBox(context)) {
                screen.onActivity(activity -> {
                    activity.<CustomPlayerView>findViewById(R.id.video_view).showController();
                });
                SystemClock.sleep(650);
                screen.onActivity(activity -> assertTrue(activity.findViewById(R.id.exo_progress).requestFocus()));
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
                screen.onActivity(activity -> assertEquals(R.id.bottom_play_pause, activity.getCurrentFocus().getId()));
            }
        } finally {
            final SharedPreferences.Editor restore = prefs.edit();
            for (int index = 0; index < keys.length; index++) restore.putString(keys[index], prior[index]);
            restore.commit();
        }
    }

    private static void awaitHeight(ActivityScenario<PlayerActivity> screen, int height) {
        final long deadline = SystemClock.elapsedRealtime() + 18_000;
        final boolean[] selected = {false};
        while (!selected[0] && SystemClock.elapsedRealtime() < deadline) {
            screen.onActivity(activity -> selected[0] = PlayerActivity.player != null
                    && PlayerActivity.player.getVideoSize().height == height
                    && activity.videoTrackCount() > 1);
            if (!selected[0]) SystemClock.sleep(150);
        }
        assertTrue("mpv did not play the expected " + height + "p rendition", selected[0]);
    }
}

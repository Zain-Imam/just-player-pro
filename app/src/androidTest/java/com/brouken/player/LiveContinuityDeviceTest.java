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

import com.brouken.player.mpv.MpvPlayer;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class LiveContinuityDeviceTest {
    @Test
    public void recentOnlineKeepsThreeLinksWithTheSameTitle() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences history = context.getSharedPreferences("recent-link-test", Context.MODE_PRIVATE);
        final String stream = "https://example.invalid/manifest?channel=";
        final Uri first = Uri.parse(stream + "1");
        final Uri second = Uri.parse(stream + "2");
        final Uri third = Uri.parse(stream + "3");
        History.clear(history);
        try {
            for (final Uri uri : new Uri[]{first, second, third, first}) {
                History.record(history, uri, "video/*");
                History.rename(history, uri, "Same livestream title", History.NAME_LAUNCHER);
                History.markPlayed(history, uri);
            }
            assertEquals(3, History.load(history).size());
            assertEquals(first, History.load(history).get(0).uri);
            History.remove(history, second);
            assertEquals(2, History.load(history).size());
            assertTrue(History.find(history, first).played);
            assertTrue(History.find(history, third).played);
        } finally {
            History.clear(history);
        }
    }

    @Test
    public void resetsOnlyTheSelectedStreamInExistingPlayerPreferences() {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String address = "https://example.invalid/" + UUID.randomUUID() + "/manifest?channel=";
        final Uri first = Uri.parse(address + "1");
        final Uri second = Uri.parse(address + "2");
        final Prefs one = new Prefs(context);
        final Prefs two = new Prefs(context);
        final SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(context);
        final String previousUri = settings.getString("mediaUri", null);
        final String previousType = settings.getString("mediaType", null);
        final String previousEngine = settings.getString("playbackEngine", null);
        try {
            one.updateMedia(context, first, "video/*");
            one.setMediaTitle("Cache test A");
            one.updatePosition(27_000, 90_000);
            one.rememberMpv();
            two.updateMedia(context, second, "video/*");
            two.setMediaTitle("Cache test B");
            assertFalse(two.startsOnMpv());
            assertEquals(0, two.getPosition());
            two.rememberMpv();
            two.updatePosition(35_000, 90_000);
            new Prefs(context).clearPlaybackCache(first, "Cache test A");
            assertFalse(one.startsOnMpv());
            assertEquals(0, one.getPosition());
            assertTrue(two.startsOnMpv());
            assertEquals(35_000, two.getPosition());
            assertEquals(previousEngine, settings.getString("playbackEngine", null));
        } finally {
            new Prefs(context).clearPlaybackCache(first, "Cache test A");
            new Prefs(context).clearPlaybackCache(second, "Cache test B");
            settings.edit().putString("mediaUri", previousUri).putString("mediaType", previousType).commit();
        }
    }

    @Test
    public void livePlaybackRecoversFromAnEarlyEndAndAdvancesAfterOneMinute() throws Exception {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String fixture = args.getString("liveFixture");
        final String engine = args.getString("liveEngine");
        assumeNotNull(fixture, engine);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String previousEngine = prefs.getString("playbackEngine", null);
        final String previousUri = prefs.getString("mediaUri", null);
        final String previousType = prefs.getString("mediaType", null);
        prefs.edit().putString("playbackEngine", engine).remove("mediaUri").remove("mediaType").commit();
        final Uri uri = Uri.parse(fixture + "/live?id=" + UUID.randomUUID());
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        final Field listener = PlayerActivity.class.getDeclaredField("playerListener");
        listener.setAccessible(true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> activity.playMedia(uri, "video/*"));
            final Probe probe = new Probe();
            final long start = SystemClock.elapsedRealtime();
            boolean interrupted = false;
            while (SystemClock.elapsedRealtime() - start < 88_000) {
                scenario.onActivity(activity -> probe.read());
                if (!interrupted && probe.live && probe.video && SystemClock.elapsedRealtime() - start > 52_000) {
                    interrupted = true;
                    assertEquals("Unexpected playback engine", "mpv".equals(engine), probe.player instanceof MpvPlayer);
                    scenario.onActivity(activity -> {
                        try {
                            ((Player.Listener) listener.get(activity)).onPlaybackStateChanged(Player.STATE_ENDED);
                        } catch (IllegalAccessException failure) {
                            throw new AssertionError(failure);
                        }
                    });
                }
                SystemClock.sleep(250);
            }
            assertTrue("Fixture never produced a playing live video", interrupted);
            assertTrue("Early live EOF did not rebuild playback", probe.replaced);
            assertTrue("No video progress after the one-minute cut, last progress at " + (probe.lastAdvance - start),
                    probe.lastAdvance - start >= 77_000);
            assertEquals("Live position should never become a resume point", 0, Prefs.savedPosition(context, uri));
        } finally {
            prefs.edit().putString("playbackEngine", previousEngine).putString("mediaUri", previousUri)
                    .putString("mediaType", previousType).commit();
        }
    }

    @Test
    public void livePlaybackStopsWhenThePlaylistReallyEnds() {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String fixture = args.getString("liveFixture");
        final String engine = args.getString("liveEngine");
        assumeNotNull(fixture, engine);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String previousEngine = prefs.getString("playbackEngine", null);
        final String previousUri = prefs.getString("mediaUri", null);
        final String previousType = prefs.getString("mediaType", null);
        prefs.edit().putString("playbackEngine", engine).remove("mediaUri").remove("mediaType").commit();
        final Uri uri = Uri.parse(fixture + "/live.m3u8?finish=1&id=" + UUID.randomUUID());
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> activity.playMedia(uri, "video/*"));
            final Probe probe = new Probe();
            final long deadline = SystemClock.elapsedRealtime() + 42_000;
            boolean playedLive = false;
            while (SystemClock.elapsedRealtime() < deadline) {
                scenario.onActivity(activity -> probe.read());
                playedLive |= probe.live && probe.lastAdvance > 0;
                if (playedLive && probe.state == Player.STATE_ENDED) break;
                SystemClock.sleep(250);
            }
            assertTrue("The event never started live", playedLive);
            assertEquals("The finished event should stop", Player.STATE_ENDED, probe.state);
            SystemClock.sleep(4_000);
            scenario.onActivity(activity -> probe.read());
            assertFalse("The finished event should not reopen", probe.replaced);
            assertEquals(Player.STATE_ENDED, probe.state);
        } finally {
            prefs.edit().putString("playbackEngine", previousEngine).putString("mediaUri", previousUri)
                    .putString("mediaType", previousType).commit();
        }
    }

    private static final class Probe {
        Player player;
        boolean live;
        boolean video;
        boolean replaced;
        long position;
        long lastAdvance;
        int state;

        void read() {
            final Player active = PlayerActivity.player;
            state = active == null ? Player.STATE_IDLE : active.getPlaybackState();
            if (active == null) return;
            if (active != player) {
                replaced |= video;
                player = active;
                position = active.getCurrentPosition();
            }
            live = active.isCurrentMediaItemLive() || active instanceof MpvPlayer && ((MpvPlayer) active).isLiveStream();
            video = active.getVideoSize().width > 0;
            final long current = active.getCurrentPosition();
            if (live && video && active.isPlaying() && Math.abs(current - position) >= 150) {
                lastAdvance = SystemClock.elapsedRealtime();
                position = current;
            }
        }
    }
}

package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.mpv.MpvPlayer;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class HlgFallbackDeviceTest {
    @Test
    public void playsAndSeeksWithTheRequestedEnginePath() throws Exception {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String sample = args.getString("hlgSample");
        final String engine = args.getString("hlgEngine");
        assumeNotNull(sample, engine);

        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String previousEngine = prefs.getString("playbackEngine", null);
        final String previousStart = prefs.getString("startPlace", null);
        final String previousMedia = prefs.getString("mediaUri", null);
        final String previousType = prefs.getString("mediaType", null);
        final boolean previousAsk = prefs.getBoolean("askResume", true);
        final boolean hadAsk = prefs.contains("askResume");
        final boolean warning = "true".equals(args.getString("hlgWarning"));
        prefs.edit().putString("playbackEngine", engine).putString("startPlace", "start")
                .putBoolean("askResume", false).remove("mediaUri").remove("mediaType").commit();
        final Field pictureSeen = PlayerActivity.class.getDeclaredField("pictureSeen");
        pictureSeen.setAccessible(true);
        final Probe probe = new Probe(pictureSeen);
        final boolean local = "true".equals(args.getString("hlgLocal"));
        final File staged = local ? File.createTempFile("jpp-hlg-audit-", ".mp4", context.getCacheDir()) : null;
        try {
            if (staged != null) {
                final java.net.URLConnection connection = new URL(sample).openConnection();
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(5_000);
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(staged)) {
                    final byte[] buffer = new byte[32 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
                assertEquals(connection.getContentLengthLong(), staged.length());
            }
            final Uri uri = staged == null ? Uri.parse(sample) : Uri.fromFile(staged);
            final Intent intent = new Intent(context, PlayerActivity.class)
                    .setDataAndType(uri, "video/*").putExtra(HomeActivity.EXTRA_FROM_HOME, true);
            try (ActivityScenario<PlayerActivity> player = ActivityScenario.launch(intent)) {
                if (warning) {
                    confirmCapabilityWarning(context);
                    player.onActivity(activity -> assertTrue(PlayerActivity.player.getPlayWhenReady()));
                    return;
                }
                final long deadline = SystemClock.elapsedRealtime() + 30_000;
                while (!probe.advancing() && SystemClock.elapsedRealtime() < deadline) {
                    player.onActivity(probe::read);
                    SystemClock.sleep(150);
                }
                Log.i("JppHlgTest", probe.describe());
                assertTrue(probe.describe(), probe.advancing());
                assertEquals(args.getString("hlgExpected", engine), probe.engine);
                if ("auto".equals(engine)) assertEquals("media3", probe.initialEngine);
                player.onActivity(activity -> PlayerActivity.player.seekTo(8_000));
                final long seekDeadline = SystemClock.elapsedRealtime() + 10_000;
                while (probe.position < 8_400 && SystemClock.elapsedRealtime() < seekDeadline) {
                    player.onActivity(probe::read);
                    SystemClock.sleep(150);
                }
                assertTrue("Playback advanced after seeking: " + probe.describe(), probe.position >= 8_400);
            }
        } finally {
            if (staged != null) staged.delete();
            final SharedPreferences.Editor editor = prefs.edit().putString("playbackEngine", previousEngine)
                    .putString("startPlace", previousStart).putString("mediaUri", previousMedia)
                    .putString("mediaType", previousType);
            if (hadAsk) editor.putBoolean("askResume", previousAsk);
            else editor.remove("askResume");
            editor.commit();
        }
    }

    private static void confirmCapabilityWarning(Context context) {
        final long deadline = SystemClock.elapsedRealtime() + 10_000;
        final String title = context.getString(R.string.capability_title);
        final String proceed = context.getString(R.string.capability_continue);
        while (SystemClock.elapsedRealtime() < deadline) {
            final AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation()
                    .getUiAutomation().getRootInActiveWindow();
            if (root != null && !root.findAccessibilityNodeInfosByText(title).isEmpty()) {
                for (final AccessibilityNodeInfo button : root.findAccessibilityNodeInfosByText(proceed)) {
                    if (button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                        return;
                    }
                }
            }
            SystemClock.sleep(150);
        }
        throw new AssertionError("Playback warning or its continue button was missing");
    }

    private static final class Probe {
        final Field rendered;
        String initialEngine;
        String engine;
        Player player;
        long firstPlaying = -1;
        long position;
        long buffered;
        boolean picture;
        int state;
        String error;
        String video;
        String playbackFlags;

        Probe(Field rendered) {
            this.rendered = rendered;
        }

        void read(PlayerActivity activity) {
            final Player active = PlayerActivity.player;
            if (active == null) return;
            if (player != active) {
                player = active;
                engine = active instanceof MpvPlayer ? "mpv" : "media3";
                if (initialEngine == null) initialEngine = engine;
                firstPlaying = -1;
                Log.i("JppHlgTest", "Engine started: " + engine);
            }
            position = active.getCurrentPosition();
            buffered = active.getBufferedPosition();
            state = active.getPlaybackState();
            playbackFlags = "mode=" + activity.mPrefs.playbackEngine + ", playWhenReady="
                    + active.getPlayWhenReady() + ", suppression=" + active.getPlaybackSuppressionReason()
                    + ", live=" + active.isCurrentMediaItemLive() + ", audio="
                    + active.getCurrentTracks().isTypeSelected(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                    + ", mpvSupported=" + MpvPlayer.isSupported();
            error = active.getPlayerError() == null ? "none" : active.getPlayerError().getErrorCodeName();
            for (final androidx.media3.common.Tracks.Group group : active.getCurrentTracks().getGroups()) {
                if (group.getType() != androidx.media3.common.C.TRACK_TYPE_VIDEO || !group.isSelected()) continue;
                for (int index = 0; index < group.length; index++) {
                    if (!group.isTrackSelected(index)) continue;
                    final androidx.media3.common.Format format = group.getTrackFormat(index);
                    video = format.sampleMimeType + "/" + format.codecs + "/" + format.colorInfo;
                }
            }
            if (active.isPlaying() && firstPlaying < 0) firstPlaying = position;
            try {
                picture = rendered.getBoolean(activity);
            } catch (IllegalAccessException failure) {
                throw new AssertionError(failure);
            }
        }

        boolean advancing() {
            return picture && firstPlaying >= 0 && position - firstPlaying >= 1_000;
        }

        String describe() {
            return "Initial engine=" + initialEngine + ", current engine=" + engine
                    + ", state=" + state + ", position=" + position + ", buffered=" + buffered
                    + ", picture=" + picture + ", video=" + video + ", error=" + error + ", " + playbackFlags;
        }
    }
}

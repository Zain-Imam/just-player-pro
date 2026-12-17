package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.util.Log;

import androidx.media3.common.C;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.mpv.MpvPlayer;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class PlaybackMatrixDeviceTest {
    @Test
    public void exercisesSelectedPlaybackCases() {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String base = args.getString("matrixBase");
        final String engine = args.getString("matrixEngine");
        final String cases = args.getString("matrixCases");
        assumeNotNull(base, engine, cases);
        final long seekWaitMs = Long.parseLong(args.getString("matrixSeekWaitMs", "8000"));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String[] keys = {"playbackEngine", "startPlace", "mediaUri", "mediaType"};
        final String[] original = new String[keys.length];
        for (int i = 0; i < keys.length; i++) original[i] = prefs.getString(keys[i], null);
        final List<String> failures = new ArrayList<>();
        try {
            for (String item : cases.split(",")) {
                final String[] parts = item.split(":", 2);
                final String mode = parts[0];
                final String name = parts[1];
                prefs.edit().putString("playbackEngine", engine).putString("startPlace", "start")
                        .remove("mediaUri").remove("mediaType").commit();
                final String label = engine + " " + item;
                try {
                    publish("PASS " + label + " " + play(context, base, mode, name, engine, seekWaitMs));
                } catch (Exception | AssertionError failure) {
                    final String summary = label + " " + failure.getMessage();
                    failures.add(summary);
                    publish("FAIL " + summary);
                }
            }
        } finally {
            final SharedPreferences.Editor editor = prefs.edit();
            for (int i = 0; i < keys.length; i++) editor.putString(keys[i], original[i]);
            editor.commit();
        }
        assertTrue(String.join("\n", failures), failures.isEmpty());
    }

    private static void publish(String result) {
        Log.i("JppMatrix", result);
        final android.os.Bundle output = new android.os.Bundle();
        output.putString("stream", "\n" + result + "\n");
        InstrumentationRegistry.getInstrumentation().sendStatus(2, output);
    }

    private static String play(Context context, String base, String mode, String name, String engine,
                               long seekWaitMs) throws Exception {
        final boolean audio = mode.equals("audio") || mode.equals("remoteAudio");
        final boolean seek = mode.equals("localSeek") || mode.equals("remoteSeek");
        final boolean live = mode.equals("live");
        final boolean expectedError = mode.startsWith("bad") || mode.equals("tls");
        final boolean stage = mode.startsWith("local") || mode.equals("audio") || mode.equals("badLocal");
        final String mime = audio ? "audio/*" : "video/*";
        final File local = stage ? File.createTempFile("jpp-matrix-", "-" + name, context.getCacheDir()) : null;
        try {
            if (local != null) {
                final URLConnection connection = new URL(base + "/" + name).openConnection();
                connection.setConnectTimeout(5_000);
                connection.setReadTimeout(5_000);
                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(local)) {
                    final byte[] buffer = new byte[32 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
            }
            final Uri uri = local == null ? Uri.parse(base + "/" + name) : Uri.fromFile(local);
            final Intent intent = new Intent(context, PlayerActivity.class)
                    .putExtra(HomeActivity.EXTRA_FROM_HOME, true);
            try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
                scenario.onActivity(activity -> activity.playMedia(uri, mime));
                final Probe probe = new Probe();
                final long deadline = SystemClock.elapsedRealtime() + 19_000;
                while (!probe.advancing(audio) && probe.error == null && SystemClock.elapsedRealtime() < deadline) {
                    scenario.onActivity(activity -> probe.read());
                    SystemClock.sleep(160);
                }
                if (expectedError) {
                    assertTrue("Expected a playback error: " + probe, probe.error != null && !probe.advancing(audio));
                    if (mode.equals("tls")) {
                        assertTrue("Expected an HTTP response from the unsigned endpoint: " + probe,
                                PlaybackException.getErrorCodeName(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
                                        .equals(probe.error)
                                        || PlaybackException.getErrorCodeName(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
                                        .equals(probe.error));
                    }
                    return probe.toString();
                }
                assertTrue(probe.toString(), probe.advancing(audio));
                assertTrue(probe.toString(), "auto".equals(engine) || engine.equals(probe.engine));
                assertTrue(probe.toString(), !live || probe.live || "mpv".equals(probe.engine));
                if (seek) {
                    assertTrue("Seek unavailable: " + probe, probe.seekable);
                    scenario.onActivity(activity -> PlayerActivity.player.seekTo(5_000));
                    final long seekDeadline = SystemClock.elapsedRealtime() + seekWaitMs;
                    while (probe.position < 5_350 && probe.error == null
                            && SystemClock.elapsedRealtime() < seekDeadline) {
                        scenario.onActivity(activity -> probe.read());
                        SystemClock.sleep(160);
                    }
                    assertTrue("Did not advance after seeking: " + probe, probe.position >= 5_350);
                }
                return probe.toString();
            }
        } finally {
            if (local != null) local.delete();
        }
    }

    private static final class Probe {
        String engine;
        String error;
        String errorDetail;
        long position;
        long firstPosition = -1;
        int width;
        int state;
        boolean audio;
        boolean playing;
        boolean live;
        boolean seekable;

        void read() {
            final Player player = PlayerActivity.player;
            if (player == null) return;
            final String current = player instanceof MpvPlayer ? "mpv" : "media3";
            if (!current.equals(engine)) firstPosition = -1;
            engine = current;
            final PlaybackException failure = player.getPlayerError();
            error = failure == null ? null : failure.getErrorCodeName();
            errorDetail = failure == null || failure.getMessage() == null ? ""
                    : failure.getMessage().replaceAll("https?://\\S+", "[stream address]");
            state = player.getPlaybackState();
            playing = player.isPlaying();
            position = player.getCurrentPosition();
            if (playing && firstPosition < 0) firstPosition = position;
            width = player.getVideoSize().width;
            audio = player.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_AUDIO);
            live = player.isCurrentMediaItemLive();
            seekable = player.isCurrentMediaItemSeekable();
        }

        boolean advancing(boolean audioOnly) {
            return playing && firstPosition >= 0 && position - firstPosition >= 550
                    && (audioOnly ? audio : width > 0);
        }

        @Override
        public String toString() {
            return "engine=" + engine + " state=" + state + " position=" + position + " width=" + width
                    + " audio=" + audio + " live=" + live + " seekable=" + seekable + " error=" + error
                    + " detail=" + errorDetail;
        }
    }
}

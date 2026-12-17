package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class SubtitleBadgeDeviceTest {
    @Test
    public void remembersEmbeddedAndAttachedFormatsForBothEngines() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("subtitleFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        try {
            for (final String engine : new String[]{"media3", "mpv"}) {
                final Uri video = Uri.parse(fixture).buildUpon().appendQueryParameter("engine", engine).build();
                final String key = "subtitleFormats:" + video;
                prefs.edit().putString("playbackEngine", engine).remove(key).commit();
                final Intent intent = new Intent(context, PlayerActivity.class)
                        .putExtra(HomeActivity.EXTRA_FROM_HOME, true);
                try (ActivityScenario<PlayerActivity> player = ActivityScenario.launch(intent)) {
                    player.onActivity(activity -> activity.playMedia(video, "video/*"));
                    awaitBadge(prefs, key, "SRT INT", "VTT INT");
                    final File sidecar = File.createTempFile("badge-sidecar-", ".srt", context.getCacheDir());
                    try {
                        try (FileOutputStream output = new FileOutputStream(sidecar)) {
                            output.write("1\n00:00:00,100 --> 00:00:05,000\nExternal demo\n"
                                    .getBytes(StandardCharsets.UTF_8));
                        }
                        player.onActivity(activity -> activity.attachFoundSubtitle(Uri.fromFile(sidecar)));
                        awaitBadge(prefs, key, "SRT INT/EXT", "VTT INT");
                    } finally {
                        sidecar.delete();
                    }
                } finally {
                    prefs.edit().remove(key).apply();
                }
            }
        } finally {
            prefs.edit().putString("playbackEngine", oldEngine).commit();
        }
    }

    private static void awaitBadge(SharedPreferences prefs, String key, String first, String second) {
        final long deadline = SystemClock.elapsedRealtime() + 12_000;
        String label;
        do {
            label = prefs.getString(key, "");
            if (label.contains(first) && label.contains(second)) return;
            SystemClock.sleep(150);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue("Expected " + first + " and " + second + " but saw " + label,
                label.contains(first) && label.contains(second));
    }
}

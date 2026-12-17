package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.mpv.MpvPlayer;

import org.junit.Test;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class OnlineStreamDeviceTest {
    @Test
    public void playsManifestWithoutFileExtensionOrRecoversFromStall() {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String fixture = args.getString("streamFixture");
        final String engine = args.getString("streamEngine");
        assumeNotNull(fixture, engine);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String previousEngine = prefs.getString("playbackEngine", null);
        final String previousStart = prefs.getString("startPlace", null);
        final String previousMedia = prefs.getString("mediaUri", null);
        final String previousType = prefs.getString("mediaType", null);
        final boolean stall = "true".equals(args.getString("streamStall"));
        prefs.edit().putString("playbackEngine", engine).putString("startPlace", "start")
                .remove("mediaUri").remove("mediaType").commit();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> scenario = ActivityScenario.launch(intent)) {
            scenario.onActivity(activity -> activity.playMedia(
                    Uri.parse(fixture + (stall ? "/stalled" : "/manifest")), "video/*"));
            if (stall) {
                awaitTimeoutAndCancel(context, "auto".equals(engine) ? 80_000 : 45_000);
                scenario.onActivity(activity -> activity.playMedia(Uri.parse(fixture + "/video.mp4"), "video/mp4"));
            }
            final long deadline = SystemClock.elapsedRealtime() + 30_000;
            final boolean[] advancing = {false};
            while (!advancing[0] && SystemClock.elapsedRealtime() < deadline) {
                scenario.onActivity(activity -> {
                    final Player player = PlayerActivity.player;
                    advancing[0] = player != null && player.isPlaying()
                            && player.getCurrentPosition() > 1_000 && player.getVideoSize().width > 0
                            && ("mpv".equals(engine) == (player instanceof MpvPlayer))
                            && (stall || player.isCurrentMediaItemLive() || player instanceof MpvPlayer);
                });
                SystemClock.sleep(150);
            }
            assertTrue("Expected video playback on " + engine, advancing[0]);
        } finally {
            prefs.edit().putString("playbackEngine", previousEngine).putString("startPlace", previousStart)
                    .putString("mediaUri", previousMedia).putString("mediaType", previousType).commit();
        }
    }

    private static void awaitTimeoutAndCancel(Context context, long timeoutMs) {
        final long deadline = SystemClock.elapsedRealtime() + timeoutMs;
        final String title = context.getString(R.string.playback_connection_failed);
        final String cancel = context.getString(android.R.string.cancel);
        while (SystemClock.elapsedRealtime() < deadline) {
            final AccessibilityNodeInfo root = InstrumentationRegistry.getInstrumentation()
                    .getUiAutomation().getRootInActiveWindow();
            if (root != null && !root.findAccessibilityNodeInfosByText(title).isEmpty()) {
                for (AccessibilityNodeInfo button : root.findAccessibilityNodeInfosByText(cancel)) {
                    if (button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                        return;
                    }
                }
            }
            SystemClock.sleep(200);
        }
        throw new AssertionError("A stalled stream did not show the dismissible connection message");
    }
}

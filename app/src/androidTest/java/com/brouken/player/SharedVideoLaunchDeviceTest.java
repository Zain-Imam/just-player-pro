package com.brouken.player;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.SpannableString;
import android.util.Base64;
import android.widget.TextView;

import androidx.media3.common.Player;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class SharedVideoLaunchDeviceTest {
    @Test
    public void exhaustedTemporaryFailuresOfferRetry() {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String fixture = args.getString("unresponsiveFixture");
        assumeNotNull(fixture);
        final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        final Context context = instrumentation.getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String engine = prefs.getString("playbackEngine", null);
        final String media = prefs.getString("mediaUri", null);
        final String type = prefs.getString("mediaType", null);
        prefs.edit().putString("playbackEngine", args.getString("entryEngine", "media3"))
                .remove("mediaUri").remove("mediaType").commit();
        final Intent open = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(open)) {
            screen.onActivity(activity -> activity.playMedia(Uri.parse(fixture), "video/mp4"));
            final android.app.UiAutomation ui = instrumentation.getUiAutomation();
            final long deadline = SystemClock.elapsedRealtime() + 55_000;
            while (SystemClock.elapsedRealtime() < deadline) {
                final android.view.accessibility.AccessibilityNodeInfo root = ui.getRootInActiveWindow();
                if (root != null && !root.findAccessibilityNodeInfosByText(
                        context.getString(R.string.playback_stream_unresponsive)).isEmpty()) {
                    assertTrue("A transient stream error must offer Retry", !root.findAccessibilityNodeInfosByText(
                            context.getString(R.string.network_retry)).isEmpty());
                    return;
                }
                SystemClock.sleep(200);
            }
            throw new AssertionError("Expected a retryable stream error after the temporary failures");
        } finally {
            prefs.edit().putString("playbackEngine", engine).putString("mediaUri", media)
                    .putString("mediaType", type).commit();
        }
    }

    @Test
    public void slowAndTemporarilyUnavailableStreamsOpen() {
        final android.os.Bundle args = InstrumentationRegistry.getArguments();
        final String slow = args.getString("slowFixture");
        final String retry = args.getString("retryFixture");
        assumeNotNull(slow, retry);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldStart = prefs.getString("startPlace", null);
        final String oldScreen = prefs.getString("startOn", null);
        final String oldMedia = prefs.getString("mediaUri", null);
        final String oldType = prefs.getString("mediaType", null);
        prefs.edit().putString("playbackEngine", args.getString("entryEngine", "media3"))
                .putString("startPlace", Prefs.START_OVER).putString("startOn", HomeActivity.START_ON_HOME).commit();
        try {
            for (String fixture : new String[]{slow, retry}) {
                prefs.edit().remove("mediaUri").remove("mediaType").commit();
                final Uri uri = Uri.parse(fixture).buildUpon().appendQueryParameter(
                        "startup", java.util.UUID.randomUUID().toString()).build();
                final Intent open = new Intent(context, PlayerActivity.class)
                        .putExtra(HomeActivity.EXTRA_FROM_HOME, true);
                try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(open)) {
                    screen.onActivity(activity -> activity.playMedia(uri, "video/mp4"));
                    awaitPlaying(screen, uri, 45_000);
                    if (Utils.isTvBox(context) && fixture.equals(slow)) {
                        screen.onActivity(activity -> activity.playerView.showController());
                        SystemClock.sleep(650);
                        screen.onActivity(activity -> {
                            final CustomDefaultTimeBar timeline = activity.findViewById(R.id.exo_progress);
                            assertTrue("The outline needs room below the timeline's center",
                                    timeline.getHeight() - timeline.scrubberBar.exactCenterY() >= Utils.dpToPx(14));
                        });
                    }
                }
            }
        } finally {
            prefs.edit().putString("playbackEngine", oldEngine).putString("startPlace", oldStart)
                    .putString("startOn", oldScreen).putString("mediaUri", oldMedia)
                    .putString("mediaType", oldType).commit();
        }
    }

    @Test
    public void sharedLinkPlaysOnColdStartupAndReplacesAnOpenVideo() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("entryFixture");
        final String engine = InstrumentationRegistry.getArguments().getString("entryEngine", "media3");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String[] keys = {"playbackEngine", "startPlace", "startOn", "mediaUri", "mediaType"};
        final String[] original = new String[keys.length];
        for (int i = 0; i < keys.length; i++) original[i] = prefs.getString(keys[i], null);

        final Uri oldVideo = Uri.parse(fixture + "?entry=interrupted");
        final Uri cold = Uri.parse(fixture + "?entry=cold");
        final Uri warm = Uri.parse(fixture + "?entry=warm");
        final Uri fromHome = Uri.parse(fixture + "?entry=home");
        final Uri view = Uri.parse(fixture + "?entry=view");
        PlaybackRecovery.wasInterrupted(context, oldVideo);
        final Field interrupted = PlaybackRecovery.class.getDeclaredField("interrupted");
        interrupted.setAccessible(true);
        final Object oldInterruption = interrupted.get(null);
        prefs.edit().putString("playbackEngine", engine).putString("startPlace", Prefs.START_OVER)
                .putString("startOn", HomeActivity.START_ON_HOME)
                .putString("mediaUri", oldVideo.toString()).putString("mediaType", "video/mp4").commit();
        interrupted.set(null, Base64.encodeToString(MessageDigest.getInstance("SHA-256")
                .digest(oldVideo.toString().getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP));
        try {
            try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(
                    share(context, "  " + cold + "\n"))) {
                awaitPlaying(screen, cold);
                final Class<com.brouken.player.ytdlp.WebVideo.Failure> failureType =
                        com.brouken.player.ytdlp.WebVideo.Failure.class;
                final java.lang.reflect.Constructor<?> newFailure = failureType.getDeclaredConstructor(int.class, String.class);
                newFailure.setAccessible(true);
                final Object failure = newFailure.newInstance(
                        com.brouken.player.ytdlp.WebVideo.Failure.NETWORK, "Test website timeout");
                final java.lang.reflect.Method showFailure = PlayerActivity.class.getDeclaredMethod("showWebFailure", failureType);
                showFailure.setAccessible(true);
                final Field failureDialog = PlayerActivity.class.getDeclaredField("webFailureDialog");
                failureDialog.setAccessible(true);
                screen.onActivity(activity -> {
                    PlayerActivity.player.pause();
                    try {
                        showFailure.invoke(activity, failure);
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                    activity.startActivity(share(context, new SpannableString("Watch this\n" + warm)));
                });
                awaitPlaying(screen, warm);
                screen.onActivity(activity -> {
                    try {
                        assertEquals("A fresh link should dismiss the previous website error", null,
                                failureDialog.get(activity));
                    } catch (IllegalAccessException e) {
                        throw new AssertionError(e);
                    }
                });
                screen.onActivity(activity -> activity.startActivity(share(context, "No video link here")));
                InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                screen.onActivity(activity -> assertEquals(warm, PlayerActivity.player
                        .getCurrentMediaItem().localConfiguration.uri));
                final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
                final Instrumentation.ActivityMonitor home = instrumentation.addMonitor(
                        HomeActivity.class.getName(), null, false);
                try {
                    screen.onActivity(activity -> activity.startActivity(new Intent(activity, HomeActivity.class)));
                    assertTrue("Home must be above the player before sharing again",
                            instrumentation.waitForMonitorWithTimeout(home, 8_000) != null);
                    instrumentation.waitForIdleSync();
                    context.startActivity(new Intent(Intent.ACTION_SEND).setPackage(context.getPackageName())
                            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, fromHome.toString())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    awaitPlaying(screen, fromHome);
                } finally {
                    instrumentation.removeMonitor(home);
                }
            }
            final Intent openWith = new Intent(Intent.ACTION_VIEW, view, context, PlayerActivity.class)
                    .setDataAndType(view, "video/mp4");
            try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(openWith)) {
                awaitPlaying(screen, view);
            }
        } finally {
            interrupted.set(null, oldInterruption);
            final SharedPreferences.Editor restore = prefs.edit();
            for (int i = 0; i < keys.length; i++) restore.putString(keys[i], original[i]);
            restore.commit();
        }
    }

    @Test
    public void selectingPlaybackTitleOpensAndroidShareChooser() throws Exception {
        final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        final String fixture = InstrumentationRegistry.getArguments().getString("entryFixture");
        assumeNotNull(fixture);
        final Context context = instrumentation.getTargetContext();
        final Uri uri = Uri.parse(fixture + "?entry=title-share-" + SystemClock.elapsedRealtime());
        final Intent open = new Intent(Intent.ACTION_VIEW, uri, context, PlayerActivity.class)
                .setDataAndType(uri, "video/mp4");
        final Intent chooser = Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain"), null);
        final String chooserActivity = chooser.resolveActivity(context.getPackageManager()).getClassName();
        final boolean tv = context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK);
        final Field titleField = PlayerActivity.class.getDeclaredField("titleView");
        titleField.setAccessible(true);
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(open)) {
            awaitPlaying(screen, uri);
            final TextView[] title = {null};
            screen.onActivity(activity -> {
                try {
                    title[0] = (TextView) titleField.get(activity);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
                activity.playerView.setControllerShowTimeoutMs(0);
                activity.playerView.showController();
            });
            final boolean[] controlsVisible = {false};
            final long controlsLimit = SystemClock.elapsedRealtime() + 5_000;
            do {
                screen.onActivity(activity -> controlsVisible[0] = activity.playerView.isControllerFullyVisible());
                if (!controlsVisible[0]) SystemClock.sleep(125);
            } while (!controlsVisible[0] && SystemClock.elapsedRealtime() < controlsLimit);
            assertTrue("Playback controls must be visible before selecting the title", controlsVisible[0]);
            if (tv) {
                shell(instrumentation, "input keyevent KEYCODE_DPAD_UP");
                screen.onActivity(activity ->
                        assertTrue("The TV remote can focus the title", title[0].requestFocus()));
                shell(instrumentation, "input keyevent KEYCODE_DPAD_CENTER");
            } else {
                final int[] position = new int[2];
                screen.onActivity(activity -> {
                    title[0].getLocationOnScreen(position);
                    position[0] += title[0].getWidth() / 4;
                    position[1] += title[0].getHeight() / 2;
                });
                shell(instrumentation, "input tap " + position[0] + " " + position[1]);
            }
            final long limit = SystemClock.elapsedRealtime() + 8_000;
            boolean visible;
            do {
                visible = Arrays.stream(shell(instrumentation, "dumpsys activity activities").split("\\r?\\n"))
                        .anyMatch(line -> (line.contains("topResumedActivity=") || line.contains("mResumedActivity:"))
                                && line.contains(chooserActivity.substring(chooserActivity.lastIndexOf('.') + 1)));
                if (!visible) SystemClock.sleep(125);
            } while (!visible && SystemClock.elapsedRealtime() < limit);
            assertTrue("Selecting the title must open the Android share chooser", visible);
        } finally {
            shell(instrumentation, "input keyevent KEYCODE_BACK");
        }
    }

    @Test
    public void androidCanShareTwiceWithHomeOpenedBetweenShares() throws Exception {
        final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        final String fixture = InstrumentationRegistry.getArguments().getString("entryFixture");
        assumeNotNull(fixture);
        final Context context = instrumentation.getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldStart = prefs.getString("startPlace", null);
        final String oldScreen = prefs.getString("startOn", null);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldMedia = prefs.getString("mediaUri", null);
        final String oldType = prefs.getString("mediaType", null);
        final String engine = InstrumentationRegistry.getArguments().getString("entryEngine", "media3");
        final String target = context.getPackageName();
        final Uri first = Uri.parse(fixture + "?entry=android-first-" + SystemClock.elapsedRealtime());
        final Uri second = Uri.parse(fixture + "?entry=android-second-" + SystemClock.elapsedRealtime());
        prefs.edit().putString("startOn", HomeActivity.START_ON_HOME).putString("startPlace", Prefs.START_OVER)
                .putString("playbackEngine", engine).commit();
        try {
            shareFromAndroid(instrumentation, target, first.toString());
            awaitAndroidPlayback(instrumentation, first);

            shell(instrumentation, "am start -n " + target + "/com.brouken.player.HomeActivity");
            final long limit = SystemClock.elapsedRealtime() + 8_000;
            boolean home;
            do {
                home = Arrays.stream(shell(instrumentation, "dumpsys activity activities").split("\\r?\\n"))
                        .anyMatch(line -> (line.contains("topResumedActivity=") || line.contains("mResumedActivity:"))
                                && line.contains(target + "/com.brouken.player.HomeActivity"));
                if (!home) SystemClock.sleep(125);
            } while (!home && SystemClock.elapsedRealtime() < limit);
            assertTrue("Home must be in the foreground between the two Android shares", home);

            shareFromAndroid(instrumentation, target, "Copied video link " + second);
            awaitAndroidPlayback(instrumentation, second);
        } finally {
            instrumentation.runOnMainSync(() -> {
                if (PlayerActivity.player != null) PlayerActivity.player.pause();
            });
            prefs.edit().putString("startPlace", oldStart).putString("startOn", oldScreen)
                    .putString("playbackEngine", oldEngine).putString("mediaUri", oldMedia)
                    .putString("mediaType", oldType).commit();
        }
    }

    private static void shareFromAndroid(Instrumentation instrumentation, String target, String text)
            throws IOException {
        final Intent intent = new Intent(Intent.ACTION_SEND).setPackage(target).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        shell(instrumentation, "am start " + intent.toUri(Intent.URI_INTENT_SCHEME));
    }

    private static String shell(Instrumentation instrumentation, String command) throws IOException {
        try (InputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.getUiAutomation().executeShellCommand(command))) {
            final ByteArrayOutputStream result = new ByteArrayOutputStream();
            final byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) result.write(buffer, 0, count);
            return new String(result.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static void awaitAndroidPlayback(Instrumentation instrumentation, Uri uri) {
        final boolean[] playing = {false};
        final long limit = SystemClock.elapsedRealtime() + 45_000;
        do {
            instrumentation.runOnMainSync(() -> playing[0] = playing(uri));
            if (!playing[0]) SystemClock.sleep(125);
        } while (!playing[0] && SystemClock.elapsedRealtime() < limit);
        assertTrue("The Android share must forward the new link and start the video", playing[0]);
    }

    private static Intent share(Context context, CharSequence text) {
        return new Intent(Intent.ACTION_SEND).setClass(context, PlayerActivity.class)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static void awaitPlaying(ActivityScenario<PlayerActivity> screen, Uri uri) {
        awaitPlaying(screen, uri, 18_000);
    }

    private static void awaitPlaying(ActivityScenario<PlayerActivity> screen, Uri uri, long timeoutMs) {
        final boolean[] playing = {false};
        final long limit = SystemClock.elapsedRealtime() + timeoutMs;
        do {
            screen.onActivity(activity -> playing[0] = playing(uri));
            if (!playing[0]) SystemClock.sleep(125);
        } while (!playing[0] && SystemClock.elapsedRealtime() < limit);
        assertTrue("Expected the newly opened video to be playing", playing[0]);
    }

    private static boolean playing(Uri uri) {
        final Player player = PlayerActivity.player;
        return player != null && player.getCurrentMediaItem() != null
                && player.getCurrentMediaItem().localConfiguration != null
                && uri.equals(player.getCurrentMediaItem().localConfiguration.uri)
                && player.isPlaying() && player.getCurrentPosition() > 300;
    }
}

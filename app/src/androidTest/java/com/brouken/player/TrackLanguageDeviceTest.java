package com.brouken.player;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.SystemClock;

import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeNotNull;

public class TrackLanguageDeviceTest {
    @Test
    public void subtitlesCanStartOffAndStillBeSelectedManually() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("languageFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldOrder = prefs.getString("languageSubtitlePriority", null);
        final String oldMemory = prefs.getString("trackMemory", null);
        final boolean oldOff = prefs.getBoolean("subtitlesOffByDefault", false);
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        final java.lang.reflect.Method choose = PlayerActivity.class.getDeclaredMethod(
                "chooseTextTrack", Tracks.Group.class, int.class);
        choose.setAccessible(true);
        try {
            for (String engine : new String[]{"media3", "mpv"}) {
                prefs.edit().putBoolean("subtitlesOffByDefault", true).putString("playbackEngine", engine)
                        .putString("languageSubtitlePriority", "tur").commit();
                final Uri file = Uri.parse(fixture).buildUpon()
                        .appendQueryParameter("subtitlesOff", java.util.UUID.randomUUID().toString()).build();
                try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
                    screen.onActivity(activity -> activity.playMedia(file, "video/x-matroska"));
                    awaitText(screen, false);
                    screen.onActivity(activity -> {
                        for (Tracks.Group group : PlayerActivity.player.getCurrentTracks().getGroups()) {
                            if (group.getType() == C.TRACK_TYPE_TEXT && group.isTrackSupported(0)) {
                                try {
                                    choose.invoke(activity, group, 0);
                                    return;
                                } catch (ReflectiveOperationException e) {
                                    throw new AssertionError(e);
                                }
                            }
                        }
                        throw new AssertionError("The subtitle tracks must remain available");
                    });
                    awaitText(screen, true);
                }
                try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
                    screen.onActivity(activity -> activity.playMedia(file, "video/x-matroska"));
                    awaitText(screen, true);
                }
            }
        } finally {
            prefs.edit().putBoolean("subtitlesOffByDefault", oldOff).putString("playbackEngine", oldEngine)
                    .putString("languageSubtitlePriority", oldOrder).putString("trackMemory", oldMemory).commit();
        }
    }

    private static void awaitText(ActivityScenario<PlayerActivity> screen, boolean selected) {
        final boolean[] ready = {false};
        final long limit = SystemClock.elapsedRealtime() + 18_000;
        while (!ready[0] && SystemClock.elapsedRealtime() < limit) {
            screen.onActivity(activity -> {
                final Player player = PlayerActivity.player;
                if (player == null || !player.isPlaying()) return;
                final Tracks tracks = player.getCurrentTracks();
                ready[0] = tracks.containsType(C.TRACK_TYPE_TEXT)
                        && tracks.isTypeSelected(C.TRACK_TYPE_TEXT) == selected;
            });
            if (!ready[0]) SystemClock.sleep(120);
        }
        org.junit.Assert.assertTrue(selected ? "Expected a selected subtitle" : "Expected subtitles to start off", ready[0]);
    }

    @Test
    public void rememberedSubtitleWinsBeforeThePreferredLanguageAppears() {
        final String fixture = InstrumentationRegistry.getArguments().getString("languageFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String oldEngine = prefs.getString("playbackEngine", null);
        final String oldOrder = prefs.getString("languageSubtitlePriority", null);
        final String oldMemory = prefs.getString("trackMemory", null);
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        try {
            for (String engine : new String[]{"media3", "mpv"}) {
                final Uri file = Uri.parse(fixture).buildUpon()
                        .appendQueryParameter("replacementFile", java.util.UUID.randomUUID().toString()).build();
                final TrackMemory.Pick english = new TrackMemory.Pick();
                english.language = androidx.media3.common.util.Util.normalizeLanguageCode("eng");
                TrackMemory.save(prefs, C.TRACK_TYPE_TEXT, FilmKey.of(context, file, null), null, english);
                prefs.edit().putString("playbackEngine", engine)
                        .putString("languageSubtitlePriority", "tur, eng").commit();
                final java.util.List<String> seen = new java.util.ArrayList<>();
                try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
                    screen.onActivity(activity -> {
                        activity.playMedia(file, "video/x-matroska");
                        PlayerActivity.player.addListener(new Player.Listener() {
                            @Override public void onTracksChanged(Tracks tracks) {
                                seen.add(language(tracks, C.TRACK_TYPE_TEXT));
                            }
                        });
                    });
                    final boolean[] englishPlaying = {false};
                    final long limit = SystemClock.elapsedRealtime() + 18_000;
                    while (!englishPlaying[0] && SystemClock.elapsedRealtime() < limit) {
                        screen.onActivity(activity -> {
                            final Player player = PlayerActivity.player;
                            englishPlaying[0] = player != null && player.isPlaying()
                                    && "en".equals(language(player.getCurrentTracks(), C.TRACK_TYPE_TEXT));
                        });
                        if (!englishPlaying[0]) SystemClock.sleep(150);
                    }
                    org.junit.Assert.assertTrue(engine + " restores the saved English track", englishPlaying[0]);
                    screen.onActivity(activity -> org.junit.Assert.assertFalse(
                            engine + " selected Turkish before the remembered track", seen.contains("tr")));
                }
            }
        } finally {
            prefs.edit().putString("playbackEngine", oldEngine).putString("languageSubtitlePriority", oldOrder)
                    .putString("trackMemory", oldMemory).commit();
        }
    }

    @Test
    public void bothEnginesRespectOriginalAndLanguageOrder() {
        final String fixture = InstrumentationRegistry.getArguments().getString("languageFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final String[] keys = {"playbackEngine", "languageAudio", "languageAudioPriority",
                "languageSubtitlePriority", "showOnlyPreferredSubtitleLanguages"};
        final java.util.Map<String, ?> previous = prefs.getAll();
        try {
            for (String engine : new String[]{"media3", "mpv"}) {
                verify(context, prefs, fixture, engine, Prefs.TRACK_ORIGINAL, "eng", "fra, tur", "ja", "tr");
                verify(context, prefs, fixture, engine, "eng", "", "fra, eng", "en", "en");
                verify(context, prefs, fixture, engine, "eng", "fra, jpn", "tur, eng", "ja", "tr");
            }
        } finally {
            final SharedPreferences.Editor restore = prefs.edit();
            for (String key : keys) {
                final Object value = previous.get(key);
                if (value instanceof Boolean) restore.putBoolean(key, (Boolean) value);
                else if (value instanceof String) restore.putString(key, (String) value);
                else restore.remove(key);
            }
            restore.commit();
        }
    }

    @Test
    public void estimatedEndTimeIsOptionalAndUsesPlaybackSpeed() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("languageFixture");
        assumeNotNull(fixture);
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final boolean old = prefs.getBoolean("showPlaybackEndsAt", false);
        final String engine = prefs.getString("playbackEngine", null);
        prefs.edit().putBoolean("showPlaybackEndsAt", false).putString("playbackEngine", "media3").commit();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        final java.lang.reflect.Method update = PlayerActivity.class.getDeclaredMethod("updatePlaybackEndsAt");
        update.setAccessible(true);
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
            final Uri file = Uri.parse(fixture).buildUpon().appendQueryParameter("endTimeTest", "1").build();
            screen.onActivity(activity -> activity.playMedia(file, "video/x-matroska"));
            final boolean[] ready = {false};
            final long deadline = SystemClock.elapsedRealtime() + 12_000;
            while (!ready[0] && SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity(activity -> {
                    final Player player = PlayerActivity.player;
                    ready[0] = player != null && player.getDuration() >= 20_000;
                });
                if (!ready[0]) SystemClock.sleep(100);
            }
            org.junit.Assert.assertTrue(ready[0]);
            screen.onActivity(activity -> {
                final Player player = PlayerActivity.player;
                player.pause();
                ((androidx.media3.ui.PlayerView) activity.findViewById(R.id.video_view)).showController();
                final android.widget.TextView label = activity.findViewById(R.id.playback_ends_at);
                try {
                    update.invoke(activity);
                    assertEquals(android.view.View.GONE, label.getVisibility());
                    prefs.edit().putBoolean("showPlaybackEndsAt", true).commit();
                    player.setPlaybackSpeed(0.25f);
                    update.invoke(activity);
                    assertEquals(android.view.View.VISIBLE, label.getVisibility());
                    final String slower = label.getText().toString();
                    player.setPlaybackSpeed(2f);
                    update.invoke(activity);
                    org.junit.Assert.assertNotEquals(slower, label.getText().toString());
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
        } finally {
            prefs.edit().putBoolean("showPlaybackEndsAt", old).putString("playbackEngine", engine).commit();
        }
    }

    private static void verify(Context context, SharedPreferences prefs, String fixture,
                               String engine, String audio, String audioOrder, String subtitleOrder,
                               String expectedAudio, String expectedSubtitle) {
        prefs.edit().putString("playbackEngine", engine)
                .putString("languageAudio", audio).putString("languageAudioPriority", audioOrder)
                .putString("languageSubtitlePriority", subtitleOrder)
                .putBoolean("showOnlyPreferredSubtitleLanguages", true).commit();
        final Uri uri = Uri.parse(fixture).buildUpon()
                .appendQueryParameter("trackTest", java.util.UUID.randomUUID().toString()).build();
        final Intent intent = new Intent(context, PlayerActivity.class).putExtra(HomeActivity.EXTRA_FROM_HOME, true);
        final String[] selected = {"", ""};
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
            screen.onActivity(activity -> activity.playMedia(uri, "video/x-matroska"));
            final long deadline = SystemClock.elapsedRealtime() + 16_000;
            while (SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity(activity -> {
                    final Player player = PlayerActivity.player;
                    if (player == null) return;
                    selected[0] = language(player.getCurrentTracks(), C.TRACK_TYPE_AUDIO);
                    selected[1] = language(player.getCurrentTracks(), C.TRACK_TYPE_TEXT);
                });
                if (expectedAudio.equals(selected[0]) && expectedSubtitle.equals(selected[1])) break;
                SystemClock.sleep(160);
            }
            assertEquals(engine + " audio for " + audio + "/" + audioOrder, expectedAudio, selected[0]);
            assertEquals(engine + " subtitles for " + subtitleOrder, expectedSubtitle, selected[1]);
            if ("fra, tur".equals(subtitleOrder)) checkFilteredMenu(screen, context);
        }
    }

    private static void checkFilteredMenu(ActivityScenario<PlayerActivity> screen, Context context) {
        screen.onActivity(activity -> {
            try {
                final java.lang.reflect.Method show = PlayerActivity.class.getDeclaredMethod("showSubtitleMenu");
                show.setAccessible(true);
                show.invoke(activity);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        });
        final android.app.UiAutomation ui = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        final String action = context.getString(R.string.subtitle_show_all);
        final long deadline = SystemClock.elapsedRealtime() + 3_000;
        while (SystemClock.elapsedRealtime() < deadline) {
            final android.view.accessibility.AccessibilityNodeInfo window = ui.getRootInActiveWindow();
            if (window != null && !window.findAccessibilityNodeInfosByText(action).isEmpty()) return;
            SystemClock.sleep(120);
        }
        throw new AssertionError("The filtered picker should offer Show all subtitles.");
    }

    private static String language(Tracks tracks, int type) {
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != type) continue;
            for (int i = 0; i < group.length; i++) {
                final String language = group.getTrackFormat(i).language;
                if (group.isTrackSelected(i) && language != null) return Languages.plain(language);
            }
        }
        return "";
    }
}

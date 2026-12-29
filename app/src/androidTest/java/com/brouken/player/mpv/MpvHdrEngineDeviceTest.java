package com.brouken.player.mpv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.SystemClock;
import android.view.Display;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.brouken.player.PlayerActivity;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import dev.jdtech.mpv.MPVLib;

@RunWith(AndroidJUnit4.class)
public class MpvHdrEngineDeviceTest {
    @Test
    public void experimentalRuntimeOpensSeeksAndSwitchesTracks() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("fixture");
        assumeTrue(fixture != null && MpvHdrEngine.isAvailable());
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        MpvHdrEngine.install(context, null);
        try {
            final MpvBackend engine = MpvHdrEngine.open(context);
            try {
                assertEquals(0, engine.setOptionString("vo", "null"));
                assertEquals(0, engine.setOptionString("ao", "null"));
                engine.init();
                engine.command(new String[]{"loadfile", fixture + "/v560-languages.mkv"});
                await("the SDR video runs", () -> position(engine) >= .5);
                for (String type : new String[]{"audio", "sub"}) {
                    final Integer count = engine.getPropertyInt("track-list/count");
                    final java.util.List<String> ids = new java.util.ArrayList<>();
                    for (int i = 0; count != null && i < count; i++) {
                        final String prefix = "track-list/" + i + "/";
                        if (type.equals(engine.getPropertyString(prefix + "type"))) {
                            ids.add(engine.getPropertyString(prefix + "id"));
                        }
                    }
                    assertTrue(type + " tracks found", ids.size() >= 2);
                    final String property = "audio".equals(type) ? "aid" : "sid";
                    for (String id : ids) {
                        engine.setPropertyString(property, id);
                        await(type + " track " + id + " selected", () -> id.equals(engine.getPropertyString(property)));
                    }
                }
                engine.command(new String[]{"seek", "12", "absolute+exact"});
                await("the SDR video seeks", () -> position(engine) >= 11.9);
                engine.command(new String[]{"loadfile", fixture + "/lake-dv8.mp4"});
                await("the large HDR file starts",
                        () -> "lake-dv8.mp4".equals(engine.getPropertyString("filename")) && position(engine) >= .5);
                engine.command(new String[]{"seek", "5", "absolute+exact"});
                await("the large HDR file seeks", () -> position(engine) >= 4.9);
                engine.command(new String[]{"loadfile", fixture + "/live/index.m3u8"});
                await("the HLS live playlist starts",
                        () -> "index.m3u8".equals(engine.getPropertyString("filename")) && position(engine) >= .5);
            } finally {
                engine.destroy();
            }
        } finally {
            MpvHdrEngine.remove(context);
        }
    }

    private static double position(MpvBackend engine) {
        final Double position = engine.getPropertyDouble("time-pos");
        return position == null ? 0 : position;
    }

    private static void await(String description, java.util.function.BooleanSupplier done) {
        final long deadline = SystemClock.elapsedRealtime() + 15_000;
        do {
            if (done.getAsBoolean()) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < deadline);
        assertTrue(description, done.getAsBoolean());
    }

    @Test
    public void appliesHdrControlsDuringPlaybackOnSupportedDisplay() throws Exception {
        final String fixture = InstrumentationRegistry.getArguments().getString("hdrFixture");
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(fixture != null && MpvHdrPrototype.isSupported(context));
        final Display display = context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
        final float peak = display.getHdrCapabilities().getDesiredMaxLuminance();
        final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        final java.util.Map<String, ?> before = prefs.getAll();
        final java.lang.reflect.Field backend = MpvPlayer.class.getDeclaredField("mpv");
        backend.setAccessible(true);
        MpvHdrEngine.install(context, null);
        try {
            prefs.edit().putString("playbackEngine", "mpv")
                    .putBoolean("mpvHdrPrototype", true)
                    .putInt("mpvHdrPrototypeBrightness", 440)
                    .putBoolean("mpvHdrPrototypeToneMapping", true)
                    .putString("mpvHdrPrototypeProfile7", "hdr10")
                    .putBoolean("askResume", false)
                    .commit();
            final Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(fixture), context, PlayerActivity.class)
                    .setDataAndType(Uri.parse(fixture), "video/mp4");
            try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(intent)) {
                final long deadline = SystemClock.elapsedRealtime() + 30_000;
                final boolean[] playing = {false};
                while (!playing[0] && SystemClock.elapsedRealtime() < deadline) {
                    screen.onActivity(activity -> {
                        if (!(PlayerActivity.player instanceof MpvPlayer)) return;
                        final MpvPlayer player = (MpvPlayer) PlayerActivity.player;
                        if (!player.usesExperimentalEngine() || player.getCurrentPosition() < 500) return;
                        try {
                            final MpvBackend engine = (MpvBackend) backend.get(player);
                            if (!"gpu-next".equals(engine.getPropertyString("current-vo"))) return;
                            assertEquals(440, engine.getPropertyDouble("options/sub-hdr-peak"), 0);
                            assertEquals("hdr10", engine.getPropertyString("options/demuxer-dovi-profile7"));
                            if (Float.isFinite(peak) && peak >= 203) {
                                assertEquals(Math.round(Math.min(4000, peak)),
                                        engine.getPropertyDouble("options/target-peak"), 0);
                            }
                            android.util.Log.i("MpvHdrEngineTest", "gpu-next, primaries="
                                    + engine.getPropertyString("video-out-params/primaries") + ", transfer="
                                    + engine.getPropertyString("video-out-params/gamma") + ", target peak="
                                    + engine.getPropertyString("options/target-peak"));
                            playing[0] = true;
                        } catch (IllegalAccessException error) {
                            throw new AssertionError(error);
                        }
                    });
                    SystemClock.sleep(200);
                }
                assertTrue("Experimental mpv rendered the Profile 7 fixture with gpu-next", playing[0]);
                SystemClock.sleep(3500);
            }
        } finally {
            MpvHdrEngine.remove(context);
            final SharedPreferences.Editor reset = prefs.edit();
            for (String key : new String[]{"playbackEngine", "mpvHdrPrototype", "mpvHdrPrototypeBrightness",
                    "mpvHdrPrototypeToneMapping", "mpvHdrPrototypeProfile7", "askResume"}) {
                final Object value = before.get(key);
                if (value instanceof String) reset.putString(key, (String) value);
                else if (value instanceof Integer) reset.putInt(key, (Integer) value);
                else if (value instanceof Boolean) reset.putBoolean(key, (Boolean) value);
                else reset.remove(key);
            }
            reset.commit();
        }
    }

    @Test
    public void experimentalEngineAcceptsAllHdrControls() throws Exception {
        assumeTrue(MpvHdrEngine.isAvailable());
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        MpvHdrEngine.install(context, null);
        try {
            for (String profile : new String[]{"auto", "hdr10", "p81"}) {
                final MpvBackend engine = MpvHdrEngine.open(context);
                try {
                    assertEquals(0, engine.setOptionString("vo", "gpu-next"));
                    assertEquals(0, engine.setOptionString("gpu-api", "vulkan"));
                    assertEquals(0, engine.setOptionString("gpu-context", "androidvk"));
                    assertEquals(0, engine.setOptionString("sub-hdr-peak", "203"));
                    assertEquals(0, engine.setOptionString("sub-hdr-peak", "500"));
                    assertEquals(0, engine.setOptionString("target-peak", "650"));
                    if (!"auto".equals(profile)) {
                        assertEquals(0, engine.setOptionString("demuxer-dovi-profile7", profile));
                    }
                    engine.setOptionString("vo", "null");
                    engine.setOptionString("ao", "null");
                    engine.init();
                    assertEquals(500, engine.getPropertyDouble("options/sub-hdr-peak"), 0);
                    assertEquals(650, engine.getPropertyDouble("options/target-peak"), 0);
                    if (!"auto".equals(profile)) {
                        assertEquals(profile, engine.getPropertyString("options/demuxer-dovi-profile7"));
                    }
                } finally {
                    engine.destroy();
                }
            }
        } finally {
            MpvHdrEngine.remove(context);
        }
    }

    @Test
    public void installsLoadsAndReturnsToBundledEngine() throws Exception {
        assumeTrue(MpvHdrEngine.isAvailable());
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String bundled = version(MpvBackend.bundled(context));
        MpvHdrEngine.remove(context);
        try {
            final java.util.concurrent.atomic.AtomicInteger downloaded = new java.util.concurrent.atomic.AtomicInteger();
            MpvHdrEngine.install(context, downloaded::set);
            assertEquals(100, downloaded.get());
            assertTrue(MpvHdrEngine.isInstalled(context));
            assertFalse(MpvHdrPrototype.useOptionalEngine(context));
            final String experimental = version(MpvHdrEngine.open(context));
            assertNotEquals(bundled, experimental);
            android.util.Log.i("MpvHdrEngineTest", bundled + " / " + experimental);
            final android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            prefs.edit().putBoolean("mpvHdrPrototype", true).commit();
            MpvHdrEngine.recoverStartup(context);
            assertFalse(prefs.getBoolean("mpvHdrPrototype", false));
        } finally {
            MpvHdrEngine.remove(context);
        }
        assertFalse(MpvHdrEngine.isInstalled(context));
        assertFalse(MpvHdrPrototype.useOptionalEngine(context));
        org.junit.Assert.assertEquals(bundled, version(MpvBackend.bundled(context)));
    }

    private static String version(MpvBackend engine) throws InterruptedException {
        final CountDownLatch event = new CountDownLatch(1);
        final CountDownLatch log = new CountDownLatch(1);
        class Observer implements MPVLib.EventObserver, MPVLib.LogObserver {
            @Override public void eventProperty(String name, boolean value) {
                if ("pause".equals(name) && value) event.countDown();
            }
            @Override public void logMessage(String prefix, int level, String text) {
                if (text.contains("jpp-hdr-observer-check")) log.countDown();
            }
        }
        final Observer observer = new Observer();
        try {
            engine.setOptionString("vo", "null");
            engine.setOptionString("ao", "null");
            engine.init();
            final String version = engine.getPropertyString("mpv-version");
            assertNotNull(version);
            engine.addObserver(observer);
            engine.addLogObserver(observer);
            engine.requestLogMessages("info");
            engine.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG);
            engine.setPropertyBoolean("pause", true);
            assertTrue("mpv event reached the Java observer", event.await(5, TimeUnit.SECONDS));
            engine.command(new String[]{"print-text", "jpp-hdr-observer-check"});
            assertTrue("mpv log reached the same Java observer", log.await(5, TimeUnit.SECONDS));
            engine.removeLogObserver(observer);
            engine.removeObserver(observer);
            return version;
        } finally {
            engine.destroy();
        }
    }
}

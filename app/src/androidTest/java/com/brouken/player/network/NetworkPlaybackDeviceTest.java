package com.brouken.player.network;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import com.brouken.player.PlayerActivity;
import com.brouken.player.mpv.MpvPlayer;
import org.junit.Test;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeNotNull;

public class NetworkPlaybackDeviceTest {
    @Test public void serverListsAndSeeks() throws Exception {
        android.os.Bundle args = InstrumentationRegistry.getArguments();
        String address = args.getString("server");
        assumeNotNull(address);
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Server server = new Server(UUID.randomUUID().toString(), address, "player", "fixture",
                args.getString("fingerprint", ""), "Fixture");
        server.save(app);
        android.util.Log.i("NetworkPlaybackTest", "Listing fixture");
        try (RemoteFiles files = new RemoteFiles(server, Collections.emptyList())) {
            RemoteFiles.Entry film = files.list().stream().filter(e -> "film.mp4".equals(e.name)).findFirst().get();
            assertTrue(film.size > 1000);
            if (address.startsWith("http")) {
                try (RemoteFiles reader = new RemoteFiles(server, Collections.singletonList(film.name))) {
                    assertEquals(film.size, reader.length());
                }
            }
            android.util.Log.i("NetworkPlaybackTest", "Reading through the protocol client");
            try (RemoteFiles reader = new RemoteFiles(server, Collections.singletonList(film.name));
                 java.io.DataInputStream stream = new java.io.DataInputStream(reader.open(film.size - 128))) {
                byte[] tail = new byte[128];
                stream.readFully(tail);
                assertEquals(args.getString("tail"), android.util.Base64.encodeToString(
                        java.security.MessageDigest.getInstance("SHA-256").digest(tail), android.util.Base64.NO_WRAP));
            }
            final Uri uri = NetworkProvider.file(app, server, Collections.emptyList(), film);
            assertPlaybackRange(app, uri, film.size, args.getString("tail"));
            if (!"true".equals(args.getString("readsOnly"))) {
                android.util.Log.i("NetworkPlaybackTest", "Launching playback");
                verify(app, uri, null);
                final String history = androidx.preference.PreferenceManager.getDefaultSharedPreferences(app)
                        .getString("urlHistory", "[]");
                final org.json.JSONArray entries = new org.json.JSONArray(history);
                boolean played = false;
                for (int i = 0; i < entries.length(); i++) {
                    final org.json.JSONObject entry = entries.getJSONObject(i);
                    played |= uri.toString().equals(entry.optString("uri")) && entry.optBoolean("played", true);
                }
                assertTrue("played server file is in Online Recents", played);
            }
        } finally { server.remove(app); }
    }

    private void assertPlaybackRange(Context app, Uri uri, long length, String expectedTail) throws Exception {
        final java.net.URL url;
        try (NetworkPlayback playback = new NetworkPlayback(app, uri)) {
            url = new java.net.URL(playback.uri().toString());
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection(java.net.Proxy.NO_PROXY);
            connection.setConnectTimeout(2000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("Range", "bytes=-128");
            try (java.io.DataInputStream input = new java.io.DataInputStream(connection.getInputStream())) {
                assertEquals(206, connection.getResponseCode());
                assertEquals("bytes " + (length - 128) + "-" + (length - 1) + "/" + length,
                        connection.getHeaderField("Content-Range"));
                final byte[] tail = new byte[128];
                input.readFully(tail);
                assertEquals(-1, input.read());
                assertEquals(expectedTail, android.util.Base64.encodeToString(
                        java.security.MessageDigest.getInstance("SHA-256").digest(tail), android.util.Base64.NO_WRAP));
            } finally {
                connection.disconnect();
            }
        }
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(url.getHost(), url.getPort()), 2000);
            fail("Playback endpoint still accepts connections after closing");
        } catch (java.net.ConnectException expected) {
        }
    }
    @Test public void switchEnginesOnStreamAndWebDav() throws Exception {
        String base = InstrumentationRegistry.getArguments().getString("fixture");
        assumeNotNull(base);
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Server server = new Server(UUID.randomUUID().toString(), base, "", "", "");
        server.save(app);
        try (RemoteFiles files = new RemoteFiles(server, Collections.emptyList())) {
            List<RemoteFiles.Entry> entries = files.list();
            RemoteFiles.Entry film = entries.stream().filter(e -> "film.mp4".equals(e.name)).findFirst().get();
            verify(app, Uri.parse(base + "/film.mp4"), null);
            verify(app, NetworkProvider.file(app, server, Collections.emptyList(), film), null);
        } finally {
            server.remove(app);
        }
    }

    @Test public void switchEnginesWithSeparateWebsiteAudio() throws Exception {
        String base = InstrumentationRegistry.getArguments().getString("fixture");
        assumeNotNull(base);
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Uri page = Uri.parse(base + "/film.mp4");
        org.json.JSONArray formats = new org.json.JSONArray()
                .put(new org.json.JSONObject().put("url", base + "/video.mp4").put("vcodec", "h264")
                        .put("acodec", "none").put("height", 360))
                .put(new org.json.JSONObject().put("url", base + "/audio.m4a").put("vcodec", "none")
                        .put("acodec", "aac"));
        java.lang.reflect.Method parse = com.brouken.player.ytdlp.WebVideo.class.getDeclaredMethod(
                "parse", Context.class, Uri.class, String.class);
        parse.setAccessible(true);
        Object web = parse.invoke(null, app, page, new org.json.JSONObject().put("formats", formats).toString());
        assertNotNull(web);
        verify(app, page, web);
    }

    private void verify(Context app, Uri uri, Object web) {
        final long readyTimeoutMs = com.brouken.player.Utils.isTvBox(app) ? 35000 : 16000;
        final boolean shortRun = "true".equals(InstrumentationRegistry.getArguments().getString("shortRun"));
        final String[] engines = shortRun ? new String[]{"media3", "mpv"}
                : new String[]{"media3", "mpv", "media3", "mpv", "auto"};
        if (shortRun) {
            androidx.preference.PreferenceManager.getDefaultSharedPreferences(app)
                    .edit().putString("playbackEngine", "media3").commit();
        }
        Intent launch = new Intent(app, PlayerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("com.brouken.player.FROM_HOME", true);
        if (web == null) launch.setAction(Intent.ACTION_VIEW).setData(uri);
        try (ActivityScenario<PlayerActivity> screen = ActivityScenario.launch(launch)) {
            if (web != null) screen.onActivity(a -> {
                try {
                    java.lang.reflect.Field field = PlayerActivity.class.getDeclaredField("webVideo");
                    field.setAccessible(true);
                    field.set(a, web);
                    java.lang.reflect.Method play = PlayerActivity.class.getDeclaredMethod(
                            "playMedia", Uri.class, String.class);
                    play.setAccessible(true);
                    play.invoke(a, uri, "video/*");
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            });
            for (String engine : engines) {
                if (!shortRun || !"media3".equals(engine) || web != null) {
                    screen.onActivity(a -> a.switchEngine(engine));
                }
                boolean[] ready = {false};
                long until = SystemClock.elapsedRealtime() + readyTimeoutMs;
                while (!ready[0] && SystemClock.elapsedRealtime() < until) {
                    screen.onActivity(a -> {
                        Player p = PlayerActivity.player;
                        ready[0] = p != null && p.getPlaybackState() == Player.STATE_READY
                                && (p instanceof MpvPlayer) == engine.equals("mpv")
                                && p.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_AUDIO)
                                && p.getVideoSize().width > 0;
                    });
                    SystemClock.sleep(100);
                }
                assertTrue(uri.getScheme() + " picture and sound on " + engine, ready[0]);
                screen.onActivity(a -> {
                    assertTrue("seekable on " + engine, PlayerActivity.player.isCurrentMediaItemSeekable());
                    PlayerActivity.player.seekTo(3000);
                });
                ready[0] = false;
                until = SystemClock.elapsedRealtime() + readyTimeoutMs;
                while (!ready[0] && SystemClock.elapsedRealtime() < until) {
                    screen.onActivity(a -> {
                        Player p = PlayerActivity.player;
                        ready[0] = p != null && p.getPlaybackState() == Player.STATE_READY
                                && Math.abs(p.getCurrentPosition() - 3000) < 2000;
                    });
                    SystemClock.sleep(100);
                }
                assertTrue("seek finished on " + engine, ready[0]);
            }
        }
    }
}

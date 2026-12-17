package com.brouken.player.network;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Collections;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class NetworkBackupDeviceTest {
    @Test
    public void dlnaFolderAndFileFavouritesSurviveBackupAndCanBeRemoved() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final Dlna.Server server = new Dlna.Server("Demo DLNA",
                okhttp3.HttpUrl.get("http://127.0.0.1:18771/" + UUID.randomUUID()),
                "urn:schemas-upnp-org:service:ContentDirectory:1");
        final Favourites folder = new Favourites(server, new Dlna.Item("dir:42", "Movies", true, null));
        final Favourites file = new Favourites(server, new Dlna.Item("video:43", "Clip.mp4", false,
                okhttp3.HttpUrl.get("http://127.0.0.1:18771/clip.mp4")));
        try {
            folder.set(context, true);
            file.set(context, true);
            final JSONObject backup = NetworkBackup.export(context);
            folder.set(context, false);
            file.set(context, false);
            NetworkBackup.restore(context, backup);
            assertTrue(folder.contains(context));
            assertTrue(file.contains(context));
            NetworkBackup.restore(context, backup);
            assertEquals(2, Favourites.load(context).stream()
                    .filter(item -> server.control.toString().equals(item.serverId)).count());
            folder.set(context, false);
            assertTrue(file.contains(context));
            assertEquals(1, Favourites.load(context).stream()
                    .filter(item -> server.control.toString().equals(item.serverId)).count());
        } finally {
            folder.set(context, false);
            file.set(context, false);
        }
    }

    @Test
    public void profilesCanBeRestoredWithCredentialsOrderAndFavourites() throws Exception {
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final String host = UUID.randomUUID() + ".backup.invalid";
        final Server dav = new Server(UUID.randomUUID().toString(), "https://" + host + "/dav/",
                "test-user", "test-password", "", "Test WebDAV");
        final Server smb = new Server(UUID.randomUUID().toString(), "smb://" + host + "/share/",
                "test-user", "another-password", "", "Test SMB");
        final Favourites favourite = new Favourites(dav.id, Collections.singletonList("movies"),
                new RemoteFiles.Entry("film.mp4", false, 0));
        try {
            dav.save(context);
            smb.save(context);
            Server.move(context, dav.id, 0);
            Server.move(context, smb.id, 1);
            favourite.set(context, true);
            final JSONObject backup = NetworkBackup.export(context);
            remove(context, dav);
            remove(context, smb);
            NetworkBackup.restore(context, backup);
            assertEquals("test-password", Server.load(context, dav.id).password);
            assertEquals("another-password", Server.load(context, smb.id).password);
            assertTrue(Server.ids(context).indexOf(dav.id) < Server.ids(context).indexOf(smb.id));
            assertTrue(favourite.contains(context));
            NetworkBackup.restore(context, backup);
            assertEquals(1, Collections.frequency(Server.ids(context), dav.id));
        } finally {
            remove(context, dav);
            remove(context, smb);
        }
    }

    private static void remove(final Context context, final Server server) {
        server.remove(context);
        Favourites.removeServer(context, server.id);
    }
}

package com.brouken.player.network;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import okhttp3.HttpUrl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

public class DlnaDeviceTest {
    @Test
    public void browsesFoldersAndOpensMediaResource() throws Exception {
        final String description = InstrumentationRegistry.getArguments().getString("dlnaDescription");
        assumeNotNull(description);
        final Dlna.Server server = Dlna.describe(HttpUrl.get(description));
        assertNotNull(server);
        assertEquals("JPP DLNA Fixture", server.name);
        final Dlna.Listing root = Dlna.browse(server, "0");
        assertEquals(1, root.items.size());
        final Dlna.Item folder = root.items.get(0);
        assertTrue(folder.folder);
        final Dlna.Listing clips = Dlna.browse(server, folder.id);
        assertEquals(1, clips.items.size());
        assertEquals("Test Film.mp4", clips.items.get(0).name);
        assertNotNull(clips.items.get(0).stream);
        assertEquals("/film.mp4", clips.items.get(0).stream.encodedPath());
    }

    @Test
    public void findsLanMediaServer() throws Exception {
        final String name = InstrumentationRegistry.getArguments().getString("dlnaDiscover");
        assumeNotNull(name);
        assertTrue("DLNA fixture should be discoverable from this device",
                Dlna.discover().stream().anyMatch(server -> name.replace('_', ' ').equals(server.name)));
    }
}

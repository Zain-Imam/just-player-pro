package com.brouken.player.tracking;

import android.content.Context;

import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

public class WeTrakrDeviceTest {
    @Test
    public void watchedFilmAndEpisodeRoundTrip() throws Exception {
        assumeTrue("Use only with a connected WeTrakr test account",
                "true".equals(InstrumentationRegistry.getArguments().getString("liveWeTrakr")));
        final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        final WeTrakr service = WeTrakr.INSTANCE;
        assertTrue(service.connected(context));
        WeTrakr.loadUser(context);
        assertNotNull(Tracking.user(context, Tracking.WETRAKR));
        final Set<String> before = service.watched(context);
        final String film = absentFrom(before, "movie:78", "movie:152601", "movie:155");
        final String episode = absentFrom(before, "tv:1418:1:2", "tv:1100:1:3", "tv:456:2:3");
        final List<String> added = Arrays.asList(film, episode);
        try {
            service.history(context, added, true);
            final Set<String> watched = service.watched(context);
            assertTrue("Film was added to the watched list", watched.contains(film));
            assertTrue("Episode was added to the watched list", watched.contains(episode));
        } finally {
            service.history(context, added, false);
        }
        final Set<String> after = service.watched(context);
        assertFalse("Film was removed from the watched list", after.contains(film));
        assertFalse("Episode was removed from the watched list", after.contains(episode));
    }

    private static String absentFrom(Set<String> watched, String... choices) {
        for (final String choice : choices) {
            if (!watched.contains(choice)) return choice;
        }
        throw new AssertionError("The test items are already marked watched");
    }
}

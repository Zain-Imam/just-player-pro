package com.brouken.player.tracking;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class WeTrakrTest {
    @Test
    public void watchedFilmUsesTheTmdbId() throws Exception {
        final JSONObject movie = new JSONObject("{\"id\":89,\"ids\":{\"tmdb\":603}}");
        assertEquals("movie:603", WeTrakr.watchedKey(movie, false));
    }

    @Test
    public void watchedEpisodeUsesTheShowIdAndEpisodeNumber() throws Exception {
        final JSONObject episode = new JSONObject("{\"ids\":{\"tmdb\":9919},"
                + "\"show_ids\":{\"tmdb\":1396},\"season_number\":0,\"number\":3}");
        assertEquals("tv:1396:0:3", WeTrakr.watchedKey(episode, true));
        assertNull(WeTrakr.watchedKey(new JSONObject("{\"number\":3}"), true));
    }
}

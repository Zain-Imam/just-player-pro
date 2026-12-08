package com.brouken.player.tracking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

// the lists Unwatch puts things back on, read as the test account showed them (December 2026)
public class SimklListsTest {

    @Test
    public void showsWithNoEpisodeSeenKeepTheirListAndSimklId() throws Exception {
        final JSONObject listed = Simkl.listedFilms(new JSONObject("{\"shows\":["
                + "{\"status\":\"hold\",\"last_watched_at\":null,\"show\":{\"ids\":{\"simkl\":737685,\"tmdb\":70523}}},"
                + "{\"status\":\"watching\",\"last_watched_at\":\"2026-12-06T21:20:12Z\",\"show\":{\"ids\":{\"simkl\":1664094,\"tmdb\":136315}}}]}"));
        assertEquals("hold@737685", listed.getString("tv:70523"));
        assertFalse(listed.has("tv:136315"));
    }

    @Test
    public void animeSeasonsSharingATmdbIdAreLeftOut() throws Exception {
        final JSONObject listed = Simkl.listedFilms(new JSONObject("{\"anime\":["
                + "{\"status\":\"watching\",\"anime_type\":\"tv\",\"last_watched_at\":null,\"show\":{\"ids\":{\"simkl\":1809622,\"tmdb\":120089}}},"
                + "{\"status\":\"plantowatch\",\"anime_type\":\"tv\",\"last_watched_at\":null,\"show\":{\"ids\":{\"simkl\":2060000,\"tmdb\":120089}}}]}"));
        assertFalse(listed.has("tv:120089"));
    }

    @Test
    public void droppedFilmsAreStillListed() throws Exception {
        final JSONObject listed = Simkl.listedFilms(new JSONObject("{\"movies\":["
                + "{\"status\":\"dropped\",\"last_watched_at\":null,\"movie\":{\"ids\":{\"tmdb\":157336}}}]}"));
        assertEquals("dropped", listed.getString("movie:157336"));
    }

    @Test
    public void everyShowAsksForTvdbAnimeSeasons() throws Exception {
        final JSONObject body = Simkl.tvdbSeasons(Tracking.historyBody(
                java.util.Arrays.asList("tv:120089:2:1", "movie:603"), true));
        assertTrue(body.getJSONArray("shows").getJSONObject(0).getBoolean("use_tvdb_anime_seasons"));
        assertFalse(body.getJSONArray("movies").getJSONObject(0).has("use_tvdb_anime_seasons"));
    }
}

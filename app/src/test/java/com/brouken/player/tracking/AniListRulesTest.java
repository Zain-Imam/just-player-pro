package com.brouken.player.tracking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

// what the app may write to someone's AniList: progress only goes up, and their own
// Completed and Dropped entries are never touched
public class AniListRulesTest {

    @Test
    public void completedAndDroppedAreLeftAlone() {
        assertNull(AniList.decide("COMPLETED", 3, 5, 12));
        assertNull(AniList.decide("DROPPED", 3, 5, 12));
    }

    @Test
    public void progressNeverGoesDown() {
        assertNull(AniList.decide("CURRENT", 10, 3, 24));
        assertNull(AniList.decide("CURRENT", 5, 5, 24));
    }

    @Test
    public void aNewEntryStartsWatching() {
        assertEquals("CURRENT", AniList.decide(null, 0, 1, 12));
        assertEquals("CURRENT", AniList.decide("PLANNING", 0, 4, 12));
        assertEquals("CURRENT", AniList.decide("PAUSED", 3, 4, 12));
    }

    @Test
    public void theLastEpisodeCompletes() {
        assertEquals("COMPLETED", AniList.decide("CURRENT", 11, 12, 12));
        // a film is one episode
        assertEquals("COMPLETED", AniList.decide(null, 0, 1, 1));
    }

    @Test
    public void aRewatchStaysARewatch() {
        assertEquals("REPEATING", AniList.decide("REPEATING", 2, 3, 12));
        assertEquals("REPEATING", AniList.decide("REPEATING", 11, 12, 12));
    }

    @Test
    public void pastTheLastEpisodeTheMatchIsWrong() {
        assertNull(AniList.decide("CURRENT", 11, 13, 12));
    }

    @Test
    public void unknownLengthKeepsWatching() {
        assertEquals("CURRENT", AniList.decide("CURRENT", 100, 101, 0));
    }

    private static final String TOKEN = "aaaaaaaaaaaaaaaaaaaa.bbbbbbbbbbbbbbbbbbbbbbbb.cccccccccccccccccccc";

    @Test
    public void aPastedCodeIsCleaned() {
        assertEquals(TOKEN, AniList.cleanToken("  " + TOKEN + "\n"));
        assertEquals(TOKEN, AniList.cleanToken("https://anilist.co/api/v2/oauth/pin#access_token="
                + TOKEN + "&token_type=Bearer&expires_in=31536000"));
        assertNotNull(AniList.cleanToken(TOKEN.substring(0, 30) + "\n" + TOKEN.substring(30)));
    }

    @Test
    public void anythingElseIsNoCode() {
        assertNull(AniList.cleanToken(null));
        assertNull(AniList.cleanToken(""));
        assertNull(AniList.cleanToken("hello"));
        assertNull(AniList.cleanToken("a.b.c"));
    }
}

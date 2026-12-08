package com.brouken.player.online;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.junit.Test;

public class TitleLogoTest {

    private static final JSONArray LOGOS;

    static {
        try {
            LOGOS = new JSONArray("["
                    + "{\"file_path\":\"/en-low.png\",\"iso_639_1\":\"en\",\"vote_average\":3.0},"
                    + "{\"file_path\":\"/en-best.png\",\"iso_639_1\":\"en\",\"vote_average\":5.3},"
                    + "{\"file_path\":\"/en-vector.svg\",\"iso_639_1\":\"en\",\"vote_average\":9.0},"
                    + "{\"file_path\":\"/de.png\",\"iso_639_1\":\"de\",\"vote_average\":1.0},"
                    + "{\"file_path\":\"/none.png\",\"iso_639_1\":null,\"vote_average\":8.0}]");
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    public void ownLanguageFirst() {
        assertEquals("/de.png", TitleLogo.pick(LOGOS, "de"));
    }

    @Test
    public void thenTheBestVotedEnglishPng() {
        assertEquals("/en-best.png", TitleLogo.pick(LOGOS, "fr"));
    }

    @Test
    public void nothingFromNothing() {
        assertNull(TitleLogo.pick(new JSONArray(), "en"));
        assertNull(TitleLogo.pick(null, "en"));
    }
}

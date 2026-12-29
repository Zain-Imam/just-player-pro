package com.brouken.player;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SubtitleFilterTest {
    @Test
    public void matchesIsoCodesAndMoreThanOnePreferredLanguage() {
        assertTrue(Languages.matchesSubtitleFilter("tur, eng", "tr-TR"));
        assertTrue(Languages.matchesSubtitleFilter("tur, eng", "en-US"));
        assertTrue(Languages.matchesSubtitleFilter("tr", "Turkish"));
        assertFalse(Languages.matchesSubtitleFilter("tr", "eng"));
    }

    @Test
    public void respectsExplicitRegionalPreferences() {
        assertTrue(Languages.matchesSubtitleFilter("pt-br", "pob"));
        assertFalse(Languages.matchesSubtitleFilter("pt-br", "pt-PT"));
    }

    @Test
    public void unknownLanguageDoesNotCountAsAMatch() {
        assertFalse(Languages.matchesSubtitleFilter("tr", null));
        assertFalse(Languages.matchesSubtitleFilter("", "tr"));
        assertFalse(Languages.matchesSubtitleFilter("tr", "und"));
    }
}

package com.brouken.player;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SubtitleBadgesTest {
    @Test
    public void existingFormatLabelsCollapseToOneBadgePerVideo() {
        assertEquals("SUB EXT", SubtitleBadges.text(SubtitleBadges.fromStored("SUB EXT  SRT EXT")));
        assertEquals("SUB INT", SubtitleBadges.text(SubtitleBadges.fromStored("VTT INT  SRT INT")));
        assertEquals("SUB EXT\nSUB INT", SubtitleBadges.text(SubtitleBadges.fromStored("SUB INT  ASS EXT")));
        assertEquals("", SubtitleBadges.text(SubtitleBadges.fromStored("")));
    }
}

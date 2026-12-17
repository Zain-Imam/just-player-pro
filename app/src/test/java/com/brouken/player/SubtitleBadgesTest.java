package com.brouken.player;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SubtitleBadgesTest {
    @Test
    public void supportedFormatsRetainInternalExternalAndCombinedSources() {
        String[][] formats = {
                {"application/x-subrip", "subrip", "SRT"},
                {"application/x-mp4-vtt", "wvtt", "VTT"},
                {"text/x-ssa", "ass", "ASS"}, {"text/x-ssa", "ssa", "SSA"},
                {"application/ttml+xml", "stpp", "TTML"},
                {"application/x-quicktime-tx3g", "mov_text", "TX3G"},
                {"application/pgs", "hdmv_pgs_subtitle", "PGS"},
                {"application/dvbsubs", "dvb_subtitle", "DVB"},
                {"application/vobsub", "dvd_subtitle", "VOBSUB"},
                {null, "sami", "SMI"}, {null, "subviewer", "TXT"}, {null, "lrc", "LRC"}
        };
        for (String[] format : formats) {
            final SubtitleBadges badges = new SubtitleBadges("");
            final String label = SubtitleBadges.trackFormat(format[0], format[1]);
            assertEquals(format[2], label);
            badges.add(label, SubtitleBadges.INTEGRATED);
            assertEquals(label + " INT", badges.label());
            badges.add(label, SubtitleBadges.EXTERNAL);
            assertEquals(label + " INT/EXT", badges.label());
            assertEquals(label + " EXT", new SubtitleBadges(label + " EXT").label());
        }
        assertEquals("SMI", SubtitleBadges.fileFormat("film.SAMI"));
        assertEquals("TXT", SubtitleBadges.fileFormat("film.txt"));
        assertEquals("VTT", SubtitleBadges.trackFormat(null, "webvtt-webm"));
        assertEquals("SUB", SubtitleBadges.trackFormat("text/unknown", null));
    }
    @Test
    public void oldLabelsUpgradeWithoutDuplicatingASource() {
        final SubtitleBadges badges = new SubtitleBadges("SUB EXT\nSUB INT");
        badges.add("SRT", SubtitleBadges.EXTERNAL);
        badges.add("VTT", SubtitleBadges.INTEGRATED);
        assertEquals("SRT EXT · VTT INT", badges.label());
    }

    @Test
    public void sameFormatShowsBothSourcesOnce() {
        final SubtitleBadges badges = new SubtitleBadges("SRT INT/EXT");
        badges.add("SRT", SubtitleBadges.INTEGRATED);
        assertEquals("SRT INT/EXT", badges.label());
    }
}

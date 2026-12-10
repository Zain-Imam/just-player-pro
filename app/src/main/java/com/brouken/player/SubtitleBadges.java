package com.brouken.player;

final class SubtitleBadges {
    static final int EXTERNAL = 1;
    static final int INTEGRATED = 2;

    static int fromStored(final String label) {
        int sources = 0;
        for (final String word : label.split("\\s+")) {
            if ("EXT".equals(word)) sources |= EXTERNAL;
            else if ("INT".equals(word)) sources |= INTEGRATED;
        }
        return sources;
    }

    static String text(final int sources) {
        switch (sources) {
            case EXTERNAL: return "SUB EXT";
            case INTEGRATED: return "SUB INT";
            case EXTERNAL | INTEGRATED: return "SUB EXT\nSUB INT";
            default: return "";
        }
    }
}

package com.brouken.player;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

final class SubtitleBadges {
    static final int EXTERNAL = 1;
    static final int INTEGRATED = 2;

    private final Map<String, Integer> formats = new LinkedHashMap<>();

    SubtitleBadges(final String stored) {
        for (final String part : stored.split("\\s*·\\s*|\\R")) {
            final int space = part.indexOf(' ');
            if (space < 0) continue;
            final String format = part.substring(0, space);
            final String sources = part.substring(space + 1).trim();
            if (sources.equals("EXT") || sources.equals("INT") || sources.equals("INT/EXT")) {
                add(format, sources.equals("EXT") ? EXTERNAL
                        : sources.equals("INT") ? INTEGRATED : INTEGRATED | EXTERNAL);
            }
        }
    }

    void add(final String format, final int source) {
        formats.merge(format, source, (first, second) -> first | second);
    }

    boolean hasFormat(final int source) {
        for (final Map.Entry<String, Integer> format : formats.entrySet()) {
            if (!format.getKey().equals("SUB") && (format.getValue() & source) != 0) return true;
        }
        return false;
    }

    String label() {
        int knownSources = 0;
        for (final Map.Entry<String, Integer> format : formats.entrySet()) {
            if (!format.getKey().equals("SUB")) knownSources |= format.getValue();
        }
        final StringBuilder result = new StringBuilder();
        for (final Map.Entry<String, Integer> format : formats.entrySet()) {
            final int sources = format.getKey().equals("SUB")
                    ? format.getValue() & ~knownSources : format.getValue();
            if (sources == 0) continue;
            if (result.length() > 0) result.append(" · ");
            result.append(format.getKey()).append(' ').append(sources == EXTERNAL ? "EXT"
                    : sources == INTEGRATED ? "INT" : "INT/EXT");
        }
        return result.toString();
    }

    static String format(final String type) {
        if (type == null) return "SUB";
        switch (type.toLowerCase(Locale.ROOT)) {
            case "text/vtt": case "application/x-mp4-vtt": case "webvtt": case "webvtt-webm":
            case "wvtt": return "VTT";
            case "application/x-subrip": case "subrip": case "srt": return "SRT";
            case "text/ssa": case "ass": return "ASS";
            case "ssa": return "SSA";
            case "application/ttml+xml": case "ttml": case "stpp": return "TTML";
            case "application/x-quicktime-tx3g": case "mov_text": case "tx3g": return "TX3G";
            case "application/pgs": case "hdmv_pgs_subtitle": return "PGS";
            case "application/dvbsubs": case "dvb_subtitle": return "DVB";
            case "application/vobsub": case "dvd_subtitle": return "VOBSUB";
            case "text/x-ssa": return "SSA";
            case "sami": case "smi": return "SMI";
            case "microdvd": return "SUB";
            case "mpl2": return "MPL";
            case "subviewer": case "subviewer1": case "jacosub": case "realtext":
                return "TXT";
            case "lrc": return "LRC";
            default: return "SUB";
        }
    }

    static String trackFormat(final String mime, final String codec) {
        final String exact = format(codec);
        return "SUB".equals(exact) ? format(mime) : exact;
    }

    static String fileFormat(final String name) {
        if (name == null || name.lastIndexOf('.') < 0) return "SUB";
        final String extension = name.substring(name.lastIndexOf('.') + 1).toUpperCase(Locale.ROOT);
        switch (extension) {
            case "VTT": case "SRT": case "ASS": case "SSA": case "TTML":
            case "TXT": case "SMI": case "SUB": case "MPL": case "LRC":
                return extension;
            case "SAMI": return "SMI";
            case "DFXP": return "TTML";
            case "IDX": return "VOBSUB";
            default: return "SUB";
        }
    }
}

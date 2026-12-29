package com.brouken.player;

import android.content.Context;
import android.view.accessibility.CaptioningManager;

import androidx.preference.PreferenceManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class Languages {

    private Languages() {
    }

    public static String[] audio(final Context context) {
        final List<String> order = new ArrayList<>(
                split(preference(context, "languageAudioPriority")));

        // read directly so both engines' option builders answer the same
        final String chosen = PreferenceManager.getDefaultSharedPreferences(context)
                .getString("languageAudio", Prefs.TRACK_DEVICE);

        if (Prefs.TRACK_ORIGINAL.equals(chosen)) return new String[0];
        if (Prefs.TRACK_DEVICE.equals(chosen)) {
            for (final String language : Utils.getDeviceLanguages()) {
                order.add(language);
            }
        } else if (!Prefs.TRACK_DEFAULT.equals(chosen)) {
            order.add(chosen);
        }

        return unique(order);
    }

    public static String[] subtitle(final Context context) {
        final List<String> order = new ArrayList<>(
                split(preference(context, "languageSubtitlePriority")));

        final CaptioningManager captioning =
                (CaptioningManager) context.getSystemService(Context.CAPTIONING_SERVICE);
        final Locale locale = captioning == null ? null : captioning.getLocale();
        if (locale != null) {
            order.add(locale.getLanguage());
        }
        return unique(order);
    }

    // for picking one language out of a file that holds several; turning subtitles on uses
    // subtitle() alone, so the search language never switches them on by itself
    public static String[] subtitleOrSearch(final Context context) {
        final List<String> order = new ArrayList<>(java.util.Arrays.asList(subtitle(context)));

        // the search language as a real tag: pt-br searches as pt-BR, sp as es-ES. Settings shows
        // English until another is picked, and nothing is saved before that
        final String search = PreferenceManager.getDefaultSharedPreferences(context)
                .getString("subtitleLanguage", "en");
        if (search != null && !search.isEmpty()) {
            order.add(com.brouken.player.online.SubtitleLanguages.trackTag(search));
        }

        return unique(order);
    }

    public static String preferredSubtitleFilter(final Context context, final boolean online) {
        final android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        if (!prefs.getBoolean("showOnlyPreferredSubtitleLanguages", false)) return "";
        final String order = prefs.getString("languageSubtitlePriority", "");
        if (!online && !order.trim().isEmpty()) return order;
        return prefs.getString("subtitleLanguage", "");
    }

    public static boolean matchesSubtitleFilter(final String filter, final String language) {
        if (filter.isEmpty() || language == null || language.trim().isEmpty()) return false;
        final String tag = subtitleTag(language);
        for (final String preference : filter.trim().split("[,;\\s]+")) {
            if (preference.isEmpty()) continue;
            final String wanted = subtitleTag(preference);
            if (tag.equalsIgnoreCase(wanted)) return true;
            if (!wanted.contains("-") && !tag.contains("+") && !wanted.contains("+")
                    && plain(tag).equalsIgnoreCase(plain(wanted))) return true;
        }
        return false;
    }

    private static String subtitleTag(final String language) {
        return com.brouken.player.online.SubtitleLanguages.trackTag(language.trim().replace('_', '-'))
                .replace("-orig", "");
    }

    // mpv matches the container's tag: usually 3 letters in Matroska, 2 in MP4
    public static String forMpv(final String[] languages) {
        final Set<String> spellings = new LinkedHashSet<>();
        for (final String language : languages) {
            spellings.add(language);
            final String iso3 = toIso3(language);
            if (iso3 != null) {
                spellings.add(iso3);
            }
            final String iso1 = toIso1(language);
            if (iso1 != null) {
                spellings.add(iso1);
            }
        }
        // String.join needs API 26 and the app still runs on 25
        final StringBuilder list = new StringBuilder();
        for (final String spelling : spellings) {
            if (list.length() > 0) {
                list.append(',');
            }
            list.append(spelling);
        }
        return list.toString();
    }

    // one spelling to compare by: eng, en and en-US all become en, as sites tag them
    public static String plain(final String language) {
        final String tag = language.replace("-orig", "").toLowerCase(Locale.ROOT);
        final String iso1 = toIso1(tag);
        return iso1 != null ? iso1 : tag;
    }

    private static String preference(final Context context, final String key) {
        return PreferenceManager.getDefaultSharedPreferences(context).getString(key, "");
    }

    private static List<String> split(final String value) {
        final List<String> entries = new ArrayList<>();
        if (value == null) {
            return entries;
        }
        for (final String entry : value.split("[^A-Za-z]+")) {
            final String trimmed = entry.trim().toLowerCase(Locale.US);
            if (!trimmed.isEmpty()) {
                entries.add(trimmed);
            }
        }
        return entries;
    }

    private static String[] unique(final List<String> order) {
        return new LinkedHashSet<>(order).toArray(new String[0]);
    }

    private static String toIso3(final String language) {
        try {
            // pt-BR and zh-Hant: the language part, which is what tracks are tagged with
            final String iso3 = Locale.forLanguageTag(language).getISO3Language();
            return iso3.isEmpty() ? null : iso3;
        } catch (Exception e) {
            return null;
        }
    }

    private static String toIso1(final String language) {
        if (language.length() == 2) {
            return language;
        }
        final String base = Locale.forLanguageTag(language).getLanguage();
        if (base.length() == 2) {
            return base;
        }
        for (final String code : Locale.getISOLanguages()) {
            if (language.equalsIgnoreCase(toIso3(code))) {
                return code;
            }
        }
        return null;
    }
}

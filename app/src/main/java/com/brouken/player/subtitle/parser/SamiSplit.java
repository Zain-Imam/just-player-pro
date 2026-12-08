package com.brouken.player.subtitle.parser;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.brouken.player.Languages;
import com.brouken.player.SubtitleFiles;
import com.brouken.player.SubtitleNames;
import com.brouken.player.SubtitleUtils;
import com.brouken.player.Utils;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SamiSplit {

    public static final int MAX_BYTES = 32 * 1024 * 1024;

    public static final class Part {
        @NonNull
        public final Uri uri;
        @NonNull
        public final String language;
        @NonNull
        public final String name;

        Part(@NonNull final Uri uri, @NonNull final String language, @NonNull final String name) {
            this.uri = uri;
            this.language = language;
            this.name = name;
        }
    }

    private static final Map<Uri, List<Part>> known = new java.util.concurrent.ConcurrentHashMap<>();
    public static final java.util.concurrent.ExecutorService WORKER =
            java.util.concurrent.Executors.newSingleThreadExecutor(task -> new Thread(() -> {
                android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                task.run();
            }, "sami-subtitles"));

    private SamiSplit() {
    }

    public static boolean isLocalSami(final Context context, @Nullable final Uri source) {
        return source != null && !Utils.isSupportedNetworkUri(source)
                && SamiParser.MIME.equals(SubtitleUtils.getSubtitleMime(context, source));
    }

    public static boolean needsPreparation(final Uri source) {
        final List<Part> parts = known.get(source);
        return parts == null || !allThere(parts);
    }

    // Call on WORKER so large multilingual files never block the player.
    public static void prepare(final Context context, final Uri source) {
        if (needsPreparation(source)) {
            List<Part> parts = Collections.emptyList();
            try {
                parts = split(context, source);
            } catch (Exception | OutOfMemoryError e) {
                Utils.log("SAMI not split: " + e);
            }
            known.put(source, parts);
        }
    }

    @NonNull
    public static List<Part> parts(@NonNull final Uri source) {
        final List<Part> parts = known.get(source);
        return parts != null ? parts : Collections.emptyList();
    }

    @Nullable
    public static Part partOf(@Nullable final Uri uri) {
        if (uri == null) {
            return null;
        }
        for (final List<Part> parts : known.values()) {
            for (final Part part : parts) {
                if (part.uri.equals(uri)) {
                    return part;
                }
            }
        }
        return null;
    }

    // the first of the Settings subtitle languages the file has, else its first language
    @Nullable
    public static Part preferred(@NonNull final List<Part> parts, @Nullable final String[] wanted) {
        if (parts.isEmpty()) {
            return null;
        }
        if (wanted != null) {
            for (final String language : wanted) {
                if (language == null || language.isEmpty()) {
                    continue;
                }
                for (final Part part : parts) {
                    if (language.equalsIgnoreCase(part.language)) {
                        return part;
                    }
                }
                final String plain = Languages.plain(language);
                for (final Part part : parts) {
                    if (plain.equals(Languages.plain(part.language))) {
                        return part;
                    }
                }
            }
        }
        return parts.get(0);
    }

    private static boolean allThere(final List<Part> parts) {
        for (final Part part : parts) {
            final String path = part.uri.getPath();
            if (path == null || !new File(path).exists()) {
                return false;
            }
        }
        return true;
    }

    private static List<Part> split(final Context context, final Uri source) throws Exception {
        final String text;
        try (InputStream in = context.getContentResolver().openInputStream(source)) {
            if (in == null) {
                return Collections.emptyList();
            }
            final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            final byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                bytes.write(buffer, 0, read);
                if (bytes.size() > MAX_BYTES) {
                    return Collections.emptyList();
                }
            }
            text = decode(bytes.toByteArray());
        }
        final Map<String, List<TextCues.Line>> tracks = SamiParser.styledTracks(text);
        String base = SubtitleNames.withoutExtension(Utils.getFileName(context, source, true));
        if (base == null || base.isEmpty()) {
            base = "subtitle";
        }
        final List<Part> parts = new ArrayList<>();
        for (final Map.Entry<String, List<TextCues.Line>> entry : tracks.entrySet()) {
            final String language = entry.getKey();
            final String suffix = language.isEmpty() ? "" : "." + language.toLowerCase(Locale.ROOT);
            final File file = SubtitleFiles.fileFor(context, source,
                    base + suffix + ".srt");
            try (OutputStream out = new FileOutputStream(file)) {
                out.write(srt(entry.getValue()).getBytes(StandardCharsets.UTF_8));
            }
            final String name = language.isEmpty() ? base : SubtitleNames.languageName(language);
            parts.add(new Part(Uri.fromFile(file), language, name != null ? name : language));
        }
        return parts;
    }

    static String decode(final byte[] data) throws java.io.IOException {
        final StringBuilder text = new StringBuilder();
        try (Reader reader = com.sigpwned.chardet4j.Chardet.decode(
                new ByteArrayInputStream(data), StandardCharsets.UTF_8)) {
            final char[] chunk = new char[8192];
            int read;
            while ((read = reader.read(chunk)) != -1) {
                text.append(chunk, 0, read);
            }
        }
        if (text.length() > 0 && text.charAt(0) == '\uFEFF') {
            text.deleteCharAt(0);
        }
        return text.toString();
    }

    static String srt(final List<TextCues.Line> lines) {
        final StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            final TextCues.Line line = lines.get(i);
            out.append(i + 1).append('\n')
                    .append(time(line.startUs)).append(" --> ").append(time(line.endUs)).append('\n')
                    .append(line.text).append("\n\n");
        }
        return out.toString();
    }

    private static String time(final long us) {
        final long ms = us / 1000;
        final long millis = ms % 1000;
        return twoDigits(ms / 3_600_000) + ':' + twoDigits(ms / 60_000 % 60)
                + ':' + twoDigits(ms / 1000 % 60) + ',' + (millis < 100 ? "0" : "") + twoDigits(millis);
    }

    private static String twoDigits(final long value) {
        return value < 10 ? "0" + value : Long.toString(value);
    }
}

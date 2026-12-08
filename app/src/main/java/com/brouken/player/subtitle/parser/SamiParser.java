package com.brouken.player.subtitle.parser;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.util.Consumer;
import androidx.media3.extractor.text.CuesWithTiming;
import androidx.media3.extractor.text.SubtitleParser;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// SAMI (.smi, .sami): <SYNC Start=ms> blocks, each holding <P Class=..> text per language
public final class SamiParser implements SubtitleParser {

    public static final String MIME = "text/x-sami";

    // a cue with nothing after it; files normally close with an empty SYNC
    private static final long LAST_CUE_MS = 4_000;

    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern SYNC = Pattern.compile(
            "<sync\\b[^>]*?\\bstart\\s*=\\s*[\"']?(-?\\d+)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern END = Pattern.compile("</body\\s*>|</sami\\s*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_TAG = Pattern.compile("<p\\b([^>]*)>", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLASS = Pattern.compile(
            "\\bclass\\s*=\\s*[\"']?([^\"'\\s>]+)", Pattern.CASE_INSENSITIVE);
    // the style sits inside a comment: .ENCC { Name: English; lang: en-US; }
    private static final Pattern STYLE_CLASS = Pattern.compile("\\.([A-Za-z0-9_-]+)\\s*\\{([^}]*)\\}");
    private static final Pattern STYLE_LANG = Pattern.compile(
            "\\blang\\s*:\\s*([A-Za-z0-9_-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern BR = Pattern.compile("<br\\s*/?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    // the semicolon is often missing (&nbsp); unknown names are left as written
    private static final Pattern ENTITY = Pattern.compile("&(#[xX][0-9a-fA-F]+|#\\d+|[a-zA-Z]+);?");
    private static final Pattern SAFE_STYLE = Pattern.compile(
            "</?(?:b|i|u)>|</font>|<font\\s+color\\s*=\\s*[\"']?#[0-9a-f]{6}[\"']?\\s*>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final Pattern SAMI_TOKEN = Pattern.compile(
            SYNC.pattern() + '|' + P_TAG.pattern() + '|' + END.pattern(), Pattern.CASE_INSENSITIVE);
    private static final Pattern SUBRIP_TIME = Pattern.compile(
            "(?m)^\\s*\\d+:\\d{2}:\\d{2}[,.]\\d{3}\\s*-->");

    @Override
    public void parse(@NonNull byte[] data, @NonNull OutputOptions outputOptions, @NonNull Consumer<CuesWithTiming> output) {
        parse(data, 0, data.length, outputOptions, output);
    }

    @Override
    public void parse(@NonNull byte[] data, int offset, int length, @NonNull OutputOptions outputOptions, @NonNull Consumer<CuesWithTiming> output) {
        final String text = TextCues.decode(data, offset, length);
        if (!SYNC.matcher(text).find() && SUBRIP_TIME.matcher(text).find()) {
            new EnhancedSubripParser().parse(text.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    outputOptions, output);
        } else {
            TextCues.output(parse(text), outputOptions, output);
        }
    }

    @Override
    public void reset() {
    }

    @Override
    public int getCueReplacementBehavior() {
        return Format.CUE_REPLACEMENT_BEHAVIOR_MERGE;
    }

    private static final class Block {
        final long startMs;
        // false when the block only holds other languages, which leave our cue alone
        boolean ours;
        final StringBuilder text = new StringBuilder();

        Block(long startMs) {
            this.startMs = Math.max(startMs, 0);
        }
    }

    @NonNull
    static List<TextCues.Line> parse(@NonNull String source) {
        return parse(source, null);
    }

    // the classes used in the body, in order, each with the lang its style gives (else the class)
    @NonNull
    static Map<String, String> languages(@NonNull String source) {
        final Map<String, String> styled = styleLanguages(source);
        final Map<String, String> used = new LinkedHashMap<>();
        final Matcher p = P_TAG.matcher(COMMENT.matcher(source).replaceAll(""));
        while (p.find()) {
            final String paragraphClass = classOf(p.group(1));
            if (paragraphClass != null && !used.containsKey(paragraphClass)) {
                final String lang = styled.get(paragraphClass.toLowerCase(Locale.ROOT));
                used.put(paragraphClass, lang != null ? lang : paragraphClass);
            }
        }
        return used;
    }

    private static Map<String, String> styleLanguages(final String source) {
        final Map<String, String> styled = new HashMap<>();
        final Matcher firstSync = SYNC.matcher(source);
        final Matcher style = STYLE_CLASS.matcher(source);
        if (firstSync.find()) {
            style.region(0, firstSync.start());
        }
        while (style.find()) {
            final Matcher lang = STYLE_LANG.matcher(style.group(2));
            if (lang.find()) {
                styled.put(style.group(1).toLowerCase(Locale.ROOT), lang.group(1));
            }
        }
        return styled;
    }

    // A file can group SYNC blocks by language and repeat timestamps. Sort each language on
    // its own and use its empty paragraphs to end cues, including gaps between captions.
    static Map<String, List<TextCues.Line>> styledTracks(final String source) {
        final String text = COMMENT.matcher(source).replaceAll("");
        final Map<String, StyledTrack> events = new LinkedHashMap<>();
        final Matcher token = SAMI_TOKEN.matcher(text);
        final Matcher attribute = CLASS.matcher("");
        final Markup markup = new Markup();
        long start = -1;
        int from = 0;
        int end = text.length();
        String language = null;
        while (token.find()) {
            final String time = token.group(1);
            final String paragraph = token.group(2);
            if (time == null && paragraph == null) {
                end = token.start();
                break;
            }
            if (start >= 0 && (time != null || language != null)) {
                recordEvent(events, language == null ? "" : language, start,
                        markup.clean(text.substring(from, token.start())));
            }
            if (time != null) {
                start = Math.max(0, parseLong(time));
                language = null;
            } else {
                language = attribute.reset(paragraph).find()
                        ? attribute.group(1).toLowerCase(Locale.ROOT) : "";
            }
            from = token.end();
        }
        if (start >= 0) {
            recordEvent(events, language == null ? "" : language, start, markup.clean(text.substring(from, end)));
        }

        final Map<String, List<TextCues.Line>> tracks = new LinkedHashMap<>();
        final Map<String, String> tags = styleLanguages(source);
        for (final Map.Entry<String, StyledTrack> track : events.entrySet()) {
            final List<TextCues.Line> lines = track.getValue().lines();
            if (!lines.isEmpty()) {
                final String tag = tags.get(track.getKey());
                tracks.put(tag == null ? track.getKey() : tag, lines);
            }
        }
        return tracks;
    }

    private static void recordEvent(final Map<String, StyledTrack> events,
                                    final String track, final long start, final String caption) {
        if (start > Long.MAX_VALUE / 1000 - LAST_CUE_MS) {
            return;
        }
        if (track.isEmpty() && caption.isEmpty()) {
            events.values().forEach(language -> language.add(start, caption));
        } else {
            events.computeIfAbsent(track, ignored -> new StyledTrack()).add(start, caption);
        }
    }

    private static final class StyledTrack {
        final TreeMap<Long, String> captions = new TreeMap<>();
        final Map<Long, Long> ends = new HashMap<>();
        Long last;

        void add(final long start, final String caption) {
            if (!caption.isEmpty()) {
                captions.merge(start, caption, (old, next) -> old.equals(next) ? old : old + '\n' + next);
                last = start;
            } else if (last != null && start > last) {
                ends.merge(last, start, Math::min);
            }
        }

        List<TextCues.Line> lines() {
            final List<TextCues.Line> lines = new ArrayList<>(captions.size());
            for (final Map.Entry<Long, String> caption : captions.entrySet()) {
                final long start = caption.getKey();
                final Long next = captions.higherKey(start);
                final long end = Math.min(ends.getOrDefault(start,
                        next != null ? next : start + LAST_CUE_MS), next != null ? next : Long.MAX_VALUE);
                lines.add(new TextCues.Line(start * 1000, end * 1000, caption.getValue()));
            }
            return lines;
        }
    }

    private static final class Markup {
        final Matcher tags = TAG.matcher("");
        final Matcher breaks = BR.matcher("");
        final Matcher styles = SAFE_STYLE.matcher("");
        final Matcher spaces = SPACE.matcher("");

        String clean(final String raw) {
            final String text = raw.replace("\u200b", "").trim();
            if (text.isEmpty() || "&nbsp;".equalsIgnoreCase(text) || "&nbsp".equalsIgnoreCase(text)) {
                return "";
            }
            if (text.indexOf('<') < 0) {
                return plain(text).trim();
            }
            tags.reset(text);
            final StringBuilder out = new StringBuilder();
            int from = 0;
            while (tags.find()) {
                out.append(plain(text.substring(from, tags.start())));
                final String tag = tags.group();
                if (breaks.reset(tag).matches()) {
                    out.append('\n');
                } else if (styles.reset(tag).matches()) {
                    out.append(tag.toLowerCase(Locale.ROOT));
                }
                from = tags.end();
            }
            out.append(plain(text.substring(from)));
            final StringBuilder lines = new StringBuilder();
            for (final String line : out.toString().split("\n")) {
                if (!tags.reset(line).replaceAll("").trim().isEmpty()) {
                    if (lines.length() > 0) lines.append('\n');
                    lines.append(line.trim());
                }
            }
            return lines.toString();
        }

        private String plain(final String raw) {
            return spaces.reset(decodeEntities(raw).replace('\u00a0', ' ')).replaceAll(" ")
                    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
        }
    }

    // chosen: one of languages(); null takes the first class used in the body
    @NonNull
    static List<TextCues.Line> parse(@NonNull String source, @Nullable String chosenClass) {
        final String text = COMMENT.matcher(source).replaceAll("");

        final List<Long> starts = new ArrayList<>();
        final List<String> bodies = new ArrayList<>();
        final Matcher sync = SYNC.matcher(text);
        int bodyStart = -1;
        while (sync.find()) {
            if (bodyStart >= 0) {
                bodies.add(text.substring(bodyStart, sync.start()));
            }
            starts.add(parseLong(sync.group(1)));
            bodyStart = sync.end();
        }
        if (bodyStart >= 0) {
            String tail = text.substring(bodyStart);
            final Matcher end = END.matcher(tail);
            if (end.find()) {
                tail = tail.substring(0, end.start());
            }
            bodies.add(tail);
        }

        // several languages: the first class used in the body wins
        String chosen = chosenClass;
        for (String body : bodies) {
            final Matcher p = P_TAG.matcher(body);
            while (chosen == null && p.find()) {
                chosen = classOf(p.group(1));
            }
            if (chosen != null) break;
        }

        final List<Block> blocks = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++) {
            blocks.add(readBlock(starts.get(i), bodies.get(i), chosen));
        }

        final List<TextCues.Line> lines = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) {
            final Block block = blocks.get(i);
            if (!block.ours || block.text.length() == 0) continue;
            long endMs = block.startMs + LAST_CUE_MS;
            for (int j = i + 1; j < blocks.size(); j++) {
                final Block next = blocks.get(j);
                if (next.ours && next.startMs > block.startMs) {
                    endMs = next.startMs;
                    break;
                }
            }
            lines.add(new TextCues.Line(block.startMs * 1000, endMs * 1000, block.text.toString()));
        }
        return lines;
    }

    private static Block readBlock(long startMs, String body, @Nullable String chosen) {
        final Block block = new Block(startMs);
        final List<int[]> spans = new ArrayList<>();
        final List<String> classes = new ArrayList<>();
        final Matcher p = P_TAG.matcher(body);
        while (p.find()) {
            spans.add(new int[]{p.start(), p.end()});
            classes.add(classOf(p.group(1)));
        }
        if (spans.isEmpty()) {
            block.ours = true;
            block.text.append(clean(body));
            return block;
        }
        for (int i = 0; i < spans.size(); i++) {
            final String paragraphClass = classes.get(i);
            if (paragraphClass != null && chosen != null && !paragraphClass.equalsIgnoreCase(chosen)) {
                continue;
            }
            block.ours = true;
            final int to = i + 1 < spans.size() ? spans.get(i + 1)[0] : body.length();
            final String cleaned = clean(body.substring(spans.get(i)[1], to));
            if (!cleaned.isEmpty()) {
                if (block.text.length() > 0) block.text.append('\n');
                block.text.append(cleaned);
            }
        }
        return block;
    }

    @Nullable
    private static String classOf(String attributes) {
        final Matcher matcher = CLASS.matcher(attributes);
        return matcher.find() ? matcher.group(1) : null;
    }

    // raw line breaks are only spacing in SAMI; <br> is the real one
    static String clean(String raw) {
        String text = raw.replaceAll("\\s+", " ");
        text = BR.matcher(text).replaceAll("\n");
        text = TAG.matcher(text).replaceAll("");
        text = decodeEntities(text);
        final StringBuilder out = new StringBuilder();
        for (String line : text.split("\n")) {
            final String tidy = line.replace('\u00A0', ' ').replaceAll(" {2,}", " ").trim();
            if (tidy.isEmpty()) continue;
            if (out.length() > 0) out.append('\n');
            out.append(tidy);
        }
        return out.toString();
    }

    static String decodeEntities(String text) {
        if (text.indexOf('&') < 0) return text;
        final Matcher matcher = ENTITY.matcher(text);
        final StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            final String replacement = entity(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(
                    replacement != null ? replacement : matcher.group()));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    @Nullable
    private static String entity(String name) {
        if (name.startsWith("#")) {
            try {
                final int code = name.length() > 1 && (name.charAt(1) == 'x' || name.charAt(1) == 'X')
                        ? Integer.parseInt(name.substring(2), 16)
                        : Integer.parseInt(name.substring(1));
                return Character.isValidCodePoint(code) ? new String(Character.toChars(code)) : null;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        switch (name.toLowerCase(Locale.ROOT)) {
            case "nbsp":
                return "\u00A0";
            case "amp":
                return "&";
            case "lt":
                return "<";
            case "gt":
                return ">";
            case "quot":
                return "\"";
            case "apos":
                return "'";
            default:
                return null;
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

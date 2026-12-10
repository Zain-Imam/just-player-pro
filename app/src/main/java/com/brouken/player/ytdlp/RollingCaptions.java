package com.brouken.player.ytdlp;

import java.util.regex.Pattern;

final class RollingCaptions {
    private static final Pattern WORD = Pattern.compile("<(?:\\d+:)?\\d{2}:\\d{2}\\.\\d{3}>");
    private static final Pattern STYLE = Pattern.compile("</?c(?:\\.[^ >]+)*>");

    static String normalize(String source) {
        if (!WORD.matcher(source).find()) return source;
        StringBuilder out = new StringBuilder();
        String previous = "";
        String previousEnd = "";
        for (String block : source.replace("\r\n", "\n").split("\n\n+")) {
            String[] lines = block.split("\n");
            int timing = lines.length > 1 && lines[1].contains(" --> ") ? 1 : 0;
            String[] times = lines[timing].split(" --> ", 2);
            if (times.length != 2) {
                out.append(block).append("\n\n");
                previous = "";
                continue;
            }
            StringBuilder body = new StringBuilder();
            String last = "";
            for (int i = timing + 1; i < lines.length; i++) {
                String line = STYLE.matcher(WORD.matcher(lines[i]).replaceAll("")).replaceAll("").trim();
                if (line.isEmpty()) continue;
                if (body.length() == 0 && i == timing + 1 && line.equals(previous)
                        && previousEnd.equals(times[0]) && !WORD.matcher(lines[i]).find()) continue;
                if (body.length() > 0) body.append('\n');
                body.append(line);
                last = line;
            }
            previousEnd = times[1];
            if (body.length() == 0) continue;
            previous = last;
            if (timing == 1) out.append(lines[0]).append('\n');
            out.append(lines[timing]).append('\n').append(body).append("\n\n");
        }
        return out.toString();
    }
}

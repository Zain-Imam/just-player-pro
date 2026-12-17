package com.brouken.player;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Backup {

    private static final String MARK = "just-player-pro-backup";
    private static final int FORMAT = 1;

    public enum Part {
        SETTINGS,
        KEYS,
        HISTORY,
        PER_FILE,
        NETWORK,
        TRACKING
    }

    private Backup() {
    }

    private static final String[] KEY_PREFIXES = {"apiKey", "subtitleAddon"};
    private static final String[] HISTORY_KEYS = {"urlHistory", "onlineIdentities", "recentListPlace",
            "watchedFilms", "onlineLeftPlain", "recentHerePinned", "recentHereHidden", "recentHereFrames"};
    private static final String[] PER_FILE_KEYS = {"subtitleDelayMap", "audioDelayMap", "speedMap", "aspectMap"};

    // device-specific: folder grants and the current playback state
    private static final String[] NEVER = {
            "scopeUri", "scopeUris", "mediaUri", "mediaType",
            "subtitleUri", "subtitleUris", "audioTrackId", "subtitleTrackId",
            "firstRun", "subtitleCustomFontName", "subtitleAddonsSeeded",
            // launch headers may carry tokens; the rest points at files on this device
            "launchMemory", "subtitleLabels", "aspectStep", "aspectStepUri",
            // from Android 13 the phone keeps the app's language, not this setting
            AppLanguage.PREF_KEY, AppLanguage.PREF_OLD_WAY,
            Showcase.PREF_FOLDERS, Showcase.PREF_HIDE_BARS, Showcase.PREF_TV,
            "ytdlpCheckedAt", "ytdlpLatest", "ytdlpToldAbout"
    };

    public static String export(final Context context, final Set<Part> parts) throws JSONException {
        final SharedPreferences preferences =
                PreferenceManager.getDefaultSharedPreferences(context);
        return write(preferences.getAll(), parts);
    }

    static boolean needsPassphrase(final Set<Part> parts) {
        return parts.stream().anyMatch(part -> part != Part.SETTINGS);
    }

    static final class Exported {
        final String contents;
        final int count;

        Exported(final String contents, final int count) {
            this.contents = contents;
            this.count = count;
        }
    }

    static Exported portable(final Context context, final Set<Part> parts,
                             @Nullable final char[] password) throws Exception {
        if (needsPassphrase(parts) && (password == null || password.length == 0)) {
            throw new java.io.IOException("Missing backup passphrase");
        }
        final JSONObject document = new JSONObject(export(context, parts));
        final JSONObject values = document.getJSONObject("values");
        int count = values.length();
        if (parts.contains(Part.HISTORY)) {
            final JSONArray played = new JSONArray();
            final JSONObject local = new JSONObject();
            final Map<String, com.brouken.player.home.Library.Video> indexed = new java.util.HashMap<>();
            for (final com.brouken.player.home.Library.Video video : com.brouken.player.home.Library.videos(context, true)) {
                indexed.put(video.uri.toString(), video);
            }
            final List<Prefs.Played> positions = Prefs.playedNewestFirst(context);
            for (int i = positions.size() - 1; i >= 0; i--) {
                final Prefs.Played item = positions.get(i);
                played.put(new JSONObject().put("link", item.link)
                        .put("position", item.position).put("duration", item.duration));
                final com.brouken.player.home.Library.Video video = indexed.get(item.link);
                if (video != null && video.size > 0) {
                    local.put(item.link, new JSONObject().put("name", video.name).put("size", video.size));
                }
            }
            document.put("positions", played);
            document.put("localMedia", local);
            count += played.length();
        }
        if (parts.contains(Part.NETWORK)) {
            final JSONObject network = com.brouken.player.network.NetworkBackup.export(context);
            document.put("network", network);
            count += network.getJSONArray("servers").length() + network.getJSONArray("favourites").length();
        }
        if (parts.contains(Part.TRACKING)) {
            final JSONObject accounts = com.brouken.player.tracking.Tracking.exportAccounts(context);
            document.put("tracking", accounts);
            count += accounts.length();
        }
        document.put("version", 2);
        return new Exported(password == null ? document.toString(2)
                : BackupEncryption.seal(document, password), count);
    }

    static final class Preview {
        final Map<String, Object> values;
        final List<Prefs.Played> positions;
        @Nullable final JSONObject network;
        @Nullable final JSONObject tracking;
        @Nullable final JSONObject localMedia;
        final int conflicts;

        Preview(final Map<String, Object> values, final List<Prefs.Played> positions,
                @Nullable final JSONObject network, @Nullable final JSONObject tracking,
                @Nullable final JSONObject localMedia, final int conflicts) {
            this.values = values;
            this.positions = positions;
            this.network = network;
            this.tracking = tracking;
            this.localMedia = localMedia;
            this.conflicts = conflicts;
        }
    }

    @Nullable
    static Preview inspect(final Context context, final JSONObject document,
                           final boolean encrypted) throws Exception {
        final Map<String, Object> values = read(document.toString());
        if (values == null) return null;
        final boolean portable = document.optInt("version", FORMAT) == 2;
        final JSONObject network = portable && encrypted ? document.optJSONObject("network") : null;
        final JSONObject tracking = portable && encrypted ? document.optJSONObject("tracking") : null;
        if (network != null) com.brouken.player.network.NetworkBackup.validate(network);
        final List<Prefs.Played> positions = new ArrayList<>();
        final JSONArray saved = portable && encrypted ? document.optJSONArray("positions") : null;
        for (int i = 0; saved != null && i < saved.length(); i++) {
            final JSONObject item = saved.getJSONObject(i);
            final String link = item.getString("link");
            final long position = item.getLong("position");
            final long duration = item.getLong("duration");
            if (link.isEmpty() || position < 0 || duration < 0) {
                throw new java.io.IOException("Invalid playback position");
            }
            positions.add(new Prefs.Played(link, position, duration));
        }
        final Map<String, ?> current = PreferenceManager.getDefaultSharedPreferences(context).getAll();
        int conflicts = 0;
        final java.util.Iterator<Map.Entry<String, Object>> entries = values.entrySet().iterator();
        while (entries.hasNext()) {
            final Map.Entry<String, Object> entry = entries.next();
            final Object previous = current.get(entry.getKey());
            if (previous == null) continue;
            if (!(previous instanceof Set && entry.getValue() instanceof Set)
                    && !previous.getClass().isInstance(entry.getValue())) {
                entries.remove();
            } else if (!previous.equals(entry.getValue())) {
                conflicts++;
            }
        }
        return new Preview(values, positions, network, tracking,
                portable && encrypted ? document.optJSONObject("localMedia") : null, conflicts);
    }

    static Result restore(final Context context, final Preview preview) throws Exception {
        final Map<String, String> servers = preview.network == null ? java.util.Collections.emptyMap()
                : com.brouken.player.network.NetworkBackup.restore(context, preview.network);
        final Map<String, String> localMedia = relinkLocal(context, preview.localMedia);
        final Map<String, Object> values = new java.util.LinkedHashMap<>();
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        for (final Map.Entry<String, Object> entry : preview.values.entrySet()) {
            final Object value = entry.getValue();
            final String key = remap(context, entry.getKey(), servers, localMedia);
            values.put(key, value instanceof String
                    ? mergeValue(preferences, key, remap(context, (String) value, servers, localMedia)) : value);
        }
        if (preview.tracking != null) {
            com.brouken.player.tracking.Tracking.restoreAccounts(context, preview.tracking);
        }
        final List<Prefs.Played> positions = new ArrayList<>();
        for (final Prefs.Played item : preview.positions) {
            positions.add(new Prefs.Played(remap(context, item.link, servers, localMedia),
                    item.position, item.duration));
        }
        if (!positions.isEmpty()) Prefs.restorePlayed(context, positions);
        return apply(context, values);
    }

    private static String mergeValue(final SharedPreferences preferences, final String key, final String imported) {
        final Object stored = preferences.getAll().get(key);
        if (!(stored instanceof String)) return imported;
        final String previous = (String) stored;
        if ("urlHistory".equals(key)) return History.merge(previous, imported);
        if (java.util.Arrays.asList("watchedFilms", "onlineIdentities", "recentListPlace").contains(key)) {
            try {
                final JSONObject current = new JSONObject(previous);
                final JSONObject extra = new JSONObject(imported);
                final java.util.Iterator<String> names = extra.keys();
                while (names.hasNext()) {
                    final String name = names.next();
                    if (!current.has(name)) current.put(name, extra.get(name));
                }
                return current.toString();
            } catch (JSONException unavailable) {
                return previous;
            }
        }
        return imported;
    }

    private static Map<String, String> relinkLocal(final Context context, @Nullable final JSONObject source) {
        final Map<String, String> targets = new java.util.HashMap<>();
        if (source == null || source.length() == 0) return targets;
        final Map<String, String> indexed = new java.util.HashMap<>();
        final Set<String> duplicate = new java.util.HashSet<>();
        for (final com.brouken.player.home.Library.Video video : com.brouken.player.home.Library.videos(context, true)) {
            final String id = video.name + "\n" + video.size;
            if (indexed.putIfAbsent(id, video.uri.toString()) != null) duplicate.add(id);
        }
        final java.util.Iterator<String> links = source.keys();
        while (links.hasNext()) {
            final String original = links.next();
            final JSONObject file = source.optJSONObject(original);
            if (file == null || file.optLong("size") <= 0L) continue;
            final String id = file.optString("name") + "\n" + file.optLong("size");
            final String target = indexed.get(id);
            if (target != null && !duplicate.contains(id) && !target.equals(original)) targets.put(original, target);
        }
        return targets;
    }

    private static String remap(final Context context, String value, final Map<String, String> servers,
                                final Map<String, String> localMedia) {
        for (final Map.Entry<String, String> profile : servers.entrySet()) {
            for (final String prefix : new String[]{"content://" + context.getPackageName() + ".network/",
                    "content://" + BuildConfig.APPLICATION_ID.replace(".debug", "") + ".network/",
                    "content://" + BuildConfig.APPLICATION_ID.replace(".debug", "") + ".debug.network/"}) {
                final String target = "content://" + context.getPackageName() + ".network/";
                final String old = prefix + profile.getKey() + "/";
                final String replacement = target + profile.getValue() + "/";
                value = value.replace(old, replacement).replace(escaped(old), escaped(replacement));
            }
        }
        for (final Map.Entry<String, String> file : localMedia.entrySet()) {
            final String old = file.getKey();
            final String target = file.getValue();
            if (value.equals(old)) return target;
            if (value.endsWith(":" + old)) value = value.substring(0, value.length() - old.length()) + target;
            value = value.replace(old + "\"", target + "\"")
                    .replace(escaped(old) + "\"", escaped(target) + "\"");
        }
        return value;
    }

    private static String escaped(final String link) {
        return link.replace("/", "\\/");
    }

    public static String write(final Map<String, ?> stored, final Set<Part> parts)
            throws JSONException {
        final JSONObject values = new JSONObject();
        for (final Map.Entry<String, ?> entry : stored.entrySet()) {
            final String key = entry.getKey();
            if (isNever(key) || !parts.contains(partOf(key))) {
                continue;
            }
            final JSONObject typed = typed(entry.getValue());
            if (typed != null) {
                values.put(key, typed);
            }
        }

        final JSONArray asked = new JSONArray();
        for (final Part part : parts) {
            asked.put(part.name().toLowerCase(Locale.ROOT));
        }

        final JSONObject document = new JSONObject();
        document.put("format", MARK);
        document.put("version", FORMAT);
        document.put("app", BuildConfig.VERSION_NAME);
        document.put("exported", System.currentTimeMillis());
        document.put("parts", asked);
        document.put("values", values);
        return document.toString(2);
    }

    public static final class Result {
        public final int applied;
        public final boolean recognised;

        Result(final int applied, final boolean recognised) {
            this.applied = applied;
            this.recognised = recognised;
        }
    }

    // unreadable entries are skipped so a file from a newer version still restores
    public static Result restore(final Context context, final String json) {
        final Map<String, Object> values = read(json);
        if (values == null) {
            return new Result(0, false);
        }
        return apply(context, values);
    }

    private static Result apply(final Context context, final Map<String, Object> values) {
        movePre42MpvSize(values);
        movePre50SeekPreview(values);
        final SharedPreferences.Editor editor =
                PreferenceManager.getDefaultSharedPreferences(context).edit();
        for (final Map.Entry<String, Object> entry : values.entrySet()) {
            put(editor, entry.getKey(), entry.getValue());
        }
        editor.apply();
        return new Result(values.size(), true);
    }

    static void movePre42MpvSize(final Map<String, Object> values) {
        final Object size = values.get(Prefs.PREF_KEY_SUBTITLE_SIZE_MPV);
        if (size instanceof Integer && !values.containsKey(Prefs.PREF_KEY_MPV_SIZE_MOVED)) {
            values.put(Prefs.PREF_KEY_SUBTITLE_SIZE_MPV, Prefs.mpvSizeFrom41((Integer) size));
            values.put(Prefs.PREF_KEY_MPV_SIZE_MOVED, true);
        }
    }

    static void movePre50SeekPreview(final Map<String, Object> values) {
        final Object old = values.get("scrubThumbnails");
        if (old instanceof Boolean && !values.containsKey(SeekPreview.PREF_KEY)) {
            values.put(SeekPreview.PREF_KEY, (Boolean) old ? SeekPreview.ALL : SeekPreview.OFF);
        }
    }

    // null for a file that is not a backup; an empty map for an empty backup
    @Nullable
    public static Map<String, Object> read(final String json) {
        final JSONObject document;
        try {
            document = new JSONObject(json);
        } catch (JSONException e) {
            return null;
        }
        if (!MARK.equals(document.optString("format"))) {
            return null;
        }
        final Map<String, Object> values = new java.util.LinkedHashMap<>();
        final JSONObject stored = document.optJSONObject("values");
        if (stored == null) {
            return values;
        }
        final java.util.Iterator<String> keys = stored.keys();
        while (keys.hasNext()) {
            final String key = keys.next();
            if (isNever(key)) {
                continue;
            }
            final JSONObject typed = stored.optJSONObject(key);
            if (typed == null) {
                continue;
            }
            final Object value = value(typed);
            if (value != null) {
                values.put(key, value);
            }
        }
        return values;
    }

    private static Part partOf(final String key) {
        if (key.startsWith("subtitleFormats:")) return Part.HISTORY;
        for (final String prefix : KEY_PREFIXES) {
            if (key.startsWith(prefix)) {
                return Part.KEYS;
            }
        }
        for (final String name : HISTORY_KEYS) {
            if (name.equals(key)) {
                return Part.HISTORY;
            }
        }
        for (final String name : PER_FILE_KEYS) {
            if (name.equals(key)) {
                return Part.PER_FILE;
            }
        }
        return Part.SETTINGS;
    }

    private static boolean isNever(final String key) {
        for (final String name : NEVER) {
            if (name.equals(key)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private static JSONObject typed(final Object value) {
        try {
            final JSONObject object = new JSONObject();
            if (value instanceof Boolean) {
                object.put("t", "b").put("v", value);
            } else if (value instanceof Integer) {
                object.put("t", "i").put("v", value);
            } else if (value instanceof Long) {
                object.put("t", "l").put("v", value);
            } else if (value instanceof Float) {
                object.put("t", "f").put("v", (double) (Float) value);
            } else if (value instanceof String) {
                object.put("t", "s").put("v", value);
            } else if (value instanceof Set) {
                final JSONArray array = new JSONArray();
                for (final Object item : (Set<?>) value) {
                    array.put(String.valueOf(item));
                }
                object.put("t", "set").put("v", array);
            } else {
                return null;
            }
            return object;
        } catch (JSONException e) {
            return null;
        }
    }

    @Nullable
    private static Object value(@NonNull final JSONObject typed) {
        switch (typed.optString("t")) {
            case "b":
                return typed.optBoolean("v");
            case "i":
                return typed.optInt("v");
            case "l":
                return typed.optLong("v");
            case "f":
                return (float) typed.optDouble("v");
            case "s":
                return typed.optString("v");
            case "set": {
                final JSONArray array = typed.optJSONArray("v");
                if (array == null) {
                    return null;
                }
                final Set<String> items = new LinkedHashSet<>();
                for (int i = 0; i < array.length(); i++) {
                    items.add(array.optString(i));
                }
                return items;
            }
            default:
                return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static void put(final SharedPreferences.Editor editor, final String key,
                            final Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Set) {
            editor.putStringSet(key, (Set<String>) value);
        }
    }

    public static String suggestedFileName() {
        final java.text.SimpleDateFormat day =
                new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        return "just-player-pro-" + day.format(new java.util.Date()) + ".json";
    }

    public static List<String> partsIn(final String json) {
        final List<String> named = new ArrayList<>();
        try {
            final JSONArray parts = new JSONObject(json).optJSONArray("parts");
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    named.add(parts.optString(i));
                }
            }
        } catch (JSONException e) {
        }
        return named;
    }
}

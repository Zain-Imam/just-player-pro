package com.brouken.player.tracking;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.brouken.player.BuildConfig;
import com.brouken.player.Utils;
import com.brouken.player.online.Identity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import okhttp3.Request;
import okhttp3.Response;

// AniList keeps one number per anime, how many episodes are watched, not a list of episodes.
// So: progress only goes up, a Completed or Dropped entry is never touched, a write happens only
// when ARM matches the film by id (never by name), and Unwatch only undoes this app's own write.
// AniList has no TV sign-in code, so its own page shows a token that is pasted into the app.
final class AniList implements Tracking.Service {

    static final AniList INSTANCE = new AniList();

    private static final String API = "https://graphql.anilist.co";
    private static final String ARM = "https://arm.haglund.dev/api/v2/";
    private static final String UNDO = Tracking.ANILIST + ".undo";

    private AniList() {
    }

    @Override
    public String name() {
        return Tracking.ANILIST;
    }

    @Override
    public boolean available() {
        return !BuildConfig.ANILIST_CLIENT_ID.isEmpty();
    }

    // AniList shows no watched list here: its entries are per anime, not per episode
    @Override
    public boolean ticks() {
        return false;
    }

    @Override
    public boolean connected(final Context context) {
        final SharedPreferences prefs = Tracking.prefs(context);
        return prefs.getString(name() + ".token", null) != null
                && prefs.getLong(name() + ".expires", Long.MAX_VALUE) > System.currentTimeMillis();
    }

    static Uri authorizeUrl() {
        return Uri.parse("https://anilist.co/api/v2/oauth/authorize").buildUpon()
                .appendQueryParameter("client_id", BuildConfig.ANILIST_CLIENT_ID)
                .appendQueryParameter("response_type", "token")
                .build();
    }

    // the pasted token, checked with AniList before it is kept; returns the user's name
    static String signIn(final Context context, final String pasted) throws Exception {
        final String token = cleanToken(pasted);
        final String user = check(token);
        final long expires = expiryOf(token);
        Tracking.prefs(context).edit()
                .putString(Tracking.ANILIST + ".token", token)
                .putString(Tracking.ANILIST + ".user", user)
                .putLong(Tracking.ANILIST + ".expires", expires > 0 ? expires : Long.MAX_VALUE)
                .apply();
        return user;
    }

    static String check(@Nullable final String token) throws Exception {
        if (token == null) {
            throw new IllegalArgumentException("not a token");
        }
        return query(token, "query{Viewer{id name}}", new JSONObject())
                .getJSONObject("Viewer").getString("name");
    }

    static void signOut(final Context context) {
        Tracking.forget(context, INSTANCE);
        Tracking.prefs(context).edit().remove(UNDO).remove(Tracking.ANILIST + ".offered").apply();
    }

    // the page shows the bare token; a whole copied address carries it after access_token=
    @Nullable
    @VisibleForTesting
    static String cleanToken(@Nullable final String pasted) {
        if (pasted == null) {
            return null;
        }
        String token = pasted.trim();
        final int at = token.indexOf("access_token=");
        if (at >= 0) {
            token = token.substring(at + "access_token=".length());
            final int end = token.indexOf('&');
            if (end >= 0) {
                token = token.substring(0, end);
            }
        }
        token = token.replaceAll("\\s", "");
        // a signed token: three parts with dots between
        return token.split("\\.").length == 3 && token.length() > 40 ? token : null;
    }

    // AniList tokens last a year and say when in their middle part
    @VisibleForTesting
    static long expiryOf(final String token) {
        try {
            final String[] parts = token.split("\\.");
            final String json = new String(Base64.decode(parts[1], Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP),
                    StandardCharsets.UTF_8);
            return new JSONObject(json).optLong("exp", 0) * 1000L;
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public void scrobble(final Context context, final String action, final Identity identity, final float percent)
            throws Exception {
        // the player sends stop only once the film counts as watched
        if (Tracking.STOP.equals(action)) {
            mark(context, identity.isSeries ? new Target(identity.tmdbId, identity.season, identity.episode)
                    : new Target(identity.imdbId), keyOf(identity));
        }
    }

    @Override
    public void history(final Context context, final List<String> keys, final boolean add) throws Exception {
        for (final String key : keys) {
            if (add) {
                final Target target = targetOf(context, key);
                if (target != null) {
                    mark(context, target, key);
                }
            } else {
                unwatch(context, key, null);
            }
        }
    }

    @Override
    public void unwatch(final Context context, final String key, @Nullable final String list) throws Exception {
        final JSONObject undo = undoRecords(context).optJSONObject(key);
        if (undo == null) {
            Utils.log("AniList: nothing of ours to undo for " + key);
            return;
        }
        final int media = undo.getInt("media");
        final JSONObject entry = entryOf(context, media);
        final JSONObject now = entry == null ? null : entry.optJSONObject("mediaListEntry");
        // changed since, by hand or by another app: theirs to keep
        if (now == null || now.optInt("progress", -1) != undo.getInt("wroteProgress")
                || !undo.getString("wroteStatus").equals(now.optString("status"))) {
            Utils.log("AniList: entry changed since this app wrote it, left as it is");
            forgetUndo(context, key);
            return;
        }
        if (undo.optBoolean("created")) {
            mutate(context, "mutation($id:Int){DeleteMediaListEntry(id:$id){deleted}}",
                    new JSONObject().put("id", now.getInt("id")));
        } else {
            mutate(context, "mutation($m:Int,$p:Int,$s:MediaListStatus){SaveMediaListEntry(mediaId:$m,progress:$p,status:$s){id}}",
                    new JSONObject().put("m", media).put("p", undo.getInt("progress")).put("s", undo.getString("status")));
        }
        forgetUndo(context, key);
        Utils.log("AniList: undone for " + key);
    }

    @Nullable
    @Override
    public Set<String> watched(final Context context) {
        return null;
    }

    // what to look up: a film by IMDb id, an episode by show, season and number
    static final class Target {
        @Nullable
        final String imdb;
        final int show;
        final int season;
        final int episode;

        Target(@Nullable final String imdb) {
            this.imdb = imdb;
            this.show = 0;
            this.season = 0;
            this.episode = 1;
        }

        Target(final int show, @Nullable final Integer season, @Nullable final Integer episode) {
            this.imdb = null;
            this.show = show;
            this.season = season == null ? 1 : season;
            this.episode = episode == null ? 1 : episode;
        }
    }

    @Nullable
    private static String keyOf(final Identity identity) {
        return com.brouken.player.Watched.filmKey(identity);
    }

    // "movie:603" needs the film's IMDb id from TMDB; "tv:1429:3:5" is enough as it is
    @Nullable
    private static Target targetOf(final Context context, final String key) {
        final String[] parts = key.split(":");
        try {
            if (parts.length == 2 && "movie".equals(parts[0])) {
                final String imdb = com.brouken.player.online.Tmdb.movieImdb(context, Integer.parseInt(parts[1]));
                return imdb == null ? null : new Target(imdb);
            }
            if (parts.length == 4 && "tv".equals(parts[0])) {
                return new Target(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            }
        } catch (NumberFormatException ignored) {
        }
        return null;
    }

    private void mark(final Context context, @NonNull final Target target, @Nullable final String key) throws Exception {
        final Match match = match(target);
        if (match == null) {
            Utils.log("AniList: not matched by id, nothing written");
            return;
        }
        final JSONObject media = entryOf(context, match.anilist);
        if (media == null) {
            return;
        }
        final int total = media.optInt("episodes", 0);
        final JSONObject entry = media.optJSONObject("mediaListEntry");
        final String status = entry == null ? null : entry.optString("status", null);
        final int progress = entry == null ? 0 : entry.optInt("progress", 0);
        final String wanted = decide(status, progress, match.episode, total);
        if (wanted == null) {
            Utils.log("AniList: left as it is (" + status + ", " + progress + "/" + total + ", episode " + match.episode + ")");
            return;
        }
        mutate(context, "mutation($m:Int,$p:Int,$s:MediaListStatus){SaveMediaListEntry(mediaId:$m,progress:$p,status:$s){id progress status}}",
                new JSONObject().put("m", match.anilist).put("p", match.episode).put("s", wanted));
        if (key != null) {
            final JSONObject undo = new JSONObject()
                    .put("media", match.anilist)
                    .put("created", entry == null)
                    .put("progress", progress)
                    .put("status", status == null ? "CURRENT" : status)
                    .put("wroteProgress", match.episode)
                    .put("wroteStatus", wanted);
            final JSONObject all = undoRecords(context);
            all.put(key, undo);
            Tracking.prefs(context).edit().putString(UNDO, all.toString()).apply();
        }
        Utils.log("AniList: progress " + match.episode + (total > 0 ? "/" + total : "") + ", " + wanted);
    }

    // the new status, or null to leave the entry alone
    @Nullable
    @VisibleForTesting
    static String decide(@Nullable final String status, final int progress, final int episode, final int total) {
        if ("COMPLETED".equals(status) || "DROPPED".equals(status)) {
            return null;
        }
        if (episode <= progress) {
            return null;
        }
        if (total > 0 && episode > total) {
            return null;
        }
        if ("REPEATING".equals(status)) {
            return "REPEATING";
        }
        return total > 0 && episode == total ? "COMPLETED" : "CURRENT";
    }

    static final class Match {
        final int anilist;
        final int episode;

        Match(final int anilist, final int episode) {
            this.anilist = anilist;
            this.episode = episode;
        }
    }

    // Episode Info's matching: ARM maps ids; a TMDB season split over several AniList entries
    // is walked in order of their start dates, counting episodes through them
    @Nullable
    private static Match match(final Target target) throws Exception {
        if (target.imdb != null) {
            final JSONArray found = arm("imdb?id=" + target.imdb + "&include=anilist,themoviedb-season");
            // a film is one entry, and is not a season of a show
            if (found == null || found.length() != 1) {
                return null;
            }
            final JSONObject only = found.getJSONObject(0);
            final int anilist = only.optInt("anilist", 0);
            return anilist > 0 ? new Match(anilist, 1) : null;
        }
        final JSONArray found = arm("themoviedb?id=" + target.show + "&include=anilist,themoviedb,themoviedb-season");
        if (found == null) {
            return null;
        }
        final List<JSONObject> parts = new ArrayList<>();
        final List<JSONObject> later = new ArrayList<>();
        for (int i = 0; i < found.length(); i++) {
            final JSONObject entry = found.getJSONObject(i);
            // a film shares the number space with shows: only rows with a season are this show
            if (entry.isNull("themoviedb-season") || entry.optInt("anilist", 0) <= 0) {
                continue;
            }
            final int season = entry.getInt("themoviedb-season");
            if (season == target.season) {
                parts.add(entry);
            } else if (season > target.season) {
                later.add(entry);
            }
        }
        if (parts.isEmpty()) {
            return null;
        }
        if (parts.size() == 1 && later.isEmpty()) {
            return new Match(parts.get(0).getInt("anilist"), target.episode);
        }
        final List<Integer> ids = new ArrayList<>();
        for (final JSONObject part : parts) {
            ids.add(part.getInt("anilist"));
        }
        for (final JSONObject part : later) {
            ids.add(part.getInt("anilist"));
        }
        final Map<Integer, int[]> facts = partFacts(ids);
        final Integer single = parts.size() == 1 ? parts.get(0).getInt("anilist") : null;
        if (single != null) {
            final int[] own = facts.get(single);
            if (own == null || own[0] <= 0 || target.episode <= own[0]) {
                return new Match(single, target.episode);
            }
        }
        // this season's parts, then the seasons TMDB folded into it, by start date
        final List<Integer> order = new ArrayList<>();
        final List<Integer> seasonParts = new ArrayList<>();
        for (final JSONObject part : parts) {
            seasonParts.add(part.getInt("anilist"));
        }
        final java.util.Comparator<Integer> byStart = (a, b) -> Integer.compare(
                facts.containsKey(a) ? facts.get(a)[1] : Integer.MAX_VALUE,
                facts.containsKey(b) ? facts.get(b)[1] : Integer.MAX_VALUE);
        Collections.sort(seasonParts, byStart);
        order.addAll(seasonParts);
        final List<Integer> laterParts = new ArrayList<>();
        for (final JSONObject part : later) {
            laterParts.add(part.getInt("anilist"));
        }
        Collections.sort(laterParts, byStart);
        order.addAll(laterParts);
        int left = target.episode;
        for (int i = 0; i < order.size(); i++) {
            final int[] fact = facts.get(order.get(i));
            final int count = fact == null ? 0 : fact[0];
            if (i == order.size() - 1 || (count > 0 && left <= count)) {
                return new Match(order.get(i), left);
            }
            if (count <= 0) {
                return null;
            }
            left -= count;
        }
        return null;
    }

    // episode count and start date (yyyymmdd) of each AniList entry
    private static Map<Integer, int[]> partFacts(final List<Integer> ids) throws Exception {
        final JSONObject data = query(null,
                "query($ids:[Int]){Page(perPage:50){media(id_in:$ids,type:ANIME){id episodes startDate{year month day}}}}",
                new JSONObject().put("ids", new JSONArray(ids)));
        final Map<Integer, int[]> facts = new HashMap<>();
        final JSONArray media = data.getJSONObject("Page").getJSONArray("media");
        for (int i = 0; i < media.length(); i++) {
            final JSONObject one = media.getJSONObject(i);
            final JSONObject start = one.optJSONObject("startDate");
            final int date = start == null ? 99991231
                    : (start.isNull("year") ? 9999 : start.getInt("year")) * 10000
                    + (start.isNull("month") ? 12 : start.getInt("month")) * 100
                    + (start.isNull("day") ? 31 : start.getInt("day"));
            facts.put(one.getInt("id"), new int[]{one.isNull("episodes") ? 0 : one.getInt("episodes"), date});
        }
        return facts;
    }

    @Nullable
    private static JSONArray arm(final String path) {
        final com.brouken.player.online.Http.Result result =
                com.brouken.player.online.Http.get(ARM + path, null);
        if (!result.ok()) {
            return null;
        }
        try {
            return new JSONArray(result.body);
        } catch (Exception e) {
            return null;
        }
    }

    // the user's entry, read fresh before every write
    @Nullable
    private JSONObject entryOf(final Context context, final int media) throws Exception {
        final JSONObject data = query(token(context),
                "query($id:Int){Media(id:$id,type:ANIME){id episodes mediaListEntry{id status progress}}}",
                new JSONObject().put("id", media));
        return data.optJSONObject("Media");
    }

    private void mutate(final Context context, final String mutation, final JSONObject variables) throws Exception {
        query(token(context), mutation, variables);
    }

    @Nullable
    private String token(final Context context) {
        return Tracking.prefs(context).getString(name() + ".token", null);
    }

    // AniList allows 90 requests a minute and says how long to wait when it is busy;
    // one wait and one retry, then the error stands
    private static JSONObject query(@Nullable final String token, final String query, final JSONObject variables)
            throws Exception {
        for (int attempt = 0; ; attempt++) {
            final Request.Builder request = new Request.Builder().url(API)
                    .header("Accept", "application/json")
                    .header("User-Agent", Tracking.USER_AGENT)
                    .post(Tracking.json(new JSONObject().put("query", query).put("variables", variables)));
            if (token != null) {
                request.header("Authorization", "Bearer " + token);
            }
            try (Response response = com.brouken.player.online.Http.client().newCall(request.build()).execute()) {
                final String text = response.body() == null ? "" : response.body().string();
                if (response.code() == 429 && attempt == 0) {
                    final String after = response.header("Retry-After");
                    long seconds = 60;
                    try {
                        seconds = Math.max(1, Math.min(65, Long.parseLong(after == null ? "60" : after.trim())));
                    } catch (NumberFormatException ignored) {
                    }
                    Thread.sleep(seconds * 1000L);
                    continue;
                }
                if (!response.isSuccessful()) {
                    throw new Tracking.HttpError(response.code(), text);
                }
                final JSONObject body = new JSONObject(text);
                final JSONArray errors = body.optJSONArray("errors");
                if (errors != null && errors.length() > 0) {
                    throw new Tracking.HttpError(400, errors.toString());
                }
                return body.getJSONObject("data");
            }
        }
    }

    private static JSONObject undoRecords(final Context context) {
        try {
            return new JSONObject(Tracking.prefs(context).getString(UNDO, "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void forgetUndo(final Context context, final String key) {
        final JSONObject all = undoRecords(context);
        all.remove(key);
        Tracking.prefs(context).edit().putString(UNDO, all.toString()).apply();
    }
}

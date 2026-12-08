package com.brouken.player.tracking;


import android.content.Context;
import android.net.Uri;

import androidx.annotation.Nullable;

import com.brouken.player.BuildConfig;
import com.brouken.player.Watched;
import com.brouken.player.online.Identity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

// Simkl's OAuth 2.0 sign-in: PKCE in the browser on phones, a code typed on simkl.com/pin on TVs.
// Tokens last a week; the refresh token lasts half a year from its last use.
final class Simkl implements Tracking.Service {

    static final Simkl INSTANCE = new Simkl();

    private static final String API = "https://api.simkl.com";
    static final String REDIRECT = "justplayerpro://auth/simkl";
    private static final String SCOPE = "media:read media:write";
    private static final String DEVICE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";

    @Override
    public String name() {
        return Tracking.SIMKL;
    }

    @Override
    public boolean available() {
        return !BuildConfig.SIMKL_CLIENT_ID.isEmpty();
    }

    @Override
    public boolean connected(final Context context) {
        return available() && Tracking.prefs(context).getString(Tracking.SIMKL + ".token", null) != null;
    }

    // renewed an hour before it runs out; a renewal Simkl refuses means signing in again
    @Nullable
    private static synchronized String token(final Context context) throws Exception {
        final android.content.SharedPreferences prefs = Tracking.prefs(context);
        final String token = prefs.getString(Tracking.SIMKL + ".token", null);
        if (token != null && System.currentTimeMillis() > prefs.getLong(Tracking.SIMKL + ".expires", 0) - 3_600_000) {
            renew(context);
            return prefs.getString(Tracking.SIMKL + ".token", null);
        }
        return token;
    }

    private static void renew(final Context context) throws Exception {
        try {
            saveTokens(context, oauth(new FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("client_id", BuildConfig.SIMKL_CLIENT_ID)
                    .add("refresh_token", Tracking.prefs(context).getString(Tracking.SIMKL + ".refresh", ""))));
        } catch (java.io.IOException e) {
            if ("HTTP 400".equals(e.getMessage()) || "HTTP 401".equals(e.getMessage())) {
                Tracking.forget(context, INSTANCE);
            }
            throw e;
        }
    }

    static Uri authorizeUrl(final String challenge, final String state) {
        return Uri.parse("https://simkl.com/oauth2/authorize").buildUpon()
                .appendQueryParameter("client_id", BuildConfig.SIMKL_CLIENT_ID)
                .appendQueryParameter("redirect_uri", REDIRECT)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", SCOPE)
                .appendQueryParameter("state", state)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .build();
    }

    static void exchange(final Context context, final String code, final String verifier) throws Exception {
        saveTokens(context, oauth(new FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("client_id", BuildConfig.SIMKL_CLIENT_ID)
                .add("code", code)
                .add("redirect_uri", REDIRECT)
                .add("code_verifier", verifier)));
        signedIn(context);
    }

    // a TV: a code to type on simkl.com/pin from any device
    static JSONObject deviceCode() throws Exception {
        return oauthAt("/oauth2/device", new FormBody.Builder()
                .add("client_id", BuildConfig.SIMKL_CLIENT_ID)
                .add("scope", SCOPE));
    }

    // true once the code has been entered; Simkl answers 400 until then
    static boolean deviceDone(final Context context, final String deviceCode) throws Exception {
        final JSONObject answer;
        try (Response response = com.brouken.player.online.Http.client().newCall(new Request.Builder()
                .url(API + "/oauth2/token")
                .header("User-Agent", Tracking.USER_AGENT)
                .post(new FormBody.Builder()
                        .add("grant_type", DEVICE_GRANT)
                        .add("client_id", BuildConfig.SIMKL_CLIENT_ID)
                        .add("device_code", deviceCode).build()).build()).execute()) {
            final String text = response.body() == null ? "" : response.body().string();
            if (response.code() != 200) {
                // asked too often: Simkl wants five more seconds between tries
                if (text.contains("slow_down")) {
                    Thread.sleep(5000);
                }
                return false;
            }
            answer = new JSONObject(text);
        }
        saveTokens(context, answer);
        signedIn(context);
        return true;
    }

    private static JSONObject oauth(final FormBody.Builder body) throws Exception {
        return oauthAt("/oauth2/token", body);
    }

    private static JSONObject oauthAt(final String path, final FormBody.Builder body) throws Exception {
        return new JSONObject(Tracking.send(new Request.Builder().url(API + path)
                .header("User-Agent", Tracking.USER_AGENT)
                .post(body.build()).build()));
    }

    private static void saveTokens(final Context context, final JSONObject answer) throws Exception {
        final android.content.SharedPreferences.Editor editor = Tracking.prefs(context).edit()
                .putString(Tracking.SIMKL + ".token", answer.getString("access_token"))
                .putLong(Tracking.SIMKL + ".expires",
                        System.currentTimeMillis() + answer.optLong("expires_in", 604800) * 1000);
        // the same refresh token comes back each time; kept if a renewal leaves it out
        final String refresh = Tracking.text(answer, "refresh_token");
        if (refresh != null) {
            editor.putString(Tracking.SIMKL + ".refresh", refresh);
        }
        editor.apply();
    }

    private static void signedIn(final Context context) {
        try {
            final JSONObject settings = new JSONObject(Tracking.send(request("/users/settings", token(context))
                    .post(Tracking.json(new JSONObject())).build()));
            final String name = Tracking.text(settings.optJSONObject("user"), "name");
            if (name != null) {
                Tracking.prefs(context).edit().putString(Tracking.SIMKL + ".user", name).apply();
            }
        } catch (Exception ignored) {
            // the name is only shown in Settings
        }
    }

    static void signOut(final Context context) {
        final String token = Tracking.prefs(context).getString(Tracking.SIMKL + ".token", null);
        Tracking.forget(context, INSTANCE);
        if (token == null) {
            return;
        }
        new Thread(() -> {
            try {
                oauthAt("/oauth2/revoke", new FormBody.Builder()
                        .add("client_id", BuildConfig.SIMKL_CLIENT_ID)
                        .add("token", token));
            } catch (Exception ignored) {
                // gone from the device either way
            }
        }, "simkl revoke").start();
    }

    // every call carries the app's id and name, as Simkl asks
    private static HttpUrl.Builder url(final String path) {
        return HttpUrl.get(API + path).newBuilder()
                .addQueryParameter("client_id", BuildConfig.SIMKL_CLIENT_ID)
                .addQueryParameter("app-name", "justplayerpro")
                .addQueryParameter("app-version", BuildConfig.VERSION_NAME);
    }

    private static Request.Builder request(final String path, @Nullable final String token) {
        return request(url(path).build(), token);
    }

    private static Request.Builder request(final HttpUrl url, @Nullable final String token) {
        final Request.Builder builder = new Request.Builder().url(url)
                .header("User-Agent", Tracking.USER_AGENT)
                .header("simkl-api-key", BuildConfig.SIMKL_CLIENT_ID);
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    // a token Simkl no longer takes is renewed once; refused again, the account is signed out
    private String call(final Context context, final Request request) throws Exception {
        try {
            return Tracking.send(request);
        } catch (java.io.IOException e) {
            if (!"HTTP 401".equals(e.getMessage())) {
                throw e;
            }
            renew(context);
            final String token = Tracking.prefs(context).getString(Tracking.SIMKL + ".token", "");
            return Tracking.send(request.newBuilder().header("Authorization", "Bearer " + token).build());
        }
    }

    // Simkl takes one write a second and locks a user's writes for 20 s after some; a history
    // change refused for that is sent once more when the lock is over, so it is never lost
    private String write(final Context context, final Request request) throws Exception {
        try {
            return call(context, request);
        } catch (Tracking.HttpError e) {
            if (!e.isWriteLimit()) {
                throw e;
            }
            Thread.sleep(21_000);
            return call(context, request);
        }
    }

    // a lost start or pause only costs Simkl's "watching now", so these are never sent twice
    @Override
    public void scrobble(final Context context, final String action, final Identity identity,
                         final float percent) throws Exception {
        final JSONObject body = new JSONObject().put("progress", percent);
        if (identity.isSeries) {
            body.put("show", Tracking.media(identity).put("use_tvdb_anime_seasons", true));
            body.put("episode", new JSONObject().put("season", identity.season).put("number", identity.episode));
        } else {
            body.put("movie", Tracking.media(identity));
        }
        final HttpUrl.Builder url = url("/scrobble/" + action);
        if (Tracking.STOP.equals(action)) {
            // watched at the Settings point rather than Simkl's own 80%
            url.addQueryParameter("min_progress", String.valueOf(Tracking.watchedPercent(context)));
        }
        call(context, request(url.build(), token(context)).post(Tracking.json(body)).build());
        final boolean refused = Tracking.lastStatus.get() == 409;
        final String key = Watched.filmKey(identity);
        if (!Tracking.STOP.equals(action) || percent < Tracking.watchedPercent(context) || key == null) {
            return;
        }
        // Simkl takes one stop per film an hour, even after an Unwatch; a rewatch after this
        // app's own Unwatch goes to the history instead, so it is not lost. Any other refusal
        // is a viewing already counted, perhaps by another app, and is left alone
        if (refused && unwatchedLately(context, key)) {
            Thread.sleep(1_500);
            history(context, java.util.Collections.singletonList(key), true);
        } else if (!identity.isSeries) {
            outOfDropped(context, java.util.Collections.singletonList(key));
        }
        // counted: a second stop inside the hour is then seen as the same viewing
        Tracking.showAtOnce(context, key, true);
    }

    // Simkl keeps a dropped film dropped and unwatched whatever is sent to its history or
    // scrobble; moving it to Completed is the one way it takes the watch
    private void outOfDropped(final Context context, final List<String> keys) throws Exception {
        final JSONArray movies = new JSONArray();
        for (final String key : keys) {
            if (key != null && key.startsWith("movie:") && "dropped".equals(listOf(context, key))) {
                movies.put(new JSONObject().put("to", "completed")
                        .put("ids", new JSONObject().put("tmdb", key.substring("movie:".length()))));
            }
        }
        if (movies.length() > 0) {
            Thread.sleep(1_500);
            write(context, request("/sync/add-to-list", token(context))
                    .post(Tracking.json(new JSONObject().put("movies", movies))).build());
        }
    }

    // Simkl keeps each anime season as its own entry and numbers it from 1; this asks it to read
    // the season the way TVDB and TMDB count, as the app does. Other shows ignore it
    static JSONObject tvdbSeasons(final JSONObject body) throws Exception {
        final JSONArray shows = body.optJSONArray("shows");
        for (int i = 0; shows != null && i < shows.length(); i++) {
            shows.getJSONObject(i).put("use_tvdb_anime_seasons", true);
        }
        return body;
    }

    @Override
    public void history(final Context context, final List<String> keys, final boolean add) throws Exception {
        write(context, request(add ? "/sync/history" : "/sync/history/remove", token(context))
                .post(Tracking.json(tvdbSeasons(Tracking.historyBody(keys, add)))).build());
        if (add) {
            outOfDropped(context, keys);
        }
    }

    // Simkl's remove takes a film off every list too, Plan to watch included, so it goes back on
    // the one it was on before this app marked it. A show's first episode moves the show to
    // Watching; with that episode gone and no other seen, the show goes back where it was
    private static final String UNWATCHED = Tracking.SIMKL + ".unwatched";
    private static final long HOUR_MS = 60 * 60 * 1000L;

    // this app's Unwatch of that film within Simkl's hour; read once
    private static boolean unwatchedLately(final Context context, final String key) {
        try {
            final JSONObject all = new JSONObject(Tracking.prefs(context).getString(UNWATCHED, "{}"));
            final long at = all.optLong(key, 0);
            all.remove(key);
            Tracking.prefs(context).edit().putString(UNWATCHED, all.toString()).apply();
            return at > 0 && System.currentTimeMillis() - at < HOUR_MS;
        } catch (Exception e) {
            return false;
        }
    }

    private static void noteUnwatched(final Context context, final String key) {
        try {
            final JSONObject all = new JSONObject(Tracking.prefs(context).getString(UNWATCHED, "{}"));
            final long now = System.currentTimeMillis();
            // only the last hour matters
            final java.util.Iterator<String> old = all.keys();
            final java.util.List<String> stale = new java.util.ArrayList<>();
            while (old.hasNext()) {
                final String k = old.next();
                if (now - all.optLong(k, 0) >= HOUR_MS) {
                    stale.add(k);
                }
            }
            for (final String k : stale) {
                all.remove(k);
            }
            all.put(key, now);
            Tracking.prefs(context).edit().putString(UNWATCHED, all.toString()).apply();
        } catch (Exception ignored) {
            // a lost note only costs a quick rewatch its mark
        }
    }

    @Override
    public void unwatch(final Context context, final String key, @Nullable final String list) throws Exception {
        history(context, java.util.Collections.singletonList(key), false);
        noteUnwatched(context, key);
        if (list == null) {
            return;
        }
        if (key.startsWith("movie:")) {
            Thread.sleep(1_500);
            write(context, request("/sync/add-to-list", token(context))
                    .post(Tracking.json(listBody(key.substring("movie:".length()), list))).build());
            return;
        }
        final String[] parts = key.split(":");
        if (parts.length != 4 || !"tv".equals(parts[0])) {
            return;
        }
        // read fresh from Simkl, so episodes seen in another app or device keep the show;
        // unread, the show is left where it is
        final Set<String> fresh = watched(context);
        if (fresh != null) {
            Tracking.prefs(context).edit().putString(Tracking.SIMKL + ".watched",
                    new JSONArray(fresh).toString()).apply();
        }
        if (anyEpisodeSeen(context, parts[1])) {
            return;
        }
        Thread.sleep(1_500);
        if (NO_LIST.equals(list)) {
            // on no list before: taken off Watching, but only when Simkl has one entry for it,
            // as an anime's seasons share a TMDB id and another may hold episodes
            final String simkl = onlyEntry(context, parts[1]);
            if (simkl != null) {
                write(context, request("/sync/history/remove", token(context))
                        .post(Tracking.json(new JSONObject().put("shows", new JSONArray().put(
                                new JSONObject().put("ids", new JSONObject().put("simkl", simkl)))))).build());
            }
            return;
        }
        final int at = list.indexOf('@');
        if (at > 0) {
            write(context, request("/sync/add-to-list", token(context))
                    .post(Tracking.json(new JSONObject().put("shows", new JSONArray().put(new JSONObject()
                            .put("to", list.substring(0, at))
                            .put("ids", new JSONObject().put("simkl", list.substring(at + 1))))))).build());
        }
    }

    static final String NO_LIST = "none";

    private static boolean anyEpisodeSeen(final Context context, final String tmdb) {
        for (final String seen : Tracking.keys(context, INSTANCE)) {
            if (seen.startsWith("tv:" + tmdb + ":") || seen.equals("tv:" + tmdb)) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private String onlyEntry(final Context context, final String tmdb) throws Exception {
        final JSONArray found = new JSONArray(call(context, request(url("/search/id")
                .addQueryParameter("tmdb", tmdb).addQueryParameter("type", "show").build(), null).build()));
        // Simkl calls a show "tv" or, for anime, "anime"
        final String type = found.length() == 1 ? Tracking.text(found.getJSONObject(0), "type") : null;
        if (!"tv".equals(type) && !"anime".equals(type)) {
            return null;
        }
        return Tracking.text(found.getJSONObject(0).optJSONObject("ids"), "simkl");
    }

    // {"movies":[{"to":"plantowatch","ids":{"tmdb":"603"}}]}, as Simkl's docs write it
    static JSONObject listBody(final String tmdb, final String list) throws Exception {
        return new JSONObject().put("movies", new JSONArray().put(new JSONObject()
                .put("to", list).put("ids", new JSONObject().put("tmdb", tmdb))));
    }

    // a film: plantowatch or dropped. An episode of a show with none seen yet: the show's list
    // and Simkl id ("hold@1664094"), or "none" when the show is on no list
    @Nullable
    @Override
    public String listOf(final Context context, final String key) {
        try {
            final JSONObject listed = new JSONObject(Tracking.prefs(context)
                    .getString(Tracking.SIMKL + ".listed", "{}"));
            final String[] parts = key == null ? new String[0] : key.split(":");
            if (parts.length == 4 && "tv".equals(parts[0])) {
                if (anyEpisodeSeen(context, parts[1])) {
                    return null;
                }
                final String show = Tracking.text(listed, "tv:" + parts[1]);
                // "on no list" only from a list fetched in full, never from one not read yet
                return show != null ? show
                        : Tracking.prefs(context).contains(Tracking.SIMKL + ".activity") ? NO_LIST : null;
            }
            return Tracking.text(listed, key);
        } catch (Exception e) {
            return null;
        }
    }

    @Nullable
    @Override
    public Set<String> watched(final Context context) throws Exception {
        final String token = token(context);
        // nothing changed since the last list: not fetched again
        final JSONObject activities = new JSONObject(call(context, request("/sync/activities", token).build()));
        final String all = Tracking.text(activities, "all");
        final String key = Tracking.SIMKL + ".activity";
        if (all != null && all.equals(Tracking.prefs(context).getString(key, null))) {
            return null;
        }
        final HttpUrl url = url("/sync/all-items")
                .addQueryParameter("extended", "full_anime_seasons")
                .addQueryParameter("episode_watched_at", "yes")
                .addQueryParameter("episode_tvdb_id", "yes")
                .addQueryParameter("include_all_episodes", "yes").build();
        final JSONObject items = new JSONObject(call(context, request(url, token).build()));
        final Set<String> keys = watchedKeys(items);
        // the snapshot only once everything is in, as Simkl asks
        Tracking.prefs(context).edit().putString(Tracking.SIMKL + ".listed", listedFilms(items).toString())
                .putString(key, all).apply();
        return keys;
    }

    // films on a list but not watched: "movie:603" -> "plantowatch" (or "dropped"); shows with no
    // episode seen: "tv:1396" -> "hold@11121". A TMDB id two anime entries share is left out
    static JSONObject listedFilms(final JSONObject items) throws Exception {
        final JSONObject listed = new JSONObject();
        final Set<String> seen = new HashSet<>();
        final Set<String> shared = new HashSet<>();
        for (final String type : new String[]{"shows", "anime"}) {
            final JSONArray entries = items.optJSONArray(type);
            for (int i = 0; entries != null && i < entries.length(); i++) {
                final JSONObject entry = entries.optJSONObject(i);
                final String tmdb = entry == null ? null : Tracking.tmdbOf(entry.optJSONObject("show"));
                if (tmdb != null && !seen.add(tmdb)) {
                    shared.add(tmdb);
                }
            }
        }
        for (final String type : new String[]{"shows", "anime"}) {
            final JSONArray entries = items.optJSONArray(type);
            for (int i = 0; entries != null && i < entries.length(); i++) {
                final JSONObject entry = entries.optJSONObject(i);
                if (entry == null || ("anime".equals(type) && "movie".equals(Tracking.text(entry, "anime_type")))) {
                    continue;
                }
                final JSONObject show = entry.optJSONObject("show");
                final String tmdb = Tracking.tmdbOf(show);
                final String simkl = Tracking.text(show == null ? null : show.optJSONObject("ids"), "simkl");
                final String status = Tracking.text(entry, "status");
                if (tmdb == null || simkl == null || status == null) {
                    continue;
                }
                if (!shared.contains(tmdb) && !Tracking.isTime(Tracking.text(entry, "last_watched_at"))) {
                    listed.put("tv:" + tmdb, status + "@" + simkl);
                }
            }
        }
        for (final String type : new String[]{"movies", "anime"}) {
            final JSONArray entries = items.optJSONArray(type);
            for (int i = 0; entries != null && i < entries.length(); i++) {
                final JSONObject entry = entries.optJSONObject(i);
                if (entry == null || ("anime".equals(type) && !"movie".equals(Tracking.text(entry, "anime_type")))) {
                    continue;
                }
                final String status = Tracking.text(entry, "status");
                final JSONObject media = entry.optJSONObject("movie") != null
                        ? entry.optJSONObject("movie") : entry.optJSONObject("show");
                final String tmdb = Tracking.tmdbOf(media);
                // Simkl's older apps see notinteresting where newer ones see dropped
                if (tmdb != null && ("plantowatch".equals(status) || "dropped".equals(status)
                        || "notinteresting".equals(status))
                        && !Tracking.isTime(Tracking.text(entry, "last_watched_at"))) {
                    listed.put("movie:" + tmdb, "plantowatch".equals(status) ? status : "dropped");
                }
            }
        }
        return listed;
    }

    // as Nuvio reads it: a film with a watched time or completed, an episode with a watched time, a
    // completed show whole ("tv:1396"); plan to watch and episodes not seen yet are only listed
    static Set<String> watchedKeys(final JSONObject items) {
        final Set<String> keys = new HashSet<>();
        for (final String type : new String[]{"movies", "shows", "anime"}) {
            final JSONArray entries = items.optJSONArray(type);
            for (int i = 0; entries != null && i < entries.length(); i++) {
                final JSONObject entry = entries.optJSONObject(i);
                if (entry == null) {
                    continue;
                }
                final boolean completed = "completed".equals(Tracking.text(entry, "status"));
                // an anime film is listed with the anime, under "show"
                final boolean film = "movies".equals(type)
                        || ("anime".equals(type) && "movie".equals(Tracking.text(entry, "anime_type")));
                final JSONObject media = entry.optJSONObject("movie") != null
                        ? entry.optJSONObject("movie") : entry.optJSONObject("show");
                final String tmdb = Tracking.tmdbOf(media);
                if (tmdb == null) {
                    continue;
                }
                if (film) {
                    if (completed || Tracking.isTime(Tracking.text(entry, "last_watched_at"))) {
                        keys.add("movie:" + tmdb);
                    }
                    continue;
                }
                if (completed) {
                    keys.add("tv:" + tmdb);
                }
                final JSONArray seasons = entry.optJSONArray("seasons");
                for (int s = 0; seasons != null && s < seasons.length(); s++) {
                    final JSONObject season = seasons.optJSONObject(s);
                    final JSONArray episodes = season == null ? null : season.optJSONArray("episodes");
                    for (int e = 0; episodes != null && e < episodes.length(); e++) {
                        final JSONObject episode = episodes.optJSONObject(e);
                        if (episode == null || !Tracking.isTime(Tracking.text(episode, "watched_at"))) {
                            continue;
                        }
                        // anime counts its own way; the TVDB numbers are the ones TMDB uses too
                        final JSONObject tvdb = episode.optJSONObject("tvdb");
                        final String seasonNumber = Tracking.text(tvdb, "season") != null
                                ? Tracking.text(tvdb, "season") : Tracking.text(season, "number");
                        final String episodeNumber = Tracking.text(tvdb, "episode") != null
                                ? Tracking.text(tvdb, "episode") : Tracking.text(episode, "number");
                        if (seasonNumber != null && episodeNumber != null) {
                            keys.add("tv:" + tmdb + ":" + seasonNumber + ":" + episodeNumber);
                        }
                    }
                }
            }
        }
        return keys;
    }
}

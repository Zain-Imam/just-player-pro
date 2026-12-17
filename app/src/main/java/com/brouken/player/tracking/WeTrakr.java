package com.brouken.player.tracking;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import com.brouken.player.BuildConfig;
import com.brouken.player.Watched;
import com.brouken.player.online.Http;
import com.brouken.player.online.Identity;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

final class WeTrakr implements Tracking.Service {
    static final WeTrakr INSTANCE = new WeTrakr();
    private static final String API = "https://api.wetrakr.com";
    private static final String PREFIX = Tracking.WETRAKR + ".";

    @Override public String name() { return Tracking.WETRAKR; }

    @Override public boolean available() { return !BuildConfig.WETRAKR_CLIENT_ID.isEmpty(); }

    @Override public boolean connected(final Context context) {
        return available() && Tracking.prefs(context).getString(PREFIX + "token", null) != null;
    }

    private static Request.Builder request(final String path) {
        return new Request.Builder().url(API + path)
                .header("User-Agent", Tracking.USER_AGENT)
                .header("wetrakr-api-key", BuildConfig.WETRAKR_CLIENT_ID)
                .header("wetrakr-api-version", "1");
    }

    static JSONObject deviceCode() throws Exception {
        return new JSONObject(Tracking.send(request("/oauth/device/code")
                .post(Tracking.json(new JSONObject().put("client_id", BuildConfig.WETRAKR_CLIENT_ID)))
                .build()));
    }

    static boolean deviceDone(final Context context, final String code) throws Exception {
        final Request poll = request("/oauth/device/token").post(Tracking.json(new JSONObject()
                .put("code", code).put("client_id", BuildConfig.WETRAKR_CLIENT_ID))).build();
        try (Response response = Http.client().newCall(poll).execute()) {
            final ResponseBody body = response.body();
            final JSONObject answer = new JSONObject(body == null ? "{}" : body.string());
            if (!response.isSuccessful()) {
                if ("authorization_pending".equals(answer.optString("error"))) return false;
                throw new Tracking.HttpError(response.code(), answer.optString("error"));
            }
            saveTokens(context, answer);
        }
        loadUser(context);
        return true;
    }

    private static synchronized void saveTokens(final Context context, final JSONObject answer) throws Exception {
        Tracking.prefs(context).edit().putString(PREFIX + "token", answer.getString("access_token"))
                .putString(PREFIX + "refresh", answer.getString("refresh_token"))
                .putLong(PREFIX + "expires", System.currentTimeMillis()
                        + 1000L * answer.optLong("expires_in", 604_800L)).apply();
    }

    static void loadUser(final Context context) {
        final SharedPreferences preferences = Tracking.prefs(context);
        if (!INSTANCE.connected(context) || !preferences.getString(PREFIX + "user", "").isEmpty()) return;
        try (Response response = call(context, request("/account/settings").build())) {
            if (!response.isSuccessful() || response.body() == null) return;
            final String username = Tracking.text(new JSONObject(response.body().string())
                    .optJSONObject("info"), "username");
            synchronized (WeTrakr.class) {
                final String token = preferences.getString(PREFIX + "token", null);
                if (username != null && token != null
                        && ("Bearer " + token).equals(response.request().header("Authorization"))) {
                    preferences.edit().putString(PREFIX + "user", username).apply();
                }
            }
        } catch (Exception ignored) {
            // An unavailable profile does not interrupt the signed-in session.
        }
    }

    @Nullable
    private static synchronized String renew(final Context context, final String used) throws Exception {
        final SharedPreferences preferences = Tracking.prefs(context);
        final String current = preferences.getString(PREFIX + "token", null);
        if (current == null || !current.equals(used)) return current;
        final String refresh = preferences.getString(PREFIX + "refresh", "");
        try {
            final JSONObject answer = new JSONObject(Tracking.send(request("/oauth/token/refresh")
                    .post(Tracking.json(new JSONObject().put("refresh_token", refresh))).build()));
            saveTokens(context, answer);
            return preferences.getString(PREFIX + "token", null);
        } catch (Tracking.HttpError refused) {
            if (refused.code == 401 && refused.body.contains("INVALID_REFRESH_TOKEN")) {
                Tracking.forget(context, INSTANCE);
            }
            throw refused;
        }
    }

    private static Response call(final Context context, final Request request) throws Exception {
        final SharedPreferences preferences = Tracking.prefs(context);
        String token = preferences.getString(PREFIX + "token", null);
        if (token != null && System.currentTimeMillis() >= preferences.getLong(PREFIX + "expires", 0L)) {
            token = renew(context, token);
        }
        if (token == null) throw new IOException("WeTrakr sign-in required");
        final Response response = Http.client().newCall(authorize(request, token)).execute();
        if (response.code() != 401) return response;
        response.close();
        token = renew(context, token);
        if (token == null) throw new IOException("WeTrakr sign-in required");
        return Http.client().newCall(authorize(request, token)).execute();
    }

    private static Request authorize(final Request request, final String token) {
        return request.newBuilder().header("Authorization", "Bearer " + token).build();
    }

    static synchronized void signOut(final Context context) {
        final SharedPreferences preferences = Tracking.prefs(context);
        final String access = preferences.getString(PREFIX + "token", null);
        final String refresh = preferences.getString(PREFIX + "refresh", null);
        Tracking.forget(context, INSTANCE);
        if (access == null || refresh == null) return;
        new Thread(() -> {
            try {
                Tracking.send(authorize(request("/oauth/logout")
                        .post(Tracking.json(new JSONObject().put("refresh_token", refresh))).build(), access));
            } catch (Exception unavailable) {
            }
        }, "wetrakr-sign-out").start();
    }

    @Override
    public void scrobble(final Context context, final String action, final Identity identity,
                         final float percent) throws Exception {
        final String key = Watched.filmKey(identity);
        if (key == null) return;
        final JSONObject body = new JSONObject().put("progress", percent)
                .put("app_version", BuildConfig.VERSION_NAME);
        if (identity.isSeries) {
            body.put("show", Tracking.media(identity));
            body.put("episode", new JSONObject().put("season", identity.season).put("number", identity.episode));
        } else {
            body.put("movie", Tracking.media(identity));
        }
        final int threshold = Tracking.watchedPercent(context);
        final JSONObject answer = write(context, "/scrobble/" + action + "?min_progress=" + threshold, body);
        if (Tracking.STOP.equals(action) && "scrobble".equals(answer.optString("action"))) {
            Tracking.showAtOnce(context, key, true);
        }
    }

    @Override
    public void history(final Context context, final List<String> keys, final boolean add) throws Exception {
        for (int start = 0; start < keys.size(); start += 50) {
            final JSONObject body = Tracking.historyBody(keys.subList(start, Math.min(start + 50, keys.size())), false);
            for (final String kind : new String[]{"movies", "shows"}) {
                final JSONArray items = body.optJSONArray(kind);
                for (int i = 0; items != null && i < items.length(); i++) {
                    items.getJSONObject(i).put("status", "watched");
                }
            }
            if (add) body.put("allow_rewatch", false);
            write(context, add ? "/sync/tracking" : "/sync/tracking/remove/all", body);
        }
    }

    private static JSONObject write(final Context context, final String path, final JSONObject body) throws Exception {
        try (Response response = call(context, request(path).post(Tracking.json(body)).build())) {
            final ResponseBody content = response.body();
            final String text = content == null ? "" : content.string();
            if (!response.isSuccessful()) throw new Tracking.HttpError(response.code(), text);
            return text.isEmpty() ? new JSONObject() : new JSONObject(text);
        }
    }

    @Override
    public Set<String> watched(final Context context) throws Exception {
        final Set<String> watched = new HashSet<>();
        for (final String target : new String[]{"movies", "episodes"}) {
            readWatched(context, target, watched);
        }
        return watched;
    }

    private static void readWatched(final Context context, final String target,
                                    final Set<String> watched) throws Exception {
        final Set<String> seen = new HashSet<>();
        String cursor = "";
        while (seen.size() < 100 && seen.add(cursor)) {
            final Request.Builder builder = request("/sync/tracking/watched/" + target);
            final HttpUrl.Builder url = builder.build().url().newBuilder().addQueryParameter("compact", "true")
                    .addQueryParameter("limit", "1000");
            if (!cursor.isEmpty()) url.addQueryParameter("after", cursor);
            try (Response response = call(context, builder.url(url.build()).build())) {
                final ResponseBody content = response.body();
                final String text = content == null ? "" : content.string();
                if (!response.isSuccessful()) throw new Tracking.HttpError(response.code(), text);
                final Object data = new JSONTokener(text).nextValue();
                final JSONArray items = data instanceof JSONArray ? (JSONArray) data
                        : data instanceof JSONObject ? ((JSONObject) data).optJSONArray("items") : null;
                if (items == null) throw new IOException("Invalid WeTrakr watched list");
                for (int i = 0; i < items.length(); i++) {
                    final String key = watchedKey(items.getJSONObject(i), target.equals("episodes"));
                    if (key != null) watched.add(key);
                }
                cursor = response.header("X-Pagination-Next");
                if (cursor == null || cursor.isEmpty()) return;
            }
        }
        throw new IOException("WeTrakr watched list did not finish");
    }

    @Nullable
    static String watchedKey(final JSONObject item, final boolean episode) {
        if (!episode) {
            final String tmdb = Tracking.tmdbOf(item);
            return tmdb == null ? null : "movie:" + tmdb;
        }
        final JSONObject showIds = item.optJSONObject("show_ids");
        final String show = showIds == null ? Tracking.tmdbOf(item.optJSONObject("show"))
                : Tracking.text(showIds, "tmdb");
        final int season = item.optInt("season_number", item.optInt("season", -1));
        final int number = item.optInt("number", -1);
        return show == null || season < 0 || number < 0 ? null : "tv:" + show + ":" + season + ":" + number;
    }
}

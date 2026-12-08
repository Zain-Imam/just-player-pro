package com.brouken.player.online;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class Tmdb {

    private static final String BASE = "https://api.themoviedb.org/3";
    public static final String IMAGE_BASE = "https://image.tmdb.org/t/p/w342";

    private Tmdb() {
    }

    public static final class Candidate implements PosterPicker.Item {
        public final int id;
        public final boolean isSeries;
        @NonNull
        public final String title;
        @Nullable
        public final String year;
        @Nullable
        public final String overview;
        @Nullable
        public final String posterPath;

        Candidate(int id, boolean isSeries, @NonNull String title, @Nullable String year,
                  @Nullable String overview, @Nullable String posterPath) {
            this.id = id;
            this.isSeries = isSeries;
            this.title = title;
            this.year = year;
            this.overview = overview;
            this.posterPath = posterPath;
        }

        @NonNull
        public String label() {
            final String kind = isSeries ? "TV" : "Film";
            return year == null ? title + "  ·  " + kind : title + " (" + year + ")  ·  " + kind;
        }

        @Nullable
        @Override
        public String posterPath() {
            return posterPath;
        }

        @Override
        public float aspect() {
            return 2f / 3f;
        }

        @NonNull
        @Override
        public String title() {
            return title;
        }

        @Nullable
        @Override
        public String subtitle() {
            final String kind = isSeries ? "TV" : "Film";
            return year == null ? kind : year + "  ·  " + kind;
        }
    }

    @NonNull
    public static List<Candidate> search(final Context context, final String query) {
        return search(context, query, null);
    }

    // tries looser and looser queries; the first one with results wins
    @NonNull
    public static List<Candidate> searchHard(final Context context,
                                             final String title,
                                             @Nullable final String year) {
        final java.util.LinkedHashSet<String> tried = new java.util.LinkedHashSet<>();
        final String clean = title == null ? "" : title.trim();
        if (clean.isEmpty()) {
            return new ArrayList<>();
        }

        if (year != null) {
            final List<Candidate> withYear = search(context, clean, year);
            if (!withYear.isEmpty()) {
                return withYear;
            }
        }

        tried.add(clean);

        final String[] cuts = {":", " - ", " – "};
        for (final String cut : cuts) {
            final int at = clean.indexOf(cut);
            if (at > 2) {
                tried.add(clean.substring(0, at).trim());
            }
        }

        // without the last word, for a name that kept one too many
        final String[] words = clean.split("[ ]+");
        if (words.length > 2) {
            final StringBuilder shorter = new StringBuilder();
            for (int i = 0; i < words.length - 1; i++) {
                if (shorter.length() > 0) {
                    shorter.append(' ');
                }
                shorter.append(words[i]);
            }
            tried.add(shorter.toString());
        }

        final String bare = clean.replaceAll("[^A-Za-z0-9 ]+", " ")
                .replaceAll("[ ]+", " ").trim();
        if (!bare.isEmpty()) {
            tried.add(bare);
        }

        for (final String attempt : tried) {
            final List<Candidate> found = search(context, attempt, null);
            if (!found.isEmpty()) {
                return found;
            }
        }
        return new ArrayList<>();
    }

    // TMDB matches nothing if the year is in the query; it goes in its own parameter
    @NonNull
    public static List<Candidate> search(final Context context, final String query,
                                         @Nullable final String year) {
        final List<Candidate> results = new ArrayList<>();
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null || query == null || query.trim().isEmpty()) {
            return results;
        }

        final Map<String, String> params = Http.params();
        params.put("api_key", key);
        params.put("query", query.trim());
        params.put("include_adult", "false");
        if (year != null && year.matches("[0-9]{4}")) {
            params.put("year", year);
        }

        final Http.Result response = Http.get(BASE + "/search/multi" + Http.query(params), null);
        final JSONObject json = response.json();
        if (json == null) {
            return results;
        }

        final JSONArray array = json.optJSONArray("results");
        if (array == null) {
            return results;
        }

        for (int i = 0; i < array.length(); i++) {
            final JSONObject row = array.optJSONObject(i);
            if (row == null) {
                continue;
            }
            final String mediaType = row.optString("media_type", "");
            final boolean isSeries = "tv".equals(mediaType);
            if (!isSeries && !"movie".equals(mediaType)) {
                // people show up in multi search too
                continue;
            }

            final String title = isSeries
                    ? row.optString("name", "")
                    : row.optString("title", "");
            if (title.isEmpty()) {
                continue;
            }

            final String date = isSeries
                    ? row.optString("first_air_date", "")
                    : row.optString("release_date", "");

            results.add(new Candidate(
                    row.optInt("id"),
                    isSeries,
                    title,
                    date.length() >= 4 ? date.substring(0, 4) : null,
                    nullIfEmpty(row.optString("overview", "")),
                    nullIfEmpty(row.optString("poster_path", ""))));
        }
        return results;
    }

    // a film's IMDb id; AniList's id map is by IMDb for films
    @Nullable
    public static String movieImdb(final Context context, final int tmdbId) {
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null) {
            return null;
        }
        final Map<String, String> params = Http.params();
        params.put("api_key", key);
        final JSONObject ids = Http.get(BASE + "/movie/" + tmdbId + "/external_ids" + Http.query(params), null).json();
        return ids == null ? null : nullIfEmpty(ids.optString("imdb_id", ""));
    }

    @Nullable
    public static Identity identify(final Context context, final Candidate candidate,
                                    @Nullable final Integer season, @Nullable final Integer episode) {
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null) {
            return null;
        }

        if (!candidate.isSeries) {
            final Map<String, String> params = Http.params();
            params.put("api_key", key);
            params.put("append_to_response", "external_ids");

            final JSONObject movie =
                    Http.get(BASE + "/movie/" + candidate.id + Http.query(params), null).json();
            if (movie == null) {
                return null;
            }
            String imdb = movie.optString("imdb_id", null);
            if (imdb == null || imdb.isEmpty()) {
                final JSONObject external = movie.optJSONObject("external_ids");
                imdb = external == null ? null : nullIfEmpty(external.optString("imdb_id", ""));
            }
            final String date = movie.optString("release_date", "");

            return new Identity(false, candidate.id, nullIfEmpty(imdb), null,
                    movie.optString("title", candidate.title), null, null, null,
                    date.length() >= 4 ? date.substring(0, 4) : candidate.year,
                    nullIfEmpty(movie.optString("overview", "")),
                    nullIfEmpty(movie.optString("poster_path", "")),
                    nullIfEmpty(date),
                    movie.optDouble("vote_average", 0));
        }

        final Map<String, String> showParams = Http.params();
        showParams.put("api_key", key);
        showParams.put("append_to_response", "external_ids");

        final JSONObject show =
                Http.get(BASE + "/tv/" + candidate.id + Http.query(showParams), null).json();
        if (show == null) {
            return null;
        }

        final JSONObject showExternal = show.optJSONObject("external_ids");
        final String parentImdb =
                showExternal == null ? null : nullIfEmpty(showExternal.optString("imdb_id", ""));
        final String firstAir = show.optString("first_air_date", "");
        final String showTitle = show.optString("name", candidate.title);
        final String showYear = firstAir.length() >= 4 ? firstAir.substring(0, 4) : candidate.year;

        if (season == null || episode == null) {
            return new Identity(true, candidate.id, null, parentImdb, showTitle, null,
                    season, null, showYear,
                    nullIfEmpty(show.optString("overview", "")),
                    nullIfEmpty(show.optString("poster_path", "")),
                    nullIfEmpty(firstAir),
                    show.optDouble("vote_average", 0));
        }

        final Map<String, String> epParams = Http.params();
        epParams.put("api_key", key);
        epParams.put("append_to_response", "external_ids");

        final JSONObject ep = Http.get(
                BASE + "/tv/" + candidate.id + "/season/" + season + "/episode/" + episode
                        + Http.query(epParams), null).json();

        String episodeImdb = null;
        String episodeTitle = null;
        String episodeOverview = null;
        String airDate = null;
        double rating = show.optDouble("vote_average", 0);
        double episodeRating = 0;

        if (ep != null) {
            final JSONObject epExternal = ep.optJSONObject("external_ids");
            episodeImdb = epExternal == null ? null : nullIfEmpty(epExternal.optString("imdb_id", ""));
            episodeTitle = nullIfEmpty(ep.optString("name", ""));
            episodeOverview = nullIfEmpty(ep.optString("overview", ""));
            airDate = nullIfEmpty(ep.optString("air_date", ""));
            final double epRating = ep.optDouble("vote_average", 0);
            if (epRating > 0) {
                rating = epRating;
                episodeRating = epRating;
            }
        }

        final Identity identity = new Identity(true, candidate.id, episodeImdb, parentImdb, showTitle, episodeTitle,
                season, episode, showYear,
                episodeOverview != null ? episodeOverview : nullIfEmpty(show.optString("overview", "")),
                // the show poster is used for episodes too
                nullIfEmpty(show.optString("poster_path", "")),
                airDate != null ? airDate : nullIfEmpty(firstAir),
                rating);
        identity.episodeRating = episodeRating;
        return identity;
    }

    public static final class Season implements PosterPicker.Item {
        public final int number;
        @NonNull
        public final String name;
        @Nullable
        public final String posterPath;
        public final int episodeCount;

        Season(int number, @NonNull String name, @Nullable String posterPath, int episodeCount) {
            this.number = number;
            this.name = name;
            this.posterPath = posterPath;
            this.episodeCount = episodeCount;
        }

        @Nullable
        @Override
        public String posterPath() {
            return posterPath;
        }

        @Override
        public float aspect() {
            return 2f / 3f;
        }

        @NonNull
        @Override
        public String title() {
            return name;
        }

        @Nullable
        @Override
        public String subtitle() {
            if (episodeCount <= 0) {
                return null;
            }
            return episodeCount + (episodeCount == 1 ? " episode" : " episodes");
        }
    }

    public static final class Episode implements PosterPicker.Item {
        public final int number;
        @NonNull
        public final String name;
        @Nullable
        public final String stillPath;
        @Nullable
        public final String airDate;

        Episode(int number, @NonNull String name, @Nullable String stillPath,
                @Nullable String airDate) {
            this.number = number;
            this.name = name;
            this.stillPath = stillPath;
            this.airDate = airDate;
        }

        @Nullable
        @Override
        public String posterPath() {
            return stillPath;
        }

        @Override
        public float aspect() {
            // a frame from the episode, not a poster
            return 16f / 9f;
        }

        @NonNull
        @Override
        public String title() {
            final String code = number < 10 ? "E0" + number : "E" + number;
            return code + "  " + name;
        }

        @Nullable
        @Override
        public String subtitle() {
            return airDate;
        }
    }

    @NonNull
    public static List<Season> seasons(final Context context, final int showId) {
        final List<Season> seasons = new ArrayList<>();
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null) {
            return seasons;
        }

        final Map<String, String> params = Http.params();
        params.put("api_key", key);

        final JSONObject show = Http.get(BASE + "/tv/" + showId + Http.query(params), null).json();
        if (show == null) {
            return seasons;
        }

        final JSONArray array = show.optJSONArray("seasons");
        if (array == null) {
            return seasons;
        }

        for (int i = 0; i < array.length(); i++) {
            final JSONObject row = array.optJSONObject(i);
            if (row == null) {
                continue;
            }
            seasons.add(new Season(
                    row.optInt("season_number"),
                    row.optString("name", "Season " + row.optInt("season_number")),
                    nullIfEmpty(row.optString("poster_path", "")),
                    row.optInt("episode_count", 0)));
        }
        return seasons;
    }

    @NonNull
    public static List<Episode> episodes(final Context context, final int showId,
                                         final int seasonNumber) {
        final List<Episode> episodes = new ArrayList<>();
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null) {
            return episodes;
        }

        final Map<String, String> params = Http.params();
        params.put("api_key", key);

        final JSONObject season = Http.get(
                BASE + "/tv/" + showId + "/season/" + seasonNumber + Http.query(params), null).json();
        if (season == null) {
            return episodes;
        }

        final JSONArray array = season.optJSONArray("episodes");
        if (array == null) {
            return episodes;
        }

        for (int i = 0; i < array.length(); i++) {
            final JSONObject row = array.optJSONObject(i);
            if (row == null) {
                continue;
            }
            episodes.add(new Episode(
                    row.optInt("episode_number"),
                    row.optString("name", ""),
                    nullIfEmpty(row.optString("still_path", "")),
                    nullIfEmpty(row.optString("air_date", ""))));
        }
        return episodes;
    }

    public static final class Extras {
        public int runtimeMinutes;
        @Nullable
        public String genres;
        @Nullable
        public String backdropPath;
        @NonNull
        public final List<CastMember> cast = new ArrayList<>();
    }

    public static final class CastMember {
        @NonNull
        public final String name;
        @Nullable
        public final String character;
        @Nullable
        public final String profilePath;

        CastMember(@NonNull String name, @Nullable String character, @Nullable String profilePath) {
            this.name = name;
            this.character = character;
            this.profilePath = profilePath;
        }
    }

    public static final String PROFILE_BASE = "https://image.tmdb.org/t/p/w185";
    private static final int CAST_MAX = 15;

    public static final String BACKDROP_BASE = "https://image.tmdb.org/t/p/w780";

    // null offline or without a key
    @Nullable
    public static Extras extras(final Context context, final boolean isSeries, final int tmdbId) {
        final String key = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (key == null || tmdbId <= 0) {
            return null;
        }
        final Map<String, String> params = Http.params();
        params.put("api_key", key);
        // a show's whole cast, not one episode's
        params.put("append_to_response", isSeries ? "aggregate_credits" : "credits");
        final JSONObject item = Http.get(BASE + (isSeries ? "/tv/" : "/movie/") + tmdbId
                + Http.query(params), null).json();
        if (item == null) {
            return null;
        }
        final Extras extras = new Extras();
        extras.runtimeMinutes = item.optInt("runtime", 0);
        if (extras.runtimeMinutes <= 0) {
            final JSONArray times = item.optJSONArray("episode_run_time");
            if (times != null && times.length() > 0) {
                extras.runtimeMinutes = times.optInt(0, 0);
            }
        }
        final JSONArray genres = item.optJSONArray("genres");
        if (genres != null) {
            final StringBuilder names = new StringBuilder();
            for (int i = 0; i < genres.length() && i < 3; i++) {
                final JSONObject genre = genres.optJSONObject(i);
                final String name = genre == null ? null : nullIfEmpty(genre.optString("name", ""));
                if (name != null) {
                    names.append(names.length() > 0 ? " · " : "").append(name);
                }
            }
            extras.genres = names.length() > 0 ? names.toString() : null;
        }
        extras.backdropPath = nullIfEmpty(item.optString("backdrop_path", ""));
        readCast(item.optJSONObject(isSeries ? "aggregate_credits" : "credits"), extras.cast);
        return extras;
    }

    static void readCast(@Nullable final JSONObject credits, final List<CastMember> into) {
        final JSONArray cast = credits == null ? null : credits.optJSONArray("cast");
        if (cast == null) {
            return;
        }
        for (int i = 0; i < cast.length() && into.size() < CAST_MAX; i++) {
            final JSONObject person = cast.optJSONObject(i);
            final String name = person == null ? null : nullIfEmpty(person.optString("name", ""));
            if (name == null) {
                continue;
            }
            String character = nullIfEmpty(person.optString("character", ""));
            final JSONArray roles = person.optJSONArray("roles");
            if (character == null && roles != null && roles.length() > 0) {
                final JSONObject role = roles.optJSONObject(0);
                character = role == null ? null : nullIfEmpty(role.optString("character", ""));
            }
            into.add(new CastMember(name, character,
                    nullIfEmpty(person.optString("profile_path", ""))));
        }
    }

    @Nullable
    static String nullIfEmpty(@Nullable final String value) {
        return value == null || value.isEmpty() || "null".equals(value) ? null : value;
    }
}

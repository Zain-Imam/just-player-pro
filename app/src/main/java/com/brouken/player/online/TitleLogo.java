package com.brouken.player.online;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

public final class TitleLogo {

    private static final String LOGO_BASE = "https://image.tmdb.org/t/p/w500";
    private static final ExecutorService WORKER = com.brouken.player.Background.pool("title-logo", 1);
    // "tv:1399" -> the logo's path, or "" when TMDB has none
    private static final Map<String, String> PATHS = new ConcurrentHashMap<>();

    private TitleLogo() {
    }

    // shown once loaded; a film TMDB has no logo for leaves the view hidden
    public static void show(final ImageView view, @Nullable final Identity identity, final Runnable changed) {
        final String key = identity == null || identity.tmdbId <= 0 ? null
                : (identity.isSeries ? "tv:" : "movie:") + identity.tmdbId;
        view.setTag(key);
        if (key == null) {
            hide(view, changed);
            return;
        }
        final Context context = view.getContext().getApplicationContext();
        WORKER.execute(com.brouken.player.Background.safely(() -> {
            final Bitmap logo = load(context, identity);
            new Handler(Looper.getMainLooper()).post(() -> {
                if (!key.equals(view.getTag())) {
                    return;
                }
                if (logo == null) {
                    hide(view, changed);
                    return;
                }
                // dark lettering would vanish on the dark bar, so it is drawn white
                if (isDark(logo)) {
                    view.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
                } else {
                    view.clearColorFilter();
                }
                view.setImageBitmap(logo);
                view.setVisibility(View.VISIBLE);
                changed.run();
            });
        }));
    }

    public static void hide(final ImageView view, final Runnable changed) {
        view.setTag(null);
        if (view.getVisibility() != View.GONE) {
            view.setVisibility(View.GONE);
            view.setImageDrawable(null);
            changed.run();
        }
    }

    @Nullable
    private static Bitmap load(final Context context, final Identity identity) {
        final String key = (identity.isSeries ? "tv:" : "movie:") + identity.tmdbId;
        String path = PATHS.get(key);
        if (path == null) {
            path = find(context, identity);
            if (path == null) {
                // offline or no key: asked again next time
                return null;
            }
            PATHS.put(key, path);
        }
        if (path.isEmpty()) {
            return null;
        }
        final byte[] bytes = Posters.fetch(LOGO_BASE + path);
        if (bytes == null) {
            return null;
        }
        // kept with its transparency, unlike a poster
        final BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    // null when TMDB could not be asked; "" when it has no logo
    @Nullable
    private static String find(final Context context, final Identity identity) {
        final String apiKey = ApiKeys.get(context, ApiKeys.PREF_TMDB);
        if (apiKey == null) {
            return null;
        }
        final String language = Locale.getDefault().getLanguage();
        final Map<String, String> params = Http.params();
        params.put("api_key", apiKey);
        params.put("include_image_language", language + ",en,null");
        final JSONObject images = Http.get("https://api.themoviedb.org/3"
                + (identity.isSeries ? "/tv/" : "/movie/") + identity.tmdbId + "/images"
                + Http.query(params), null).json();
        if (images == null) {
            return null;
        }
        final String best = pick(images.optJSONArray("logos"), language);
        return best == null ? "" : best;
    }

    // the app's language first, then English, then one with no words; PNG only, as Android
    // can't draw TMDB's SVG logos; the best voted of each
    @VisibleForTesting
    @Nullable
    static String pick(@Nullable final JSONArray logos, final String language) {
        if (logos == null) {
            return null;
        }
        for (final String wanted : new String[]{language, "en", null}) {
            String best = null;
            double votes = -1;
            for (int i = 0; i < logos.length(); i++) {
                final JSONObject logo = logos.optJSONObject(i);
                if (logo == null) {
                    continue;
                }
                final String path = logo.optString("file_path", "");
                final String lang = logo.isNull("iso_639_1") ? null : logo.optString("iso_639_1", null);
                final boolean match = wanted == null ? lang == null : wanted.equals(lang);
                if (match && path.toLowerCase(Locale.ROOT).endsWith(".png")
                        && logo.optDouble("vote_average", 0) > votes) {
                    best = path;
                    votes = logo.optDouble("vote_average", 0);
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private static boolean isDark(final Bitmap logo) {
        final Bitmap small = Bitmap.createScaledBitmap(logo, 48, Math.max(1, 48 * logo.getHeight() / Math.max(1, logo.getWidth())), true);
        double light = 0;
        int counted = 0;
        for (int y = 0; y < small.getHeight(); y++) {
            for (int x = 0; x < small.getWidth(); x++) {
                final int pixel = small.getPixel(x, y);
                if (Color.alpha(pixel) < 128) {
                    continue;
                }
                light += 0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel);
                counted++;
            }
        }
        return counted > 0 && light / counted < 90;
    }
}

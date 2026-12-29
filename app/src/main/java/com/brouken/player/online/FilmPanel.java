package com.brouken.player.online;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.brouken.player.R;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class FilmPanel {

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    private FilmPanel() {
    }

    // onClose runs on Close or Back, not on Play next, so the panel can go back where it came from
    public static AlertDialog show(final Activity activity, final Identity identity,
                                   @Nullable final String upNext, @Nullable final Runnable playNext,
                                   @Nullable final Runnable onClose) {
        final float density = activity.getResources().getDisplayMetrics().density;
        final int pad = Math.round(20 * density);

        final LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        // a short synopsis sits in the middle of the panel; a long one fills it and scrolls
        column.setGravity(Gravity.CENTER_VERTICAL);
        column.setPadding(pad, Math.round(8 * density), pad, pad);

        final LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        final ImageView poster = new ImageView(activity);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        final LinearLayout.LayoutParams posterSize =
                new LinearLayout.LayoutParams(Math.round(92 * density), Math.round(138 * density));
        posterSize.setMarginEnd(Math.round(14 * density));
        top.addView(poster, posterSize);
        Posters.load(poster, Posters.url(identity.posterPath), R.drawable.online_poster_placeholder);

        final LinearLayout facts = new LinearLayout(activity);
        facts.setOrientation(LinearLayout.VERTICAL);
        top.addView(facts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        facts.addView(text(activity, identity.heading(), 19, true));
        final TextView meta = text(activity, metaLine(identity, null), 14, false);
        meta.setAlpha(0.8f);
        meta.setPadding(0, Math.round(4 * density), 0, 0);
        facts.addView(meta);
        final TextView genres = text(activity, "", 14, false);
        genres.setAlpha(0.8f);
        genres.setPadding(0, Math.round(2 * density), 0, 0);
        genres.setVisibility(View.GONE);
        facts.addView(genres);
        column.addView(top);
        // the full width under the poster, so the logos sit on one line
        final TextView scores = text(activity, "", 15, false);
        scores.setLineSpacing(6 * density, 1f);
        scores.setVisibility(View.GONE);
        column.addView(scores);

        if (!TextUtils.isEmpty(identity.overview)) {
            final TextView overview = text(activity, identity.overview, 15, false);
            overview.setPadding(0, Math.round(14 * density), 0, 0);
            overview.setLineSpacing(0, 1.15f);
            column.addView(overview);
        }

        final TextView next = text(activity, upNext == null ? ""
                : activity.getString(R.string.film_up_next, upNext), 14, true);
        next.setPadding(0, Math.round(14 * density), 0, 0);
        next.setVisibility(upNext == null ? View.GONE : View.VISIBLE);
        column.addView(next);

        final TextView castHeading = text(activity, activity.getString(R.string.film_cast), 14, true);
        castHeading.setPadding(0, Math.round(14 * density), 0, Math.round(6 * density));
        castHeading.setVisibility(View.GONE);
        column.addView(castHeading);
        final TextView cast = text(activity, "", 14, false);
        cast.setAlpha(0.85f);
        cast.setVisibility(View.GONE);
        column.addView(cast);


        final ScrollView scroll = new ScrollView(activity);
        scroll.setFocusable(true);
        scroll.setFillViewport(true);
        scroll.addView(column, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        final AlertDialog.Builder builder = new AlertDialog.Builder(com.brouken.player.AppTheme.panels(activity))
                .setView(scroll)
                .setNegativeButton(R.string.web_close, (dialog, which) -> {
                    if (onClose != null) {
                        onClose.run();
                    }
                });
        if (onClose != null) {
            builder.setOnCancelListener(dialog -> onClose.run());
        }
        if (playNext != null) {
            builder.setPositiveButton(R.string.film_play_next, (dialog, which) -> playNext.run());
        }
        final AlertDialog dialog = builder.create();
        ListPicker.dressPanel(activity, dialog);
        dialog.show();
        ListPicker.sizePanel(activity, dialog);
        fillHeight(scroll);
        final com.brouken.player.PlayerStyle style = com.brouken.player.PlayerStyle.of(activity);
        if (style != null) {
            style.dressDialogText(dialog);
        }
        scroll.requestFocus();

        final android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        if (identity.isSeries && identity.season != null && identity.episode != null) {
            WORKER.execute(() -> {
                final String following = nextEpisode(activity, identity);
                main.post(() -> {
                    if (dialog.isShowing() && following != null) {
                        next.setText(activity.getString(R.string.film_up_next, following));
                        next.setVisibility(View.VISIBLE);
                    }
                });
            });
        }
        WORKER.execute(() -> {
            final Tmdb.Extras extras = Tmdb.extras(activity, identity.isSeries, identity.tmdbId);
            main.post(() -> {
                if (!dialog.isShowing() || extras == null) {
                    return;
                }
                meta.setText(metaLine(identity, extras));
                if (!TextUtils.isEmpty(extras.genres)) {
                    genres.setText(extras.genres);
                    genres.setVisibility(View.VISIBLE);
                }
                final StringBuilder people = new StringBuilder();
                int listed = 0;
                for (final Tmdb.CastMember member : extras.cast) {
                    if (listed++ == 8) {
                        break;
                    }
                    if (people.length() > 0) {
                        people.append('\n');
                    }
                    people.append(member.name);
                    if (!TextUtils.isEmpty(member.character)) {
                        people.append("  ·  ").append(member.character);
                    }
                }
                if (people.length() > 0) {
                    cast.setText(people);
                    castHeading.setVisibility(View.VISIBLE);
                    cast.setVisibility(View.VISIBLE);
                }
            });
        });
        // TMDB's own score at once (an episode's too); MDBList's sites join it when they answer
        showScores(activity, scores, identity, java.util.Collections.emptyMap(), density);
        Ratings.fetch(activity, identity, found -> {
            if (dialog.isShowing()) {
                showScores(activity, scores, identity, found, density);
            }
        });
        return dialog;
    }

    private static void showScores(final Activity activity, final TextView scores, final Identity identity,
                                   final Map<String, Double> found, final float density) {
        final Map<String, Double> shown = Ratings.forTitle(activity, identity, found);
        if (shown.isEmpty()) {
            return;
        }
        final StringBuilder spoken = new StringBuilder();
        scores.setText(OverlayCard.iconLine(activity, Ratings.cardScores(shown, found),
                scores.getTextSize(), spoken));
        scores.setContentDescription(spoken);
        scores.setPadding(0, Math.round(14 * density), 0, 0);
        scores.setVisibility(View.VISIBLE);
    }

    // the dialog wraps its content; stretch each box above the text to the panel's height,
    // so a short synopsis can sit in the middle and Close stays at the bottom
    private static void fillHeight(final View inner) {
        View child = inner;
        while (child.getParent() instanceof ViewGroup) {
            final ViewGroup parent = (ViewGroup) child.getParent();
            final ViewGroup.LayoutParams params = child.getLayoutParams();
            if (params instanceof LinearLayout.LayoutParams && parent instanceof LinearLayout
                    && ((LinearLayout) parent).getOrientation() == LinearLayout.VERTICAL) {
                params.height = 0;
                ((LinearLayout.LayoutParams) params).weight = 1;
            } else if (params != null) {
                params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            }
            child.setLayoutParams(params);
            if (parent.getId() == android.R.id.content) {
                return;
            }
            child = parent;
        }
    }

    // "S01E06 · Name": the next in this season, else the first of the next
    @Nullable
    private static String nextEpisode(final Activity activity, final Identity identity) {
        final int season = identity.season;
        final int episode = identity.episode;
        for (final Tmdb.Episode candidate : Tmdb.episodes(activity, identity.tmdbId, season)) {
            if (candidate.number == episode + 1) {
                return episodeLine(season, candidate);
            }
        }
        for (final Tmdb.Episode candidate : Tmdb.episodes(activity, identity.tmdbId, season + 1)) {
            if (candidate.number == 1) {
                return episodeLine(season + 1, candidate);
            }
        }
        return null;
    }

    private static String episodeLine(final int season, final Tmdb.Episode episode) {
        final String code = String.format(Locale.ROOT, "S%02dE%02d", season, episode.number);
        return TextUtils.isEmpty(episode.name) ? code : code + "  ·  " + episode.name;
    }

    private static String metaLine(final Identity identity, @Nullable final Tmdb.Extras extras) {
        final StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(identity.airDate)) {
            sb.append(identity.airDate);
        }
        if (extras != null && extras.runtimeMinutes > 0) {
            append(sb, extras.runtimeMinutes >= 60
                    ? String.format(Locale.ROOT, "%dh %02dm", extras.runtimeMinutes / 60, extras.runtimeMinutes % 60)
                    : extras.runtimeMinutes + "m");
        }
        return sb.toString();
    }

    private static void append(final StringBuilder sb, final String part) {
        if (sb.length() > 0) {
            sb.append("  ·  ");
        }
        sb.append(part);
    }

    private static TextView text(final Activity activity, final CharSequence value, final int sp,
                                 final boolean bold) {
        final TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setGravity(Gravity.START);
        if (bold) {
            view.setTypeface(view.getTypeface(), android.graphics.Typeface.BOLD);
        }
        return view;
    }
}

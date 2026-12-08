package com.brouken.player.online;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.brouken.player.R;

import java.util.Locale;

public final class OverlayCard {

    private final Activity activity;
    private final ViewGroup attachTo;
    private final View bounds;
    private final Picture picture;

    // where the video sits in the followed view; mpv letterboxes inside its surface
    public interface Picture {
        // in the followed view's coordinates; false if unknown
        boolean rect(android.graphics.Rect out);
    }

    @Nullable
    private View root;
    @Nullable
    private ImageView poster;
    @Nullable
    private TextView heading;
    @Nullable
    private TextView meta;
    @Nullable
    private TextView overview;
    @Nullable
    private TextView ratings;
    @Nullable
    private Identity shownIdentity;

    @androidx.annotation.Nullable
    private Runnable onMore;

    // a tap on the card opens everything about the film
    public void setOnMore(@androidx.annotation.Nullable final Runnable onMore) {
        this.onMore = onMore;
    }

    // the player under the card: a swipe or pinch that starts on the card still reaches it
    @Nullable
    private View gestureTarget;
    private float downX;
    private float downY;
    private boolean passing;
    @Nullable
    private android.view.MotionEvent firstDown;

    public void setGestureTarget(@Nullable final View target) {
        gestureTarget = target;
    }

    // a tap opens the film; anything that moves is the player's, as it was before the card took taps
    private boolean onCardTouch(final View card, final android.view.MotionEvent event) {
        final int action = event.getActionMasked();
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            downX = event.getRawX();
            downY = event.getRawY();
            passing = false;
            if (firstDown != null) {
                firstDown.recycle();
            }
            firstDown = android.view.MotionEvent.obtain(event);
            return true;
        }
        if (!passing) {
            final int slop = android.view.ViewConfiguration.get(card.getContext()).getScaledTouchSlop();
            final boolean moved = Math.abs(event.getRawX() - downX) > slop
                    || Math.abs(event.getRawY() - downY) > slop
                    || action == android.view.MotionEvent.ACTION_POINTER_DOWN;
            if (action == android.view.MotionEvent.ACTION_UP && !moved) {
                if (onMore != null) {
                    onMore.run();
                }
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_CANCEL || !moved || gestureTarget == null) {
                return true;
            }
            passing = true;
            if (firstDown != null) {
                pass(card, firstDown);
            }
        }
        pass(card, event);
        return true;
    }

    private void pass(final View card, final android.view.MotionEvent event) {
        if (gestureTarget == null) {
            return;
        }
        final int[] from = new int[2];
        final int[] to = new int[2];
        card.getLocationOnScreen(from);
        gestureTarget.getLocationOnScreen(to);
        final android.view.MotionEvent copy = android.view.MotionEvent.obtain(event);
        copy.offsetLocation(from[0] - to[0], from[1] - to[1]);
        gestureTarget.dispatchTouchEvent(copy);
        copy.recycle();
    }

    public OverlayCard(final Activity activity, final ViewGroup attachTo, final View bounds,
                       final Picture picture) {
        this.activity = activity;
        this.attachTo = attachTo;
        this.bounds = bounds;
        this.picture = picture;
    }

    private void inflateIfNeeded() {
        if (root != null) {
            // the opacity setting may have changed
            applyBackground(root.findViewById(R.id.online_overlay));
            return;
        }
        root = activity.getLayoutInflater().inflate(R.layout.online_overlay, attachTo, false);

        applyBackground(root.findViewById(R.id.online_overlay));

        final com.brouken.player.PlayerStyle style = com.brouken.player.PlayerStyle.of(activity);
        if (style != null) {
            style.dressCard(root);
        }

        poster = root.findViewById(R.id.overlay_poster);
        heading = root.findViewById(R.id.overlay_heading);
        meta = root.findViewById(R.id.overlay_meta);
        overview = root.findViewById(R.id.overlay_overview);
        ratings = root.findViewById(R.id.overlay_ratings);
        root.findViewById(R.id.online_overlay).setOnTouchListener(this::onCardTouch);

        // margins are left/top, so keep LTR on right-to-left devices
        root.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        attachTo.addView(root);

        // rotation, aspect changes and resizes all relayout the followed view
        bounds.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> syncToVideo());
        // zoom and moving the picture change no layout; caught before the next frame is drawn
        bounds.getViewTreeObserver().addOnPreDrawListener(() -> {
            if (isShowing()) {
                syncToVideo();
            }
            return true;
        });
    }

    // opacity goes on the shape colour; setAlpha would scale the drawable alpha
    private static final int CARD_RED = 0x14;
    private static final int CARD_GREEN = 0x14;
    private static final int CARD_BLUE = 0x14;

    public static int backgroundPercent(final android.content.Context context) {
        final int saved = androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(context)
                .getInt("overlayBackgroundOpacity", 50);
        return Math.max(0, Math.min(100, saved));
    }

    private void applyBackground(@Nullable final View card) {
        if (card == null) {
            return;
        }
        final com.brouken.player.PlayerStyle style = com.brouken.player.PlayerStyle.of(activity);
        if (style != null) {
            card.setBackground(style.infoCardBackground(backgroundPercent(activity)));
            return;
        }
        final android.graphics.drawable.Drawable background =
                androidx.core.content.ContextCompat.getDrawable(
                        activity, R.drawable.online_overlay_card);
        if (!(background instanceof android.graphics.drawable.GradientDrawable)) {
            return;
        }
        final android.graphics.drawable.GradientDrawable shape =
                (android.graphics.drawable.GradientDrawable) background.mutate();
        final int percent = backgroundPercent(activity);
        final int fill = Math.round(percent * 255f / 100f);
        shape.setColor(android.graphics.Color.argb(fill, CARD_RED, CARD_GREEN, CARD_BLUE));
        final int stroke = Math.round(percent * 0x33 / 100f);
        final int width = Math.round(activity.getResources().getDisplayMetrics().density);
        shape.setStroke(width, android.graphics.Color.argb(stroke, 255, 255, 255));
        card.setBackground(shape);
    }

    private void syncToVideo() {
        if (root == null || bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
            return;
        }
        final ViewGroup.LayoutParams params = root.getLayoutParams();
        if (!(params instanceof ViewGroup.MarginLayoutParams)) {
            return;
        }
        final ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) params;

        final int[] videoAt = new int[2];
        final int[] parentAt = new int[2];
        bounds.getLocationInWindow(videoAt);
        attachTo.getLocationInWindow(parentAt);

        final android.graphics.Rect inside = new android.graphics.Rect();
        if (picture == null || !picture.rect(inside)) {
            inside.set(0, 0, bounds.getWidth(), bounds.getHeight());
        }

        // a zoomed picture (Media3 scales the surface view): its corner is already moved, its size is not
        final float sx = bounds.getScaleX();
        final float sy = bounds.getScaleY();
        inside.set(Math.round(inside.left * sx), Math.round(inside.top * sy),
                Math.round(inside.right * sx), Math.round(inside.bottom * sy));
        final int rawLeft = videoAt[0] - parentAt[0] + inside.left;
        final int rawTop = videoAt[1] - parentAt[1] + inside.top;

        final int left = Math.max(panelOnLeft ? panelInset : 0, rawLeft);
        final int top = Math.max(0, rawTop);
        final int right = Math.min(attachTo.getWidth() - (panelOnLeft ? 0 : panelInset),
                rawLeft + inside.width());
        final int bottom = Math.min(attachTo.getHeight(), rawTop + inside.height());

        final int width = right - left;
        final int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }

        if (margins.width == width && margins.height == height
                && margins.leftMargin == left && margins.topMargin == top) {
            return;
        }

        margins.width = width;
        margins.height = height;
        margins.setMargins(left, top, 0, 0);
        root.setLayoutParams(margins);
    }

    private int panelInset;
    private boolean panelOnLeft;

    // keeps the card beside a side panel instead of running under it
    public void setPanelInset(final int px, final boolean onLeft) {
        panelInset = Math.max(0, px);
        panelOnLeft = onLeft;
        if (isShowing()) {
            syncToVideo();
        }
    }

    public void show(final Identity identity) {
        inflateIfNeeded();
        if (root == null) {
            return;
        }

        heading.setText(identity.heading());

        final String synopsis = identity.overview;
        overview.setText(synopsis == null ? "" : synopsis);
        overview.setVisibility(synopsis == null || synopsis.isEmpty() ? View.GONE : View.VISIBLE);

        shownIdentity = identity;
        showRatings(identity, null);

        Posters.load(poster, Posters.url(identity.posterPath), R.drawable.online_poster_placeholder);

        syncToVideo();
        root.setVisibility(View.VISIBLE);
        if (Ratings.onCard(activity)) {
            // from memory at once, else whenever MDBList answers; the card never waits
            Ratings.fetch(activity, identity, found -> {
                if (isShowing() && shownIdentity != null && shownIdentity.tmdbId == identity.tmdbId
                        && shownIdentity.isSeries == identity.isSeries) {
                    showRatings(identity, found);
                }
            });
        }
        // the view may still be mid-layout on the first pause after opening
        root.post(this::syncToVideo);
    }

    // scaling modes can change the picture without resizing the view
    public void refresh() {
        if (root == null || root.getVisibility() != View.VISIBLE) {
            return;
        }
        syncToVideo();
        root.post(this::syncToVideo);
    }

    public void hide() {
        if (root != null) {
            root.setVisibility(View.GONE);
        }
    }

    @Nullable
    public View box() {
        return isShowing() ? (root == null ? null : root.findViewById(R.id.online_overlay)) : null;
    }

    public boolean isShowing() {
        return root != null && root.getVisibility() == View.VISIBLE;
    }

    // the meta line's star goes when the scores show TMDB's own number
    private void showRatings(final Identity identity, @Nullable final java.util.Map<String, Double> found) {
        final java.util.Map<String, Double> shown = Ratings.onCard(activity)
                ? Ratings.forTitle(activity, identity, found) : java.util.Collections.emptyMap();
        final boolean line = !shown.isEmpty() && ratings != null;
        if (line) {
            showIcons(Ratings.cardScores(shown, found));
        }
        if (ratings != null) {
            ratings.setVisibility(line ? View.VISIBLE : View.GONE);
        }
        final String metaText = metaLine(identity, !(line && shown.containsKey(Ratings.TMDB)));
        meta.setText(metaText);
        meta.setVisibility(metaText.isEmpty() ? View.GONE : View.VISIBLE);
        // the card is only as tall as the picture
        overview.setMaxLines(line ? 3 : 4);
    }

    private void showIcons(final java.util.List<Ratings.CardScore> scores) {
        final StringBuilder spoken = new StringBuilder();
        ratings.setText(iconLine(activity, scores, ratings.getTextSize(), spoken));
        ratings.setContentDescription(spoken);
    }

    // each site's own logo and its score, as the card shows them; Film details uses it too
    static CharSequence iconLine(final android.content.Context context,
                                 final java.util.List<Ratings.CardScore> scores,
                                 final float textSize, final StringBuilder spoken) {
        final float density = context.getResources().getDisplayMetrics().density;
        final int height = Math.round(textSize * 1.25f);
        final android.text.SpannableStringBuilder line = new android.text.SpannableStringBuilder();
        for (final Ratings.CardScore score : scores) {
            final android.graphics.drawable.Drawable drawable =
                    androidx.core.content.ContextCompat.getDrawable(context, score.icon);
            if (drawable == null) {
                continue;
            }
            if (line.length() > 0) {
                append(line, " ", new Gap(Math.round(10 * density)));
                spoken.append(", ");
            }
            final int width = drawable.getIntrinsicHeight() > 0
                    ? Math.round(height * drawable.getIntrinsicWidth() / (float) drawable.getIntrinsicHeight())
                    : height;
            drawable.setBounds(0, 0, width, height);
            append(line, "￼", new Icon(drawable));
            // no-break: a wrapped line never parts a logo from its score
            append(line, " ", new Gap(Math.round(4 * density)));
            line.append(score.value.replace(' ', ' '));
            spoken.append(Ratings.spokenName(context, score.site)).append(' ').append(score.value);
        }
        return line;
    }

    private static void append(final android.text.SpannableStringBuilder line, final String text,
                               final Object span) {
        final int start = line.length();
        line.append(text);
        line.setSpan(span, start, line.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private static final class Gap extends android.text.style.ReplacementSpan {
        private final int width;

        Gap(final int width) {
            this.width = width;
        }

        @Override
        public int getSize(@androidx.annotation.NonNull final android.graphics.Paint paint,
                           final CharSequence text, final int start, final int end,
                           @Nullable final android.graphics.Paint.FontMetricsInt fm) {
            return width;
        }

        @Override
        public void draw(@androidx.annotation.NonNull final android.graphics.Canvas canvas,
                         final CharSequence text, final int start, final int end, final float x,
                         final int top, final int y, final int bottom,
                         @androidx.annotation.NonNull final android.graphics.Paint paint) {
        }
    }

    // ImageSpan centres only from Android 10; this centres on the words everywhere
    private static final class Icon extends android.text.style.ReplacementSpan {
        private final android.graphics.drawable.Drawable drawable;

        Icon(final android.graphics.drawable.Drawable drawable) {
            this.drawable = drawable;
        }

        @Override
        public int getSize(@androidx.annotation.NonNull final android.graphics.Paint paint,
                           final CharSequence text, final int start, final int end,
                           @Nullable final android.graphics.Paint.FontMetricsInt fm) {
            if (fm != null) {
                // room for the icon if it is taller than the line
                final android.graphics.Paint.FontMetricsInt font = paint.getFontMetricsInt();
                final int centre = (font.ascent + font.descent) / 2;
                final int half = drawable.getBounds().height() / 2;
                fm.ascent = Math.min(font.ascent, centre - half);
                fm.descent = Math.max(font.descent, centre + half);
                fm.top = Math.min(font.top, fm.ascent);
                fm.bottom = Math.max(font.bottom, fm.descent);
            }
            return drawable.getBounds().width();
        }

        @Override
        public void draw(@androidx.annotation.NonNull final android.graphics.Canvas canvas,
                         final CharSequence text, final int start, final int end, final float x,
                         final int top, final int y, final int bottom,
                         @androidx.annotation.NonNull final android.graphics.Paint paint) {
            final android.graphics.Paint.FontMetricsInt font = paint.getFontMetricsInt();
            final int centre = y + (font.ascent + font.descent) / 2;
            canvas.save();
            canvas.translate(x, centre - drawable.getBounds().height() / 2f);
            drawable.draw(canvas);
            canvas.restore();
        }
    }

    private String metaLine(final Identity identity, final boolean withRating) {
        final StringBuilder sb = new StringBuilder();
        if (identity.airDate != null && !identity.airDate.isEmpty()) {
            sb.append(identity.airDate);
        }
        if (withRating && identity.rating > 0) {
            if (sb.length() > 0) {
                sb.append("  ·  ");
            }
            sb.append(String.format(Locale.ROOT, "★ %.1f", identity.rating));
        }
        return sb.toString();
    }
}

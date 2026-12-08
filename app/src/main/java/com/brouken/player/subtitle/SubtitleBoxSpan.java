package com.brouken.player.subtitle;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Build;
import android.text.Layout;
import android.text.TextPaint;
import android.text.style.LineBackgroundSpan;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.text.LanguageFeatureSpan;

// Media3's own caption background has fixed corners, so the box is drawn here.
// LanguageFeatureSpan only so SubtitleView keeps it when embedded styles are off.
public final class SubtitleBoxSpan implements LineBackgroundSpan, LanguageFeatureSpan {

    // which of SubtitlePainter's draws of the text gets the box, so it is drawn once and under the edge
    public static final int PASS_FILL = 0;
    public static final int PASS_OUTLINE = 1;
    public static final int PASS_EMBOSS = 2;

    // shared by every cue's span, so a change shows on the cue already on screen
    public static final class Look {
        int color = Color.TRANSPARENT;
        float radius;
        int pass = PASS_FILL;
    }

    @Nullable
    private final Layout.Alignment alignment;
    private final Look look;
    private final RectF rect = new RectF();
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    SubtitleBoxSpan(@Nullable final Layout.Alignment alignment, @NonNull final Look look) {
        this.alignment = alignment;
        this.look = look;
    }

    @Nullable
    Layout.Alignment alignment() {
        return alignment;
    }

    private boolean inThisPass(final Paint paint) {
        switch (look.pass) {
            case PASS_OUTLINE:
                return paint.getStyle() == Paint.Style.FILL_AND_STROKE;
            case PASS_EMBOSS:
                // raised and depressed draw the text twice; the first has its shadow up and left
                return paint.getStyle() == Paint.Style.FILL
                        && (Build.VERSION.SDK_INT < 29 || paint.getShadowLayerDx() < 0);
            default:
                return paint.getStyle() == Paint.Style.FILL;
        }
    }

    @Override
    public void drawBackground(@NonNull final Canvas canvas, @NonNull final Paint paint,
                               final int left, final int right, final int top, final int baseline,
                               final int bottom, @NonNull final CharSequence text, final int start,
                               final int end, final int lineNumber) {
        if (Color.alpha(look.color) == 0 || !inThisPass(paint)) {
            return;
        }
        int last = Math.min(end, text.length());
        while (last > start && Character.isWhitespace(text.charAt(last - 1))) {
            last--;
        }
        if (last <= start) {
            return;
        }
        final float width = paint instanceof TextPaint
                ? Layout.getDesiredWidth(text, start, last, (TextPaint) paint)
                : paint.measureText(text, start, last);
        final float x;
        if (alignment == Layout.Alignment.ALIGN_NORMAL) {
            x = left;
        } else if (alignment == Layout.Alignment.ALIGN_OPPOSITE) {
            x = right - width;
        } else {
            x = (left + right - width) / 2f;
        }
        // the same padding as Media3's own caption background
        final float pad = paint.getTextSize() / 5f;
        rect.set(x - pad, top, x + width + pad, bottom);
        boxPaint.setColor(look.color);
        canvas.drawRoundRect(rect, look.radius, look.radius, boxPaint);
    }
}

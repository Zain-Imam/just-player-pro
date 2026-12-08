package com.brouken.player.subtitle;

import android.graphics.Paint;
import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;

import androidx.media3.common.text.LanguageFeatureSpan;

// SubtitlePainter's outline is a fixed 2 dp stroke; this resizes it in the outline pass only.
// LanguageFeatureSpan only so SubtitleView keeps it when embedded styles are off.
public final class OutlineWidthSpan extends CharacterStyle implements UpdateAppearance, LanguageFeatureSpan {

    // 0 leaves the painter's own width
    private float width;

    void setWidth(final float width) {
        this.width = width;
    }

    @Override
    public void updateDrawState(final TextPaint textPaint) {
        if (width > 0f && textPaint.getStyle() != Paint.Style.FILL) {
            textPaint.setStrokeWidth(width);
        }
    }
}

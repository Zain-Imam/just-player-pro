package com.brouken.player.engine;

import android.graphics.Rect;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.VideoSize;

public interface EngineUi {

    void applySubtitleStyle();

    // fraction of the screen height
    void setSubtitleLift(float fractionOfHeight);

    // forcedAspect 0 keeps the video's own ratio
    void applyShape(int resizeMode, float forcedAspect, @Nullable VideoSize known);

    void onEnterPip(@Nullable Format format);

    void onExitPip();

    // in surface view coordinates; false when not known yet
    boolean pictureRect(@NonNull Rect out);

    // true when the engine zooms instead of the view being scaled
    boolean zoomsInEngine();

    float zoom();

    void setZoom(float scale);

    // moves a zoomed picture by this many pixels; 0, 0 is centred
    void setPan(float x, float y);

    float zoomFit();

    void release();
}

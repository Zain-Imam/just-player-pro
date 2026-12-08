package com.brouken.player.engine;

import android.graphics.Rect;
import android.view.SurfaceView;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.AspectRatioFrameLayout;

import com.brouken.player.CustomPlayerView;
import com.brouken.player.Prefs;
import com.brouken.player.SubtitleBox;
import com.brouken.player.SubtitleColors;
import com.brouken.player.mpv.FontFamilyName;
import com.brouken.player.mpv.MpvPlayer;

import java.io.File;

// mpv's surface covers the whole player; mpv letterboxes and draws subtitles itself
public final class MpvEngineUi implements EngineUi {

    private final CustomPlayerView playerView;
    private final Prefs prefs;
    private final MpvPlayer mpv;
    private double zoomBeforePip = 1.0;

    public MpvEngineUi(@NonNull CustomPlayerView playerView, @NonNull Prefs prefs,
                       @NonNull MpvPlayer mpv) {
        this.playerView = playerView;
        this.prefs = prefs;
        this.mpv = mpv;
    }

    @Override
    public void applySubtitleStyle() {
        // Android's own caption settings, read the way Media3EngineUi reads them
        final android.view.accessibility.CaptioningManager captions =
                (android.view.accessibility.CaptioningManager) playerView.getContext()
                        .getSystemService(android.content.Context.CAPTIONING_SERVICE);
        // only once captions are switched on in Android, as on Media3
        final android.view.accessibility.CaptioningManager.CaptionStyle system =
                captions == null || !captions.isEnabled() ? null : captions.getUserStyle();
        final SubtitleBox look = SubtitleBox.read(playerView.getContext());
        final boolean white = SubtitleColors.isDefault(prefs.subtitleColor);
        final boolean ownColor = !white || system == null || !system.hasForegroundColor();
        // untouched settings send the same strings as before
        final String color = look.changesText(white)
                ? argb(look.textArgb(ownColor ? SubtitleColors.argb(prefs.subtitleColor) : system.foregroundColor, white))
                : ownColor ? SubtitleColors.hex(prefs.subtitleColor) : argb(system.foregroundColor);
        final boolean box = system != null && system.hasBackgroundColor()
                && android.graphics.Color.alpha(system.backgroundColor) > 0;
        // libass has no rounded boxes, so the corner setting is Media3 only
        final String backColor = look.box ? argb(look.boxArgb()) : box ? argb(system.backgroundColor) : null;
        mpv.setSubtitleOutlineScale(look.outline / Float.parseFloat(SubtitleBox.OUTLINE_DEFAULT));
        mpv.setSubtitleStyle(
                prefs.subtitleVerticalPosition,
                prefs.subtitleSize,
                edgeName(system),
                prefs.subtitleTypeface == null ? null : prefs.subtitleTypeface.name(),
                prefs.subtitleStyleEmbedded,
                customFontFamily(),
                color,
                backColor,
                argb(system != null && system.hasEdgeColor() ? system.edgeColor : android.graphics.Color.BLACK),
                captions == null ? 1f : captions.getFontScale());
    }

    private static String argb(final int color) {
        return String.format(java.util.Locale.US, "#%08X", color);
    }

    // Default follows Android's edge type, as it does on Media3
    @Nullable
    private String edgeName(@Nullable final android.view.accessibility.CaptioningManager.CaptionStyle system) {
        if (prefs.subtitleEdgeType == null) {
            return null;
        }
        if (!"Default".equals(prefs.subtitleEdgeType.name()) || system == null || !system.hasEdgeType()) {
            return prefs.subtitleEdgeType.name();
        }
        switch (system.edgeType) {
            case android.view.accessibility.CaptioningManager.CaptionStyle.EDGE_TYPE_NONE:
                return "None";
            case android.view.accessibility.CaptioningManager.CaptionStyle.EDGE_TYPE_DROP_SHADOW:
                return "DropShadow";
            case android.view.accessibility.CaptioningManager.CaptionStyle.EDGE_TYPE_RAISED:
                return "Raised";
            case android.view.accessibility.CaptioningManager.CaptionStyle.EDGE_TYPE_DEPRESSED:
                return "Depressed";
            default:
                return "Outline";
        }
    }

    // read again only when the file changes; this runs on every layout change
    private String fontFamily;
    private long fontStamp = -1;

    @Nullable
    private String customFontFamily() {
        if (!prefs.subtitleCustomFontEnabled) {
            return null;
        }
        final File file = Prefs.subtitleCustomFontFile(playerView.getContext());
        final long stamp = file.isFile() ? file.lastModified() * 31 + file.length() : 0;
        if (stamp == 0) {
            return null;
        }
        if (stamp != fontStamp) {
            fontStamp = stamp;
            fontFamily = FontFamilyName.read(file);
        }
        return fontFamily;
    }

    @Override
    public void setSubtitleLift(final float fractionOfHeight) {
        mpv.setSubtitleLift(fractionOfHeight);
    }

    // the frame always fills the player; mpv applies the shape
    @Override
    public void applyShape(final int resizeMode, final float forcedAspect,
                           @Nullable final VideoSize known) {
        playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FILL);
        final AspectRatioFrameLayout frame =
                playerView.findViewById(androidx.media3.ui.R.id.exo_content_frame);
        if (frame != null) {
            frame.setAspectRatio(0);
        }
        if (forcedAspect > 0) {
            mpv.setAspect(true, 0, forcedAspect);
        } else {
            mpv.setAspect(resizeMode != AspectRatioFrameLayout.RESIZE_MODE_FILL,
                    resizeMode == AspectRatioFrameLayout.RESIZE_MODE_ZOOM ? 1.0 : 0.0, 0);
        }
    }

    // no fixed buffer size for PiP: on this full-screen surface it stays stretched
    @Override
    public void onEnterPip(@Nullable final Format format) {
        zoomBeforePip = mpv.getVideoZoom();
        playerView.resetPan();
        if (zoomBeforePip != 1.0) {
            mpv.setVideoZoom(1.0);
        }
    }

    @Override
    public void onExitPip() {
        final View surface = playerView.getVideoSurfaceView();
        if (surface instanceof SurfaceView) {
            // in case Media3 fixed it earlier in this screen
            ((SurfaceView) surface).getHolder().setSizeFromLayout();
        }
        if (zoomBeforePip != 1.0) {
            mpv.setVideoZoom(zoomBeforePip);
        }
        // after the window is back to full size
        playerView.post(() -> {
            mpv.refreshPicture();
            applySubtitleStyle();
        });
    }

    @Override
    public boolean pictureRect(@NonNull final Rect out) {
        final View surface = playerView.getVideoSurfaceView();
        final int[] margins = mpv.pictureMargins();
        if (surface == null || margins == null || surface.getWidth() <= 0) {
            return false;
        }
        // mpv pixels to view pixels; differ only if the buffer size was fixed
        final float sx = surface.getWidth() / (float) margins[0];
        final float sy = surface.getHeight() / (float) margins[1];
        out.set(Math.round(margins[2] * sx), Math.round(margins[3] * sy),
                Math.round((margins[0] - margins[4]) * sx),
                Math.round((margins[1] - margins[5]) * sy));
        return out.width() > 0 && out.height() > 0;
    }

    @Override
    public boolean zoomsInEngine() {
        return true;
    }

    @Override
    public float zoom() {
        return (float) mpv.getVideoZoom();
    }

    @Override
    public void setZoom(final float scale) {
        mpv.setVideoZoom(scale);
    }

    @Override
    public float zoomFit() {
        return 1f;
    }

    // mpv pans in fractions of the zoomed picture
    @Override
    public void setPan(final float x, final float y) {
        final float zoom = Math.max(1f, zoom());
        final float width = Math.max(1, playerView.getWidth()) * zoom;
        final float height = Math.max(1, playerView.getHeight()) * zoom;
        mpv.setVideoPan(x / width, y / height);
    }

    @Override
    public void release() {
        mpv.setPictureListener(null);
    }
}

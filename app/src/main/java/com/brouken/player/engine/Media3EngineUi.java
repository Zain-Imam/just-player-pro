package com.brouken.player.engine;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.view.SurfaceView;
import android.view.View;
import android.view.accessibility.CaptioningManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.SubtitleView;

import com.brouken.player.CustomPlayerView;
import com.brouken.player.Prefs;
import com.brouken.player.SubtitleBox;
import com.brouken.player.SubtitleColors;
import com.brouken.player.SubtitleUtils;
import com.brouken.player.subtitle.CueModifier;
import com.brouken.player.subtitle.SubtitleBoxSpan;

public final class Media3EngineUi implements EngineUi {

    private final Context context;
    private final CustomPlayerView playerView;
    private final Prefs prefs;
    private final Player player;

    private float subtitleLift;
    private float zoomBeforePip = 1f;

    public Media3EngineUi(@NonNull Context context, @NonNull CustomPlayerView playerView,
                          @NonNull Prefs prefs, @NonNull Player player) {
        this.context = context;
        this.playerView = playerView;
        this.prefs = prefs;
        this.player = player;
        // the cue modifier outlives the player
        playerView.cueModifier.setLift(0f);
    }

    @Override
    public void applySubtitleStyle() {
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView == null) {
            return;
        }
        final CaptioningManager captioningManager =
                (CaptioningManager) context.getSystemService(Context.CAPTIONING_SERVICE);
        // Android keeps a style even with captions off, and its default is white on a black box;
        // it applies only once captions are switched on there
        final boolean system = captioningManager.isEnabled();
        final CaptioningManager.CaptionStyle userStyle = captioningManager.getUserStyle();
        final CaptionStyleCompat userStyleCompat = CaptionStyleCompat.createFromCaptionStyle(userStyle);
        final int edgeColor = system && userStyle.hasEdgeColor() ? userStyleCompat.edgeColor : Color.BLACK;
        final Typeface customTypeface = SubtitleUtils.loadCustomSubtitleTypeface(context, prefs);
        final Typeface typeface = SubtitleUtils.getSubtitleTypeface(prefs.subtitleTypeface,
                userStyleCompat, customTypeface);
        // file colours are spans over this, so embedded styles still win
        final SubtitleBox look = SubtitleBox.read(context);
        final boolean white = SubtitleColors.isDefault(prefs.subtitleColor);
        final int foreground = look.textArgb(!white
                ? SubtitleColors.argb(prefs.subtitleColor)
                : system && userStyle.hasForegroundColor() ? userStyleCompat.foregroundColor : Color.WHITE,
                white);
        int edgeType = SubtitleUtils.getSubtitleEdgeType(prefs.subtitleEdgeType, system ? userStyle : null);
        if (edgeType == CaptionStyleCompat.EDGE_TYPE_OUTLINE && look.outline <= 0f) {
            edgeType = CaptionStyleCompat.EDGE_TYPE_NONE;
        }
        // our own box replaces Android's caption background; it is drawn by the cue modifier
        final CaptionStyleCompat captionStyle = new CaptionStyleCompat(
                foreground,
                !look.box && system && userStyle.hasBackgroundColor() ? userStyleCompat.backgroundColor : Color.TRANSPARENT,
                system && userStyle.hasWindowColor() ? userStyleCompat.windowColor : Color.TRANSPARENT,
                edgeType,
                edgeColor,
                typeface);

        subtitleView.setStyle(captionStyle);
        subtitleView.setApplyEmbeddedStyles(prefs.subtitleStyleEmbedded);
        applyBottomPadding(subtitleView);
        SubtitleUtils.updateFractionalTextSize(subtitleView, captioningManager, prefs);

        final CueModifier cueModifier = playerView.cueModifier;
        cueModifier.setSubtitleTypeface(prefs.subtitleTypeface, typeface);
        cueModifier.setSubtitleEdgeType(prefs.subtitleEdgeType);
        cueModifier.setShadowColor(edgeColor);
        final float density = context.getResources().getDisplayMetrics().density;
        cueModifier.setBox(look.box ? look.boxArgb() : Color.TRANSPARENT, look.radiusDp * density,
                edgeType == CaptionStyleCompat.EDGE_TYPE_OUTLINE ? SubtitleBoxSpan.PASS_OUTLINE
                        : edgeType == CaptionStyleCompat.EDGE_TYPE_RAISED
                        || edgeType == CaptionStyleCompat.EDGE_TYPE_DEPRESSED ? SubtitleBoxSpan.PASS_EMBOSS
                        : SubtitleBoxSpan.PASS_FILL);
        cueModifier.setOutlineWidth(look.outlineIsDefault() ? 0f : look.outline * density);
        cueModifier.setVerticalPosition(prefs.subtitleVerticalPosition);
        cueModifier.setEmbeddedStyles(prefs.subtitleStyleEmbedded);
        refreshCues(subtitleView);
    }

    private void applyBottomPadding(final SubtitleView subtitleView) {
        subtitleView.setBottomPaddingFraction(SubtitleView.DEFAULT_BOTTOM_PADDING_FRACTION
                + prefs.subtitleVerticalPosition * 0.01f + subtitleLift);
    }

    private void refreshCues(final SubtitleView subtitleView) {
        subtitleView.post(() -> {
            playerView.cueModifier.setPictureArea(0f, 1f);
            if (player.isCommandAvailable(Player.COMMAND_GET_TEXT)) {
                subtitleView.setCues(playerView.cueModifier.modifyCues(player.getCurrentCues().cues));
            }
        });
    }

    // cues with an explicit line ignore the padding, so lift them in the modifier too
    @Override
    public void setSubtitleLift(final float fractionOfHeight) {
        subtitleLift = Math.max(0f, fractionOfHeight);
        playerView.cueModifier.setLift(subtitleLift);
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView != null) {
            applyBottomPadding(subtitleView);
            refreshCues(subtitleView);
        }
    }

    @Override
    public void applyShape(final int resizeMode, final float forcedAspect,
                           @Nullable final VideoSize known) {
        final AspectRatioFrameLayout frame =
                playerView.findViewById(androidx.media3.ui.R.id.exo_content_frame);
        if (forcedAspect > 0) {
            playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            if (frame != null) {
                frame.setAspectRatio(forcedAspect);
            }
            return;
        }
        // a forced ratio stays on the frame until reset
        if (frame != null) {
            frame.setAspectRatio(known == null || known.height == 0 ? 0
                    : known.width * known.pixelWidthHeightRatio / known.height);
        }
        playerView.setResizeMode(resizeMode);
    }

    // fixed buffer size avoids a flicker entering PiP; released in onExitPip
    @Override
    public void onEnterPip(@Nullable final Format format) {
        zoomBeforePip = zoom();
        playerView.resetPan();
        playerView.setScale(1f);
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView != null) {
            subtitleView.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * 2);
        }
        final View surface = playerView.getVideoSurfaceView();
        if (format != null && format.width > 0 && format.height > 0 && surface instanceof SurfaceView) {
            ((SurfaceView) surface).getHolder().setFixedSize(format.width, format.height);
        }
    }

    @Override
    public void onExitPip() {
        final View surface = playerView.getVideoSurfaceView();
        if (surface instanceof SurfaceView) {
            ((SurfaceView) surface).getHolder().setSizeFromLayout();
        }
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView != null) {
            final CaptioningManager captioningManager =
                    (CaptioningManager) context.getSystemService(Context.CAPTIONING_SERVICE);
            SubtitleUtils.updateFractionalTextSize(subtitleView, captioningManager, prefs);
        }
        if (playerView.getResizeMode() == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
            playerView.setScale(zoomBeforePip);
        }
    }

    @Override
    public boolean pictureRect(@NonNull final Rect out) {
        final View surface = playerView.getVideoSurfaceView();
        if (surface == null || surface.getWidth() <= 0 || surface.getHeight() <= 0) {
            return false;
        }
        out.set(0, 0, surface.getWidth(), surface.getHeight());
        return true;
    }

    @Override
    public boolean zoomsInEngine() {
        return false;
    }

    @Override
    public float zoom() {
        final View surface = playerView.getVideoSurfaceView();
        return surface == null ? 1f : surface.getScaleX();
    }

    @Override
    public void setZoom(final float scale) {
        playerView.setScale(scale);
    }

    @Override
    public float zoomFit() {
        return playerView.getScaleFit();
    }

    @Override
    public void setPan(final float x, final float y) {
        final View surface = playerView.getVideoSurfaceView();
        if (surface != null) {
            surface.setTranslationX(x);
            surface.setTranslationY(y);
        }
    }

    @Override
    public void release() {
    }
}

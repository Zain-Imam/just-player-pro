package com.brouken.player.osd;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.media3.common.util.Util;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.brouken.player.PlayerActivity;
import com.brouken.player.Prefs;
import com.brouken.player.R;
import androidx.preference.PreferenceManager;
import android.content.SharedPreferences;

import com.brouken.player.osd.audio.AudioOsdSettingsAdapter;
import com.brouken.player.osd.player.PlayerOsdSettingsAdapter;
import com.brouken.player.osd.subtitle.SubtitleEdgeType;
import com.brouken.player.osd.subtitle.SubtitleOsdSettingsAdapter;
import com.brouken.player.osd.subtitle.SubtitleTypeface;

public class OsdSettingsController {

    private final PlayerActivity playerActivity;
    private final Prefs prefs;

    private final SubtitleOsdSettingsAdapter subtitleAdapter;
    private final PopupWindow osdSettingsWindow;

    private final AudioOsdSettingsAdapter audioAdapter;
    private final PopupWindow audioSettingsWindow;

    private final PlayerOsdSettingsAdapter playerAdapter;
    private final PopupWindow playerSettingsWindow;

    private final com.brouken.player.osd.look.LookOsdSettingsAdapter lookAdapter;
    private final PopupWindow lookWindow;

    @SuppressLint("InflateParams")
    public OsdSettingsController(PlayerActivity playerActivity) {
        this.playerActivity = playerActivity;
        this.prefs = playerActivity.mPrefs;

        Context context = playerActivity.playerView.getContext();

        subtitleAdapter = new SubtitleOsdSettingsAdapter(context, createSubtitleSettingsListener());

        subtitleAdapter.setPositionMin(prefs.subtitlePositionMin());
        subtitleAdapter.setInitialValues(
                prefs.subtitleVerticalPosition,
                prefs.getSubtitleDelayForUri(prefs.mediaUri),
                prefs.subtitleSize,
                prefs.subtitleEdgeType,
                prefs.subtitleTypeface,
                com.brouken.player.SubtitleColors.indexOf(prefs.subtitleColor),
                prefs.subtitleStyleEmbedded
        );

        View settingsView = LayoutInflater.from(context).inflate(R.layout.osd_settings, null);
        RecyclerView recyclerView = settingsView.findViewById(android.R.id.list);
        recyclerView.setAdapter(subtitleAdapter);
        recyclerView.setLayoutManager(new LinearLayoutManager(context));
        osdSettingsWindow =
                new PopupWindow(settingsView, com.brouken.player.Panels.width(context), FrameLayout.LayoutParams.MATCH_PARENT, true);
        playerAdapter = new PlayerOsdSettingsAdapter(context, createPlayerSettingsListener());
        playerAdapter.setInitialValues(prefs.speedForUri(prefs.mediaUri), prefs.playbackEngine, true, true,
                prefs.adaptiveBuffering, 0, false, 0,
                prefs.getAudioDelayForUri(prefs.mediaUri),
                prefs.getSubtitleDelayForUri(prefs.mediaUri),
                PlayerOsdSettingsAdapter.NO_BRIGHTNESS);

        audioAdapter = new AudioOsdSettingsAdapter(context,
                delayMs -> playerActivity.updateAudioDelay(delayMs));
        audioAdapter.setInitialValues(prefs.getAudioDelayForUri(prefs.mediaUri));

        View audioPanelView = LayoutInflater.from(context).inflate(R.layout.osd_settings, null);
        RecyclerView audioList = audioPanelView.findViewById(android.R.id.list);
        audioList.setAdapter(audioAdapter);
        audioList.setLayoutManager(new LinearLayoutManager(context));
        audioSettingsWindow =
                new PopupWindow(audioPanelView, com.brouken.player.Panels.width(context), FrameLayout.LayoutParams.MATCH_PARENT, true);

        View playerPanelView = LayoutInflater.from(context).inflate(R.layout.osd_settings, null);
        RecyclerView playerList = playerPanelView.findViewById(android.R.id.list);
        playerList.setAdapter(playerAdapter);
        playerList.setLayoutManager(new LinearLayoutManager(context));
        playerSettingsWindow =
                new PopupWindow(playerPanelView, com.brouken.player.Panels.width(context), FrameLayout.LayoutParams.MATCH_PARENT, true);

        lookAdapter = new com.brouken.player.osd.look.LookOsdSettingsAdapter(context,
                new com.brouken.player.osd.look.LookOsdSettingsAdapter.Listener() {
                    @Override
                    public void onLookChanged(final String key) {
                        playerActivity.applyLookSetting(key);
                        if ("playerStyle".equals(key) || "accentColor".equals(key)) {
                            restyleLookPanel(key);
                        }
                        lookPreview(key);
                    }

                    @Override
                    public void onLookFocused(final String key) {
                        lookPreview(key);
                    }
                });
        View lookPanelView = LayoutInflater.from(context).inflate(R.layout.osd_settings, null);
        RecyclerView lookList = lookPanelView.findViewById(android.R.id.list);
        lookList.setAdapter(lookAdapter);
        lookList.setLayoutManager(new LinearLayoutManager(context));
        lookWindow = new PopupWindow(lookPanelView, com.brouken.player.Panels.width(context),
                FrameLayout.LayoutParams.MATCH_PARENT, true);
        lookWindow.setAnimationStyle(R.style.PanelAnimation);
        lookWindow.setOnDismissListener(() -> {
            lookPreviewKey = null;
            playerActivity.previewCard(false);
            playerActivity.hideOverlayCardForNow();
            playerActivity.lookPanelClosed();
        });
        if (Util.SDK_INT < 23) {
            lookWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        final com.brouken.player.PlayerStyle style = com.brouken.player.PlayerStyle.of(context);
        if (style != null) {
            style.dressPanel(settingsView);
            style.dressPanel(audioPanelView);
            style.dressPanel(playerPanelView);
            style.dressPanel(lookPanelView);
        }

        osdSettingsWindow.setAnimationStyle(R.style.PanelAnimation);
        audioSettingsWindow.setAnimationStyle(R.style.PanelAnimation);
        playerSettingsWindow.setAnimationStyle(R.style.PanelAnimation);

        // lets the info card come back once the panel closes
        osdSettingsWindow.setOnDismissListener(playerActivity::hideOverlayCardForNow);
        audioSettingsWindow.setOnDismissListener(playerActivity::hideOverlayCardForNow);
        playerSettingsWindow.setOnDismissListener(playerActivity::hideOverlayCardForNow);

        if (Util.SDK_INT < 23) {
            // tapping outside or Back does not dismiss it otherwise, ExoPlayer issue 8272
            osdSettingsWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            audioSettingsWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            playerSettingsWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    public void showPlayerSettings() {
        playerActivity.hideOverlayCardForNow();
        playerAdapter.setInitialValues(
                prefs.speedForUri(prefs.mediaUri),
                prefs.playbackEngine,
                preferences().getBoolean("overlayOnPause", true),
                preferences().getBoolean("skipSegments", true),
                prefs.adaptiveBuffering,
                playerActivity.sleepMinutesLeft(),
                playerActivity.sleepAtEndOfFile(),
                playerActivity.videoTrackCount(),
                prefs.getAudioDelayForUri(prefs.mediaUri),
                prefs.getSubtitleDelayForUri(prefs.mediaUri),
                com.brouken.player.Utils.isTvBox(playerActivity) ? playerActivity.brightnessLevel()
                        : PlayerOsdSettingsAdapter.NO_BRIGHTNESS
        );
        playerAdapter.notifyDataSetChanged();

        TextView titleTextView = playerSettingsWindow.getContentView().findViewById(android.R.id.text1);
        titleTextView.setText(R.string.osd_player_title);
        playerSettingsWindow.showAtLocation(playerActivity.playerView, Gravity.END | Gravity.TOP, 0, 0);
        focusFirstRow(playerSettingsWindow);

        playerActivity.playerView.postDelayed(playerActivity.playerView::hideController, 100);
    }

    private static int focusedRow(final PopupWindow window) {
        final RecyclerView list = window.getContentView().findViewById(android.R.id.list);
        final View focused = list.getFocusedChild();
        return focused == null ? RecyclerView.NO_POSITION : list.getChildAdapterPosition(focused);
    }

    private static void focusRow(final PopupWindow window, final int row) {
        if (row == RecyclerView.NO_POSITION) {
            return;
        }
        com.brouken.player.Panels.focusRow(window.getContentView().findViewById(android.R.id.list), row);
    }

    public boolean anyPanelShowing() {
        return osdSettingsWindow.isShowing() || audioSettingsWindow.isShowing()
                || playerSettingsWindow.isShowing() || lookWindow.isShowing();
    }

    public void showLookSettings() {
        playerActivity.hideOverlayCardForNow();
        lookAdapter.refresh();
        TextView titleTextView = lookWindow.getContentView().findViewById(android.R.id.text1);
        titleTextView.setText(R.string.osd_look);
        // drawn in the player's own style; an earlier preview may still be on the panel
        dressLookPanel(com.brouken.player.PlayerStyle.of(playerActivity), playerActivity);
        final RecyclerView list = lookWindow.getContentView().findViewById(android.R.id.list);
        list.setAdapter(null);
        list.setAdapter(lookAdapter);
        lookWindow.showAtLocation(playerActivity.playerView, Gravity.END | Gravity.TOP, 0, 0);
        focusFirstRow(lookWindow);
        lookPreview("playerStyle");
        playerActivity.playerView.postDelayed(playerActivity.playerView::hideController, 100);
    }

    // the setting the preview shows; the picture or the card follows the remote's focus
    @androidx.annotation.Nullable
    private String lookPreviewKey;

    private void lookPreview(final String key) {
        lookPreviewKey = key;
        final android.widget.ImageView picture = lookWindow.getContentView().findViewById(R.id.osd_preview);
        final SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(playerActivity);
        final boolean card = "overlayOnPause".equals(key) || "overlayBackgroundOpacity".equals(key)
                || "overlayDelaySeconds".equals(key);
        playerActivity.previewCard(card && preferences.getBoolean("overlayOnPause", true));

        android.graphics.drawable.Drawable shown = null;
        boolean tinted = false;
        switch (key) {
            case "playerStyle":
            case "accentColor":
                shown = sketch(R.array.player_style_values, R.array.player_style_pictures,
                        com.brouken.player.PlayerStyle.stored(playerActivity));
                break;
            case "clockMode":
            case "clockFormat":
                shown = sketch(R.array.corner_mode_values, R.array.clock_mode_pictures,
                        preferences.getString("clockMode", "off"));
                break;
            case "batteryMode":
                shown = sketch(R.array.corner_mode_values, R.array.battery_mode_pictures,
                        preferences.getString("batteryMode", "off"));
                break;
            case "titleLogo":
                if (preferences.getBoolean("titleLogo", true)) {
                    shown = playerActivity.titleLogoPicture();
                    tinted = playerActivity.titleLogoTinted();
                }
                break;
            default:
                break;
        }
        picture.setImageDrawable(shown);
        if (tinted) {
            picture.setColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN);
        } else {
            picture.clearColorFilter();
        }
        picture.setVisibility(shown == null ? View.GONE : View.VISIBLE);
    }

    // the Settings screen's own sketch of a choice, drawn in the colour being tried
    @androidx.annotation.Nullable
    private android.graphics.drawable.Drawable sketch(final int valuesId, final int picturesId,
                                                      final String value) {
        final String[] values = playerActivity.getResources().getStringArray(valuesId);
        final android.content.res.TypedArray pictures = playerActivity.getResources().obtainTypedArray(picturesId);
        try {
            for (int i = 0; i < values.length && i < pictures.length(); i++) {
                if (values[i].equals(value)) {
                    final int id = pictures.getResourceId(i, 0);
                    final Context themed = com.brouken.player.Accent.themed(playerActivity,
                            com.brouken.player.Accent.stored(playerActivity));
                    return id == 0 ? null : androidx.core.content.ContextCompat.getDrawable(themed, id);
                }
            }
            return null;
        } finally {
            pictures.recycle();
        }
    }

    // the panel itself in the style and colour being tried; the player follows when it closes
    private void restyleLookPanel(final String key) {
        // back on the look the screen has, the real one, live glass included
        final boolean applied = playerActivity.lookIsApplied();
        final Context themed = applied ? playerActivity : com.brouken.player.Accent.themed(playerActivity,
                com.brouken.player.Accent.stored(playerActivity));
        final com.brouken.player.PlayerStyle style = applied ? com.brouken.player.PlayerStyle.of(playerActivity)
                : com.brouken.player.PlayerStyle.preview(playerActivity, themed,
                com.brouken.player.PlayerStyle.stored(playerActivity));
        lookAdapter.preview(themed, style);
        dressLookPanel(style, themed);
        final RecyclerView list = lookWindow.getContentView().findViewById(android.R.id.list);
        final int row = Math.max(0, lookAdapter.indexOf(key));
        list.setAdapter(null);
        list.setAdapter(lookAdapter);
        list.post(() -> {
            final RecyclerView.LayoutManager layout = list.getLayoutManager();
            final View view = layout == null ? null : layout.findViewByPosition(row);
            if (view != null) {
                view.requestFocus();
            }
        });
    }

    private void dressLookPanel(@androidx.annotation.Nullable final com.brouken.player.PlayerStyle style,
                                final Context colours) {
        final View root = lookWindow.getContentView();
        if (style != null) {
            style.dressPanel(root);
            return;
        }
        // Classic, as the layout draws it
        root.setBackgroundColor(androidx.core.content.ContextCompat.getColor(colours, R.color.ui_panel_background));
        final TextView title = root.findViewById(android.R.id.text1);
        title.setTextColor(androidx.core.content.ContextCompat.getColor(colours, R.color.osd_settings_title_text));
        title.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
    }

    // re-read each time: the delay is kept per file
    public void showAudioSettings() {
        playerActivity.hideOverlayCardForNow();
        audioAdapter.setInitialValues(prefs.getAudioDelayForUri(prefs.mediaUri));
        audioAdapter.notifyDataSetChanged();

        TextView titleTextView = audioSettingsWindow.getContentView().findViewById(android.R.id.text1);
        titleTextView.setText(R.string.osd_audio_title);
        audioSettingsWindow.showAtLocation(playerActivity.playerView, Gravity.END | Gravity.TOP, 0, 0);
        focusFirstRow(audioSettingsWindow);

        playerActivity.playerView.postDelayed(playerActivity.playerView::hideController, 100);
    }

    private void focusFirstRow(final PopupWindow window) {
        com.brouken.player.Panels.focusFirstRow(
                window.getContentView().findViewById(android.R.id.list));
    }

    private SharedPreferences preferences() {
        return PreferenceManager.getDefaultSharedPreferences(playerActivity);
    }

    private PlayerOsdSettingsAdapter.Listener createPlayerSettingsListener() {
        return new PlayerOsdSettingsAdapter.Listener() {
            @Override
            public void onSpeedChange(float speed) {
                playerActivity.setSpeed(speed);
            }

            @Override
            public void onEngineChange(String engine) {
                preferences().edit().putString("playbackEngine", engine).apply();
                prefs.loadUserPreferences();
                // the engine is chosen when the player is built; the panel stays, like any other choice
                playerActivity.rebuildPlayer();
            }

            @Override
            public void onOverlayChange(boolean enabled) {
                preferences().edit().putBoolean("overlayOnPause", enabled).apply();
                if (!enabled) {
                    playerActivity.hideOverlayCard();
                }
            }

            @Override
            public void onSkipChange(boolean enabled) {
                preferences().edit().putBoolean("skipSegments", enabled).apply();
                playerActivity.updateSkipEnabled(enabled);
            }

            @Override
            public void onAdaptiveBufferingChange(boolean enabled) {
                preferences().edit().putBoolean("adaptiveBuffering", enabled).apply();
                prefs.loadUserPreferences();
                // buffering is set on the load control at build time
                playerActivity.rebuildPlayer();
            }

            @Override
            public void onSleepChange(int minutes) {
                playerActivity.setSleepTimer(minutes);
            }

            @Override
            public void onBrightnessChange(int level) {
                playerActivity.setBrightnessLevel(level);
            }

            @Override
            public void onShowInfoCard() {
                playerSettingsWindow.dismiss();
                playerActivity.showOverlayCardNow();
            }

            @Override
            public void onShowFilmDetails() {
                final int row = focusedRow(playerSettingsWindow);
                playerSettingsWindow.dismiss();
                // Close brings Quick settings back on the same row
                playerActivity.showFilmDetails(() -> {
                    showPlayerSettings();
                    focusRow(playerSettingsWindow, row);
                });
            }

            @Override
            public void onSearchAgain() {
                playerSettingsWindow.dismiss();
                playerActivity.identifyAgain();
            }

            @Override
            public void onCopyLink() {
                playerSettingsWindow.dismiss();
                playerActivity.copyCurrentLink();
            }

            @Override
            public void onOpenVideoTracks() {
                playerSettingsWindow.dismiss();
                playerActivity.showVideoMenu();
            }

            @Override
            public void onOpenAudioTracks() {
                playerSettingsWindow.dismiss();
                playerActivity.showAudioMenu();
            }

            @Override
            public void onAudioDelayChange(int delayMs) {
                playerActivity.updateAudioDelay(delayMs);
            }

            @Override
            public void onSubtitleDelayChange(int delayMs) {
                playerActivity.updateSubtitleDelay(delayMs);
                subtitleAdapter.setSubtitleDelay(delayMs);
            }

            @Override
            public void onOpenSubtitleSettings() {
                playerSettingsWindow.dismiss();
                showSubtitleSettings();
            }

            @Override
            public void onOpenLook() {
                playerSettingsWindow.dismiss();
                showLookSettings();
            }

            @Override
            public void onOpenAllSettings() {
                playerSettingsWindow.dismiss();
                playerActivity.openSettingsScreen();
            }
        };
    }

    // call on every open and engine change: the values depend on the engine
    public void refreshSubtitleValues() {
        subtitleAdapter.setPositionMin(prefs.subtitlePositionMin());
        subtitleAdapter.setInitialValues(
                prefs.subtitleVerticalPosition,
                prefs.getSubtitleDelayForUri(prefs.mediaUri),
                prefs.subtitleSize,
                prefs.subtitleEdgeType,
                prefs.subtitleTypeface,
                com.brouken.player.SubtitleColors.indexOf(prefs.subtitleColor),
                prefs.subtitleStyleEmbedded
        );
        subtitleAdapter.notifyDataSetChanged();
    }

    public void showSubtitleSettings() {
        // the card would show through the panel
        playerActivity.hideOverlayCardForNow();
        refreshSubtitleValues();
        TextView titleTextView = osdSettingsWindow.getContentView().findViewById(android.R.id.text1);
        titleTextView.setText(R.string.osd_subtitle_title);
        osdSettingsWindow.showAtLocation(playerActivity.playerView, Gravity.END | Gravity.TOP, 0, 0);
        focusFirstRow(osdSettingsWindow);

        // hide later, or a remote's settings key brings the controls back
        playerActivity.playerView.postDelayed(playerActivity.playerView::hideController, 100);
    }

    public void updateSubtitlePosition() {
        subtitleAdapter.setSubtitlePosition(prefs.subtitleVerticalPosition);
    }

    private SubtitleOsdSettingsAdapter.Listener createSubtitleSettingsListener() {
        return new SubtitleOsdSettingsAdapter.Listener() {
            // restyle directly; waiting for the prefs callback fails on TVs
            @Override
            public void onSubtitlePositionChange(int position) {
                prefs.updateSubtitleVerticalPosition(position);
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleDelayChange(int delay) {
                playerActivity.updateSubtitleDelay(delay);
            }

            @Override
            public void onSubtitleSizeChange(int size) {
                prefs.updateSubtitleSize(size);
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleEdgeTypeChange(SubtitleEdgeType edgeType) {
                prefs.updateSubtitleEdgeType(edgeType);
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleTypefaceChange(SubtitleTypeface typeface) {
                prefs.updateSubtitleTypeface(typeface);
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleColorChange(int colorIndex) {
                prefs.updateSubtitleColor(com.brouken.player.SubtitleColors.keyAt(colorIndex));
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleEmbeddedStylesChange(boolean embeddedStyles) {
                prefs.updateSubtitleStyleEmbedded(embeddedStyles);
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSubtitleBoxChange() {
                playerActivity.updateSubtitleStyle(playerActivity);
            }

            @Override
            public void onSearchOnlineSubtitles() {
                osdSettingsWindow.dismiss();
                playerActivity.searchOnlineSubtitles();
            }

            @Override
            public void onChangeTitle() {
                osdSettingsWindow.dismiss();
                playerActivity.reIdentifyOnline();
            }

            @Override
            public void onOpenCaptionPreferences() {
                osdSettingsWindow.dismiss();
                playerActivity.enableRotation();
                Intent intent = new Intent(Settings.ACTION_CAPTIONING_SETTINGS);
                playerActivity.safelyStartActivityForResult(intent, PlayerActivity.REQUEST_SYSTEM_CAPTIONS);
            }
        };
    }

}

package com.brouken.player;

import static android.content.Context.UI_MODE_SERVICE;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.UiModeManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.database.Cursor;
import android.media.AudioManager;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.LocaleList;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.Log;
import android.util.Rational;
import android.view.Display;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.annotation.RequiresApi;
import androidx.documentfile.provider.DocumentFile;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;

import com.obsez.android.lib.filechooser.ChooserDialog;
import com.sigpwned.chardet4j.Chardet;
import com.sigpwned.chardet4j.io.DecodedInputStreamReader;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Utils {

    public static final String TAG = "JustPlayer";

    public static final String FEATURE_FIRE_TV = "amazon.hardware.fire_tv";

    public static final String[] supportedExtensionsVideo = new String[] { "3gp", "m4v", "mkv", "mov", "mp4", "ts", "webm" };
    // only for choosing a file: a folder's next video and subtitle matching still count videos alone
    public static final String[] supportedExtensionsAudio = new String[] { "m4a", "mp3", "aac", "flac", "ogg",
            "opus", "wav", "mka", "wma", "ac3", "eac3", "dts" };
    public static final String[] supportedExtensionsSubtitle = new String[] { "srt", "ssa", "ass", "vtt", "ttml", "dfxp", "xml",
            "smi", "sami", "mpl", "sub", "sup", "idx" };

    public static final String[] supportedMimeTypesVideo = new String[] {
            MimeTypes.VIDEO_MATROSKA,
            MimeTypes.VIDEO_MP4,
            MimeTypes.VIDEO_WEBM,
            "video/quicktime",
            "video/mp2ts", // .ts, but also incompatible .m2ts
            MimeTypes.VIDEO_H263,
            "video/x-m4v", // .m4v from remote storages
            "audio/*",
    };
    public static final String[] supportedMimeTypesSubtitle = new String[] {
            MimeTypes.APPLICATION_SUBRIP,
            MimeTypes.TEXT_SSA,
            MimeTypes.TEXT_VTT,
            MimeTypes.APPLICATION_TTML,
            "text/*",
            "application/octet-stream"
    };

    public static int dpToPx(int dp) {
        return (int) (dp * Resources.getSystem().getDisplayMetrics().density);
    }

    public static float pxToDp(float px) {
        return px / Resources.getSystem().getDisplayMetrics().density;
    }

    // no java.nio.file: it needs API 26, and catch (Exception) misses the Error on 25
    public static byte[] readFile(final File file) throws IOException {
        try (InputStream in = new java.io.FileInputStream(file)) {
            final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream((int) Math.max(0, file.length()));
            final byte[] buffer = new byte[8192];
            int got;
            while ((got = in.read(buffer)) > 0) {
                out.write(buffer, 0, got);
            }
            return out.toByteArray();
        }
    }

    public static boolean fileExists(final Context context, final Uri uri) {
        final String scheme = uri.getScheme();
        if (ContentResolver.SCHEME_CONTENT.equals(scheme)) {
            try {
                final InputStream inputStream = context.getContentResolver().openInputStream(uri);
                inputStream.close();
                return true;
            } catch (Exception e) {
                return false;
            }
        } else {
            String path;
            if (ContentResolver.SCHEME_FILE.equals(scheme)) {
                path = uri.getPath();
            } else {
                path = uri.toString();
            }
            final File file = new File(path);
            return file.exists();
        }
    }

    static boolean hideStatusBar(final Context context) {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("hideStatusBar", false);
    }

    public static void toggleSystemUi(final Activity activity, final CustomPlayerView playerView, boolean show) {
        if (show && Showcase.on(activity, Showcase.PREF_HIDE_BARS)) {
            show = false;
        }
        final boolean hideStatus = hideStatusBar(activity);
        if (Build.VERSION.SDK_INT >= 31) {
            Window window = activity.getWindow();
            if (window != null) {
                WindowInsetsController windowInsetsController = window.getInsetsController();
                if (windowInsetsController != null) {
                    if (show) {
                        windowInsetsController.show(WindowInsets.Type.navigationBars());
                        if (hideStatus) {
                            windowInsetsController.hide(WindowInsets.Type.statusBars());
                        } else {
                            windowInsetsController.show(WindowInsets.Type.statusBars());
                        }
                    } else {
                        windowInsetsController.hide(WindowInsets.Type.systemBars());
                    }
                }
            }
        } else {
            if (show) {
                playerView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | (hideStatus ? View.SYSTEM_UI_FLAG_FULLSCREEN : 0));
            } else {
                playerView.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LOW_PROFILE
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
            }
        }
    }

    public static String getFileName(Context context, Uri uri, boolean keepExtension) {
        String result = null;
        try {
            if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
                try (Cursor cursor = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        final int columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (columnIndex > -1)
                            result = cursor.getString(columnIndex);
                    }
                }
            }
            if (result == null) {
                result = uri.getPath();
                int cut = result.lastIndexOf('/');
                if (cut != -1) {
                    result = result.substring(cut + 1);
                }
            }
            if (!keepExtension) {
                if (result.indexOf(".") > 0) result = result.substring(0, result.lastIndexOf("."));
            }
        } catch (Exception e) {
            Log.w(TAG, e);
        }
        return result;
    }

    public static boolean isVolumeMax(final AudioManager audioManager) {
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
    }

    public static boolean isVolumeMin(final AudioManager audioManager) {
        int min = Build.VERSION.SDK_INT >= 28 ? audioManager.getStreamMinVolume(AudioManager.STREAM_MUSIC) : 0;
        return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) == min;
    }

    public static int volumePercent(final Context context, final AudioManager audioManager) {
        final int max = getVolume(context, true, audioManager);
        if (max <= 0) {
            return 0;
        }
        final int volume = getVolume(context, false, audioManager);
        return Math.round(volume * 100f / max);
    }

    // above full volume, one point a step up to 150: +10 dB in 20 mB steps on Media3
    public static final int BOOST_STEP_MB = 20;
    public static final int BOOST_STEPS = 50;

    public static int boostedPercent() {
        return 100 + PlayerActivity.boostLevel * 50 / BOOST_STEPS;
    }

    public static final int VOLUME_FINE_STEP = 1;

    // stream range only: getVolume's Samsung range means nothing to setStreamVolume
    public static void adjustVolumeFine(final Context context, final AudioManager audioManager,
                                        final CustomPlayerView playerView, final boolean raise,
                                        final boolean canBoost, int steps) {
        // fine steps would override the player-only volume keys, so skip them there
        if (androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean("volumeKeysPlayerOnly", false)) {
            adjustVolume(context, audioManager, playerView, raise, canBoost, false);
            return;
        }

        playerView.removeCallbacks(playerView.textClearRunnable);

        final int max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        if (max <= 0) {
            return;
        }
        final int device = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);

        // resync when something else moved the device volume; a boost needs full volume
        int percent = PlayerActivity.volumeFinePercent;
        if (percent < 0 || (int) Math.ceil(percent * max / 100f) != device) {
            percent = Math.round(device * 100f / max);
        }
        if (percent < 100 && PlayerActivity.boostLevel > 0) {
            PlayerActivity.boostLevel = 0;
            PlayerActivity.applyBoostLevel();
        }

        // above full volume the boost takes over, and goes first on the way down
        if (percent >= 100 && (PlayerActivity.boostLevel > 0
                || (raise && canBoost && PlayerActivity.canBoostVolume()))) {
            int level = PlayerActivity.boostLevel + (raise ? steps : -steps);
            steps = level < 0 ? -level : 0;
            PlayerActivity.boostLevel = Math.max(0, Math.min(BOOST_STEPS, level));
            PlayerActivity.applyBoostLevel();
            if (steps == 0) {
                playerView.setCustomErrorMessage(" " + boostedPercent());
                playerView.setIconVolume(true);
                playerView.setHighlight(PlayerActivity.boostLevel > 0);
                logVolume(boostedPercent(), PlayerActivity.boostLevel > 0);
                return;
            }
        }

        percent = Math.max(0, Math.min(100,
                percent + (raise ? steps : -steps) * VOLUME_FINE_STEP));
        PlayerActivity.volumeFinePercent = percent;

        final int step = (int) Math.ceil(percent * max / 100f);
        if (step != device) {
            try {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step,
                        AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
            } catch (SecurityException e) {
                // a locked-down profile can refuse; the engine gain below still applies
                Log.w(TAG, e);
            }
        }
        PlayerActivity.fineVolume = step == 0 ? 0f
                : Math.min(1f, (percent / 100f) / (step / (float) max));
        PlayerActivity.applyEngineVolume();

        playerView.setCustomErrorMessage(percent > 0 ? " " + percent : "");
        playerView.setIconVolume(percent > 0);
        playerView.setHighlight(false);
        logVolume(percent, false);
    }

    private static void logVolume(final int shown, final boolean red) {
        if (BuildConfig.DEBUG) {
            log("Volume shown: " + shown + (red ? " red" : ""));
        }
    }

    public static void adjustVolume(final Context context, final AudioManager audioManager, final CustomPlayerView playerView, final boolean raise, boolean canBoost, boolean clear) {
        playerView.removeCallbacks(playerView.textClearRunnable);

        // the keys move the device volume, so drop any fine engine gain
        if (PlayerActivity.fineVolume != 1f) {
            PlayerActivity.fineVolume = 1f;
            PlayerActivity.applyEngineVolume();
        }
        PlayerActivity.volumeFinePercent = -1;

        final int volume = getVolume(context,false, audioManager);
        final int volumeMax = getVolume(context,true, audioManager);
        boolean volumeActive = volume != 0;

        // a volume changed outside the app ends the boost, which needs full volume
        if (volume != volumeMax && PlayerActivity.boostLevel > 0) {
            PlayerActivity.boostLevel = 0;
            PlayerActivity.applyBoostLevel();
        }

        canBoost = canBoost && PlayerActivity.canBoostVolume();

        if (volume != volumeMax || (PlayerActivity.boostLevel == 0 && !raise)) {
            audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, raise ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE);
            final int volumeNew = getVolume(context, false, audioManager);
            // custom volume step on Samsung devices (Sound Assistant)
            if (raise && volume == volumeNew) {
                playerView.volumeUpsInRow++;
            } else {
                playerView.volumeUpsInRow = 0;
            }
            if (playerView.volumeUpsInRow > 4 && !isVolumeMin(audioManager)) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE | AudioManager.FLAG_SHOW_UI);
            } else {
                volumeActive = volumeNew != 0;
                // as a percentage, so the number means the same on every device
                playerView.setCustomErrorMessage(volumeActive
                        ? " " + volumePercent(context, audioManager) : "");
            }
        } else {
            if (canBoost && raise && PlayerActivity.boostLevel < BOOST_STEPS)
                PlayerActivity.boostLevel++;
            else if (!raise && PlayerActivity.boostLevel > 0)
                PlayerActivity.boostLevel--;

            playerView.setCustomErrorMessage(" " + boostedPercent());
        }

        playerView.setIconVolume(volumeActive);
        PlayerActivity.applyBoostLevel();
        playerView.setHighlight(PlayerActivity.boostLevel > 0);
        logVolume(PlayerActivity.boostLevel > 0 ? boostedPercent() : volumePercent(context, audioManager),
                PlayerActivity.boostLevel > 0);

        if (clear) {
            playerView.postDelayed(playerView.textClearRunnable, CustomPlayerView.MESSAGE_TIMEOUT_KEY);
        }
    }

    private static int getVolume(final Context context, final boolean max, final AudioManager audioManager) {
        if (Build.VERSION.SDK_INT >= 30 && Build.MANUFACTURER.equalsIgnoreCase("samsung")) {
            try {
                Method method;
                Object result;
                Class<?> clazz = Class.forName("com.samsung.android.media.SemSoundAssistantManager");
                Constructor<?> constructor = clazz.getConstructor(Context.class);
                final Method getMediaVolumeInterval = clazz.getDeclaredMethod("getMediaVolumeInterval");
                result = getMediaVolumeInterval.invoke(constructor.newInstance(context));
                if (result instanceof Integer) {
                    int mediaVolumeInterval = (int) result;
                    if (mediaVolumeInterval < 10) {
                        method = AudioManager.class.getDeclaredMethod("semGetFineVolume", int.class);
                        result = method.invoke(audioManager, AudioManager.STREAM_MUSIC);
                        if (result instanceof Integer) {
                            if (max) {
                                return 150 / mediaVolumeInterval;
                            } else {
                                int fineVolume = (int) result;
                                return fineVolume / mediaVolumeInterval;
                            }
                        }
                    }
                }
            } catch (Exception e) {}
        }
        if (max) {
            return audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        } else {
            return audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        }
    }

    public static void setButtonEnabled(final Context context, final ImageButton button, final boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ?
                        (float) context.getResources().getInteger(R.integer.exo_media_button_opacity_percentage_enabled) / 100 :
                        (float) context.getResources().getInteger(R.integer.exo_media_button_opacity_percentage_disabled) / 100
                );
    }

    public static void showText(final CustomPlayerView playerView, final String text, final long timeout) {
        playerView.removeCallbacks(playerView.textClearRunnable);
        playerView.clearIcon();
        playerView.setCustomErrorMessage(text);
        playerView.postDelayed(playerView.textClearRunnable, timeout);
    }

    public static void showText(final CustomPlayerView playerView, final String text) {
        showText(playerView, text, 1200);
    }

    public enum Orientation {
        LANDSCAPE(0, R.string.video_orientation_landscape),
        PORTRAIT(4, R.string.video_orientation_portrait),
        // SENSOR ignores the system rotation lock on purpose
        SENSOR(3, R.string.video_orientation_sensor);

        public final int value;
        public final int description;

        Orientation(int type, int description) {
            this.value = type;
            this.description = description;
        }

        // by saved value, not ordinal; retired modes map to their nearest equivalent
        public static Orientation fromValue(final int value) {
            switch (value) {
                case 4:
                    return PORTRAIT;
                case 1:
                case 3:
                    return SENSOR;
                default:
                    return LANDSCAPE;
            }
        }
    }

    @SuppressLint("SourceLockedOrientationActivity")
    public static void setOrientation(Activity activity, Orientation orientation) {
        switch (orientation) {
            case PORTRAIT:
                // SENSOR_PORTRAIT so the phone can still be held upside down
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
                break;
            case SENSOR:
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
                break;
            case LANDSCAPE:
            default:
                activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                break;
        }
    }

    public static Orientation getNextOrientation(Orientation orientation) {
        switch (orientation) {
            case LANDSCAPE:
                return Orientation.PORTRAIT;
            case PORTRAIT:
                return Orientation.SENSOR;
            case SENSOR:
            default:
                return Orientation.LANDSCAPE;
        }
    }

    public static boolean isRotated(final Format format) {
        return format.rotationDegrees == 90 || format.rotationDegrees == 270;
    }

    public static boolean isPortrait(final Format format) {
        if (isRotated(format)) {
            return format.width > format.height;
        } else {
            return format.height > format.width;
        }
    }

    public static Rational getRational(final Format format) {
        if (isRotated(format))
            return new Rational(format.height, format.width);
        else
            return new Rational(format.width, format.height);
    }

    public static String formatMilis(long time) {
        final int totalSeconds = Math.abs((int) time / 1000);
        final int seconds = totalSeconds % 60;
        final int minutes = totalSeconds % 3600 / 60;
        final int hours = totalSeconds / 3600;

        return (hours > 0 ? String.format("%d:%02d:%02d", hours, minutes, seconds) : String.format("%02d:%02d", minutes, seconds));
    }

    public static String formatMilisSign(long time) {
        if (time > -1000 && time < 1000)
            return formatMilis(time);
        else
            return (time < 0 ? "−" : "+") + formatMilis(time);
    }

    public static void log(final String text) {
        if (BuildConfig.DEBUG) {
            Log.d("JustPlayer", text);
        }
    }

    public static void setViewMargins(final View view, int marginLeft, int marginTop, int marginRight, int marginBottom) {
        final FrameLayout.LayoutParams layoutParams = (FrameLayout.LayoutParams) view.getLayoutParams();
        layoutParams.setMargins(marginLeft, marginTop, marginRight, marginBottom);
        view.setLayoutParams(layoutParams);
    }

    public static void setViewParams(final View view, int paddingLeft, int paddingTop, int paddingRight, int paddingBottom, int marginLeft, int marginTop, int marginRight, int marginBottom) {
        view.setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom);
        setViewMargins(view, marginLeft, marginTop, marginRight, marginBottom);
    }

    public static boolean isDeletable(final Context context, final Uri uri) {
        try {
            if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
                try (Cursor cursor = context.getContentResolver().query(uri, new String[]{DocumentsContract.Document.COLUMN_FLAGS}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst()) {
                        final int columnIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS);
                        if (columnIndex > -1) {
                            int flags = cursor.getInt(columnIndex);
                            return (flags & DocumentsContract.Document.FLAG_SUPPORTS_DELETE) == DocumentsContract.Document.FLAG_SUPPORTS_DELETE;
                        }
                    }
                }
            } else if (ContentResolver.SCHEME_FILE.equals(uri.getScheme())) {
                if (Build.VERSION.SDK_INT >= 23) {
                    boolean hasPermission = context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            == PackageManager.PERMISSION_GRANTED;
                    if (!hasPermission) {
                        return false;
                    }
                }
                final File file = new File(uri.getSchemeSpecificPart());
                return file.canWrite();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }

    // the same inset at both ends keeps the controls centred
    public static int safeSideInset(final int systemLeft, final int systemRight,
                                    final int cutoutLeft, final int cutoutRight) {
        final int left = Math.max(systemLeft, cutoutLeft);
        final int right = Math.max(systemRight, cutoutRight);
        return Math.max(Math.max(left, right), 0);
    }

    static boolean playbackIsOffline(Context context, Uri uri) {
        if (uri == null || (!isSupportedNetworkUri(uri)
                && !com.brouken.player.network.NetworkProvider.isRemote(uri))) return false;
        final String host = uri.getHost();
        if ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "::1".equals(host) || "[::1]".equals(host)) return false;
        final android.net.ConnectivityManager connectivity =
                context.getSystemService(android.net.ConnectivityManager.class);
        return connectivity != null && connectivity.getActiveNetwork() == null;
    }

    static void showPlaybackConnectionError(android.app.Activity activity, boolean offline) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        showFocused(new android.app.AlertDialog.Builder(activity)
                .setTitle(offline ? R.string.playback_offline : R.string.playback_connection_failed)
                .setMessage(R.string.playback_connection_help)
                .setNegativeButton(android.R.string.cancel, null)
                .create(), android.app.AlertDialog.BUTTON_NEGATIVE);
    }

    static void watchResumeConnection(android.app.Activity activity, Uri uri, android.app.AlertDialog dialog) {
        if (!isSupportedNetworkUri(uri)
                && !com.brouken.player.network.NetworkProvider.isRemote(uri)) return;
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final Runnable check = new Runnable() {
            @Override public void run() {
                if (!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
                if (playbackIsOffline(activity, uri)) {
                    dialog.dismiss();
                    showPlaybackConnectionError(activity, true);
                } else {
                    handler.postDelayed(this, 1000);
                }
            }
        };
        dialog.setOnDismissListener(ignored -> handler.removeCallbacks(check));
        handler.postDelayed(check, 1000);
    }

    public static boolean isSupportedNetworkUri(final Uri uri) {
        if (uri == null)
            return false;
        final String scheme = uri.getScheme();
        if (scheme == null)
            return false;
        return scheme.startsWith("http") || scheme.equals("rtsp");
    }

    public static void showKeyboard(final View field) {
        final android.view.inputmethod.InputMethodManager manager =
                (android.view.inputmethod.InputMethodManager) field.getContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) {
            field.requestFocus();
            manager.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }
    }

    public static boolean isTvBox(Context context) {
        if (Showcase.on(context, Showcase.PREF_TV)) {
            return true;
        }
        final PackageManager pm = context.getPackageManager();

        UiModeManager uiModeManager = (UiModeManager) context.getSystemService(UI_MODE_SERVICE);
        if (uiModeManager.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION) {
            return true;
        }

        if (pm.hasSystemFeature(FEATURE_FIRE_TV)) {
            return true;
        }

        // no Files app (DocumentsUI) means a box, though some boxes ship a stub
        if (!hasSAFChooser(pm)) {
            return true;
        }

        // legacy storage no longer works on Android 11 (level 30)
        if (Build.VERSION.SDK_INT < 30) {
            // some boxes still report a touchscreen
            if (!pm.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN) && !pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                return true;
            }

            if (pm.hasSystemFeature("android.hardware.hdmi.cec")) {
                return true;
            }

            if (Build.MANUFACTURER.equalsIgnoreCase("zidoo")) {
                return true;
            }
        }

        return false;
    }

    public static boolean hasSAFChooser(final PackageManager pm) {
        final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("video/*");
        return intent.resolveActivity(pm) != null;
    }

    public static int normRate(float rate) {
        return (int)(rate * 100f);
    }

    @RequiresApi(api = Build.VERSION_CODES.M)
    static void handleFrameRate(final PlayerActivity activity, float frameRate, boolean play) {
        activity.runOnUiThread(() -> {
            boolean switchingModes = false;

            if (BuildConfig.DEBUG)
                Toast.makeText(activity, "Video frameRate: " + frameRate, Toast.LENGTH_LONG).show();
            log("Video frame rate for matching: " + frameRate);

            if (frameRate > 0) {
                Display display = activity.getWindow().getDecorView().getDisplay();
                if (display == null) {
                    return;
                }
                Display.Mode[] supportedModes = display.getSupportedModes();
                Display.Mode activeMode = display.getMode();

                if (supportedModes.length > 1) {
                    List<Display.Mode> modesHigh = new ArrayList<>();
                    Display.Mode modeTop = activeMode;
                    int modesResolutionCount = 0;

                    for (Display.Mode mode : supportedModes) {
                        if (mode.getPhysicalWidth() == activeMode.getPhysicalWidth() &&
                                mode.getPhysicalHeight() == activeMode.getPhysicalHeight()) {
                            modesResolutionCount++;

                            if (normRate(mode.getRefreshRate()) >= normRate(frameRate))
                                modesHigh.add(mode);

                            if (normRate(mode.getRefreshRate()) > normRate(modeTop.getRefreshRate()))
                                modeTop = mode;
                        }
                    }

                    if (modesResolutionCount > 1) {
                        Display.Mode modeBest = null;
                        String modes = "Available refreshRates:";

                        for (Display.Mode mode : modesHigh) {
                            modes += " " + mode.getRefreshRate();
                            if (normRate(mode.getRefreshRate()) % normRate(frameRate) <= 0.0001f) {
                                if (modeBest == null || normRate(mode.getRefreshRate()) > normRate(modeBest.getRefreshRate())) {
                                    modeBest = mode;
                                }
                            }
                        }

                        Window window = activity.getWindow();
                        WindowManager.LayoutParams layoutParams = window.getAttributes();

                        if (modeBest == null)
                            modeBest = modeTop;

                        switchingModes = !(modeBest.getModeId() == activeMode.getModeId());
                        if (switchingModes) {
                            layoutParams.preferredDisplayModeId = modeBest.getModeId();
                            window.setAttributes(layoutParams);
                        }
                        if (BuildConfig.DEBUG)
                            Toast.makeText(activity, modes + "\n" +
                                    "Video frameRate: " + frameRate + "\n" +
                                    "Current display refreshRate: " + modeBest.getRefreshRate(), Toast.LENGTH_LONG).show();
                    }
                }
            }

            if (!switchingModes) {
                playIfCan(activity, play);
            }
        });
    }

    static void playIfCan(final PlayerActivity activity, boolean play) {
        if (play) {
            if (PlayerActivity.player != null)
                PlayerActivity.player.play();
            if (activity.playerView != null)
                activity.playerView.hideController();
        }
    }

    private static String[] concat(final String[] a, final String[] b) {
        final String[] both = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, both, a.length, b.length);
        return both;
    }

    public static boolean alternativeChooser(PlayerActivity activity, Uri initialUri, boolean video) {
        String startPath;
        if (initialUri != null && (new File(initialUri.getSchemeSpecificPart())).exists()) {
            startPath = initialUri.getSchemeSpecificPart();
        } else {
            startPath = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES).getAbsolutePath();
        }

        final String[] suffixes = video ? concat(supportedExtensionsVideo, supportedExtensionsAudio)
                : supportedExtensionsSubtitle;

        ChooserDialog chooserDialog = new ChooserDialog(activity, R.style.FileChooserStyle_Dark)
                .withStartFile(startPath)
                .withFilter(false, false, suffixes)
                .withChosenListener(new ChooserDialog.Result() {
                    @Override
                    public void onChoosePath(String path, File pathFile) {
                        Uri uri = DocumentFile.fromFile(pathFile).getUri();
                        if (!video) {
                            activity.attachPickedSubtitle(uri);
                            return;
                        }
                        activity.releasePlayer();
                        activity.mPrefs.setPersistent(true);
                        activity.mPrefs.updateMedia(activity, uri, null);
                        activity.searchSubtitles();
                        PlayerActivity.focusPlay = true;
                        activity.initializePlayer();
                    }
                })
                .withOnCancelListener(new DialogInterface.OnCancelListener() {
                    public void onCancel(DialogInterface dialog) {
                        dialog.cancel(); // must stay, though it looks redundant
                    }
                });
        chooserDialog
                .withOnBackPressedListener(dialog -> chooserDialog.goBack())
                .withOnLastBackPressedListener(dialog -> dialog.cancel());
        chooserDialog.build().show();

        return true;
    }

    public static Uri convertToUTF(PlayerActivity activity, Uri subtitleUri) {
        try {
            String scheme = subtitleUri.getScheme();
            if (scheme != null && scheme.toLowerCase().startsWith("http")) {
                List<Uri> urls = new ArrayList<>();
                urls.add(subtitleUri);
                SubtitleFetcher subtitleFetcher = new SubtitleFetcher(activity, urls);
                subtitleFetcher.start();
                return null;
            } else {
                InputStream inputStream = activity.getContentResolver().openInputStream(subtitleUri);
                return convertInputStreamToUTF(activity, subtitleUri, inputStream);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return subtitleUri;
    }

    public static Uri convertInputStreamToUTF(Context context, Uri subtitleUri, InputStream inputStream) {
        return convertInputStreamToUTF(context, subtitleUri, inputStream, false);
    }

    // keepCopy: write a copy even if already UTF-8, and return null on failure
    public static Uri convertInputStreamToUTF(Context context, Uri subtitleUri, InputStream inputStream,
                                              boolean keepCopy) {
        try {
            DecodedInputStreamReader decodedInputStreamReader = Chardet.decode(inputStream, StandardCharsets.UTF_8);
            Charset charset = decodedInputStreamReader.charset();
            if (keepCopy || !StandardCharsets.UTF_8.equals(charset)) {
                // named after the subtitle; a content URI's last segment can be a row id
                final File file = SubtitleFiles.fileFor(context, subtitleUri, null);
                final BufferedReader bufferedReader = new BufferedReader(decodedInputStreamReader);
                final BufferedWriter bufferedWriter = new BufferedWriter(new FileWriter(file));
                char[] buffer = new char[512];
                int num;
                int pass = 0;
                boolean success = true;
                while ((num = bufferedReader.read(buffer)) != -1) {
                    bufferedWriter.write(buffer, 0, num);
                    pass++;
                    if (pass * 512 > 2_000_000) {
                        success = false;
                        break;
                    }
                }
                bufferedWriter.close();
                bufferedReader.close();
                if (success) {
                    subtitleUri = Uri.fromFile(file);
                } else {
                    subtitleUri = null;
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
            if (keepCopy) {
                return null;
            }
        }
        return subtitleUri;
    }

    public static boolean isPiPSupported(Context context) {
        PackageManager packageManager = context.getPackageManager();
        if (BuildConfig.FLAVOR_distribution.equals("amazon") && packageManager.hasSystemFeature(FEATURE_FIRE_TV)) {
            return false;
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    public static Uri getMoviesFolderUri() {
        Uri uri = null;
        if (Build.VERSION.SDK_INT >= 26) {
            final String authority = "com.android.externalstorage.documents";
            final String documentId = "primary:" + Environment.DIRECTORY_MOVIES;
            uri = DocumentsContract.buildDocumentUri(authority, documentId);
        }
        return uri;
    }

    public static boolean isProgressiveContainerUri(final Uri uri) {
        String path = uri.getPath();
        if (path == null) {
            return false;
        }
        path = path.toLowerCase();
        for (String extension : supportedExtensionsVideo) {
            if (path.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    public static String[] getDeviceLanguages() {
        final List<String> locales = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 24) {
            final LocaleList localeList = Resources.getSystem().getConfiguration().getLocales();
            for (int i = 0; i < localeList.size(); i++) {
                locales.add(localeList.get(i).getISO3Language());
            }
        } else {
            final Locale locale = Resources.getSystem().getConfiguration().locale;
            locales.add(locale.getISO3Language());
        }
        return locales.toArray(new String[0]);
    }

    public static ComponentName getSystemComponent(Context context, Intent intent) {
        List<ResolveInfo> resolveInfos = context.getPackageManager().queryIntentActivities(intent, 0);
        if (resolveInfos.size() < 2) {
            return null;
        }
        int systemCount = 0;
        ComponentName componentName = null;
        for (ResolveInfo resolveInfo : resolveInfos) {
            int flags = resolveInfo.activityInfo.applicationInfo.flags;
            boolean system = (flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            if (system) {
                systemCount++;
                componentName = new ComponentName(resolveInfo.activityInfo.packageName, resolveInfo.activityInfo.name);
            }
        }
        if (systemCount == 1) {
            return componentName;
        }
        return null;
    }

    // four times the fitted picture
    public static final float MAX_ZOOM = 4f;

    public static float normalizeScaleFactor(float scaleFactor, float min) {
        return Math.max(min, Math.min(scaleFactor, MAX_ZOOM * Math.max(min, 0.01f)));
    }

    public static boolean isTablet(Context context) {
        return context.getResources().getConfiguration().smallestScreenWidthDp >= 720;
    }

    public static <K, V> void orderByValue(LinkedHashMap<K, V> m, final Comparator<? super V> c) {
        List<Map.Entry<K, V>> entries = new ArrayList<>(m.entrySet());
        Collections.sort(entries, (lhs, rhs) -> c.compare(lhs.getValue(), rhs.getValue()));
        m.clear();
        for(Map.Entry<K, V> e : entries) {
            m.put(e.getKey(), e.getValue());
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.R)
    public static void scanMediaStorage(Context context) {
        StorageManager storageManager = (StorageManager) context.getSystemService(Context.STORAGE_SERVICE);
        List<StorageVolume> storageVolumes = storageManager.getStorageVolumes();
        List<String> storagePaths = new ArrayList<>();
        for (StorageVolume volume : storageVolumes) {
            File directory = volume.getDirectory();
            if (directory != null) {
                storagePaths.add(directory.getAbsolutePath());
            }
        }
        MediaScannerConnection.scanFile(context, storagePaths.toArray(new String[0]), new String[]{"*/*"}, null);
    }

    public static double getFrameRate(Context context, Uri videoUri) {
        MediaExtractor mediaExtractor = new MediaExtractor();
        ArrayList<Long> timestamps = new ArrayList<>();
        double frameRate = Format.NO_VALUE;
        int ignoreSamples = 30;
        try {
            mediaExtractor.setDataSource(context, videoUri, null);
            for (int i = 0; i < mediaExtractor.getTrackCount(); i++) {
                MediaFormat format = mediaExtractor.getTrackFormat(i);
                String mimeType = format.getString(MediaFormat.KEY_MIME);
                if (mimeType != null && mimeType.startsWith("video/")) {
                    mediaExtractor.selectTrack(i);
                    while (timestamps.size() < 350 + ignoreSamples) {
                        long timestamp = mediaExtractor.getSampleTime();
                        if (timestamp < 0) {
                            break;
                        }
                        timestamps.add(timestamp);
                        mediaExtractor.advance();
                    }
                    break;
                }
            }
            Collections.sort(timestamps);
            long totalFrameDuration = 0;
            for (int i = 1; i < (timestamps.size() - ignoreSamples); i++) {
                totalFrameDuration += (timestamps.get(i) - timestamps.get(i - 1));
            }
            if (timestamps.size() > 1) {
                double averageFrameDuration = (double) totalFrameDuration / (timestamps.size() - ignoreSamples - 1);
                frameRate = 1_000_000.0 / averageFrameDuration;
                if (frameRate > 23.95 && frameRate < 23.988) {
                    frameRate = 24000.0 / 1001.0;
                } else if (frameRate > 23.988 && frameRate < 24.1) {
                    frameRate = 24.0;
                } else if (frameRate > 24.9 && frameRate < 25.1) {
                    frameRate = 25.0;
                } else if (frameRate > 29.95 && frameRate < 29.985) {
                    frameRate = 30000.0 / 1001.0;
                } else if (frameRate > 29.985 && frameRate < 30.1) {
                    frameRate = 30.0;
                } else if (frameRate > 49.9f && frameRate < 50.1) {
                    frameRate = 50.0;
                } else if (frameRate > 59.9f && frameRate < 59.97) {
                    frameRate = 60000.0 / 1001.0;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, e);
        } finally {
            mediaExtractor.release();
        }
        return frameRate;
    }

    public static boolean switchFrameRate(final PlayerActivity activity, final Uri uri, final boolean play) {
        // preferredDisplayModeId needs API 23; Media3 also calls setFrameRate on 11+
        if (Build.VERSION.SDK_INT >= 23) {
            if (activity.frameRateSwitchThread != null) {
                activity.frameRateSwitchThread.interrupt();
            }
            activity.frameRateSwitchThread = new Thread(() -> {
                float frameRate = (float) getFrameRate(activity, uri);
                Utils.handleFrameRate(activity, frameRate, play);
            });
            activity.frameRateSwitchThread.start();
            return true;
        } else {
            return false;
        }
    }
    public static void showFocused(final android.app.AlertDialog dialog, final int button) {
        dialog.show();
        // a no-op outside the player or with Classic
        PlayerStyle.dress(dialog);
        final android.widget.Button target = dialog.getButton(button);
        if (target == null) {
            return;
        }
        target.requestFocus();
        // request again once the window has focus, or it lands on the scroll panel
        final android.view.Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        final android.view.ViewTreeObserver observer = window.getDecorView().getViewTreeObserver();
        observer.addOnWindowFocusChangeListener(new android.view.ViewTreeObserver.OnWindowFocusChangeListener() {
            @Override
            public void onWindowFocusChanged(final boolean hasFocus) {
                if (!hasFocus) {
                    return;
                }
                target.requestFocus();
                final android.view.ViewTreeObserver current = target.getViewTreeObserver();
                if (current.isAlive()) {
                    current.removeOnWindowFocusChangeListener(this);
                }
            }
        });
    }

}

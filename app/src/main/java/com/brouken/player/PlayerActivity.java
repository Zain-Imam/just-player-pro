package com.brouken.player;

import static android.content.pm.PackageManager.FEATURE_EXPANDED_PICTURE_IN_PICTURE;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.UriPermission;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.Parcelable;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.Rational;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.accessibility.CaptioningManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.content.ContextCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.exoplayer.SeekParameters;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.extractor.DefaultExtractorsFactory;
import androidx.media3.extractor.text.SubtitleParser;
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory;
import androidx.media3.extractor.ts.TsExtractor;
import androidx.media3.session.MediaSession;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.CaptionStyleCompat;
import androidx.media3.ui.DefaultTimeBar;
import androidx.media3.ui.PlayerControlView;
import androidx.media3.ui.PlayerView;
import androidx.media3.ui.SubtitleView;
import androidx.media3.ui.TimeBar;

import com.brouken.player.dtpv.DoubleTapPlayerView;
import com.brouken.player.dtpv.youtube.YouTubeOverlay;
import com.brouken.player.home.AudioQueue;
import com.brouken.player.home.Library;
import com.brouken.player.osd.OsdSettingsController;
import com.brouken.player.subtitle.CueModifier;
import com.brouken.player.subtitle.parser.EnhancedSubtitleParserFactory;
import com.brouken.player.subtitle.parser.SamiSplit;
import com.brouken.player.render.DelayRenderersFactory;
import com.brouken.player.dovi.DoviConvertingExtractorsFactory;
import com.brouken.player.dovi.DoviDeviceSupport;
import com.brouken.player.dovi.DoviSampleConverter;
import com.brouken.player.online.ApiKeys;
import com.getkeepsafe.taptargetview.TapTarget;
import com.getkeepsafe.taptargetview.TapTargetView;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import kotlin.Unit;

public class PlayerActivity extends Activity {

    // lets a newer player screen close this one; weak so it cannot leak the player
    private static java.lang.ref.WeakReference<PlayerActivity> currentInstance;

    private PlayerListener playerListener;
    private BroadcastReceiver mReceiver;
    private AudioManager mAudioManager;
    private MediaSession mediaSession;
    // one session per id per app: a screen replacing the player must release this
    @Nullable
    private static MediaSession sharedSession;
    private DefaultTrackSelector trackSelector;
    public static LoudnessEnhancer loudnessEnhancer;

    public CustomPlayerView playerView;
    public static Player player;

    // the player this screen built; a newer screen may already own the shared one
    @Nullable
    private Player ownPlayer;
    private com.brouken.player.network.NetworkPlayback networkPlayback;

    private void closeNetworkPlayback() {
        if (networkPlayback != null) {
            networkPlayback.close();
            networkPlayback = null;
        }
    }

    private boolean ownsPlayer() {
        return player != null && player == ownPlayer;
    }

    @Nullable
    private com.brouken.player.engine.EngineUi engineUi;

    @Nullable
    public com.brouken.player.engine.EngineUi engineUi() {
        return ownsPlayer() ? engineUi : null;
    }
    private YouTubeOverlay youTubeOverlay;
    private OsdSettingsController osdSettingsController;
    private com.brouken.player.online.OnlineController onlineController;
    private com.brouken.player.online.OverlayCard overlayCard;
    private com.brouken.player.online.SkipController skipController;
    private Uri skipLoadedFor;
    private boolean mpvFallbackActive;

    private Object mPictureInPictureParamsBuilder;

    public Prefs mPrefs;
    public BrightnessControl mBrightnessControl;
    public static boolean haveMedia;
    private boolean videoLoading;
    public static boolean controllerVisible;
    public static boolean controllerVisibleFully;
    public static Snackbar snackbar;
    private ExoPlaybackException errorToShow;
    public static int boostLevel = 0;

    // swipe volume 0-100, finer than the device's steps; -1 until read
    public static int volumeFinePercent = -1;

    // gain 0-1 within the device step at or above the target; see applyEngineVolume
    public static float fineVolume = 1f;
    private boolean isScaling = false;
    private boolean isScaleStarting = false;
    private float scaleFactor = 1.0f;

    private static final int REQUEST_CHOOSER_VIDEO = 1;
    private static final int REQUEST_CHOOSER_SUBTITLE = 2;
    private static final int REQUEST_CHOOSER_SCOPE_DIR = 10;
    private static final int REQUEST_CHOOSER_VIDEO_MEDIASTORE = 20;
    private static final int REQUEST_CHOOSER_SUBTITLE_MEDIASTORE = 21;
    private static final int REQUEST_SETTINGS = 100;
    public static final int REQUEST_SYSTEM_CAPTIONS = 200;
    // ms; set from the preference by loadControllerTimeout
    public static int CONTROLLER_TIMEOUT = 3500;
    // ignore the saved position this once
    static final String EXTRA_FROM_START = "com.brouken.player.FROM_START";
    // a held key repeats well within this, so the message stays while it is held
    private static final long KEY_SEEK_MESSAGE_FALLBACK_MS = 2_000;

    // seconds, as the preference stores it
    private static final int CONTROLLER_TIMEOUT_DEFAULT = 6;

    // Media3's staged hide after the timeout, measured on device; taken off the front
    private static final int CONTROLS_FADE_MS = 2280;

    static void loadControllerTimeout(final android.content.Context context) {
        final int seconds = androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(context)
                .getInt("controlsTimeoutSeconds", CONTROLLER_TIMEOUT_DEFAULT);
        CONTROLLER_TIMEOUT = Math.max(300, Math.max(1, seconds) * 1000 - CONTROLS_FADE_MS);
    }
    private static final String ACTION_MEDIA_CONTROL = "media_control";
    private static final String EXTRA_CONTROL_TYPE = "control_type";
    private static final int REQUEST_PLAY = 1;
    private static final int REQUEST_PAUSE = 2;
    private static final int CONTROL_TYPE_PLAY = 1;
    private static final int CONTROL_TYPE_PAUSE = 2;

    private CoordinatorLayout coordinatorLayout;
    private TextView titleView;
    private TextView metaView;
    private LinearLayout titleBar;
    private ImageButton buttonOpen;
    private ImageButton buttonBack;
    private ImageButton buttonLock;
    private ImageButton buttonPlayPause;
    private ImageButton buttonAudioTrack;
    private ImageButton buttonPiP;
    private ImageButton buttonAspectRatio;
    private ImageButton buttonRotation;
    private ImageButton exoSettings;
    private ImageButton exoPlayPause;
    private ImageButton subtitleButton;
    private TextView exoDuration;
    private ViewGroup centerControls;
    private LinearLayout cardControls;
    private boolean showRemainingTime;
    
    private String pendingSubtitleLabel;

    @Nullable
    private String subtitleLabelFor(final Uri uri) {
        if (uri == null) {
            return null;
        }
        final SamiSplit.Part part = SamiSplit.partOf(uri);
        if (part != null) {
            return part.name;
        }
        final String known = mPrefs.subtitleLabel(uri);
        if (known != null && !known.trim().isEmpty()) {
            return known.trim();
        }
        return SubtitleNames.label(this, uri, null, null);
    }
    private String appliedAccent;
    // the button strip is built once; a changed setting means rebuilding the screen
    private boolean appliedRepeatToggle;
    // null for the Classic style
    @Nullable
    private PlayerStyle playerStyle;
    private String appliedStyle;
    // the button strip and the seek preview are also set up only when the screen is built
    private String appliedControls;

    private String controlsSetting() {
        return ControlOrder.order(this) + "|" + ControlOrder.hidden(this) + "|" + SeekPreview.mode(this)
                + "|" + ControlOrder.barMode(this);
    }
    @Nullable
    private GlassCapture glassCapture;
    private boolean frostTicking;
    private long frostCopiedAt = C.TIME_UNSET;

    @Nullable
    PlayerStyle playerStyle() {
        return playerStyle;
    }
    private View loadingProgressBar;
    private PlayerControlView controlView;
    private CustomDefaultTimeBar timeBar;

    private boolean restoreOrientationLock;
    private Uri deferredResumeUri;
    private String deferredResumeType;
    private boolean pendingResumeAsk;
    private boolean restorePlayState;
    private boolean restorePlayStateAllowed;
    private boolean play;
    // start the next film loaded; not set when rebuilding around the same one
    private boolean playOnLoad;
    private boolean isScrubbing;
    private boolean scrubbingNoticeable;
    private long scrubbingStart;
    public boolean frameRendered;
    private boolean alive;
    private final AtomicInteger subtitleDelayMs = new AtomicInteger();
    private boolean keptPlayingInBackground;
    private boolean capabilityAsked;
    @Nullable
    private SeekBubble seekBubble;
    @Nullable
    private SeekFrames previews;
    // whole subtitle files for Media3's delay, which needs lines from before the start
    @Nullable
    private com.brouken.player.render.SideloadedCues sideloadedCues;
    @Nullable
    private Uri previewsFor;
    // this drag shows a preview and seeks once, where it ends
    private boolean previewing;
    private long previewAt;
    @Nullable
    private com.brouken.player.net.NetworkSpeed networkSpeed;
    private final AtomicInteger audioDelayMs = new AtomicInteger();
    private final Runnable audioDelayApplyRunnable = this::applyAudioDelay;
    public static boolean focusPlay = false;
    private Uri nextUri;
    // set by the home screen; null for a film handed over by another app
    private String folderOfCurrent;
    private AudioQueue audioQueue;
    private static final String PREF_AUDIO_SHUFFLE = "audioShuffle";
    private boolean endControlsVisible;
    private com.brouken.player.home.Neighbours.Either neighbours =
            com.brouken.player.home.Neighbours.none();
    private Thread neighboursThread;
    private static boolean isTvBox;
    public static boolean locked = false;
    private Thread nextUriThread;
    public Thread frameRateSwitchThread;

    public static boolean restoreControllerTimeout = false;
    public static boolean shortControllerTimeout = false;

    final Rational rationalLimitWide = new Rational(239, 100);
    final Rational rationalLimitTall = new Rational(100, 239);

    static final String API_POSITION = "position";
    static final String API_DURATION = "duration";
    static final String API_RETURN_RESULT = "return_result";
    static final String API_SUBS = "subs";
    static final String API_SUBS_ENABLE = "subs.enable";
    static final String API_SUBS_NAME = "subs.name";
    static final String API_TITLE = "title";
    static final String API_END_BY = "end_by";
    static final String API_HEADERS = "headers";
    static final String API_IMDB = "imdb_id";
    static final String API_TMDB = "tmdb_id";

    private final HashMap<String, String> apiHeaders = new HashMap<>();
    // a website link as yt-dlp resolved it, or found to be a plain stream
    @Nullable
    private com.brouken.player.ytdlp.WebVideo webVideo;
    private boolean retriedWebSource;
    @Nullable private AlertDialog webFailureDialog;
    @Nullable private AlertDialog streamRetryDialog;
    private boolean forceWebLookup;
    @Nullable
    private Uri webDirect;
    @Nullable
    private com.brouken.player.ytdlp.WebLookup webLookup;
    private ImageButton buttonQuality;
    private Uri mpvHlsQualityUri;
    private long mpvHlsBitrate;
    private ImageButton buttonQueue;
    // the YouTube playlist being played through; each video is looked up in its turn
    @Nullable
    private com.brouken.player.ytdlp.WebQueue webQueue;
    @Nullable
    private String queueLoading;
    // set when a playlist moves on by itself, so a video that won't play is passed over too
    private boolean playlistMovedOn;
    boolean apiAccess;
    boolean apiAccessPartial;
    String apiTitle;
    List<MediaItem.SubtitleConfiguration> apiSubs = new ArrayList<>();
    boolean intentReturnResult;
    boolean playbackFinished;

    DisplayManager displayManager;
    DisplayManager.DisplayListener displayListener;
    SubtitleFinder subtitleFinder;

    Runnable barsHider = () -> {
        if (playerView != null && !controllerVisible) {
            Utils.toggleSystemUi(PlayerActivity.this, playerView, false);
        }
    };

    final Object onBackInvokedCallback = createOnBackInvokedCallback();

    // not AppCompat, so before Android 13 the app's language is handed over here
    @Override
    protected void attachBaseContext(final Context base) {
        super.attachBaseContext(base);
        final Configuration language = AppLanguage.override(base);
        if (language != null) {
            applyOverrideConfiguration(language);
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // rotate before super and inflating, or the launch animation glitches
        mPrefs = new Prefs(this);
        mPrefs.onFinished = uri -> markWatchedHere(uri);
        // before setContentView: the player view reads it while being inflated
        loadControllerTimeout(this);
        final Intent launchIntent = playbackLaunchIntent(getIntent());
        // not on the way home: the rotation would land after this screen has closed
        final Uri launchUri = launchIntent == null ? null : launchIntent.getData();
        final boolean recover = (launchUri == null || savedInstanceState != null)
                && PlaybackRecovery.wasInterrupted(this, launchUri == null ? mPrefs.mediaUri : launchUri);
        final boolean toHome = launchIntent == null || recover
                || (savedInstanceState == null && wantsHomeInstead(launchIntent));
        if (!toHome) {
            Utils.setOrientation(this, mPrefs.orientation);
        }
        com.brouken.player.online.SubtitleAddons.seedDefault(this);

        super.onCreate(savedInstanceState);

        // honour "Start on" here too; before setContentView so nothing is drawn
        if (toHome) {
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            if (launchIntent == null) {
                Toast.makeText(this, R.string.open_url_invalid, Toast.LENGTH_SHORT).show();
            }
            finish();
            return;
        }

        Accent.apply(this);
        appliedAccent = Accent.stored(this);
        appliedRepeatToggle = mPrefs.repeatToggle;
        appliedStyle = PlayerStyle.stored(this);
        appliedControls = controlsSetting();
        playerStyle = PlayerStyle.create(this);
        if (Build.VERSION.SDK_INT == 28 && Build.MANUFACTURER.equalsIgnoreCase("xiaomi") &&
                (Build.DEVICE.equalsIgnoreCase("oneday") || Build.DEVICE.equalsIgnoreCase("once"))) {
            setContentView(R.layout.activity_player_textureview);
        } else {
            setContentView(R.layout.activity_player);
        }

        if (Build.VERSION.SDK_INT >= 31) {
            Window window = getWindow();
            if (window != null) {
                window.setDecorFitsSystemWindows(false);
                WindowInsetsController windowInsetsController = window.getInsetsController();
                if (windowInsetsController != null) {
                    // on Android 12 BEHAVIOR_DEFAULT allows system gestures without visible bars
                    windowInsetsController.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_DEFAULT);
                }
            }
        }

        // singleTop allows a second instance; close the previous so two films never play.
        // After recreate() the previous is this screen's own destroyed self, sharing its
        // place in Android's list: finishing it would close the new one
        final PlayerActivity previous = currentInstance == null ? null : currentInstance.get();
        if (previous != null && previous != this && !previous.isFinishing()
                && !previous.isDestroyed()) {
            previous.finish();
        }
        currentInstance = new java.lang.ref.WeakReference<>(this);

        isTvBox = Utils.isTvBox(this);

        if (isTvBox) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        }

        mPrefs.mSharedPreferences.registerOnSharedPreferenceChangeListener(preferenceListener);

        final String action = launchIntent.getAction();

        if ("com.brouken.player.action.SHORTCUT_VIDEOS".equals(action)) {
            openFile(Utils.getMoviesFolderUri());
        } else if (launchIntent.getData() != null) {
            // rebuilt after Android freed memory: carry on where it was, not from the start again
            if (savedInstanceState != null) {
                launchIntent.removeExtra(EXTRA_FROM_START);
            }
            openFromLaunch(launchIntent);
        }

        // a screen rebuilt (a look change, or Android freeing memory) carries on at the same moment;
        // a film another app handed over keeps its place only in memory, which the rebuild loses
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_POSITION)
                && mPrefs.mediaUri != null) {
            mPrefs.updatePosition(savedInstanceState.getLong(STATE_POSITION));
            rebuiltMidFilm = true;
        }

        if (mPrefs.askResume && !rebuiltMidFilm
                && launchIntent.getData() == null
                && !Intent.ACTION_SEND.equals(action)
                && !"com.brouken.player.action.SHORTCUT_VIDEOS".equals(action)
                && mPrefs.mediaUri != null) {
            deferredResumeUri = mPrefs.mediaUri;
            deferredResumeType = mPrefs.mediaType;
            mPrefs.mediaUri = null;
            mPrefs.mediaType = null;
            pendingResumeAsk = true;
        }

        coordinatorLayout = findViewById(R.id.coordinatorLayout);
        // one LTR layout in every language, as video players do; words still read RTL
        coordinatorLayout.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        mAudioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        playerView = findViewById(R.id.video_view);
        exoPlayPause = findViewById(R.id.exo_play_pause);
        exoDuration = findViewById(R.id.exo_duration);
        centerControls = findViewById(R.id.exo_center_controls);
        loadingProgressBar = findViewById(R.id.loading);

        playerView.setShowNextButton(false);
        playerView.setShowPreviousButton(false);
        playerView.setShowFastForwardButton(false);
        playerView.setShowRewindButton(false);

        playerView.setRepeatToggleModes(Player.REPEAT_MODE_ONE);

        playerView.setControllerHideOnTouch(false);
        playerView.setControllerAutoShow(true);

        ((DoubleTapPlayerView) playerView).setDoubleTapEnabled(false);

        timeBar = playerView.findViewById(R.id.exo_progress);
        seekBubble = new SeekBubble(playerView, timeBar, isTvBox);
        timeBar.addListener(new TimeBar.OnScrubListener() {
            @Override
            public void onScrubStart(TimeBar timeBar, long position) {
                if (player == null) {
                    return;
                }
                // before the pause, which would otherwise call the info card up mid-drag
                isScrubbing = true;
                if (overlayCard != null && overlayCard.isShowing()) {
                    Utils.log("Info card hidden for the seek");
                }
                hideOverlayCard();
                restorePlayState = player.isPlaying();
                if (restorePlayState) {
                    player.pause();
                }
                scrubbingNoticeable = false;
                frameRendered = true;
                playerView.setControllerShowTimeoutMs(-1);
                scrubbingStart = player.getCurrentPosition();
                PlayerActivity.this.timeBar.holdBufferedPosition(player.getBufferedPosition());
                previewing = SeekPreview.on(PlayerActivity.this);
                Utils.log("Seek preview: start at " + position + "ms, preview " + previewing);
                if (previewing) {
                    com.brouken.player.engine.SeekPrecision.exact(player);
                    startPreviews();
                } else {
                    seekToKeyframes(SeekParameters.CLOSEST_SYNC);
                }
                reportScrubbing(position);
                holdTimeDuringDrag();
            }

            @Override
            public void onScrubMove(TimeBar timeBar, long position) {
                reportScrubbing(position);
                holdTimeDuringDrag();
            }

            @Override
            public void onScrubStop(TimeBar timeBar, long position, boolean canceled) {
                Utils.log("Seek preview: stop at " + position + "ms, canceled " + canceled);
                playerView.setCustomErrorMessage(null);
                stopPreviewing();
                isScrubbing = false;
                PlayerActivity.this.timeBar.releaseBufferedPosition();
                // the control view listens first, so the drag's seek is already sent
                com.brouken.player.engine.SeekPrecision.exact(player);
                if (restorePlayState) {
                    restorePlayState = false;
                    playerView.setControllerShowTimeoutMs(PlayerActivity.CONTROLLER_TIMEOUT);
                    if (player != null) {
                        player.setPlayWhenReady(true);
                    }
                } else {
                    scheduleOverlayReturn();
                }
            }
        });

        buttonPlayPause = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonPlayPause.setId(R.id.bottom_play_pause);
        if (isTvBox) {
            timeBar.getLayoutParams().height += Utils.dpToPx(8);
            timeBar.setNextFocusDownId(R.id.bottom_play_pause);
            buttonPlayPause.setNextFocusUpId(R.id.exo_progress);
        }
        buttonPlayPause.setContentDescription(getString(R.string.exo_controls_play_description));
        buttonPlayPause.setOnClickListener(view -> {
            if (player == null) {
                return;
            }
            if (player.isPlaying()) {
                player.pause();
            } else {
                // a bare play() at the end does nothing on Media3; this restarts it
                androidx.media3.common.util.Util.handlePlayButtonAction(player);
            }
            updateButtonPlayPause();
            resetHideCallbacks();
        });
        updateButtonPlayPause();

        buttonOpen = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonOpen.setImageResource(R.drawable.ic_folder_open_24dp);
        buttonOpen.setId(View.generateViewId());
        buttonOpen.setContentDescription(getString(R.string.button_open));

        buttonOpen.setOnClickListener(view -> {
            hideOverlayCard();
            OpenMenu.show(this);
        });

        buttonOpen.setOnLongClickListener(view -> {
            final Runnable loadFile = this::openSubtitleFilePicker;
            if (onlineController != null && onlineController.isConfigured()) {
                OpenMenu.showSubtitleSources(this, loadFile, this::searchOnlineSubtitles,
                        this::reIdentifyOnline,
                        onlineController.remembered(mPrefs.mediaUri) != null);
            } else {
                loadFile.run();
            }
            return true;
        });

        if (Utils.isPiPSupported(this)) {
            mPictureInPictureParamsBuilder = new PictureInPictureParams.Builder();
            boolean success = updatePictureInPictureActions(R.drawable.ic_play_arrow_24dp, R.string.exo_controls_play_description, CONTROL_TYPE_PLAY, REQUEST_PLAY);

            if (success) {
                buttonPiP = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
                buttonPiP.setContentDescription(getString(R.string.button_pip));
                buttonPiP.setImageResource(R.drawable.ic_picture_in_picture_alt_24dp);

                buttonPiP.setOnClickListener(view -> enterPiP());
            }
        }

        updateClock();

        buttonAspectRatio = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonAspectRatio.setId(Integer.MAX_VALUE - 100);
        buttonAspectRatio.setContentDescription(getString(R.string.button_crop));
        updatebuttonAspectRatioIcon();
        buttonAspectRatio.setOnClickListener(view -> {
            if (engineUi() != null) {
                engineUi().setZoom(1f);
            } else {
                playerView.setScale(1.f);
            }
            playerView.resetPan();
            aspectStep = (aspectStep + 1) % aspectSteps();
            applyAspectStep(true);
            updatebuttonAspectRatioIcon();
            resetHideCallbacks();
        });
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            buttonAspectRatio.setOnLongClickListener(v -> {
                showShapeSheet();
                return true;
            });
        }
        buttonRotation = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonRotation.setContentDescription(getString(R.string.button_rotate));
        updateButtonRotation();
        buttonRotation.setOnClickListener(view -> {
            mPrefs.orientation = Utils.getNextOrientation(mPrefs.orientation);
            Utils.setOrientation(PlayerActivity.this, mPrefs.orientation);
            updateButtonRotation();
            Utils.showText(playerView, getString(mPrefs.orientation.description), 2500);
            resetHideCallbacks();
        });

        buttonLock = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonLock.setContentDescription(getString(R.string.button_lock));
        buttonLock.setImageResource(R.drawable.ic_lock_open_24dp);
        buttonLock.setOnClickListener(view -> {
            hideOverlayCard();
            locked = !locked;
            ((CustomPlayerView) playerView).setIconLock(locked);
            updateButtonLock();
            if (locked) {
                playerView.hideController();
            } else {
                resetHideCallbacks();
            }
        });

        final int titleViewPaddingHorizontal = Utils.dpToPx(14);
        final int titleViewPaddingVertical = getResources().getDimensionPixelOffset(R.dimen.exo_styled_bottom_bar_time_padding);
        FrameLayout centerView = playerView.findViewById(R.id.exo_controls_background);
        titleBar = new LinearLayout(this);
        titleBar.setOrientation(LinearLayout.HORIZONTAL);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        titleBar.setBackgroundResource(R.color.ui_controls_background);
        titleBar.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        titleBar.setPadding(titleViewPaddingHorizontal, titleViewPaddingVertical, titleViewPaddingHorizontal, titleViewPaddingVertical);
        titleBar.setVisibility(View.GONE);

        // leaves directly; the Back path would only hide the controls first
        buttonBack = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonBack.setImageResource(R.drawable.ic_arrow_back_24dp);
        buttonBack.setId(View.generateViewId());
        buttonBack.setContentDescription(getString(R.string.button_back));
        buttonBack.setOnClickListener(view -> leavePlayer());
        titleBar.addView(buttonBack);

        final LinearLayout titleColumn = new LinearLayout(this);
        titleColumn.setOrientation(LinearLayout.VERTICAL);
        titleColumn.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        titleView = new TextView(this);
        titleView.setTextColor(Color.WHITE);
        titleView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        // the layout is forced LTR, but a title reads in its own direction
        titleView.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        // a remote reaches it and holds OK to share, as a finger holds it
        if (isTvBox) {
            titleView.setFocusable(true);
            final TypedValue ripple = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
            titleView.setBackgroundResource(ripple.resourceId);
        }
        titleColumn.addView(titleView);

        metaView = new TextView(this);
        metaView.setTextColor(0xB3FFFFFF);
        metaView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        metaView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        metaView.setMaxLines(1);
        metaView.setEllipsize(TextUtils.TruncateAt.END);
        // sizes and codecs: 1920×1080 must not turn into 1080×1920 in Arabic
        metaView.setTextDirection(View.TEXT_DIRECTION_LTR);
        metaView.setVisibility(View.GONE);
        titleColumn.addView(metaView);

        titleBar.addView(titleColumn);

        // the film's own lettering between the title and the clock, when known
        titleLogoView = new ImageView(this);
        titleLogoView.setAdjustViewBounds(true);
        titleLogoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        titleLogoView.setMaxHeight(Utils.dpToPx(isTvBox ? 40 : 44));
        titleLogoView.setMaxWidth(Utils.dpToPx(isTvBox ? 260 : 220));
        final LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        logoParams.setMarginStart(Utils.dpToPx(12));
        titleLogoView.setLayoutParams(logoParams);
        titleLogoView.setVisibility(View.GONE);
        titleLogoView.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        titleBar.addView(titleLogoView);

        centerView.addView(titleBar);

        titleView.setOnClickListener(view -> sharePlaybackTitle());
        titleView.setOnLongClickListener(view -> sharePlaybackTitle());

        if (Build.VERSION.SDK_INT >= 35) {
            getWindow().setNavigationBarContrastEnforced(false);
        }

        controlView = playerView.findViewById(R.id.exo_controller);
        controlView.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            if (windowInsets != null) {
                if (Build.VERSION.SDK_INT >= 31) {
                    boolean visibleBars = windowInsets.isVisible(WindowInsets.Type.statusBars());
                    if (visibleBars && !controllerVisible) {
                        playerView.postDelayed(barsHider, 2500);
                    } else {
                        playerView.removeCallbacks(barsHider);
                    }
                }

                // both ends get the larger side inset so the rows stay symmetric
                final int cutoutLeft;
                final int cutoutRight;
                if (Build.VERSION.SDK_INT >= 28 && windowInsets.getDisplayCutout() != null) {
                    cutoutLeft = windowInsets.getDisplayCutout().getSafeInsetLeft();
                    cutoutRight = windowInsets.getDisplayCutout().getSafeInsetRight();
                } else {
                    cutoutLeft = 0;
                    cutoutRight = 0;
                }

                final int side = Utils.safeSideInset(
                        windowInsets.getSystemWindowInsetLeft(),
                        windowInsets.getSystemWindowInsetRight(),
                        cutoutLeft, cutoutRight);

                int bottomBarPaddingBottom = 0;
                int progressBarMarginBottom = 0;

                if (Build.VERSION.SDK_INT >= 35) {
                    final View exoTop = findViewById(R.id.exo_top);
                    exoTop.getLayoutParams().height = windowInsets.getSystemWindowInsetTop();
                    Utils.setViewMargins(exoTop, 0, 0, 0, 0);

                    final FrameLayout exoBottomBar = findViewById(R.id.exo_bottom_bar);
                    ViewGroup.LayoutParams params = exoBottomBar.getLayoutParams();
                    params.height = getResources().getDimensionPixelSize(R.dimen.exo_styled_bottom_bar_height) + windowInsets.getSystemWindowInsetBottom();
                    exoBottomBar.setLayoutParams(params);

                    // no side spacers, so the bottom bar lines up with the seek bar
                    findViewById(R.id.exo_left).getLayoutParams().width = 0;
                    findViewById(R.id.exo_right).getLayoutParams().width = 0;

                    bottomBarPaddingBottom = windowInsets.getSystemWindowInsetBottom();
                    progressBarMarginBottom = windowInsets.getSystemWindowInsetBottom();
                } else {
                    view.setPadding(0, windowInsets.getSystemWindowInsetTop(), 0, windowInsets.getSystemWindowInsetBottom());
                }

                Utils.setViewParams(titleBar, side + titleViewPaddingHorizontal, titleViewPaddingVertical, side + titleViewPaddingHorizontal, titleViewPaddingVertical,
                        0, windowInsets.getSystemWindowInsetTop(), 0, 0);

                // measured with the bars' room even while hidden, so the clock doesn't jump
                final int stableTop;
                final int stableSide;
                if (Build.VERSION.SDK_INT >= 30) {
                    final android.graphics.Insets bars =
                            windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars());
                    stableTop = bars.top;
                    stableSide = Utils.safeSideInset(bars.left, bars.right, cutoutLeft, cutoutRight);
                } else {
                    stableTop = windowInsets.getStableInsetTop();
                    stableSide = Utils.safeSideInset(windowInsets.getStableInsetLeft(),
                            windowInsets.getStableInsetRight(), cutoutLeft, cutoutRight);
                }
                final int cutoutTop = Build.VERSION.SDK_INT >= 28 && windowInsets.getDisplayCutout() != null
                        ? windowInsets.getDisplayCutout().getSafeInsetTop() : 0;
                clockTop = (Utils.hideStatusBar(this) ? cutoutTop : stableTop)
                        + titleViewPaddingVertical + Utils.dpToPx(4);
                clockEnd = stableSide + titleViewPaddingHorizontal;
                placeClock();

                Utils.setViewParams(findViewById(R.id.exo_bottom_bar), side, 0, side, bottomBarPaddingBottom,
                        0, 0, 0, 0);

                final int focusRoom = isTvBox ? Utils.dpToPx(8) : 0;
                Utils.setViewParams(timeBar, side, 0, side, focusRoom,
                        0, 0, 0, getResources().getDimensionPixelSize(R.dimen.exo_styled_progress_margin_bottom)
                                + progressBarMarginBottom - focusRoom);

                if (playerStyle != null) {
                    playerStyle.placeBars(titleBar, findViewById(R.id.exo_bottom_bar),
                            findViewById(R.id.exo_progress), side,
                            windowInsets.getSystemWindowInsetTop(), bottomBarPaddingBottom);
                }

                Utils.setViewMargins(findViewById(R.id.exo_error_message), 0, windowInsets.getSystemWindowInsetTop() / 2, 0, getResources().getDimensionPixelSize(R.dimen.exo_error_message_margin_bottom) + windowInsets.getSystemWindowInsetBottom() / 2);

                windowInsets.consumeSystemWindowInsets();
            }
            return windowInsets;
        });

        osdSettingsController = new OsdSettingsController(this);
        onlineController = new com.brouken.player.online.OnlineController(this,
                new com.brouken.player.online.OnlineController.Host() {
                    @Override
                    public Uri mediaUri() {
                        return mPrefs.mediaUri;
                    }

                    @Override
                    public String mediaName() {
                        // the launching app's title beats a name taken from the URL
                        if (apiTitle != null && !apiTitle.trim().isEmpty()) {
                            return apiTitle.trim();
                        }
                        return mPrefs.mediaUri == null
                                ? null
                                : Utils.getFileName(PlayerActivity.this, mPrefs.mediaUri, true);
                    }

                    @Override
                    public void loadSubtitle(Uri uri, String label) {
                        attachSubtitle(uri, label);
                    }

                    @Override
                    public String launchTitle() {
                        return apiTitle;
                    }

                    @Override
                    public String launchImdbId() {
                        return apiImdbId;
                    }

                    @Override
                    public String fileName() {
                        return mPrefs.mediaUri == null
                                ? null
                                : Utils.getFileName(PlayerActivity.this, mPrefs.mediaUri, true);
                    }

                    @NonNull
                    @Override
                    public java.util.List<String> folders() {
                        return foldersOf(mPrefs.mediaUri);
                    }

                    @Override
                    public double durationSeconds() {
                        if (player == null || player.getDuration() == C.TIME_UNSET) {
                            return 0;
                        }
                        return player.getDuration() / 1000.0;
                    }
                });

        timeBar.setAdMarkerColor(Color.argb(0x00, 0xFF, 0xFF, 0xFF));
        timeBar.setPlayedAdMarkerColor(Color.argb(0x98, 0xFF, 0xFF, 0xFF));

        try {
            CustomDefaultTrackNameProvider customDefaultTrackNameProvider = new CustomDefaultTrackNameProvider(getResources());
            final Field field = PlayerControlView.class.getDeclaredField("trackNameProvider");
            field.setAccessible(true);
            field.set(controlView, customDefaultTrackNameProvider);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            e.printStackTrace();
        }

        findViewById(R.id.delete).setOnClickListener(view -> askDeleteMedia());

        findViewById(R.id.next).setOnClickListener(view -> {
            if (neighbours.next != null) {
                playInFolder(neighbours.next);
            } else if (!isTvBox && mPrefs.askScope) {
                askForScope(false, true);
            } else {
                skipToNext();
            }
        });

        final View previousButton = findViewById(R.id.prev);
        previousButton.setContentDescription(getString(R.string.button_previous));
        findViewById(R.id.next).setContentDescription(getString(R.string.button_next));
        previousButton.setOnClickListener(view -> {
            if (neighbours.previous != null) {
                playInFolder(neighbours.previous);
            }
        });
        exoPlayPause.setOnClickListener(view -> dispatchPlayPause());

        // prevent double tap actions in the controller
        findViewById(R.id.exo_bottom_bar).setOnTouchListener((v, event) -> true);

        playerListener = new PlayerListener();

        if (!isTvBox) {
            mBrightnessControl = new BrightnessControl(this);
            if (mPrefs.brightness >= 0) {
                mBrightnessControl.setLevel(mPrefs.brightness);
            }
            playerView.setBrightnessControl(mBrightnessControl);
        }

        final LinearLayout exoBasicControls = playerView.findViewById(R.id.exo_basic_controls);
        final ImageButton exoSubtitle = exoBasicControls.findViewById(R.id.exo_subtitle);
        exoBasicControls.removeView(exoSubtitle);

        buttonAudioTrack = exoBasicControls.findViewById(R.id.audio_track);
        exoBasicControls.removeView(buttonAudioTrack);
        buttonAudioTrack.setOnClickListener(view -> showAudioMenu());

        final ImageButton buttonShuffle = exoBasicControls.findViewById(R.id.audio_shuffle);
        exoBasicControls.removeView(buttonShuffle);
        buttonShuffle.setOnClickListener(view -> {
            if (audioQueue != null && audioQueue.canShuffle()) {
                final boolean shuffle = !audioQueue.shuffled();
                audioQueue.setShuffle(shuffle, mPrefs.mediaUri);
                mPrefs.mSharedPreferences.edit().putBoolean(PREF_AUDIO_SHUFFLE, shuffle).apply();
                setNeighbours(audioQueue.around(mPrefs.mediaUri));
                resetHideCallbacks();
            }
        });

        buttonQuality = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonQuality.setId(R.id.playback_quality);
        buttonQuality.setImageResource(ControlOrder.icon(ControlOrder.QUALITY));
        buttonQuality.setContentDescription(getString(R.string.controls_name_quality));
        buttonQuality.setOnClickListener(view -> showQualityMenu());
        buttonQuality.setVisibility(View.GONE);

        buttonQueue = new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
        buttonQueue.setId(Integer.MAX_VALUE - 102);
        buttonQueue.setImageResource(ControlOrder.icon(ControlOrder.QUEUE));
        buttonQueue.setContentDescription(getString(R.string.controls_name_queue));
        buttonQueue.setOnClickListener(view -> showQueueMenu());
        buttonQueue.setVisibility(View.GONE);

        exoSettings = exoBasicControls.findViewById(R.id.exo_settings);
        exoBasicControls.removeView(exoSettings);
        final ImageButton exoRepeat = exoBasicControls.findViewById(R.id.exo_repeat_toggle);
        exoBasicControls.removeView(exoRepeat);

        exoSettings.setOnClickListener(view -> osdSettingsController.showPlayerSettings());

        exoSettings.setOnLongClickListener(view -> {
            openSettingsScreen();
            return true;
        });

        exoSubtitle.setOnClickListener(v -> showSubtitleMenu());
        subtitleButton = exoSubtitle;

        exoSubtitle.setOnLongClickListener(v -> {
            osdSettingsController.showSubtitleSettings();
            return true;
        });

        updateButtons(false);

        final HorizontalScrollView horizontalScrollView = (HorizontalScrollView) getLayoutInflater().inflate(R.layout.controls, null);
        final LinearLayout controls = horizontalScrollView.findViewById(R.id.controls);

        final LinearLayout exoTime = playerView.findViewById(R.id.exo_time);
        if (exoTime != null) {
            exoTime.setGravity(Gravity.CENTER_VERTICAL);
            exoTime.addView(buttonPlayPause, 0);
        } else {
            controls.addView(buttonPlayPause);
        }

        // a button hidden or switched off under the remote's focus (a reload, the spinner)
        // hands focus to the first one, the Back arrow; play/pause is where it belongs
        playerView.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (oldFocus == null || oldFocus == newFocus || playerView.isInTouchMode()
                    || android.os.SystemClock.uptimeMillis() - lastKeyAt < 700) {
                return;
            }
            if (oldFocus.isShown() && oldFocus.isEnabled()) {
                return;
            }
            if (newFocus == buttonPlayPause || newFocus == exoPlayPause) {
                return;
            }
            focusPlayButton();
        });

        if (exoTime != null) {
            cardControls = new LinearLayout(this);
            cardControls.setOrientation(LinearLayout.HORIZONTAL);
            cardControls.setGravity(Gravity.CENTER_VERTICAL);
            cardControls.setVisibility(View.GONE);
            exoTime.addView(cardControls, 1);
        }

        final View timeText = playerView.findViewById(R.id.time_text);
        if (timeText != null) {
            timeText.setClickable(true);
            timeText.setFocusable(true);
            final android.util.TypedValue highlight = new android.util.TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, highlight, true);
            timeText.setBackgroundResource(highlight.resourceId);
            timeText.setOnClickListener(view -> {
                showRemainingTime = !showRemainingTime;
                startDurationTicker();
                updateDurationText();
                resetHideCallbacks();
            });
        }
        for (final String key : ControlOrder.order(this)) {
            if (ControlOrder.hidden(this).contains(key)) {
                continue;
            }
            switch (key) {
                case ControlOrder.OPEN:     controls.addView(buttonOpen); break;
                case ControlOrder.SUBTITLE: controls.addView(exoSubtitle); break;
                case ControlOrder.AUDIO:    controls.addView(buttonAudioTrack); break;
                case ControlOrder.SHUFFLE:  controls.addView(buttonShuffle); break;
                case ControlOrder.QUALITY:  controls.addView(buttonQuality); break;
                case ControlOrder.QUEUE:    controls.addView(buttonQueue); break;
                case ControlOrder.ASPECT:   controls.addView(buttonAspectRatio); break;
                case ControlOrder.SETTINGS: controls.addView(exoSettings); break;
                case ControlOrder.LOCK:     controls.addView(buttonLock); break;
                case ControlOrder.ROTATE:
                    if (!isTvBox) {
                        controls.addView(buttonRotation);
                    }
                    break;
                case ControlOrder.PIP:
                    if (Utils.isPiPSupported(this) && buttonPiP != null) {
                        controls.addView(buttonPiP);
                    }
                    break;
                case ControlOrder.REPEAT:
                    if (mPrefs.repeatToggle) {
                        controls.addView(exoRepeat);
                    }
                    break;
                default:
                    break;
            }
        }

        horizontalScrollView.setHorizontalFadingEdgeEnabled(true);
        horizontalScrollView.setFadingEdgeLength(Utils.dpToPx(24));
        horizontalScrollView.setFillViewport(true);

        exoBasicControls.addView(horizontalScrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        controls.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        ControlBar.attach(playerView, this::resetHideCallbacks);
        updateSkipButtons();

        if (playerStyle != null) {
            playerStyle.dressController(playerView, titleBar, titleView, metaView,
                    buttonBack, buttonPlayPause);
            final View message = playerView.findViewById(R.id.exo_error_message);
            if (message instanceof TextView) {
                playerStyle.dressMessage((TextView) message);
            }
            final View loading = playerView.findViewById(R.id.loading);
            if (loading instanceof ViewGroup) {
                playerStyle.dressLoading((ViewGroup) loading);
            }
            final View bubble = playerView.findViewById(R.id.seek_bubble);
            if (bubble != null) {
                playerStyle.dressSeekBubble(bubble);
            }
        }
        playerView.setControllerVisibilityListener(new PlayerView.ControllerVisibilityListener() {
            @Override
            public void onVisibilityChanged(int visibility) {
                controllerVisible = visibility == View.VISIBLE;
                if (corner != null) {
                    corner.setControlsShown(controllerVisible);
                }
                if (BuildConfig.DEBUG) {
                    Utils.log("Controls " + (controllerVisible ? "shown" : "hidden")
                            + " (timeout " + CONTROLLER_TIMEOUT + "ms)");
                }

                controllerVisibleFully = playerView.isControllerFullyVisible();

                if (overlayCard != null && overlayCard.isShowing()) {
                    setCardControlsVisible(true);
                }
                keepSubtitleButtonEnabled();
                // after layout, so the bars are measured where they settle
                coordinatorLayout.post(() -> liftSubtitlesForControls(controllerVisible));
                if (controllerVisible) {
                    startDurationTicker();
                    updateMetaLine();
                    startMetaTicking();
                    wakeFrost();
                } else {
                    playerView.removeCallbacks(durationTicker);
                    stopMetaTicking();
                    if (skipController != null) {
                        skipController.reclaimFocus();
                    }
                }


                if (PlayerActivity.restoreControllerTimeout) {
                    restoreControllerTimeout = false;
                    if (player == null || !player.isPlaying()) {
                        playerView.setControllerShowTimeoutMs(-1);
                    } else {
                        playerView.setControllerShowTimeoutMs(PlayerActivity.CONTROLLER_TIMEOUT);
                    }
                }

                Utils.toggleSystemUi(PlayerActivity.this, playerView, visibility == View.VISIBLE);
                if (visibility == View.VISIBLE) {
                    // D-pad focus resets to the first bottom button, so move it to play/pause
                    final View focusTarget =
                            buttonPlayPause != null && buttonPlayPause.getVisibility() == View.VISIBLE
                                    ? buttonPlayPause
                                    : (exoPlayPause != null && exoPlayPause.isEnabled()
                                            ? exoPlayPause : buttonPlayPause);
                    if (focusTarget != null) {
                        focusTarget.requestFocus();
                    }
                }

                if (controllerVisible && playerView.isControllerFullyVisible()) {
                    if (errorToShow != null) {
                        showError(errorToShow);
                        errorToShow = null;
                    }
                }
            }
        });

        youTubeOverlay = findViewById(R.id.youtube_overlay);
        if (playerStyle != null) {
            playerStyle.dressDoubleTap(youTubeOverlay);
        }
        youTubeOverlay.seekSeconds(mPrefs.doubleTapSeekSeconds);

        youTubeOverlay.performListener(new YouTubeOverlay.PerformListener() {
            @Override
            public void onAnimationStart() {
                youTubeOverlay.setAlpha(1.0f);
                youTubeOverlay.setVisibility(View.VISIBLE);
                hideOverlayCardForNow();
            }

            @Override
            public void onAnimationEnd() {
                youTubeOverlay.animate()
                        .alpha(0.0f)
                        .setDuration(300)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override
                            public void onAnimationEnd(Animator animation) {
                                youTubeOverlay.setVisibility(View.GONE);
                                youTubeOverlay.setAlpha(1.0f);
                            }
                        });
            }
        });

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (useMediaStore()) {
                Utils.scanMediaStorage(this);
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_SYSTEM_NAVIGATION_OBSERVER,
                    () -> restorePlayStateAllowed = false
            );
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::onBackPressed
            );
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        if (playerView == null) return;
        alive = true;
        PlaybackService.stop(this);
        if (corner != null) {
            corner.onStart();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerBackHandling(true);
        }
        updateSubtitleStyle(this);
        playerView.removeCallbacks(barsHider);
        Utils.toggleSystemUi(this, playerView, controllerVisible);
        if (keptPlayingInBackground && player != null) {
            // still playing; rebuilding would restart it from the saved position
            keptPlayingInBackground = false;
        } else if (keptPlayerForSettings && player != null) {
            // decided in onResume: the settings result may arrive after onStart
        } else {
            keptPlayingInBackground = false;
            keptPlayerForSettings = false;
            initializePlayer();
        }
        updateButtonRotation();

        // after the player exists, so the dialog is not over a blank window
        if (pendingResumeAsk) {
            pendingResumeAsk = false;
            askResumeLastVideo();
        }
    }

    // the time under the bar stays where the film is until the drag lands; the bubble shows
    // the target. The control view, which listens first, has just set it to the target
    private final StringBuilder dragTimeBuilder = new StringBuilder();
    private final java.util.Formatter dragTimeFormatter =
            new java.util.Formatter(dragTimeBuilder, java.util.Locale.getDefault());

    private void holdTimeDuringDrag() {
        final TextView position = playerView.findViewById(R.id.exo_position);
        if (position != null) {
            position.setText(androidx.media3.common.util.Util.getStringForTime(
                    dragTimeBuilder, dragTimeFormatter, Math.max(0, scrubbingStart)));
        }
    }

    private static final long ASK_FROM_MS = 10_000;
    private boolean askWhereToStart;
    private AlertDialog startPositionDialog;

    private void askWhereToStart(final long position) {
        final Player asked = player;
        final Uri uri = mPrefs.mediaUri;
        if (Utils.playbackIsOffline(this, uri)) {
            Utils.showPlaybackConnectionError(this, true);
            return;
        }
        final String name = apiTitle != null ? apiTitle : rememberedName(mPrefs.mediaUri);
        startPositionDialog = new AlertDialog.Builder(this)
                .setTitle(name)
                .setNegativeButton(R.string.film_play_start, (dialog, which) -> {
                    if (player == asked && player != null && canOpenPlayback(uri)) {
                        player.seekTo(0);
                        player.play();
                    }
                })
                .setPositiveButton(getString(R.string.film_resume, Utils.formatMilis(position)), (dialog, which) -> {
                    if (player == asked && player != null && canOpenPlayback(uri)) {
                        player.play();
                    }
                })
                .create();
        Utils.showFocused(startPositionDialog, AlertDialog.BUTTON_POSITIVE);
        Utils.watchResumeConnection(this, uri, startPositionDialog);
    }

    private boolean canOpenPlayback(Uri uri) {
        if (!Utils.playbackIsOffline(this, uri)) return true;
        Utils.showPlaybackConnectionError(this, true);
        return false;
    }

    private void askResumeLastVideo() {
        if (deferredResumeUri == null) {
            return;
        }
        final Uri uri = deferredResumeUri;
        final String type = deferredResumeType;
        deferredResumeUri = null;
        deferredResumeType = null;

        if (!canOpenPlayback(uri)) return;
        final AlertDialog resume = new AlertDialog.Builder(this)
                .setTitle(R.string.resume_title)
                .setMessage(rememberedName(uri))
                .setNegativeButton(R.string.resume_decline, null)
                .setPositiveButton(R.string.resume_accept, (dialog, which) -> playMedia(uri, type))
                .create();
        Utils.showFocused(resume, AlertDialog.BUTTON_POSITIVE);
        Utils.watchResumeConnection(this, uri, resume);
    }

    private String rememberedName(final Uri uri) {
        final String fromHistory = History.nameFor(
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this), uri);
        if (fromHistory != null && !fromHistory.isEmpty()) {
            return fromHistory;
        }
        return Utils.getFileName(this, uri, true);
    }

    @Override
    public void onResume() {
        super.onResume();
        restorePlayStateAllowed = true;
        // again here: on Android 12+ a TV can restyle between onStart and onResume
        updateSubtitleStyle(this);

        // the settings result is delivered just before onResume
        if (keptPlayerForSettings && player != null) {
            keptPlayerForSettings = false;
            if (settingsWantARebuild) {
                settingsWantARebuild = false;
                resumeAfterSettings = false;
                rebuildPlayer();
            } else if (resumeAfterSettings) {
                resumeAfterSettings = false;
                player.play();
            }
        }
        addPreparedSami();
    }

    @Override
    protected void onPause() {
        super.onPause();
        savePlayer();
    }

    @Override
    public void onStop() {
        super.onStop();
        if (playerView == null) return;
        alive = false;
        if (corner != null) {
            corner.onStop();
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerBackHandling(false);
        }
        if (Build.VERSION.SDK_INT >= 31) {
            playerView.removeCallbacks(barsHider);
        }
        playerView.setCustomErrorMessage(null);
        // no picture until the screen is back; drawing it restarts the copies
        stopFrost();

        // background audio; the picture stops by itself once the window is gone
        if (keepPlayingInBackground()) {
            keptPlayingInBackground = true;
            savePlayer();
            showSessionDetails();
            PlaybackService.start(this, mediaSession, getTaskId());
            return;
        }
        keptPlayingInBackground = false;

        if (keptPlayerForSettings && player != null) {
            resumeAfterSettings = player.isPlaying();
            if (resumeAfterSettings) {
                player.pause();
            }
            savePlayer();
            return;
        }

        releasePlayer(false);
    }

    // what the notification and lock screen show besides the engine's own title
    @Nullable
    private SessionPlayer sessionPlayer;

    // the picture is the poster, the site's thumbnail, or for a file on the device the frame where it is
    private void showSessionDetails() {
        final SessionPlayer target = sessionPlayer;
        final Uri uri = mPrefs.mediaUri;
        if (target == null || uri == null || player == null) {
            return;
        }
        final com.brouken.player.online.Identity identity =
                onlineController == null ? null : onlineController.remembered(uri);
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(uri);
        final MediaMetadata.Builder details = new MediaMetadata.Builder();
        String picture = null;
        if (identity != null) {
            final String code = identity.episodeCode();
            final String line = code == null ? identity.year
                    : identity.episodeTitle == null || identity.episodeTitle.isEmpty()
                    ? code : code + " · " + identity.episodeTitle;
            details.setTitle(identity.title).setDisplayTitle(identity.title).setArtist(line).setSubtitle(line);
            picture = com.brouken.player.online.Posters.url(identity.posterPath);
        } else if (web != null && web.page.getHost() != null) {
            final String site = web.page.getHost().replaceFirst("^(www|m)\\.", "");
            details.setArtist(site).setSubtitle(site);
            picture = web.thumbnail;
        }
        final MediaMetadata text = details.build();
        target.setDetails(text);
        final String address = picture;
        final boolean fromFile = picture == null && web == null && !Utils.isSupportedNetworkUri(uri)
                && !com.brouken.player.network.NetworkProvider.isRemote(uri);
        final long positionMs = player.getCurrentPosition();
        final Context app = getApplicationContext();
        new Thread(Background.safely(() -> {
            final byte[] bytes = address != null ? com.brouken.player.online.Posters.fetch(address)
                    : fromFile ? frameAt(app, uri, positionMs) : null;
            if (bytes != null) {
                coordinatorLayout.post(() -> {
                    if (sessionPlayer == target) {
                        target.setDetails(text.buildUpon()
                                .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build());
                    }
                });
            }
        }), "session picture").start();
    }

    @Nullable
    private static byte[] frameAt(final Context context, final Uri uri, final long positionMs) {
        final android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
        try {
            retriever.setDataSource(context, uri);
            final long us = Math.max(0, positionMs) * 1000;
            final android.graphics.Bitmap frame = Build.VERSION.SDK_INT >= 27
                    ? retriever.getScaledFrameAtTime(us, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 640, 640)
                    : retriever.getFrameAtTime(us, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) {
                return null;
            }
            final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out);
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
                // nothing held
            }
        }
    }

    private boolean keepPlayingInBackground() {
        // meant to play, not playing this instant: a stream may be filling up just then
        return mPrefs != null && mPrefs.backgroundAudio
                && ownsPlayer() && player.getPlayWhenReady()
                && (player.getPlaybackState() == Player.STATE_READY
                    || player.getPlaybackState() == Player.STATE_BUFFERING)
                && haveMedia && !isFinishing();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (playerView == null) return;
        dismissStreamRetry();
        // only this screen's own player; a newer screen may already have one playing
        if (ownsPlayer()) {
            keptPlayingInBackground = false;
            releasePlayer(false);
            PlaybackService.stop(this);
        } else if (mediaSession != null) {
            mediaSession.release();
            if (sharedSession == mediaSession) {
                sharedSession = null;
            }
            mediaSession = null;
        }
        hideLockedTimeline();
        stopPosterWatch();
        stopFrost();
        if (glassCapture != null) {
            glassCapture.release();
            glassCapture = null;
        }
        mPrefs.mSharedPreferences.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        if (isFinishing()) PlaybackRecovery.finish(this);
    }

    @SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        // from Android 13 Back arrives here rather than as a key event
        if (hintTookBack()) {
            return;
        }
        if (timeBar != null && timeBar.cancelKeyScrub()) {
            return;
        }
        restorePlayStateAllowed = false;
        super.onBackPressed();
    }

    private void leavePlayer() {
        if (locked) {
            return;
        }
        restorePlayStateAllowed = false;
        finish();
    }

    @Override
    public void finish() {
        if (intentReturnResult) {
            Intent intent = new Intent("com.mxtech.intent.result.VIEW");
            intent.putExtra(API_END_BY, playbackFinished ? "playback_completion" : "user");
            if (!playbackFinished) {
                if (ownsPlayer()) {
                    long duration = player.getDuration();
                    if (duration != C.TIME_UNSET) {
                        intent.putExtra(API_DURATION, (int) player.getDuration());
                    }
                    if (player.isCurrentMediaItemSeekable()) {
                        intent.putExtra(API_POSITION, (int) player.getCurrentPosition());
                    }
                }
            }
            setResult(Activity.RESULT_OK, intent);
        }

        super.finish();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent == null) return;
        final Intent launch = playbackLaunchIntent(intent);
        if (launch == null) {
            Toast.makeText(this, R.string.open_url_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        if (Intent.ACTION_VIEW.equals(launch.getAction()) && launch.getData() != null) {
            setIntent(intent);
            if (ownsPlayer() && !SubtitleUtils.isSubtitle(launch.getData(), launch.getType())) {
                releasePlayer();
            }
            openFromLaunch(launch);
            initializePlayer();
        }
    }

    private static final java.util.regex.Pattern SHARED_VIDEO_LINK = java.util.regex.Pattern.compile(
            "\\b(?:https?|rtsp)://[^\\s<>\"\\p{Cntrl}]+", java.util.regex.Pattern.CASE_INSENSITIVE);

    @Nullable
    private static Intent playbackLaunchIntent(final Intent intent) {
        if (!Intent.ACTION_SEND.equals(intent.getAction()) || !"text/plain".equals(intent.getType())) {
            return intent;
        }
        final CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if (text == null) return null;
        final java.util.regex.Matcher links = SHARED_VIDEO_LINK.matcher(text);
        while (links.find()) {
            final Uri uri = Uri.parse(links.group()).normalizeScheme();
            if (!TextUtils.isEmpty(uri.getHost())) {
                return new Intent(Intent.ACTION_VIEW, uri);
            }
        }
        return null;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (player == null)
                    break;
                // play from the end of a film starts it again, as the buttons do
                if (keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {
                    player.pause();
                } else if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
                    androidx.media3.common.util.Util.handlePlayButtonAction(player);
                } else if (player.isPlaying()) {
                    player.pause();
                } else {
                    androidx.media3.common.util.Util.handlePlayButtonAction(player);
                }
                return true;
            // with no neighbour the key is left to the system
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                if (neighbours.next != null) {
                    playInFolder(neighbours.next);
                    return true;
                }
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                if (neighbours.previous != null) {
                    playInFolder(neighbours.previous);
                    return true;
                }
                break;
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                if (adjustPlayerVolume(keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
                    return true;
                }
                // a held key stops at 100; a fresh press starts the boost, and holding goes on
                Utils.adjustVolume(this, mAudioManager, playerView, keyCode == KeyEvent.KEYCODE_VOLUME_UP,
                        event.getRepeatCount() == 0 || boostLevel > 0, true);
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_SPACE:
                if (player == null)
                    break;
                if (!controllerVisibleFully) {
                    if (player.isPlaying()) {
                        player.pause();
                    } else {
                        androidx.media3.common.util.Util.handlePlayButtonAction(player);
                    }
                    return true;
                }
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_BUTTON_L2:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (!controllerVisibleFully || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND) {
                    if (player == null)
                        break;
                    playerView.removeCallbacks(playerView.textClearRunnable);
                    long pos = player.getCurrentPosition();
                    if (playerView.keySeekStart == -1) {
                        playerView.keySeekStart = pos;
                    }
                    long seekTo = pos - mPrefs.doubleTapSeekSeconds * 1000L;
                    if (seekTo < 0)
                        seekTo = 0;
                    hideOverlayCardForNow();
                    seekToKeyframes(SeekParameters.PREVIOUS_SYNC);
                    player.seekTo(seekTo);
                    final String message = Utils.formatMilisSign(seekTo - playerView.keySeekStart) + "\n" + Utils.formatMilis(seekTo);
                    playerView.setCustomErrorMessage(message);
                    // the key-up can go to the controls instead, if they appear meanwhile
                    playerView.postDelayed(playerView.textClearRunnable, KEY_SEEK_MESSAGE_FALLBACK_MS);
                    return true;
                }
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_BUTTON_R2:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (!controllerVisibleFully || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                    if (player == null)
                        break;
                    playerView.removeCallbacks(playerView.textClearRunnable);
                    long pos = player.getCurrentPosition();
                    if (playerView.keySeekStart == -1) {
                        playerView.keySeekStart = pos;
                    }
                    long seekTo = pos + mPrefs.doubleTapSeekSeconds * 1000L;
                    long seekMax = player.getDuration();
                    if (seekMax != C.TIME_UNSET && seekTo > seekMax)
                        seekTo = seekMax;
                    hideOverlayCardForNow();
                    seekToKeyframes(SeekParameters.NEXT_SYNC);
                    player.seekTo(seekTo);
                    final String message = Utils.formatMilisSign(seekTo - playerView.keySeekStart) + "\n" + Utils.formatMilis(seekTo);
                    playerView.setCustomErrorMessage(message);
                    // the key-up can go to the controls instead, if they appear meanwhile
                    playerView.postDelayed(playerView.textClearRunnable, KEY_SEEK_MESSAGE_FALLBACK_MS);
                    return true;
                }
                break;
            //noinspection "GestureBackNavigation"
            case KeyEvent.KEYCODE_BACK:
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    return super.onKeyDown(keyCode, event);
                } else {
                    if (timeBar != null && timeBar.cancelKeyScrub()) {
                        return true;
                    }
                    // still loading: the controls keep coming back, so Back leaves at once
                    if (!pictureSeen && !readyOnce && !locked
                            && (player == null || player.getPlaybackState() != Player.STATE_READY)) {
                        onBackPressed();
                        return true;
                    }
                    if (controllerVisible && player != null /*&& player.isPlaying()*/) {
                        playerView.hideController();
                        return true;
                    } else {
                        onBackPressed();
                    }
                }
                break;
            case KeyEvent.KEYCODE_UNKNOWN:
                return super.onKeyDown(keyCode, event);
            default:
                if (!controllerVisibleFully) {
                    playerView.showController();
                    return true;
                }
                break;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
                playerView.postDelayed(playerView.textClearRunnable, CustomPlayerView.MESSAGE_TIMEOUT_KEY);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_BUTTON_L2:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_BUTTON_R2:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (!isScrubbing) {
                    playerView.removeCallbacks(playerView.textClearRunnable);
                    playerView.postDelayed(playerView.textClearRunnable, 1000);
                }
                break;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            lastKeyAt = android.os.SystemClock.uptimeMillis();
        }
        // read fresh: the value seen as the controls start to slide in goes stale
        if (playerView != null) {
            controllerVisibleFully = playerView.isControllerFullyVisible();
        }
        // locked: holding OK unlocks, any other key shows the padlock
        if (locked) {
            final int lockedKey = event.getKeyCode();
            if (lockedKey == KeyEvent.KEYCODE_VOLUME_UP
                    || lockedKey == KeyEvent.KEYCODE_VOLUME_DOWN
                    || lockedKey == KeyEvent.KEYCODE_VOLUME_MUTE) {
                return super.dispatchKeyEvent(event);
            }
            if (event.getAction() != KeyEvent.ACTION_DOWN) {
                return true;
            }

            // a held key repeats from the first tick; a synthetic long press sets the flag
            final boolean held = event.isLongPress() || event.getRepeatCount() >= 1;
            final boolean confirm = lockedKey == KeyEvent.KEYCODE_DPAD_CENTER
                    || lockedKey == KeyEvent.KEYCODE_ENTER
                    || lockedKey == KeyEvent.KEYCODE_NUMPAD_ENTER
                    || lockedKey == KeyEvent.KEYCODE_BUTTON_A;

            if (confirm && held) {
                locked = false;
                ((CustomPlayerView) playerView).setIconLock(false);
                updateButtonLock();
                Utils.showText(playerView, getString(R.string.unlocked));
                resetHideCallbacks();
            } else {
                ((CustomPlayerView) playerView).setIconLock(true);
                // a key is a remote or keyboard, which can only hold OK; the timeline as a tap gives it
                final boolean timeline = showLockedTimeline(0);
                Utils.showText(playerView, getString(R.string.locked_hint_remote),
                        timeline ? CONTROLLER_TIMEOUT : CustomPlayerView.MESSAGE_TIMEOUT_LONG);
            }
            return true;
        }

        if (hintTakesKey(event)) {
            return true;
        }

        if (isScaling) {
            final int keyCode = event.getKeyCode();
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                switch (keyCode) {
                    case KeyEvent.KEYCODE_DPAD_UP:
                        scale(true);
                        break;
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                        scale(false);
                        break;
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                        playerView.panBy(playerView.getWidth() * 0.05f, 0);
                        break;
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        playerView.panBy(-playerView.getWidth() * 0.05f, 0);
                        break;
                }
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                switch (keyCode) {
                    case KeyEvent.KEYCODE_DPAD_UP:
                    case KeyEvent.KEYCODE_DPAD_DOWN:
                    case KeyEvent.KEYCODE_DPAD_LEFT:
                    case KeyEvent.KEYCODE_DPAD_RIGHT:
                        break;
                    default:
                        if (isScaleStarting) {
                            isScaleStarting = false;
                        } else {
                            scaleEnd();
                        }
                }
            }
            return true;
        }

        // Handle OK on the strip toggle before PlayerView can consume it during relayout.
        final View focused = getCurrentFocus();
        if (focused != null && focused.getId() == R.id.control_bar_toggle
                && focused.isShown() && isConfirmKey(event.getKeyCode())) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                focused.performClick();
            }
            return true;
        }

        if (!controllerVisibleFully) {
            // with the controls hidden, OK still goes to a focused skip button
            if (isConfirmKey(event.getKeyCode())
                    && skipController != null && skipController.buttonHasFocus()) {
                return super.dispatchKeyEvent(event);
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                onKeyDown(event.getKeyCode(), event);
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                onKeyUp(event.getKeyCode(), event);
            }
            return true;
        } else {
            return super.dispatchKeyEvent(event);
        }
    }

    private boolean hintTakesKey(final KeyEvent event) {
        if (currentHint == null || !currentHint.isVisible()) {
            return false;
        }
        final int keyCode = event.getKeyCode();
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP
                || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            return false;
        }
        // act on key down: eating the down half stops the system invoking Back
        if (event.getAction() != KeyEvent.ACTION_DOWN) {
            return true;
        }
        if (event.getRepeatCount() > 0) {
            return true;
        }
        if (isConfirmKey(keyCode)) {
            if (currentHintIsTheKeyOne) {
                openSettingsAfterHints = true;
            } else {
                openFileAfterHints = true;
            }
            currentHint.dismiss(true);
        } else if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            currentHint.dismiss(false);
        }
        return true;
    }

    private boolean hintTookBack() {
        if (currentHint == null || !currentHint.isVisible()) {
            return false;
        }
        currentHint.dismiss(false);
        return true;
    }

    // Android 13+: Back is not a key event; an overlay callback takes it for a pointer
    @Nullable
    private Object hintBackWatch;

    private void watchBackForHint(final boolean on) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (on) {
            if (hintBackWatch == null) {
                final android.window.OnBackInvokedCallback callback = this::hintTookBack;
                hintBackWatch = callback;
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
            }
        } else if (hintBackWatch != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) hintBackWatch);
            hintBackWatch = null;
        }
    }

    private boolean wantsHomeInstead(final Intent intent) {
        if (intent == null || intent.getData() != null) {
            return false;
        }
        final String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)
                || "com.brouken.player.action.SHORTCUT_VIDEOS".equals(action)) {
            return false;
        }
        if (intent.getBooleanExtra(HomeActivity.EXTRA_FROM_HOME, false)) {
            return false;
        }
        return HomeActivity.START_ON_HOME.equals(
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                        .getString("startOn", HomeActivity.START_ON_HOME));
    }

    private static boolean isConfirmKey(final int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                || keyCode == KeyEvent.KEYCODE_BUTTON_A;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (0 != (event.getSource() & InputDevice.SOURCE_CLASS_POINTER)) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_SCROLL:
                    final float value = event.getAxisValue(MotionEvent.AXIS_VSCROLL);
                    Utils.adjustVolume(this, mAudioManager, playerView, value > 0.0f, Math.abs(value) > 1.0f, true);
                    return true;
            }
        } else if ((event.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
                event.getAction() == MotionEvent.ACTION_MOVE) {
            float value = event.getAxisValue(MotionEvent.AXIS_RZ);
            for (int i = 0; i < event.getHistorySize(); i++) {
                float historical = event.getHistoricalAxisValue(MotionEvent.AXIS_RZ, i);
                if (Math.abs(historical) > value) {
                    value = historical;
                }
            }
            if (Math.abs(value) == 1.0f) {
                Utils.adjustVolume(this, mAudioManager, playerView, value < 0, true, true);
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode, Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig);
        if (corner != null) {
            corner.setInPip(isInPictureInPictureMode);
        }

        if (isInPictureInPictureMode) {
            // on Android TV the controller must be hidden in this PiP callback
            playerView.hideController();
            hideLockedTimeline();
            if (!pipPrepared && engineUi() != null) {
                // entered without going through enterPiP(): the system did it
                engineUi().onEnterPip(videoFormat());
            }
            pipPrepared = false;
            inPip = true;
            mReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null || !ACTION_MEDIA_CONTROL.equals(intent.getAction()) || player == null) {
                        return;
                    }

                    switch (intent.getIntExtra(EXTRA_CONTROL_TYPE, 0)) {
                        case CONTROL_TYPE_PLAY:
                            androidx.media3.common.util.Util.handlePlayButtonAction(player);
                            break;
                        case CONTROL_TYPE_PAUSE:
                            player.pause();
                            break;
                    }
                }
            };
            ContextCompat.registerReceiver(this, mReceiver, new IntentFilter(ACTION_MEDIA_CONTROL), ContextCompat.RECEIVER_EXPORTED);
        } else {
            inPip = false;
            if (engineUi() != null) {
                engineUi().onExitPip();
            } else {
                releaseFixedSurfaceSize();
            }
            if (mReceiver != null) {
                unregisterReceiver(mReceiver);
                mReceiver = null;
            }
            playerView.setControllerAutoShow(true);
            if (player != null) {
                if (player.isPlaying())
                    Utils.toggleSystemUi(this, playerView, false);
                else
                    playerView.showController();
            }
        }
    }

    // set by enterPiP() until the system confirms the switch
    private boolean pipPrepared;
    private boolean inPip;

    private void releaseFixedSurfaceSize() {
        final View surface = playerView.getVideoSurfaceView();
        if (surface instanceof SurfaceView) {
            ((SurfaceView) surface).getHolder().setSizeFromLayout();
        }
    }

    void resetApiAccess() {
        apiAccess = false;
        intentReturnResult = false;
        apiAccessPartial = false;
        apiTitle = null;
        apiSubs.clear();
        apiHeaders.clear();
        apiImdbId = null;
        apiTmdbId = null;
        launchMemoryChecked = false;
        launchStateFor = null;
        mPrefs.setPersistent(true);
        mPrefs.setMediaTitle(null);
    }

    // the film the launch extras belong to; opening another film drops them
    @Nullable
    private Uri launchStateFor;

    private void claimLaunchState() {
        if (launchStateFor != null && !launchStateFor.equals(mPrefs.mediaUri)) {
            resetApiAccess();
        }
        launchStateFor = mPrefs.mediaUri;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        try {
            if (restoreOrientationLock) {
                Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0);
                restoreOrientationLock = false;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        // a subtitle picked for a kept film is attached without reopening the film
        final boolean subtitleForKeptPlayer = (requestCode == REQUEST_CHOOSER_SUBTITLE
                || requestCode == REQUEST_CHOOSER_SUBTITLE_MEDIASTORE)
                && keptPlayerForSettings && player != null;

        if (resultCode == RESULT_OK && alive && !subtitleForKeptPlayer) {
            releasePlayer();
        }

        if (requestCode == REQUEST_CHOOSER_VIDEO || requestCode == REQUEST_CHOOSER_VIDEO_MEDIASTORE) {
            if (resultCode == RESULT_OK) {
                resetApiAccess();
                restorePlayState = false;

                final Uri uri = data.getData();

                if (requestCode == REQUEST_CHOOSER_VIDEO) {
                    boolean uriAlreadyTaken = false;

                    // persisted grants are capped, so release the ones no longer needed
                    final ContentResolver contentResolver = getContentResolver();
                    for (UriPermission persistedUri : contentResolver.getPersistedUriPermissions()) {
                        if (persistedUri.getUri().equals(mPrefs.scopeUri)) {
                            continue;
                        } else if (persistedUri.getUri().equals(uri)) {
                            uriAlreadyTaken = true;
                        } else {
                            try {
                                contentResolver.releasePersistableUriPermission(persistedUri.getUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            } catch (SecurityException e) {
                                e.printStackTrace();
                            }
                        }
                    }

                    if (!uriAlreadyTaken && uri != null) {
                        try {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        } catch (SecurityException e) {
                            e.printStackTrace();
                        }
                    }
                }

                mPrefs.setPersistent(true);
                mPrefs.updateMedia(this, uri, data.getType());

                if (requestCode == REQUEST_CHOOSER_VIDEO) {
                    searchSubtitles();
                }
            }
        } else if (requestCode == REQUEST_CHOOSER_SUBTITLE || requestCode == REQUEST_CHOOSER_SUBTITLE_MEDIASTORE) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                if (SamiSplit.isLocalSami(this, data.getData())) {
                    attachSami(data.getData(), null, requestCode == REQUEST_CHOOSER_SUBTITLE);
                    return;
                }
                final Uri uri = requestCode == REQUEST_CHOOSER_SUBTITLE
                        ? keepPickedSubtitle(data.getData()) : data.getData();

                if (subtitleForKeptPlayer) {
                    attachSubtitle(uri);
                } else {
                    handleSubtitles(uri);
                }
            }
        } else if (requestCode == REQUEST_CHOOSER_SCOPE_DIR) {
            if (resultCode == RESULT_OK) {
                final Uri uri = data.getData();
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    mPrefs.updateScope(uri);
                    mPrefs.markScopeAsked();
                    searchSubtitles();
                } catch (SecurityException e) {
                    e.printStackTrace();
                }
            }
        } else if (requestCode == REQUEST_SETTINGS) {
            mPrefs.loadUserPreferences();
            applyImmediatePreferences();
            applyLookSetting("titleLogo");
            settingsWantARebuild = keptPlayerForSettings && settingsNeedTheFileReopened();
            Utils.log("Back from settings: kept=" + keptPlayerForSettings
                    + " rebuild=" + settingsWantARebuild);

            // accent, style and button strip are fixed when the screen is built
            if (!Accent.stored(this).equals(appliedAccent)
                    || !PlayerStyle.stored(this).equals(appliedStyle)
                    || mPrefs.repeatToggle != appliedRepeatToggle
                    || !controlsSetting().equals(appliedControls)) {
                recreate();
                return;
            }

            // a URL picked from the history screen comes back as the result data
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                setMedia(data.getData(), data.getType());
                // the kept player holds the wrong file now
                settingsWantARebuild = true;
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }

        // init here: onStart won't follow if a pop-up chooser only paused the app
        if (resultCode == RESULT_OK && alive && !subtitleForKeptPlayer) {
            initializePlayer();
        }
    }

    @Nullable
    Uri handleSubtitles(Uri uri) {
        // keep copies this film or a remembered one still uses
        final List<Uri> inUse = subtitleFilesInUse();
        if (uri != null) inUse.add(uri);
        SubtitleUtils.clearCache(this, inUse);
        // pictures, not text: no UTF-8 copy, and only mpv can show them
        if (uri != null && PictureSubtitles.isPicture(this, uri)) {
            if (!pictureSubtitlesPlayable()) {
                if (playerView != null) {
                    Utils.showText(playerView, getString(com.brouken.player.mpv.MpvPlayer.isSupported()
                            ? R.string.subfiles_picture_needs_mpv : R.string.subfiles_picture_no_mpv), 4000);
                }
                return null;
            }
            uri = PictureSubtitles.forMpv(this, uri, mPrefs.scopeUri);
            mPrefs.updateSubtitle(uri);
            return uri;
        }
        if (!SamiSplit.isLocalSami(this, uri)) {
            uri = Utils.convertToUTF(this, uri);
        }
        // null while a remote subtitle downloads; it arrives later
        if (uri != null) {
            mPrefs.updateSubtitle(uri);
        }
        return uri;
    }

    private List<Uri> subtitleFilesInUse() {
        final List<Uri> inUse = new ArrayList<>(mPrefs.subtitleUris);
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            inUse.add(subtitle.uri);
        }
        inUse.addAll(LaunchMemory.subtitleFiles(mPrefs.mSharedPreferences));
        return inUse;
    }

    // a drawn frame proves this engine can play the file
    private boolean pictureSeen;
    // music never shows a picture; once it has played, Back hides the controls as before
    private boolean readyOnce;
    private boolean checkedOriginalAudio;
    private TrackSelectionOverride automaticOriginalAudio;

    // last real size: a rebuilt media item reports zero until the source is read
    private androidx.media3.common.VideoSize lastVideoSize;

    // a failed sidecar's load error has trackType -1, so it is matched by URI
    private final java.util.Set<String> sidecarSubtitleUris = new java.util.HashSet<>();

    private boolean subtitleFailureReported;


    private static int fallbackMessage(final PlaybackException error) {
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED:
                return R.string.engine_switch_file_type;
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED:
            case PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED:
                return R.string.engine_switch_audio_format;
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                // the failing decoder may be the sound's, not the picture's
                if (error instanceof ExoPlaybackException
                        && ((ExoPlaybackException) error).rendererFormat != null
                        && androidx.media3.common.MimeTypes.isAudio(
                                ((ExoPlaybackException) error).rendererFormat.sampleMimeType)) {
                    return R.string.engine_switch_audio_format;
                }
                return R.string.engine_switch_video_format;
            default:
                if (error.errorCode >= PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                        && error.errorCode < PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) {
                    return R.string.engine_switch_load;
                }
                return R.string.engine_fallback_mpv;
        }
    }

    // a format failure is remembered once mpv draws; a failed link may load next time
    private boolean rememberMpvOnFrame;
    // any other reason counts once; the second time the film is remembered
    private boolean strikeMpvOnFrame;

    private static boolean formatProblem(final PlaybackException error) {
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED:
            case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
            case PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FAILED:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES:
            case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
                return true;
            default:
                return false;
        }
    }

    private boolean tryMpvFallback(@Nullable final String reason, final int message, final boolean remember) {
        if (BuildConfig.DEBUG) {
            Utils.log("mpv fallback check: engine=" + mPrefs.playbackEngine
                    + " active=" + mpvFallbackActive
                    + " supported=" + com.brouken.player.mpv.MpvPlayer.isSupported());
        }
        if (!"auto".equals(mPrefs.playbackEngine)
                || mpvFallbackActive
                || pictureSeen
                || !com.brouken.player.mpv.MpvPlayer.isSupported()
                || mPrefs.mediaUri == null) {
            return false;
        }

        mpvFallbackActive = true;
        rememberMpvOnFrame = remember;
        strikeMpvOnFrame = !remember;
        android.util.Log.i(Utils.TAG, "Falling back to mpv for this file: " + reason);
        Utils.showText(playerView, getString(message), 2500);

        // the engine is chosen when the player is built
        captureTrackSelection();
        releasePlayer();
        initializePlayer();
        return true;
    }

    private boolean useMpvEngine() {
        if (mPrefs.mediaUri == null || !com.brouken.player.mpv.MpvPlayer.isSupported()) {
            return false;
        }
        return "mpv".equals(mPrefs.playbackEngine)
                || ("auto".equals(mPrefs.playbackEngine) && (mpvFallbackActive || mPrefs.startsOnMpv()
                        || pictureSubtitleAttached()));
    }

    private boolean pictureSubtitlesPlayable() {
        return com.brouken.player.mpv.MpvPlayer.isSupported()
                && ("auto".equals(mPrefs.playbackEngine) || "mpv".equals(mPrefs.playbackEngine));
    }

    // a .sup or VobSub file attached to this film keeps Auto on mpv
    private boolean pictureSubtitleAttached() {
        for (final Uri uri : sideloadedSubtitleUris()) {
            if (PictureSubtitles.isPicture(this, uri)) {
                return true;
            }
        }
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            if (PictureSubtitles.isPicture(this, subtitle.uri)) {
                return true;
            }
        }
        return false;
    }

    // engines number tracks differently, so carry language and index instead
    private String carryAudioLanguage;
    private int carryAudioIndex = -1;
    private String carryTextLanguage;
    private int carryTextIndex = -1;
    private boolean carryTracks;
    private boolean carryTextOff;

    // off from the first frame, so a remembered or carried "off" never flashes a subtitle on
    private void startWithSubtitlesOffIfChosen() {
        pendingTextPick = TrackMemory.forFilm(mPrefs.mSharedPreferences, C.TRACK_TYPE_TEXT, mPrefs.filmKey());
        pendingTextFromShow = pendingTextPick == null;
        if (pendingTextFromShow) {
            pendingTextPick = TrackMemory.forShow(mPrefs.mSharedPreferences, C.TRACK_TYPE_TEXT, currentShowKey());
        }
        if (pendingTextPick == null && subtitlesOffByDefault() && !(carryTracks && carryTextIndex >= 0)) {
            pendingTextPick = TrackMemory.off();
        }
        restoringStartupText = pendingTextPick != null;
        final boolean off = restoringStartupText || (carryTracks && carryTextOff);
        if (off) {
            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build());
        }
    }

    private boolean subtitlesOffByDefault() {
        return mPrefs.mSharedPreferences.getBoolean("subtitlesOffByDefault", false);
    }

    private void captureTrackSelection() {
        if (player == null) {
            return;
        }
        carryAudioLanguage = null;
        carryAudioIndex = -1;
        carryTextLanguage = null;
        carryTextIndex = -1;
        carryTracks = true;
        carryTextOff = (!restoringStartupText || pendingTextPick == null || pendingTextPick.off)
                && player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);

        int audio = 0;
        int text = 0;
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            for (int i = 0; i < group.length; i++) {
                if (group.getType() == C.TRACK_TYPE_AUDIO) {
                    if (group.isTrackSelected(i)) {
                        carryAudioLanguage = group.getTrackFormat(i).language;
                        carryAudioIndex = audio;
                    }
                    audio++;
                } else if (group.getType() == C.TRACK_TYPE_TEXT) {
                    if (group.isTrackSelected(i)) {
                        carryTextLanguage = group.getTrackFormat(i).language;
                        carryTextIndex = text;
                    }
                    text++;
                }
            }
        }
    }

    private void applyCarriedTracks(final Tracks tracks) {
        if (!carryTracks || player == null) {
            return;
        }
        carryTracks = false;
        applyCarriedTrack(tracks, C.TRACK_TYPE_AUDIO, carryAudioLanguage, carryAudioIndex);
        if (!restoringStartupText) {
            applyCarriedTrack(tracks, C.TRACK_TYPE_TEXT, carryTextLanguage, carryTextIndex);
        }
    }

    private void applyCarriedTrack(final Tracks tracks, final int type,
                                   @Nullable final String language, final int wantedIndex) {
        if (wantedIndex < 0) {
            return;
        }
        Tracks.Group byIndex = null;
        int byIndexTrack = -1;
        int seen = 0;
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != type) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                final String candidate = group.getTrackFormat(i).language;
                if (language != null && language.equals(candidate)) {
                    select(group, i, type);
                    return;
                }
                if (seen == wantedIndex) {
                    byIndex = group;
                    byIndexTrack = i;
                }
                seen++;
            }
        }
        if (byIndex != null) {
            select(byIndex, byIndexTrack, type);
        }
    }

    // until their tracks are there: mpv adds some subtitles after the film is ready
    @Nullable
    private TrackMemory.Pick pendingTextPick;
    @Nullable
    private TrackMemory.Pick pendingAudioPick;
    private boolean restoringStartupText;
    // a show's pick, from another episode, matched by language and kind alone
    private boolean pendingTextFromShow;
    private boolean pendingAudioFromShow;

    @Nullable
    private String currentShowKey() {
        final String fromTitle = TrackMemory.showKey(apiTitle);
        return fromTitle != null ? fromTitle
                : TrackMemory.showKey(Utils.getFileName(this, mPrefs.mediaUri, true));
    }

    // saved for this film and for the show's next episodes
    void rememberTrackPick(final int type, @Nullable final Tracks.Group group, final int index) {
        if (player == null) {
            return;
        }
        final TrackMemory.Pick pick = group == null ? TrackMemory.off()
                : TrackMemory.of(player.getCurrentTracks(), type, group, index);
        if (pick == null) {
            return;
        }
        if (type == C.TRACK_TYPE_TEXT) {
            pendingTextPick = null;
            restoringStartupText = false;
        } else {
            pendingAudioPick = null;
        }
        TrackMemory.save(mPrefs.mSharedPreferences, type, mPrefs.filmKey(), currentShowKey(), pick);
    }

    private void loadAudioPick() {
        final String film = mPrefs.filmKey();
        final String show = currentShowKey();
        pendingAudioPick = TrackMemory.forFilm(mPrefs.mSharedPreferences, C.TRACK_TYPE_AUDIO, film);
        pendingAudioFromShow = pendingAudioPick == null;
        if (pendingAudioPick == null) {
            pendingAudioPick = TrackMemory.forShow(mPrefs.mSharedPreferences, C.TRACK_TYPE_AUDIO, show);
        }
    }

    private void applyTrackPicks() {
        if (player == null || (pendingTextPick == null && pendingAudioPick == null)) {
            return;
        }
        final Tracks tracks = player.getCurrentTracks();
        if (pendingTextPick != null) {
            if (pendingTextPick.off) {
                pendingTextPick = null;
                subtitleIdWhenAdded = null;
                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                        .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        .build());
            } else {
                // mpv adds extra subtitles late; until all are in, only the exact pick will do
                final boolean moreComing = player instanceof com.brouken.player.mpv.MpvPlayer
                        && ((com.brouken.player.mpv.MpvPlayer) player).isAddingSubtitles();
                final TrackMemory.Found found = !moreComing
                        ? TrackMemory.find(tracks, C.TRACK_TYPE_TEXT, pendingTextPick, !pendingTextFromShow)
                        : pendingTextFromShow ? null
                        : TrackMemory.findExact(tracks, C.TRACK_TYPE_TEXT, pendingTextPick);
                if (found != null) {
                    pendingTextPick = null;
                    subtitleIdWhenAdded = null;
                    Utils.log("Subtitle choice restored: " + found.group.getTrackFormat(found.track).label);
                    select(found.group, found.track, C.TRACK_TYPE_TEXT);
                } else if (readyOnce && !moreComing && restoringStartupText) {
                    pendingTextPick = null;
                    restoringStartupText = false;
                    if (!subtitlesOffByDefault()) {
                        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build());
                        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                            ((com.brouken.player.mpv.MpvPlayer) player).restoreAutomaticSubtitles();
                        }
                        if (!apiAccess) setSelectedTracks(mPrefs.subtitleTrackId, null);
                        showLaunchSubtitle();
                    }
                }
            }
        }
        if (pendingAudioPick != null) {
            final TrackMemory.Found found = TrackMemory.find(tracks, C.TRACK_TYPE_AUDIO,
                    pendingAudioPick, !pendingAudioFromShow);
            if (found != null) {
                pendingAudioPick = null;
                select(found.group, found.track, C.TRACK_TYPE_AUDIO);
            }
        }
    }

    // chosen here: Media3 would rank the film's own track in that language above it
    private void showLaunchSubtitle() {
        if (player == null || player instanceof com.brouken.player.mpv.MpvPlayer) {
            return;
        }
        String label = null;
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            if ((subtitle.selectionFlags & C.SELECTION_FLAG_DEFAULT) != 0) {
                label = subtitle.label;
                break;
            }
        }
        if (label == null) {
            return;
        }
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_TEXT) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                final Format format = group.getTrackFormat(i);
                if (label.equalsIgnoreCase(format.label)
                        && (format.selectionFlags & C.SELECTION_FLAG_DEFAULT) != 0) {
                    Utils.log("Launch subtitle shown: " + label);
                    select(group, i, C.TRACK_TYPE_TEXT);
                    return;
                }
            }
        }
    }

    private void select(final Tracks.Group group, final int index, final int type) {
        final java.util.List<Integer> selection = new ArrayList<>();
        selection.add(index);
        player.setTrackSelectionParameters(
                player.getTrackSelectionParameters().buildUpon()
                        .setTrackTypeDisabled(type, false)
                        .setOverrideForType(new TrackSelectionOverride(
                                group.getMediaTrackGroup(), selection))
                        .build());
    }

    @Nullable
    static ExoPlayer exo() {
        return player instanceof ExoPlayer ? (ExoPlayer) player : null;
    }

    @Nullable
    static Format videoFormat() {
        final ExoPlayer exo = exo();
        if (exo != null) {
            return exo.getVideoFormat();
        }
        final Player current = player;
        if (current == null) {
            return null;
        }
        final androidx.media3.common.VideoSize size = current.getVideoSize();
        if (size.width <= 0 || size.height <= 0) {
            return null;
        }
        return new Format.Builder()
                .setWidth(size.width)
                .setHeight(size.height)
                .setRotationDegrees(size.unappliedRotationDegrees)
                .setPixelWidthHeightRatio(size.pixelWidthHeightRatio)
                .build();
    }

    static int audioSessionId() {
        final ExoPlayer exo = exo();
        return exo == null ? 0 : exo.getAudioSessionId();
    }

    @Nullable private ManifestExtractorsFactory manifestExtractors;
    @Nullable private Uri detectedManifestUri;
    @Nullable private String detectedManifestMime;
    private boolean waitingForMpvRelease;
    private boolean initializeAfterMpvRelease;
    private boolean legacyTvSdrResume;
    private final Runnable mpvReleaseTimeout = () -> {
        if (!initializeAfterMpvRelease) return;
        initializeAfterMpvRelease = false;
        updateLoading(false);
        showStreamRetry(Utils.playbackIsOffline(this, mPrefs.mediaUri));
    };

    public void initializePlayer() {
        if (ownsPlayer() && player instanceof com.brouken.player.mpv.MpvPlayer) {
            releasePlayer(false);
        }
        if (waitingForMpvRelease) {
            if (!initializeAfterMpvRelease) {
                coordinatorLayout.postDelayed(mpvReleaseTimeout, BUFFER_NO_PROGRESS_MS);
            }
            initializeAfterMpvRelease = true;
            updateLoading(mPrefs.mediaUri != null);
            return;
        }
        boolean isNetworkUri = Utils.isSupportedNetworkUri(mPrefs.mediaUri)
                || com.brouken.player.network.NetworkProvider.isRemote(mPrefs.mediaUri);
        haveMedia = mPrefs.mediaUri != null;
        if (haveMedia) {
            PlaybackRecovery.begin(this, this, mPrefs.mediaUri);
            claimLaunchState();
            restoreLaunchMemory();
            prepareSamiForPlayback();
        }
        if (haveMedia && lookUpOnWeb()) {
            return;
        }
        final com.brouken.player.ytdlp.WebVideo web = haveMedia ? webVideoFor(mPrefs.mediaUri) : null;
        closeNetworkPlayback();

        Utils.log("Building the player");

        if (timeBar != null) {
            timeBar.setWholeFileHere(haveMedia && !isNetworkUri);
        }

        if (player != null) {
            if (sharedSession != null) {
                sharedSession.release();
                sharedSession = null;
            }
            player.removeListener(playerListener);
            playerView.clearCompatibilityTexture(player);
            player.clearMediaItems();
            player.release();
            player = null;
        }
        if (engineUi != null) {
            engineUi.release();
            engineUi = null;
        }
        ownPlayer = null;

        trackSelector = new DefaultTrackSelector(this);
        trackSelector.setParameters(trackSelector.buildUponParameters()
                .setAllowInvalidateSelectionsOnRendererCapabilitiesChange(true));
        if (mPrefs.tunneling) {
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setTunnelingEnabled(true)
            );
        }
        final String[] audioLanguages = Languages.audio(this);
        if (audioLanguages.length > 0) {
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setPreferredAudioLanguages(audioLanguages)
            );
        }

        final CaptioningManager captioningManager = (CaptioningManager) getSystemService(Context.CAPTIONING_SERVICE);
        if (!captioningManager.isEnabled()) {
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setIgnoredTextSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            );
        }

        final String[] textLanguages = Languages.subtitle(this);
        if (textLanguages.length > 0) {
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setPreferredTextLanguages(textLanguages)
            );
        }

        int subtitleDelay = mPrefs.getSubtitleDelayForUri(mPrefs.mediaUri);
        subtitleDelayMs.set(subtitleDelay);
        audioDelayMs.set(mPrefs.getAudioDelayForUri(mPrefs.mediaUri));

        EnhancedSubtitleParserFactory enhancedSubtitleParserFactory = new EnhancedSubtitleParserFactory(0);
        SubtitleParser.Factory subtitleParserFactory = enhancedSubtitleParserFactory;

        // https://github.com/google/ExoPlayer/issues/8571
        DefaultExtractorsFactory defaultExtractorsFactory = new DefaultExtractorsFactory()
                .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS)
                .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE);
        // WebVTT inside .mkv/.webm needs the patched Matroska extractor
        androidx.media3.extractor.ExtractorsFactory extractorsFactory =
                new com.brouken.player.subtitle.WebmVttExtractorsFactory(defaultExtractorsFactory,
                        subtitleParserFactory);
        hdrTracks = null;
        if (!useMpvEngine() && web == null && !BufferProfile.looksLive(mPrefs.mediaUri)) {
            final boolean convertHdr = mPrefs.mSharedPreferences.getBoolean("convertDvToHdr10Plus", false)
                    && DoviDeviceSupport.isDisplayHdr10Plus(this) && !DoviDeviceSupport.isDisplayDolbyVision(this);
            hdrTracks = new DoviConvertingExtractorsFactory(extractorsFactory,
                    convertHdr ? DoviSampleConverter.Mode.HDR10_PLUS : null, () -> runOnUiThread(() -> {
                        if (ownsPlayer()) updateMetaLine();
                    }));
            extractorsFactory = hdrTracks;
        }
        manifestExtractors = null;
        if (web == null && mPrefs.mediaUri != null && !useMpvEngine()
                && ("https".equalsIgnoreCase(mPrefs.mediaUri.getScheme())
                || "http".equalsIgnoreCase(mPrefs.mediaUri.getScheme()))
                && !mPrefs.mediaUri.equals(detectedManifestUri)) {
            manifestExtractors = new ManifestExtractorsFactory(extractorsFactory);
            extractorsFactory = manifestExtractors;
        }

        if (sideloadedCues != null) {
            sideloadedCues.release();
        }
        sideloadedCues = new com.brouken.player.render.SideloadedCues(this, subtitleParserFactory);
        @SuppressLint("WrongConstant") RenderersFactory renderersFactory = new DelayRenderersFactory(this, subtitleDelayMs, audioDelayMs, sideloadedCues)
                .setExtensionRendererMode(mPrefs.decoderPriority)
                .setMapDV7ToHevc(mPrefs.mapDV7ToHevc);

        // debrid links often redirect between http and https, which Media3 refuses by default
        final DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setConnectTimeoutMs(20_000)
                .setReadTimeoutMs(35_000)
                .setAllowCrossProtocolRedirects(true);
        DefaultMediaSourceFactory mediaSourceFactory =
                new DefaultMediaSourceFactory(
                        new androidx.media3.datasource.DefaultDataSource.Factory(this, httpFactory),
                        extractorsFactory)
                        .setSubtitleParserFactory(subtitleParserFactory);

        networkSpeed = new com.brouken.player.net.NetworkSpeed(
                new androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.Builder(this).build());

        ExoPlayer.Builder playerBuilder = new ExoPlayer.Builder(this, renderersFactory)
                .setTrackSelector(trackSelector)
                .setBandwidthMeter(networkSpeed)
                .setMediaSourceFactory(mediaSourceFactory)
                // only while playing; the screen off would otherwise let a stream starve
                .setWakeMode(haveMedia && isNetworkUri ? C.WAKE_MODE_NETWORK : C.WAKE_MODE_LOCAL);

        if (haveMedia && isNetworkUri) {
            if (mPrefs.mediaUri.getScheme().toLowerCase().startsWith("http")) {
                HashMap<String, String> headers = new HashMap<>();
                String userInfo = mPrefs.mediaUri.getUserInfo();
                if (userInfo != null && userInfo.length() > 0 && userInfo.contains(":")) {
                    headers.put("Authorization", "Basic " + Base64.encodeToString(userInfo.getBytes(), Base64.NO_WRAP));
                }
                headers.putAll(apiHeaders);
                if (!headers.isEmpty()) {
                    DefaultHttpDataSource.Factory defaultHttpDataSourceFactory = new DefaultHttpDataSource.Factory()
                            .setConnectTimeoutMs(20_000)
                            .setReadTimeoutMs(35_000)
                            .setAllowCrossProtocolRedirects(true);
                    // the data source writes its own User-Agent over these, so set it directly
                    for (final java.util.Map.Entry<String, String> header : headers.entrySet()) {
                        if ("User-Agent".equalsIgnoreCase(header.getKey())) {
                            defaultHttpDataSourceFactory.setUserAgent(header.getValue());
                        }
                    }
                    defaultHttpDataSourceFactory.setDefaultRequestProperties(headers);
                    // wrapped, so a subtitle file on the device still opens beside the stream
                    DefaultMediaSourceFactory networkMediaSourceFactory =
                            new DefaultMediaSourceFactory(new androidx.media3.datasource.DefaultDataSource.Factory(
                                    this, defaultHttpDataSourceFactory), extractorsFactory)
                                    .setSubtitleParserFactory(subtitleParserFactory);
                    playerBuilder.setMediaSourceFactory(networkMediaSourceFactory);
                }
            }
        }
        if (web != null) {
            playerBuilder.setMediaSourceFactory(web.sources(this, extractorsFactory, subtitleParserFactory));
        }


        final boolean live = BufferProfile.looksLive(mPrefs.mediaUri) || (web != null && web.live);
        final androidx.media3.exoplayer.LoadControl loadControl = mPrefs.adaptiveBuffering
                ? BufferProfile.create(this, live)
                : new androidx.media3.exoplayer.DefaultLoadControl();
        // a live stream wants to stay close to live, not to wait longer each time
        playerBuilder.setLoadControl(live ? loadControl
                : new com.brouken.player.engine.PatientLoadControl(loadControl));
        final boolean mpv = useMpvEngine();
        // subtitle size and position are stored per engine
        mPrefs.setSubtitleEngine(mpv ? "mpv" : "media3");
        if (mpv) {
            final com.brouken.player.mpv.MpvPlayer mpvPlayer =
                    new com.brouken.player.mpv.MpvPlayer(this,
                            new com.brouken.player.mpv.MpvOptions(mPrefs.mediaUri)
                                    .withHeaders(web != null ? web.headers : apiHeaders)
                                    .withLive(live), bundledMpvForCurrentVideo);
            if (mpvHlsQualityUri != null && mpvHlsQualityUri.equals(mPrefs.mediaUri)) {
                mpvPlayer.setHlsBitrate(mpvHlsBitrate);
            }
            // mpv has no load error; it reports a track list that did not grow
            mpvPlayer.setSubtitleFailureListener(() -> {
                if (subtitleFailureReported) {
                    return;
                }
                subtitleFailureReported = true;
                Utils.log("Subtitle would not load");
                Utils.showText(playerView, getString(R.string.subtitle_would_not_load), 3500);
            });
            player = mpvPlayer;
            if (mpvPlayer.usedBundledEngineAtStartup()) showBundledMpvFallback();
            engineUi = new com.brouken.player.engine.MpvEngineUi(playerView, mPrefs, mpvPlayer);
            // overlays follow the picture as it moves inside mpv's surface
            mpvPlayer.setPictureListener(this::remeasureOverPicture);
        } else {
            player = playerBuilder.build();
            engineUi = new com.brouken.player.engine.Media3EngineUi(this, playerView, mPrefs, player);
        }
        // a new engine starts with its subtitles down; up again if the controls are showing
        subtitleLiftNow = 0f;
        coordinatorLayout.post(() -> liftSubtitlesForControls(controllerVisible));
        ownPlayer = player;
        startWithSubtitlesOffIfChosen();
        // Media3 streams only; mpv watches its own seeks
        if (seekStall != null) {
            seekStall.stop();
        }
        seekStall = player instanceof ExoPlayer && isNetworkUri && networkSpeed != null
                ? new com.brouken.player.engine.Media3SeekStall(player, networkSpeed,
                        this::onMedia3SeekStalled)
                : null;
        if (osdSettingsController != null) {
            osdSettingsController.refreshSubtitleValues();
        }

        // a failed subtitle still reports as selected; only the load error shows it
        final ExoPlayer errorSource = exo();
        if (errorSource != null) {
            errorSource.addAnalyticsListener(
                    new androidx.media3.exoplayer.analytics.AnalyticsListener() {
                        @Override
                        public void onLoadError(
                                @NonNull EventTime eventTime,
                                @NonNull androidx.media3.exoplayer.source.LoadEventInfo loadEventInfo,
                                @NonNull androidx.media3.exoplayer.source.MediaLoadData mediaLoadData,
                                @NonNull java.io.IOException error,
                                boolean wasCanceled) {
                            if (subtitleFailureReported) {
                                return;
                            }
                            final boolean ours = mediaLoadData.trackType == C.TRACK_TYPE_TEXT
                                    || (loadEventInfo.uri != null
                                        && sidecarSubtitleUris.contains(
                                                loadEventInfo.uri.toString()));
                            if (!ours) {
                                return;
                            }
                            subtitleFailureReported = true;
                            Utils.log("Subtitle would not load");
                            Utils.showText(playerView,
                                    getString(R.string.subtitle_would_not_load), 3500);
                        }
                    });
        }

        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();
        player.setAudioAttributes(audioAttributes, true);

        final ExoPlayer frameRateSource = exo();
        if (frameRateSource != null) {
            UtilsKt.calculateFrameRateOnTheFly(frameRateSource, transfer -> {
                measuredTransfer = transfer;
                updateMetaLine();
                return Unit.INSTANCE;
            }, frameRate -> {
                measuredFrameRate = frameRate.floatValue();
                updateMetaLine();
                if (enhancedSubtitleParserFactory.setFallbackFrameRate(frameRate)) {
                    restartPlayback();
                }
                return Unit.INSTANCE;
            });
        }

        if (mPrefs.skipSilence) {
            if (exo() != null) {
                exo().setSkipSilenceEnabled(true);
            }
        }

        youTubeOverlay.player(player);
        playerView.setPlayer(player);

        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }

        sessionPlayer = null;
        if (player.canAdvertiseSession()) {
            try {
                final SessionPlayer shown = new SessionPlayer(player);
                mediaSession = new MediaSession.Builder(this, shown).build();
                sharedSession = mediaSession;
                sessionPlayer = shown;
            } catch (IllegalStateException e) {
                e.printStackTrace();
            }
        }
        // a stream reopened behind the lock screen keeps its notification
        PlaybackService.sessionChanged(mediaSession);

        playerView.setControllerShowTimeoutMs(-1);

        locked = false;
        updateQualityButton(web);
        // read after the video, so its own lookup comes first
        if (web != null) {
            loadQueue(mPrefs.mediaUri);
        }

        if (haveMedia) {
            aspectStep = mPrefs.aspectStep(aspectSteps());
            applyAspectStep(false);

            if (playerView.getResizeMode() == AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                playerView.setScale(mPrefs.scale);
            } else {
                playerView.setScale(1.f);
            }
            updatebuttonAspectRatioIcon();

            Uri playbackUri = mPrefs.mediaUri;
            if (com.brouken.player.network.NetworkProvider.isRemote(playbackUri)) {
                try {
                    networkPlayback = new com.brouken.player.network.NetworkPlayback(this, playbackUri);
                    playbackUri = networkPlayback.uri();
                } catch (java.io.IOException e) {
                    showSnack(getString(R.string.network_failed), null);
                    return;
                }
            }
            MediaItem.Builder mediaItemBuilder = web != null ? web.item() : new MediaItem.Builder()
                    .setUri(playbackUri)
                    .setMimeType(mPrefs.mediaUri.equals(detectedManifestUri)
                            ? detectedManifestMime : mPrefs.mediaType);
            String title;
            if (apiTitle != null) {
                title = apiTitle;
            } else if (web != null) {
                title = web.title;
            } else {
                title = Utils.getFileName(PlayerActivity.this, mPrefs.mediaUri, false);
            }
            if (title != null) {
                final MediaMetadata mediaMetadata = new MediaMetadata.Builder()
                        .setTitle(title)
                        .setDisplayTitle(title)
                        .build();
                mediaItemBuilder.setMediaMetadata(mediaMetadata);
            }
            List<MediaItem.SubtitleConfiguration> subtitles = subtitlesForItem(web);
            if (!(player instanceof com.brouken.player.mpv.MpvPlayer)) {
                subtitles = withoutPictures(subtitles);
            }
            if (!subtitles.isEmpty()) {
                mediaItemBuilder.setSubtitleConfigurations(subtitles);
                rememberSubtitleAddresses(subtitles);
            }
            if (sideloadedCues != null && !(player instanceof com.brouken.player.mpv.MpvPlayer)) {
                sideloadedCues.use(subtitles);
            }
            final boolean freshOpen = playOnLoad && !apiAccess && !(web != null && web.live)
                    && !rebuiltMidFilm && reconnectAttempt < 0;
            rebuiltMidFilm = false;
            final String startPlace = mPrefs.startPlace();
            if (freshOpen && Prefs.START_OVER.equals(startPlace) && mPrefs.getPosition() > 0) {
                mPrefs.updatePosition(0L);
            }
            askWhereToStart = freshOpen && Prefs.START_ASK.equals(startPlace)
                    && mPrefs.getPosition() >= ASK_FROM_MS;
            final boolean resumeLive = mPrefs.mediaUri.equals(knownLiveUri) || (web != null && web.live);
            final long savedPosition = mPrefs.getPosition();
            legacyTvSdrResume = savedPosition > 0 && !resumeLive && isTvBox
                    && Build.VERSION.SDK_INT <= 28 && "rtd284x".equalsIgnoreCase(Build.HARDWARE)
                    && player instanceof ExoPlayer && !mPrefs.tunneling;
            if (resumeLive) askWhereToStart = false;
            checkSavedLivePosition = !resumeLive && isNetworkUri && savedPosition > 0;
            player.setMediaItem(mediaItemBuilder.build(),
                    resumeLive || savedPosition <= 0 ? C.TIME_UNSET : savedPosition);

            try {
                if (loudnessEnhancer != null) {
                    loudnessEnhancer.release();
                }
                loudnessEnhancer = new LoudnessEnhancer(audioSessionId());
            } catch (Exception e) {
                e.printStackTrace();
            }
            // a new effect starts switched off, whatever the boost
            applyVolumeBoost();
            applyEvenVolume(audioSessionId());

            notifyAudioSessionUpdate(true);

            videoLoading = true;
            pictureSeen = false;
            readyOnce = false;
            checkedOriginalAudio = false;
            automaticOriginalAudio = null;
            subtitleIdWhenAdded = null;
            identifyLengthTries = 0;

            // with a preview the film seeks once where the drag ends, else it follows the drag
            final boolean seekPreview = SeekPreview.on(this);
            if (seekPreview) {
                playerView.setTimeBarScrubbingEnabled(false);
            }
            timeBar.setPreviewing(seekPreview);
            startFrost();
            stopNoPictureWatch();

            updateLoading(true);

            if (mPrefs.getPosition() == 0L || apiAccess || apiAccessPartial || playOnLoad) {
                play = true;
            }
            if (askWhereToStart) {
                play = false;
            }
            playOnLoad = false;

            if (apiTitle != null) {
                titleView.setText(apiTitle);
            } else if (web != null) {
                titleView.setText(web.title);
            } else {
                titleView.setText(Utils.getFileName(this, mPrefs.mediaUri, false));
                resolveTitleFromServer(mPrefs.mediaUri);
            }
            autoIdentify(mPrefs.mediaUri);
            titleBar.setVisibility(View.VISIBLE);

            updateButtons(true);

            ((DoubleTapPlayerView) playerView).setDoubleTapEnabled(true);

            if (!apiAccess) {
                if (nextUriThread != null) {
                    nextUriThread.interrupt();
                }
                nextUri = null;
                nextUriThread = new Thread(() -> {
                    Uri uri = findNext();
                    if (!Thread.currentThread().isInterrupted()) {
                        nextUri = uri;
                    }
                });
                nextUriThread.start();
            }

            if (exo() != null) {
                exo().setHandleAudioBecomingNoisy(!isTvBox);
            } else if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                ((com.brouken.player.mpv.MpvPlayer) player).setHandleAudioBecomingNoisy(!isTvBox);
            }
        } else {
            playerView.showController();
        }

        player.addListener(playerListener);
        player.prepare();
        if (askWhereToStart && !isNetworkUri) {
            askWhereToStart = false;
            askWhereToStart(mPrefs.getPosition());
        }

        updateSubtitleStyle(this);

        if (restorePlayState) {
            restorePlayState = false;
            playerView.showController();
            playerView.setControllerShowTimeoutMs(PlayerActivity.CONTROLLER_TIMEOUT);
            player.setPlayWhenReady(true);
        }
    }

    private void savePlayer() {
        if (ownsPlayer()) {
            if (mBrightnessControl != null) {
                mPrefs.updateBrightness(mBrightnessControl.currentBrightnessLevel);
            }
            mPrefs.updateOrientation();

            // nothing loaded yet while a website link is looked up
            if (haveMedia && player.getCurrentMediaItem() != null) {
                // don't overwrite the position of temporarily inaccessible media
                if (player.isCurrentMediaItemSeekable() && !playingLive()) {
                    final long duration = player.getDuration() == C.TIME_UNSET ? 0L : player.getDuration();
                    // a film that ended in place may stop a few seconds short; it is still watched
                    mPrefs.updatePosition(playbackFinished && duration > 0
                            ? duration : player.getCurrentPosition(), duration);
                }
                mPrefs.updateMeta(getSelectedTrack(C.TRACK_TYPE_AUDIO),
                        getSelectedTrack(C.TRACK_TYPE_TEXT),
                        playerView.getResizeMode(),
                        playerView.getVideoSurfaceView().getScaleX(),
                        player.getPlaybackParameters().speed);
            }
        }
    }

    private String reportedAction;
    private Uri reportedUri;
    private float reportedPercent = -1;
    private long reportedAt;

    // as Nuvio does: one start a viewing, a pause only when you pause, a stop at the end or on leaving.
    // A stop short of the Settings point goes as a pause, so Simkl keeps the place without the mark.
    private void reportWatching(String action) {
        if (player == null || mPrefs.mediaUri == null || onlineController == null
                || !mPrefs.mSharedPreferences.getBoolean("watchedAuto", true)) {
            return;
        }
        final long duration = player.getDuration();
        // a live stream has no end to reach
        if (duration <= 0 || duration == C.TIME_UNSET || playingLive()) {
            return;
        }
        final com.brouken.player.online.Identity film = onlineController.rememberedForCard(mPrefs.mediaUri);
        final float percent = 100f * Math.max(0, player.getCurrentPosition()) / duration;
        final int point = com.brouken.player.tracking.Tracking.watchedPercent(this);
        // the app's own mark, whatever Simkl has heard
        if (percent >= point) {
            markWatchedHere(mPrefs.mediaUri);
        }
        final boolean stop = com.brouken.player.tracking.Tracking.STOP.equals(action);
        final boolean open = reportedAction != null && mPrefs.mediaUri.equals(reportedUri);
        if (stop && !open) {
            return;
        }
        if (stop && percent < point) {
            reportedAction = null;
            com.brouken.player.tracking.Tracking.scrobble(this, com.brouken.player.tracking.Tracking.PAUSE,
                    film, percent);
            return;
        }
        // a second start would open a new viewing; Simkl asks for none on a seek
        if (open && action.equals(reportedAction) && (!com.brouken.player.tracking.Tracking.PAUSE.equals(action)
                || (android.os.SystemClock.elapsedRealtime() - reportedAt < 8_000
                    && Math.abs(percent - reportedPercent) < 1.5f))) {
            return;
        }
        reportedAction = stop ? null : action;
        reportedUri = mPrefs.mediaUri;
        reportedPercent = percent;
        reportedAt = android.os.SystemClock.elapsedRealtime();
        com.brouken.player.tracking.Tracking.scrobble(this, action, film, percent);
    }

    // Media3 knows from the stream, a website from yt-dlp; mpv watches its length grow
    @Nullable private Uri knownLiveUri;
    private long liveRecoveredAt;
    private boolean checkSavedLivePosition;

    private boolean playingLive() {
        if (player == null) {
            return false;
        }
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(mPrefs.mediaUri);
        if (player.isCurrentMediaItemLive() || (web != null && web.live)
                || (player instanceof com.brouken.player.mpv.MpvPlayer
                    && ((com.brouken.player.mpv.MpvPlayer) player).isLiveStream())) {
            knownLiveUri = mPrefs.mediaUri;
        }
        return knownLiveUri != null && knownLiveUri.equals(mPrefs.mediaUri);
    }

    private void markWatchedHere(final Uri uri) {
        // a live stream has no end to reach
        if (uri == null || !mPrefs.mSharedPreferences.getBoolean("watchedAuto", true)
                || playingLive()) {
            return;
        }
        final com.brouken.player.online.Identity identity =
                onlineController == null ? null : onlineController.rememberedForCard(uri);
        final Watched.State state = Watched.state(mPrefs.mSharedPreferences, uri, identity);
        // a file ticked before its film was known still needs the film's own mark, with its list
        final String film = Watched.filmKey(identity);
        if (state == null || (film != null && !Watched.hasFilm(mPrefs.mSharedPreferences, film))) {
            Watched.mark(mPrefs.mSharedPreferences, uri, identity,
                    com.brouken.player.tracking.Tracking.listOf(this, Watched.filmKey(identity)));
        }
    }

    public void releasePlayer() {
        releasePlayer(true);
    }

    public void releasePlayer(boolean save) {
        if (coordinatorLayout != null) {
            coordinatorLayout.removeCallbacks(checkBuffering);
            coordinatorLayout.removeCallbacks(showLoading);
        }
        askWhereToStart = false;
        if (startPositionDialog != null) {
            startPositionDialog.dismiss();
            startPositionDialog = null;
        }
        cancelWebLookup();
        // the next film starts centred, and a pause here is not its pause
        pausedSince = 0;
        if (playerView != null) {
            playerView.resetPan();
        }
        reportWatching(com.brouken.player.tracking.Tracking.STOP);
        // the skip poller runs on a Handler and would outlive the player
        if (skipController != null) {
            skipController.stop();
        }
        if (coordinatorLayout != null) {
            releasePreviewsNow();
        }

        if (save) {
            savePlayer();
        }

        // also lowers Media3's raised cues again
        hideLockedTimeline();
        stopNoPictureWatch();
        if (seekStall != null) {
            seekStall.stop();
            seekStall = null;
        }

        if (ownsPlayer()) {
            notifyAudioSessionUpdate(false);
            if (engineUi != null) {
                engineUi.release();
                engineUi = null;
            }

            if (mediaSession != null) {
                PlaybackService.sessionChanged(null);
                sessionPlayer = null;
                mediaSession.release();
                if (sharedSession == mediaSession) {
                    sharedSession = null;
                }
                mediaSession = null;
            }

            if (player.isPlaying() && restorePlayStateAllowed) {
                restorePlayState = true;
            }
            player.removeListener(playerListener);
            playerView.clearCompatibilityTexture(player);
            if (playerView.getPlayer() == player) {
                playerView.setPlayer(null);
            }
            closeNetworkPlayback();
            if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                waitingForMpvRelease = true;
                ((com.brouken.player.mpv.MpvPlayer) player).release(() -> {
                    coordinatorLayout.removeCallbacks(mpvReleaseTimeout);
                    waitingForMpvRelease = false;
                    final boolean reopen = initializeAfterMpvRelease;
                    initializeAfterMpvRelease = false;
                    if (reopen && (alive || keptPlayingInBackground) && !isFinishing() && player == null) {
                        initializePlayer();
                    }
                });
            } else {
                player.release();
            }
            player = null;
            ownPlayer = null;
        } else if (mediaSession != null && ownPlayer != null) {
            // a newer screen owns the player; release only this screen's session
            mediaSession.release();
            mediaSession = null;
            ownPlayer = null;
        }
        closeNetworkPlayback();
        titleBar.setVisibility(View.GONE);
        updateButtons(false);
    }

    private void rememberSubtitleAddresses(
            final java.util.List<MediaItem.SubtitleConfiguration> subtitles) {
        if (subtitles == null) {
            return;
        }
        for (final MediaItem.SubtitleConfiguration subtitle : subtitles) {
            if (subtitle.uri != null) {
                sidecarSubtitleUris.add(subtitle.uri.toString());
            }
        }
    }

    private class PlayerListener implements Player.Listener {
        @Override
        public void onAudioSessionIdChanged(int audioSessionId) {
            try {
                if (loudnessEnhancer != null) {
                    loudnessEnhancer.release();
                }
                loudnessEnhancer = new LoudnessEnhancer(audioSessionId);
                applyVolumeBoost();
                applyEvenVolume(audioSessionId);
            } catch (Exception e) {
                e.printStackTrace();
            }
            notifyAudioSessionUpdate(true);
        }

        @Override
        public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
            if (playWhenReady && endedEarly && player != null) {
                endedEarly = false;
                playbackFinished = false;
                player.seekTo(0);
            }
        }

        @Override
        public void onIsPlayingChanged(boolean isPlaying) {
            // played again from the replay button or an earlier point
            if (isPlaying && playbackFinished && !nearTheEnd()) {
                playbackFinished = false;
            }
            stepBackAfterLongPause(isPlaying);
            // loading after a seek, or on a slow network, is no pause; the end is a stop
            if (isPlaying) {
                reportWatching(com.brouken.player.tracking.Tracking.START);
            } else if (player != null && player.getPlaybackState() == Player.STATE_ENDED) {
                reportWatching(com.brouken.player.tracking.Tracking.STOP);
            } else if (player == null || !player.getPlayWhenReady()
                    || player.getPlaybackState() != Player.STATE_BUFFERING) {
                reportWatching(com.brouken.player.tracking.Tracking.PAUSE);
            }

            updateButtonPlayPause();
            updateOverlayCard(isPlaying);
            if (isPlaying) {
                ensureSkipSegments();
                watchForNoPicture();
            }
            applyKeepScreenOn(isPlaying);

            if (Utils.isPiPSupported(PlayerActivity.this)) {
                if (isPlaying) {
                    updatePictureInPictureActions(R.drawable.ic_pause_24dp, R.string.exo_controls_pause_description, CONTROL_TYPE_PAUSE, REQUEST_PAUSE);
                } else {
                    updatePictureInPictureActions(R.drawable.ic_play_arrow_24dp, R.string.exo_controls_play_description, CONTROL_TYPE_PLAY, REQUEST_PLAY);
                }
            }

            if (!isScrubbing) {
                if (isPlaying) {
                    if (shortControllerTimeout) {
                        playerView.setControllerShowTimeoutMs(CONTROLLER_TIMEOUT / 3);
                        shortControllerTimeout = false;
                        restoreControllerTimeout = true;
                    } else {
                        playerView.setControllerShowTimeoutMs(CONTROLLER_TIMEOUT);
                    }
                } else {
                    playerView.setControllerShowTimeoutMs(-1);
                }
            }

            // unlock on pause or end; isPlaying also drops briefly while buffering
            if (!isPlaying && (player == null || !player.getPlayWhenReady()
                    || player.getPlaybackState() == Player.STATE_ENDED
                    || player.getPlaybackState() == Player.STATE_IDLE)) {
                PlayerActivity.locked = false;
            }
        }

        // if a seek fails to load, the position before it is the one to keep
        @Override
        public void onPositionDiscontinuity(@NonNull Player.PositionInfo oldPosition,
                                            @NonNull Player.PositionInfo newPosition,
                                            int reason) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK
                    || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                if (!seekUnconfirmed) {
                    positionBeforeSeek = oldPosition.positionMs;
                    seekUnconfirmed = true;
                }
                if (seekStall != null) {
                    seekStall.onSeek();
                }
            }
        }

        // mpv says it plays before it knows the length: the start goes once the length is in
        @Override
        public void onTimelineChanged(@NonNull final androidx.media3.common.Timeline timeline, final int reason) {
            if (playingLive() && checkSavedLivePosition && !readyOnce && player instanceof ExoPlayer) {
                checkSavedLivePosition = false;
                askWhereToStart = false;
                player.seekToDefaultPosition();
            }
            if (player != null && player.isPlaying()
                    && (reportedAction == null || !mPrefs.mediaUri.equals(reportedUri))) {
                reportWatching(com.brouken.player.tracking.Tracking.START);
            }
        }

        @SuppressLint("SourceLockedOrientationActivity")
        @Override
        public void onPlaybackStateChanged(int state) {
            // delayed so the brief rebuffer after a seek does not flash the spinner
            coordinatorLayout.removeCallbacks(showLoading);
            coordinatorLayout.removeCallbacks(checkBuffering);
            if (state == Player.STATE_BUFFERING) {
                coordinatorLayout.postDelayed(showLoading, 300);
                watchNetworkBuffering();
            } else {
                updateLoading(false);
            }

            boolean isNearEnd = false;
            final long duration = player.getDuration();
            if (duration != C.TIME_UNSET) {
                final long position = player.getCurrentPosition();
                if (position + 4000 >= duration) {
                    isNearEnd = true;
                }
            }
            setEndControlsVisible(haveMedia && (state == Player.STATE_ENDED || isNearEnd));

            if (state == Player.STATE_READY) {
                if (playingLive()) askWhereToStart = false;
                if (askWhereToStart) {
                    askWhereToStart = false;
                    askWhereToStart(mPrefs.getPosition());
                }
                readyOnce = true;
                frameRendered = true;
                seekUnconfirmed = false;

                if (videoLoading) {
                    videoLoading = false;
                    logEngineState("ready");

                    applyVideoShape();
                    wakeFrost();
                    // the length is known from here on, and the match needs it
                    autoIdentify(mPrefs.mediaUri);

                    if (duration != C.TIME_UNSET && duration > TimeUnit.MINUTES.toMillis(20)) {
                        timeBar.setKeyTimeIncrement(TimeUnit.MINUTES.toMillis(1));
                    } else {
                        timeBar.setKeyCountIncrement(20);
                    }

                    boolean switched = false;
                    if (mPrefs.frameRateMatching) {
                        if (play) {
                            if (displayManager == null) {
                                displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
                            }
                            if (displayListener == null) {
                                displayListener = new DisplayManager.DisplayListener() {
                                    @Override
                                    public void onDisplayAdded(int displayId) {

                                    }

                                    @Override
                                    public void onDisplayRemoved(int displayId) {

                                    }

                                    @Override
                                    public void onDisplayChanged(int displayId) {
                                        if (play) {
                                            play = false;
                                            displayManager.unregisterDisplayListener(this);
                                            if (player != null) {
                                                player.play();
                                            }
                                            if (playerView != null) {
                                                playerView.hideController();
                                            }
                                        }
                                    }
                                };
                            }
                            displayManager.registerDisplayListener(displayListener, null);
                        }
                        switched = Utils.switchFrameRate(PlayerActivity.this, mPrefs.mediaUri, play);
                    }
                    if (!switched) {
                        if (displayManager != null) {
                            displayManager.unregisterDisplayListener(displayListener);
                        }
                        if (play) {
                            play = false;
                            player.play();
                            // music has no picture to clear the controls off
                            if (!audioOnlyShown) {
                                playerView.hideController();
                            }
                        }
                    }

                    updateLoading(false);

                    // a saved speed is set even at 1x, to undo the previous film's
                    final float speed = mPrefs.speedForUri(mPrefs.mediaUri);
                    if (speed <= 0.99f || speed >= 1.01f
                            || mPrefs.hasSpeedForUri(mPrefs.mediaUri)) {
                        player.setPlaybackSpeed(speed);
                    }
                    restoreDelays();
                    maybeWarnAboutCapability();
                    if (!apiAccess) {
                        setSelectedTracks(restoringStartupText ? null : mPrefs.subtitleTrackId, mPrefs.audioTrackId);
                        // mpv may still be adding the subtitles; this one is chosen when it arrives
                        subtitleIdWhenAdded = !restoringStartupText && player instanceof com.brouken.player.mpv.MpvPlayer
                                && ((com.brouken.player.mpv.MpvPlayer) player).isAddingSubtitles()
                                && getTrackGroupFromFormatId(C.TRACK_TYPE_TEXT, mPrefs.subtitleTrackId) == null
                                ? mPrefs.subtitleTrackId : null;
                    }
                    // order: the launching app's subtitle, then this film's picks, then the show's
                    if (!restoringStartupText) showLaunchSubtitle();
                    loadAudioPick();
                    applyTrackPicks();
                }
                if (readySamiMedia != null) {
                    playerView.post(PlayerActivity.this::addPreparedSami);
                }
            } else if (state == Player.STATE_ENDED) {
                if (playingLive() && Utils.isSupportedNetworkUri(mPrefs.mediaUri)) {
                    final boolean endedPlaylist = player instanceof ExoPlayer && player.isCurrentMediaItemLive()
                            && !player.isCurrentMediaItemDynamic()
                            || player instanceof com.brouken.player.mpv.MpvPlayer
                            && ((com.brouken.player.mpv.MpvPlayer) player).isLivePlaylistFinished();
                    if (!endedPlaylist && !reconnectBrokenStream("live playlist ended")) {
                        showStreamRetry(false);
                    }
                    return;
                }
                // mpv also ends a stream that broke off; only near the end is it the film's
                if (player.getDuration() == C.TIME_UNSET || nearTheEnd()) {
                    onFilmEnded();
                } else if ((pictureSeen || reconnectAttempt >= 0) && Utils.isSupportedNetworkUri(mPrefs.mediaUri)) {
                    if (endsWhereItBrokeOff()
                            || !reconnectBrokenStream("ended at " + player.getCurrentPosition() + "ms")) {
                        onFilmEnded();
                    }
                }
            }
        }


        @Override
        public void onRenderedFirstFrame() {
            pictureSeen = true;
            playlistMovedOn = false;
            if (reconnectAttempt >= 0) {
                android.util.Log.i(Utils.TAG, "Stream back after " + (reconnectAttempt + 1) + " tries");
                reconnectAttempt = -1;
                if (playingLive()) liveRecoveredAt = SystemClock.elapsedRealtime();
            }
            stopNoPictureWatch();
            if (player != null && player.isPlaying()) watchForNoPicture();
            if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                if (rememberMpvOnFrame) {
                    mPrefs.rememberMpv();
                } else if (strikeMpvOnFrame) {
                    mPrefs.strikeMpv();
                }
                rememberMpvOnFrame = false;
                strikeMpvOnFrame = false;
            }
            Utils.log("First frame on "
                    + (player instanceof com.brouken.player.mpv.MpvPlayer ? "mpv" : "media3"));
            // a playlist's tile moves here only now, so a video that won't play never takes it
            final com.brouken.player.ytdlp.WebVideo shown = webVideoFor(mPrefs.mediaUri);
            if (shown != null && com.brouken.player.ytdlp.WebQueue.listOf(mPrefs.mediaUri) != null) {
                History.playedInList(mPrefs.mSharedPreferences, mPrefs.mediaUri, shown.thumbnail, shown.title);
                if (webQueue != null && webQueue.indexOf(mPrefs.mediaUri) >= 0) {
                    History.setListPlace(mPrefs.mSharedPreferences, webQueue.listId,
                            webQueue.indexOf(mPrefs.mediaUri) + 1, webQueue.entries.size());
                }
            }
            if (com.brouken.player.network.NetworkProvider.isRemote(mPrefs.mediaUri)
                    && History.find(mPrefs.mSharedPreferences, mPrefs.mediaUri) == null) {
                History.record(mPrefs.mSharedPreferences, mPrefs.mediaUri, mPrefs.mediaType);
            }
            // only a drawn frame counts as played, keeping dead links out of history
            History.markPlayed(mPrefs.mSharedPreferences, mPrefs.mediaUri);
            // taken off Recent on this device, it comes back once played again
            if (mPrefs.mediaUri != null) {
                Prefs.setHiddenHere(mPrefs.mSharedPreferences, mPrefs.mediaUri.toString(), false);
            }
        }

        @Override
        public void onVideoSizeChanged(@NonNull androidx.media3.common.VideoSize videoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                lastVideoSize = videoSize;
            }
            applyVideoShape();
            updateMetaLine();
        }

        @Override
        public void onTracksChanged(@NonNull Tracks tracks) {
            applyLegacyTvVideoOutput(tracks);
            updateQualityButton(webVideoFor(mPrefs.mediaUri));
            if (mPrefs.mediaUri != null && tracks.containsType(C.TRACK_TYPE_TEXT)) {
                final SubtitleBadges subtitles = new SubtitleBadges("");
                for (Tracks.Group group : tracks.getGroups()) {
                    if (group.getType() != C.TRACK_TYPE_TEXT) continue;
                    for (int index = 0; index < group.length; index++) {
                        final Format format = group.getTrackFormat(index);
                        final boolean loaded = (format.roleFlags & C.ROLE_FLAG_SUPPLEMENTARY) != 0;
                        subtitles.add(SubtitleBadges.trackFormat(format.sampleMimeType, format.codecs),
                                loaded ? SubtitleBadges.EXTERNAL : SubtitleBadges.INTEGRATED);
                    }
                }
                final String key = "subtitleFormats:" + mPrefs.mediaUri;
                final String badge = subtitles.label();
                if (!badge.equals(mPrefs.mSharedPreferences.getString(key, ""))) {
                    mPrefs.mSharedPreferences.edit().putString(key, badge).apply();
                }
            }

            showAudioOnlyLook(tracks);
            if (player != null && player.isPlaying() && tracks.containsType(C.TRACK_TYPE_VIDEO)) {
                watchForNoPicture();
            }
            selectSubtitleWhenAdded();
            selectPendingSubtitle(tracks);
            applyCarriedTracks(tracks);
            applyTrackPicks();
            pickOriginalAudio(tracks);
            keepSubtitleButtonEnabled();
            updateMetaLine();
            logEngineState("tracks");
            final boolean unplayable = hasUnplayableVideo(tracks);
            if (BuildConfig.DEBUG) {
                Utils.log("Tracks: " + tracks.getGroups().size() + " groups, unplayable video: " + unplayable);
            }
            if (unplayable) {
                // no decoder for the picture is the format; no video track at all is a guess
                tryMpvFallback(unplayableReason, unplayableMessage,
                        unplayableMessage == R.string.engine_switch_video_format);
            }
        }

        @Nullable
        private String unplayableReason;
        private int unplayableMessage = R.string.engine_fallback_mpv;

        private boolean hasUnplayableVideo(final Tracks tracks) {
            if (tracks.getGroups().isEmpty()) {
                return false; // nothing known yet
            }

            boolean sawVideo = false;
            Format first = null;
            for (final Tracks.Group group : tracks.getGroups()) {
                if (group.getType() != C.TRACK_TYPE_VIDEO) {
                    continue;
                }
                sawVideo = true;
                for (int i = 0; i < group.length; i++) {
                    // past the decoder's stated limits usually still plays, as ExoPlayer assumes
                    if (group.isTrackSupported(i, /* allowExceedsCapabilities= */ true)) {
                        return false;
                    }
                    if (first == null) {
                        first = group.getTrackFormat(i);
                    }
                }
            }
            if (sawVideo) {
                final String codec = first == null ? null
                        : first.codecs != null ? first.codecs : first.sampleMimeType;
                unplayableReason = "no decoder for " + (codec == null ? "?" : codec);
                unplayableMessage = R.string.engine_switch_video_format;
                return true;
            }

            unplayableReason = "no video track found";
            unplayableMessage = R.string.engine_switch_no_video;
            return looksLikeVideo();
        }

        private boolean looksLikeVideo() {
            if (mPrefs.mediaType != null && mPrefs.mediaType.startsWith("video/")) {
                return true;
            }
            final String name = mPrefs.mediaUri == null
                    ? null
                    : Utils.getFileName(PlayerActivity.this, mPrefs.mediaUri, true);
            return name != null && name.matches(
                    "(?i).*\\.(mkv|mp4|m4v|avi|mov|wmv|asf|flv|ts|m2ts|mpg|mpeg|vob|webm|ogv|rm|rmvb|3gp|divx)$");
        }
        @Override
        public void onPlayerError(PlaybackException error) {
            if (!pictureSeen && manifestExtractors != null
                    && error.getCause() instanceof androidx.media3.exoplayer.source.UnrecognizedInputFormatException) {
                final String mime = manifestExtractors.manifestMime();
                if (mime != null && mPrefs.mediaUri != null) {
                    detectedManifestUri = mPrefs.mediaUri;
                    detectedManifestMime = mime;
                    final boolean startPlaying = play || askWhereToStart || player.getPlayWhenReady();
                    final Player failed = player;
                    coordinatorLayout.post(() -> {
                        if ((alive || keptPlayingInBackground) && player == failed && ownsPlayer()) {
                            releasePlayer(false);
                            playOnLoad = startPlaying;
                            initializePlayer();
                        }
                    });
                    return;
                }
            }
            final boolean offline = Utils.playbackIsOffline(PlayerActivity.this, mPrefs.mediaUri);
            if (playingLive() && Utils.isSupportedNetworkUri(mPrefs.mediaUri)
                    && (pictureSeen || readyOnce || reconnectAttempt >= 0)
                    && (isConnectionError(error) || error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                        || error instanceof ExoPlaybackException
                            && ((ExoPlaybackException) error).type == ExoPlaybackException.TYPE_SOURCE)) {
                if (!reconnectBrokenStream(error.getErrorCodeName())) showStreamRetry(offline);
                return;
            }
            final boolean waitingToResume = startPositionDialog != null && startPositionDialog.isShowing();
            if (isConnectionError(error) && (offline || waitingToResume)) {
                askWhereToStart = false;
                if (startPositionDialog != null) startPositionDialog.dismiss();
                reconnectAttempt = -1;
                updateLoading(false);
                Utils.showPlaybackConnectionError(PlayerActivity.this, offline);
                return;
            }
            if (!offline && !pictureSeen && reconnectAttempt < 0 && canRetryNetworkOpen(error)
                    && retryNetworkOpen()) {
                return;
            }
            if (!offline && !pictureSeen && reconnectAttempt < 0 && retryBundledMpv(false)) return;
            // a reopen that fails while the host is still down: try again, later
            if (reconnectAttempt >= 0) {
                if (reconnectBrokenStream(error.getErrorCodeName())) {
                    return;
                }
                if (brokeOffNearTheEnd()) {
                    endInPlace(error);
                } else {
                    showStreamGone(error);
                }
                return;
            }
            if (!pictureSeen && webVideo != null && webVideo.page.equals(mPrefs.mediaUri)
                    && !retriedWebSource && (isConnectionError(error)
                    || error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                    || error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)) {
                retriedWebSource = true;
                com.brouken.player.ytdlp.WebVideo.clearLookup(PlayerActivity.this, webVideo.page);
                webVideo = null;
                final Player failed = player;
                playerView.post(() -> {
                    if (alive && player == failed && ownsPlayer()) {
                        rebuildPlayer();
                    }
                });
                return;
            }
            if (!pictureSeen) {
                android.util.Log.w(Utils.TAG, "Media3 error before the first frame", error);
            }
            if (pictureSeen && nearTheEnd()) {
                endInPlace(error);
                return;
            }
            if (pictureSeen && Utils.isSupportedNetworkUri(mPrefs.mediaUri) && isConnectionError(error)
                    && endsWhereItBrokeOff()) {
                endInPlace(error);
                return;
            }
            // played, then lost its host: reconnect rather than switch engine or rebuild
            if (pictureSeen && !seekUnconfirmed && Utils.isSupportedNetworkUri(mPrefs.mediaUri)
                    && isConnectionError(error)) {
                if (!reconnectBrokenStream(error.getErrorCodeName())) {
                    // dropped again and again without playing on
                    if (brokeOffNearTheEnd()) {
                        endInPlace(error);
                    } else {
                        showStreamGone(error);
                    }
                }
                return;
            }
            if (canRetryNetworkOpen(error) && (Utils.isSupportedNetworkUri(mPrefs.mediaUri)
                    || com.brouken.player.network.NetworkProvider.isRemote(mPrefs.mediaUri))) {
                updateLoading(false);
                showStreamRetry(offline);
                return;
            }
            // a film remembered for mpv that fails there too goes back to Media3 next time
            if (!pictureSeen && !mpvFallbackActive && "auto".equals(mPrefs.playbackEngine)
                    && player instanceof com.brouken.player.mpv.MpvPlayer && mPrefs.startsOnMpv()) {
                mPrefs.forgetMpv();
            }
            if (tryMpvFallback(error.getErrorCodeName().replace("ERROR_CODE_", "")
                    .replace('_', ' ').toLowerCase(java.util.Locale.ROOT), fallbackMessage(error),
                    formatProblem(error))) {
                return;
            }
            updateLoading(false);
            if (offerOtherEngine()) {
                return;
            }
            if (error instanceof ExoPlaybackException) {
                final ExoPlaybackException exoPlaybackException = (ExoPlaybackException) error;
                if (exoPlaybackException.type == ExoPlaybackException.TYPE_SOURCE) {
                    recoverFromSourceError(exoPlaybackException);
                    return;
                }
                if (controllerVisible && controllerVisibleFully) {
                    showError(exoPlaybackException);
                } else {
                    errorToShow = exoPlaybackException;
                }
                return;
            }
            // everything mpv raises ends up here
            PlaybackError.show(PlayerActivity.this, error,
                    useMpvEngine() ? "mpv" : "media3",
                    mPrefs.mediaUri == null ? null : mPrefs.mediaUri.toString());
        }
    }

    private void applyLegacyTvVideoOutput(final Tracks tracks) {
        if (!legacyTvSdrResume || exo() == null) return;
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO || !group.isSelected()) continue;
            if (group.length != 1) return;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSelected(i)) continue;
                final Format format = group.getTrackFormat(i);
                if (!androidx.media3.common.MimeTypes.VIDEO_H264.equals(format.sampleMimeType)
                        || format.rotationDegrees != 0
                        || androidx.media3.common.ColorInfo.isTransferHdr(format.colorInfo)
                        || (format.colorInfo != null && format.colorInfo.lumaBitdepth > 8)) return;
                if (playerView.useCompatibilityTexture(player)) {
                    legacyTvSdrResume = false;
                    Utils.log("Using texture output for resumed SDR video on legacy Realtek TV");
                }
                return;
            }
        }
    }

    private boolean seekUnconfirmed;
    private long positionBeforeSeek;
    @Nullable
    private com.brouken.player.engine.Media3SeekStall seekStall;

    // Media3 reports no error when a seek loads everything but its target
    private void onMedia3SeekStalled() {
        if (player == null || !ownsPlayer() || !(player instanceof ExoPlayer)) {
            return;
        }
        Utils.log("Seek stalled: the stream is loading, but not the part asked for");
        recoverFromSourceError(ExoPlaybackException.createForSource(
                new java.io.IOException("The stream kept loading, but not the part asked for"),
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED));
    }

    // measured from the frames when the file gives no rate; for the details line
    private float measuredFrameRate;
    // decoder's MediaFormat.COLOR_TRANSFER_*, for containers that never say; 0 unknown
    private int measuredTransfer;

    // the last stretch, where a failing link or a short tail means the film is over
    private static final long END_MARGIN_MS = 10_000;
    // ended in place by an error, so play starts the film again from the beginning
    private boolean endedEarly;

    private boolean nearTheEnd() {
        if (player == null) {
            return false;
        }
        final long duration = player.getDuration();
        // a short clip gets a quarter of itself, or its real end reads as a dropped stream
        // and it opens again from the start (a 10 s Short played twice)
        return duration != C.TIME_UNSET && duration > 0
                && player.getCurrentPosition() >= duration - Math.min(END_MARGIN_MS, duration / 4);
    }

    // the film stays on its last picture; Back tells a launching app it finished
    private static final long LONG_PAUSE_MS = 60_000;
    private long pausedSince;

    private void stepBackAfterLongPause(final boolean isPlaying) {
        if (player == null) {
            return;
        }
        if (!isPlaying) {
            if (!player.getPlayWhenReady() && player.getPlaybackState() == Player.STATE_READY) {
                pausedSince = android.os.SystemClock.elapsedRealtime();
            }
            return;
        }
        final long since = pausedSince;
        pausedSince = 0;
        final int seconds = mPrefs.rewindAfterPauseSeconds();
        if (since == 0 || seconds <= 0 || isScrubbing
                || android.os.SystemClock.elapsedRealtime() - since < LONG_PAUSE_MS
                || !player.isCurrentMediaItemSeekable()) {
            return;
        }
        final long back = Math.max(0, player.getCurrentPosition() - seconds * 1000L);
        player.seekTo(back);
        Utils.showText(playerView, "−" + seconds + " s", 1500);
    }

    private static final int ASK_AFTER_FILMS = 3;
    private int filmsWithoutTouch;

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        filmsWithoutTouch = 0;
    }

    private void askStillWatching(final Uri next) {
        player.setPlayWhenReady(false);
        Utils.showFocused(new AlertDialog.Builder(this)
                .setTitle(R.string.still_watching_title)
                .setMessage(rememberedName(next))
                .setNegativeButton(R.string.still_watching_stop, null)
                .setPositiveButton(R.string.still_watching_go_on, (dialog, which) -> {
                    filmsWithoutTouch = 0;
                    playInFolder(next);
                })
                .create(), AlertDialog.BUTTON_POSITIVE);
    }

    private void onFilmEnded() {
        playbackFinished = true;
        // read before onPlaybackEnded, which cancels it
        final boolean sleepWantedThisEnding =
                sleepTimer != null && sleepTimer.willStopAtEndOfFile();
        if (sleepTimer != null) {
            sleepTimer.onPlaybackEnded(player);
        }
        // a website playlist plays on as the site does; the setting is for a folder of files
        final boolean inPlaylist = webQueue != null && webQueue.indexOf(mPrefs.mediaUri) >= 0;
        if ((mPrefs.autoPlayNext || inPlaylist || audioQueue != null)
                && neighbours.next != null && !sleepWantedThisEnding) {
            playlistMovedOn = inPlaylist;
            if (audioQueue != null) {
                playInFolder(neighbours.next);
                return;
            }
            filmsWithoutTouch++;
            if (mPrefs.askStillWatching() && filmsWithoutTouch >= ASK_AFTER_FILMS && !isInPip()) {
                askStillWatching(neighbours.next);
                return;
            }
            playInFolder(neighbours.next);
        }
    }

    // an expired link or cut-short tail after playing: a reload would only fail again
    private void endInPlace(final PlaybackException error) {
        android.util.Log.i(Utils.TAG, "Error in the last seconds, taken as the end: "
                + error.getErrorCodeName());
        endedEarly = true;
        seekUnconfirmed = false;
        updateLoading(false);
        if (player != null) {
            player.setPlayWhenReady(false);
            // a stalled tail would go on loading
            if (player instanceof ExoPlayer && player.getPlaybackState() != Player.STATE_IDLE) {
                player.stop();
            }
        }
        onFilmEnded();
        if (!playerView.isControllerFullyVisible()) {
            playerView.showController();
        }
    }

    // the engine stops retrying a dropped host (mpv after about 20 s), so reopen it
    private static final long[] RECONNECT_WAITS_MS = {3_000, 10_000, 20_000, 40_000};
    // which wait is next; -1 when not reconnecting
    private int reconnectAttempt = -1;
    // playing when it broke off; a film paused by hand stays paused
    private boolean reconnectPlaying;
    // a file shorter than its header says breaks off at the same place every time
    private long brokeOffAtMs = C.TIME_UNSET;
    private static final long SAME_SPOT_MS = 3_000;

    private boolean endsWhereItBrokeOff() {
        if (brokeOffAtMs == C.TIME_UNSET || player == null) {
            return false;
        }
        final long now = seekUnconfirmed ? positionBeforeSeek : player.getCurrentPosition();
        if (Math.abs(now - brokeOffAtMs) > SAME_SPOT_MS) {
            return false;
        }
        android.util.Log.i(Utils.TAG, "Ended again at " + now + "ms, where it broke off before: the end");
        brokeOffAtMs = C.TIME_UNSET;
        reconnectAttempt = -1;
        dropsInARow = 0;
        return true;
    }

    // a dropped, refused or silent connection, not a host that said no (404, 403)
    private static boolean isConnectionError(final PlaybackException error) {
        return error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT;
    }

    // only playing well past the last break resets this; every reopen shows a picture
    private int dropsInARow;
    // a seek away counts too
    private static final long RECOVERED_AFTER_MS = 30_000;
    // giving up this close to the end finishes the film rather than showing an error
    private static final long GIVE_UP_AS_END_MS = 120_000;
    private long brokeOffDurationMs = C.TIME_UNSET;

    private boolean brokeOffNearTheEnd() {
        return brokeOffAtMs != C.TIME_UNSET && brokeOffDurationMs != C.TIME_UNSET
                && brokeOffAtMs >= brokeOffDurationMs - GIVE_UP_AS_END_MS;
    }

    // it never came back: say so, without offering the other engine
    @Nullable
    private com.brouken.player.ytdlp.WebVideo webVideoFor(@Nullable final Uri uri) {
        return webVideo != null && uri != null && webVideo.page.equals(uri) && webVideo.fresh() ? webVideo : null;
    }

    // true while a website link waits for yt-dlp; the player is built again with its answer
    private boolean lookUpOnWeb() {
        final Uri uri = mPrefs.mediaUri;
        if (webVideoFor(uri) != null || uri.equals(webDirect)
                || !com.brouken.player.ytdlp.WebLookup.applies(this, uri, apiHeaders, mPrefs.mediaType,
                        apiAccess || apiAccessPartial)) {
            return false;
        }
        if (!com.brouken.player.ytdlp.YtDlp.installed(this)) {
            if (!com.brouken.player.ytdlp.WebVideo.isYouTube(uri)) {
                return false;
            }
            new AlertDialog.Builder(this)
                    .setTitle(R.string.web_needs_download_title)
                    .setMessage(R.string.web_needs_download)
                    .setPositiveButton(R.string.web_open_settings, (d, w) -> openWebsitesSettings())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        }
        if (webLookup != null && uri.equals(webLookup.uri)) {
            updateLoading(true);
            return true;
        }
        cancelWebLookup();
        updateLoading(true);
        titleView.setText(getString(R.string.web_getting, uri.getHost().replaceFirst("^(www|m)\\.", "")));
        titleBar.setVisibility(View.VISIBLE);
        playerView.showController();
        final boolean force = forceWebLookup;
        forceWebLookup = false;
        webLookup = new com.brouken.player.ytdlp.WebLookup(this, uri, force, (video, failure) -> {
            webLookup = null;
            if (isFinishing() || !uri.equals(mPrefs.mediaUri)) {
                return;
            }
            if (failure != null) {
                updateLoading(false);
                showWebFailure(failure);
                return;
            }
            if (video == null) {
                webDirect = uri;
            } else {
                webVideo = video;
                // not for a playlist, whose tile takes the picture once the video plays, nor after Remove
                // in Film info, which leaves it plain
                if (com.brouken.player.ytdlp.WebQueue.listOf(uri) == null
                        && (onlineController == null || !onlineController.leftPlain(uri))) {
                    History.setIdentified(mPrefs.mSharedPreferences, uri, video.thumbnail, video.title);
                }
                // the site, not a piece of the link, under the title in Recent
                if (uri.getHost() != null) {
                    History.rename(mPrefs.mSharedPreferences, uri,
                            uri.getHost().replaceFirst("^(www|m)\\.", ""), History.NAME_LAUNCHER);
                }
            }
            initializePlayer();
            // "Let me know" updates: told once per version
            final String waiting = com.brouken.player.ytdlp.YtDlp.waiting(this);
            if (video != null && waiting != null
                    && com.brouken.player.ytdlp.YtDlp.UPDATES_ASK.equals(com.brouken.player.ytdlp.YtDlp.updates(this))
                    && !waiting.equals(mPrefs.mSharedPreferences.getString("ytdlpToldAbout", null))) {
                mPrefs.mSharedPreferences.edit().putString("ytdlpToldAbout", waiting).apply();
                Utils.showText(playerView, getString(R.string.ytdlp_waiting_note), 4000);
            }
        });
        return true;
    }

    private void cancelWebLookup() {
        if (webLookup != null) {
            webLookup.cancel();
            webLookup = null;
        }
    }

    private boolean sharePlaybackTitle() {
        final Uri uri = mPrefs.mediaUri;
        if (uri == null) {
            return false;
        }

        final Intent share = new Intent(Intent.ACTION_SEND);
        if (Utils.isSupportedNetworkUri(uri)) {
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, withoutLogin(uri));
            share.putExtra(Intent.EXTRA_SUBJECT, titleView.getText().toString());
        } else if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            share.setType(mPrefs.mediaType == null ? "video/*" : mPrefs.mediaType);
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            return false;
        }

        try {
            startActivity(Intent.createChooser(share, null));
            return true;
        } catch (android.content.ActivityNotFoundException e) {
            Utils.log("Nothing on this device takes a share");
            return false;
        }
    }

    private static String withoutLogin(final Uri uri) {
        final String login = uri.getEncodedUserInfo();
        return login == null ? uri.toString() : uri.toString().replaceFirst(
                java.util.regex.Pattern.quote(login + "@"), "");
    }

    // two kinds only: one that may pass (a busy or blocking site, the network), and one that never
    // will (copy protection, no video on the page); yt-dlp's own words go to the log
    private void showWebFailure(final com.brouken.player.ytdlp.WebVideo.Failure failure) {
        android.util.Log.i(Utils.TAG, "Website failure " + failure.kind + ": " + failure.getMessage());
        final Uri skipTo = playlistMovedOn && webQueue != null ? webQueue.next(mPrefs.mediaUri) : null;
        if (skipTo != null) {
            Utils.showText(playerView, getString(R.string.web_queue_skipped), 3000);
            playInFolder(skipTo);
            return;
        }
        final boolean never = failure.kind == com.brouken.player.ytdlp.WebVideo.Failure.DRM
                || failure.kind == com.brouken.player.ytdlp.WebVideo.Failure.UNSUPPORTED
                || failure.kind == com.brouken.player.ytdlp.WebVideo.Failure.REGION;
        final Uri failedPage = mPrefs.mediaUri;
        dismissWebFailure();
        final AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(never ? R.string.web_failed_never
                        : failure.kind == com.brouken.player.ytdlp.WebVideo.Failure.NETWORK
                        ? R.string.playback_stream_unresponsive : R.string.web_failed_title)
                .setNegativeButton(R.string.web_close, null);
        if (!never) {
            builder.setMessage(failure.kind == com.brouken.player.ytdlp.WebVideo.Failure.NETWORK
                            ? R.string.playback_stream_retry_help : R.string.web_failed_later)
                    .setPositiveButton(R.string.web_try_again, (d, w) -> {
                        if (!java.util.Objects.equals(failedPage, mPrefs.mediaUri)) return;
                        cancelWebLookup();
                        webVideo = null;
                        webDirect = null;
                        forceWebLookup = true;
                        retriedWebSource = false;
                        playOnLoad = true;
                        initializePlayer();
                    });
        }
        webFailureDialog = builder.show();
    }

    private void dismissWebFailure() {
        if (webFailureDialog != null) {
            webFailureDialog.dismiss();
            webFailureDialog = null;
        }
    }

    private void openWebsitesSettings() {
        startActivity(new Intent(this, SettingsActivity.class)
                .putExtra(SettingsActivity.EXTRA_PAGE, "screen_websites"));
    }

    private void updateQualityButton(@Nullable final com.brouken.player.ytdlp.WebVideo web) {
        if (buttonQuality == null) return;
        final boolean webChoices = web != null && web.choices.size() > 1;
        final boolean streamChoices = mPrefs.mediaUri != null && History.isNetworkUri(mPrefs.mediaUri)
                && videoTrackCount() > 1;
        buttonQuality.setVisibility(webChoices || streamChoices ? View.VISIBLE : View.GONE);
    }

    private void showQualityMenu() {
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(mPrefs.mediaUri);
        if (player == null) {
            return;
        }
        if (web == null || web.choices.size() <= 1) {
            showVideoMenu(R.string.controls_name_quality);
            return;
        }
        hideOverlayCardForNow();
        final List<com.brouken.player.online.ListPicker.Row> rows = new ArrayList<>();
        for (int i = 0; i < web.choices.size(); i++) {
            final com.brouken.player.ytdlp.WebVideo.Choice choice = web.choices.get(i);
            final boolean current = i == web.picked;
            final String title = choice.audioOnly ? getString(R.string.web_audio_only) : choice.label;
            rows.add(new com.brouken.player.online.ListPicker.Row() {
                @NonNull
                @Override
                public String title() {
                    return title;
                }

                @Nullable
                @Override
                public String detail() {
                    return choice.detail.isEmpty() ? null : choice.detail;
                }

                @Override
                public boolean current() {
                    return current;
                }
            });
        }
        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(R.string.controls_name_quality), rows, index -> {
                    if (index == web.picked) {
                        return;
                    }
                    web.picked = index;
                    reloadForQuality();
                }));
    }

    private void reloadForQuality() {
        captureTrackSelection();
        mPrefs.updatePosition(player.getCurrentPosition(),
                player.getDuration() == C.TIME_UNSET ? 0L : player.getDuration());
        restorePlayState = player.getPlayWhenReady();
        initializePlayer();
    }

    private void showStreamGone(final PlaybackException error) {
        updateLoading(false);
        if (canRetryNetworkOpen(error)) {
            showStreamRetry(Utils.playbackIsOffline(this, mPrefs.mediaUri));
            return;
        }
        if (error instanceof ExoPlaybackException) {
            if (controllerVisible && controllerVisibleFully) {
                showError((ExoPlaybackException) error);
            } else {
                errorToShow = (ExoPlaybackException) error;
                playerView.showController();
            }
        } else {
            PlaybackError.show(PlayerActivity.this, error, useMpvEngine() ? "mpv" : "media3",
                    mPrefs.mediaUri == null ? null : mPrefs.mediaUri.toString());
        }
    }

    private boolean reconnectBrokenStream(final String why) {
        final Uri interrupted = mPrefs.mediaUri;
        final boolean live = playingLive();
        if (live && liveRecoveredAt > 0 && SystemClock.elapsedRealtime() - liveRecoveredAt > RECOVERED_AFTER_MS) {
            dropsInARow = 0;
        }
        liveRecoveredAt = 0;
        final long safe = !live && player != null && ownsPlayer() && pictureSeen
                ? (seekUnconfirmed ? positionBeforeSeek : player.getCurrentPosition()) : C.TIME_UNSET;
        if (brokeOffAtMs != C.TIME_UNSET && safe != C.TIME_UNSET
                && Math.abs(safe - brokeOffAtMs) > RECOVERED_AFTER_MS) {
            dropsInARow = 0;
        }
        if (player != null && player.getDuration() != C.TIME_UNSET) {
            brokeOffDurationMs = player.getDuration();
        }
        if (dropsInARow >= RECONNECT_WAITS_MS.length) {
            android.util.Log.i(Utils.TAG, "Stream broke off (" + why + ") " + dropsInARow
                    + " times without playing on: not opened again");
            reconnectAttempt = -1;
            dropsInARow = 0;
            return false;
        }
        if (reconnectAttempt < 0) {
            // mpv pauses itself at the end of what it had
            reconnectPlaying = player == null || player.getPlayWhenReady()
                    || player.getPlaybackState() == Player.STATE_ENDED;
        }
        reconnectAttempt = dropsInARow;
        final long wait = RECONNECT_WAITS_MS[dropsInARow];
        dropsInARow++;
        android.util.Log.i(Utils.TAG, "Stream broke off (" + why + "), opening it again in "
                + wait + "ms, try " + dropsInARow);
        if (safe != C.TIME_UNSET && safe > 0) {
            mPrefs.updatePosition(safe,
                    player.getDuration() == C.TIME_UNSET ? 0L : player.getDuration());
            brokeOffAtMs = safe;
        }
        if (stopReconnectWhileOffline(interrupted)) return true;
        seekUnconfirmed = false;
        // posted, so it runs outside the engine's listener dispatch
        // also behind the lock screen, where the playback service keeps the network on
        coordinatorLayout.post(() -> {
            if ((!alive && !keptPlayingInBackground) || reconnectAttempt < 0
                    || !java.util.Objects.equals(interrupted, mPrefs.mediaUri)) {
                return;
            }
            releasePlayer(false);
            updateLoading(true);
            coordinatorLayout.postDelayed(() -> {
                if ((alive || keptPlayingInBackground) && player == null && haveMedia
                        && reconnectAttempt >= 0 && java.util.Objects.equals(interrupted, mPrefs.mediaUri)
                        && !stopReconnectWhileOffline(interrupted)) {
                    playOnLoad = reconnectPlaying;
                    initializePlayer();
                }
            }, wait);
        });
        return true;
    }

    private boolean stopReconnectWhileOffline(Uri uri) {
        if (!Utils.playbackIsOffline(this, uri)) return false;
        reconnectAttempt = -1;
        updateLoading(false);
        if (alive) Utils.showPlaybackConnectionError(this, true);
        return true;
    }

    private long sourceRetryAtMs;
    private static final long SOURCE_RETRY_INTERVAL_MS = 60_000;

    // rebuilds once; a second failure within a minute is shown
    private void recoverFromSourceError(final ExoPlaybackException error) {
        if (pictureSeen && nearTheEnd()) {
            endInPlace(error);
            return;
        }
        final Uri interrupted = mPrefs.mediaUri;
        final boolean wasPlaying = player != null && player.getPlayWhenReady();
        if (player != null && ownsPlayer()) {
            final long safe = seekUnconfirmed ? positionBeforeSeek : player.getCurrentPosition();
            if (safe > 0 && player.isCurrentMediaItemSeekable()) {
                mPrefs.updatePosition(safe,
                        player.getDuration() == C.TIME_UNSET ? 0L : player.getDuration());
            }
        }
        seekUnconfirmed = false;
        releasePlayer(false);

        final long now = android.os.SystemClock.elapsedRealtime();
        if (haveMedia && (alive || keptPlayingInBackground) && now - sourceRetryAtMs > SOURCE_RETRY_INTERVAL_MS) {
            sourceRetryAtMs = now;
            Utils.log("Source error, rebuilding once: " + error.getMessage());
            // posted, so it runs outside the failed player's listener dispatch
            coordinatorLayout.post(() -> {
                if ((alive || keptPlayingInBackground) && player == null && haveMedia
                        && java.util.Objects.equals(interrupted, mPrefs.mediaUri)
                        && !stopReconnectWhileOffline(interrupted)) {
                    rebuiltMidFilm = true;
                    playOnLoad = wasPlaying;
                    initializePlayer();
                }
            });
            return;
        }
        if (controllerVisible && controllerVisibleFully) {
            showError(error);
        } else {
            errorToShow = error;
            playerView.showController();
        }
    }

    private static final long[] STARTUP_RETRY_DELAYS_MS = {1_500, 4_000};
    private int networkOpenRetries;
    private boolean retriedMedia3Picture;
    private boolean retriedMpvPicture;
    private boolean bundledMpvForCurrentVideo;

    private boolean canRetryNetworkOpen(final PlaybackException error) {
        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                || error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) return true;
        if (error.errorCode != PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) return false;
        if (error.getCause() instanceof androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
            final int status = ((androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)
                    error.getCause()).responseCode;
            return status == 408 || status == 502 || status == 503 || status == 504;
        }
        return player instanceof com.brouken.player.mpv.MpvPlayer
                && error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
                && error.getMessage() != null
                && java.util.regex.Pattern.compile("\\b(?:408|502|503|504)\\b").matcher(error.getMessage()).find();
    }

    private boolean retryNetworkOpen() {
        if (networkOpenRetries >= STARTUP_RETRY_DELAYS_MS.length
                || !com.brouken.player.network.NetworkProvider.isRemote(mPrefs.mediaUri)
                && !Utils.isSupportedNetworkUri(mPrefs.mediaUri)) return false;
        if (!retryStartup("network open", false, STARTUP_RETRY_DELAYS_MS[networkOpenRetries])) return false;
        networkOpenRetries++;
        return true;
    }

    private boolean retryStartup(String reason, boolean savePosition, long delayMs) {
        return retryStartup(reason, savePosition, delayMs, null);
    }

    private boolean retryStartup(String reason, boolean savePosition, long delayMs,
                                 @Nullable Runnable beforeReopen) {
        return retryStartup(reason, savePosition, delayMs, beforeReopen, false);
    }

    private boolean retryStartup(String reason, boolean savePosition, long delayMs,
                                 @Nullable Runnable beforeReopen, boolean allowAfterFrame) {
        if (player == null || !haveMedia || !ownsPlayer() || !alive || isFinishing()) return false;
        final Player interrupted = player;
        final Uri source = mPrefs.mediaUri;
        final boolean playAfterRetry = player.getPlayWhenReady() || askWhereToStart;
        coordinatorLayout.postDelayed(() -> {
            if (!alive || isFinishing() || !ownsPlayer() || player != interrupted
                    || (pictureSeen && !allowAfterFrame) || !java.util.Objects.equals(source, mPrefs.mediaUri)) return;
            if (beforeReopen != null) beforeReopen.run();
            Utils.log("Retrying playback startup after " + reason);
            captureTrackSelection();
            releasePlayer(savePosition);
            rebuiltMidFilm = true;
            playOnLoad = playAfterRetry;
            initializePlayer();
        }, delayMs);
        return true;
    }

    private boolean retryBundledMpv(boolean savePosition) {
        if (!(player instanceof com.brouken.player.mpv.MpvPlayer)) return false;
        final com.brouken.player.mpv.MpvPlayer mpv = (com.brouken.player.mpv.MpvPlayer) player;
        return mpv.usesExperimentalEngine() && retryStartup("experimental mpv", savePosition, 0,
                this::showBundledMpvFallback);
    }

    private void showBundledMpvFallback() {
        bundledMpvForCurrentVideo = true;
        Utils.showText(playerView, getString(R.string.engine_fallback_bundled_mpv), 3000);
    }

    private boolean offerOtherEngine() {
        return offerOtherEngine(R.string.engine_failed_title, R.string.engine_failed_message);
    }

    private boolean offerOtherEngine(final int title, final int message) {
        // after a picture was shown, a failure is the stream's fault
        if (pictureSeen) {
            return false;
        }
        if (!haveMedia || "auto".equals(mPrefs.playbackEngine)
                || !com.brouken.player.mpv.MpvPlayer.isSupported()) {
            return false;
        }
        final boolean onMpv = "mpv".equals(mPrefs.playbackEngine);
        final String other = onMpv ? "media3" : "mpv";

        Utils.showFocused(new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(getString(message,
                        getString(onMpv ? R.string.pref_engine_mpv : R.string.pref_engine_media3),
                        getString(onMpv ? R.string.pref_engine_media3 : R.string.pref_engine_mpv)))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.engine_failed_auto, (dialog, which) -> {
                    switchEngine("auto");
                })
                .setPositiveButton(getString(R.string.engine_failed_try,
                        getString(onMpv ? R.string.pref_engine_media3 : R.string.pref_engine_mpv)),
                        (dialog, which) -> switchEngine(other))
                .create(), AlertDialog.BUTTON_POSITIVE);
        return true;
    }

    public void switchEngine(final String engine) {
        retriedWebSource = false;
        androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                .edit().putString("playbackEngine", engine).apply();
        mPrefs.loadUserPreferences();
        rebuildPlayer();
    }

    public void enableRotation() {
        try {
            if (Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION) == 0) {
                Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1);
                restoreOrientationLock = true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // not on TV boxes below Android 11: their media store is often nearly empty
    boolean useHomeBrowser() {
        if ("home".equals(mPrefs.fileAccess)) {
            return true;
        }
        if (!"auto".equals(mPrefs.fileAccess)) {
            return false;
        }
        return !(isTvBox && Build.VERSION.SDK_INT < 30);
    }

    boolean useMediaStore() {
        final int targetSdkVersion = getApplicationContext().getApplicationInfo().targetSdkVersion;
        return (isTvBox && Build.VERSION.SDK_INT >= 30 && targetSdkVersion >= 30 && mPrefs.fileAccess.equals("auto")) || mPrefs.fileAccess.equals("mediastore");
    }

    // always plays, including from a saved position: the engines' defaults differ
    void playMedia(final Uri uri, final String type) {
        playMedia(uri, type, false);
    }

    private void playMedia(final Uri uri, final String type, final boolean fromStart) {
        if (uri == null || !canOpenPlayback(uri)) {
            return;
        }
        playOnLoad = true;
        releasePlayer();
        setMedia(uri, type);
        if (fromStart) {
            mPrefs.updatePosition(0L);
        }
        initializePlayer();
    }

    private void ensureSkipSegments() {
        if (onlineController == null || mPrefs.mediaUri == null
                || !onlineController.skipEnabled()) {
            return;
        }
        if (BuildConfig.DEBUG) {
            Utils.log("Skip check: remembered="
                    + (onlineController.remembered(mPrefs.mediaUri) != null)
                    + " alreadyLoaded=" + mPrefs.mediaUri.equals(skipLoadedFor));
        }
        if (mPrefs.mediaUri.equals(skipLoadedFor)) {
            // releasing the player stopped the skip timer; restart it
            if (skipController != null) {
                skipController.start();
            }
            return;
        }

        // may be null: a file with its own chapter marks needs no lookup
        final com.brouken.player.online.Identity identity =
                onlineController.remembered(mPrefs.mediaUri);

        skipLoadedFor = mPrefs.mediaUri;

        if (skipController == null) {
            skipController = new com.brouken.player.online.SkipController(this, coordinatorLayout,
                    new com.brouken.player.online.SkipController.Host() {
                        @Override
                        public boolean isPlaying() {
                            return player != null && player.isPlaying();
                        }

                        @Override
                        public double positionSeconds() {
                            return player == null ? -1 : player.getCurrentPosition() / 1000.0;
                        }

                        @Override
                        public double durationSeconds() {
                            if (player == null || player.getDuration() == C.TIME_UNSET) {
                                return 0;
                            }
                            return player.getDuration() / 1000.0;
                        }

                        @Override
                        public void seekToSeconds(double seconds) {
                            if (player != null) {
                                long target = (long) (seconds * 1000);
                                // credits running to the end end the film, not seek past the file
                                final long duration = player.getDuration();
                                if (duration != C.TIME_UNSET && target >= duration - 1000) {
                                    target = duration;
                                }
                                com.brouken.player.engine.SeekPrecision.exact(player);
                                player.seekTo(target);
                            }
                        }

                        @Override
                        public void chapters(final java.util.concurrent.Executor executor,
                                             final java.util.function.Consumer<List<com.brouken.player.online.SkipSegments.ChapterMark>> result) {
                            if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                                ((com.brouken.player.mpv.MpvPlayer) player).readChapters(
                                        raw -> result.accept(chapterMarks(raw)));
                            } else {
                                final Uri uri = mPrefs.mediaUri;
                                final Context app = getApplicationContext();
                                final Uri stream = networkPlayback == null ? null : networkPlayback.uri();
                                executor.execute(() -> result.accept(MatroskaChapters.read(app, uri, stream)));
                            }
                        }
                    });
        }
        // the card is built lazily, so it is looked up each time
        skipController.avoid(() -> overlayCard == null ? null : overlayCard.box());
        skipController.load(identity);
    }


    // before a pushed-aside card returns; long enough not to flicker back
    private static final long CARD_RETURN_MS = 3_000L;

    @Nullable
    private android.app.AlertDialog filmPanel;

    private final Runnable overlayShower = () -> {
        if (onlineController == null || mPrefs.mediaUri == null) {
            return;
        }
        if (player == null || player.isPlaying() || isScrubbing) {
            return;
        }
        // a quick settings panel is open; closing it brings the card back
        if (osdSettingsController != null && osdSettingsController.anyPanelShowing()) {
            return;
        }
        if (filmPanel != null && filmPanel.isShowing()) {
            return;
        }
        // a file being opened looks paused until its first frame
        if (!pictureSeen || player.getPlaybackState() == Player.STATE_BUFFERING) {
            return;
        }
        final com.brouken.player.online.Identity identity =
                onlineController.rememberedForCard(mPrefs.mediaUri);
        if (identity == null) {
            if (this.matchNotSure && !this.matchPromptDismissed) {
                showMatchPrompt();
            }
            return;
        }
        hideMatchPrompt();
        ensureOverlayCard();
        overlayCard.show(identity);
        watchForPoster(identity);
        if (skipController != null) {
            skipController.reposition();
        }

        setCardControlsVisible(true);
    };

    public void showFilmDetails() {
        showFilmDetails(null);
    }

    // onClose: where Close goes back to, such as Quick settings
    public void showFilmDetails(@Nullable final Runnable onClose) {
        if (onlineController == null || mPrefs.mediaUri == null) {
            return;
        }
        final com.brouken.player.online.Identity identity = onlineController.rememberedForCard(mPrefs.mediaUri);
        if (identity == null) {
            // not known yet: find it, as Show info card does
            showOverlayCardNow();
            return;
        }
        final Uri next = webQueue != null ? webQueue.next(mPrefs.mediaUri) : neighbours.next;
        final String nextName = next == null ? null : rememberedName(next);
        hideOverlayCard();
        coordinatorLayout.removeCallbacks(overlayShower);
        filmPanel = com.brouken.player.online.FilmPanel.show(this, identity, nextName,
                next == null ? null : () -> playInFolder(next), onClose);
        if (filmPanel != null) {
            // the card waits until the details close, it would only sit under them
            filmPanel.setOnDismissListener(d -> {
                filmPanel = null;
                hideOverlayCardForNow();
            });
        }
    }


    public void showOverlayCardNow() {
        if (onlineController == null || mPrefs.mediaUri == null) {
            return;
        }
        if (onlineController.rememberedForCard(mPrefs.mediaUri) != null) {
            coordinatorLayout.removeCallbacks(overlayShower);
            overlayShower.run();
            return;
        }
        Utils.showText(playerView, getString(R.string.online_identifying));
        final Uri uri = mPrefs.mediaUri;
        onlineController.identifySilently(uri, identity -> {
            if (!uri.equals(mPrefs.mediaUri)) {
                return;
            }
            skipLoadedFor = null;
            ensureSkipSegments();
            coordinatorLayout.removeCallbacks(overlayShower);
            overlayShower.run();
        }, () -> {
            // not sure: offer the title picker, which needs only TMDB
            if (uri.equals(mPrefs.mediaUri)) {
                identifyAgain();
            }
        });
    }

    private void updateOverlayCard(final boolean isPlaying) {
        if (onlineController == null) {
            return;
        }

        coordinatorLayout.removeCallbacks(overlayShower);

        if (isPlaying || !onlineController.overlayEnabled()) {
            hideOverlayCard();
            return;
        }

        final long delayMs = onlineController.overlayDelaySeconds() * 1000L;
        if (delayMs <= 0) {
            overlayShower.run();
        } else {
            coordinatorLayout.postDelayed(overlayShower, delayMs);
        }
    }

    // the surface, since the frame keeps its layout size in some scaling modes
    private android.view.View overlayBounds() {
        final android.view.View surface = playerView.getVideoSurfaceView();
        if (surface != null) {
            return surface;
        }
        final android.view.View frame =
                playerView.findViewById(androidx.media3.ui.R.id.exo_content_frame);
        return frame != null ? frame : coordinatorLayout;
    }

    public void hideOverlayCardForNow() {
        hideOverlayCard();
        scheduleOverlayReturn();
    }

    @Nullable
    private android.app.AlertDialog cardReturnsWhenClosed(
            @Nullable final android.app.AlertDialog dialog) {
        if (dialog != null) {
            dialog.setOnDismissListener(d -> hideOverlayCardForNow());
        }
        return dialog;
    }

    private void scheduleOverlayReturn() {
        coordinatorLayout.removeCallbacks(overlayShower);
        if (onlineController == null || !onlineController.overlayEnabled()) {
            return;
        }
        if (player == null || player.isPlaying()) {
            return;
        }
        coordinatorLayout.postDelayed(overlayShower, CARD_RETURN_MS);
    }

    private void ensureOverlayCard() {
        if (overlayCard == null) {
            final android.view.View bounds = overlayBounds();
            overlayCard = new com.brouken.player.online.OverlayCard(
                    this, coordinatorLayout, bounds,
                    // on mpv the surface is the whole player, so ask the engine
                    rect -> bounds == playerView.getVideoSurfaceView()
                            && engineUi() != null && engineUi().pictureRect(rect));
            overlayCard.setOnMore(this::showFilmDetails);
            overlayCard.setGestureTarget(playerView);
        }
    }

    // the real card beside the look panel while its settings are tried, background and all
    public void previewCard(final boolean show) {
        if (!show) {
            if (overlayCard != null) {
                overlayCard.setPanelInset(0, false);
                if (overlayCard.isShowing()) {
                    overlayCard.hide();
                }
            }
            return;
        }
        final com.brouken.player.online.Identity identity = onlineController == null || mPrefs.mediaUri == null
                ? null : onlineController.rememberedForCard(mPrefs.mediaUri);
        if (identity == null) {
            return;
        }
        coordinatorLayout.removeCallbacks(overlayShower);
        ensureOverlayCard();
        overlayCard.setPanelInset(Panels.width(this),
                getWindow().getDecorView().getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL);
        overlayCard.show(identity);
    }

    @Nullable
    public android.graphics.drawable.Drawable titleLogoPicture() {
        return titleLogoView == null ? null : titleLogoView.getDrawable();
    }

    public boolean titleLogoTinted() {
        return titleLogoView != null && titleLogoView.getColorFilter() != null;
    }

    // the look the screen was built with, so a preview can go back to the real thing
    public boolean lookIsApplied() {
        return Accent.stored(this).equals(appliedAccent) && PlayerStyle.stored(this).equals(appliedStyle);
    }

    public void hideOverlayCard() {
        coordinatorLayout.removeCallbacks(overlayShower);
        hideMatchPrompt();
        if (overlayCard != null) {
            overlayCard.hide();
        }
        if (skipController != null) {
            skipController.reposition();
        }
        setCardControlsVisible(false);
    }


    public void identifyAgain() {
        if (onlineController == null) {
            return;
        }
        hideOverlayCard();
        final Uri uri = mPrefs.mediaUri;
        onlineController.forgetCardTitle(uri);
        // with separate titles, subtitles and skip markers keep the film's own
        if (onlineController.titlesAreLinked()) {
            onlineController.forget(uri);
            skipLoadedFor = null;
        }
        onlineController.identify(this, true, identity -> {
            if (uri == null || !uri.equals(mPrefs.mediaUri)) {
                return;
            }
            // saved so the next automatic guess does not undo it
            onlineController.rememberForCard(uri, identity);
            History.setIdentified(androidx.preference.PreferenceManager
                    .getDefaultSharedPreferences(this), uri, identity.posterPath, identity.heading());
            ensureSkipSegments();
            updateMetaLine();
            showOverlayCardNow();
        });
    }

    public void copyCurrentLink() {
        Clipboard.copy(this, mPrefs.mediaUri, getTitleForCopy());
    }

    private CharSequence getTitleForCopy() {
        final CharSequence shown = titleView == null ? null : titleView.getText();
        return shown != null && shown.length() > 0 ? shown : getString(R.string.copy_link);
    }

    public void reIdentifyOnline() {
        hideOverlayCard();
        if (onlineController != null) {
            onlineController.forget(mPrefs.mediaUri);
            skipLoadedFor = null;
            onlineController.searchSubtitles(this, true);
        }
    }

    public void searchOnlineSubtitles() {
        hideOverlayCardForNow();
        if (onlineController != null) {
            onlineController.searchSubtitles(this, false);
        }
    }

    // also used by onNewIntent, so it must forget everything about the previous film
    private void openFromLaunch(final Intent intent) {
        playOnLoad = true;

        forgetPreviousFilm();

        // read before the media is set, which clears it
        final String folder = intent.getStringExtra(HomeActivity.EXTRA_FOLDER);

        resetApiAccess();
        final Uri uri = intent.getData();
        if (SubtitleUtils.isSubtitle(uri, intent.getType())) {
            handleSubtitles(uri);
        } else {
            Bundle bundle = intent.getExtras();
            if (bundle != null) {
                // only an app that tracks the place itself takes over; subtitles alone don't
                apiAccess = bundle.containsKey(API_POSITION) || bundle.containsKey(API_RETURN_RESULT);
                if (apiAccess) {
                    mPrefs.setPersistent(false);
                } else if (bundle.containsKey(API_TITLE)) {
                    apiAccessPartial = true;
                }
                apiTitle = bundle.getString(API_TITLE);
                readApiHeaders(bundle);
            }

            PlaybackRecovery.begin(this, this, uri);
            mPrefs.updateMedia(this, uri, intent.getType());
            mPrefs.setMediaTitle(apiTitle);
            if (intent.getBooleanExtra(EXTRA_FROM_START, false)) {
                mPrefs.updatePosition(0L);
            }
            // after updateMedia, which creates the history entry this renames
            if (apiTitle != null && !apiTitle.trim().isEmpty()) {
                // a stand-in until the file's own name is known; see History
                History.rename(androidx.preference.PreferenceManager
                        .getDefaultSharedPreferences(this), uri, apiTitle, History.NAME_LAUNCHER);
                rememberFileName(uri);
            }
            // after updateMedia, which clears the previous film's folder
            useFolder(folder);

            if (bundle != null) {
                // names and languages match the files by position, so keep the order
                final List<Uri> given =
                        LaunchSubtitles.urisByPosition(bundle, LaunchSubtitles.FILES);
                final List<Uri> toEnable =
                        LaunchSubtitles.uris(bundle, LaunchSubtitles.ENABLE);
                final String[] subsName =
                        LaunchSubtitles.strings(bundle, LaunchSubtitles.NAMES);
                final String[] subsLanguage =
                        LaunchSubtitles.strings(bundle, LaunchSubtitles.LANGUAGES);

                // unreadable or repeated entries are skipped along with their name and language
                final List<Integer> positions = new ArrayList<>();
                final List<Uri> wanted = new ArrayList<>();
                for (int i = 0; i < given.size(); i++) {
                    final Uri candidate = given.get(i);
                    if (candidate != null && !wanted.contains(candidate)) {
                        positions.add(i);
                        wanted.add(candidate);
                    }
                }
                final List<Uri> subs = new SubtitleConverter().convertSubtitles(this, wanted, apiHeaders,
                        mPrefs.mediaUri);

                for (int k = 0; k < subs.size(); k++) {
                    Uri sub = subs.get(k);
                    if (sub == null) {
                        continue;
                    }
                    final int i = positions.get(k);
                    final Uri original = wanted.get(k);
                    final String name = subsName.length > i ? subsName[i] : null;
                    final String language = subsLanguage.length > i ? subsLanguage[i] : null;
                    final boolean selected = toEnable.contains(original)
                            || toEnable.contains(sub)
                            || (toEnable.isEmpty() && wanted.size() == 1);
                    // keep our own copy: the sender's read grant ends with this screen
                    final String scheme = sub.getScheme() == null ? "" : sub.getScheme();
                    if (!scheme.startsWith("http")) {
                        final Uri copy = SubtitleFiles.copy(this, sub, null);
                        if (copy != null) {
                            sub = copy;
                        }
                    }
                    apiSubs.add(SubtitleUtils.buildSubtitle(this, sub, name, language, selected));
                }
            }

            if (apiSubs.isEmpty()) {
                searchSubtitles();
            }

            if (apiTitle != null || !apiHeaders.isEmpty() || !apiSubs.isEmpty()) {
                saveLaunchMemory();
            }

            if (bundle != null) {
                intentReturnResult = bundle.getBoolean(API_RETURN_RESULT);

                if (bundle.containsKey(API_POSITION)) {
                    mPrefs.updatePosition((long) bundle.getInt(API_POSITION));
                }
            }
        }
        focusPlay = true;
    }

    private void forgetPreviousFilm() {
        cancelWebLookup();
        dismissWebFailure();
        dismissStreamRetry();
        webVideo = null;
        webDirect = null;
        forceWebLookup = false;
        retriedWebSource = false;
        stopPosterWatch();
        updateTitleLogo(null);
        stopNoPictureWatch();
        noPictureHits = 0;
        retriedMedia3Picture = false;
        retriedMpvPicture = false;
        bundledMpvForCurrentVideo = false;
        networkOpenRetries = 0;
        skipLoadedFor = null;
        capabilityAsked = false;
        decoderLagSeen = false;
        mpvFallbackActive = false;
        rememberMpvOnFrame = false;
        strikeMpvOnFrame = false;
        playbackFinished = false;
        endedEarly = false;
        measuredFrameRate = 0f;
        measuredTransfer = 0;
        identifyRetried = false;
        matchNotSure = false;
        matchPromptDismissed = false;
        hideMatchPrompt();
        pendingTextPick = null;
        pendingAudioPick = null;
        subtitleFailureReported = false;
        sidecarSubtitleUris.clear();
        pictureSeen = false;
        reconnectAttempt = -1;
        brokeOffAtMs = C.TIME_UNSET;
        dropsInARow = 0;
        brokeOffDurationMs = C.TIME_UNSET;
        lastVideoSize = null;
        if (skipController != null) {
            skipController.release();
            skipController = null;
        }
        if (overlayCard != null) {
            overlayCard.hide();
        }
    }

    private void setMedia(final Uri uri, final String type) {
        dismissWebFailure();
        dismissStreamRetry();
        forceWebLookup = false;
        if (!java.util.Objects.equals(uri, mPrefs.mediaUri)) knownLiveUri = null;
        liveRecoveredAt = 0;
        networkOpenRetries = 0;
        retriedMedia3Picture = false;
        retriedMpvPicture = false;
        bundledMpvForCurrentVideo = false;
        PlaybackRecovery.begin(this, this, uri);
        retriedWebSource = false;
        skipLoadedFor = null;
        capabilityAsked = false;
        decoderLagSeen = false;
        mpvFallbackActive = false;
        rememberMpvOnFrame = false;
        strikeMpvOnFrame = false;
        playbackFinished = false;
        endedEarly = false;
        measuredFrameRate = 0f;
        measuredTransfer = 0;
        identifyRetried = false;
        matchNotSure = false;
        matchPromptDismissed = false;
        hideMatchPrompt();
        pendingTextPick = null;
        pendingAudioPick = null;
        if (skipController != null) {
            skipController.release();
            skipController = null;
        }
        if (overlayCard != null) {
            overlayCard.hide();
        }
        if (onlineController != null) {
            onlineController.forgetResults();
        }
        resetApiAccess();
        restorePlayState = false;
        mPrefs.setPersistent(true);
        mPrefs.updateMedia(this, uri, type);
        // no neighbours until the new film's folder is known
        folderOfCurrent = null;
        audioQueue = null;
        setNeighbours(com.brouken.player.home.Neighbours.none());
        searchSubtitles();
    }

    void openFile(Uri pickerInitialUri) {
        if (useHomeBrowser()) {
            // returns a content URI with no persisted grant, like the media store chooser
            final Intent intent = new Intent(this, HomeActivity.class);
            intent.setAction(Intent.ACTION_PICK);
            startActivityForResult(intent, REQUEST_CHOOSER_VIDEO_MEDIASTORE);
        } else if (useMediaStore()) {
            Intent intent = new Intent(this, MediaStoreChooserActivity.class);
            startActivityForResult(intent, REQUEST_CHOOSER_VIDEO_MEDIASTORE);
        } else if ((isTvBox && mPrefs.fileAccess.equals("auto")) || mPrefs.fileAccess.equals("legacy")) {
            Utils.alternativeChooser(this, pickerInitialUri, true);
        } else {
            enableRotation();

            if (pickerInitialUri == null || Utils.isSupportedNetworkUri(pickerInitialUri)) {
                pickerInitialUri = Utils.getMoviesFolderUri();
            }

            final Intent intent = createBaseFileIntent(Intent.ACTION_OPEN_DOCUMENT, pickerInitialUri);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("video/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, Utils.supportedMimeTypesVideo);

            if (Build.VERSION.SDK_INT < 30) {
                final ComponentName systemComponentName = Utils.getSystemComponent(this, intent);
                if (systemComponentName != null) {
                    intent.setComponent(systemComponentName);
                }
            }

            safelyStartActivityForResult(intent, REQUEST_CHOOSER_VIDEO);
        }
    }

    private void loadSubtitleFile(Uri pickerInitialUri) {
        Toast.makeText(PlayerActivity.this, R.string.open_subtitles, Toast.LENGTH_SHORT).show();
        final int targetSdkVersion = getApplicationContext().getApplicationInfo().targetSdkVersion;
        if ((isTvBox && Build.VERSION.SDK_INT >= 30 && targetSdkVersion >= 30 && mPrefs.fileAccess.equals("auto")) || mPrefs.fileAccess.equals("mediastore")) {
            Intent intent = new Intent(this, MediaStoreChooserActivity.class);
            intent.putExtra(MediaStoreChooserActivity.SUBTITLES, true);
            keepPlayerForSubtitlePicker();
            startActivityForResult(intent, REQUEST_CHOOSER_SUBTITLE_MEDIASTORE);
        } else if ((isTvBox && mPrefs.fileAccess.equals("auto")) || mPrefs.fileAccess.equals("legacy")) {
            // a dialog over this screen, which never stops: nothing to keep
            Utils.alternativeChooser(this, pickerInitialUri, false);
        } else {
            enableRotation();

            final Intent intent = createBaseFileIntent(Intent.ACTION_OPEN_DOCUMENT, pickerInitialUri);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");

            final String[] supportedMimeTypes = {
                    MimeTypes.APPLICATION_SUBRIP,
                    MimeTypes.TEXT_SSA,
                    MimeTypes.TEXT_VTT,
                    MimeTypes.APPLICATION_TTML,
                    "text/*",
                    "application/octet-stream",
                    // what Android calls a .smi (SAMI) file
                    "application/smil+xml"
            };
            intent.putExtra(Intent.EXTRA_MIME_TYPES, supportedMimeTypes);

            if (!isTvBox && Build.VERSION.SDK_INT < 30) {
                final ComponentName systemComponentName = Utils.getSystemComponent(this, intent);
                if (systemComponentName != null) {
                    intent.setComponent(systemComponentName);
                }
            }

            if (startSubtitlePicker(intent)) {
                return;
            }
            final Intent getContent = new Intent(Intent.ACTION_GET_CONTENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, supportedMimeTypes);
            if (startSubtitlePicker(getContent)) {
                return;
            }
            if (isTvBox && Build.VERSION.SDK_INT < 30) {
                Utils.alternativeChooser(this, pickerInitialUri, false);
            } else {
                showSnack(getText(R.string.error_files_missing).toString(), getContent.toString());
            }
        }
    }

    private boolean startSubtitlePicker(final Intent intent) {
        final Intent picker = isTvBox ? tvSubtitlePicker(intent) : intent;
        if (picker == null) {
            return false;
        }
        try {
            keepPlayerForSubtitlePicker();
            startActivityForResult(picker, REQUEST_CHOOSER_SUBTITLE);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            keptPlayerForSettings = false;
            return false;
        }
    }

    @Nullable
    private Intent tvSubtitlePicker(final Intent intent) {
        final List<ComponentName> unavailable = new ArrayList<>();
        final List<ComponentName> available = new ArrayList<>();
        for (final android.content.pm.ResolveInfo result : getPackageManager().queryIntentActivities(
                intent, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)) {
            final android.content.pm.ActivityInfo activity = result.activityInfo;
            final ComponentName component = new ComponentName(activity.packageName, activity.name);
            // Android TV can advertise a placeholder that only shows a missing-app message.
            if ("com.google.android.tv.frameworkpackagestubs".equals(activity.packageName)) {
                unavailable.add(component);
            } else {
                available.add(component);
            }
        }
        if (available.isEmpty()) {
            return null;
        }
        if (available.size() == 1) {
            return intent.setComponent(available.get(0));
        }
        if (unavailable.isEmpty()) {
            return intent;
        }
        final Intent chooser = Intent.createChooser(intent, getText(R.string.open_subtitles));
        chooser.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, unavailable.toArray(new ComponentName[0]));
        return chooser;
    }

    private Uri keepPickedSubtitle(final Uri uri) {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            return uri;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            return uri;
        } catch (SecurityException ignored) {
            // GET_CONTENT pickers may grant access only for the current launch.
        }
        if (!PictureSubtitles.isPicture(this, uri)) {
            if (SamiSplit.isLocalSami(this, uri)) {
                final Uri copy = SubtitleFiles.copy(this, uri, null, SamiSplit.MAX_BYTES);
                return copy != null ? copy : uri;
            }
            try (java.io.InputStream input = getContentResolver().openInputStream(uri)) {
                if (input != null) {
                    final Uri copy = Utils.convertInputStreamToUTF(this, uri, input, true);
                    if (copy != null) {
                        return copy;
                    }
                }
            } catch (java.io.IOException | SecurityException ignored) {
            }
        }
        return uri;
    }

    private void keepPlayerForSubtitlePicker() {
        keptPlayerForSettings = player != null && haveMedia;
        settingsWantARebuild = false;
    }

    void attachPickedSubtitle(final Uri uri) {
        attachSubtitle(uri, null);
    }

    private void requestDirectoryAccess() {
        enableRotation();
        final Intent intent = createBaseFileIntent(Intent.ACTION_OPEN_DOCUMENT_TREE, Utils.getMoviesFolderUri());
        safelyStartActivityForResult(intent, REQUEST_CHOOSER_SCOPE_DIR);
    }

    private Intent createBaseFileIntent(final String action, final Uri initialUri) {
        final Intent intent = new Intent(action);

        // undocumented extra that shows internal storage in the picker
        intent.putExtra("android.content.extra.SHOW_ADVANCED", true);

        if (Build.VERSION.SDK_INT >= 26 && initialUri != null) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri);
        }

        return intent;
    }

    public void safelyStartActivityForResult(final Intent intent, final int code) {
        if (intent.resolveActivity(getPackageManager()) == null)
            showSnack(getText(R.string.error_files_missing).toString(), intent.toString());
        else
            startActivityForResult(intent, code);
    }

    private TrackGroup getTrackGroupFromFormatId(int trackType, String id) {
        if ((id == null && trackType == C.TRACK_TYPE_AUDIO) || player == null) {
            return null;
        }
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() == trackType) {
                final TrackGroup trackGroup = group.getMediaTrackGroup();
                final Format format = trackGroup.getFormat(0);
                if (Objects.equals(id, format.id)) {
                    return trackGroup;
                }
            }
        }
        return null;
    }

    public void setSelectedTracks(final String subtitleId, final String audioId) {
        if ("#none".equals(subtitleId)) {
            if (trackSelector == null) {
                return;
            }
            trackSelector.setParameters(trackSelector.buildUponParameters().setDisabledTextTrackSelectionFlags(C.SELECTION_FLAG_DEFAULT | C.SELECTION_FLAG_FORCED));
        } else if (trackSelector != null) {
            // clear the flags that "None" set, or later subtitles stay refused
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setDisabledTextTrackSelectionFlags(0));
        }

        TrackGroup subtitleGroup = getTrackGroupFromFormatId(C.TRACK_TYPE_TEXT, subtitleId);
        TrackGroup audioGroup = getTrackGroupFromFormatId(C.TRACK_TYPE_AUDIO, audioId);

        TrackSelectionParameters.Builder overridesBuilder = new TrackSelectionParameters.Builder(this);
        TrackSelectionOverride trackSelectionOverride = null;
        final List<Integer> tracks = new ArrayList<>();
        tracks.add(0);
        if (subtitleGroup != null) {
            trackSelectionOverride = new TrackSelectionOverride(subtitleGroup, tracks);
            overridesBuilder.addOverride(trackSelectionOverride);
        }
        if (audioGroup != null) {
            trackSelectionOverride = new TrackSelectionOverride(audioGroup, tracks);
            overridesBuilder.addOverride(trackSelectionOverride);
        }

        if (player != null) {
            TrackSelectionParameters.Builder trackSelectionParametersBuilder = player.getTrackSelectionParameters().buildUpon();
            if (trackSelectionOverride != null) {
                trackSelectionParametersBuilder.setOverrideForType(trackSelectionOverride);
            }
            player.setTrackSelectionParameters(trackSelectionParametersBuilder.build());
        }
    }

    private boolean hasOverrideType(final int trackType) {
        TrackSelectionParameters trackSelectionParameters = player.getTrackSelectionParameters();
        for (TrackSelectionOverride override : trackSelectionParameters.overrides.values()) {
            if (override.getType() == trackType)
                return true;
        }
        return false;
    }

    public String getSelectedTrack(final int trackType) {
        if (player == null) {
            return null;
        }
        Tracks tracks = player.getCurrentTracks();

        // disabled, e.g. subtitle "None", which differs from the default
        if (!tracks.isTypeSelected(trackType)) {
            return "#none";
        }

        // audio track set to "Auto"
        if (trackType == C.TRACK_TYPE_AUDIO) {
            if (!hasOverrideType(C.TRACK_TYPE_AUDIO)
                    || (automaticOriginalAudio != null && player.getTrackSelectionParameters().overrides
                            .containsValue(automaticOriginalAudio))) {
                return null;
            }
        }

        for (Tracks.Group group : tracks.getGroups()) {
            if (group.isSelected() && group.getType() == trackType) {
                Format format = group.getMediaTrackGroup().getFormat(0);
                return format.id;
            }
        }

        return null;
    }

    void setSubtitleTextSize() {
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView != null) {
            final CaptioningManager captioningManager = (CaptioningManager) getSystemService(Context.CAPTIONING_SERVICE);
            SubtitleUtils.updateFractionalTextSize(subtitleView, captioningManager, mPrefs);
        }
    }

    void updateSubtitleViewMargin() {
        if (player == null) {
            return;
        }

        updateSubtitleViewMargin(videoFormat());
    }

    // set margins to fix PGS aspect, as the subtitle view is outside the content frame
    void updateSubtitleViewMargin(Format format) {
        if (format == null) {
            return;
        }

        final Rational aspectVideo = Utils.getRational(format);
        final DisplayMetrics metrics = getResources().getDisplayMetrics();
        final Rational aspectDisplay = new Rational(metrics.widthPixels, metrics.heightPixels);

        int marginHorizontal = 0;
        int marginVertical = 0;

        if (getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            if (aspectDisplay.floatValue() > aspectVideo.floatValue()) {
                // left and right bars
                int videoWidth = metrics.heightPixels / aspectVideo.getDenominator() * aspectVideo.getNumerator();
                marginHorizontal = (metrics.widthPixels - videoWidth) / 2;
            }
        } else {
            // the subtitle view keeps one height in landscape and portrait, so the size stays
            DisplayMetrics realMetrics = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(realMetrics);
            int minMarginVertical = (realMetrics.heightPixels - realMetrics.widthPixels) / 2;
            if (marginVertical < minMarginVertical) marginVertical = minMarginVertical;
        }

        Utils.setViewParams(playerView.getSubtitleView(), 0, 0, 0, 0,
                marginHorizontal, marginVertical, marginHorizontal, marginVertical);
    }

    @TargetApi(26)
    boolean updatePictureInPictureActions(final int iconId, final int resTitle, final int controlType, final int requestCode) {
        try {
            final ArrayList<RemoteAction> actions = new ArrayList<>();
            final PendingIntent intent = PendingIntent.getBroadcast(PlayerActivity.this, requestCode,
                    new Intent(ACTION_MEDIA_CONTROL).putExtra(EXTRA_CONTROL_TYPE, controlType), PendingIntent.FLAG_IMMUTABLE);
            final Icon icon = Icon.createWithResource(PlayerActivity.this, iconId);
            final String title = getString(resTitle);
            actions.add(new RemoteAction(icon, title, title, intent));
            ((PictureInPictureParams.Builder) mPictureInPictureParamsBuilder).setActions(actions);
            setPictureInPictureParams(((PictureInPictureParams.Builder) mPictureInPictureParamsBuilder).build());
            return true;
        } catch (IllegalStateException e) {
            // Samsung with TalkBack throws "Device doesn't support picture-in-picture mode"
            e.printStackTrace();
        }
        return false;
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private boolean isInPip() {
        if (!Utils.isPiPSupported(this))
            return false;
        return isInPictureInPictureMode();
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // closed before the player was built (handed over to the home screen)
        if (playerView == null) {
            return;
        }

        if (!isInPip()) {
            setSubtitleTextSize(/*newConfig.orientation*/);
        }
        updateSubtitleViewMargin();

        updateButtonRotation();
    }

    void showError(ExoPlaybackException error) {
        final String errorGeneral = error.getLocalizedMessage();
        String errorDetailed;

        switch (error.type) {
            case ExoPlaybackException.TYPE_SOURCE:
                errorDetailed = error.getSourceException().getLocalizedMessage();
                break;
            case ExoPlaybackException.TYPE_RENDERER:
                errorDetailed = error.getRendererException().getLocalizedMessage();
                break;
            case ExoPlaybackException.TYPE_UNEXPECTED:
                errorDetailed = error.getUnexpectedException().getLocalizedMessage();
                break;
            case ExoPlaybackException.TYPE_REMOTE:
            default:
                errorDetailed = errorGeneral;
                break;
        }

        showSnack(errorGeneral, errorDetailed);
    }

    void showSnack(final String textPrimary, final String textSecondary) {
        int duration = textSecondary != null ? 15000 : Snackbar.LENGTH_SHORT;
        snackbar = Snackbar.make(coordinatorLayout, textPrimary, duration);
        if (textSecondary != null) {
            snackbar.setAction(R.string.error_details, v -> {
                final AlertDialog.Builder builder = new AlertDialog.Builder(PlayerActivity.this);
                builder.setMessage(textSecondary);
                builder.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> dialogInterface.dismiss());
                final AlertDialog dialog = builder.create();
                dialog.show();
                PlayerStyle.dress(dialog);
            });
        }
        if (playerStyle != null) {
            playerStyle.dressSnackbar(snackbar.getView());
        }
        snackbar.setAnchorView(R.id.exo_bottom_bar);
        snackbar.show();
    }

    @Nullable
    private static java.util.List<com.brouken.player.online.SkipSegments.ChapterMark> chapterMarks(
            @Nullable final java.util.List<String[]> raw) {
        if (raw == null) {
            return null;
        }
        final java.util.List<com.brouken.player.online.SkipSegments.ChapterMark> marks =
                new java.util.ArrayList<>();
        for (final String[] row : raw) {
            try {
                marks.add(new com.brouken.player.online.SkipSegments.ChapterMark(
                        row[0], Double.parseDouble(row[1])));
            } catch (NumberFormatException e) {
                // skip a chapter without a usable time
            }
        }
        return marks;
    }

    // online the preview reader is a second connection, so it opens on the first drag
    private static final long PREVIEWS_IDLE_MS = 20_000;
    private final Runnable restPreviews = () -> {
        if (previews != null) {
            previews.rest();
        }
    };

    private void startPreviews() {
        coordinatorLayout.removeCallbacks(restPreviews);
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(mPrefs.mediaUri);
        // a website link is its page: frames come from the site's storyboard or its plain file
        if (!SeekPreview.framesFor(this, mPrefs.mediaUri)
                || (web != null && web.storyboard == null && web.plainFile() == null)) {
            releasePreviewsNow();
            seekBubble.timeOnly();
            return;
        }
        makePreviews();
    }

    private void makePreviews() {
        final Uri uri = mPrefs.mediaUri;
        if (previews != null && uri.equals(previewsFor)) {
            return;
        }
        releasePreviewsNow();
        final long duration = player == null || player.getDuration() == C.TIME_UNSET
                ? 0 : player.getDuration();
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(uri);
        if (web == null) {
            previews = new PreviewGrabber(this, uri, previewHeaders(), duration, !isTvBox);
        } else if (web.storyboard != null) {
            previews = new StoryboardPreviews(web.storyboard);
        } else {
            previews = new PreviewGrabber(this, web.plainFile(), web.headers, duration, !isTvBox);
        }
        previewsFor = uri;
    }

    private void releasePreviewsNow() {
        coordinatorLayout.removeCallbacks(restPreviews);
        if (previews != null) {
            previews.release();
            previews = null;
        }
        previewsFor = null;
    }

    private void stopPreviewing() {
        seekBubble.hide();
        if (previews != null) {
            previews.cancel();
            coordinatorLayout.removeCallbacks(restPreviews);
            coordinatorLayout.postDelayed(restPreviews, PREVIEWS_IDLE_MS);
        }
    }

    // no copies where they cannot work (TV overlay, tunneling) or in battery saving
    private void startFrost() {
        final Frost frost = playerStyle == null ? null : playerStyle.frost();
        if (frost == null) {
            return;
        }
        if (glassCapture == null) {
            glassCapture = new GlassCapture();
            frost.setHost(this::wakeFrost);
        }
        frost.clear();
        glassCapture.forget();
        frostCopiedAt = C.TIME_UNSET;
        final android.os.PowerManager power = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        final boolean tunneled = mPrefs.tunneling && !(player instanceof com.brouken.player.mpv.MpvPlayer);
        frost.setLive(!isTvBox && !tunneled && (power == null || !power.isPowerSaveMode()));
    }

    private void wakeFrost() {
        final Frost frost = playerStyle == null ? null : playerStyle.frost();
        if (frost == null || !frost.isLive() || frostTicking || coordinatorLayout == null) {
            return;
        }
        frostTicking = true;
        coordinatorLayout.post(frostTick);
    }

    private void stopFrost() {
        frostTicking = false;
        if (coordinatorLayout != null) {
            coordinatorLayout.removeCallbacks(frostTick);
        }
    }

    // the frost's own drawing keeps this going, and its stopping lets this stop
    private final Runnable frostTick = new Runnable() {
        @Override
        public void run() {
            final Frost frost = playerStyle == null ? null : playerStyle.frost();
            if (frost == null || glassCapture == null || !frost.isLive()
                    || (!controllerVisible && android.os.SystemClock.uptimeMillis() - frost.lastDrawn() > 1_500)) {
                frostTicking = false;
                if (BuildConfig.DEBUG) {
                    Utils.log("Glass: copies stopped");
                }
                return;
            }
            if (player != null && !videoLoading) {
                final long position = player.getCurrentPosition();
                if (player.isPlaying() || position != frostCopiedAt || !frost.hasArt()) {
                    frostCopiedAt = position;
                    final Uri uri = mPrefs.mediaUri;
                    final android.graphics.Rect picture = new android.graphics.Rect();
                    final boolean known = engineUi() != null && engineUi().pictureRect(picture);
                    glassCapture.request(playerView.getVideoSurfaceView(), known ? picture : null,
                            (bitmap, onScreen, refused) -> {
                        if (uri == null || !uri.equals(mPrefs.mediaUri)) {
                            return;
                        }
                        if (refused) {
                            Utils.log("Glass: picture copy refused, plain glass for this file");
                            frost.setLive(false);
                        } else if (bitmap != null) {
                            if (BuildConfig.DEBUG && !frost.hasArt()) {
                                Utils.log("Glass: picture copied " + bitmap.getWidth() + "x" + bitmap.getHeight());
                            }
                            frost.setArt(bitmap, onScreen);
                        }
                    });
                }
            }
            // controls hidden: each copy redraws the frost and asks for the next, so go slower
            coordinatorLayout.postDelayed(this, controllerVisible ? Frost.COPY_EVERY_MS : FROST_HIDDEN_COPY_MS);
        }
    };
    private static final long FROST_HIDDEN_COPY_MS = 1_000;

    // the headers playback sends, so a link that needs them gives frames too
    private java.util.Map<String, String> previewHeaders() {
        final java.util.Map<String, String> headers = new HashMap<>();
        final String userInfo = mPrefs.mediaUri.getUserInfo();
        if (userInfo != null && userInfo.contains(":")) {
            headers.put("Authorization", "Basic " + Base64.encodeToString(userInfo.getBytes(), Base64.NO_WRAP));
        }
        headers.putAll(apiHeaders);
        return headers;
    }

    void reportScrubbing(long position) {
        if (previewing) {
            previewAt = position;
            seekBubble.show(position, scrubbingStart);
            if (previews == null || previews.failed()) {
                seekBubble.timeOnly();
                return;
            }
            seekBubble.awaitFrame();
            previews.request(position, (at, frame) -> {
                // the drag may have ended before the frame arrived
                if (!isScrubbing || !previewing) {
                    return;
                }
                if (frame != null) {
                    seekBubble.frame(frame, previewAt);
                } else if (previews == null || previews.failed()) {
                    seekBubble.timeOnly();
                } else {
                    seekBubble.noFrame();
                }
            });
            return;
        }
        // previews off: the film itself follows the drag
        final long diff = position - scrubbingStart;
        if (Math.abs(diff) > 1000) {
            scrubbingNoticeable = true;
        }
        if (scrubbingNoticeable) {
            playerView.clearIcon();
            playerView.setCustomErrorMessage(Utils.formatMilisSign(diff));
        }
        if (frameRendered) {
            frameRendered = false;
            if (player != null) {
                player.seekTo(position);
            }
        }
    }

    private void remeasureOverPicture() {
        playerView.post(() -> {
            if (overlayCard != null) {
                overlayCard.refresh();
            }
            updateSubtitlePictureArea();
        });
    }

    @Nullable
    private androidx.media3.common.VideoSize knownVideoSize() {
        final androidx.media3.common.VideoSize now =
                player == null ? null : player.getVideoSize();
        if (now != null && now.width > 0 && now.height > 0) {
            return now;
        }
        return lastVideoSize;
    }

    private void applyVideoShape() {
        remeasureOverPicture();

        final Format format = videoFormat();
        if (format == null) {
            return;
        }

        // mpv's surface must always cover the player to draw subtitles on the bars
        if (aspectStep >= 3 || player instanceof com.brouken.player.mpv.MpvPlayer) {
            applyAspectStep(false);
        }

        updateSubtitleViewMargin(format);
        updateSubtitlePictureArea();

        if (mPrefs.refreshSubtitleVerticalPositionForVideoHeight(format.height)) {
            updateSubtitleStyle(this);
            osdSettingsController.updateSubtitlePosition();
        }
    }

    public void updateSubtitleStyle(final Context context) {
        if (engineUi() != null) {
            engineUi().applySubtitleStyle();
        }
    }

    // cues may use the black bars, matching mpv's sub-use-margins
    void updateSubtitlePictureArea() {
        final SubtitleView subtitleView = playerView.getSubtitleView();
        if (subtitleView == null) {
            return;
        }
        subtitleView.post(() -> {
            playerView.cueModifier.setPictureArea(0f, 1f);
            if (player != null && player.isCommandAvailable(Player.COMMAND_GET_TEXT)) {
                subtitleView.setCues(
                        playerView.cueModifier.modifyCues(player.getCurrentCues().cues));
            }
        });
    }

    public void updateSubtitleDelay(int delayMs) {
        mPrefs.updateSubtitleDelay(delayMs);
        applySubtitleDelay();
    }

    private void applySubtitleDelay() {
        int newDelayMs = mPrefs.getSubtitleDelayForUri(mPrefs.mediaUri);
        subtitleDelayMs.set(newDelayMs);

        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            ((com.brouken.player.mpv.MpvPlayer) player).setSubtitleDelayMs(newDelayMs);
        } else if (exo() != null) {
            // paused, Media3 renders once a second; a message makes it render now, so each step
            // shows its line while the button is held
            exo().createMessage((type, payload) -> { }).send();
        }
    }

    // saved at once, applied 500 ms after the last press
    public void updateAudioDelay(int delayMs) {
        mPrefs.updateAudioDelay(delayMs);
        playerView.removeCallbacks(audioDelayApplyRunnable);
        playerView.postDelayed(audioDelayApplyRunnable, 500);
    }

    private void applyAudioDelay() {
        final int newDelayMs = mPrefs.getAudioDelayForUri(mPrefs.mediaUri);
        final int oldDelayMs = audioDelayMs.get();
        if (player == null || newDelayMs == oldDelayMs) {
            audioDelayMs.set(newDelayMs);
            return;
        }

        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            audioDelayMs.set(newDelayMs);
            ((com.brouken.player.mpv.MpvPlayer) player).setAudioDelayMs(newDelayMs);
            return;
        }

        // Media3's clock never runs back, so only a lower delay needs a seek
        final long soundPositionMs = Math.max(0, player.getCurrentPosition() - oldDelayMs);
        audioDelayMs.set(newDelayMs);
        if (newDelayMs < oldDelayMs) {
            com.brouken.player.engine.SeekPrecision.exact(player);
            player.seekTo(soundPositionMs);
        }
    }

    // mpv's delay properties exist only once the file is open
    private void restoreDelays() {
        final int subtitleDelay = mPrefs.getSubtitleDelayForUri(mPrefs.mediaUri);
        final int audioDelay = mPrefs.getAudioDelayForUri(mPrefs.mediaUri);
        subtitleDelayMs.set(subtitleDelay);
        audioDelayMs.set(audioDelay);
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            final com.brouken.player.mpv.MpvPlayer mpvPlayer =
                    (com.brouken.player.mpv.MpvPlayer) player;
            mpvPlayer.setSubtitleDelayMs(subtitleDelay);
            mpvPlayer.setAudioDelayMs(audioDelay);
        }
    }

    private void restartPlayback() {
        if (BuildConfig.DEBUG) Utils.log("Restarting playback");
        if (player != null) {
            MediaItem currentItem = player.getCurrentMediaItem();
            if (currentItem != null) {
                long currentPos = player.getCurrentPosition();
                boolean playWhenReady = player.getPlayWhenReady();
                player.setMediaItem(currentItem, currentPos);
                player.setPlayWhenReady(playWhenReady);
                player.prepare();
            }
        }
    }

    void searchSubtitles() {
        if (mPrefs.mediaUri == null)
            return;

        if (Utils.isSupportedNetworkUri(mPrefs.mediaUri) && Utils.isProgressiveContainerUri(mPrefs.mediaUri)) {
            SubtitleUtils.clearCache(this, subtitleFilesInUse());
            if (SubtitleFinder.isUriCompatible(mPrefs.mediaUri)) {
                subtitleFinder = new SubtitleFinder(PlayerActivity.this, mPrefs.mediaUri);
                subtitleFinder.start();
            }
            return;
        }
        // a stream has no folder; looking for one walked every granted folder on the main thread
        if (isWebLink(mPrefs.mediaUri)) {
            return;
        }

        if (mPrefs.scopeUri != null || isTvBox) {
            DocumentFile video = null;
            File videoRaw = null;
            final String scheme = mPrefs.mediaUri.getScheme();

            if (mPrefs.scopeUri != null) {
                video = findInScopes(mPrefs.mediaUri);
            } else if (ContentResolver.SCHEME_FILE.equals(scheme)) {
                videoRaw = new File(mPrefs.mediaUri.getSchemeSpecificPart());
                video = DocumentFile.fromFile(videoRaw);
            }

            if (video != null) {
                DocumentFile subtitle = null;
                if (mPrefs.scopeUri != null) {
                    subtitle = SubtitleUtils.findSubtitle(video);
                } else if (ContentResolver.SCHEME_FILE.equals(scheme)) {
                    File parentRaw = videoRaw.getParentFile();
                    DocumentFile dir = DocumentFile.fromFile(parentRaw);
                    subtitle = SubtitleUtils.findSubtitle(video, dir);
                }

                if (subtitle != null) {
                    handleSubtitles(subtitle.getUri());
                    return;
                }
            }
        }

        final Uri beside = SubtitleUtils.findBeside(this, mPrefs.mediaUri);
        if (beside != null) {
            handleSubtitles(beside);
        }
    }

    @Nullable
    private DocumentFile findInScopes(final Uri media) {
        if (media == null) {
            return null;
        }
        final boolean pathInUri =
                "com.android.externalstorage.documents".equals(media.getHost())
                        || "org.courville.nova.provider".equals(media.getHost());

        for (final Uri scope : mPrefs.scopeUris) {
            DocumentFile found = null;
            try {
                if (pathInUri) {
                    found = SubtitleUtils.findUriInScope(this, scope, media);
                }
                if (found == null) {
                    final DocumentFile fileScope = DocumentFile.fromTreeUri(this, scope);
                    final DocumentFile fileMedia = DocumentFile.fromSingleUri(this, media);
                    found = SubtitleUtils.findDocInScope(fileScope, fileMedia);
                }
            } catch (SecurityException | IllegalArgumentException e) {
                // revoked grant or removed card; keep looking in the others
                Utils.log("A granted folder could not be read: " + e);
            }
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static boolean isWebLink(@Nullable final Uri uri) {
        final String scheme = uri == null ? null : uri.getScheme();
        return com.brouken.player.network.NetworkProvider.isRemote(uri) || (scheme != null
                && (scheme.startsWith("http") || scheme.equals("rtsp") || scheme.equals("rtmp")));
    }

    Uri findNext() {
        if (isWebLink(mPrefs.mediaUri) || Library.isAudio(mPrefs.mediaUri, mPrefs.mediaType)) {
            return null;
        }
        if (mPrefs.scopeUri != null || isTvBox) {
            DocumentFile video = null;
            File videoRaw = null;

            if (!isTvBox && mPrefs.scopeUri != null) {
                video = findInScopes(mPrefs.mediaUri);
            } else if (isTvBox) {
                videoRaw = new File(mPrefs.mediaUri.getSchemeSpecificPart());
                video = DocumentFile.fromFile(videoRaw);
            }

            if (video != null) {
                DocumentFile next;
                if (!isTvBox) {
                    next = SubtitleUtils.findNext(video);
                } else {
                    File parentRaw = videoRaw.getParentFile();
                    DocumentFile dir = DocumentFile.fromFile(parentRaw);
                    next = SubtitleUtils.findNext(video, dir);
                }
                if (next != null) {
                    return next.getUri();
                }
            }
        }
        return null;
    }

    void askForScope(boolean loadSubtitlesOnCancel, boolean skipToNextOnCancel) {
        final AlertDialog.Builder builder = new AlertDialog.Builder(PlayerActivity.this);
        builder.setMessage(String.format(getString(R.string.request_scope), getString(R.string.app_name)));
        builder.setPositiveButton(android.R.string.ok, (dialogInterface, i) -> requestDirectoryAccess()
        );
        builder.setNegativeButton(android.R.string.cancel, (dialog, which) -> {
            mPrefs.markScopeAsked();
            if (loadSubtitlesOnCancel) {
                loadSubtitleFile(mPrefs.mediaUri);
            }
            if (skipToNextOnCancel) {
                nextUri = findNext();
                if (nextUri != null) {
                    skipToNext();
                }
            }
        });
        final AlertDialog dialog = builder.create();
        Utils.showFocused(dialog, AlertDialog.BUTTON_POSITIVE);
    }

    void resetHideCallbacks() {
        if (haveMedia && player != null && player.isPlaying() && !audioOnlyShown) {
            // keeps the controller visible, an alternative to resetHideCallbacks()
            playerView.setControllerShowTimeoutMs(PlayerActivity.CONTROLLER_TIMEOUT);
        }
    }

    private final Runnable showLoading = () -> updateLoading(true);

    private static final long BUFFER_POLL_MS = 5_000L;
    private static final long BUFFER_NO_PROGRESS_MS = 30_000L;
    private static final long STARTUP_NO_PROGRESS_MS = 65_000L;
    private long bufferProgressAt;
    private long watchedBufferPosition;
    private long watchedPlaybackPosition;
    private long watchedNetworkBytes;

    private void watchNetworkBuffering() {
        if (!Utils.isSupportedNetworkUri(mPrefs.mediaUri)
                && !com.brouken.player.network.NetworkProvider.isRemote(mPrefs.mediaUri)) return;
        bufferProgressAt = SystemClock.elapsedRealtime();
        watchedBufferPosition = player.getBufferedPosition();
        watchedPlaybackPosition = player.getCurrentPosition();
        watchedNetworkBytes = startupBufferBytes();
        coordinatorLayout.postDelayed(checkBuffering, BUFFER_POLL_MS);
    }

    private long startupBufferBytes() {
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            return ((com.brouken.player.mpv.MpvPlayer) player).forwardCacheBytes();
        }
        return networkSpeed == null ? 0 : networkSpeed.totalBytes();
    }

    private final Runnable checkBuffering = new Runnable() {
        @Override
        public void run() {
            if (!ownsPlayer() || (!alive && !keptPlayingInBackground)
                    || player.getPlaybackState() != Player.STATE_BUFFERING) return;
            final long now = SystemClock.elapsedRealtime();
            final long buffered = player.getBufferedPosition();
            final long position = player.getCurrentPosition();
            final long bytes = readyOnce ? watchedNetworkBytes : startupBufferBytes();
            final boolean startupTransfer = !readyOnce && bytes > watchedNetworkBytes;
            watchedNetworkBytes = bytes;
            if (buffered - watchedBufferPosition >= 250 || position - watchedPlaybackPosition >= 250
                    || startupTransfer) {
                bufferProgressAt = now;
                watchedBufferPosition = buffered;
                watchedPlaybackPosition = position;
            }
            if (now - bufferProgressAt < (readyOnce ? BUFFER_NO_PROGRESS_MS : STARTUP_NO_PROGRESS_MS)) {
                coordinatorLayout.postDelayed(this, BUFFER_POLL_MS);
                return;
            }
            stopStalledStream();
        }
    };

    private void stopStalledStream() {
        final boolean offline = Utils.playbackIsOffline(this, mPrefs.mediaUri);
        if (!offline && (readyOnce || reconnectAttempt >= 0)
                && reconnectBrokenStream("buffering timed out")) return;
        if (!offline && !readyOnce && retryNetworkOpen()) return;
        if (!offline && !readyOnce && retryBundledMpv(false)) return;
        if (!offline && !readyOnce && !mpvFallbackActive && "auto".equals(mPrefs.playbackEngine)
                && player instanceof com.brouken.player.mpv.MpvPlayer && mPrefs.startsOnMpv()) {
            mPrefs.forgetMpv();
            playOnLoad = true;
            rebuildPlayer();
            return;
        }
        if (!offline && exo() != null && !readyOnce
                && tryMpvFallback("buffering timed out", R.string.engine_fallback_mpv, false)) return;
        releasePlayer(readyOnce);
        updateLoading(false);
        showStreamRetry(offline);
    }

    private void showStreamRetry(boolean offline) {
        if (!alive) return;
        dismissStreamRetry();
        final Uri interrupted = mPrefs.mediaUri;
        playerView.showController();
        streamRetryDialog = new AlertDialog.Builder(this)
                .setTitle(offline ? R.string.playback_offline : R.string.playback_stream_unresponsive)
                .setMessage(R.string.playback_stream_retry_help)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.network_retry, (dialog, which) -> {
                    if (!java.util.Objects.equals(interrupted, mPrefs.mediaUri)) return;
                    networkOpenRetries = 0;
                    retriedWebSource = false;
                    if (webVideoFor(mPrefs.mediaUri) != null) {
                        webVideo = null;
                        forceWebLookup = true;
                    }
                    playOnLoad = true;
                    rebuildPlayer();
                }).create();
        Utils.showFocused(streamRetryDialog, AlertDialog.BUTTON_POSITIVE);
    }

    private void dismissStreamRetry() {
        if (streamRetryDialog != null) {
            streamRetryDialog.dismiss();
            streamRetryDialog = null;
        }
    }

    private void updateLoading(final boolean enableLoading) {
        if (enableLoading) {
            // kept in place, so the buttons either side stay clear of the spinner
            exoPlayPause.setVisibility(View.INVISIBLE);
            loadingProgressBar.setVisibility(View.VISIBLE);
            hideOverlayCard();
        } else {
            loadingProgressBar.setVisibility(View.GONE);
            exoPlayPause.setVisibility(View.VISIBLE);
            if (player != null && !player.isPlaying()) {
                updateOverlayCard(false);
            }
            if (focusPlay) {
                focusPlay = false;
                focusPlayButton();
            }
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    @Override
    protected void onUserLeaveHint() {
        if (mPrefs != null && mPrefs.autoPiP && player != null && player.isPlaying() && Utils.isPiPSupported(this))
            enterPiP();
        else
            super.onUserLeaveHint();
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void enterPiP() {
        hideOverlayCard();
        final AppOpsManager appOpsManager = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
        if (AppOpsManager.MODE_ALLOWED != appOpsManager.checkOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, android.os.Process.myUid(), getPackageName())) {
            final Intent intent = new Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.fromParts("package", getPackageName(), null));
            if (intent.resolveActivity(getPackageManager()) != null) {
                startActivity(intent);
            }
            return;
        }

        if (player == null) {
            return;
        }

        playerView.setControllerAutoShow(false);
        playerView.hideController();

        final Format format = videoFormat();

        // Media3: https://github.com/google/ExoPlayer/issues/8611; mpv's surface follows the window
        if (engineUi() != null) {
            engineUi().onEnterPip(format);
            pipPrepared = true;
        }

        if (format != null) {
            Rational rational = Utils.getRational(format);
            if (Build.VERSION.SDK_INT >= 33 &&
                    getPackageManager().hasSystemFeature(FEATURE_EXPANDED_PICTURE_IN_PICTURE) &&
                    (rational.floatValue() > rationalLimitWide.floatValue() || rational.floatValue() < rationalLimitTall.floatValue())) {
                ((PictureInPictureParams.Builder) mPictureInPictureParamsBuilder).setExpandedAspectRatio(rational);
            }
            if (rational.floatValue() > rationalLimitWide.floatValue())
                rational = rationalLimitWide;
            else if (rational.floatValue() < rationalLimitTall.floatValue())
                rational = rationalLimitTall;

            ((PictureInPictureParams.Builder) mPictureInPictureParamsBuilder).setAspectRatio(rational);
        }
        boolean entered;
        try {
            entered = enterPictureInPictureMode(
                    ((PictureInPictureParams.Builder) mPictureInPictureParamsBuilder).build());
        } catch (IllegalStateException | IllegalArgumentException e) {
            entered = false;
        }
        if (!entered && pipPrepared) {
            // refused: undo the surface preparation
            pipPrepared = false;
            if (engineUi() != null) {
                engineUi().onExitPip();
            }
        }
    }

    void setEndControlsVisible(boolean visible) {
        endControlsVisible = visible;
        final int deleteVisible = (visible && haveMedia && Utils.isDeletable(this, mPrefs.mediaUri)) ? View.VISIBLE : View.GONE;
        // a known neighbour keeps Next on screen for the whole film
        final boolean endOffer = visible && haveMedia
                && !Library.isAudio(mPrefs.mediaUri, mPrefs.mediaType)
                && (nextUri != null || (mPrefs.askScope && !isTvBox));
        final int nextVisible = (endOffer || neighbours.next != null || audioQueue != null)
                ? View.VISIBLE : View.GONE;
        findViewById(R.id.delete).setVisibility(deleteVisible);
        findViewById(R.id.next).setVisibility(nextVisible);
    }

    void askDeleteMedia() {
        final AlertDialog.Builder builder = new AlertDialog.Builder(PlayerActivity.this);
        builder.setMessage(getString(R.string.delete_query));
        builder.setPositiveButton(R.string.delete_confirmation, (dialogInterface, i) -> {
            releasePlayer();
            deleteMedia();
            if (nextUri == null) {
                haveMedia = false;
                setEndControlsVisible(false);
                playerView.setControllerShowTimeoutMs(-1);
            } else {
                skipToNext();
            }
        });
        builder.setNegativeButton(android.R.string.cancel, (dialog, which) -> {
        });
        final AlertDialog dialog = builder.create();
        // focus Cancel so a stray OK on a remote cannot delete the file
        Utils.showFocused(dialog, AlertDialog.BUTTON_NEGATIVE);
    }

    void deleteMedia() {
        try {
            if (ContentResolver.SCHEME_CONTENT.equals(mPrefs.mediaUri.getScheme())) {
                DocumentsContract.deleteDocument(getContentResolver(), mPrefs.mediaUri);
            } else if (ContentResolver.SCHEME_FILE.equals(mPrefs.mediaUri.getScheme())) {
                final File file = new File(mPrefs.mediaUri.getSchemeSpecificPart());
                if (file.canWrite()) {
                    file.delete();
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void dispatchPlayPause() {
        if (player == null)
            return;

        @Player.State int state = player.getPlaybackState();
        if (state == Player.STATE_IDLE || state == Player.STATE_ENDED || !player.getPlayWhenReady()) {
            shortControllerTimeout = true;
            androidx.media3.common.util.Util.handlePlayButtonAction(player);
        } else {
            androidx.media3.common.util.Util.handlePauseButtonAction(player);
        }
    }

    // playMedia forgets the folder, so it is handed back afterwards
    private void playInFolder(final Uri uri) {
        final String folder = folderOfCurrent;
        final AudioQueue queue = audioQueue;
        final boolean song = queue != null && queue.contains(uri);
        playMedia(uri, null, song);
        if (song) {
            folderOfCurrent = folder;
            audioQueue = queue;
            // Preserve the selected track and folder across activity recreation.
            final Intent track = new Intent(this, PlayerActivity.class).setAction(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mPrefs.mediaType)
                    .putExtra(HomeActivity.EXTRA_FROM_HOME, true)
                    .putExtra(HomeActivity.EXTRA_FOLDER, folder);
            setIntent(track);
            setNeighbours(queue.around(uri));
        } else {
            useFolder(folder);
        }
    }

    // neighbours come from a media store query, so off the main thread
    private void useFolder(@Nullable final String folder) {
        if (neighboursThread != null) {
            neighboursThread.interrupt();
        }
        folderOfCurrent = folder;
        audioQueue = null;
        setNeighbours(com.brouken.player.home.Neighbours.none());
        if (folder == null || mPrefs.mediaUri == null) {
            applyQueue();
            return;
        }
        final Uri asked = mPrefs.mediaUri;
        final boolean song = Library.isAudio(asked, mPrefs.mediaType);
        neighboursThread = new Thread(Background.safely(() -> {
            final AudioQueue queue = song ? AudioQueue.load(this, folder) : null;
            final com.brouken.player.home.Neighbours.Either found = song
                    ? com.brouken.player.home.Neighbours.none()
                    : com.brouken.player.home.Neighbours.of(this, folder, asked);
            final Thread request = Thread.currentThread();
            runOnUiThread(() -> {
                // another film may have been opened meanwhile
                if (request == neighboursThread && !isDestroyed()
                        && asked.equals(mPrefs.mediaUri) && folder.equals(folderOfCurrent)) {
                    if (queue != null && queue.contains(asked)) {
                        audioQueue = queue;
                        queue.setShuffle(!ControlOrder.hidden(this).contains(ControlOrder.SHUFFLE)
                                && mPrefs.mSharedPreferences.getBoolean(PREF_AUDIO_SHUFFLE, false), asked);
                        setNeighbours(queue.around(asked));
                        return;
                    }
                    setNeighbours(found);
                }
            });
        }), "neighbours");
        neighboursThread.start();
    }

    private void loadQueue(@Nullable final Uri uri) {
        final String list = com.brouken.player.ytdlp.WebQueue.listOf(uri);
        final boolean music = com.brouken.player.ytdlp.WebQueue.isMusic(uri);
        if (list == null || (webQueue != null && webQueue.listId.equals(list) && webQueue.music == music)) {
            applyQueue();
            return;
        }
        if (list.equals(queueLoading)) {
            return;
        }
        queueLoading = list;
        new Thread(Background.safely(() -> {
            final com.brouken.player.ytdlp.WebQueue queue = com.brouken.player.ytdlp.WebQueue.load(
                    this, list, music, new java.util.concurrent.atomic.AtomicReference<>());
            runOnUiThread(() -> {
                if (list.equals(queueLoading)) {
                    queueLoading = null;
                }
                if (queue != null && alive) {
                    webQueue = queue;
                    applyQueue();
                }
            });
        }), "web queue").start();
    }

    // Previous and Next walk the playlist, and its end plays on as a folder does
    private void applyQueue() {
        final boolean inQueue = webQueue != null && webQueue.indexOf(mPrefs.mediaUri) >= 0;
        if (buttonQueue != null) {
            buttonQueue.setVisibility(inQueue ? View.VISIBLE : View.GONE);
        }
        if (inQueue) {
            setNeighbours(com.brouken.player.home.Neighbours.between(
                    webQueue.previous(mPrefs.mediaUri), webQueue.next(mPrefs.mediaUri)));
            // the list often arrives after the video is already showing
            if (pictureSeen) {
                History.setListPlace(mPrefs.mSharedPreferences, webQueue.listId,
                        webQueue.indexOf(mPrefs.mediaUri) + 1, webQueue.entries.size());
            }
        }
    }

    private void showQueueMenu() {
        final com.brouken.player.ytdlp.WebQueue queue = webQueue;
        if (queue == null) {
            return;
        }
        hideOverlayCardForNow();
        final int at = queue.indexOf(mPrefs.mediaUri);
        final List<com.brouken.player.online.ListPicker.Row> rows = new ArrayList<>();
        for (int i = 0; i < queue.entries.size(); i++) {
            final com.brouken.player.ytdlp.WebQueue.Entry entry = queue.entries.get(i);
            final String title = (i + 1) + ". " + (entry.available && entry.title != null
                    ? entry.title : getString(R.string.web_queue_unavailable));
            final String detail = entry.seconds > 0 ? Utils.formatMilis(entry.seconds * 1000) : null;
            final boolean current = i == at;
            rows.add(new com.brouken.player.online.ListPicker.Row() {
                @NonNull
                @Override
                public String title() {
                    return title;
                }

                @Nullable
                @Override
                public String detail() {
                    return detail;
                }

                @Override
                public boolean current() {
                    return current;
                }
            });
        }
        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(R.string.controls_name_queue), rows, index -> {
                    if (!queue.entries.get(index).available) {
                        Utils.showText(playerView, getString(R.string.web_failed_never), 2500);
                    } else if (index != at) {
                        playlistMovedOn = false;
                        playInFolder(queue.uriOf(queue.entries.get(index)));
                    }
                }));
    }

    private void setNeighbours(final com.brouken.player.home.Neighbours.Either found) {
        neighbours = found;
        updateSkipButtons();
    }

    private void updateSkipButtons() {
        final ImageButton previous = findViewById(R.id.prev);
        final ImageButton next = findViewById(R.id.next);
        final ImageButton shuffle = findViewById(R.id.audio_shuffle);
        final boolean songs = audioQueue != null;
        if (previous != null) {
            previous.setVisibility(songs || neighbours.previous != null ? View.VISIBLE : View.GONE);
            Utils.setButtonEnabled(this, previous, !songs || neighbours.previous != null);
        }
        if (next != null) {
            setEndControlsVisible(endControlsVisible);
            Utils.setButtonEnabled(this, next, !songs || neighbours.next != null);
        }
        if (shuffle != null) {
            shuffle.setVisibility(songs && audioQueue.canShuffle() ? View.VISIBLE : View.GONE);
            final boolean selected = songs && audioQueue.shuffled();
            shuffle.setSelected(selected);
            shuffle.setImageResource(selected ? R.drawable.exo_styled_controls_shuffle_on
                    : R.drawable.exo_styled_controls_shuffle_off);
            shuffle.setContentDescription(getString(selected
                    ? R.string.exo_controls_shuffle_on_description
                    : R.string.exo_controls_shuffle_off_description));
        }
    }

    void skipToNext() {
        if (nextUri != null) {
            playOnLoad = true;
            releasePlayer();
            resetApiAccess();
            mPrefs.updateMedia(this, nextUri, null);
            searchSubtitles();
            initializePlayer();
        }
    }

    void notifyAudioSessionUpdate(final boolean active) {
        final Intent intent = new Intent(active ? AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION
                : AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        intent.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId());
        intent.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
        if (active) {
            intent.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MOVIE);
        }
        try {
            sendBroadcast(intent);
        } catch (SecurityException e) {
            e.printStackTrace();
        }
    }

    void updateButtons(final boolean enable) {
        if (buttonPiP != null) {
            Utils.setButtonEnabled(this, buttonPiP, enable);
        }
        Utils.setButtonEnabled(this, buttonAspectRatio, enable);
        // always enabled: the panel is useful before a file is open
        Utils.setButtonEnabled(this, exoSettings, true);
    }

    // Media3 scales the view; mpv zooms inside its surface, so subtitles stay put
    private void scaleStart() {
        isScaling = true;
        final com.brouken.player.engine.EngineUi ui = engineUi();
        if (ui != null && ui.zoomsInEngine()) {
            scaleFactor = ui.zoom();
        } else {
            if (playerView.getResizeMode() != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM);
            }
            scaleFactor = playerView.getVideoSurfaceView().getScaleX();
        }
        playerView.removeCallbacks(playerView.textClearRunnable);
        playerView.clearIcon();
        playerView.setCustomErrorMessage((int) (scaleFactor * 100) + "%");
        playerView.hideController();
        isScaleStarting = true;
    }

    private float zoomFit() {
        final com.brouken.player.engine.EngineUi ui = engineUi();
        return ui != null ? ui.zoomFit() : playerView.getScaleFit();
    }

    private void scale(boolean up) {
        if (up) {
            scaleFactor += 0.02;
        } else {
            scaleFactor -= 0.02;
        }
        scaleFactor = Utils.normalizeScaleFactor(scaleFactor, zoomFit());
        final com.brouken.player.engine.EngineUi ui = engineUi();
        if (ui != null) {
            ui.setZoom(scaleFactor);
        } else {
            playerView.setScale(scaleFactor);
        }
        // less zoom leaves less room to move the picture in
        playerView.panBy(0f, 0f);
        playerView.setCustomErrorMessage((int) (scaleFactor * 100) + "%");
    }

    private void scaleEnd() {
        isScaling = false;
        playerView.postDelayed(playerView.textClearRunnable, 200);
        if (player != null && !player.isPlaying()) {
            playerView.showController();
        }
        if (Math.abs(zoomFit() - scaleFactor) < 0.01 / 2) {
            playerView.resetPan();
            final com.brouken.player.engine.EngineUi ui = engineUi();
            if (ui != null && ui.zoomsInEngine()) {
                ui.setZoom(1f);
            } else {
                playerView.setScale(1.f);
                playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
            }
        }
        updatebuttonAspectRatioIcon();
    }

    private boolean zoomedByHand() {
        final com.brouken.player.engine.EngineUi ui = engineUi();
        if (ui != null && ui.zoomsInEngine()) {
            return ui.zoom() > 1.001f;
        }
        return playerView.getResizeMode() == AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
    }

    private void updatebuttonAspectRatioIcon() {
        // a pinch has put the picture somewhere none of the steps describes
        if (aspectStep == 0 && zoomedByHand()) {
            buttonAspectRatio.setImageResource(R.drawable.ic_fit_screen_24dp);
            return;
        }
        final int step = aspectStep >= 0 && aspectStep < ASPECT_ICONS.length ? aspectStep : 0;
        buttonAspectRatio.setImageResource(ASPECT_ICONS[step]);
    }


    private static final java.util.regex.Pattern ORIGINAL_AUDIO_LABEL = java.util.regex.Pattern
            .compile("\\boriginal\\b", java.util.regex.Pattern.CASE_INSENSITIVE);

    private void pickOriginalAudio(final Tracks tracks) {
        if (checkedOriginalAudio || player == null || !Prefs.TRACK_ORIGINAL.equals(mPrefs.languageAudio)
                || mPrefs.audioTrackId != null || pendingAudioPick != null
                || hasOverrideType(C.TRACK_TYPE_AUDIO)) return;
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_AUDIO) continue;
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i)) continue;
                final Format format = group.getTrackFormat(i);
                final boolean labelledOriginal = format.label != null
                        && ORIGINAL_AUDIO_LABEL.matcher(format.label).find();
                if ((format.roleFlags & C.ROLE_FLAG_MAIN) == 0 && !labelledOriginal) continue;
                checkedOriginalAudio = true;
                if (!group.isTrackSelected(i)) {
                    automaticOriginalAudio = new TrackSelectionOverride(group.getMediaTrackGroup(), i);
                    player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                            .setOverrideForType(automaticOriginalAudio)
                            .build());
                }
                return;
            }
        }
    }

    private void applyImmediatePreferences() {
        Utils.toggleSystemUi(this, playerView, controllerVisible);
        controlView.requestApplyInsets();
        if (youTubeOverlay != null) {
            youTubeOverlay.seekSeconds(mPrefs.doubleTapSeekSeconds);
        }
        // the running player is not rebuilt after settings, so tell it directly
        if (trackSelector != null) {
            final String[] audioLanguages = Languages.audio(this);
            final String[] textLanguages = Languages.subtitle(this);
            trackSelector.setParameters(trackSelector.buildUponParameters()
                    .setPreferredAudioLanguages(audioLanguages)
                    .setPreferredTextLanguages(textLanguages));
        }
        updateSubtitleStyle(this);
        applyVolumeBoost();
        applyKeepScreenOn(player != null && player.isPlaying());
        updateClock();
        if (controllerVisible) startDurationTicker();
        // set both ways here; Media3 only, mpv has no equivalent
        if (exo() != null) {
            exo().setSkipSilenceEnabled(mPrefs.skipSilence);
        }
        if (onlineController != null && !onlineController.skipEnabled()) {
            updateSkipEnabled(false);
        }
    }


    // the Volume boost setting: about twice as loud throughout
    private static final int VOLUME_BOOST_GAIN_MB = 1000;
    // the setting's boost is always on and never shown; a swipe above full adds more
    public static boolean boostAlways;
    private static final android.os.Handler volumeHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    // the effect restarts its limiter on each change, so a fast swipe is thinned out
    private static final long GAIN_CHANGE_MS = 60;
    private static long gainChangedAt;
    private static final Runnable applyGain = PlayerActivity::applyGainNow;

    // mpv exposes no audio session for the effect, so its boost is the volume property
    static boolean canBoostVolume() {
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            return true;
        }
        try {
            return loudnessEnhancer != null && loudnessEnhancer.hasControl();
        } catch (Exception e) {
            return false;
        }
    }

    // mpv has one volume property, so fine volume and both boosts multiply here
    static void applyEngineVolume() {
        if (player == null) {
            return;
        }
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            ((com.brouken.player.mpv.MpvPlayer) player)
                    .setFullVolumePercent(Utils.boostedPercent() * (boostAlways ? 1.5f : 1f));
        }
        player.setVolume(fineVolume);
    }

    static void applyBoostLevel() {
        applyEngineVolume();
        if (player instanceof com.brouken.player.mpv.MpvPlayer || loudnessEnhancer == null) {
            return;
        }
        volumeHandler.removeCallbacks(applyGain);
        final long wait = gainChangedAt + GAIN_CHANGE_MS - android.os.SystemClock.uptimeMillis();
        if (wait > 0) {
            volumeHandler.postDelayed(applyGain, wait);
        } else {
            applyGainNow();
        }
    }

    private static void applyGainNow() {
        if (loudnessEnhancer == null) {
            return;
        }
        gainChangedAt = android.os.SystemClock.uptimeMillis();
        try {
            final int gain = (boostAlways ? VOLUME_BOOST_GAIN_MB : 0) + boostLevel * Utils.BOOST_STEP_MB;
            loudnessEnhancer.setTargetGain(gain);
            loudnessEnhancer.setEnabled(gain > 0);
        } catch (Exception e) {
            // a device that refuses the effect plays at normal volume
            Utils.log("Volume boost unavailable: " + e);
        }
    }

    // a swiped boost applies only while the device is still at full volume
    @Nullable
    private Object evenVolume;

    // quiet speech up, loud scenes down. Media3 only: mpv's FFmpeg is built without any
    // compressor filter, and asking for one stops it playing
    private void applyEvenVolume(final int session) {
        if (evenVolume != null) {
            try {
                ((android.media.audiofx.AudioEffect) evenVolume).release();
            } catch (Exception ignored) {
                // already gone with its session
            }
            evenVolume = null;
        }
        if (!mPrefs.evenVolume() || Build.VERSION.SDK_INT < Build.VERSION_CODES.P
                || !(player instanceof ExoPlayer) || session == C.AUDIO_SESSION_ID_UNSET) {
            return;
        }
        try {
            final android.media.audiofx.DynamicsProcessing.Config config =
                    new android.media.audiofx.DynamicsProcessing.Config.Builder(
                            android.media.audiofx.DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                            2, false, 0, true, 1, false, 0, true).build();
            final android.media.audiofx.DynamicsProcessing.MbcBand band =
                    new android.media.audiofx.DynamicsProcessing.MbcBand(true, 20000f,
                            3f, 80f, 2.5f, -32f, 0f, -90f, 1f, 0f, 9f);
            for (int channel = 0; channel < 2; channel++) {
                config.setMbcBandByChannelIndex(channel, 0, band);
                config.setLimiterByChannelIndex(channel, new android.media.audiofx.DynamicsProcessing.Limiter(
                        true, true, 0, 1f, 60f, 10f, -2f, 0f));
            }
            final android.media.audiofx.DynamicsProcessing processing =
                    new android.media.audiofx.DynamicsProcessing(0, session, config);
            processing.setEnabled(true);
            evenVolume = processing;
        } catch (Throwable e) {
            Utils.log("Even volume unavailable: " + e);
        }
    }

    private void applyVolumeBoost() {
        boostAlways = mPrefs.volumeBoost;
        if (boostLevel > 0 && !Utils.isVolumeMax(mAudioManager)) {
            boostLevel = 0;
        }
        applyBoostLevel();
        if (BuildConfig.DEBUG) {
            Utils.log("Volume boost: always " + boostAlways + ", swiped " + boostLevel);
        }
    }

    // e.g. 3840×2160 · HEVC · HDR · E-AC-3 5.1, from the selected tracks
    private DoviConvertingExtractorsFactory hdrTracks;

    void updateMetaLine() {
        if (metaView == null) {
            return;
        }
        if (player == null) {
            metaView.setVisibility(View.GONE);
            return;
        }

        final StringBuilder line = new StringBuilder();

        Format video = null;
        Format audio = null;
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSelected(i)) {
                    continue;
                }
                if (group.getType() == C.TRACK_TYPE_VIDEO && video == null) {
                    video = group.getTrackFormat(i);
                } else if (group.getType() == C.TRACK_TYPE_AUDIO && audio == null) {
                    audio = group.getTrackFormat(i);
                }
            }
        }

        // the engine reports a size even when the track carried none
        final androidx.media3.common.VideoSize size = player.getVideoSize();
        if (size.width > 0 && size.height > 0) {
            appendMeta(line, size.width + "\u00d7" + size.height);
        } else if (video != null && video.width > 0 && video.height > 0) {
            appendMeta(line, video.width + "\u00d7" + video.height);
        }

        if (video != null) {
            if (BuildConfig.DEBUG) {
                Utils.log("Details line from " + video + " colour " + video.colorInfo);
            }
            appendMeta(line, TrackNames.codec(video));
            final String hdrLabel = hdrTracks == null || player instanceof com.brouken.player.mpv.MpvPlayer
                    ? null : hdrTracks.hdrLabel(video);
            final String range = hdrLabel != null ? hdrLabel : TrackNames.dynamicRange(video);
            appendMeta(line, range != null ? range : TrackNames.dynamicRange(measuredTransfer));
            // Media3 reads no rate from MKV or TS; the measured one stands in
            final float fps = video.frameRate > 0 ? video.frameRate : measuredFrameRate;
            if (fps > 0) {
                appendMeta(line, TrackNames.frameRate(fps));
            }
        }

        if (audio != null) {
            final StringBuilder sound = new StringBuilder();
            final String codec = TrackNames.codec(audio);
            if (codec != null) {
                sound.append(codec);
            }
            final String layout = TrackNames.channelLayout(audio.channelCount);
            if (layout != null) {
                sound.append(sound.length() > 0 ? " " : "").append(layout);
            }
            appendMeta(line, sound.toString());
        }

        appendMeta(line, player instanceof com.brouken.player.mpv.MpvPlayer ? "mpv" : "Media3");

        // how fast the stream arrives, not the film's bitrate
        final String speed = streamSpeed();
        appendMeta(line, speed == null ? null : "\u2193 " + speed);

        metaView.setText(line.toString());
        metaView.setVisibility(line.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private static final long LAG_SETTLE_MS = 3000;
    private static final long LAG_WINDOW_MS = 6000;
    private boolean decoderLagSeen;

    // falling behind: more than one frame in seven thrown away, or the picture 0.3 s off the sound
    private void watchDecoderLag(float frameRate) {
        final Player watched = player;
        playerView.postDelayed(() -> {
            if (player != watched || !ownsPlayer()) return;
            final int start = droppedFrames(watched);
            playerView.postDelayed(() -> {
                if (player != watched || !ownsPlayer() || !watched.isPlaying() || start < 0) {
                    return;
                }
                final int dropped = droppedFrames(watched) - start;
                final double fps = watched instanceof com.brouken.player.mpv.MpvPlayer
                        ? ((com.brouken.player.mpv.MpvPlayer) watched).frameRate() : frameRate;
                final boolean pictureBehind = watched instanceof com.brouken.player.mpv.MpvPlayer
                        && Math.abs(((com.brouken.player.mpv.MpvPlayer) watched).avSync()) > 0.3;
                if (dropped > (fps > 0 ? fps : 24) * LAG_WINDOW_MS / 1000.0 / 7 || pictureBehind) {
                    decoderLagSeen = true;
                    capabilityAsked = false;
                    maybeWarnAboutCapability();
                }
            }, LAG_WINDOW_MS);
        }, LAG_SETTLE_MS);
    }

    private static int droppedFrames(Player watched) {
        if (watched instanceof com.brouken.player.mpv.MpvPlayer) {
            return ((com.brouken.player.mpv.MpvPlayer) watched).droppedFrames();
        }
        if (!(watched instanceof ExoPlayer)) return -1;
        final androidx.media3.exoplayer.DecoderCounters counters = ((ExoPlayer) watched).getVideoDecoderCounters();
        if (counters == null) return -1;
        counters.ensureUpdated();
        return counters.droppedBufferCount;
    }

    private void maybeWarnAboutCapability() {
        if (capabilityAsked || !haveMedia || player == null) {
            return;
        }
        capabilityAsked = true;

        if (!androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("warnCapability", true)) {
            return;
        }

        final Format video = selectedVideoFormat();
        if (video == null || video.width <= 0 || video.height <= 0) {
            return;
        }
        final int bitrate = video.bitrate > 0 ? video.bitrate : video.peakBitrate;
        Capability.Verdict verdict = Capability.check(video.sampleMimeType,
                video.width, video.height, bitrate);
        if (verdict != Capability.Verdict.FINE && exo() != null
                && MimeTypes.VIDEO_DOLBY_VISION.equals(video.sampleMimeType)) {
            final String fallbackMime = MediaCodecUtil.getAlternativeCodecMimeType(video);
            if (fallbackMime != null) {
                final Capability.Verdict fallback = Capability.check(fallbackMime,
                        video.width, video.height, bitrate);
                if (fallback == Capability.Verdict.FINE || verdict == Capability.Verdict.IMPOSSIBLE) {
                    verdict = fallback;
                }
            }
        }
        if (verdict == Capability.Verdict.FINE) {
            return;
        }

        final boolean onMpv = player instanceof com.brouken.player.mpv.MpvPlayer;
        // Both engines can decode in software even when the device has no hardware decoder.
        if (!decoderLagSeen) {
            watchDecoderLag(video.frameRate);
            return;
        }
        final boolean wasPlaying = player.getPlayWhenReady();
        if (wasPlaying) {
            player.pause();
        }

        final StringBuilder detail = new StringBuilder();
        detail.append(video.width).append('×').append(video.height);
        if (video.frameRate > 0) {
            detail.append(" · ").append(Math.round(video.frameRate)).append(" fps");
        }
        final String codec = TrackNames.codec(video);
        if (codec != null && !codec.isEmpty()) {
            detail.append(" · ").append(codec);
        }
        @SuppressLint("InflateParams")
        final View body = getLayoutInflater().inflate(R.layout.dialog_capability, null);
        ((TextView) body.findViewById(R.id.capability_detail)).setText(detail.toString());
        final android.widget.CheckBox dontWarn = body.findViewById(R.id.capability_dont_warn);

        final Runnable rememberChoice = () -> {
            if (dontWarn.isChecked()) {
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                        .edit().putBoolean("warnCapability", false).apply();
            }
        };

        final AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.capability_title)
                .setView(body)
                .setCancelable(false)
                .setPositiveButton(R.string.capability_continue, (dialog, which) -> {
                    rememberChoice.run();
                    if (wasPlaying && player != null) {
                        player.play();
                    }
                })
                .setNegativeButton(R.string.capability_quit, (dialog, which) -> {
                    rememberChoice.run();
                    finish();
                });

        if (Capability.otherEngineMightDoBetter(verdict, onMpv)) {
            final String other = getString(R.string.pref_engine_mpv);
            builder.setNeutralButton(getString(R.string.capability_try_other, other),
                    (dialog, which) -> {
                        rememberChoice.run();
                        androidx.preference.PreferenceManager
                                .getDefaultSharedPreferences(PlayerActivity.this)
                                .edit().putString("playbackEngine", "mpv").apply();
                        mPrefs.loadUserPreferences();
                        // ask again on the other engine
                        capabilityAsked = false;
                        decoderLagSeen = false;
                        rebuildPlayer();
                    });
        }

        Utils.showFocused(builder.create(), AlertDialog.BUTTON_POSITIVE);
    }

    @Nullable
    private Format selectedVideoFormat() {
        if (player != null) {
            for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
                if (group.getType() != C.TRACK_TYPE_VIDEO) {
                    continue;
                }
                for (int i = 0; i < group.length; i++) {
                    if (group.isTrackSelected(i)) {
                        return group.getTrackFormat(i);
                    }
                }
            }
        }
        return videoFormat();
    }

    // Media3 counts data source bytes; mpv reports its cache fill rate
    @Nullable
    private String streamSpeed() {
        if (player == null || !Utils.isSupportedNetworkUri(mPrefs.mediaUri)) {
            return null;
        }
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            return com.brouken.player.net.NetworkSpeed.format(
                    ((com.brouken.player.mpv.MpvPlayer) player).cacheSpeedBytesPerSecond());
        }
        return networkSpeed == null ? null
                : com.brouken.player.net.NetworkSpeed.format(networkSpeed.bytesPerSecond());
    }

    private final Runnable metaTick = new Runnable() {
        @Override
        public void run() {
            if (titleBar == null || titleBar.getVisibility() != View.VISIBLE) {
                return;
            }
            updateMetaLine();
            playerView.postDelayed(this, 1000);
        }
    };

    private void startMetaTicking() {
        if (playerView == null) {
            return;
        }
        playerView.removeCallbacks(metaTick);
        if (Utils.isSupportedNetworkUri(mPrefs.mediaUri)) {
            playerView.postDelayed(metaTick, 1000);
        }
    }

    private void stopMetaTicking() {
        if (playerView != null) {
            playerView.removeCallbacks(metaTick);
        }
    }

    private static void appendMeta(final StringBuilder line, final String part) {
        if (part == null || part.isEmpty()) {
            return;
        }
        if (line.length() > 0) {
            line.append("  \u00b7  ");
        }
        line.append(part);
    }

    // an exact seek decodes from the last keyframe, which lags behind a drag
    private static void seekToKeyframes(final SeekParameters parameters) {
        com.brouken.player.engine.SeekPrecision.apply(player, parameters);
    }

    private void applyKeepScreenOn(final boolean isPlaying) {
        playerView.setKeepScreenOn(isPlaying || mPrefs.keepScreenOn);
    }

    // asks for a folder first so subtitles can be found automatically; never on a TV
    void openSubtitleFilePicker() {
        if (!isTvBox && mPrefs.askScope) {
            askForScope(true, false);
        } else {
            loadSubtitleFile(mPrefs.mediaUri);
        }
    }

    private void showSubtitleMenu() {
        showSubtitleMenu(false);
    }

    private void showSubtitleMenu(boolean showAll) {
        hideOverlayCardForNow();
        final String filter = showAll ? "" : Languages.preferredSubtitleFilter(this, false);
        final List<SubtitleChoice> choices = new ArrayList<>();

        final Tracks tracks = player == null ? Tracks.EMPTY : player.getCurrentTracks();
        boolean anySelected = false;
        final List<SubtitleChoice> trackChoices = new ArrayList<>();
        final List<SubtitleChoice> preferred = new ArrayList<>();
        SubtitleChoice selectedOutsideFilter = null;
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_TEXT) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                final Format format = group.getTrackFormat(i);
                // YouTube's stream can carry its captions unnamed, so they'd list as web addresses;
                // the site's own list below names every one
                if (webVideoFor(mPrefs.mediaUri) != null && TrackNames.isAddress(format.label)) {
                    continue;
                }
                final boolean selected = group.isTrackSelected(i);
                anySelected |= selected;
                final SubtitleChoice choice = SubtitleChoice.track(this, group, i, format, selected);
                trackChoices.add(choice);
                if (Languages.matchesSubtitleFilter(filter, format.language)) {
                    preferred.add(choice);
                } else if (selected) {
                    selectedOutsideFilter = choice;
                }
            }
        }

        // off first, as Media3, VLC and the TV players put it
        choices.add(SubtitleChoice.off(this, !anySelected));
        // the site's other captions, fetched when picked
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(mPrefs.mediaUri);
        if (web != null) {
            for (final com.brouken.player.ytdlp.WebVideo.Caption caption : web.captions) {
                if (!caption.loaded) {
                    final SubtitleChoice choice = SubtitleChoice.action(caption.label, null, 0,
                            () -> addWebCaption(web, caption));
                    trackChoices.add(choice);
                    if (Languages.matchesSubtitleFilter(filter, caption.language)) preferred.add(choice);
                }
            }
        }
        if (preferred.isEmpty() || preferred.size() == trackChoices.size()) {
            choices.addAll(trackChoices);
        } else {
            if (selectedOutsideFilter != null) choices.add(selectedOutsideFilter);
            choices.addAll(preferred);
            choices.add(SubtitleChoice.action(getString(R.string.subtitle_show_all), null, 0,
                    () -> showSubtitleMenu(true)));
        }

        choices.add(SubtitleChoice.action(getString(R.string.subtitle_source_file),
                getString(R.string.subtitle_menu_file_detail), R.drawable.ic_folder_open_24dp,
                this::openSubtitleFilePicker));
        if (!isTvBox && mPrefs.mediaUri != null && !isWebLink(mPrefs.mediaUri)) {
            choices.add(SubtitleChoice.action(getString(R.string.subtitle_grant_folder),
                    getString(R.string.subtitle_grant_folder_summary), R.drawable.ic_folder_open_24dp,
                    this::requestDirectoryAccess));
        }
        choices.add(SubtitleChoice.action(getString(R.string.online_search_subtitles),
                getString(R.string.subtitle_menu_search_detail), R.drawable.ic_search_24dp,
                this::searchOnlineSubtitles));
        choices.add(SubtitleChoice.action(getString(R.string.osd_subtitle_title),
                getString(R.string.subtitle_menu_settings_detail), R.drawable.ic_tune_24dp,
                () -> osdSettingsController.showSubtitleSettings()));

        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(R.string.subtitle_menu_title), choices,
                index -> choices.get(index).run()));
    }

    // fetched only now: YouTube refuses captions after a few dozen in a row
    private void addWebCaption(final com.brouken.player.ytdlp.WebVideo web,
                               final com.brouken.player.ytdlp.WebVideo.Caption caption) {
        final Uri page = mPrefs.mediaUri;
        new Thread(Background.safely(() -> {
            final MediaItem.SubtitleConfiguration subtitle = web.fetch(this, caption);
            runOnUiThread(() -> {
                if (!alive || !page.equals(mPrefs.mediaUri) || webVideoFor(page) != web) {
                    return;
                }
                if (subtitle == null) {
                    Utils.showText(playerView, getString(R.string.web_subtitle_failed), 4000);
                    return;
                }
                pendingSubtitleLabel = subtitle.label;
                if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                    ((com.brouken.player.mpv.MpvPlayer) player).addSubtitle(subtitle.uri,
                            subtitle.label, subtitle.language);
                } else {
                    reloadWithSubtitles();
                }
            });
        }), "web-caption").start();
    }

    private static final class SubtitleChoice implements com.brouken.player.online.ListPicker.Row {
        private boolean current;

        @Override
        public boolean current() {
            return current;
        }

        private final String title;
        private final String detail;
        private final Runnable action;
        private int icon;

        @Override
        public int icon() {
            return icon;
        }

        private SubtitleChoice(String title, String detail, Runnable action) {
            this.title = title;
            this.detail = detail;
            this.action = action;
        }

        static SubtitleChoice action(String title, String detail, int icon, Runnable action) {
            final SubtitleChoice choice = new SubtitleChoice(title, detail, action);
            choice.icon = icon;
            return choice;
        }

        static SubtitleChoice off(final PlayerActivity activity, final boolean current) {
            return marked(current, new SubtitleChoice(activity.getString(R.string.subtitle_menu_off),
                    current ? activity.getString(R.string.subtitle_menu_current) : null,
                    () -> activity.selectTextTrack(null, 0)));
        }

        static SubtitleChoice track(final PlayerActivity activity, final Tracks.Group group,
                                    final int index, final Format format, final boolean selected) {
            return marked(selected, new SubtitleChoice(
                    TrackNames.title(activity, format, index, C.TRACK_TYPE_TEXT),
                    TrackNames.detail(activity, format, selected),
                    () -> activity.selectTextTrack(group, index)));
        }

        private static SubtitleChoice marked(final boolean current, final SubtitleChoice choice) {
            choice.current = current;
            return choice;
        }

        @NonNull
        @Override
        public String title() {
            return title;
        }

        @Nullable
        @Override
        public String detail() {
            return detail;
        }

        void run() {
            action.run();
        }
    }


    public void showVideoMenu() {
        showVideoMenu(R.string.video_menu_title);
    }

    private void showVideoMenu(final int title) {
        hideOverlayCardForNow();
        final List<VideoChoice> choices = videoChoices();
        if (choices.size() < 2) {
            Utils.showText(playerView, getString(R.string.video_menu_none));
            return;
        }

        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(title), choices, index -> choices.get(index).run()));
    }

    List<VideoChoice> videoChoices() {
        final List<com.brouken.player.mpv.MpvPlayer.HlsQuality> hls = mpvHlsQualities();
        if (hls.size() > 1) {
            final List<VideoChoice> choices = new ArrayList<>();
            final long requested = mpvHlsQualityUri != null && mpvHlsQualityUri.equals(mPrefs.mediaUri)
                    ? mpvHlsBitrate : 0;
            final long selected = hls.stream().anyMatch(quality -> quality.bitrate == requested) ? requested : 0;
            choices.add(hlsVideoChoice(getString(R.string.video_menu_auto), 0, selected));
            for (com.brouken.player.mpv.MpvPlayer.HlsQuality quality : hls) {
                choices.add(hlsVideoChoice(quality.height + "p", quality.bitrate, selected));
            }
            return choices;
        }
        final List<VideoChoice> choices = new ArrayList<>();
        final Tracks tracks = player == null ? Tracks.EMPTY : player.getCurrentTracks();

        TrackSelectionOverride manual = null;
        if (player != null) {
            for (Tracks.Group group : tracks.getGroups()) {
                if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
                final TrackSelectionOverride candidate = player.getTrackSelectionParameters()
                        .overrides.get(group.getMediaTrackGroup());
                if (candidate != null && !candidate.trackIndices.isEmpty()) {
                    manual = candidate;
                    break;
                }
            }
        }
        choices.add(VideoChoice.auto(this, manual == null));
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                if (!group.isTrackSupported(i, true)) continue;
                final boolean current = manual != null && group.getMediaTrackGroup().equals(manual.mediaTrackGroup)
                        && manual.trackIndices.get(0) == i;
                choices.add(VideoChoice.track(this, group, i,
                        group.getTrackFormat(i), current));
            }
        }

        return choices;
    }

    private List<com.brouken.player.mpv.MpvPlayer.HlsQuality> mpvHlsQualities() {
        return player instanceof com.brouken.player.mpv.MpvPlayer
                ? ((com.brouken.player.mpv.MpvPlayer) player).hlsQualities() : java.util.Collections.emptyList();
    }

    private VideoChoice hlsVideoChoice(String title, long bitrate, long selected) {
        final boolean current = bitrate == selected;
        return VideoChoice.marked(current, new VideoChoice(title,
                current ? getString(R.string.subtitle_menu_current) : null, () -> {
                    if (current || player == null) return;
                    mpvHlsQualityUri = mPrefs.mediaUri;
                    mpvHlsBitrate = bitrate;
                    reloadForQuality();
                }));
    }

    public int videoTrackCount() {
        if (player == null) {
            return 0;
        }
        int count = 0;
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO) {
                for (int i = 0; i < group.length; i++) {
                    if (group.isTrackSupported(i, true)) count++;
                }
            }
        }
        return Math.max(count, mpvHlsQualities().size());
    }

    static final class VideoChoice implements com.brouken.player.online.ListPicker.Row {

        private final String title;
        private final String detail;
        private final Runnable action;
        private boolean current;

        @Override
        public boolean current() {
            return current;
        }

        private VideoChoice(String title, String detail, Runnable action) {
            this.title = title;
            this.detail = detail;
            this.action = action;
        }

        static VideoChoice auto(final PlayerActivity activity, final boolean current) {
            return marked(current, new VideoChoice(activity.getString(R.string.video_menu_auto),
                    current ? activity.getString(R.string.subtitle_menu_current) : null,
                    () -> {
                        if (activity.player == null) {
                            return;
                        }
                        activity.player.setTrackSelectionParameters(
                                activity.player.getTrackSelectionParameters().buildUpon()
                                        .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                                        .build());
                    }));
        }

        private static VideoChoice marked(final boolean current, final VideoChoice choice) {
            choice.current = current;
            return choice;
        }

        static VideoChoice track(final PlayerActivity activity, final Tracks.Group group,
                                 final int index, final Format format, final boolean selected) {
            // a bitrate ladder rung has no name, only a height
            final String name = format.height > 0
                    ? format.height + "p"
                    : TrackNames.title(activity, format, index, C.TRACK_TYPE_VIDEO);
            return marked(selected, new VideoChoice(name, TrackNames.detail(activity, format, selected),
                    () -> {
                        if (activity.player == null) {
                            return;
                        }
                        final List<Integer> selection = new ArrayList<>();
                        selection.add(index);
                        activity.player.setTrackSelectionParameters(
                                activity.player.getTrackSelectionParameters().buildUpon()
                                        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                                        .setOverrideForType(new TrackSelectionOverride(
                                                group.getMediaTrackGroup(), selection))
                                        .build());
                    }));
        }

        @NonNull
        @Override
        public String title() {
            return title;
        }

        @Nullable
        @Override
        public String detail() {
            return detail;
        }

        void run() {
            action.run();
        }
    }

    public void showAudioMenu() {
        hideOverlayCardForNow();
        final com.brouken.player.ytdlp.WebVideo web = webVideoFor(mPrefs.mediaUri);
        if (web != null && web.audios.size() > 1) {
            showWebAudioMenu(web);
            return;
        }
        final List<AudioChoice> choices = new ArrayList<>();
        final Tracks tracks = player == null ? Tracks.EMPTY : player.getCurrentTracks();

        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_AUDIO) {
                continue;
            }
            for (int i = 0; i < group.length; i++) {
                choices.add(new AudioChoice(this, group, i,
                        group.getTrackFormat(i), group.isTrackSelected(i)));
            }
        }

        // the delay as a row that opens its control: a list picker has no arrows
        final List<Runnable> actions = new ArrayList<>();
        for (final AudioChoice choice : choices) {
            actions.add(choice::select);
        }
        final List<com.brouken.player.online.ListPicker.Row> rows = new ArrayList<>(choices);
        if (!rows.isEmpty()) {
            rows.add(new AudioAction(getString(R.string.osd_audio_delay_title),
                    getString(R.string.audio_menu_delay_detail)));
            actions.add(() -> osdSettingsController.showAudioSettings());
        }

        if (choices.isEmpty()) {
            Utils.showText(playerView, getString(R.string.audio_menu_none));
            return;
        }

        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(R.string.audio_menu_title),
                rows, index -> actions.get(index).run()));
    }

    // a website's languages, each a separate stream: picking one reloads there, as quality does
    private void showWebAudioMenu(final com.brouken.player.ytdlp.WebVideo web) {
        final List<com.brouken.player.online.ListPicker.Row> rows = new ArrayList<>();
        for (int i = 0; i < web.audios.size(); i++) {
            final String title = web.audios.get(i).label;
            final boolean current = i == web.audioPicked;
            rows.add(new com.brouken.player.online.ListPicker.Row() {
                @NonNull
                @Override
                public String title() {
                    return title;
                }

                @Nullable
                @Override
                public String detail() {
                    return null;
                }

                @Override
                public boolean current() {
                    return current;
                }
            });
        }
        rows.add(new AudioAction(getString(R.string.osd_audio_delay_title),
                getString(R.string.audio_menu_delay_detail)));
        cardReturnsWhenClosed(com.brouken.player.online.ListPicker.show(
                this, getString(R.string.audio_menu_title), rows, index -> {
                    if (index >= web.audios.size()) {
                        osdSettingsController.showAudioSettings();
                        return;
                    }
                    if (index == web.audioPicked || player == null) {
                        return;
                    }
                    web.pickAudio(index);
                    // keep the subtitle choice; the audio is the new one
                    captureTrackSelection();
                    carryAudioIndex = -1;
                    carryAudioLanguage = null;
                    mPrefs.updatePosition(player.getCurrentPosition(),
                            player.getDuration() == C.TIME_UNSET ? 0L : player.getDuration());
                    restorePlayState = player.getPlayWhenReady();
                    initializePlayer();
                }));
    }

    private static final class AudioAction implements com.brouken.player.online.ListPicker.Row {

        private final String title;
        private final String detail;

        AudioAction(String title, String detail) {
            this.title = title;
            this.detail = detail;
        }

        @NonNull
        @Override
        public String title() {
            return title;
        }

        @Nullable
        @Override
        public String detail() {
            return detail;
        }

        @Override
        public boolean current() {
            return false;
        }

        @Override
        public int icon() {
            return R.drawable.ic_more_time_24dp;
        }
    }

    int audioTrackCount() {
        if (player == null) {
            return 0;
        }
        int count = 0;
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() == C.TRACK_TYPE_AUDIO) {
                count += group.length;
            }
        }
        return count;
    }

    private static final class AudioChoice implements com.brouken.player.online.ListPicker.Row {

        private final PlayerActivity activity;
        private final Tracks.Group group;
        private final int index;
        private final Format format;
        private final boolean selected;

        AudioChoice(PlayerActivity activity, Tracks.Group group, int index,
                    Format format, boolean selected) {
            this.activity = activity;
            this.group = group;
            this.index = index;
            this.format = format;
            this.selected = selected;
        }

        @NonNull
        @Override
        public String title() {
            return TrackNames.title(activity, format, index, C.TRACK_TYPE_AUDIO);
        }

        @Nullable
        @Override
        public String detail() {
            return TrackNames.detail(activity, format, selected);
        }

        @Override
        public boolean current() {
            return selected;
        }

        void select() {
            if (activity.player == null) {
                return;
            }
            activity.automaticOriginalAudio = null;
            activity.rememberTrackPick(C.TRACK_TYPE_AUDIO, group, index);
            final List<Integer> selection = new ArrayList<>();
            selection.add(index);
            activity.player.setTrackSelectionParameters(
                    activity.player.getTrackSelectionParameters().buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(new TrackSelectionOverride(
                                    group.getMediaTrackGroup(), selection))
                            .build());
        }
    }

    private void logEngineState(final String when) {
        if (!BuildConfig.DEBUG || player == null) {
            return;
        }
        int audio = 0;
        int text = 0;
        int video = 0;
        String textShown = "off";
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            switch (group.getType()) {
                case C.TRACK_TYPE_AUDIO: audio += group.length; break;
                case C.TRACK_TYPE_TEXT:
                    text += group.length;
                    for (int i = 0; i < group.length; i++) {
                        if (group.isTrackSelected(i)) {
                            textShown = String.valueOf(group.getTrackFormat(i).language);
                        }
                    }
                    break;
                case C.TRACK_TYPE_VIDEO: video += group.length; break;
                default: break;
            }
        }
        Utils.log("PARITY " + when
                + " engine=" + (player instanceof com.brouken.player.mpv.MpvPlayer ? "mpv" : "media3")
                + " state=" + player.getPlaybackState()
                + " items=" + player.getMediaItemCount()
                + " seekable=" + player.isCurrentMediaItemSeekable()
                + " live=" + player.isCurrentMediaItemLive()
                + " duration=" + player.getDuration()
                + " position=" + player.getCurrentPosition()
                + " buffered=" + player.getBufferedPosition()
                + " speed=" + player.getPlaybackParameters().speed
                + " volume=" + player.getVolume()
                + " videoSize=" + player.getVideoSize().width + "x" + player.getVideoSize().height
                + " tracks(v/a/t)=" + video + "/" + audio + "/" + text + " subtitle=" + textShown
                + " cmdSeek=" + player.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                + " cmdSpeed=" + player.isCommandAvailable(Player.COMMAND_SET_SPEED_AND_PITCH)
                + " cmdTracks=" + player.isCommandAvailable(Player.COMMAND_GET_TRACKS));
    }
    void selectTextTrack(@Nullable final Tracks.Group group, final int index) {
        if (player == null) {
            return;
        }
        // report a failure of the new choice too
        subtitleFailureReported = false;
        final TrackSelectionParameters.Builder builder =
                player.getTrackSelectionParameters().buildUpon();

        if (group == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT);
        } else {
            final List<Integer> selection = new ArrayList<>();
            selection.add(index);
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(new TrackSelectionOverride(
                            group.getMediaTrackGroup(), selection));
        }
        rememberTrackPick(C.TRACK_TYPE_TEXT, group, index);
        player.setTrackSelectionParameters(builder.build());
    }

    // the control view greys it out without a text track, though a file or a site's captions
    // can still be added; posted, since with mpv its listener runs after this one
    private void keepSubtitleButtonEnabled() {
        if (subtitleButton == null) {
            return;
        }
        subtitleButton.post(() -> {
            if (!subtitleButton.isEnabled()) {
                subtitleButton.setEnabled(true);
                subtitleButton.setAlpha(1f);
            }
        });
    }
    void updateButtonPlayPause() {
        if (buttonPlayPause != null) {
            final boolean playing = player != null && player.isPlaying();
            buttonPlayPause.setImageResource(playing
                    ? R.drawable.ic_pause_24dp
                    : R.drawable.ic_play_arrow_24dp);
            buttonPlayPause.setContentDescription(getString(playing
                    ? R.string.exo_controls_pause_description
                    : R.string.exo_controls_play_description));
        }
    }


    // mPrefs.subtitleUris minus files that have gone, in engine order
    // a SAMI file with several languages stands for one file per language
    private List<Uri> sideloadedSubtitleUris() {
        final List<Uri> uris = new ArrayList<>();
        for (final Uri uri : mPrefs.subtitleUris) {
            if (!Utils.fileExists(this, uri) || samiPending(uri)) {
                continue;
            }
            final List<SamiSplit.Part> parts = SamiSplit.parts(uri);
            if (parts.isEmpty()) {
                uris.add(uri);
            }
            for (final SamiSplit.Part part : parts) {
                uris.add(part.uri);
            }
        }
        return uris;
    }

    private List<MediaItem.SubtitleConfiguration> subtitleConfigurations() {
        final List<MediaItem.SubtitleConfiguration> subtitles = new ArrayList<>();
        for (final Uri uri : mPrefs.subtitleUris) {
            if (!Utils.fileExists(this, uri)) {
                continue;
            }
            addSamiTracks(subtitles, SubtitleUtils.buildSubtitle(this, uri,
                    subtitleLabelFor(uri), uri.equals(mPrefs.subtitleUri)));
        }
        return subtitles;
    }

    private void addSamiTracks(final List<MediaItem.SubtitleConfiguration> subtitles,
                               final MediaItem.SubtitleConfiguration subtitle) {
        if (samiPending(subtitle.uri)) {
            return;
        }
        final List<SamiSplit.Part> parts = SamiSplit.parts(subtitle.uri);
        if (parts.isEmpty()) {
            subtitles.add(subtitle);
            return;
        }
        final SamiSplit.Part wanted = SamiSplit.preferred(parts, Languages.subtitleOrSearch(this));
        for (final SamiSplit.Part part : parts) {
            subtitles.add(SubtitleUtils.buildSubtitle(this, part.uri, part.name, part.language,
                    (subtitle.selectionFlags & C.SELECTION_FLAG_DEFAULT) != 0 && part == wanted));
        }
    }

    private List<Uri> preparingSami;
    private Uri preparingSamiMedia;
    private Uri readySamiMedia;

    private boolean samiPending(final Uri uri) {
        return preparingSami != null && preparingSami.contains(uri);
    }

    private void prepareSamiForPlayback() {
        final List<Uri> sources = new ArrayList<>(mPrefs.subtitleUris);
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            if (!sources.contains(subtitle.uri)) {
                sources.add(subtitle.uri);
            }
        }
        sources.removeIf(uri -> !SamiSplit.isLocalSami(this, uri) || !SamiSplit.needsPreparation(uri));
        readySamiMedia = null;
        if (sources.isEmpty()) {
            preparingSami = null;
            return;
        }
        final Uri media = mPrefs.mediaUri;
        if (sources.equals(preparingSami) && media.equals(preparingSamiMedia)) {
            return;
        }
        preparingSami = sources;
        preparingSamiMedia = media;
        final Context context = getApplicationContext();
        SamiSplit.WORKER.execute(() -> {
            for (final Uri source : sources) {
                SamiSplit.prepare(context, source);
            }
            runOnUiThread(() -> {
                if (preparingSami == sources) {
                    preparingSami = null;
                    if (media.equals(mPrefs.mediaUri)) {
                        readySamiMedia = media;
                        addPreparedSami();
                    }
                }
            });
        });
    }

    private void addPreparedSami() {
        if (!alive || readySamiMedia == null || !readySamiMedia.equals(mPrefs.mediaUri)
                || player == null || player.getPlaybackState() != Player.STATE_READY) {
            return;
        }
        final MediaItem item = player.getCurrentMediaItem();
        if (item == null || item.localConfiguration == null) {
            return;
        }
        readySamiMedia = null;
        final List<MediaItem.SubtitleConfiguration> subtitles = subtitlesForItem(webVideoFor(mPrefs.mediaUri));
        if (subtitles.equals(item.localConfiguration.subtitleConfigurations)) {
            return;
        }
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            player.setMediaItem(item.buildUpon().setSubtitleConfigurations(subtitles).build(),
                    player.getCurrentPosition());
        } else {
            reloadWithSubtitles(false);
        }
    }

    // Media3 cannot draw a picture subtitle file, so it is left out and the reason shown
    private List<MediaItem.SubtitleConfiguration> withoutPictures(
            final List<MediaItem.SubtitleConfiguration> subtitles) {
        final List<MediaItem.SubtitleConfiguration> kept = new ArrayList<>();
        boolean dropped = false;
        for (final MediaItem.SubtitleConfiguration subtitle : subtitles) {
            if (PictureSubtitles.isPicture(this, subtitle.uri)) {
                dropped = true;
            } else {
                kept.add(subtitle);
            }
        }
        if (dropped && playerView != null) {
            Utils.showText(playerView, getString(com.brouken.player.mpv.MpvPlayer.isSupported()
                    ? R.string.subfiles_picture_needs_mpv : R.string.subfiles_picture_no_mpv), 4000);
        }
        return kept;
    }

    // a website's own captions first, then any added by hand, which are counted from the end
    private List<MediaItem.SubtitleConfiguration> subtitlesForItem(
            @Nullable final com.brouken.player.ytdlp.WebVideo web) {
        final List<MediaItem.SubtitleConfiguration> attached = allSubtitleConfigurations();
        final List<MediaItem.SubtitleConfiguration> all = new ArrayList<>();
        if (web != null) all.addAll(web.subtitles);
        all.addAll(attached);
        for (int index = 0; index < all.size(); index++) {
            final MediaItem.SubtitleConfiguration subtitle = all.get(index);
            all.set(index, subtitle.buildUpon()
                    .setRoleFlags(subtitle.roleFlags | C.ROLE_FLAG_SUPPLEMENTARY).build());
        }
        return all;
    }

    // attached ones go last because selectPendingSubtitle counts them from the end
    private List<MediaItem.SubtitleConfiguration> allSubtitleConfigurations() {
        final List<MediaItem.SubtitleConfiguration> attachedHere = subtitleConfigurations();
        final java.util.Set<Uri> here = new java.util.HashSet<>(mPrefs.subtitleUris);
        final List<MediaItem.SubtitleConfiguration> all = new ArrayList<>();
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            if (!here.contains(subtitle.uri)) {
                addSamiTracks(all, subtitle);
            }
        }
        all.addAll(attachedHere);
        return all;
    }

    private void attachSubtitle(final Uri uri) {
        attachSubtitle(uri, null);
    }

    void attachFoundSubtitle(final Uri uri) {
        attachSubtitle(uri, null);
    }

    private void attachSubtitle(final Uri uri, @Nullable final String label) {
        if (SamiSplit.isLocalSami(this, uri)) {
            attachSami(uri, label, false);
            return;
        }
        attachPreparedSubtitle(uri, label);
    }

    private void attachSami(final Uri uri, @Nullable final String label, final boolean fromPicker) {
        final Uri media = mPrefs.mediaUri;
        SamiSplit.WORKER.execute(() -> {
            final Uri source = fromPicker ? keepPickedSubtitle(uri) : uri;
            SamiSplit.prepare(getApplicationContext(), source);
            runOnUiThread(() -> {
                if (!isDestroyed() && !isFinishing()
                        && java.util.Objects.equals(media, mPrefs.mediaUri)) {
                    if (alive) {
                        attachPreparedSubtitle(source, label);
                    } else {
                        handleSubtitles(source);
                    }
                }
            });
        });
    }

    @Nullable
    private SamiSplit.Part preferredSamiPart(@Nullable final Uri source) {
        return source == null ? null : SamiSplit.preferred(SamiSplit.parts(source),
                Languages.subtitleOrSearch(this));
    }

    private void attachPreparedSubtitle(final Uri uri, @Nullable final String label) {
        // a remote comes back to play/pause, not to the button the reload took away
        if (playerView != null && !playerView.isInTouchMode()) {
            focusPlay = true;
            playerView.postDelayed(this::focusPlayButtonOnce, 400);
        }
        final String named = label == null ? null : label.trim();
        if (uri != null && named != null && !named.isEmpty()) {
            mPrefs.putSubtitleLabel(uri, named);
        }
        final Uri attached = handleSubtitles(uri);
        if (attached == null) {
            // still downloading; SubtitleFetcher attaches it when it arrives
            return;
        }
        // the UTF-8 copy has its own address, so the label is filed under it too
        if (named != null && !named.isEmpty()) {
            mPrefs.putSubtitleLabel(attached, named);
        }
        pendingSubtitleLabel = subtitleLabelFor(attached);
        rememberAttachedSubtitle(attached, pendingSubtitleLabel);

        final SamiSplit.Part preferred = preferredSamiPart(attached);
        if (preferred != null) {
            pendingSubtitleLabel = preferred.name;
        }
        if (player instanceof com.brouken.player.mpv.MpvPlayer) {
            final com.brouken.player.mpv.MpvPlayer mpv = (com.brouken.player.mpv.MpvPlayer) player;
            if (preferred == null) {
                mpv.addSubtitle(attached, pendingSubtitleLabel, SubtitleUtils.getSubtitleLanguage(attached));
            } else {
                for (final SamiSplit.Part part : SamiSplit.parts(attached)) {
                    mpv.addSubtitle(part.uri, part.name, part.language, part == preferred);
                }
            }
            return;
        }

        // Media3 can't read it loose: Auto reopens the film on mpv, at the same spot
        if (PictureSubtitles.isPicture(this, attached)) {
            Utils.showText(playerView, getString(R.string.subfiles_picture_switching), 2500);
            captureTrackSelection();
            releasePlayer();
            initializePlayer();
            return;
        }
        reloadWithSubtitles();
    }

    // Media3 reads a subtitle only as part of the item, so the item is set again where it was
    private void reloadWithSubtitles() {
        reloadWithSubtitles(true);
    }

    private void reloadWithSubtitles(final boolean selectNewSubtitle) {
        final ExoPlayer exo = exo();
        final MediaItem current = player == null ? null : player.getCurrentMediaItem();
        if (exo == null || current == null) {
            // no player to patch; the rebuild picks the list up
            releasePlayer();
            initializePlayer();
            return;
        }

        final long position = exo.getCurrentPosition();
        final boolean wasPlaying = exo.getPlayWhenReady();

        // saved first: if re-reading the source fails, the restart begins here
        mPrefs.updatePosition(position,
                exo.getDuration() == C.TIME_UNSET ? 0L : exo.getDuration());

        if (selectNewSubtitle) {
            exo.setTrackSelectionParameters(exo.getTrackSelectionParameters()
                    .buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .build());
            if (trackSelector != null) {
                trackSelector.setParameters(trackSelector.buildUponParameters()
                        .setDisabledTextTrackSelectionFlags(0));
            }
        }

        final List<MediaItem.SubtitleConfiguration> subtitles =
                withoutPictures(subtitlesForItem(webVideoFor(mPrefs.mediaUri)));
        rememberSubtitleAddresses(subtitles);
        if (sideloadedCues != null) {
            sideloadedCues.use(subtitles);
        }
        exo.setMediaItem(current.buildUpon()
                .setSubtitleConfigurations(subtitles)
                .build(), position);
        exo.setPlayWhenReady(wasPlaying);
        exo.prepare();
    }

    // the remembered subtitle, for when mpv adds it after the film is ready
    @Nullable
    private String subtitleIdWhenAdded;

    private void selectSubtitleWhenAdded() {
        if (subtitleIdWhenAdded == null) {
            return;
        }
        if (getTrackGroupFromFormatId(C.TRACK_TYPE_TEXT, subtitleIdWhenAdded) != null) {
            final String id = subtitleIdWhenAdded;
            subtitleIdWhenAdded = null;
            setSelectedTracks(id, null);
        } else if (!(player instanceof com.brouken.player.mpv.MpvPlayer)
                || !((com.brouken.player.mpv.MpvPlayer) player).isAddingSubtitles()) {
            subtitleIdWhenAdded = null;
        }
    }

    private void selectPendingSubtitle(final Tracks tracks) {
        if (pendingSubtitleLabel == null || player == null) {
            return;
        }

        final List<Tracks.Group> text = new ArrayList<>();
        for (final Tracks.Group group : tracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_TEXT) {
                text.add(group);
            }
        }
        if (text.isEmpty()) {
            // mid-rebuild; chosen when the new tracks arrive
            return;
        }

        final SamiSplit.Part preferred = preferredSamiPart(mPrefs.subtitleUri);
        final String wantedId = SubtitleUtils.subtitleTrackId(
                preferred != null ? preferred.uri : mPrefs.subtitleUri);
        if (wantedId != null) {
            for (final Tracks.Group group : text) {
                for (int i = 0; i < group.length; i++) {
                    if (group.isTrackSupported(i)
                            && SubtitleUtils.matchesSubtitleTrackId(group.getTrackFormat(i).id, wantedId)) {
                        chooseTextTrack(group, i);
                        return;
                    }
                }
            }
        }

        // the last match is newest; fewer matches than attached means a stale report
        int expected = 0;
        for (final MediaItem.SubtitleConfiguration subtitle : allSubtitleConfigurations()) {
            if (subtitle.label != null && subtitle.label.equalsIgnoreCase(pendingSubtitleLabel)) {
                expected++;
            }
        }
        Tracks.Group newest = null;
        int newestIndex = 0;
        int matches = 0;
        for (final Tracks.Group group : text) {
            for (int i = 0; i < group.length; i++) {
                final Format format = group.getTrackFormat(i);
                if (format.label != null
                        && format.label.equalsIgnoreCase(pendingSubtitleLabel)) {
                    newest = group;
                    newestIndex = i;
                    matches++;
                }
            }
        }
        if (newest != null) {
            if (matches >= expected) {
                chooseTextTrack(newest, newestIndex);
            }
            return;
        }

        // no label matched: Media3 appends sideloaded subtitles last, in order
        final List<Uri> attached = sideloadedSubtitleUris();
        final int index = attached.indexOf(mPrefs.subtitleUri);
        if (index < 0 || text.size() < attached.size()) {
            return;
        }

        // if any attached label is present, labels are kept and this report is stale
        for (final Tracks.Group group : text) {
            for (int i = 0; i < group.length; i++) {
                final String label = group.getTrackFormat(i).label;
                if (label == null) {
                    continue;
                }
                for (final Uri uri : attached) {
                    if (label.equalsIgnoreCase(subtitleLabelFor(uri))) {
                        return;
                    }
                }
            }
        }
        chooseTextTrack(text.get(text.size() - attached.size() + index), 0);
    }

    private void chooseTextTrack(final Tracks.Group group, final int index) {
        rememberTrackPick(C.TRACK_TYPE_TEXT, group, index);
        final List<Integer> tracksToSelect = new ArrayList<>();
        tracksToSelect.add(index);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters()
                .buildUpon()
                .setOverrideForType(new TrackSelectionOverride(
                        group.getMediaTrackGroup(), tracksToSelect))
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build());
        pendingSubtitleLabel = null;
    }
    private void resolveTitleFromServer(final Uri uri) {
        if (onlineController == null || uri == null) {
            return;
        }
        final String scheme = uri.getScheme();
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return;
        }
        onlineController.resolveNameAsync(name -> {
            // ignore an answer that arrived after the file changed
            if (name == null || name.isEmpty() || !uri.equals(mPrefs.mediaUri)) {
                return;
            }
            titleView.setText(name);
            // a server that says nothing returns the identifier, which is no name
            if (History.isFileName(name)) {
                renameRecentFile(uri, name);
            }

            ensureSkipSegments();
            updateOverlayCard(player != null && player.isPlaying());
            autoIdentify(uri);
        });
    }

    // sound with no picture (e.g. Dolby Vision 5 without a DV decoder) raises no error
    private static final long NO_PICTURE_AFTER_MS = 5_000;
    private static final long NO_PICTURE_CHECK_MS = 1_000;
    private static final long TV_VIDEO_STALL_MS = 10_000;
    private long noPicturePlayedMs;
    private long noPictureLastPositionMs = -1;
    private boolean noPictureWatching;
    private int lastRenderedVideoBuffers = -1;
    // for this film, across engines
    private int noPictureHits;

    private void watchForNoPicture() {
        if ((pictureSeen && !watchTvVideoOutput()) || noPictureWatching || player == null || !haveMedia
                || coordinatorLayout == null) {
            return;
        }
        noPictureWatching = true;
        noPictureLastPositionMs = -1;
        lastRenderedVideoBuffers = -1;
        coordinatorLayout.postDelayed(noPictureCheck, NO_PICTURE_CHECK_MS);
    }

    private boolean watchTvVideoOutput() {
        if (!isTvBox || exo() == null || mPrefs.tunneling) return false;
        final Format format = videoFormat();
        return format != null && (format.frameRate <= 0 || format.frameRate >= 10);
    }

    private void stopNoPictureWatch() {
        if (coordinatorLayout != null) {
            coordinatorLayout.removeCallbacks(noPictureCheck);
        }
        noPictureWatching = false;
        noPicturePlayedMs = 0;
        noPictureLastPositionMs = -1;
    }

    // music and other files with no picture: the file's cover, or a music sign, and the controls stay
    private boolean audioOnlyShown;

    private void showAudioOnlyLook(final Tracks tracks) {
        boolean video = false;
        boolean audio = false;
        for (final Tracks.Group group : tracks.getGroups()) {
            video |= group.getType() == C.TRACK_TYPE_VIDEO;
            audio |= group.getType() == C.TRACK_TYPE_AUDIO;
        }
        final boolean audioOnly = audio && !video;
        if (audioOnly == audioOnlyShown) {
            return;
        }
        audioOnlyShown = audioOnly;
        if (audioOnly) {
            final android.graphics.drawable.Drawable note = androidx.core.content.ContextCompat
                    .getDrawable(this, R.drawable.ic_audio_track_24dp);
            if (note != null) {
                note.mutate().setTint(0x66FFFFFF);
                // a fixed margin: the fraction form needs Android 8
                final int margin = Math.round(120 * getResources().getDisplayMetrics().density);
                playerView.setDefaultArtwork(new android.graphics.drawable.InsetDrawable(note, margin));
            }
            playerView.setArtworkDisplayMode(androidx.media3.ui.PlayerView.ARTWORK_DISPLAY_MODE_FIT);
            playerView.setControllerShowTimeoutMs(-1);
            playerView.showController();
        } else {
            playerView.setDefaultArtwork(null);
            playerView.setControllerShowTimeoutMs(PlayerActivity.CONTROLLER_TIMEOUT);
        }
    }

    private boolean hasVideoTrack() {
        if (player == null || !player.isCommandAvailable(Player.COMMAND_GET_TRACKS)) {
            return false;
        }
        // video turned off on purpose is not a missing picture
        if (player.getTrackSelectionParameters().disabledTrackTypes.contains(C.TRACK_TYPE_VIDEO)) {
            return false;
        }
        for (final Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO) {
                return true;
            }
        }
        return false;
    }

    private final Runnable noPictureCheck = new Runnable() {
        @Override
        public void run() {
            final boolean watchOutput = pictureSeen && watchTvVideoOutput();
            if (!noPictureWatching || (pictureSeen && !watchOutput) || player == null || !haveMedia) {
                stopNoPictureWatch();
                return;
            }
            final boolean hasVideo = hasVideoTrack();
            if (!hasVideo && readyOnce && !player.getCurrentTracks().getGroups().isEmpty()) {
                stopNoPictureWatch();
                return;
            }
            // in the background there is nothing to draw on
            if (player.isPlaying() && !keptPlayingInBackground && hasVideo) {
                if (watchOutput) {
                    final androidx.media3.exoplayer.DecoderCounters counters = exo().getVideoDecoderCounters();
                    if (counters == null) {
                        noPictureLastPositionMs = -1;
                        coordinatorLayout.postDelayed(this, NO_PICTURE_CHECK_MS);
                        return;
                    }
                    counters.ensureUpdated();
                    if (lastRenderedVideoBuffers != counters.renderedOutputBufferCount) {
                        lastRenderedVideoBuffers = counters.renderedOutputBufferCount;
                        noPicturePlayedMs = 0;
                        noPictureLastPositionMs = -1;
                    }
                }
                final long position = player.getCurrentPosition();
                if (noPictureLastPositionMs >= 0 && position > noPictureLastPositionMs) {
                    noPicturePlayedMs += Math.min(position - noPictureLastPositionMs,
                            2 * NO_PICTURE_CHECK_MS);
                }
                noPictureLastPositionMs = position;
            } else {
                noPictureLastPositionMs = -1;
                if (watchOutput) noPicturePlayedMs = 0;
            }
            if (noPicturePlayedMs >= (watchOutput ? TV_VIDEO_STALL_MS : NO_PICTURE_AFTER_MS)) {
                stopNoPictureWatch();
                if (watchOutput) {
                    // Retry once when the decoder stops producing video while audio continues.
                    if (!retriedMedia3Picture && retryStartup("TV video output stalled", true, 0,
                            null, true)) retriedMedia3Picture = true;
                } else {
                    onNoPicture();
                }
                return;
            }
            coordinatorLayout.postDelayed(this, NO_PICTURE_CHECK_MS);
        }
    };

    private void onNoPicture() {
        if (player == null || !haveMedia) {
            return;
        }
        if (retryBundledMpv(true)) return;
        if (player instanceof com.brouken.player.mpv.MpvPlayer && !retriedMpvPicture
                && retryStartup("no mpv video frame", true, 0)) {
            retriedMpvPicture = true;
            return;
        }
        if (exo() != null && !retriedMedia3Picture && retryStartup("no video frame", true, 0)) {
            retriedMedia3Picture = true;
            return;
        }
        noPictureHits++;
        final boolean onMpv = player instanceof com.brouken.player.mpv.MpvPlayer;
        Utils.log("No picture after " + NO_PICTURE_AFTER_MS + "ms of playback on "
                + (onMpv ? "mpv" : "media3") + " (time " + noPictureHits + ")");
        if (noPictureHits > 1 || !com.brouken.player.mpv.MpvPlayer.isSupported()) {
            Utils.showText(playerView, getString(R.string.engine_no_picture_either), 5000);
            return;
        }
        if ("auto".equals(mPrefs.playbackEngine)) {
            if (onMpv) {
                Utils.showText(playerView, getString(R.string.engine_no_picture_either), 5000);
                return;
            }
            mpvFallbackActive = true;
            rememberMpvOnFrame = true;
            Utils.showText(playerView, getString(R.string.engine_no_picture_switched), 3000);
            captureTrackSelection();
            releasePlayer();
            initializePlayer();
            return;
        }
        offerOtherEngine(R.string.engine_no_picture_title, R.string.engine_no_picture_message);
    }

    // Recent's poster is saved once the set time has played, or when picked by hand
    private static final long POSTER_CHECK_MS = 5_000;
    @Nullable
    private Uri posterWatchUri;
    private int posterWatchTmdbId;
    @Nullable
    private String posterWatchPath;
    private long posterWatchedMs;
    private long posterWatchNeededMs;
    private long posterLastPositionMs = -1;

    private void watchForPoster(@NonNull final com.brouken.player.online.Identity identity) {
        updateTitleLogo(identity);
        if (mPrefs.mediaUri == null || coordinatorLayout == null) {
            return;
        }
        if (mPrefs.mediaUri.equals(posterWatchUri) && posterWatchTmdbId == identity.tmdbId) {
            return;
        }
        stopPosterWatch();
        posterWatchUri = mPrefs.mediaUri;
        posterWatchTmdbId = identity.tmdbId;
        posterWatchPath = identity.posterPath;
        posterWatchedMs = 0;
        posterWatchNeededMs = Prefs.recentNameDelayMs(mPrefs.mSharedPreferences);
        // counted from here, so the first check already adds what played since
        posterLastPositionMs = player != null ? player.getCurrentPosition() : -1;
        coordinatorLayout.postDelayed(posterCheck, POSTER_CHECK_MS);
    }

    private final Runnable posterCheck = new Runnable() {
        @Override
        public void run() {
            if (posterWatchUri == null || !posterWatchUri.equals(mPrefs.mediaUri)
                    || onlineController == null) {
                stopPosterWatch();
                return;
            }
            // corrected since; the new film is watched once its card shows
            final com.brouken.player.online.Identity shown =
                    onlineController.rememberedForCard(posterWatchUri);
            if (shown == null || shown.tmdbId != posterWatchTmdbId) {
                stopPosterWatch();
                return;
            }
            // played time, not wall time; a pause keeps its spot so resuming counts at once
            if (player != null) {
                final long position = player.getCurrentPosition();
                if (player.isPlaying() && posterLastPositionMs >= 0 && position > posterLastPositionMs) {
                    final long played = position - posterLastPositionMs;
                    // a bigger jump is a seek, such as the resume: count one check of playing
                    posterWatchedMs += played > 2 * POSTER_CHECK_MS ? POSTER_CHECK_MS : played;
                }
                posterLastPositionMs = position;
            } else {
                posterLastPositionMs = -1;
            }
            if (posterWatchedMs >= posterWatchNeededMs) {
                History.setIdentified(mPrefs.mSharedPreferences, posterWatchUri, posterWatchPath, shown.heading());
                stopPosterWatch();
                return;
            }
            coordinatorLayout.postDelayed(this, POSTER_CHECK_MS);
        }
    };

    private void stopPosterWatch() {
        if (coordinatorLayout != null) {
            coordinatorLayout.removeCallbacks(posterCheck);
        }
        posterWatchUri = null;
        posterWatchPath = null;
    }

    private void renameRecentFile(final Uri uri, final String name) {
        final android.content.SharedPreferences preferences =
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        History.rename(preferences, uri, name, History.NAME_FILE);
    }

    // the history entry gets the server's file name; the title bar keeps the launcher's
    private void rememberFileName(final Uri uri) {
        final String scheme = uri == null ? null : uri.getScheme();
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return;
        }
        final android.content.SharedPreferences preferences =
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        if (History.nameKindFor(preferences, uri) >= History.NAME_FILE) {
            return;
        }
        new Thread(Background.safely(() -> {
            final String name = com.brouken.player.online.Http.serverFileName(uri.toString());
            if (History.isFileName(name)) {
                runOnUiThread(() -> renameRecentFile(uri, name));
            }
        })).start();
    }

    // mpv learns the length late, a live stream never: each second, then every five
    private static final int IDENTIFY_LENGTH_TRIES = 20;
    private static final int IDENTIFY_LENGTH_SLOW_TRIES = 24;
    private int identifyLengthTries;
    private final Runnable identifyOnceLengthKnown = () -> {
        if (mPrefs != null && mPrefs.mediaUri != null) {
            autoIdentify(mPrefs.mediaUri);
        }
    };

    // once, when TMDB could not be asked or its details did not load
    private static final long IDENTIFY_RETRY_MS = 30_000;
    private boolean identifyRetried;
    private boolean matchNotSure;
    private boolean matchPromptDismissed;
    @Nullable
    private com.brouken.player.online.MatchPrompt matchPrompt;

    private void showMatchPrompt() {
        if (matchPrompt == null) {
            matchPrompt = new com.brouken.player.online.MatchPrompt(this, coordinatorLayout,
                    this::identifyAgain, () -> matchPromptDismissed = true);
        }
        final int[] parent = new int[2];
        coordinatorLayout.getLocationInWindow(parent);
        int left = Utils.dpToPx(16);
        int top = Utils.dpToPx(72);
        if (titleBar != null && titleBar.getVisibility() == View.VISIBLE && titleBar.getHeight() > 0) {
            final int[] bar = new int[2];
            titleBar.getLocationInWindow(bar);
            top = bar[1] - parent[1] + titleBar.getHeight() + Utils.dpToPx(8);
            if (titleView != null) {
                final int[] title = new int[2];
                titleView.getLocationInWindow(title);
                left = title[0] - parent[0];
            }
        }
        matchPrompt.show(left, top);
    }

    private void hideMatchPrompt() {
        if (matchPrompt != null) {
            matchPrompt.hide();
        }
    }

    // waits for the length, which the match checks against TMDB's
    private void autoIdentify(final Uri uri) {
        // a website video has its own title and picture; a film database guess would be wrong
        if (onlineController == null || uri == null || player == null || webVideoFor(uri) != null) {
            return;
        }
        // a title known from before names the film in Recent too
        final com.brouken.player.online.Identity known = onlineController.rememberedForCard(uri);
        if (known != null) {
            watchForPoster(known);
        }
        if (!onlineController.identifiesAutomatically()) {
            return;
        }
        coordinatorLayout.removeCallbacks(identifyOnceLengthKnown);
        if (player.getDuration() == C.TIME_UNSET) {
            final int tries = identifyLengthTries++;
            if (tries < IDENTIFY_LENGTH_TRIES) {
                coordinatorLayout.postDelayed(identifyOnceLengthKnown, 1000);
            } else if (tries < IDENTIFY_LENGTH_TRIES + IDENTIFY_LENGTH_SLOW_TRIES) {
                coordinatorLayout.postDelayed(identifyOnceLengthKnown, 5000);
            } else {
                android.util.Log.i(Utils.TAG, "Automatic match: not tried, the length never became known");
            }
            return;
        }
        identifyLengthTries = 0;
        onlineController.identifyAutomatically(uri, identity -> {
            if (!uri.equals(mPrefs.mediaUri)) {
                return;
            }
            skipLoadedFor = null;
            ensureSkipSegments();
            if (identity == null) {
                // the old title went: no card rather than a wrong one
                hideOverlayCard();
                updateTitleLogo(null);
                updateMetaLine();
                return;
            }
            matchNotSure = false;
            hideMatchPrompt();
            watchForPoster(identity);
            updateOverlayCard(player != null && player.isPlaying());
            if (!subtitlesOffByDefault() && onlineController.autoSearchSubtitles()) {
                onlineController.searchSubtitles(this, false);
            }
        }, tryAgain -> {
            if (!uri.equals(mPrefs.mediaUri)) {
                return;
            }
            if (tryAgain && !identifyRetried) {
                identifyRetried = true;
                coordinatorLayout.postDelayed(identifyOnceLengthKnown, IDENTIFY_RETRY_MS);
                return;
            }
            matchNotSure = true;
            updateOverlayCard(player != null && player.isPlaying());
        });
    }

    // the folders above a file, outermost first; the media store knows them for its own
    @NonNull
    private java.util.List<String> foldersOf(@Nullable final Uri uri) {
        final java.util.List<String> folders = new java.util.ArrayList<>();
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            return folders;
        }
        final String column = Build.VERSION.SDK_INT >= 29
                ? android.provider.MediaStore.MediaColumns.RELATIVE_PATH
                : android.provider.MediaStore.MediaColumns.DATA;
        try (android.database.Cursor cursor = getContentResolver().query(uri, new String[]{column},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                final String path = cursor.getString(0);
                final String[] parts = path.split("/");
                // DATA ends in the file's own name
                final int end = Build.VERSION.SDK_INT >= 29 ? parts.length : parts.length - 1;
                for (int i = 0; i < end; i++) {
                    if (!parts[i].isEmpty()) {
                        folders.add(parts[i]);
                    }
                }
            }
        } catch (Exception ignored) {
            // a document or a provider without the column: the name alone
        }
        return folders;
    }

    public void setSpeed(final float speed) {
        mPrefs.speed = speed;
        mPrefs.updateSpeedForUri(speed);
        if (player != null) {
            player.setPlaybackSpeed(speed);
        }
        Utils.showText(playerView, getString(R.string.osd_player_speed_title)
                + ": " + (speed == 1f
                ? getString(R.string.osd_player_speed_normal)
                : String.format(java.util.Locale.getDefault(), "%.2f×", speed)
                        .replace(".00", "").replace("0×", "×")));
    }

    public void rebuildPlayer() {
        if (!haveMedia) {
            return;
        }
        mpvFallbackActive = false;
        rememberMpvOnFrame = false;
        strikeMpvOnFrame = false;
        captureTrackSelection();
        releasePlayer();
        initializePlayer();
    }

    // minutes, -1 for end of file, 0 to cancel; it pauses the film
    private SleepTimer sleepTimer;

    public void setSleepTimer(final int minutes) {
        if (sleepTimer == null) {
            sleepTimer = new SleepTimer(() -> {
                if (player != null) {
                    player.pause();
                }
                Utils.showText(playerView, getString(R.string.sleep_done), 4000);
            });
        }
        if (minutes < 0) {
            sleepTimer.setEndOfFile(player);
            Utils.showText(playerView, getString(R.string.sleep_end_set));
        } else if (minutes == 0) {
            sleepTimer.cancel(player);
            Utils.showText(playerView, getString(R.string.sleep_off));
        } else {
            sleepTimer.setMinutes(minutes, player);
            Utils.showText(playerView, getString(R.string.sleep_set, minutes));
        }
    }

    public int sleepMinutesLeft() {
        return sleepTimer == null ? 0 : sleepTimer.minutesLeft();
    }

    public boolean sleepAtEndOfFile() {
        return sleepTimer != null && sleepTimer.isAtEndOfFile();
    }

    // steps 0-2 are the library's fit, crop and stretch; these follow
    // new shapes go at the end: a film remembers its shape by its place in this list
    private static final float[] FORCED_ASPECTS =
            {16f / 9f, 4f / 3f, 16f / 10f, 2f, 2.35f, 2.39f, 5f / 4f, 21f / 9f, 32f / 9f, 1f};
    private static final int[] FORCED_ASPECT_NAMES = {
            R.string.video_resize_16_9, R.string.video_resize_4_3,
            R.string.video_resize_16_10, R.string.video_resize_2_1,
            R.string.video_resize_235, R.string.video_resize_239,
            R.string.video_resize_5_4, R.string.video_resize_21_9,
            R.string.video_resize_32_9, R.string.video_resize_1_1};

    // one shape from before several could be kept; read once into the list
    private static final String PREF_CUSTOM_ASPECT = "customAspect";
    private static final String PREF_CUSTOM_ASPECT_TEXT = "customAspectText";
    // your own shapes, in the order added: [{"r":0.5,"t":"1:2"}]
    private static final String PREF_OWN_ASPECTS = "ownAspects";
    private static final int MAX_OWN_ASPECTS = 12;

    private static final class OwnAspect {
        final float ratio;
        // as typed (1:2, 1.85), so it is shown back the same way
        final String text;

        OwnAspect(final float ratio, final String text) {
            this.ratio = ratio;
            this.text = text;
        }
    }

    private List<OwnAspect> ownAspects() {
        final List<OwnAspect> list = new ArrayList<>();
        final android.content.SharedPreferences prefs = mPrefs.mSharedPreferences;
        try {
            final org.json.JSONArray array = new org.json.JSONArray(prefs.getString(PREF_OWN_ASPECTS, "[]"));
            for (int i = 0; i < array.length(); i++) {
                final org.json.JSONObject item = array.getJSONObject(i);
                final float ratio = (float) item.optDouble("r", 0);
                if (ratio >= 0.2f && ratio <= 5f) {
                    list.add(new OwnAspect(ratio, item.optString("t", "")));
                }
            }
        } catch (Exception ignored) {
        }
        if (list.isEmpty() && prefs.contains(PREF_CUSTOM_ASPECT)) {
            try {
                final float ratio = Float.parseFloat(prefs.getString(PREF_CUSTOM_ASPECT, "0"));
                if (ratio >= 0.2f && ratio <= 5f) {
                    list.add(new OwnAspect(ratio, prefs.getString(PREF_CUSTOM_ASPECT_TEXT, "")));
                    saveOwnAspects(list);
                }
            } catch (Exception ignored) {
            }
            prefs.edit().remove(PREF_CUSTOM_ASPECT).remove(PREF_CUSTOM_ASPECT_TEXT).apply();
        }
        return list;
    }

    private void saveOwnAspects(final List<OwnAspect> list) {
        final org.json.JSONArray array = new org.json.JSONArray();
        try {
            for (final OwnAspect own : list) {
                array.put(new org.json.JSONObject().put("r", (double) own.ratio).put("t", own.text));
            }
        } catch (org.json.JSONException ignored) {
        }
        mPrefs.mSharedPreferences.edit().putString(PREF_OWN_ASPECTS, array.toString()).apply();
    }

    private static final int FIRST_OWN_STEP = 3 + FORCED_ASPECTS.length;

    private int aspectSteps() {
        return FIRST_OWN_STEP + ownAspects().size();
    }

    private float forcedAspect(final int forced) {
        if (forced < FORCED_ASPECTS.length) {
            return FORCED_ASPECTS[forced];
        }
        final List<OwnAspect> own = ownAspects();
        final int i = forced - FORCED_ASPECTS.length;
        return i < own.size() ? own.get(i).ratio : 0f;
    }

    private String aspectName(final int step) {
        if (step == 0) {
            return getString(R.string.video_resize_default);
        } else if (step == 1) {
            return getString(R.string.video_resize_crop);
        } else if (step == 2) {
            return getString(R.string.video_resize_stretch);
        }
        final int forced = step - 3;
        if (forced < FORCED_ASPECTS.length) {
            return getString(FORCED_ASPECT_NAMES[forced]);
        }
        final List<OwnAspect> own = ownAspects();
        final int i = forced - FORCED_ASPECTS.length;
        return getString(R.string.video_resize_own, i < own.size() ? ownText(own.get(i)) : "");
    }

    private static String ownText(final OwnAspect own) {
        if (own.text != null && !own.text.trim().isEmpty()) {
            return own.text.trim();
        }
        // saved before the text was kept: 1.85, not 1.85:1, which reads like a pair
        return String.format(java.util.Locale.ROOT, "%.2f", own.ratio)
                .replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    private void askRemoveOwnAspect(final int step) {
        Utils.showFocused(new AlertDialog.Builder(this)
                .setTitle(aspectName(step))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.video_resize_remove_own, (dialog, which) -> removeOwnAspect(step))
                .create(), AlertDialog.BUTTON_NEGATIVE);
    }

    private void removeOwnAspect(final int step) {
        final List<OwnAspect> own = ownAspects();
        final int i = step - FIRST_OWN_STEP;
        if (i < 0 || i >= own.size()) {
            return;
        }
        own.remove(i);
        saveOwnAspects(own);
        mPrefs.forgetAspectStep(step);
        if (aspectStep == step) {
            chooseAspectStep(0);
        } else {
            if (aspectStep > step) {
                aspectStep--;
            }
            updatebuttonAspectRatioIcon();
        }
    }

    private static com.brouken.player.online.ListPicker.Row shapeRow(final String title,
            @Nullable final String detail, final boolean current) {
        return new com.brouken.player.online.ListPicker.Row() {
            @NonNull
            @Override
            public String title() {
                return title;
            }

            @Nullable
            @Override
            public String detail() {
                return detail;
            }

            @Override
            public boolean current() {
                return current;
            }
        };
    }

    // a long press: every shape at once, your own ones (held to remove), and zoom
    private void showShapeSheet() {
        final List<com.brouken.player.online.ListPicker.Row> rows = new ArrayList<>();
        final int steps = aspectSteps();
        final String hold = getString(R.string.video_resize_hold_remove);
        for (int step = 0; step < steps; step++) {
            rows.add(shapeRow(aspectName(step), step >= FIRST_OWN_STEP ? hold : null, step == aspectStep));
        }
        rows.add(shapeRow(getString(R.string.video_resize_set_own), null, false));
        rows.add(shapeRow(getString(R.string.video_resize_zoom),
                getString(R.string.video_resize_zoom_detail), false));
        com.brouken.player.online.ListPicker.show(this, getString(R.string.button_crop), rows, index -> {
            if (index < steps) {
                chooseAspectStep(index);
            } else if (index == steps) {
                askOwnAspect();
            } else {
                scaleStart();
                updatebuttonAspectRatioIcon();
            }
        }, 0, null, index -> {
            if (index < FIRST_OWN_STEP || index >= steps) {
                return false;
            }
            askRemoveOwnAspect(index);
            return true;
        });
    }

    private void chooseAspectStep(final int step) {
        if (engineUi() != null) {
            engineUi().setZoom(1f);
        } else {
            playerView.setScale(1.f);
        }
        playerView.resetPan();
        aspectStep = step;
        applyAspectStep(true);
        updatebuttonAspectRatioIcon();
    }

    private void askOwnAspect() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setHint("21:9  ·  1.85");
        final int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        final android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);
        Utils.showFocused(new AlertDialog.Builder(this)
                .setTitle(R.string.video_resize_set_own)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    final float ratio = parseRatio(input.getText().toString());
                    if (ratio <= 0) {
                        Utils.showText(playerView, getString(R.string.video_resize_own_invalid));
                        return;
                    }
                    final String text = shownRatio(input.getText().toString());
                    final List<OwnAspect> own = ownAspects();
                    // the same shape typed again is chosen, not added twice
                    for (int i = 0; i < own.size(); i++) {
                        if (Math.abs(own.get(i).ratio - ratio) < 0.0005f) {
                            chooseAspectStep(FIRST_OWN_STEP + i);
                            return;
                        }
                    }
                    if (own.size() >= MAX_OWN_ASPECTS) {
                        // the oldest makes room, so films on it fall back first
                        removeOwnAspect(FIRST_OWN_STEP);
                        own.remove(0);
                    }
                    own.add(new OwnAspect(ratio, text));
                    saveOwnAspects(own);
                    chooseAspectStep(FIRST_OWN_STEP + own.size() - 1);
                })
                .create(), AlertDialog.BUTTON_POSITIVE);
    }

    // as typed, tidied: "21 x 9" and "21/9" read 21:9
    static String shownRatio(final String text) {
        return text.trim().replaceAll("\\s*[:xX/]\\s*", ":").replace(',', '.');
    }

    static float parseRatio(final String text) {
        try {
            final String clean = text.trim().toLowerCase(java.util.Locale.ROOT).replace(',', '.');
            int split = clean.indexOf(':');
            if (split < 0) {
                split = clean.indexOf('x');
            }
            if (split < 0) {
                split = clean.indexOf('/');
            }
            final float ratio = split > 0
                    ? Float.parseFloat(clean.substring(0, split).trim())
                    / Float.parseFloat(clean.substring(split + 1).trim())
                    : Float.parseFloat(clean);
            return ratio >= 0.2f && ratio <= 5f ? ratio : 0f;
        } catch (Exception e) {
            return 0f;
        }
    }

    private static final int[] ASPECT_ICONS = {
            R.drawable.ic_aspect_ratio_24dp,    // Default: the film's own shape
            R.drawable.ic_fit_screen_24dp,      // Crop
            R.drawable.ic_stretch_24dp,         // Stretch
            R.drawable.ic_aspect_16_9_24dp,
            R.drawable.ic_aspect_4_3_24dp,
            R.drawable.ic_aspect_16_10_24dp,
            R.drawable.ic_aspect_2_1_24dp,
            R.drawable.ic_aspect_235_24dp,
            R.drawable.ic_aspect_239_24dp,
            R.drawable.ic_aspect_5_4_24dp,
    };

    private int aspectStep;

    // saved per film only when chosen, since this also runs whenever a film opens
    private void applyAspectStep(final boolean announce) {
        final int forced = aspectStep - 3;
        final boolean isForced = forced >= 0 && forced < aspectSteps() - 3;
        final int mode = aspectStep == 1 ? AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                : aspectStep == 2 ? AspectRatioFrameLayout.RESIZE_MODE_FILL
                : AspectRatioFrameLayout.RESIZE_MODE_FIT;

        if (engineUi() != null) {
            engineUi().applyShape(mode, isForced ? forcedAspect(forced) : 0f, knownVideoSize());
        }

        if (isForced) {
            if (announce) {
                Utils.showText(playerView, aspectName(aspectStep));
            }
        } else {
            mPrefs.resizeMode = mode;
            if (announce) {
                Utils.showText(playerView, getString(aspectStep == 1
                        ? R.string.video_resize_crop
                        : aspectStep == 2 ? R.string.video_resize_stretch
                        : R.string.video_resize_default));
            }
        }
        if (announce) {
            mPrefs.updateAspectStep(aspectStep);
        }
        if (BuildConfig.DEBUG) {
            Utils.log("Aspect step " + aspectStep + (announce ? " chosen" : " applied"));
        }
        remeasureOverPicture();
        refreshPictureAfterShapeChange();
    }

    // posted: the frame has not laid out its new size yet
    private void refreshPictureAfterShapeChange() {
        playerView.post(() -> {
            if (player instanceof com.brouken.player.mpv.MpvPlayer) {
                ((com.brouken.player.mpv.MpvPlayer) player).refreshPicture();
            }
            updateSubtitlePictureArea();
        });
    }

    // progress shown behind the lock; not draggable, so a pocket cannot scrub it
    @Nullable
    private LockedTimeline lockedTimelineView;

    private final Runnable lockedTimelineTick = new Runnable() {
        @Override
        public void run() {
            if (lockedTimelineView == null || !lockedTimelineView.isShowing()) {
                return;
            }
            updateLockedTimeline();
            coordinatorLayout.postDelayed(this, 500);
        }
    };

    private final Runnable lockedTimelineHide = this::hideLockedTimeline;

    private boolean wantsLockedTimeline() {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("lockedTimeline", false);
    }

    // called from the tap that shows the padlock; both go together
    boolean showLockedTimeline(final long ignored) {
        if (!locked || !haveMedia || player == null || !wantsLockedTimeline() || inPip) {
            hideLockedTimeline();
            return false;
        }
        if (lockedTimelineView == null) {
            lockedTimelineView = new LockedTimeline(this, coordinatorLayout, playerStyle);
        }
        final boolean wasShowing = lockedTimelineView.isShowing();
        lockedTimelineView.show(playerStyle != null
                ? playerStyle.highlight(Accent.color(this))
                : Accent.color(this));
        updateLockedTimeline();
        if (!wasShowing) {
            // posted: its height is known only after layout
            coordinatorLayout.post(() -> {
                if (lockedTimelineView != null && lockedTimelineView.isShowing()) {
                    setSubtitleLiftNow(liftToClear(lockedTimelineView.heightFraction()));
                }
            });
        }
        coordinatorLayout.removeCallbacks(lockedTimelineTick);
        coordinatorLayout.removeCallbacks(lockedTimelineHide);
        coordinatorLayout.postDelayed(lockedTimelineTick, 500);
        coordinatorLayout.postDelayed(lockedTimelineHide, CONTROLLER_TIMEOUT);
        return true;
    }

    // subtitles step above the controls while they show, so the bar never hides a line
    private static final long SUBTITLE_LIFT_MS = 200;
    @Nullable
    private android.animation.ValueAnimator subtitleLiftAnimator;
    private float subtitleLiftNow;

    private boolean wantsSubtitlesAboveControls() {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(this)
                .getBoolean("subtitlesAboveControls", true);
    }

    // share of the height up to the seek line or bar top, whichever is higher, plus a gap
    private float controlsClearance() {
        final int height = coordinatorLayout.getHeight();
        if (playerView == null || height <= 0) {
            return 0f;
        }
        int top = Integer.MAX_VALUE;
        for (final int id : new int[]{R.id.exo_progress, R.id.exo_bottom_bar}) {
            final View view = playerView.findViewById(id);
            if (view != null && view.isShown() && view.getHeight() > 0) {
                final int[] at = new int[2];
                view.getLocationInWindow(at);
                top = Math.min(top, at[1]);
            }
        }
        if (top == Integer.MAX_VALUE) {
            return 0f;
        }
        final int[] parent = new int[2];
        coordinatorLayout.getLocationInWindow(parent);
        final int clear = parent[1] + height - top + Utils.dpToPx(12);
        return Math.max(0f, clear / (float) height);
    }

    private void liftSubtitlesForControls(final boolean visible) {
        if (lockedTimelineView != null && lockedTimelineView.isShowing()) {
            return;
        }
        final float target = visible && !locked && wantsSubtitlesAboveControls()
                ? liftToClear(controlsClearance()) : 0f;
        if (BuildConfig.DEBUG) {
            Utils.log("Subtitle lift: " + Math.round(target * 100) + "% of the height");
        }
        if (subtitleLiftAnimator != null) {
            subtitleLiftAnimator.cancel();
        }
        if (Math.abs(target - subtitleLiftNow) < 0.002f) {
            setSubtitleLiftNow(target);
            return;
        }
        subtitleLiftAnimator = android.animation.ValueAnimator.ofFloat(subtitleLiftNow, target);
        subtitleLiftAnimator.setDuration(SUBTITLE_LIFT_MS);
        subtitleLiftAnimator.addUpdateListener(animation ->
                applySubtitleLift((float) animation.getAnimatedValue()));
        subtitleLiftAnimator.start();
    }

    // straight there, ending any slide
    private void setSubtitleLiftNow(final float lift) {
        if (subtitleLiftAnimator != null) {
            subtitleLiftAnimator.cancel();
        }
        applySubtitleLift(lift);
    }

    private void applySubtitleLift(final float lift) {
        subtitleLiftNow = lift;
        if (engineUi() != null) {
            engineUi().setSubtitleLift(lift);
        }
    }

    // subtitles already sit (position - lowest) hundredths above the lowest place
    private float liftToClear(final float clearance) {
        final float above = (mPrefs.subtitleVerticalPosition - mPrefs.subtitlePositionMin()) / 100f;
        return Math.max(0f, clearance - above);
    }

    void hideLockedTimeline() {
        if (coordinatorLayout != null) {
            coordinatorLayout.removeCallbacks(lockedTimelineTick);
            coordinatorLayout.removeCallbacks(lockedTimelineHide);
        }
        if (lockedTimelineView != null && lockedTimelineView.isShowing()) {
            lockedTimelineView.hide();
            setSubtitleLiftNow(0f);
        }
    }

    private void updateLockedTimeline() {
        if (player == null || lockedTimelineView == null) {
            return;
        }
        final long duration = player.getDuration() == C.TIME_UNSET ? 0 : player.getDuration();
        // as the seek bar shows it: a local file counts as wholly buffered
        final long buffered = timeBar != null && timeBar.isWholeFileHere()
                ? duration : player.getContentBufferedPosition();
        lockedTimelineView.update(player.getCurrentPosition(), buffered, duration);
    }

    @Nullable
    private PlayerCorner corner;

    private void updateClock() {
        if (corner == null) {
            corner = new PlayerCorner(this);
            // the coordinator's own params: it ignores a FrameLayout's gravity
            coordinatorLayout.addView(corner.view(), new CoordinatorLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            corner.setOnShownWithControls(this::reserveRoomForClock);
            placeClock();
            // the first call comes before the controls exist; their insets place it then
            if (controlView != null) {
                controlView.requestApplyInsets();
            }
        }
        corner.dress(playerStyle);
        corner.refresh();
        corner.setControlsShown(controllerVisible);
        updatePlaybackEndsAt();
        reserveRoomForClock();
    }

    private int clockTop = Utils.dpToPx(12);
    private int clockEnd = Utils.dpToPx(12);

    private void placeClock() {
        if (corner == null || !(corner.view().getLayoutParams() instanceof CoordinatorLayout.LayoutParams)) {
            return;
        }
        final CoordinatorLayout.LayoutParams params = (CoordinatorLayout.LayoutParams) corner.view().getLayoutParams();
        params.gravity = Gravity.TOP | Gravity.END;
        params.topMargin = clockTop;
        params.setMarginEnd(clockEnd);
        corner.view().setLayoutParams(params);
    }

    // measured, since "18:42" and "6:42 PM" differ in width
    private void reserveRoomForClock() {
        if (titleView == null || metaView == null) {
            return;
        }
        final Runnable place = () -> {
            final int width = corner == null ? 0 : corner.widthWithControls();
            final int reserve = width > 0 ? width + Utils.dpToPx(24) : 0;
            final boolean logo = titleLogoView != null && titleLogoView.getVisibility() == View.VISIBLE;
            // with a logo, the logo keeps clear of the clock and the title of the logo
            titleView.setPadding(0, 0, logo ? 0 : reserve, 0);
            metaView.setPadding(0, 0, logo ? 0 : reserve, 0);
            if (titleLogoView != null && titleLogoView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                final LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) titleLogoView.getLayoutParams();
                if (params.getMarginEnd() != reserve) {
                    params.setMarginEnd(reserve);
                    titleLogoView.setLayoutParams(params);
                }
            }
        };
        if (corner != null) {
            corner.view().post(place);
        } else {
            place.run();
        }
    }

    private ImageView titleLogoView;
    private long lastKeyAt;

    private void updateTitleLogo(@Nullable final com.brouken.player.online.Identity identity) {
        if (titleLogoView == null) {
            return;
        }
        final boolean wanted = identity != null && androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(this).getBoolean("titleLogo", true);
        if (wanted) {
            com.brouken.player.online.TitleLogo.show(titleLogoView, identity, this::reserveRoomForClock);
        } else {
            com.brouken.player.online.TitleLogo.hide(titleLogoView, this::reserveRoomForClock);
        }
    }

    private void focusPlayButton() {
        final View target = buttonPlayPause != null && buttonPlayPause.isShown()
                ? buttonPlayPause
                : exoPlayPause != null && exoPlayPause.isShown() && exoPlayPause.isEnabled() ? exoPlayPause : null;
        if (target == null) {
            // still loading: updateLoading moves it once the spinner goes
            focusPlay = true;
            return;
        }
        target.requestFocus();
    }

    // for a change with no loading after it, as on mpv
    private void focusPlayButtonOnce() {
        if (focusPlay && loadingProgressBar.getVisibility() != View.VISIBLE) {
            focusPlay = false;
            focusPlayButton();
        }
    }

    // a setting changed in the player's Look panel; style and colour wait for it to close
    public void applyLookSetting(final String key) {
        switch (key) {
            case "clockMode":
            case "clockFormat":
            case "batteryMode":
            case "showPlaybackEndsAt":
                updateClock();
                break;
            case "titleLogo":
                updateTitleLogo(onlineController == null || mPrefs.mediaUri == null ? null
                        : onlineController.rememberedForCard(mPrefs.mediaUri));
                break;
            case "overlayOnPause":
                if (onlineController != null && !onlineController.overlayEnabled()) {
                    hideOverlayCard();
                }
                break;
            default:
                break;
        }
    }

    // the screen is built in its style and colour, so it is built again, as after Settings
    private static final String STATE_POSITION = "positionMs";
    // where the film was when the player was let go for a rebuild
    private long rebuildAtMs = C.TIME_UNSET;
    // the screen was rebuilt mid-film: Start over or Ask must not apply to it
    private boolean rebuiltMidFilm;

    @Override
    protected void onSaveInstanceState(@NonNull final Bundle outState) {
        super.onSaveInstanceState(outState);
        final long at = player != null && haveMedia && player.isCurrentMediaItemSeekable()
                ? player.getCurrentPosition() : rebuildAtMs;
        if (at != C.TIME_UNSET && at >= 0) {
            outState.putLong(STATE_POSITION, at);
        }
    }

    public void lookPanelClosed() {
        if (!Accent.stored(this).equals(appliedAccent) || !PlayerStyle.stored(this).equals(appliedStyle)) {
            if (player != null && haveMedia && player.isCurrentMediaItemSeekable()) {
                rebuildAtMs = player.getCurrentPosition();
            }
            // let go of the video first: inside recreate's pause, a slow device misses Android's
            // time limit and some TVs then bring their own screen to the front
            releasePlayer();
            recreate();
        }
    }

    private boolean adjustPlayerVolume(final boolean up) {
        if (player == null || !androidx.preference.PreferenceManager
                .getDefaultSharedPreferences(this)
                .getBoolean("volumeKeysPlayerOnly", false)) {
            return false;
        }
        final float step = 0.07f;
        final float volume = Math.max(0f, Math.min(1f,
                player.getVolume() + (up ? step : -step)));
        player.setVolume(volume);
        Utils.showText(playerView, " " + Math.round(volume * 100) + "%");
        return true;
    }

    private void readApiHeaders(final Bundle bundle) {
        apiHeaders.clear();
        apiImdbId = bundle.getString(API_IMDB);
        apiTmdbId = bundle.getString(API_TMDB);
        // a name/value array or a Bundle; see LaunchHeaders
        apiHeaders.putAll(LaunchHeaders.read(bundle, API_HEADERS));
    }

    private boolean launchMemoryChecked;

    // title, headers and subtitles from the launcher, for when the film is reopened here
    private void saveLaunchMemory() {
        if (mPrefs.mediaUri == null) {
            return;
        }
        final LaunchMemory.Record record = new LaunchMemory.Record();
        record.title = apiTitle;
        record.headers.putAll(apiHeaders);
        for (final MediaItem.SubtitleConfiguration subtitle : apiSubs) {
            record.subtitles.add(new LaunchMemory.Subtitle(subtitle.uri, subtitle.label,
                    subtitle.language, (subtitle.selectionFlags & C.SELECTION_FLAG_DEFAULT) != 0));
        }
        LaunchMemory.save(mPrefs.mSharedPreferences, mPrefs.mediaUri, record);
    }

    // only when this launch brought no extras of its own
    private void restoreLaunchMemory() {
        if (launchMemoryChecked) {
            return;
        }
        launchMemoryChecked = true;
        if (apiAccess || apiAccessPartial || apiTitle != null || !apiHeaders.isEmpty()
                || !apiSubs.isEmpty()) {
            return;
        }
        final LaunchMemory.Record record =
                LaunchMemory.load(mPrefs.mSharedPreferences, mPrefs.mediaUri);
        if (record == null) {
            return;
        }
        if (record.title != null && !record.title.trim().isEmpty()) {
            apiTitle = record.title;
            mPrefs.setMediaTitle(record.title);
        }
        apiHeaders.putAll(record.headers);
        for (final LaunchMemory.Subtitle subtitle : record.subtitles) {
            final String scheme = subtitle.uri.getScheme() == null ? "" : subtitle.uri.getScheme();
            if (scheme.startsWith("http") || Utils.fileExists(this, subtitle.uri)) {
                apiSubs.add(SubtitleUtils.buildSubtitle(this, subtitle.uri, subtitle.name,
                        subtitle.language, subtitle.selected));
            }
        }
    }

    private void rememberAttachedSubtitle(@Nullable final Uri subtitle, @Nullable final String label) {
        if (subtitle == null || mPrefs.mediaUri == null) {
            return;
        }
        LaunchMemory.Record record = LaunchMemory.load(mPrefs.mSharedPreferences, mPrefs.mediaUri);
        if (record == null) {
            record = new LaunchMemory.Record();
            record.title = apiTitle;
            record.headers.putAll(apiHeaders);
        }
        final List<LaunchMemory.Subtitle> kept = new ArrayList<>();
        for (final LaunchMemory.Subtitle existing : record.subtitles) {
            if (!existing.uri.equals(subtitle)) {
                kept.add(new LaunchMemory.Subtitle(existing.uri, existing.name,
                        existing.language, false));
            }
        }
        record.subtitles.clear();
        record.subtitles.addAll(kept);
        record.subtitles.add(new LaunchMemory.Subtitle(subtitle, label,
                SubtitleUtils.getSubtitleLanguage(subtitle), true));
        LaunchMemory.save(mPrefs.mSharedPreferences, mPrefs.mediaUri, record);
    }

    @Nullable
    private String apiImdbId;
    @Nullable
    private String apiTmdbId;

    public void updateSkipEnabled(final boolean enabled) {
        if (enabled) {
            ensureSkipSegments();
        } else if (skipController != null) {
            skipController.release();
            skipController = null;
            skipLoadedFor = null;
        }
    }

    // the player is kept across settings; only these need the file reopened
    private static final String[] REBUILD_ON_RETURN = {
            "playbackEngine", "adaptiveBuffering", "tunneling",
            "decoderPriority", "mapDV7ToHevc", "convertDvToHdr10Plus",
    };

    private final java.util.Map<String, String> settingsOnTheWayIn = new java.util.HashMap<>();
    private boolean keptPlayerForSettings;
    private boolean resumeAfterSettings;
    private boolean settingsWantARebuild;

    public void openSettingsScreen() {
        rememberSettingsForComparison();
        startActivityForResult(new Intent(this, SettingsActivity.class), REQUEST_SETTINGS);
    }

    private void rememberSettingsForComparison() {
        final SharedPreferences preferences =
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        settingsOnTheWayIn.clear();
        for (final String key : REBUILD_ON_RETURN) {
            final Object value = preferences.getAll().get(key);
            settingsOnTheWayIn.put(key, value == null ? "" : String.valueOf(value));
        }
        keptPlayerForSettings = player != null && haveMedia;
    }

    private boolean settingsNeedTheFileReopened() {
        final SharedPreferences preferences =
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
        for (final String key : REBUILD_ON_RETURN) {
            final Object value = preferences.getAll().get(key);
            final String now = value == null ? "" : String.valueOf(value);
            if (!now.equals(settingsOnTheWayIn.get(key))) {
                return true;
            }
        }
        return false;
    }


    // opens only the two halves beside play; the library's seek buttons stay whole
    private java.util.List<View> centerControlChildren() {
        final java.util.List<View> found = new java.util.ArrayList<>();
        if (centerControls == null) {
            return found;
        }
        for (int i = 0; i < centerControls.getChildCount(); i++) {
            final View child = centerControls.getChildAt(i);
            final int id = child.getId();
            if (id == R.id.center_controls_before || id == R.id.center_controls_after) {
                if (child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                final ViewGroup half = (ViewGroup) child;
                for (int j = 0; j < half.getChildCount(); j++) {
                    found.add(half.getChildAt(j));
                }
                continue;
            }
            found.add(child);
        }
        return found;
    }

    private void setCardControlsVisible(final boolean cardUp) {
        if (centerControls == null || cardControls == null) {
            return;
        }

        centerControls.setVisibility(cardUp ? View.INVISIBLE : View.VISIBLE);
        cardControls.setVisibility(cardUp ? View.VISIBLE : View.GONE);
        cardControls.removeAllViews();
        if (!cardUp) {
            return;
        }

        for (final View child : centerControlChildren()) {
            if (child == exoPlayPause) {
                // already in the time row
                continue;
            }
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            final View target = firstClickable(child);
            if (target == null || !target.isEnabled()) {
                continue;
            }
            final ImageView icon = firstImage(child);
            if (icon == null || icon.getDrawable() == null) {
                continue;
            }

            final ImageButton mirror =
                    new ImageButton(this, null, 0, R.style.ExoStyledControls_Button_Bottom);
            mirror.setImageDrawable(icon.getDrawable().getConstantState() != null
                    ? icon.getDrawable().getConstantState().newDrawable()
                    : icon.getDrawable());
            mirror.setContentDescription(target.getContentDescription() != null
                    ? target.getContentDescription()
                    : child.getContentDescription());
            mirror.setOnClickListener(view -> {
                target.performClick();
                resetHideCallbacks();
            });
            mirror.setOnLongClickListener(view -> target.performLongClick());
            if (playerStyle != null) {
                playerStyle.dressButton(mirror);
            }
            cardControls.addView(mirror);
        }
    }

    @Nullable
    private static View firstClickable(final View view) {
        if (view.isClickable()) {
            return view;
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                final View found = firstClickable(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Nullable
    private static ImageView firstImage(final View view) {
        if (view instanceof ImageView) {
            return (ImageView) view;
        }
        if (view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                final ImageView found = firstImage(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }


    private final Runnable durationTicker = new Runnable() {
        @Override
        public void run() {
            updateDurationText();
            updatePlaybackEndsAt();
            if (controllerVisible && (showRemainingTime || showPlaybackEndsAt())) {
                playerView.postDelayed(this, 500);
            }
        }
    };

    private void startDurationTicker() {
        playerView.removeCallbacks(durationTicker);
        updatePlaybackEndsAt();
        if (showRemainingTime || showPlaybackEndsAt()) {
            playerView.post(durationTicker);
        }
    }

    private boolean showPlaybackEndsAt() {
        return mPrefs.mSharedPreferences.getBoolean("showPlaybackEndsAt", false);
    }

    private void updatePlaybackEndsAt() {
        if (corner == null || metaView == null) return;
        if (!showPlaybackEndsAt() || player == null || !haveMedia || playingLive()) {
            corner.setEstimatedEnd(null, metaView);
            return;
        }
        final long duration = player.getDuration();
        final long position = player.getCurrentPosition();
        final float speed = player.getPlaybackParameters().speed;
        if (duration <= 0 || position >= duration || speed <= 0 || !Float.isFinite(speed)) {
            corner.setEstimatedEnd(null, metaView);
            return;
        }
        final long remaining = Math.round((duration - position) / (double) speed);
        final String clock = PlayerCorner.timeFormat(this,
                mPrefs.mSharedPreferences.getString(PlayerCorner.TIME_FORMAT, "phone"))
                .format(new java.util.Date(System.currentTimeMillis() + remaining));
        final String text = getString(R.string.playback_ends_at, clock);
        corner.setEstimatedEnd(text, metaView);
    }

    private void updateDurationText() {
        if (exoDuration == null || player == null) {
            return;
        }
        final long duration = player.getDuration();
        if (duration == C.TIME_UNSET || duration <= 0) {
            return;
        }
        if (showRemainingTime) {
            final long left = Math.max(0, duration - player.getCurrentPosition());
            exoDuration.setText("-" + formatTime(left));
        } else {
            exoDuration.setText(formatTime(duration));
        }
    }

    private static String formatTime(final long milliseconds) {
        final long total = (milliseconds + 500) / 1000;
        final long seconds = total % 60;
        final long minutes = (total / 60) % 60;
        final long hours = total / 3600;
        return hours > 0
                ? String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
                : String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds);
    }
    void updateButtonLock() {
        if (buttonLock != null) {
            buttonLock.setImageResource(locked
                    ? R.drawable.ic_lock_24dp
                    : R.drawable.ic_lock_open_24dp);
        }
    }

    // a circle acts after the last pointer, as the file picker would cover the next
    private boolean openFileAfterHints;
    private boolean openSettingsAfterHints;

    // kept so a remote can answer the pointer; see hintTakesKey
    @Nullable
    private TapTargetView currentHint;
    private boolean currentHintIsTheKeyOne;


    private void showOpeningHint() {
        currentHintIsTheKeyOne = false;
        watchBackForHint(true);
        currentHint = TapTargetView.showFor(PlayerActivity.this,
                hintAt(buttonOpen, R.string.onboarding_open_title,
                        R.string.onboarding_open_description),
                new TapTargetView.Listener() {
                    @Override
                    public void onTargetClick(TapTargetView view) {
                        // before dismissing, which moves on to the next pointer
                        openFileAfterHints = true;
                        super.onTargetClick(view);
                    }

                    @Override
                    public void onTargetDismissed(TapTargetView view, boolean userInitiated) {
                        super.onTargetDismissed(view, userInitiated);
                        currentHint = null;
                        if (!showKeyHint()) {
                            finishHints();
                        }
                    }
                });
    }

    private boolean showKeyHint() {
        if (exoSettings == null || exoSettings.getVisibility() != View.VISIBLE
                || ApiKeys.hasTmdb(this)) {
            return false;
        }
        currentHintIsTheKeyOne = true;
        watchBackForHint(true);
        currentHint = TapTargetView.showFor(PlayerActivity.this,
                hintAt(exoSettings, R.string.onboarding_key_title,
                        R.string.onboarding_key_description),
                new TapTargetView.Listener() {
                    @Override
                    public void onTargetClick(TapTargetView view) {
                        openSettingsAfterHints = true;
                        super.onTargetClick(view);
                    }

                    @Override
                    public void onTargetDismissed(TapTargetView view, boolean userInitiated) {
                        super.onTargetDismissed(view, userInitiated);
                        currentHint = null;
                        finishHints();
                    }
                });
        return true;
    }

    private void finishHints() {
        watchBackForHint(false);
        // settings wins if both were pressed, being the later
        final boolean settings = openSettingsAfterHints;
        final boolean open = openFileAfterHints;
        openSettingsAfterHints = false;
        openFileAfterHints = false;
        if (settings && exoSettings != null) {
            exoSettings.performClick();
        } else if (open && buttonOpen != null) {
            buttonOpen.performClick();
        }
    }

    private TapTarget hintAt(final View view, final int title, final int description) {
        return TapTarget.forView(view, getString(title), getString(description))
                .outerCircleColorInt(playerStyle != null
                        ? playerStyle.highlight(Accent.color(PlayerActivity.this))
                        : Accent.color(PlayerActivity.this))
                .targetCircleColor(R.color.white)
                .titleTextSize(22)
                .titleTextColor(R.color.white)
                .descriptionTextSize(14)
                .cancelable(true);
    }

    private void updateButtonRotation() {
        switch (mPrefs.orientation) {
            case PORTRAIT:
                buttonRotation.setImageResource(R.drawable.ic_screen_lock_portrait_24dp);
                break;
            case SENSOR:
                buttonRotation.setImageResource(R.drawable.ic_auto_rotate_24dp);
                break;
            case LANDSCAPE:
            default:
                buttonRotation.setImageResource(R.drawable.ic_screen_lock_landscape_24dp);
                break;
        }
    }

    // Android 13+: Back is not a key event, so the lock needs this callback
    private Object createOnBackInvokedCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return (OnBackInvokedCallback) () -> {
                if (locked) {
                    ((CustomPlayerView) playerView).setIconLock(true);
                    Utils.showText(playerView, getString(R.string.locked_hint));
                    return;
                }
                // a remote stepping through a preview: Back drops it, nothing is seeked
                if (timeBar != null && timeBar.cancelKeyScrub()) {
                    return;
                }
                if (controllerVisible) {
                    playerView.hideController();
                    return;
                }
                finish();
            };
        } else {
            return null;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
    private void registerBackHandling(final boolean wanted) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || onBackInvokedCallback == null) {
            return;
        }
        if (wanted == backHandlingRegistered) {
            return;
        }
        backHandlingRegistered = wanted;
        if (wanted) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    (OnBackInvokedCallback) onBackInvokedCallback);
        } else {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (OnBackInvokedCallback) onBackInvokedCallback);
        }
    }

    private boolean backHandlingRegistered;

    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener = (sharedPreferences, key) -> {
        if (key == null) return;
        if ("controlsTimeoutSeconds".equals(key)) {
            loadControllerTimeout(PlayerActivity.this);
            if (playerView != null) {
                playerView.setControllerShowTimeoutMs(CONTROLLER_TIMEOUT);
            }
            return;
        }
        switch (key) {
            case Prefs.PREF_KEY_SUBTITLE_SIZE:
            case Prefs.PREF_KEY_SUBTITLE_EDGE_TYPE:
            case Prefs.PREF_KEY_SUBTITLE_TYPEFACE:
            case Prefs.PREF_KEY_SUBTITLE_STYLE_EMBEDDED:
            case Prefs.PREF_KEY_SUBTITLE_CUSTOM_FONT_ENABLED:
            case Prefs.PREF_KEY_SUBTITLE_CUSTOM_FONT_NAME:
            case Prefs.PREF_KEY_SUBTITLE_COLOR:
                updateSubtitleStyle(PlayerActivity.this);
                break;
            default:
                if (key.startsWith(Prefs.PREF_KEY_SUBTITLE_VERTICAL_POSITION)) {
                    updateSubtitleStyle(PlayerActivity.this);
                    break;
                }
        }
    };
}

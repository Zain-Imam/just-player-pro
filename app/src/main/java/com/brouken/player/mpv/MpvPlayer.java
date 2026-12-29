package com.brouken.player.mpv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.BasePlayer;
import androidx.media3.common.C;
import androidx.media3.common.DeviceInfo;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.CueGroup;
import androidx.media3.common.util.Clock;
import androidx.media3.common.util.ListenerSet;
import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import com.brouken.player.BuildConfig;
import com.brouken.player.Prefs;

import com.google.common.collect.ImmutableList;

import dev.jdtech.mpv.MPVLib;

import java.util.ArrayList;
import java.util.List;

@UnstableApi
public final class MpvPlayer extends BasePlayer
        implements MPVLib.EventObserver, MPVLib.LogObserver {

    private static final String TAG = "MpvPlayer";

    private static final String PROP_TIME_POS = "time-pos";
    private static final String PROP_DURATION = "duration";
    private static final String PROP_PAUSE = "pause";
    private static final String PROP_EOF = "eof-reached";
    // stopped on the last frame (keep-open); only a seek or a new file moves on
    private boolean atEnd;
    private static final String PROP_CACHE_BUFFERING = "paused-for-cache";
    private static final String PROP_WIDTH = "width";
    private static final String PROP_HEIGHT = "height";
    private static final String PROP_TRACK_LIST_COUNT = "track-list/count";
    private static final String PROP_DEMUXER_CACHE_TIME = "demuxer-cache-time";
    private static final double SUB_POS_DEFAULT = 92;

    private static final String PROP_VID = "vid";
    private static final String PROP_AID = "aid";
    private static final String PROP_SID = "sid";

    private final Context context;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ListenerSet<Player.Listener> listeners;

    @Nullable
    private MpvBackend mpv;
    private final boolean experimentalEngine;
    private final String videoOutput;
    private BroadcastReceiver becomingNoisyReceiver;
    private boolean loadWhenSurfaceReady;
    @Nullable
    private Surface surface;
    @Nullable
    private SurfaceHolder surfaceHolder;

    private final List<MediaItem> mediaItems = new ArrayList<>();

    private int playbackState = Player.STATE_IDLE;
    private boolean playWhenReady = true;
    private boolean isBuffering;
    private int repeatMode = Player.REPEAT_MODE_OFF;
    private float volume = 1f;
    private PlaybackParameters playbackParameters = PlaybackParameters.DEFAULT;
    private TrackSelectionParameters trackSelectionParameters = TrackSelectionParameters.DEFAULT;
    private VideoSize videoSize = VideoSize.UNKNOWN;
    private Tracks tracks = Tracks.EMPTY;

    private long positionMs;
    private long durationMs = C.TIME_UNSET;
    private long bufferedMs;

    @Nullable
    private PlaybackException error;

    private boolean fileOpened;

    private volatile boolean released;

    // mpv events come on mpv's thread; drop any that reach main after release
    private void onMain(final Runnable task) {
        handler.post(() -> {
            if (!released) {
                task.run();
            }
        });
    }

    private interface MpvTask {
        void run(MpvBackend lib);
    }

    // mpv calls can block on stream I/O, so run them off the UI thread.
    // release() queues destroy behind these, so none touches a closed mpv
    private final java.util.concurrent.ExecutorService worker =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                final Thread thread = new Thread(runnable, "mpv-calls");
                thread.setDaemon(true);
                return thread;
            });

    private void onWorker(final MpvTask task) {
        final MpvBackend lib = mpv;
        if (lib == null || released) {
            return;
        }
        worker.execute(() -> {
            if (released) {
                return;
            }
            try {
                task.run(lib);
            } catch (Throwable e) {
                Log.w(TAG, "mpv call failed", e);
            }
        });
    }

    private volatile int loadGeneration;
    // between FILE_LOADED and its tracks arriving; ready waits for them, as with Media3
    private boolean openingRead;

    private boolean renderedFirstFrame;

    private final boolean network;
    // a live stream wants to stay close to live, not to wait longer each time
    private final boolean patient;
    // may be live by its address (a playlist, rtsp and the like), or a site said so
    private final boolean maybeLive;
    // a live stream's length is what has arrived so far and keeps growing; a film's stays put
    private long firstDurationMs = C.TIME_UNSET;
    private boolean durationGrows;
    private enum HlsPlaylist { NONE, UNKNOWN, LIVE, VOD }
    private volatile HlsPlaylist hlsPlaylist = HlsPlaylist.NONE;
    private volatile List<HlsQuality> hlsQualities = java.util.Collections.emptyList();
    private long hlsBitrate;

    public static final class HlsQuality {
        public final int height;
        public final long bitrate;

        private HlsQuality(int height, long bitrate) {
            this.height = height;
            this.bitrate = bitrate;
        }
    }

    public List<HlsQuality> hlsQualities() {
        return hlsQualities;
    }

    public void setHlsBitrate(long bitrate) {
        hlsBitrate = bitrate;
    }
    private boolean checkingLiveEnd;
    private boolean livePlaylistFinished;
    private boolean nativeHls;

    // mpv resumes once cache-pause-wait seconds are in; a seek keeps the MpvOptions value
    private final com.brouken.player.engine.StallPatience patience =
            new com.brouken.player.engine.StallPatience();
    private double basePauseWait = -1;

    private void holdLongerAfterStops() {
        if (!patient) {
            return;
        }
        if (basePauseWait < 0) {
            final Double base = mpv.getPropertyDouble("cache-pause-wait");
            basePauseWait = base == null ? 1 : base;
        }
        final boolean afterSeek = seekPending || System.nanoTime() - seekIssuedAtNs < 2_000_000_000L;
        final double wait = afterSeek ? basePauseWait : Math.max(basePauseWait,
                patience.onStall(android.os.SystemClock.elapsedRealtime()) / 1000.0);
        mpv.setPropertyDouble("cache-pause-wait", wait);
        if (!afterSeek) {
            Log.i(com.brouken.player.Utils.TAG, "Buffering stopped play: on again with "
                    + Math.round(wait) + " s held");
        }
    }

    // until PLAYBACK_RESTART the position is the seek target; older time-pos is ignored
    private boolean seekPending;
    private long seekTargetMs = C.TIME_UNSET;
    private long seekIssuedAtNs;
    private boolean seekTargetUncached;
    private int seekRetries;

    public static boolean isSupported() {
        return android.os.Build.VERSION.SDK_INT >= 26;
    }

    public MpvPlayer(final Context context, final MpvOptions options, final boolean bundledOnly) {
        this.context = context.getApplicationContext();
        this.listeners = new ListenerSet<>(Looper.getMainLooper(), Clock.DEFAULT,
                (listener, flags) -> listener.onEvents(this, new Player.Events(flags)));
        this.network = options.isNetwork();
        this.streamHeaders = options.headers();
        this.maybeLive = options.isLive();
        this.patient = network && !maybeLive;

        MpvBackend engine = null;
        String output = "gpu";
        boolean experiment = false;
        final boolean tryExperimental = !bundledOnly && MpvHdrPrototype.useOptionalEngine(this.context);
        if (tryExperimental) {
            try {
                engine = MpvHdrEngine.open(this.context);
                output = options.applyTo(engine, this.context, true);
                engine.init();
                experiment = true;
            } catch (RuntimeException | LinkageError error) {
                if (engine != null) {
                    try { engine.destroy(); } catch (RuntimeException | LinkageError ignored) {}
                }
                MpvHdrEngine.ready(this.context);
                Log.w("mpv", "Optional engine initialization failed", error);
                engine = null;
            }
        }
        if (engine == null) {
            engine = MpvBackend.bundled(this.context);
            output = options.applyTo(engine, this.context, BuildConfig.MPV_HDR_PROTOTYPE);
            engine.init();
        }
        mpv = engine;
        videoOutput = output;
        experimentalEngine = experiment;
        experimentalStartupFallback = tryExperimental && !experiment;
        subtitleFontSize = measureSubtitleFontSize();
        subtitleParity = MpvSubtitleScale.parity(subtitleFontSize);

        observe(PROP_TIME_POS, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        observe(PROP_DURATION, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        observe(PROP_DEMUXER_CACHE_TIME, MPVLib.MpvFormat.MPV_FORMAT_DOUBLE);
        observe(PROP_PAUSE, MPVLib.MpvFormat.MPV_FORMAT_FLAG);
        observe(PROP_EOF, MPVLib.MpvFormat.MPV_FORMAT_FLAG);
        observe(PROP_CACHE_BUFFERING, MPVLib.MpvFormat.MPV_FORMAT_FLAG);
        observe(PROP_WIDTH, MPVLib.MpvFormat.MPV_FORMAT_INT64);
        observe(PROP_HEIGHT, MPVLib.MpvFormat.MPV_FORMAT_INT64);
        observe(PROP_TRACK_LIST_COUNT, MPVLib.MpvFormat.MPV_FORMAT_INT64);
        observe(PROP_VID, MPVLib.MpvFormat.MPV_FORMAT_STRING);
        observe(PROP_AID, MPVLib.MpvFormat.MPV_FORMAT_STRING);
        observe(PROP_SID, MPVLib.MpvFormat.MPV_FORMAT_STRING);
        for (final String edge : PICTURE_EDGES) {
            observe("osd-dimensions/" + edge, MPVLib.MpvFormat.MPV_FORMAT_INT64);
        }

        mpv.addObserver(this);
        // load errors only carry a code; the reason is in the log
        mpv.addLogObserver(this);
        mpv.requestLogMessages("warn");
    }

    private void observe(final String property, final int format) {
        if (mpv != null) {
            mpv.observeProperty(property, format);
        }
    }

    @Override
    public void setMediaItems(@NonNull List<MediaItem> items, boolean resetPosition) {
        setMediaItems(items, 0, resetPosition ? C.TIME_UNSET : positionMs);
    }

    @Override
    public void setMediaItems(@NonNull List<MediaItem> items, int startIndex, long startPositionMs) {
        // same file with extra subtitles: add them to the open file, no reload
        if (fileOpened && !items.isEmpty() && !mediaItems.isEmpty()
                && sameSource(mediaItems.get(0), items.get(0))) {
            mediaItems.clear();
            mediaItems.addAll(items);
            final MediaItem.LocalConfiguration local = items.get(0).localConfiguration;
            if (local != null) {
                for (final MediaItem.SubtitleConfiguration subtitle : local.subtitleConfigurations) {
                    if (addedSubtitles.contains(subtitle.uri.toString()) || isPending(subtitle.uri)) {
                        continue;
                    }
                    // behind any still going in after ready, to keep the order
                    if (pendingSubtitles.isEmpty()) {
                        addSubtitleConfiguration(subtitle);
                    } else {
                        pendingSubtitles.add(subtitle);
                    }
                }
            }
            announceMediaMetadata();
            return;
        }

        mediaItems.clear();
        mediaItems.addAll(items);

        pendingStartPositionMs = startPositionMs;
        openingAtMs = startPositionMs != C.TIME_UNSET && startPositionMs > 0
                ? startPositionMs : C.TIME_UNSET;
        updateTimeline();
        announceMediaMetadata();
    }

    private static boolean sameSource(final MediaItem a, final MediaItem b) {
        return a.localConfiguration != null && b.localConfiguration != null
                && a.localConfiguration.uri.equals(b.localConfiguration.uri);
    }

    private final java.util.Set<String> addedSubtitles = new java.util.HashSet<>();

    private long pendingStartPositionMs = C.TIME_UNSET;

    // reported as the position until mpv reports a time, as Media3 does
    private long openingAtMs = C.TIME_UNSET;

    @Override
    public void prepare() {
        if (mpv == null || mediaItems.isEmpty()) {
            return;
        }
        // starting to play asks for the sound, as Media3 does; during a call the film waits paused
        if (playWhenReady && !takeAudioFocus()) {
            applyPlayWhenReady(false);
        }
        error = null;
        fileOpened = false;
        firstDurationMs = C.TIME_UNSET;
        durationGrows = false;
        hlsPlaylist = HlsPlaylist.NONE;
        hlsQualities = java.util.Collections.emptyList();
        nativeHls = false;
        renderedFirstFrame = false;
        setPlaybackState(Player.STATE_BUFFERING);

        // loading before the surface exists makes mpv play audio only
        if (surface == null) {
            loadWhenSurfaceReady = true;
            return;
        }
        load();
    }

    // sub-add before FILE_LOADED is lost, so sidecar subtitles wait here
    private final List<MediaItem.SubtitleConfiguration> pendingSubtitles = new ArrayList<>();

    // each sub-add blocks while playing, so the rest go in after ready, one per message
    private static final int SUBTITLES_BEFORE_READY = 3;

    private final Runnable addNextSubtitle = new Runnable() {
        @Override
        public void run() {
            if (released || mpv == null || pendingSubtitles.isEmpty()) {
                return;
            }
            addSubtitleConfiguration(pendingSubtitles.remove(0));
            if (!pendingSubtitles.isEmpty()) {
                handler.post(this);
            }
        }
    };

    public boolean isAddingSubtitles() {
        return fileOpened && !pendingSubtitles.isEmpty();
    }

    public void restoreAutomaticSubtitles() {
        set("sid", "auto");
    }

    private boolean isPending(final android.net.Uri uri) {
        for (final MediaItem.SubtitleConfiguration subtitle : pendingSubtitles) {
            if (subtitle.uri.equals(uri)) {
                return true;
            }
        }
        return false;
    }

    // one rebuild per burst of adds; one per add grows with the square of the count
    private final Runnable tracksChanged = this::updateTracks;
    // a read already waiting will see the latest tracks, so another is not queued
    private final java.util.concurrent.atomic.AtomicBoolean tracksQueued =
            new java.util.concurrent.atomic.AtomicBoolean();

    private void addPendingSubtitles() {
        if (mpv == null || pendingSubtitles.isEmpty()) {
            return;
        }
        for (final MediaItem.SubtitleConfiguration subtitle : pendingSubtitles) {
            addSubtitleConfiguration(subtitle);
        }
        pendingSubtitles.clear();
    }

    // language must go with sub-add; track-list is read-only afterwards
    private void addSubtitleConfiguration(final MediaItem.SubtitleConfiguration subtitle) {
        final boolean select = (subtitle.selectionFlags & C.SELECTION_FLAG_DEFAULT) != 0
                && !trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT);
        final String flag = select ? "select" : "auto";
        subAdd(subtitle.uri, subtitle.label, subtitle.language, flag);
    }

    private void load() {
        loadWhenSurfaceReady = false;
        if (mpv == null || mediaItems.isEmpty()) {
            return;
        }
        final MediaItem item = mediaItems.get(0);
        if (item.localConfiguration == null) {
            return;
        }
        companionAudio = item.localConfiguration.tag instanceof com.brouken.player.ytdlp.WebVideo.Choice
                ? ((com.brouken.player.ytdlp.WebVideo.Choice) item.localConfiguration.tag).companionAudio() : null;

        // a website video may give mpv a different address than Media3 (its main playlist)
        final boolean web = item.localConfiguration.tag instanceof com.brouken.player.ytdlp.WebVideo.Choice;
        final String uri = web
                ? ((com.brouken.player.ytdlp.WebVideo.Choice) item.localConfiguration.tag).mpvUrl()
                : item.localConfiguration.uri.toString();
        fileOpened = false;
        handler.removeCallbacks(openFailure);
        streamUri = android.net.Uri.parse(uri);
        checkingLiveEnd = false;
        livePlaylistFinished = false;
        handler.removeCallbacks(addNextSubtitle);
        addedSubtitles.clear();
        clearSeek();
        synchronized (complaints) {
            complaints.setLength(0);
        }

        // per-file start option; the global `start` property would stick
        final long startMs = pendingStartPositionMs;
        pendingStartPositionMs = C.TIME_UNSET;
        final List<String> fileOptions = new ArrayList<>();
        // a website's separate audio stream, and YouTube's fast piece size
        if (item.localConfiguration.tag instanceof com.brouken.player.ytdlp.WebVideo.Choice) {
            fileOptions.addAll(((com.brouken.player.ytdlp.WebVideo.Choice) item.localConfiguration.tag)
                    .mpvOptions());
        }
        final long requestedBitrate = hlsBitrate;
        final int generation = ++loadGeneration;
        openingRead = false;
        cacheSpeed = -1;
        forwardCacheBytes = 0;
        // pause before loadfile, as the file starts playing once opened
        final boolean pause = !playWhenReady;
        final android.net.Uri address = streamUri;
        onWorker(lib -> {
            // mpv can treat an untyped HLS response as a list of separate tracks instead of one stream.
            final List<HlsQuality> qualities = new ArrayList<>();
            final HlsPlaylist found = !web && network && needsHlsProbe(address)
                    ? readHlsPlaylist(address, qualities) : HlsPlaylist.NONE;
            if (released || generation != loadGeneration) return;
            hlsPlaylist = found;
            hlsQualities = java.util.Collections.unmodifiableList(qualities);
            if (!web && requestedBitrate > 0 && qualities.stream().anyMatch(quality -> quality.bitrate == requestedBitrate)) {
                fileOptions.add("hls-bitrate=" + requestedBitrate);
            }
            final String name = address.getLastPathSegment();
            if (found != HlsPlaylist.NONE && (name == null || !name.toLowerCase(java.util.Locale.ROOT).endsWith(".m3u8"))) {
                fileOptions.add("demuxer=lavf");
                fileOptions.add("demuxer-lavf-format=hls");
            }
            if (found != HlsPlaylist.LIVE && startMs != C.TIME_UNSET && startMs > 0) {
                fileOptions.add("start=" + (startMs / 1000.0));
            }
            final String[] loadfile = fileOptions.isEmpty() ? new String[]{"loadfile", uri}
                    : new String[]{"loadfile", uri, "replace", "-1", android.text.TextUtils.join(",", fileOptions)};
            lib.setPropertyBoolean(PROP_PAUSE, pause);
            lib.command(loadfile);
        });

        pendingSubtitles.clear();
        pendingSubtitles.addAll(item.localConfiguration.subtitleConfigurations);
    }

    private static boolean needsHlsProbe(android.net.Uri address) {
        if (!"http".equalsIgnoreCase(address.getScheme()) && !"https".equalsIgnoreCase(address.getScheme())) {
            return false;
        }
        final String name = address.getLastPathSegment();
        return name == null || !name.matches("(?i).*\\.(mpd|mp4|mkv|mov|webm|m4v|avi|ts|m2ts|mpg|mpeg|vob|flv|mp3|m4a|aac|wav|flac|ogg|opus|ac3|eac3)$");
    }

    private HlsPlaylist readHlsPlaylist(android.net.Uri uri, @Nullable List<HlsQuality> qualities) {
        final okhttp3.OkHttpClient client = com.brouken.player.online.Http.client().newBuilder()
                .followRedirects(false).followSslRedirects(false)
                .callTimeout(3, java.util.concurrent.TimeUnit.SECONDS).build();
        HlsPlaylist found = HlsPlaylist.NONE;
        try {
            final okhttp3.Request.Builder request = new okhttp3.Request.Builder().url(uri.toString());
            for (java.util.Map.Entry<String, String> header : streamHeaders.entrySet()) {
                request.header(header.getKey(), header.getValue());
            }
            request.removeHeader("Range");
            try (okhttp3.Response response = client.newCall(request.build()).execute()) {
                if (!response.isSuccessful() || response.body() == null) return found;
                final byte[] bytes = new byte[11];
                final java.io.InputStream input = response.body().byteStream();
                int length = 0;
                while (length < bytes.length) {
                    final int count = input.read(bytes, length, bytes.length - length);
                    if (count < 0) break;
                    length += count;
                    if (com.brouken.player.ManifestExtractorsFactory.hasHlsHeader(bytes, length)) {
                        found = HlsPlaylist.UNKNOWN;
                        break;
                    }
                }
                if (found == HlsPlaylist.UNKNOWN) {
                    final java.io.ByteArrayOutputStream playlist = new java.io.ByteArrayOutputStream();
                    playlist.write(bytes, 0, length);
                    final byte[] buffer = new byte[4096];
                    while (playlist.size() < 64 * 1024) {
                        final int count = input.read(buffer);
                        if (count < 0) {
                            final String text = new String(playlist.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                            if (qualities != null) qualities.addAll(parseHlsQualities(text));
                            if (text.contains("#EXT-X-ENDLIST") || text.contains("#EXT-X-PLAYLIST-TYPE:VOD")) {
                                return HlsPlaylist.VOD;
                            }
                            if (text.contains("#EXTINF:")) return HlsPlaylist.LIVE;
                            break;
                        }
                        playlist.write(buffer, 0, count);
                    }
                }
            }
        } catch (java.io.IOException | IllegalArgumentException unavailable) {
            return found;
        }
        return found;
    }

    private static final java.util.regex.Pattern HLS_RESOLUTION =
            java.util.regex.Pattern.compile("(?:^|,)\\s*RESOLUTION=\\d+x(\\d+)(?:,|$)");
    private static final java.util.regex.Pattern HLS_BANDWIDTH =
            java.util.regex.Pattern.compile("(?:^|,)\\s*BANDWIDTH=(\\d+)(?:,|$)");

    static List<HlsQuality> parseHlsQualities(String playlist) {
        final String tag = "#EXT-X-STREAM-INF:";
        final java.util.Map<Integer, HlsQuality> byHeight = new java.util.TreeMap<>();
        for (String line : playlist.split("\\r?\\n")) {
            if (!line.startsWith(tag)) continue;
            final String attributes = line.substring(tag.length()).trim();
            final java.util.regex.Matcher resolution = HLS_RESOLUTION.matcher(attributes);
            final java.util.regex.Matcher bandwidth = HLS_BANDWIDTH.matcher(attributes);
            if (!resolution.find() || !bandwidth.find()) continue;
            try {
                final int height = Integer.parseInt(resolution.group(1));
                final long bitrate = Long.parseLong(bandwidth.group(1));
                if (height <= 0 || bitrate <= 0) continue;
                final HlsQuality existing = byHeight.get(height);
                if (existing == null || existing.bitrate < bitrate) byHeight.put(height, new HlsQuality(height, bitrate));
            } catch (NumberFormatException ignored) {
            }
        }
        final java.util.Map<Long, HlsQuality> byBitrate = new java.util.LinkedHashMap<>();
        for (HlsQuality quality : byHeight.values()) byBitrate.put(quality.bitrate, quality);
        return new ArrayList<>(byBitrate.values());
    }

    @Override
    public void setPlayWhenReady(boolean playWhenReady) {
        if (released) {
            return;
        }
        // a pause during a short interruption is the user's: the film stays paused after it
        if (!playWhenReady && pausedForFocus) {
            pausedForFocus = false;
            dropAudioFocus();
            return;
        }
        if (this.playWhenReady == playWhenReady) {
            return;
        }
        // during a call or another app's music Android says no, and the film stays paused
        if (playWhenReady && !takeAudioFocus()) {
            return;
        }
        if (!playWhenReady && !pausedForFocus) {
            dropAudioFocus();
        }
        applyPlayWhenReady(playWhenReady);
    }

    private void applyPlayWhenReady(final boolean playWhenReady) {
        if (this.playWhenReady == playWhenReady) {
            return;
        }
        this.playWhenReady = playWhenReady;
        updateStayAwake();
        // while holding, the pause state is applied on landing (see hold)
        if (mpv != null && !holding) {
            mpv.setPropertyBoolean(PROP_PAUSE, !playWhenReady);
        }
        listeners.queueEvent(Player.EVENT_PLAY_WHEN_READY_CHANGED, listener ->
                listener.onPlayWhenReadyChanged(playWhenReady,
                        Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST));
        updateIsPlaying();
        listeners.flushEvents();
    }

    @Override
    public boolean getPlayWhenReady() {
        return playWhenReady;
    }

    @Override
    public void stop() {
        onWorker(lib -> lib.command(new String[]{"stop"}));
        setPlaybackState(Player.STATE_IDLE);
    }

    @Override
    public void release() {
        release(null);
    }

    public boolean usesExperimentalEngine() {
        return experimentalEngine;
    }

    private final boolean experimentalStartupFallback;

    public boolean usedBundledEngineAtStartup() {
        return experimentalStartupFallback;
    }


    public void release(@Nullable final Runnable onClosed) {
        if (experimentalEngine) MpvHdrEngine.ready(context);
        if (released) {
            return;
        }
        released = true;
        dropAudioFocus();
        stayAwake(false);
        handler.removeCallbacksAndMessages(null);
        seekAfterOpenMs = C.TIME_UNSET;
        pictureListener = null;
        setHandleAudioBecomingNoisy(false);
        if (mpv != null) {
            final boolean hadPicture = surface != null && renderedFirstFrame;
            final java.util.concurrent.CountDownLatch detached = new java.util.concurrent.CountDownLatch(1);
            mpv.removeObserver(this);
            if (surfaceHolder != null) {
                surfaceHolder.removeCallback(surfaceCallback);
                surfaceHolder = null;
            }
            surface = null;
            // destroy waits for mpv to stop, up to the network timeout on a stalled stream
            final MpvBackend closing = mpv;
            mpv = null;
            // Finish all native calls before destroy can free this handle.
            worker.execute(() -> {
                try {
                    detachNativeSurface(closing);
                } catch (Throwable ignored) {
                } finally {
                    detached.countDown();
                }
                try {
                    closing.setPropertyBoolean(PROP_PAUSE, true);
                    closing.setPropertyBoolean("mute", true);
                } catch (Throwable ignored) {
                }
                TEARDOWN.execute(() -> {
                    try {
                        closing.destroy();
                    } catch (Throwable e) {
                        Log.w(TAG, "mpv did not close cleanly", e);
                    } finally {
                        if (onClosed != null) new Handler(Looper.getMainLooper()).post(onClosed);
                    }
                });
            });
            if (hadPicture) awaitSurfaceDetach(detached);
        } else if (onClosed != null) {
            new Handler(Looper.getMainLooper()).post(onClosed);
        }
        worker.shutdown();
        listeners.release();
    }

    // one at a time, so a quick reopen never has two cores closing at once
    private static final java.util.concurrent.ExecutorService TEARDOWN =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                final Thread thread = new Thread(runnable, "mpv-teardown");
                thread.setDaemon(true);
                return thread;
            });

    @Override
    protected void seekTo(int mediaItemIndex, long positionMs, int seekCommand,
                          boolean isRepeatingCurrentItem) {
        if (mpv == null) {
            return;
        }
        final long target = positionMs == C.TIME_UNSET ? 0 : Math.max(0, positionMs);
        final long from = this.positionMs;

        // a failed reconnect mid-seek can append the old target's data to the cache
        final boolean held = network && isCached(target);
        if (network && seekPending && seekTargetUncached && !held
                && Math.abs(target - seekTargetMs) > 1_000) {
            Log.i(TAG, "seek during an uncached seek: dropping the cache first");
            mpv.command(new String[]{"drop-buffers"});
        }
        if (target != seekTargetMs) {
            seekRetries = 0;
        }
        endHold();
        seekTargetUncached = network && !held;
        sendSeek(target, keyframeSeeking ? "absolute+keyframes" : "absolute");

        final Player.PositionInfo oldPosition = positionInfo(from);
        final Player.PositionInfo newPosition = positionInfo(target);
        listeners.sendEvent(Player.EVENT_POSITION_DISCONTINUITY, listener ->
                listener.onPositionDiscontinuity(oldPosition, newPosition,
                        Player.DISCONTINUITY_REASON_SEEK));
    }

    // buffering until mpv lands, as Media3 does; the timeline drag relies on it
    private void sendSeek(final long targetMs, final String mode) {
        if (mpv == null) {
            return;
        }
        // a seek leaves the end; mpv says so too, but only after the seek's own events
        atEnd = false;
        positionMs = targetMs;
        // a keyframe seek may land either side of the target
        guard.anchor(targetMs, LANDING_TOLERANCE_MS);
        if (!fileOpened) {
            // mpv refuses seeks before the file is open; sent on FILE_LOADED
            seekAfterOpenMs = targetMs;
            openingAtMs = targetMs;
            return;
        }
        // a newer seek wins over one still waiting for the tracks to be read
        seekAfterOpenMs = C.TIME_UNSET;
        seekPending = true;
        seekTargetMs = targetMs;
        seekIssuedAtNs = System.nanoTime();
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "seek " + targetMs + " " + mode);
        }
        mpv.command(new String[]{"seek", String.valueOf(targetMs / 1000.0), mode});
        if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
            setPlaybackState(Player.STATE_BUFFERING);
        }
        handler.removeCallbacks(seekWatchdog);
        handler.postDelayed(seekWatchdog, SEEK_WATCHDOG_MS);
    }

    private long seekAfterOpenMs = C.TIME_UNSET;

    // a refused seek never restarts playback, so poll mpv's "seeking" instead
    private static final long SEEK_WATCHDOG_MS = 1_000;
    private final Runnable seekWatchdog = new Runnable() {
        @Override
        public void run() {
            if (!seekPending || mpv == null) {
                return;
            }
            final Boolean seeking = mpv.getPropertyBoolean("seeking");
            if (seeking != null && !seeking && !isBuffering) {
                if (landedWrong()) {
                    return;
                }
                seekPending = false;
                final Double now = mpv.getPropertyDouble(PROP_TIME_POS);
                if (now != null) {
                    positionMs = (long) (now * 1000);
                }
                landed();
                if (playbackState == Player.STATE_BUFFERING) {
                    setPlaybackState(Player.STATE_READY);
                }
                return;
            }
            handler.postDelayed(this, SEEK_WATCHDOG_MS);
        }
    };

    private void clearSeek() {
        seekPending = false;
        seekTargetMs = C.TIME_UNSET;
        seekTargetUncached = false;
        seekRetries = 0;
        seekAfterOpenMs = C.TIME_UNSET;
        handler.removeCallbacks(seekWatchdog);
        endHold();
        guard.reset();
    }

    private boolean isCached(final long positionMs) {
        if (mpv == null) {
            return false;
        }
        try {
            final String state = mpv.getPropertyString("demuxer-cache-state");
            if (state == null || state.isEmpty()) {
                return false;
            }
            final org.json.JSONArray ranges =
                    new org.json.JSONObject(state).optJSONArray("seekable-ranges");
            if (ranges == null) {
                return false;
            }
            final double seconds = positionMs / 1000.0;
            for (int i = 0; i < ranges.length(); i++) {
                final org.json.JSONObject range = ranges.optJSONObject(i);
                if (range != null && seconds >= range.optDouble("start", Double.NaN)
                        && seconds <= range.optDouble("end", Double.NaN)) {
                    return true;
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "could not read the cache state: " + e);
        }
        return false;
    }

    // a failed reconnect lands the seek elsewhere; generous for keyframe seeks
    private static final long LANDING_TOLERANCE_MS = 15_000;

    private boolean landedWrong() {
        if (!network || mpv == null || seekTargetMs == C.TIME_UNSET) {
            return false;
        }
        final Double landed = mpv.getPropertyDouble(PROP_TIME_POS);
        if (landed == null) {
            return false;
        }
        final long landedMs = (long) (landed * 1000);
        if (Math.abs(landedMs - seekTargetMs) <= LANDING_TOLERANCE_MS) {
            return false;
        }
        seekRetries++;
        final long delay = seekRetries == 1 ? 0
                : Math.min(MAX_RETRY_DELAY_MS, 1_000L << Math.min(seekRetries - 2, 3));
        Log.w(TAG, "seek to " + seekTargetMs + " landed at " + landedMs + " (try "
                + seekRetries + "): held there, asking again in " + delay + "ms");
        hold();
        positionMs = seekTargetMs;
        if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
            setPlaybackState(Player.STATE_BUFFERING);
        }
        handler.removeCallbacks(landingRetry);
        handler.postDelayed(landingRetry, delay);
        return true;
    }

    private static final long MAX_RETRY_DELAY_MS = 8_000;
    private boolean holding;
    private final Runnable landingRetry = () -> {
        if (!holding || mpv == null || seekTargetMs == C.TIME_UNSET) {
            return;
        }
        mpv.command(new String[]{"drop-buffers"});
        seekTargetUncached = true;
        sendSeek(seekTargetMs, "absolute+exact");
    };

    // pauses mpv without changing playWhenReady
    private void hold() {
        if (!holding && mpv != null) {
            holding = true;
            mpv.setPropertyBoolean(PROP_PAUSE, true);
        }
    }

    private void endHold() {
        handler.removeCallbacks(landingRetry);
        if (holding) {
            holding = false;
            if (mpv != null) {
                mpv.setPropertyBoolean(PROP_PAUSE, !playWhenReady);
            }
        }
    }

    private void landed() {
        seekRetries = 0;
        endHold();
        guard.anchor(positionMs, SeamGuard.JUMP_MS);
    }

    // an unrequested forward jump means a badly joined cache; a repeat one is in the file
    private final SeamGuard guard = new SeamGuard();

    private final class SeamGuard {
        static final long JUMP_MS = 8_000;
        private long lastPositionMs = -1;
        private long lastAtMs;
        private long slackMs = JUMP_MS;
        private long lastSeamFromMs = -1;

        void reset() {
            lastPositionMs = -1;
        }

        void anchor(final long positionMs, final long slack) {
            lastPositionMs = positionMs;
            lastAtMs = android.os.SystemClock.elapsedRealtime();
            slackMs = slack;
        }

        // true when a jump was handled and the new position should be ignored
        boolean check(final long newPositionMs) {
            final long now = android.os.SystemClock.elapsedRealtime();
            final long previous = lastPositionMs;
            final long previousAt = lastAtMs;
            final long slack = slackMs;
            lastPositionMs = newPositionMs;
            lastAtMs = now;
            slackMs = JUMP_MS;
            if (!network || previous < 0) {
                return false;
            }
            final long elapsed = now - previousAt;
            final long expected = previous
                    + (long) (elapsed * Math.max(1f, playbackParameters.speed));
            if (newPositionMs - expected < slack) {
                return false;
            }
            if (lastSeamFromMs >= 0 && Math.abs(previous - lastSeamFromMs) < 3_000) {
                Log.w(TAG, "the file itself jumps from " + previous + " to " + newPositionMs);
                return false;
            }
            lastSeamFromMs = previous;
            Log.w(TAG, "unrequested jump from " + previous + " to " + newPositionMs
                    + ": the cache was joined wrong; refetching from " + previous);
            mpv.command(new String[]{"drop-buffers"});
            seekRetries = 0;
            seekTargetUncached = true;
            sendSeek(previous, "absolute+exact");
            return true;
        }
    }

    private boolean keyframeSeeking;

    public void setKeyframeSeeking(final boolean keyframes) {
        keyframeSeeking = keyframes;
    }

    private Player.PositionInfo positionInfo(final long atMs) {
        return new Player.PositionInfo(
                /* windowUid= */ null,
                /* mediaItemIndex= */ 0,
                getCurrentMediaItem(),
                /* periodUid= */ null,
                /* periodIndex= */ 0,
                /* positionMs= */ atMs,
                /* contentPositionMs= */ atMs,
                /* adGroupIndex= */ C.INDEX_UNSET,
                /* adIndexInAdGroup= */ C.INDEX_UNSET);
    }

    @Override
    public void eventProperty(@NonNull String property) {
    }

    @Override
    public void eventProperty(@NonNull String property, long value) {
        onMain(() -> {
            switch (property) {
                case PROP_WIDTH:
                case PROP_HEIGHT:
                    updateVideoSize();
                    break;
                case PROP_TRACK_LIST_COUNT:
                    handler.removeCallbacks(tracksChanged);
                    handler.post(tracksChanged);
                    break;
                default:
                    if (property.startsWith("osd-dimensions/")) {
                        final Runnable listener = pictureListener;
                        if (listener != null) {
                            listener.run();
                        }
                    }
                    break;
            }
        });
    }

    @Override
    public void eventProperty(@NonNull String property, double value) {
        onMain(() -> {
            switch (property) {
                case PROP_TIME_POS:
                    if (seekPending) {
                        break;
                    }
                    final long reported = (long) (value * 1000);
                    if (guard.check(reported)) {
                        break;
                    }
                    positionMs = reported;
                    if (fileOpened) {
                        openingAtMs = C.TIME_UNSET;
                    }
                    break;
                case PROP_DURATION:
                    final long newDuration = value > 0 ? (long) (value * 1000) : C.TIME_UNSET;
                    if (newDuration != C.TIME_UNSET) {
                        if (firstDurationMs == C.TIME_UNSET) {
                            firstDurationMs = newDuration;
                        } else if (newDuration > firstDurationMs + 5_000) {
                            durationGrows = true;
                        }
                    }
                    if (newDuration != durationMs) {
                        durationMs = newDuration;
                        updateTimeline();
                    }
                    break;
                case PROP_DEMUXER_CACHE_TIME:
                    bufferedMs = value > 0 ? (long) (value * 1000) : positionMs;
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    public void eventProperty(@NonNull String property, boolean value) {
        onMain(() -> {
            switch (property) {
                case PROP_PAUSE:
                    // mpv can pause itself (end of file, audio focus); ignore our own hold
                    if (holding) {
                        break;
                    }
                    if (playWhenReady == value) {
                        playWhenReady = !value;
                        // mpv paused itself (the end of the file, a stream that broke off)
                        if (!playWhenReady && !pausedForFocus) {
                            dropAudioFocus();
                        }
                        updateStayAwake();
                        listeners.sendEvent(Player.EVENT_PLAY_WHEN_READY_CHANGED, listener ->
                                listener.onPlayWhenReadyChanged(playWhenReady,
                                        Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE));
                        updateIsPlaying();
                    }
                    break;
                case PROP_EOF:
                    atEnd = value;
                    if (value) {
                        finishPlayback();
                    }
                    break;
                case PROP_CACHE_BUFFERING:
                    isBuffering = value;
                    if (value) {
                        holdLongerAfterStops();
                    }
                    if (value || seekPending) {
                        setPlaybackState(Player.STATE_BUFFERING);
                    } else if (!openingRead) {
                        setPlaybackState(Player.STATE_READY);
                    }
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    public void eventProperty(@NonNull String property, @NonNull String value) {
        onMain(() -> {
            switch (property) {
                case PROP_VID:
                case PROP_AID:
                case PROP_SID:
                    updateTracks();
                    break;
                default:
                    break;
            }
        });
    }

    @Override
    public void event(int eventId) {
        // taken before posting: a restart from before the latest seek is an older seek's
        final long arrivedAtNs = System.nanoTime();
        onMain(() -> {
            if (eventId == MPVLib.MpvEvent.MPV_EVENT_START_FILE
                    || eventId == MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED) {
                handler.removeCallbacks(openFailure);
            }
            if (eventId == MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART
                    && seekPending && arrivedAtNs >= seekIssuedAtNs) {
                if (landedWrong()) {
                    return;
                }
                seekPending = false;
                final Double landedAt = mpv == null ? null : mpv.getPropertyDouble(PROP_TIME_POS);
                if (landedAt != null) {
                    positionMs = (long) (landedAt * 1000);
                    openingAtMs = C.TIME_UNSET;
                }
                landed();
            }
            if (eventId == MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED) {
                fileOpened = true;
                atEnd = false;
                if (pendingSubtitles.size() <= SUBTITLES_BEFORE_READY) {
                    addPendingSubtitles();
                }
                // queued after the sub-adds, so the tracks include them
                openingRead = true;
                final int generation = loadGeneration;
                final String audio = companionAudio;
                onWorker(lib -> {
                    final TrackRead read = openingTracks(lib, audio);
                    final String fileFormat = lib.getPropertyString("file-format");
                    final Integer width = lib.getPropertyInt(PROP_WIDTH);
                    final Integer height = lib.getPropertyInt(PROP_HEIGHT);
                    onMain(() -> {
                        if (generation != loadGeneration) {
                            return;
                        }
                        openingRead = false;
                        nativeHls = "hls".equals(fileFormat);
                        publishTracks(read);
                        applyVideoSize(width, height);
                        if (playbackState != Player.STATE_ENDED && playbackState != Player.STATE_IDLE) {
                            setPlaybackState(Player.STATE_READY);
                        }
                        if (seekAfterOpenMs != C.TIME_UNSET) {
                            final long target = seekAfterOpenMs;
                            seekAfterOpenMs = C.TIME_UNSET;
                            sendSeek(target, keyframeSeeking ? "absolute+keyframes" : "absolute");
                        }
                        if (!pendingSubtitles.isEmpty()) {
                            handler.post(addNextSubtitle);
                        }
                    });
                });
            }
            if (eventId == MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART) {
                if (!isBuffering && !seekPending && !openingRead) {
                    setPlaybackState(Player.STATE_READY);
                }
                notifyFirstFrame();
            } else if (eventId == MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG) {
                updateVideoSize();
                // HDR is known only from the decoded picture
                updateTracks();
                notifyFirstFrame();
            }
        });
    }

    @Override
    public void eventEndFile(final int reason, final int errorCode) {
        if (reason != MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF
                && reason != MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR) {
            return;
        }
        onMain(() -> {
            if (!fileOpened) {
                handler.removeCallbacks(openFailure);
                handler.postDelayed(openFailure, 1_500L);
            } else if (playbackState != Player.STATE_IDLE) {
                finishPlayback();
            }
        });
    }

    // all warnings since loadfile: the real cause is often neither first nor last
    private static final int COMPLAINTS_LIMIT = 4000;
    private final StringBuilder complaints = new StringBuilder();

    @Override
    public void logMessage(final String prefix, final int level, final String text) {
        if (text == null || level > MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN) {
            return;
        }
        if (com.brouken.player.BuildConfig.DEBUG) {
            android.util.Log.w("mpv", prefix + ": " + text.trim());
        }
        synchronized (complaints) {
            if (complaints.length() < COMPLAINTS_LIMIT) {
                complaints.append(text.trim()).append('\n');
            }
        }
    }

    private String complaints() {
        synchronized (complaints) {
            return complaints.toString();
        }
    }

    private final Runnable openFailure = () -> {
        if (!released && !fileOpened) reportFailedToOpen();
    };

    private void reportFailedToOpen() {
        if (error != null) {
            return;
        }
        final String all = complaints();
        final String said = all.toLowerCase();
        final int code;
        if (said.contains("404") || said.contains("not found")) {
            code = PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND;
        } else if (said.contains("403") || said.contains("401") || said.contains("408")
                || said.contains("502") || said.contains("503") || said.contains("504")
                || said.contains("http error")) {
            code = PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS;
        } else if (said.contains("permission denied")) {
            code = PlaybackException.ERROR_CODE_IO_NO_PERMISSION;
        } else if (said.contains("failed to open") || said.contains("connection")
                || said.contains("timed out") || said.contains("resolve")) {
            code = PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED;
        } else if (said.contains("no video or audio streams")
                || said.contains("unrecognized file format")) {
            code = PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED;
        } else {
            code = PlaybackException.ERROR_CODE_IO_UNSPECIFIED;
        }

        error = new PlaybackException(
                all.isEmpty() ? "mpv could not open the file" : all.trim(),
                null,
                code);
        setPlaybackState(Player.STATE_IDLE);
        listeners.sendEvent(Player.EVENT_PLAYER_ERROR,
                listener -> listener.onPlayerError(error));
        listeners.sendEvent(Player.EVENT_PLAYER_ERROR,
                listener -> listener.onPlayerErrorChanged(error));
    }

    private void notifyFirstFrame() {
        if (experimentalEngine) MpvHdrEngine.ready(context);
        // a link that never opened sends these events too, and would count as played
        if (renderedFirstFrame || !fileOpened) {
            return;
        }
        renderedFirstFrame = true;
        listeners.sendEvent(Player.EVENT_RENDERED_FIRST_FRAME, Player.Listener::onRenderedFirstFrame);
    }

    private void setPlaybackState(final int state) {
        if (playbackState == state) {
            return;
        }
        // a late cache or restart event would otherwise undo the end
        if (atEnd && (state == Player.STATE_READY || state == Player.STATE_BUFFERING)) {
            return;
        }
        playbackState = state;
        updateStayAwake();
        listeners.queueEvent(Player.EVENT_PLAYBACK_STATE_CHANGED, listener ->
                listener.onPlaybackStateChanged(state));
        updateIsPlaying();
        listeners.flushEvents();
    }

    private void updateIsPlaying() {
        final boolean playing = isPlaying();
        listeners.queueEvent(Player.EVENT_IS_PLAYING_CHANGED, listener ->
                listener.onIsPlayingChanged(playing));
    }

    private void updateTimeline() {
        listeners.sendEvent(Player.EVENT_TIMELINE_CHANGED, listener ->
                listener.onTimelineChanged(getCurrentTimeline(),
                        Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE));
    }

    private void updateVideoSize() {
        final int generation = loadGeneration;
        onWorker(lib -> {
            final Integer width = lib.getPropertyInt(PROP_WIDTH);
            final Integer height = lib.getPropertyInt(PROP_HEIGHT);
            onMain(() -> {
                if (generation == loadGeneration) {
                    applyVideoSize(width, height);
                }
            });
        });
    }

    private void applyVideoSize(@Nullable final Integer width, @Nullable final Integer height) {
        if (width == null || height == null || width <= 0 || height <= 0) {
            return;
        }
        final VideoSize size = new VideoSize(width, height);
        if (size.equals(videoSize)) {
            return;
        }
        videoSize = size;
        // video params are only known once decoding starts
        updateTracks();
        listeners.sendEvent(Player.EVENT_VIDEO_SIZE_CHANGED, listener ->
                listener.onVideoSizeChanged(size));
    }

    // PlayerView hides the video when it thinks no video track is selected
    private void updateTracks() {
        if (!tracksQueued.compareAndSet(false, true)) {
            return;
        }
        final int generation = loadGeneration;
        if (mpv == null || released) {
            tracksQueued.set(false);
            return;
        }
        onWorker(reader -> {
            tracksQueued.set(false);
            final TrackRead read = readTracks(reader);
            onMain(() -> {
                if (generation == loadGeneration && read != null) {
                    publishTracks(read);
                }
            });
        });
    }

    @Nullable private String companionAudio;

    @Nullable
    private TrackRead openingTracks(final MpvBackend lib, @Nullable final String audio) {
        final TrackRead read = readTracks(lib);
        if (audio == null || read == null) return read;
        for (TrackInfo track : read.found) {
            if ("audio".equals(track.type)) return read;
        }
        lib.command(new String[]{"audio-add", audio, "select"});
        return readTracks(lib);
    }

    private static final class TrackRead {
        String gamma;
        List<TrackInfo> found;
    }

    // on the worker only: every get waits while mpv is busy
    @Nullable
    private TrackRead readTracks(final MpvBackend mpv) {
        final Integer count = mpv.getPropertyInt("track-list/count");
        if (count == null || count <= 0) {
            return null;
        }

        final String gamma = mpv.getPropertyString("video-params/gamma");

        final Integer currentVideo = currentTrackId(mpv, "video", "vid");
        final Integer currentAudio = currentTrackId(mpv, "audio", "aid");
        final Integer currentSub = currentTrackId(mpv, "sub", "sid");

        final boolean preferOriginal = Prefs.TRACK_ORIGINAL.equals(
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                        .getString("languageAudio", Prefs.TRACK_DEVICE));
        final List<TrackInfo> found = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            final String type = mpv.getPropertyString("track-list/" + i + "/type");
            if (type == null || (!type.equals("video") && !type.equals("audio")
                    && !type.equals("sub"))) {
                continue;
            }
            final TrackInfo info = new TrackInfo();
            info.index = i;
            info.type = type;
            info.title = mpv.getPropertyString("track-list/" + i + "/title");
            info.language = mpv.getPropertyString("track-list/" + i + "/lang");
            info.id = mpv.getPropertyInt("track-list/" + i + "/id");
            info.external = type.equals("sub") && isTrue(mpv.getPropertyBoolean("track-list/" + i + "/external"));

            info.codec = mpv.getPropertyString("track-list/" + i + "/codec");
            info.profile = mpv.getPropertyString("track-list/" + i + "/codec-profile");
            info.dolbyVisionProfile = mpv.getPropertyInt("track-list/" + i + "/dolby-vision-profile");
            info.channels = mpv.getPropertyInt("track-list/" + i + "/demux-channel-count");
            info.sampleRate = mpv.getPropertyInt("track-list/" + i + "/demux-samplerate");
            info.fps = mpv.getPropertyDouble("track-list/" + i + "/demux-fps");
            info.width = mpv.getPropertyInt("track-list/" + i + "/demux-w");
            info.height = mpv.getPropertyInt("track-list/" + i + "/demux-h");
            info.isDefault = isTrue(mpv.getPropertyBoolean("track-list/" + i + "/default"));
            info.forced = isTrue(mpv.getPropertyBoolean("track-list/" + i + "/forced"));
            if (preferOriginal && type.equals("audio")) {
                info.original = isTrue(mpv.getPropertyBoolean("track-list/" + i + "/original"));
            }
            info.hearingImpaired =
                    isTrue(mpv.getPropertyBoolean("track-list/" + i + "/hearing-impaired"));
            info.visualImpaired =
                    isTrue(mpv.getPropertyBoolean("track-list/" + i + "/visual-impaired"));

            final Integer current = type.equals("video") ? currentVideo
                    : type.equals("audio") ? currentAudio : currentSub;
            if (current != null && info.id != null) {
                info.selected = current.equals(info.id);
            } else {
                final Boolean flagged =
                        mpv.getPropertyBoolean("track-list/" + i + "/selected");
                info.selected = flagged != null && flagged;
            }
            found.add(info);
        }

        ensureOneSelected(mpv, found, "video", "vid");
        ensureOneSelected(mpv, found, "audio", "aid");

        final TrackRead read = new TrackRead();
        read.gamma = gamma;
        read.found = found;
        return read;
    }

    private void publishTracks(@Nullable final TrackRead read) {
        if (read == null) {
            return;
        }
        final String gamma = read.gamma;
        final ImmutableList.Builder<Tracks.Group> groups = ImmutableList.builder();
        for (final TrackInfo info : read.found) {
            String mime = MpvCodecs.mimeFor(info.type, info.codec);
            if (mime == null) {
                switch (info.type) {
                    case "video":
                        mime = androidx.media3.common.MimeTypes.BASE_TYPE_VIDEO + "/unknown";
                        break;
                    case "audio":
                        mime = androidx.media3.common.MimeTypes.BASE_TYPE_AUDIO + "/unknown";
                        break;
                    default:
                        mime = androidx.media3.common.MimeTypes.BASE_TYPE_TEXT + "/unknown";
                        break;
                }
            }

            int selectionFlags = 0;
            if (info.isDefault) {
                selectionFlags |= C.SELECTION_FLAG_DEFAULT;
            }
            if (info.forced) {
                selectionFlags |= C.SELECTION_FLAG_FORCED;
            }

            int roleFlags = info.original ? C.ROLE_FLAG_MAIN : 0;
            if (info.hearingImpaired) {
                roleFlags |= C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND;
            }
            if (info.visualImpaired) {
                roleFlags |= C.ROLE_FLAG_DESCRIBES_VIDEO;
            }
            if (info.external) {
                roleFlags |= C.ROLE_FLAG_SUPPLEMENTARY;
            }

            final Format.Builder builder = new Format.Builder()
                    .setId(info.id == null ? String.valueOf(info.index) : String.valueOf(info.id))
                    .setSampleMimeType(mime)
                    .setLanguage(info.language)
                    .setLabel(info.title)
                    .setSelectionFlags(selectionFlags)
                    .setRoleFlags(roleFlags);
            if (info.codec != null && !info.codec.isEmpty()) {
                builder.setCodecs(codecString(info, MpvCodecs.mimeFor(info.type, info.codec) != null));
            }
            if (info.channels != null && info.channels > 0) {
                builder.setChannelCount(info.channels);
            }
            if (info.sampleRate != null && info.sampleRate > 0) {
                builder.setSampleRate(info.sampleRate);
            }
            if (info.width != null && info.width > 0 && info.height != null && info.height > 0) {
                builder.setWidth(info.width).setHeight(info.height);
            }
            if (info.fps != null && info.fps > 0) {
                builder.setFrameRate(info.fps.floatValue());
            }
            if ("video".equals(info.type) && gamma != null) {
                final int transfer = "pq".equals(gamma) ? C.COLOR_TRANSFER_ST2084
                        : "hlg".equals(gamma) ? C.COLOR_TRANSFER_HLG
                        : Format.NO_VALUE;
                if (transfer != Format.NO_VALUE) {
                    builder.setColorInfo(new androidx.media3.common.ColorInfo.Builder()
                            .setColorTransfer(transfer)
                            .build());
                }
            }
            final Format format = builder.build();
            final TrackGroup group = new TrackGroup(String.valueOf(info.index), format);
            groups.add(new Tracks.Group(group, false, new int[]{C.FORMAT_HANDLED},
                    new boolean[]{info.selected}));
        }

        final Tracks built = new Tracks(groups.build());
        if (built.equals(tracks)) {
            return;
        }
        tracks = built;
        listeners.sendEvent(Player.EVENT_TRACKS_CHANGED, listener ->
                listener.onTracksChanged(built));
    }

    // the profile or a Dolby Vision code; the mime type stays the base codec
    private static String codecString(final TrackInfo info, final boolean known) {
        if ("video".equals(info.type) && info.dolbyVisionProfile != null && info.dolbyVisionProfile > 0) {
            final String base = "h264".equals(info.codec) ? "dvav"
                    : "av1".equals(info.codec) ? "dav1" : "dvhe";
            return String.format(java.util.Locale.US, "%s.%02d", base, info.dolbyVisionProfile);
        }
        if (known && !"sub".equals(info.type) && info.profile != null && !info.profile.isEmpty()) {
            return info.profile;
        }
        return info.codec;
    }

    private static final class TrackInfo {
        int index;
        String type;
        String title;
        String language;
        String codec;
        String profile;
        Integer dolbyVisionProfile;
        Integer id;
        Integer channels;
        Integer sampleRate;
        Double fps;
        Integer width;
        Integer height;
        boolean isDefault;
        boolean original;
        boolean forced;
        boolean hearingImpaired;
        boolean visualImpaired;
        boolean selected;
        boolean external;
    }

    private static boolean isTrue(final Boolean value) {
        return value != null && value;
    }

    @Nullable
    // vid/aid/sid read "auto" while the file is opening; current-tracks is what plays
    private static Integer currentTrackId(final MpvBackend mpv, final String type, final String property) {
        final Integer current = mpv.getPropertyInt("current-tracks/" + type + "/id");
        if (current != null) {
            return current;
        }
        return mpv.getPropertyInt(property);
    }

    // mpv may not report the playing track as selected yet
    private static void ensureOneSelected(final MpvBackend mpv, final List<TrackInfo> found,
                                          final String type, final String property) {
        TrackInfo first = null;
        for (final TrackInfo info : found) {
            if (!info.type.equals(type)) {
                continue;
            }
            if (info.selected) {
                return;
            }
            if (first == null) {
                first = info;
            }
        }
        if (first == null) {
            return;
        }
        // "no" means the track type was turned off
        if ("no".equals(mpv.getPropertyString(property))) {
            return;
        }
        first.selected = true;
    }

    @Override
    public void setVideoSurface(@Nullable Surface surface) {
        detachSurface();
        this.surface = surface;
        if (surface != null && mpv != null) {
            onWorker(lib -> {
                if (surface.isValid()) {
                    lib.attachSurface(surface);
                    lib.setOptionString("force-window", "yes");
                    lib.setOptionString("vo", videoOutput);
                }
            });
            if (loadWhenSurfaceReady) {
                load();
            }
        }
    }

    @Override
    public void setVideoSurfaceHolder(@Nullable SurfaceHolder holder) {
        if (holder == null) {
            clearVideoSurface();
            return;
        }
        surfaceHolder = holder;
        holder.addCallback(surfaceCallback);
        if (holder.getSurface() != null && holder.getSurface().isValid()) {
            setVideoSurface(holder.getSurface());
        }
    }

    private final SurfaceHolder.Callback surfaceCallback = new SurfaceHolder.Callback() {
        @Override
        public void surfaceCreated(@NonNull SurfaceHolder holder) {
            setVideoSurface(holder.getSurface());
        }

        @Override
        public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int width, int height) {
            set("android-surface-size", width + "x" + height);
        }

        @Override
        public void surfaceDestroyed(@NonNull SurfaceHolder holder) {
            detachSurface();
        }
    };

    private static void awaitSurfaceDetach(java.util.concurrent.CountDownLatch detached) {
        try {
            // Give the renderer a chance to stop swapping buffers before Android destroys the surface.
            detached.await(150, java.util.concurrent.TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private void detachSurface() {
        if (surface != null && mpv != null && !released) {
            final java.util.concurrent.CountDownLatch detached = new java.util.concurrent.CountDownLatch(1);
            onWorker(lib -> {
                try {
                    detachNativeSurface(lib);
                } finally {
                    detached.countDown();
                }
            });
            if (renderedFirstFrame) awaitSurfaceDetach(detached);
        }
        surface = null;
    }

    private static void detachNativeSurface(final MpvBackend lib) {
        lib.setOptionString("vo", "null");
        lib.setOptionString("force-window", "no");
        lib.detachSurface();
    }

    @Override
    public void setVideoSurfaceView(@Nullable SurfaceView surfaceView) {
        setVideoSurfaceHolder(surfaceView == null ? null : surfaceView.getHolder());
    }

    @Override
    public void clearVideoSurfaceView(@Nullable SurfaceView surfaceView) {
        clearVideoSurface();
    }

    @Override
    public void setVideoTextureView(@Nullable TextureView textureView) {
        // not supported, mpv needs a SurfaceView
        clearVideoSurface();
    }

    @Override
    public void clearVideoTextureView(@Nullable TextureView textureView) {
        clearVideoSurface();
    }

    @Override
    public void clearVideoSurface() {
        if (surfaceHolder != null) {
            surfaceHolder.removeCallback(surfaceCallback);
            surfaceHolder = null;
        }
        detachSurface();
    }

    @Override
    public void clearVideoSurface(@Nullable Surface surface) {
        if (surface == this.surface) {
            clearVideoSurface();
        }
    }

    @Override
    public void clearVideoSurfaceHolder(@Nullable SurfaceHolder holder) {
        if (holder == surfaceHolder) {
            clearVideoSurface();
        }
    }

    @NonNull
    @Override
    public Looper getApplicationLooper() {
        return Looper.getMainLooper();
    }

    @Override
    public void addListener(@NonNull Player.Listener listener) {
        listeners.add(listener);
    }

    @Override
    public void removeListener(@NonNull Player.Listener listener) {
        listeners.remove(listener);
    }

    @Override
    public int getPlaybackState() {
        return playbackState;
    }

    @Override
    public int getPlaybackSuppressionReason() {
        return Player.PLAYBACK_SUPPRESSION_REASON_NONE;
    }

    @Nullable
    @Override
    public PlaybackException getPlayerError() {
        return error;
    }

    @Override
    public void setRepeatMode(int repeatMode) {
        this.repeatMode = repeatMode;
        applyLoop();
        listeners.sendEvent(Player.EVENT_REPEAT_MODE_CHANGED, listener ->
                listener.onRepeatModeChanged(repeatMode));
    }

    // frames thrown away for being late, by the decoder or the screen; -1 when mpv cannot say
    public int droppedFrames() {
        if (mpv == null) {
            return -1;
        }
        final Integer decoder = mpv.getPropertyInt("decoder-frame-drop-count");
        final Integer output = mpv.getPropertyInt("frame-drop-count");
        return decoder == null && output == null ? -1
                : (decoder == null ? 0 : decoder) + (output == null ? 0 : output);
    }

    public double avSync() {
        final Double sync = mpv == null ? null : mpv.getPropertyDouble("avsync");
        return sync == null ? 0 : sync;
    }

    public double frameRate() {
        final Double fps = mpv == null ? null : mpv.getPropertyDouble("container-fps");
        return fps == null || fps <= 0 ? 24 : fps;
    }

    // a property, not an option: options set after start-up do not reach the playing file
    private void applyLoop() {
        final String loop = repeatMode == Player.REPEAT_MODE_OFF ? "no" : "inf";
        onWorker(lib -> lib.setPropertyString("loop-file", loop));
    }

    @Override
    public int getRepeatMode() {
        return repeatMode;
    }

    @Override
    public void setShuffleModeEnabled(boolean shuffleModeEnabled) {
        // single item, nothing to shuffle
    }

    @Override
    public boolean getShuffleModeEnabled() {
        return false;
    }

    @Override
    public boolean isLoading() {
        return isBuffering;
    }

    @Override
    public long getSeekBackIncrement() {
        return C.DEFAULT_SEEK_BACK_INCREMENT_MS;
    }

    @Override
    public long getSeekForwardIncrement() {
        return C.DEFAULT_SEEK_FORWARD_INCREMENT_MS;
    }

    @Override
    public long getMaxSeekToPreviousPosition() {
        return C.DEFAULT_MAX_SEEK_TO_PREVIOUS_POSITION_MS;
    }

    @Override
    public void setPlaybackParameters(@NonNull PlaybackParameters parameters) {
        final float previousSpeed = playbackParameters.speed;
        playbackParameters = parameters;
        if (mpv != null) {
            set("speed", String.valueOf(parameters.speed));
            // mpv applies a new speed only after a playback restart; a 0s seek forces one
            if (fileOpened && Math.abs(previousSpeed - parameters.speed) > 0.001f) {
                mpv.command(new String[]{"seek", "0", "relative+exact"});
            }
        }
        listeners.sendEvent(Player.EVENT_PLAYBACK_PARAMETERS_CHANGED, listener ->
                listener.onPlaybackParametersChanged(parameters));
    }

    @NonNull
    @Override
    public PlaybackParameters getPlaybackParameters() {
        return playbackParameters;
    }

    @NonNull
    @Override
    public Tracks getCurrentTracks() {
        return tracks;
    }

    @NonNull
    @Override
    public TrackSelectionParameters getTrackSelectionParameters() {
        return trackSelectionParameters;
    }


    @Override
    public void setTrackSelectionParameters(@NonNull TrackSelectionParameters parameters) {
        final boolean hadVideoOverride = trackSelectionParameters.overrides.values().stream()
                .anyMatch(override -> override.getType() == C.TRACK_TYPE_VIDEO);
        trackSelectionParameters = parameters;
        if (mpv == null) {
            return;
        }

        boolean audioChosen = false;
        boolean textChosen = false;
        boolean videoChosen = false;

        for (final TrackSelectionOverride override : parameters.overrides.values()) {
            final TrackGroup group = override.mediaTrackGroup;
            if (group.length == 0 || override.trackIndices.isEmpty()) {
                continue;
            }
            final Format format = group.getFormat(override.trackIndices.get(0));
            final String id = format.id;
            if (id == null) {
                continue;
            }
            // not a "text" prefix check: SubRip, tx3g and PGS are application/*
            final String mime = format.sampleMimeType == null ? "" : format.sampleMimeType;
            final int trackType = androidx.media3.common.MimeTypes.getTrackType(mime);
            if (trackType == C.TRACK_TYPE_AUDIO) {
                set("aid", id);
                audioChosen = true;
            } else if (trackType == C.TRACK_TYPE_TEXT) {
                set("sid", id);
                textChosen = true;
            } else if (trackType == C.TRACK_TYPE_VIDEO) {
                set("vid", id);
                videoChosen = true;
            }
        }

        if (hadVideoOverride && !videoChosen) {
            set("vid", "auto");
        }
        // "off" comes as a disabled track type, not an override
        if (!textChosen && parameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)) {
            set("sid", "no");
        }
        if (!audioChosen && parameters.disabledTrackTypes.contains(C.TRACK_TYPE_AUDIO)) {
            set("aid", "no");
        }
    }

    private int subtitleSizeStep;

    // constant so subtitles don't resize with the picture's aspect or zoom
    private final double subtitleFontSize;
    private final double subtitleParity;

    private double measureSubtitleFontSize() {
        Double fontSize = null;
        try {
            fontSize = mpv == null ? null : mpv.getPropertyDouble("sub-font-size");
        } catch (Exception e) {
            Log.w(TAG, "could not read sub-font-size: " + e);
        }
        return fontSize == null || fontSize <= 0 ? MpvSubtitleScale.DEFAULT_FONT_SIZE : fontSize;
    }

    // parity goes in the font size so styled (ASS) subtitles don't grow by it too
    // Android's caption text size, which Media3 applies too
    private float subtitleCaptionScale = 1f;

    // the Outline thickness setting; 1 is the border as before
    private double subtitleOutlineScale = 1.0;

    // takes effect with the next setSubtitleStyle
    public void setSubtitleOutlineScale(final double scale) {
        subtitleOutlineScale = Math.max(0.0, scale);
    }

    private void setEdge(final String border, final String shadow) {
        set("sub-border-size", subtitleOutlineScale == 1.0 ? border
                : String.valueOf(Double.parseDouble(border) * subtitleOutlineScale));
        set("sub-shadow-offset", shadow);
    }

    private void applySubtitleScale() {
        if (mpv == null) {
            return;
        }
        set("sub-font-size", String.valueOf(subtitleFontSize * subtitleParity));
        set("sub-scale", String.valueOf(MpvSubtitleScale.scale(subtitleSizeStep, 1.0) * subtitleCaptionScale));
    }


    // panscan 0 letterboxes, 1 crops to fill; aspectOverride 0 keeps the video's own
    public void setAspect(final boolean keepAspect, final double panscan,
                          final double aspectOverride) {
        if (mpv == null) {
            return;
        }
        set("keepaspect", keepAspect ? "yes" : "no");
        set("panscan", String.valueOf(panscan));
        set("video-aspect-override", aspectOverride > 0
                ? String.valueOf(aspectOverride) : "-1");
        refreshPicture();
    }

    // mpv only redraws on a new frame; when paused, a 0s exact seek produces one
    public void refreshPicture() {
        if (mpv == null) {
            return;
        }
        if (surfaceHolder != null) {
            final android.graphics.Rect frame = surfaceHolder.getSurfaceFrame();
            if (frame != null && frame.width() > 0 && frame.height() > 0) {
                set("android-surface-size", frame.width() + "x" + frame.height());
            }
        }
        // a redraw of the paused picture, after the new size
        if (playbackState == Player.STATE_READY && !playWhenReady) {
            onWorker(lib -> lib.command(new String[]{"seek", "0", "relative+exact"}));
        }
        applySubtitleScale();
    }

    // customFontFamily is found by libass in sub-fonts-dir; color is #RRGGBB
    // backColor is a box behind the text, null for none; colours are #AARRGGBB
    public void setSubtitleStyle(final int verticalPosition, final int sizeStep,
                                 final String edgeType, final String typeface,
                                 final boolean embeddedStyles,
                                 @Nullable final String customFontFamily, final String color,
                                 @Nullable final String backColor, final String edgeColor,
                                 final float captionScale) {
        if (mpv == null) {
            return;
        }

        subtitleVerticalPosition = verticalPosition;
        applySubtitlePosition();

        // let subtitles use the black bars
        set("sub-use-margins", "yes");
        set("sub-ass-force-margins", "yes");

        subtitleSizeStep = sizeStep;
        subtitleCaptionScale = captionScale;
        applySubtitleScale();

        set("sub-outline-color", edgeColor);
        set("sub-shadow-color", edgeColor);
        // libass can't emboss, so Raised and Depressed are a thin edge with and without a shadow
        switch (edgeType == null ? "" : edgeType) {
            case "None":
                setEdge("0", "0");
                break;
            case "DropShadow":
                setEdge("0", "3");
                break;
            case "OutlineShadow":
                setEdge("3", "3");
                break;
            case "Raised":
                setEdge("1.5", "2");
                break;
            case "Depressed":
                setEdge("1.5", "0");
                break;
            case "Outline":
            default:
                setEdge("3", "0");
                break;
        }
        // Android's caption background, as Media3 draws it
        if (backColor != null) {
            set("sub-border-style", "background-box");
            set("sub-back-color", backColor);
        } else {
            set("sub-border-style", "outline-and-shadow");
        }

        final boolean bold = "Bold".equals(typeface);
        set("sub-bold", bold ? "yes" : "no");
        if (customFontFamily != null) {
            set("sub-font", customFontFamily);
        } else {
            set("sub-font", "Medium".equals(typeface) ? "sans-serif-medium" : "sans-serif");
        }
        // with "scale", styled (ASS) subtitles keep their own colours
        set("sub-color", color);

        // not "force": it keeps in-line colour tags, which an SRT's <font> becomes
        set("sub-ass-override", embeddedStyles ? "scale" : "strip");
    }



    private int subtitleVerticalPosition;
    // percent of the screen height
    private double subtitleLiftPercent;

    private void applySubtitlePosition() {
        final double position = SUB_POS_DEFAULT - subtitleVerticalPosition - subtitleLiftPercent;
        set("sub-pos", String.valueOf(Math.max(0, Math.min(150, position))));
    }

    public void setSubtitleLift(final float fractionOfHeight) {
        subtitleLiftPercent = Math.max(0, fractionOfHeight) * 100.0;
        applySubtitlePosition();
    }

    // osd-dimensions: mpv letterboxes inside the full-screen surface
    private static final String[] PICTURE_EDGES = {"w", "h", "ml", "mt", "mr", "mb"};

    /** {w, h, left, top, right, bottom} in mpv's pixels, or null before a picture. */
    @Nullable
    public int[] pictureMargins() {
        if (mpv == null) {
            return null;
        }
        final int[] out = new int[PICTURE_EDGES.length];
        for (int i = 0; i < PICTURE_EDGES.length; i++) {
            final Integer value = mpv.getPropertyInt("osd-dimensions/" + PICTURE_EDGES[i]);
            if (value == null) {
                return null;
            }
            out[i] = value;
        }
        return out[0] > 0 && out[1] > 0 ? out : null;
    }

    @Nullable
    private Runnable pictureListener;

    // called when the picture moves inside the surface
    public void setPictureListener(@Nullable final Runnable listener) {
        this.pictureListener = listener;
    }

    // 1 is fit; mpv's video-zoom is log2 of the scale and leaves subtitles alone
    private double videoZoom = 1.0;

    public void setVideoZoom(final double scale) {
        videoZoom = Math.max(1.0, scale);
        set("video-zoom", String.valueOf(Math.log(videoZoom) / Math.log(2)));
    }

    public double getVideoZoom() {
        return videoZoom;
    }

    public void setVideoPan(final double x, final double y) {
        set("video-pan-x", String.valueOf(x));
        set("video-pan-y", String.valueOf(y));
    }

    // volume is a float property; integer writes are rejected
    // mpv's percent at the player's full volume: above 100 with Volume boost, so the sleep
    // timer's fade and the app's own volume keys work on top of the boost, as on Media3
    private float fullPercent = 100f;

    public void setFullVolumePercent(final float percent) {
        fullPercent = percent;
        applyVolume();
    }

    private void applyVolume() {
        if (mpv != null) {
            // 200 is mpv's volume-max
            set("volume", String.valueOf(Math.round(Math.min(200f, volume * fullPercent))));
        }
    }

    public void addSubtitle(final android.net.Uri uri) {
        addSubtitle(uri, null);
    }

    // title replaces the track name mpv would take from the file name
    public void addSubtitle(final android.net.Uri uri, @Nullable final String title) {
        addSubtitle(uri, title, null);
    }

    public void addSubtitle(final android.net.Uri uri, @Nullable final String title,
                            @Nullable final String language) {
        addSubtitle(uri, title, language, true);
    }

    public void addSubtitle(final android.net.Uri uri, @Nullable final String title,
                            @Nullable final String language, final boolean selected) {
        if (mpv == null || uri == null) {
            return;
        }
        subAdd(uri, title, language, selected ? "select" : "auto");
    }

    // mpv reads a web subtitle itself, holding up loading and the calling thread until the server
    // answers; a slow subtitle host froze the player on TVs. It is fetched here first, with a time
    // limit, and added once it is on the device
    private static final java.util.concurrent.ExecutorService SUBTITLE_FETCH =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                final Thread thread = new Thread(runnable, "mpv-subtitles");
                thread.setDaemon(true);
                return thread;
            });
    private static final long SUBTITLE_MAX_BYTES = 5L * 1024 * 1024;
    // mpv used to fetch subtitles itself with the launching app's headers; keep sending them
    private final java.util.Map<String, String> streamHeaders;
    @Nullable
    private volatile android.net.Uri streamUri;

    private void fetchThenAdd(final android.net.Uri uri, @Nullable final String title,
                              @Nullable final String language, final String flag) {
        addedSubtitles.add(uri.toString());
        final java.io.File folder = new java.io.File(context.getCacheDir(), "mpv-subtitles");
        SUBTITLE_FETCH.execute(() -> {
            java.io.File file = null;
            try {
                folder.mkdirs();
                String name = uri.getLastPathSegment();
                final String ext = name != null && name.lastIndexOf('.') > 0
                        ? name.substring(name.lastIndexOf('.')).replaceAll("[^A-Za-z0-9.]", "") : ".srt";
                file = new java.io.File(folder, Integer.toHexString(uri.toString().hashCode())
                        + (ext.length() > 1 && ext.length() <= 6 ? ext : ".srt"));
                final okhttp3.OkHttpClient client = com.brouken.player.online.Http.client().newBuilder()
                        .callTimeout(8, java.util.concurrent.TimeUnit.SECONDS).build();
                final okhttp3.Request.Builder request = new okhttp3.Request.Builder().url(uri.toString());
                for (final java.util.Map.Entry<String, String> header : com.brouken.player.SubtitleConverter
                        .headersFor(streamHeaders, streamUri, uri).entrySet()) {
                    request.header(header.getKey(), header.getValue());
                }
                try (okhttp3.Response response = client.newCall(request.build()).execute()) {
                    final okhttp3.ResponseBody body = response.body();
                    if (!response.isSuccessful() || body == null || body.contentLength() > SUBTITLE_MAX_BYTES) {
                        throw new java.io.IOException("HTTP " + response.code());
                    }
                    final byte[] bytes = body.bytes();
                    if (bytes.length > SUBTITLE_MAX_BYTES) {
                        throw new java.io.IOException("too large");
                    }
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) {
                        out.write(bytes);
                    }
                }
            } catch (Throwable e) {
                Log.w(TAG, "subtitle not fetched: " + e);
                file = null;
            }
            final java.io.File fetched = file;
            handler.post(() -> {
                if (released || mpv == null) {
                    return;
                }
                if (fetched == null) {
                    final Runnable listener = subtitleFailureListener;
                    if (listener != null) {
                        listener.run();
                    }
                    return;
                }
                // named as the link was, so the picker shows the same name either way
                final String shown = title != null && !title.trim().isEmpty() ? title
                        : uri.getLastPathSegment();
                subAdd(android.net.Uri.fromFile(fetched), shown, language, flag);
            });
        });
    }

    // sub-add returns nothing; a failure shows as an unchanged track count
    private void subAdd(final android.net.Uri uri, @Nullable final String title,
                        @Nullable final String language, final String flag) {
        if (mpv == null) {
            return;
        }
        final String scheme = uri.getScheme();
        // a VobSub .idx needs its .sub beside it, so picture subtitles stay links
        if (("http".equals(scheme) || "https".equals(scheme))
                && !com.brouken.player.PictureSubtitles.isPictureName(String.valueOf(uri.getLastPathSegment()))) {
            fetchThenAdd(uri, title, language, flag);
            return;
        }
        addedSubtitles.add(uri.toString());
        final String name = title == null ? "" : title.trim();
        final String lang = language == null ? "" : language.trim();
        final String[] command;
        if (name.isEmpty() && lang.isEmpty()) {
            command = new String[]{"sub-add", uri.toString(), flag};
        } else if (lang.isEmpty()) {
            command = new String[]{"sub-add", uri.toString(), flag, name};
        } else {
            // lang is positional after title, so a title is required
            command = new String[]{"sub-add", uri.toString(), flag,
                    name.isEmpty() ? lang : name, lang};
        }
        // mpv reads the whole file before sub-add returns
        onWorker(lib -> {
            final Integer before = lib.getPropertyInt("track-list/count");
            lib.command(command);
            final Integer after = lib.getPropertyInt("track-list/count");
            if (before != null && after != null && after <= before) {
                onMain(() -> {
                    final Runnable listener = subtitleFailureListener;
                    if (listener != null) {
                        listener.run();
                    }
                });
            }
        });
    }

    @Nullable
    private Runnable subtitleFailureListener;

    public void setSubtitleFailureListener(@Nullable final Runnable listener) {
        this.subtitleFailureListener = listener;
    }
    public void setSubtitleDelayMs(final int delayMs) {
        if (mpv == null) {
            return;
        }
        set("sub-delay", String.valueOf(delayMs / 1000.0));
    }

    // mpv's cache-speed; -1 when nothing is coming in (local files)
    // the last reading, a moment old; asking mpv on the main thread could hold the screen
    public long cacheSpeedBytesPerSecond() {
        if (mpv == null) {
            return -1;
        }
        if (speedQueued.compareAndSet(false, true)) {
            onWorker(lib -> {
                speedQueued.set(false);
                final Double speed = lib.getPropertyDouble("cache-speed");
                cacheSpeed = speed == null || speed <= 0 ? -1 : (long) (double) speed;
            });
        }
        return cacheSpeed;
    }

    private volatile long cacheSpeed = -1;
    private final java.util.concurrent.atomic.AtomicBoolean speedQueued =
            new java.util.concurrent.atomic.AtomicBoolean();

    private volatile long forwardCacheBytes;
    private final java.util.concurrent.atomic.AtomicBoolean cacheSampleQueued =
            new java.util.concurrent.atomic.AtomicBoolean();

    public long forwardCacheBytes() {
        if (mpv != null && cacheSampleQueued.compareAndSet(false, true)) {
            final int generation = loadGeneration;
            onWorker(lib -> {
                try {
                    final Double bytes = lib.getPropertyDouble("demuxer-cache-state/fw-bytes");
                    if (generation == loadGeneration) {
                        forwardCacheBytes = bytes == null ? 0 : bytes.longValue();
                    }
                } finally {
                    cacheSampleQueued.set(false);
                }
            });
        }
        return forwardCacheBytes;
    }

    // positive delays the audio, same sign as Media3
    public void setAudioDelayMs(final int delayMs) {
        if (mpv == null) {
            return;
        }
        set("audio-delay", String.valueOf(delayMs / 1000.0));
    }

    public void readChapters(final java.util.function.Consumer<java.util.List<String[]>> result) {
        onWorker(lib -> {
            final java.util.List<String[]> chapters = chapterList(lib);
            onMain(() -> result.accept(chapters));
        });
    }

    @Nullable
    private static java.util.List<String[]> chapterList(final MpvBackend lib) {
        final Integer count = lib.getPropertyInt("chapter-list/count");
        if (count == null || count <= 0) {
            return null;
        }
        final java.util.List<String[]> chapters = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(count, 500); i++) {
            final String title = lib.getPropertyString("chapter-list/" + i + "/title");
            final Double time = lib.getPropertyDouble("chapter-list/" + i + "/time");
            if (time == null) {
                continue;
            }
            chapters.add(new String[]{title == null ? "" : title, String.valueOf(time)});
        }
        return chapters;
    }

    // pause on headphone unplug, which ExoPlayer does itself
    public void setHandleAudioBecomingNoisy(final boolean handle) {
        if (handle == (becomingNoisyReceiver != null)) {
            return;
        }
        if (!handle) {
            context.unregisterReceiver(becomingNoisyReceiver);
            becomingNoisyReceiver = null;
            return;
        }
        becomingNoisyReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                handler.post(() -> setPlayWhenReady(false));
            }
        };
        context.registerReceiver(becomingNoisyReceiver,
                new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    // typed writes of the wrong type fail silently; strings are parsed by mpv
    private void set(final String property, final String value) {
        if (mpv == null) {
            return;
        }
        // in order with the other calls on the worker
        onWorker(lib -> {
            lib.setPropertyString(property, value);
            if (BuildConfig.DEBUG) {
                final String readBack = lib.getPropertyString(property);
                if (readBack == null || !readBack.equals(value)) {
                    android.util.Log.d("JustPlayer", "mpv " + property + " = " + value
                            + " -> " + readBack);
                }
            }
        });
    }

    public void selectTrack(final String type, final int id) {
        if (mpv != null) {
            set(type.equals("sub") ? "sid" : "aid", String.valueOf(id));
            updateTracks();
        }
    }

    // mpv's timeline has no live flag; in its first seconds a live stream is not yet seen to grow,
    // and nobody has finished a film then
    public boolean isLiveStream() {
        return hlsPlaylist == HlsPlaylist.LIVE || hlsPlaylist != HlsPlaylist.VOD && network && fileOpened
                && (maybeLive || nativeHls || hlsPlaylist == HlsPlaylist.UNKNOWN)
                && (durationGrows || durationMs == C.TIME_UNSET);
    }

    public boolean isLivePlaylistFinished() {
        return livePlaylistFinished;
    }

    private void finishPlayback() {
        if (checkingLiveEnd || playbackState == Player.STATE_ENDED) return;
        final android.net.Uri address = streamUri;
        if (address == null || !nativeHls && hlsPlaylist != HlsPlaylist.LIVE || !isLiveStream()) {
            setPlaybackState(Player.STATE_ENDED);
            return;
        }
        final int generation = loadGeneration;
        checkingLiveEnd = true;
        onWorker(lib -> {
            final boolean finished = readHlsPlaylist(address, null) == HlsPlaylist.VOD;
            onMain(() -> {
                if (generation != loadGeneration) return;
                checkingLiveEnd = false;
                livePlaylistFinished = finished;
                if (playbackState != Player.STATE_IDLE) setPlaybackState(Player.STATE_ENDED);
            });
        });
    }

    @NonNull
    @Override
    public MediaMetadata getMediaMetadata() {
        return mediaItems.isEmpty() ? MediaMetadata.EMPTY : mediaItems.get(0).mediaMetadata;
    }

    private void announceMediaMetadata() {
        final MediaMetadata metadata = getMediaMetadata();
        listeners.sendEvent(Player.EVENT_MEDIA_METADATA_CHANGED,
                listener -> listener.onMediaMetadataChanged(metadata));
    }

    @NonNull
    @Override
    public MediaMetadata getPlaylistMetadata() {
        return MediaMetadata.EMPTY;
    }

    @Override
    public void setPlaylistMetadata(@NonNull MediaMetadata mediaMetadata) {
    }

    @NonNull
    @Override
    public Timeline getCurrentTimeline() {
        if (mediaItems.isEmpty()) {
            return Timeline.EMPTY;
        }
        return new SingleItemTimeline(mediaItems.get(0),
                durationMs == C.TIME_UNSET ? C.TIME_UNSET : C.msToUs(durationMs));
    }

    @Override
    public int getCurrentPeriodIndex() {
        return 0;
    }

    @Override
    public int getCurrentMediaItemIndex() {
        return 0;
    }

    @Override
    public long getDuration() {
        return durationMs;
    }

    @Override
    public long getCurrentPosition() {
        return openingAtMs != C.TIME_UNSET ? openingAtMs : positionMs;
    }

    @Override
    public long getBufferedPosition() {
        return Math.max(bufferedMs, positionMs);
    }

    @Override
    public long getTotalBufferedDuration() {
        return Math.max(0, getBufferedPosition() - positionMs);
    }

    @Override
    public boolean isPlayingAd() {
        return false;
    }

    @Override
    public int getCurrentAdGroupIndex() {
        return C.INDEX_UNSET;
    }

    @Override
    public int getCurrentAdIndexInAdGroup() {
        return C.INDEX_UNSET;
    }

    @Override
    public long getContentPosition() {
        return positionMs;
    }

    @Override
    public long getContentBufferedPosition() {
        return getBufferedPosition();
    }

    @NonNull
    @Override
    public AudioAttributes getAudioAttributes() {
        return AudioAttributes.DEFAULT;
    }

    @Override
    public void setVolume(float volume) {
        this.volume = volume;
        applyVolume();
        listeners.sendEvent(Player.EVENT_VOLUME_CHANGED, listener ->
                listener.onVolumeChanged(volume));
    }

    @Override
    public float getVolume() {
        return volume;
    }

    @NonNull
    @Override
    public VideoSize getVideoSize() {
        return videoSize;
    }

    @NonNull
    @Override
    public Size getSurfaceSize() {
        return Size.UNKNOWN;
    }

    @NonNull
    @Override
    public CueGroup getCurrentCues() {
        return CueGroup.EMPTY_TIME_ZERO;
    }

    @NonNull
    @Override
    public DeviceInfo getDeviceInfo() {
        return DeviceInfo.UNKNOWN;
    }

    @Override
    public int getDeviceVolume() {
        return 0;
    }

    @Override
    public boolean isDeviceMuted() {
        return false;
    }

    @Override
    public void setDeviceVolume(int volume, int flags) {
    }

    @Override
    public void increaseDeviceVolume(int flags) {
    }

    @Override
    public void decreaseDeviceVolume(int flags) {
    }

    @Override
    public void setDeviceMuted(boolean muted, int flags) {
    }

    @Override
    public void setDeviceMuted(boolean muted) {
    }

    @Override
    public void setDeviceVolume(int volume) {
    }

    @Override
    public void increaseDeviceVolume() {
    }

    @Override
    public void decreaseDeviceVolume() {
    }

    @Override
    public void mute() {
    }

    @Override
    public void unmute() {
    }

    @Override
    public void setAudioAttributes(@NonNull AudioAttributes audioAttributes, boolean handleAudioFocus) {
        this.handleAudioFocus = handleAudioFocus;
        if (!handleAudioFocus) {
            dropAudioFocus();
        }
    }

    // Media3 asks Android for the sound by itself; mpv plays straight out, so this does the
    // same: a call or another app's music pauses the film, and a short interruption gives it back
    private boolean handleAudioFocus;
    private boolean hasAudioFocus;
    private boolean pausedForFocus;
    // a short interruption is going on: playing now asks Android again
    private boolean focusLostForNow;
    @Nullable
    private android.media.AudioFocusRequest focusRequest;

    private final android.media.AudioManager.OnAudioFocusChangeListener focusChange = change -> {
        if (released) {
            return;
        }
        switch (change) {
            case android.media.AudioManager.AUDIOFOCUS_GAIN:
                focusLostForNow = false;
                if (pausedForFocus) {
                    pausedForFocus = false;
                    applyPlayWhenReady(true);
                }
                break;
            case android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT:
                focusLostForNow = true;
                if (playWhenReady) {
                    pausedForFocus = true;
                    applyPlayWhenReady(false);
                }
                break;
            case android.media.AudioManager.AUDIOFOCUS_LOSS:
                applyPlayWhenReady(false);
                // gone for good: given back, so Android lets go of this player
                dropAudioFocus();
                break;
            default:
                // a notification sound: Android lowers the volume by itself meanwhile
                break;
        }
    };

    // what Media3's WAKE_MODE_NETWORK does: with the screen off the processor and Wi-Fi stay up
    // while playing, or a stream starves and stops
    @Nullable
    private android.os.PowerManager.WakeLock wakeLock;
    @Nullable
    private android.net.wifi.WifiManager.WifiLock wifiLock;

    // only while it plays or fills up to play, as Media3 holds them: not paused, ended or idle
    private void updateStayAwake() {
        stayAwake(!released && playWhenReady
                && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING));
    }

    @SuppressWarnings("deprecation")
    private void stayAwake(final boolean awake) {
        try {
            if (wakeLock == null) {
                final android.os.PowerManager power =
                        (android.os.PowerManager) context.getSystemService(Context.POWER_SERVICE);
                if (power != null) {
                    wakeLock = power.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "JustPlayer:mpv");
                    wakeLock.setReferenceCounted(false);
                }
                final android.net.wifi.WifiManager wifi =
                        (android.net.wifi.WifiManager) context.getSystemService(Context.WIFI_SERVICE);
                if (wifi != null) {
                    wifiLock = wifi.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "JustPlayer:mpv");
                    wifiLock.setReferenceCounted(false);
                }
            }
            if (awake) {
                if (wakeLock != null) wakeLock.acquire();
                if (wifiLock != null) wifiLock.acquire();
            } else {
                if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
                if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
            }
        } catch (RuntimeException e) {
            android.util.Log.w("JustPlayer", "mpv wake lock: " + e);
        }
    }

    private boolean takeAudioFocus() {
        if (!handleAudioFocus || (hasAudioFocus && !focusLostForNow)) {
            return true;
        }
        final android.media.AudioManager audio =
                (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) {
            return true;
        }
        final int answer;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            if (focusRequest == null) {
                focusRequest = new android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
                                .build())
                        .setOnAudioFocusChangeListener(focusChange, handler)
                        .build();
            }
            answer = audio.requestAudioFocus(focusRequest);
        } else {
            answer = audio.requestAudioFocus(focusChange, android.media.AudioManager.STREAM_MUSIC,
                    android.media.AudioManager.AUDIOFOCUS_GAIN);
        }
        hasAudioFocus = answer == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if (hasAudioFocus) {
            focusLostForNow = false;
        }
        return hasAudioFocus;
    }

    private void dropAudioFocus() {
        pausedForFocus = false;
        focusLostForNow = false;
        if (!hasAudioFocus) {
            return;
        }
        hasAudioFocus = false;
        final android.media.AudioManager audio =
                (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) {
            return;
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && focusRequest != null) {
            audio.abandonAudioFocusRequest(focusRequest);
        } else {
            audio.abandonAudioFocus(focusChange);
        }
    }

    @NonNull
    @Override
    public Player.Commands getAvailableCommands() {
        return new Player.Commands.Builder()
                .addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_PREPARE,
                        Player.COMMAND_STOP,
                        Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_BACK,
                        Player.COMMAND_SEEK_FORWARD,
                        Player.COMMAND_SET_SPEED_AND_PITCH,
                        // without it the Loop button never reaches mpv
                        Player.COMMAND_SET_REPEAT_MODE,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_METADATA,
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_GET_TRACKS,
                        Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
                        Player.COMMAND_GET_TEXT,
                        Player.COMMAND_GET_AUDIO_ATTRIBUTES,
                        Player.COMMAND_SET_VIDEO_SURFACE,
                        Player.COMMAND_SET_VOLUME,
                        Player.COMMAND_GET_VOLUME,
                        Player.COMMAND_RELEASE)
                .build();
    }

    // single item only: playlist edits are ignored

    @Override
    public void addMediaItems(int index, @NonNull List<MediaItem> mediaItems) {
    }

    @Override
    public void moveMediaItems(int fromIndex, int toIndex, int newIndex) {
    }

    @Override
    public void removeMediaItems(int fromIndex, int toIndex) {
    }

    @Override
    public void replaceMediaItems(int fromIndex, int toIndex, @NonNull List<MediaItem> mediaItems) {
    }

    private static final class SingleItemTimeline extends Timeline {

        private final MediaItem mediaItem;
        private final long durationUs;

        SingleItemTimeline(MediaItem mediaItem, long durationUs) {
            this.mediaItem = mediaItem;
            this.durationUs = durationUs;
        }

        @Override
        public int getWindowCount() {
            return 1;
        }

        @NonNull
        @Override
        public Window getWindow(int windowIndex, @NonNull Window window, long defaultPositionProjectionUs) {
            window.set(Window.SINGLE_WINDOW_UID, mediaItem, null, C.TIME_UNSET, C.TIME_UNSET,
                    C.TIME_UNSET, true, durationUs != C.TIME_UNSET, null, 0, durationUs, 0, 0, 0);
            return window;
        }

        @Override
        public int getPeriodCount() {
            return 1;
        }

        @NonNull
        @Override
        public Period getPeriod(int periodIndex, @NonNull Period period, boolean setIds) {
            period.set(null, null, 0, durationUs, 0);
            return period;
        }

        @Override
        public int getIndexOfPeriod(@NonNull Object uid) {
            return 0;
        }

        @NonNull
        @Override
        public Object getUidOfPeriod(int periodIndex) {
            return 0;
        }
    }
}

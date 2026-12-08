package com.brouken.player;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import com.sigpwned.chardet4j.Chardet;
import com.sigpwned.chardet4j.io.DecodedInputStreamReader;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class SubtitleConverter {

    // the launch waits this long in all; a slower subtitle plays straight from its link
    private static final long WAIT_MS = 2500;
    private static final long CALL_TIMEOUT_S = 8;
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    private volatile OkHttpClient okHttpClient;
    private Map<String, String> headers = Collections.emptyMap();
    @androidx.annotation.Nullable
    private Uri stream;

    // the stream's own host gets every header; another host only the harmless ones, so a
    // debrid token or cookie never goes to a third-party subtitle site
    public static Map<String, String> headersFor(@androidx.annotation.Nullable final Map<String, String> all,
                                                 @androidx.annotation.Nullable final Uri stream,
                                                 final Uri subtitle) {
        final Map<String, String> out = new HashMap<>();
        if (all == null) {
            return out;
        }
        final String host = subtitle.getHost();
        final boolean sameHost = stream != null && host != null && host.equalsIgnoreCase(stream.getHost());
        for (final Map.Entry<String, String> header : all.entrySet()) {
            final String name = header.getKey() == null ? "" : header.getKey().trim().toLowerCase(java.util.Locale.ROOT);
            // these describe the video request itself and would spoil a subtitle download
            if (name.isEmpty() || name.equals("range") || name.equals("host") || name.equals("content-length")) {
                continue;
            }
            if (sameHost || name.equals("user-agent") || name.equals("referer") || name.equals("origin")) {
                out.put(header.getKey(), header.getValue());
            }
        }
        return out;
    }

    public List<Uri> convertSubtitles(Context context, List<Uri> uris) {
        return convertSubtitles(context, uris, null);
    }

    // add-on subtitles may need the same headers as the stream
    public List<Uri> convertSubtitles(Context context, List<Uri> uris, Map<String, String> launchHeaders) {
        return convertSubtitles(context, uris, launchHeaders, null);
    }

    public List<Uri> convertSubtitles(Context context, List<Uri> uris, Map<String, String> launchHeaders,
                                      @androidx.annotation.Nullable Uri streamUri) {
        if (launchHeaders != null) {
            headers = new HashMap<>(launchHeaders);
        }
        stream = streamUri;
        CountDownLatch countDownLatch = new CountDownLatch(uris.size());
        Uri[] results = uris.toArray(new Uri[0]);

        for (int i = 0; i < uris.size(); i++) {
            try {
                convertSubtitle(context, countDownLatch, results, i, uris.get(i));
            } catch (Throwable e) {
                Log.w(Utils.TAG, e);
                countDownLatch.countDown();
            }
        }

        try {
            countDownLatch.await(WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        synchronized (results) {
            return Arrays.asList(results.clone());
        }
    }

    private void convertSubtitle(Context context, CountDownLatch countDownLatch, Uri[] results, int positionOnResults, Uri sourceUri) {
        String scheme = sourceUri.getScheme();
        if (scheme != null && (scheme.equals("http") || scheme.equals("https"))) {
            // picture subtitles aren't text; mpv, which shows them, reads the link itself
            if (PictureSubtitles.isPictureName(PictureSubtitles.name(context, sourceUri))) {
                countDownLatch.countDown();
                return;
            }
            convertSubtitleFromHttp(context, countDownLatch, results, positionOnResults, sourceUri);
            return;
        }

        // scoped storage can block a file:// path from another app; copy via the resolver
        if ("file".equals(scheme) && !canReadDirectly(sourceUri)) {
            final Uri copied = copyIntoCache(context, sourceUri);
            if (copied != null) {
                synchronized (results) {
                    results[positionOnResults] = copied;
                }
            }
        }
        countDownLatch.countDown();
    }

    private static boolean canReadDirectly(final Uri uri) {
        final String path = uri.getPath();
        if (path == null) {
            return false;
        }
        try {
            return new File(path).canRead();
        } catch (Exception e) {
            return false;
        }
    }

    // copied under the file's own name, which the picker shows
    private Uri copyIntoCache(final Context context, final Uri sourceUri) {
        final String path = sourceUri.getPath();
        return SubtitleFiles.copy(context, sourceUri,
                path == null ? null : new File(path).getName());
    }

    private void convertSubtitleFromHttp(Context context, CountDownLatch countDownLatch, Uri[] results, int positionOnResults, Uri sourceUri) {
        new Thread(() -> {
            Uri convertedUri = null;
            try {
                final Request.Builder request = new Request.Builder().url(sourceUri.toString());
                for (final Map.Entry<String, String> header : headersFor(headers, stream, sourceUri).entrySet()) {
                    request.header(header.getKey(), header.getValue());
                }
                try (Response response = getOrCreateOkHttpClient().newCall(request.build()).execute()) {
                    final ResponseBody responseBody = response.body();
                    // a wrong link can serve a whole film; that is no subtitle
                    if (response.isSuccessful() && responseBody != null && responseBody.contentLength() <= MAX_BYTES) {
                        try (DecodedInputStreamReader reader = Chardet.decode(responseBody.byteStream(), StandardCharsets.UTF_8)) {
                            // one folder per URI, so links ending in the same name do not collide
                            File subtitleFile = SubtitleFiles.fileFor(context, sourceUri, null);
                            try (Writer writer = new FileWriter(subtitleFile)) {
                                char[] buffer = new char[4096];
                                long total = 0;
                                int read;
                                while ((read = reader.read(buffer)) != -1) {
                                    total += read;
                                    if (total > MAX_BYTES) {
                                        throw new IOException("subtitle larger than " + MAX_BYTES);
                                    }
                                    writer.write(buffer, 0, read);
                                }
                                writer.flush();
                                convertedUri = Uri.fromFile(subtitleFile);
                            }
                        }
                    }
                }
            } catch (Throwable e) {
                Log.w(Utils.TAG, e);
            } finally {
                if (convertedUri != null) {
                    synchronized (results) {
                        results[positionOnResults] = convertedUri;
                    }
                }
                countDownLatch.countDown();
            }
        }).start();
    }

    private OkHttpClient getOrCreateOkHttpClient() {
        if (okHttpClient == null) {
            synchronized (this) {
                if (okHttpClient == null) {
                    okHttpClient = new OkHttpClient.Builder()
                            .connectTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS)
                            .callTimeout(CALL_TIMEOUT_S, TimeUnit.SECONDS)
                            .build();
                }
            }
        }
        return okHttpClient;
    }
}

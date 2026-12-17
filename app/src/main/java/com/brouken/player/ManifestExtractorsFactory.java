package com.brouken.player;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.MimeTypes;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorInput;
import androidx.media3.extractor.ExtractorsFactory;
import androidx.media3.extractor.ForwardingExtractor;
import androidx.media3.extractor.text.SubtitleParser;

import java.io.EOFException;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ManifestExtractorsFactory implements ExtractorsFactory {
    private final ExtractorsFactory delegate;
    @Nullable private volatile String manifestMime;

    ManifestExtractorsFactory(ExtractorsFactory delegate) {
        this.delegate = delegate;
    }

    @Nullable
    String manifestMime() {
        return manifestMime;
    }

    @Override
    public Extractor[] createExtractors() {
        return delegate.createExtractors();
    }

    @Override
    public Extractor[] createExtractors(Uri uri, Map<String, List<String>> headers) {
        manifestMime = manifestMime(headers);
        final Extractor[] extractors = delegate.createExtractors(uri, headers);
        if (manifestMime == null && extractors.length > 0) {
            extractors[0] = new ForwardingExtractor(extractors[0]) {
                @Override
                public boolean sniff(ExtractorInput input) throws IOException {
                    if (hasHlsHeader(input)) {
                        manifestMime = MimeTypes.APPLICATION_M3U8;
                    }
                    return super.sniff(input);
                }
            };
        }
        return extractors;
    }

    private static boolean hasHlsHeader(ExtractorInput input) throws IOException {
        final byte[] line = new byte[8];
        try {
            if (!input.peekFully(line, 0, line.length, true)) return false;
            if (line[0] == (byte) 0xEF && line[1] == (byte) 0xBB && line[2] == (byte) 0xBF) {
                input.resetPeekPosition();
                input.advancePeekPosition(3);
                input.peekFully(line, 0, line.length);
            }
            return hasHlsHeader(line, line.length);
        } catch (EOFException incompleteHeader) {
            return false;
        } finally {
            input.resetPeekPosition();
        }
    }

    public static boolean hasHlsHeader(byte[] bytes, int length) {
        final int start = length >= 3 && bytes[0] == (byte) 0xEF
                && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF ? 3 : 0;
        return length >= start + 8 && bytes[start] == '#' && bytes[start + 1] == 'E'
                && bytes[start + 2] == 'X' && bytes[start + 3] == 'T' && bytes[start + 4] == 'M'
                && bytes[start + 5] == '3' && bytes[start + 6] == 'U'
                && (bytes[start + 7] == '\r' || bytes[start + 7] == '\n');
    }

    @Override
    public ExtractorsFactory setSubtitleParserFactory(SubtitleParser.Factory factory) {
        delegate.setSubtitleParserFactory(factory);
        return this;
    }

    @Override
    @SuppressWarnings("deprecation")
    public ExtractorsFactory experimentalSetTextTrackTranscodingEnabled(boolean enabled) {
        delegate.experimentalSetTextTrackTranscodingEnabled(enabled);
        return this;
    }

    @Override
    public ExtractorsFactory experimentalSetCodecsToParseWithinGopSampleDependencies(int codecs) {
        delegate.experimentalSetCodecsToParseWithinGopSampleDependencies(codecs);
        return this;
    }

    @Nullable
    static String manifestMime(Map<String, List<String>> headers) {
        for (Map.Entry<String, List<String>> header : headers.entrySet()) {
            if (!"Content-Type".equalsIgnoreCase(header.getKey())) continue;
            for (String value : header.getValue()) {
                final String mime = value.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
                switch (mime) {
                    case "application/vnd.apple.mpegurl":
                    case "application/x-mpegurl":
                    case "audio/mpegurl":
                    case "audio/x-mpegurl":
                        return MimeTypes.APPLICATION_M3U8;
                    case MimeTypes.APPLICATION_MPD:
                        return MimeTypes.APPLICATION_MPD;
                    case MimeTypes.APPLICATION_SS:
                        return MimeTypes.APPLICATION_SS;
                }
            }
        }
        return null;
    }
}

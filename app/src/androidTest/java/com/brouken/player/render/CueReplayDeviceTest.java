package com.brouken.player.render;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.media3.common.C;
import androidx.media3.common.text.Cue;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.exoplayer.FormatHolder;
import androidx.media3.exoplayer.source.SampleStream;
import androidx.media3.extractor.text.CuesWithTiming;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;

@RunWith(AndroidJUnit4.class)
public final class CueReplayDeviceTest {
    @Test
    public void peekingAtCurrentCueLeavesItAvailableToRead() {
        final SampleStream source = new SampleStream() {
            @Override
            public boolean isReady() {
                return false;
            }

            @Override
            public void maybeThrowError() {
            }

            @Override
            public int readData(FormatHolder holder, DecoderInputBuffer buffer, int flags) {
                return C.RESULT_NOTHING_READ;
            }

            @Override
            public int skipData(long positionUs) {
                return 0;
            }
        };
        final Cue cue = new Cue.Builder().setText("Current line").build();
        final CueReplay replay = new CueReplay(source, () -> Collections.singletonList(
                new CuesWithTiming(Collections.singletonList(cue), 1_000_000L, 1_000_000L)));
        replay.activate();
        replay.rewindTo(1_500_000L);
        final FormatHolder format = new FormatHolder();
        final DecoderInputBuffer buffer = new DecoderInputBuffer(
                DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL);
        final int peek = SampleStream.FLAG_PEEK | SampleStream.FLAG_OMIT_SAMPLE_DATA;
        assertEquals(C.RESULT_BUFFER_READ, replay.readData(format, buffer, peek));
        assertEquals(1_000_000L, buffer.timeUs);
        assertNull(buffer.data);
        assertEquals(C.RESULT_BUFFER_READ, replay.readData(format, buffer, peek));
        assertEquals(C.RESULT_BUFFER_READ, replay.readData(format, buffer, 0));
        assertEquals(1_000_000L, buffer.timeUs);
        assertTrue(buffer.data.position() > 0);
        assertEquals(C.RESULT_NOTHING_READ, replay.readData(format, buffer, 0));
    }
}

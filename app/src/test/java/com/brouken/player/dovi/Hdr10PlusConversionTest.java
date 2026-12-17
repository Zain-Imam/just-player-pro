package com.brouken.player.dovi;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class Hdr10PlusConversionTest {
    private static final byte[] START_CODE = {0, 0, 0, 1};
    private static final byte[] SLICE = {0x26, 0x01, 0x11, 0x22};

    @Test
    public void derivesDynamicMetadataForProfileSevenAndEight() throws Exception {
        for (final String name : new String[]{"fel_orig.bin", "mel_orig.bin", "profile8.bin"}) {
            final DoviSampleConverter converter = new DoviSampleConverter(DoviSampleConverter.Mode.HDR10_PLUS);
            final byte[] converted = convert(converter, sample(SLICE, rpu(name)));
            assertEquals(name, 1, converter.getInsertedHdr10PlusSeiCount());
            assertTrue(name, DoviSampleConverter.containsHdr10PlusSei(converted, 0, converted.length));
        }
    }

    @Test
    public void retainsOriginalMetadataInHybridVideo() throws Exception {
        final byte[] nativeSei = Hdr10PlusGenerator.fromMaxCll(1000, 300).toSeiNalUnit();
        final DoviSampleConverter converter = new DoviSampleConverter(DoviSampleConverter.Mode.HDR10_PLUS);
        final byte[] converted = convert(converter, sample(nativeSei, SLICE, rpu("fel_orig.bin")));
        assertArrayEquals(sample(nativeSei, SLICE), converted);
        assertEquals(1, converter.getExistingHdr10PlusSeiCount());
        assertEquals(0, converter.getInsertedHdr10PlusSeiCount());
        converter.resetHdrMetadata();
        assertArrayEquals(sample(SLICE), convert(converter, sample(SLICE, rpu("fel_orig.bin"))));
        assertEquals(0, converter.getInsertedHdr10PlusSeiCount());
    }

    @Test
    public void seekDoesNotCarryMetadataFromThePreviousScene() throws Exception {
        final DoviSampleConverter converter = new DoviSampleConverter(DoviSampleConverter.Mode.HDR10_PLUS);
        convert(converter, sample(SLICE, rpu("mel_orig.bin")));
        converter.resetHdrMetadata();
        assertArrayEquals(sample(SLICE), convert(converter, sample(SLICE)));
    }

    private static byte[] convert(final DoviSampleConverter converter, final byte[] input) {
        final int count = converter.convert(input, 0, input.length);
        return Arrays.copyOf(converter.getOutput(), count);
    }

    private static byte[] rpu(final String name) throws Exception {
        try (InputStream in = Hdr10PlusConversionTest.class.getResourceAsStream("/dovi/" + name)) {
            assertNotNull(in);
            final byte[] data = in.readAllBytes();
            final byte[] nal = new byte[data.length - 2];
            nal[0] = 0x7c;
            nal[1] = 0x01;
            System.arraycopy(data, 4, nal, 2, data.length - 4);
            return nal;
        }
    }

    private static byte[] sample(final byte[]... units) throws Exception {
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (final byte[] unit : units) {
            output.write(START_CODE);
            output.write(unit);
        }
        return output.toByteArray();
    }
}

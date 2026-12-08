package com.brouken.player.subtitle;

import androidx.media3.common.C;
import androidx.media3.extractor.Extractor;
import androidx.media3.extractor.ExtractorInput;
import androidx.media3.extractor.ForwardingExtractor;
import androidx.media3.extractor.PositionHolder;
import androidx.media3.extractor.mkv.WebmVttMatroskaExtractor;

import java.io.EOFException;
import java.io.IOException;
import java.util.Arrays;

// mkvmerge sometimes puts the index (Cues) at the end, reached through a second SeekHead that the
// first one points to. Media3 follows only a direct pointer, so such a file had no seeking, no
// resume and an unreachable timeline on a TV; mpv and VLC follow the chain. This reads the two
// SeekHeads before the extractor starts and hands it the index position. From Just Plus Player
// (public domain), with a setter in place of its reflection, as this app owns the extractor.
final class MkvCuesLink extends ForwardingExtractor {

    private static final long ID_EBML_HEADER = 0x1A45DFA3L;
    private static final long ID_SEGMENT = 0x18538067L;
    private static final long ID_SEEK_HEAD = 0x114D9B74L;
    private static final long ID_SEEK = 0x4DBBL;
    private static final long ID_SEEK_ID = 0x53ABL;
    private static final long ID_SEEK_POSITION = 0x53ACL;
    private static final long ID_CUES = 0x1C53BB6BL;

    // a SeekHead is a few dozen bytes; on a stream these are bytes fetched before the picture
    private static final int PEEK_BYTES = 16 * 1024;

    private static final int STATE_READ_HEAD = 0;
    private static final int STATE_READ_CHAINED = 1;
    private static final int STATE_DONE = 2;

    private final WebmVttMatroskaExtractor matroska;
    private int state = STATE_READ_HEAD;
    private long segmentContentPosition = C.POSITION_UNSET;

    MkvCuesLink(final WebmVttMatroskaExtractor matroska) {
        super(matroska);
        this.matroska = matroska;
    }

    // both peeks happen before the extractor reads a byte: its reader closes elements only going
    // forwards, so a jump to the end and back after it has started would nest everything wrongly
    @Override
    public int read(final ExtractorInput input, final PositionHolder seekPosition) throws IOException {
        if (state == STATE_READ_HEAD) {
            if (input.getLength() == C.LENGTH_UNSET || input.getPosition() != 0) {
                state = STATE_DONE;
            } else {
                final long chained = chainedSeekHead(peek(input));
                state = STATE_DONE;
                if (chained != C.POSITION_UNSET && chained < input.getLength()) {
                    state = STATE_READ_CHAINED;
                    seekPosition.position = chained;
                    return RESULT_SEEK;
                }
            }
        } else if (state == STATE_READ_CHAINED) {
            state = STATE_DONE;
            final long cues = cuesIn(peek(input));
            if (cues != C.POSITION_UNSET) {
                matroska.setCuesContentPosition(cues);
            }
            // back to the start, where the extractor expects to begin
            seekPosition.position = 0;
            return RESULT_SEEK;
        }
        return super.read(input, seekPosition);
    }

    @Override
    public void seek(final long position, final long timeUs) {
        // a reload from the start reads the heads again; any other seek is the film's own
        if (position == 0 && state == STATE_READ_CHAINED) {
            state = STATE_READ_HEAD;
        }
        super.seek(position, timeUs);
    }

    private static byte[] peek(final ExtractorInput input) throws IOException {
        final byte[] buffer = new byte[PEEK_BYTES];
        int read = 0;
        try {
            while (read < buffer.length) {
                final int count = input.peek(buffer, read, buffer.length - read);
                if (count == C.RESULT_END_OF_INPUT) {
                    break;
                }
                read += count;
            }
        } finally {
            input.resetPeekPosition();
        }
        return read == buffer.length ? buffer : Arrays.copyOf(buffer, read);
    }

    // the second SeekHead's absolute position, only when the first one names no Cues of its own
    private long chainedSeekHead(final byte[] head) {
        try {
            final Ebml reader = new Ebml(head);
            if (reader.id() != ID_EBML_HEADER) {
                return C.POSITION_UNSET;
            }
            reader.skip(reader.size());
            while (true) {
                final long id = reader.id();
                final long size = reader.size();
                if (id == ID_SEGMENT) {
                    break;
                }
                reader.skip(size);
            }
            segmentContentPosition = reader.at;
            while (true) {
                final long id = reader.id();
                final long size = reader.size();
                if (id == ID_SEEK_HEAD) {
                    final long[] found = seekHead(reader, size);
                    return found[0] != C.POSITION_UNSET || found[1] == C.POSITION_UNSET
                            ? C.POSITION_UNSET : segmentContentPosition + found[1];
                }
                reader.skip(size);
            }
        } catch (Exception e) {
            // not a file shaped this way: the extractor reads it as it always did
            return C.POSITION_UNSET;
        }
    }

    private long cuesIn(final byte[] chained) {
        try {
            final Ebml reader = new Ebml(chained);
            if (reader.id() != ID_SEEK_HEAD) {
                return C.POSITION_UNSET;
            }
            final long[] found = seekHead(reader, reader.size());
            return found[0] == C.POSITION_UNSET ? C.POSITION_UNSET : segmentContentPosition + found[0];
        } catch (Exception e) {
            return C.POSITION_UNSET;
        }
    }

    // {cues, chained SeekHead}, each relative to the Segment, or unset
    private static long[] seekHead(final Ebml reader, final long size) throws IOException {
        final long[] found = {C.POSITION_UNSET, C.POSITION_UNSET};
        final long end = reader.at + size;
        while (reader.at < end) {
            final long id = reader.id();
            final long entrySize = reader.size();
            if (id != ID_SEEK) {
                reader.skip(entrySize);
                continue;
            }
            final long entryEnd = reader.at + entrySize;
            long seekId = C.POSITION_UNSET;
            long position = C.POSITION_UNSET;
            while (reader.at < entryEnd) {
                final long childId = reader.id();
                final long childSize = reader.size();
                if (childId == ID_SEEK_ID) {
                    seekId = reader.uint(childSize);
                } else if (childId == ID_SEEK_POSITION) {
                    position = reader.uint(childSize);
                } else {
                    reader.skip(childSize);
                }
            }
            if (position == C.POSITION_UNSET) {
                continue;
            }
            if (seekId == ID_CUES) {
                found[0] = position;
            } else if (seekId == ID_SEEK_HEAD) {
                found[1] = position;
            }
        }
        return found;
    }

    // just enough EBML over a byte array: ids keep their marker bits, sizes drop them
    private static final class Ebml {
        private final byte[] bytes;
        long at;

        Ebml(final byte[] bytes) {
            this.bytes = bytes;
        }

        private int next() throws EOFException {
            if (at >= bytes.length) {
                throw new EOFException();
            }
            return bytes[(int) at++] & 0xFF;
        }

        long id() throws IOException {
            final int first = next();
            int mask = 0x80;
            int length = 1;
            while ((first & mask) == 0) {
                mask >>= 1;
                if (++length > 4) {
                    throw new IOException("bad id");
                }
            }
            long value = first;
            for (int i = 1; i < length; i++) {
                value = (value << 8) | next();
            }
            return value;
        }

        long size() throws IOException {
            final int first = next();
            int mask = 0x80;
            int length = 1;
            while ((first & mask) == 0) {
                mask >>= 1;
                if (++length > 8) {
                    throw new IOException("bad size");
                }
            }
            long value = first & (mask - 1);
            for (int i = 1; i < length; i++) {
                value = (value << 8) | next();
            }
            return value;
        }

        long uint(final long size) throws IOException {
            if (size < 1 || size > 8) {
                throw new IOException("bad uint");
            }
            long value = 0;
            for (int i = 0; i < size; i++) {
                value = (value << 8) | next();
            }
            return value;
        }

        void skip(final long size) throws EOFException {
            if (size < 0 || at + size > bytes.length) {
                throw new EOFException();
            }
            at += size;
        }
    }
}

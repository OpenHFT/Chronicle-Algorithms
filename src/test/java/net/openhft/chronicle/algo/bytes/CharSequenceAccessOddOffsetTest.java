/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.algo.hashing.LongHashFunction;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

/**
 * {@link CharSequenceAccess} presents a {@link CharSequence} as its UTF-16 bytes in the chosen byte
 * order. Every read must return those bytes at any offset, including odd offsets that start in
 * the middle of a char.
 */
class CharSequenceAccessOddOffsetTest {

    @Test
    void wideCharacterIndexIsRejectedBeforeReadingTheSequence() {
        CharSequence sequence = mock(CharSequence.class);
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            ReadAccess<CharSequence> access = Accessor.checkedCharSequenceAccess(order).access();
            assertThrows(IndexOutOfBoundsException.class,
                    () -> access.readChar(sequence, Long.MAX_VALUE - 1));
        }
    }
    // non-ASCII chars so that both bytes of each char are non-zero and distinct
    private static final String TEXT = "\u0141\u0263\u0385\u04a7\u05c9\u06eb\u070d\u082f\u0951\u0a73";

    @Test
    void littleEndianMatchesUtf16LeBytesAtEveryOffset() {
        assertMatchesBytes(ByteOrder.LITTLE_ENDIAN, TEXT.getBytes(StandardCharsets.UTF_16LE));
    }

    @Test
    void bigEndianMatchesUtf16BeBytesAtEveryOffset() {
        assertMatchesBytes(ByteOrder.BIG_ENDIAN, TEXT.getBytes(StandardCharsets.UTF_16BE));
    }

    @Test
    void hashAtOddOffsetMatchesHashOfTheSameBytes() {
        ReadAccess<CharSequence> access =
                Accessor.checkedCharSequenceAccess(ByteOrder.LITTLE_ENDIAN).access();
        byte[] bytes = TEXT.getBytes(StandardCharsets.UTF_16LE);
        LongHashFunction hash = LongHashFunction.xx_r39();
        for (int off = 0; off < 4; off++) {
            for (int len : new int[]{1, 2, 3, 4, 7, 8, 9, 15}) {
                assertEquals(hash.hashBytes(bytes, off, len), hash.hash(TEXT, access, off, len),
                        "off=" + off + " len=" + len);
            }
        }
    }

    private static void assertMatchesBytes(ByteOrder order, byte[] bytes) {
        CharSequenceAccess access = CharSequenceAccess.charSequenceAccess(order);
        ByteBuffer expected = ByteBuffer.wrap(bytes).order(order);
        for (int off = 0; off + 8 <= bytes.length; off++) {
            String at = order + " offset " + off;
            assertEquals(expected.getLong(off), access.readLong(TEXT, off), at);
            assertEquals(expected.getInt(off), access.readInt(TEXT, off), at);
            assertEquals(expected.getInt(off) & 0xFFFFFFFFL, access.readUnsignedInt(TEXT, off), at);
            assertEquals(expected.getShort(off), access.readShort(TEXT, off), at);
            assertEquals(expected.getShort(off) & 0xFFFF, access.readUnsignedShort(TEXT, off), at);
            assertEquals(expected.getChar(off), access.readChar(TEXT, off), at);
            assertEquals(expected.get(off), access.readByte(TEXT, off), at);
        }
    }
}

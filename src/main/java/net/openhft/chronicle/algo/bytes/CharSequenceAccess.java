/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import java.nio.ByteOrder;

import static java.nio.ByteOrder.BIG_ENDIAN;
import static java.nio.ByteOrder.LITTLE_ENDIAN;

/**
 * Abstract class providing read access to {@link CharSequence} with support for different byte orders.
 * <p>
 * The sequence is presented as its UTF-16 bytes in the chosen byte order: byte offset {@code 2 * i}
 * and {@code 2 * i + 1} are the two bytes of {@code charAt(i)}. Multi-byte reads at an odd offset
 * start in the middle of a char and are assembled from single bytes.
 */
abstract class CharSequenceAccess implements ReadAccess<CharSequence> {

    // Private constructor to prevent instantiation
    private CharSequenceAccess() {
    }

    /**
     * Returns an instance of CharSequenceAccess based on the given byte order.
     *
     * @param order the byte order
     * @return an instance of CharSequenceAccess
     */
    public static CharSequenceAccess charSequenceAccess(ByteOrder order) {
        return order == LITTLE_ENDIAN ?
                LittleEndianCharSequenceAccess.INSTANCE :
                BigEndianCharSequenceAccess.INSTANCE;
    }

    /**
     * Converts the given byte offset to a char index without truncation.
     *
     * @param offset the offset
     * @return the index
     * @throws IndexOutOfBoundsException if the char index is outside the int range
     */
    private static int ix(long offset) {
        long i = offset >> 1;
        int index = (int) i;
        if (index != i)
            throw new IndexOutOfBoundsException("offset " + offset + " is outside the int range");
        return index;
    }

    /**
     * Reads a long value from the input CharSequence at the given offset with specified character offsets.
     *
     * @param input    the input CharSequence
     * @param offset   the offset
     * @param char0Off the offset for the first character
     * @param char1Off the offset for the second character
     * @param char2Off the offset for the third character
     * @param char3Off the offset for the fourth character
     * @return the long value
     */
    private static long getLong(CharSequence input, long offset,
                                int char0Off, int char1Off, int char2Off, int char3Off) {
        int base = ix(offset);
        long char0 = input.charAt(base + char0Off);
        long char1 = input.charAt(base + char1Off);
        long char2 = input.charAt(base + char2Off);
        long char3 = input.charAt(base + char3Off);
        return char0 | (char1 << 16) | (char2 << 32) | (char3 << 48);
    }

    /**
     * Reads an unsigned int value from the input CharSequence at the given offset with specified character offsets.
     *
     * @param input    the input CharSequence
     * @param offset   the offset
     * @param char0Off the offset for the first character
     * @param char1Off the offset for the second character
     * @return the unsigned int value
     */
    private static long getUnsignedInt(CharSequence input, long offset,
                                       int char0Off, int char1Off) {
        int base = ix(offset);
        long char0 = input.charAt(base + char0Off);
        long char1 = input.charAt(base + char1Off);
        return char0 | (char1 << 16);
    }

    /**
     * Reads an unsigned byte value from the input CharSequence at the given offset and shift.
     *
     * @param input  the input CharSequence
     * @param offset the offset
     * @param shift  the shift value
     * @return the unsigned byte value
     */
    private static int getUnsignedByte(CharSequence input, long offset, int shift) {
        return (input.charAt(ix(offset)) >> shift) & 0xFF;
    }

    /**
     * Reads {@code bytes} bytes starting at an odd {@code offset}, which straddles chars, and
     * combines them in this access's byte order.
     *
     * @param input  the input CharSequence
     * @param offset the odd byte offset
     * @param bytes  the number of bytes to read, at most 8
     * @return the unsigned value of the bytes
     */
    long readUnaligned(CharSequence input, long offset, int bytes) {
        long value = 0;
        if (byteOrder(input) == LITTLE_ENDIAN) {
            for (int i = bytes - 1; i >= 0; i--)
                value = (value << 8) | readUnsignedByte(input, offset + i);
        } else {
            for (int i = 0; i < bytes; i++)
                value = (value << 8) | readUnsignedByte(input, offset + i);
        }
        return value;
    }

    /**
     * Reads an int value from the input CharSequence at the given offset.
     *
     * @param input  the input CharSequence
     * @param offset the offset
     * @return the int value
     */
    @Override
    public int readInt(CharSequence input, long offset) {
        return (int) readUnsignedInt(input, offset);
    }

    /**
     * Reads an unsigned short value from the input CharSequence at the given offset.
     *
     * @param input  the input CharSequence
     * @param offset the offset
     * @return the unsigned short value
     */
    @Override
    public int readUnsignedShort(CharSequence input, long offset) {
        if ((offset & 1) != 0)
            return (int) readUnaligned(input, offset, 2);
        return input.charAt(ix(offset));
    }

    /**
     * Reads a short value from the input CharSequence at the given offset.
     *
     * @param input  the input CharSequence
     * @param offset the offset
     * @return the short value
     */
    @Override
    public short readShort(CharSequence input, long offset) {
        return (short) readUnsignedShort(input, offset);
    }

    /**
     * Reads a byte value from the input CharSequence at the given offset.
     *
     * @param input  the input CharSequence
     * @param offset the offset
     * @return the byte value
     */
    @Override
    public byte readByte(CharSequence input, long offset) {
        return (byte) readUnsignedByte(input, offset);
    }

    /**
     * Little-endian implementation of CharSequenceAccess.
     */
    static class LittleEndianCharSequenceAccess extends CharSequenceAccess {
        static final CharSequenceAccess INSTANCE = new LittleEndianCharSequenceAccess();

        private LittleEndianCharSequenceAccess() {
        }

        @Override
        public long readLong(CharSequence input, long offset) {
            if ((offset & 1) != 0)
                return readUnaligned(input, offset, 8);
            return getLong(input, offset, 0, 1, 2, 3);
        }

        @Override
        public long readUnsignedInt(CharSequence input, long offset) {
            if ((offset & 1) != 0)
                return readUnaligned(input, offset, 4);
            return getUnsignedInt(input, offset, 0, 1);
        }

        @Override
        public int readUnsignedByte(CharSequence input, long offset) {
            return getUnsignedByte(input, offset, ((int) offset & 1) << 3);
        }

        @Override
        public ByteOrder byteOrder(CharSequence input) {
            return LITTLE_ENDIAN;
        }
    }

    /**
     * Big-endian implementation of CharSequenceAccess.
     */
    static class BigEndianCharSequenceAccess extends CharSequenceAccess {
        static final CharSequenceAccess INSTANCE = new BigEndianCharSequenceAccess();

        private BigEndianCharSequenceAccess() {
        }

        @Override
        public long readLong(CharSequence input, long offset) {
            if ((offset & 1) != 0)
                return readUnaligned(input, offset, 8);
            return getLong(input, offset, 3, 2, 1, 0);
        }

        @Override
        public long readUnsignedInt(CharSequence input, long offset) {
            if ((offset & 1) != 0)
                return readUnaligned(input, offset, 4);
            return getUnsignedInt(input, offset, 1, 0);
        }

        @Override
        public int readUnsignedByte(CharSequence input, long offset) {
            return getUnsignedByte(input, offset, (((int) offset & 1) ^ 1) << 3);
        }

        @Override
        public ByteOrder byteOrder(CharSequence input) {
            return BIG_ENDIAN;
        }
    }
}

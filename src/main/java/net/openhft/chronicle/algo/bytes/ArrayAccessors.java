/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.core.Memory;
import net.openhft.chronicle.core.OS;

/**
 * Safe {@link Accessor} implementations for primitive arrays.
 * <p>
 * Each nested enum captures the base offset for its array type and reuses {@link NativeAccess}
 * to provide fast indexed access without intermediate bounds checks.
 */
final class ArrayAccessors {

    // Base offsets for each primitive array type
    static final long BOOLEAN_BASE;
    static final long BYTE_BASE;
    static final long CHAR_BASE;
    static final long SHORT_BASE;
    static final long INT_BASE;
    static final long LONG_BASE;
    static final long FLOAT_BASE;
    static final long DOUBLE_BASE;

    static {
        BOOLEAN_BASE = safeArrayBaseOffset(boolean[].class);
        BYTE_BASE = safeArrayBaseOffset(byte[].class);
        CHAR_BASE = safeArrayBaseOffset(char[].class);
        SHORT_BASE = safeArrayBaseOffset(short[].class);
        INT_BASE = safeArrayBaseOffset(int[].class);
        LONG_BASE = safeArrayBaseOffset(long[].class);
        FLOAT_BASE = safeArrayBaseOffset(float[].class);
        DOUBLE_BASE = safeArrayBaseOffset(double[].class);
    }

    // Private constructor to prevent instantiation
    private ArrayAccessors() {
    }

    private static long safeArrayBaseOffset(Class<?> arrayType) {
        try {
            Memory memory = OS.memory();
            if (memory != null) {
                return memory.arrayBaseOffset(arrayType);
            }
        } catch (Throwable ignored) {
            // Fall back to a synthetic base offset when Unsafe.arrayBaseOffset is denied.
        }
        return 16L;
    }

    /**
     * Accessor for {@code boolean[]} using native memory offsets.
     */
    enum Boolean implements Accessor.Full<boolean[], boolean[]> {
        INSTANCE;

        /**
         * Provides the access instance for boolean arrays.
         *
         * @return the {@link Access} instance for boolean arrays
         */
        @Override
        public Access<boolean[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given boolean array.
         *
         * @param source the source boolean array
         * @return the handle for the given boolean array
         */
        @Override
        public boolean[] handle(boolean[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the boolean array.
         *
         * @param source the source boolean array
         * @param index  the index in the boolean array
         * @return the offset for the given index
         */
        @Override
        public long offset(boolean[] source, long index) {
            return BOOLEAN_BASE + index;
        }
    }

    /**
     * Accessor for {@code byte[]} using native memory offsets.
     */
    enum Byte implements Accessor.Full<byte[], byte[]> {
        INSTANCE;

        /**
         * Provides the access instance for byte arrays.
         *
         * @return the {@link Access} instance for byte arrays
         */
        @Override
        public Access<byte[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given byte array.
         *
         * @param source the source byte array
         * @return the handle for the given byte array
         */
        @Override
        public byte[] handle(byte[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the byte array.
         *
         * @param source the source byte array
         * @param index  the index in the byte array
         * @return the offset for the given index
         */
        @Override
        public long offset(byte[] source, long index) {
            return BYTE_BASE + index;
        }
    }

    /**
     * Accessor for {@code char[]} using native memory offsets.
     */
    enum Char implements Accessor.Full<char[], char[]> {
        INSTANCE;

        /**
         * Provides the access instance for char arrays.
         *
         * @return the {@link Access} instance for char arrays
         */
        @Override
        public Access<char[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given char array.
         *
         * @param source the source char array
         * @return the handle for the given char array
         */
        @Override
        public char[] handle(char[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the char array.
         *
         * @param source the source char array
         * @param index  the index in the char array
         * @return the offset for the given index
         */
        @Override
        public long offset(char[] source, long index) {
            return CHAR_BASE + (index * 2L);
        }

        /**
         * Converts the size in the source domain to size in bytes.
         *
         * @param size size in the source type domain
         * @return number of bytes corresponding to the given size in the source type domain
         */
        @Override
        public long size(long size) {
            return size * 2L;
        }
    }

    /**
     * Accessor for {@code short[]} using native memory offsets.
     */
    enum Short implements Accessor.Full<short[], short[]> {
        INSTANCE;

        /**
         * Provides the access instance for short arrays.
         *
         * @return the {@link Access} instance for short arrays
         */
        @Override
        public Access<short[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given short array.
         *
         * @param source the source short array
         * @return the handle for the given short array
         */
        @Override
        public short[] handle(short[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the short array.
         *
         * @param source the source short array
         * @param index  the index in the short array
         * @return the offset for the given index
         */
        @Override
        public long offset(short[] source, long index) {
            return SHORT_BASE + (index * 2L);
        }

        /**
         * Converts the size in the source domain to size in bytes.
         *
         * @param size size in the source type domain
         * @return number of bytes corresponding to the given size in the source type domain
         */
        @Override
        public long size(long size) {
            return size * 2L;
        }
    }

    /**
     * Enum providing full Accessor implementation for int arrays.
     */
    enum Int implements Accessor.Full<int[], int[]> {
        INSTANCE;

        /**
         * Provides the access instance for int arrays.
         *
         * @return the {@link Access} instance for int arrays
         */
        @Override
        public Access<int[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given int array.
         *
         * @param source the source int array
         * @return the handle for the given int array
         */
        @Override
        public int[] handle(int[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the int array.
         *
         * @param source the source int array
         * @param index  the index in the int array
         * @return the offset for the given index
         */
        @Override
        public long offset(int[] source, long index) {
            return INT_BASE + (index * 4L);
        }

        /**
         * Converts the size in the source domain to size in bytes.
         *
         * @param size size in the source type domain
         * @return number of bytes corresponding to the given size in the source type domain
         */
        @Override
        public long size(long size) {
            return size * 4L;
        }
    }

    /**
     * Enum providing full Accessor implementation for long arrays.
     */
    enum Long implements Accessor.Full<long[], long[]> {
        INSTANCE;

        /**
         * Provides the access instance for long arrays.
         *
         * @return the {@link Access} instance for long arrays
         */
        @Override
        public Access<long[]> access() {
            return NativeAccess.instance();
        }

        /**
         * Returns the handle for the given long array.
         *
         * @param source the source long array
         * @return the handle for the given long array
         */
        @Override
        public long[] handle(long[] source) {
            return source;
        }

        /**
         * Computes the offset for the given index in the long array.
         *
         * @param source the source long array
         * @param index  the index in the long array
         * @return the offset for the given index
         */
        @Override
        public long offset(long[] source, long index) {
            return LONG_BASE + (index * 8L);
        }

        /**
         * Converts the size in the source domain to size in bytes.
         *
         * @param size size in the source type domain
         * @return number of bytes corresponding to the given size in the source type domain
         */
        @Override
        public long size(long size) {
            return size * 8L;
        }
    }
}

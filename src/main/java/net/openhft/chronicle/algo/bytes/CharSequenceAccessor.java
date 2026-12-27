/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.core.Jvm;

import java.nio.ByteOrder;

/**
 * Abstract class providing read access to {@link CharSequence} with support for different byte orders.
 * It provides a framework for accessing character sequences in either little-endian or big-endian byte order.
 */
abstract class CharSequenceAccessor
        implements Accessor.Read<CharSequence, CharSequence> {

    // Accessor for String instances: the char[] value on Java 8 when Unsafe is available,
    // the CharSequence chars on Java 9+ or when Unsafe is denied
    static final Accessor.Read<? super String, ?> stringAccessor;

    // Singleton instance for little-endian CharSequenceAccessor
    static final CharSequenceAccessor LITTLE_ENDIAN = new CharSequenceAccessor() {
        @Override
        public ReadAccess<CharSequence> access() {
            return CharSequenceAccess.LittleEndianCharSequenceAccess.INSTANCE;
        }
    };

    // Singleton instance for big-endian CharSequenceAccessor
    static final CharSequenceAccessor BIG_ENDIAN = new CharSequenceAccessor() {
        @Override
        public ReadAccess<CharSequence> access() {
            return CharSequenceAccess.BigEndianCharSequenceAccess.INSTANCE;
        }
    };

    static {
        // On Java 9+ String.value is a byte[] that holds either LATIN1 (one byte per char) or
        // UTF16 data, so it cannot be read as a char[]. Also fall back when Unsafe is denied.
        if (!Jvm.isJava9Plus() && HotSpotStringAccessor.AVAILABLE)
            stringAccessor = HotSpotStringAccessor.JAVA8;
        else
            stringAccessor = nativeCharSequenceAccessor();
    }

    // Private constructor to prevent instantiation
    private CharSequenceAccessor() {
    }

    /**
     * Returns a native CharSequenceAccessor based on the system's native byte order.
     *
     * @return a CharSequenceAccessor instance corresponding to the native byte order
     */
    static CharSequenceAccessor nativeCharSequenceAccessor() {
        return ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN ? LITTLE_ENDIAN : BIG_ENDIAN;
    }

    /**
     * Returns the given CharSequence as the handle.
     *
     * @param source the source CharSequence
     * @return the given CharSequence
     */
    @Override
    public CharSequence handle(CharSequence source) {
        return source;
    }

    /**
     * Converts the given index to an offset in bytes.
     *
     * @param source the source CharSequence
     * @param index  the index
     * @return the offset in bytes
     */
    @Override
    public long offset(CharSequence source, long index) {
        return index * 2L;
    }

    /**
     * Converts the given size in characters to size in bytes.
     *
     * @param size the size in characters
     * @return the size in bytes
     */
    @Override
    public long size(long size) {
        return size * 2L;
    }
}

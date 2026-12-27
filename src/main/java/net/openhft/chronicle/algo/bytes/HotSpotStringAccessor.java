/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.Memory;
import net.openhft.chronicle.core.OS;

import java.lang.reflect.Field;

/**
 * Provides read access to the underlying {@code char[]} value array of a Java 8 {@link String}.
 * On Java 9+ (Compact Strings, where {@code value} is a {@code byte[]}) or when
 * {@code sun.misc.Unsafe} object-field offsets are denied, {@link #AVAILABLE} is {@code false}
 * and {@link CharSequenceAccessor} falls back to safe {@link CharSequence} access without
 * internal reflection or {@code Unsafe}.
 *
 * @param <T> the type of the underlying value array, {@code char[]}
 */
final class HotSpotStringAccessor<T> implements Accessor.Read<String, T> {

    // Singleton instance for Java 8 (char array) string representation
    public static final HotSpotStringAccessor<char[]> JAVA8 = new HotSpotStringAccessor<>();

    // Singleton instance retained for package compatibility
    public static final HotSpotStringAccessor<byte[]> JAVA9PLUS = new HotSpotStringAccessor<>();

    static final boolean AVAILABLE;
    // Offset of the value field within the String class
    private static final long valueOffset;

    static {
        long offset = -1L;
        boolean available = false;
        if (!Jvm.isJava9Plus()) {
            try {
                // Retrieve the offset of the value field within the String class
                Field valueField = String.class.getDeclaredField("value");
                Memory memory = OS.memory();
                if (valueField.getType() == char[].class && memory != null) {
                    offset = memory.objectFieldOffset(valueField);
                    available = offset >= 0L;
                }
            } catch (Throwable ignored) {
                // Fall back to safe CharSequenceAccessor when String internals or Unsafe are unavailable.
            }
        }
        valueOffset = offset;
        AVAILABLE = available;
    }

    // Private constructor to prevent instantiation
    private HotSpotStringAccessor() {
    }

    /**
     * Returns the access implementation for the underlying value array.
     *
     * @return the ReadAccess implementation for the underlying value array
     */
    @Override
    public ReadAccess<T> access() {
        return NativeAccess.instance();
    }

    /**
     * Retrieves the underlying value array from the given String instance.
     *
     * @param source the source String instance
     * @return the underlying value array
     */
    @SuppressWarnings("unchecked")
    @Override
    public T handle(String source) {
        if (!AVAILABLE) {
            throw new UnsupportedOperationException(
                    "HotSpotStringAccessor is unavailable on Java 9+ or when sun.misc.Unsafe is denied");
        }
        return OS.memory().getObject(source, valueOffset);
    }

    /**
     * Converts the given index to an offset in the underlying value array.
     *
     * @param source the source String instance
     * @param index  the index in the String
     * @return the offset in the underlying value array
     */
    @Override
    public long offset(String source, long index) {
        return ArrayAccessors.Char.INSTANCE.offset(null, index);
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

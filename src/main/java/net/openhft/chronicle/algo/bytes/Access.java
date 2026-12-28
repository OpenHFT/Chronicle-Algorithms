/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.bytes.BytesStore;
import net.openhft.chronicle.bytes.RandomDataInput;

import java.nio.ByteBuffer;

/**
 * Combines {@link ReadAccess} and {@link WriteAccess} for a given handle type.
 * <p>
 * Provides factory methods for common access strategies (native memory, {@link ByteBuffer},
 * {@link net.openhft.chronicle.bytes.BytesStore}) and utility helpers for copying or comparing
 * regions using arbitrary access implementations.
 *
 * @param <T> the type of the object to be accessed
 */
public interface Access<T> extends ReadAccess<T>, WriteAccess<T> {

    /**
     * Returns an instance of NativeAccess.
     *
     * @param <T> the type of the object to be accessed
     * @return an instance of NativeAccess
     */
    static <T> Access<T> nativeAccess() {
        return NativeAccess.instance();
    }

    /**
     * Returns an instance of ByteBufferAccess.
     *
     * @return an instance of ByteBufferAccess
     */
    static Access<ByteBuffer> checkedByteBufferAccess() {
        return ByteBufferAccess.INSTANCE;
    }

    /**
     * Returns an instance of BytesAccess for BytesStore.
     *
     * @param <B> the type of BytesStore
     * @param <U> the underlying type of the BytesStore
     * @return an instance of BytesAccess for BytesStore
     */
    @SuppressWarnings("unchecked")
    static <B extends BytesStore<B, U>, U> Access<B> checkedBytesStoreAccess() {
        return (Access<B>) BytesAccesses.Full.INSTANCE;
    }

    /**
     * Returns an instance of RandomDataInputReadAccess.
     *
     * @return an instance of RandomDataInputReadAccess
     */
    static ReadAccess<RandomDataInput> checkedRandomDataInputAccess() {
        return BytesAccesses.RandomDataInputReadAccessEnum.INSTANCE;
    }

    /**
     * Copy bytes between two addressable regions using their respective access strategies.
     * Copies forwards in 8/4/2/1 byte chunks. Supply disjoint regions, since a write into
     * an overlapping destination can overwrite bytes that have yet to be read.
     * An exact self-copy with the same access, handle and offset returns immediately.
     */
    static <S, T> void copy(final ReadAccess<S> sourceAccess,
                            final S source,
                            final long sourceOffset,
                            final WriteAccess<T> targetAccess,
                            final T target,
                            final long targetOffset,
                            final long len) {
        // If the source and target are the same and the offsets are the same, no need to copy
        if (targetAccess == sourceAccess && target == source && targetOffset == sourceOffset)
            return;
        boolean reverse = len > 1 && sourceAccess.byteOrder(source) != targetAccess.byteOrder(target);
        long i = 0;
        while (len - i >= 8L) {
            long value = sourceAccess.readLong(source, sourceOffset + i);
            targetAccess.writeLong(target, targetOffset + i, reverse ? Long.reverseBytes(value) : value);
            i += 8L;
        }
        if (len - i >= 4L) {
            int value = sourceAccess.readInt(source, sourceOffset + i);
            targetAccess.writeInt(target, targetOffset + i, reverse ? Integer.reverseBytes(value) : value);
            i += 4L;
        }
        if (len - i >= 2L) {
            short value = sourceAccess.readShort(source, sourceOffset + i);
            targetAccess.writeShort(target, targetOffset + i, reverse ? Short.reverseBytes(value) : value);
            i += 2L;
        }
        if (i < len) {
            targetAccess.writeByte(target, targetOffset + i, sourceAccess.readByte(source, sourceOffset + i));
        }
    }

    /**
     * Compare bytes between two regions, using the provided {@link ReadAccess} strategies.
     *
     * @return true if all bytes in the range match
     */
    static <T, U> boolean equivalent(final ReadAccess<T> access1,
                                     final T handle1,
                                     final long offset1,
                                     final ReadAccess<U> access2,
                                     final U handle2,
                                     final long offset2,
                                     final long len) {
        if (len >= Long.BYTES && access1 == ByteBufferAccess.INSTANCE && access2 == ByteBufferAccess.INSTANCE) {
            ByteBuffer left = (ByteBuffer) handle1;
            ByteBuffer right = (ByteBuffer) handle2;
            if (left.order() == right.order() && offset1 >= 0 && offset2 >= 0
                    && len <= left.limit() - offset1 && len <= right.limit() - offset2)
                return ByteBufferAccess.equalRange(left, (int) offset1, right, (int) offset2, (int) len);
        }
        boolean reverse = len > 1 && access1.byteOrder(handle1) != access2.byteOrder(handle2);
        long i = 0;
        while (len - i >= 8L) {
            long value = access1.readLong(handle1, offset1 + i);
            if ((reverse ? Long.reverseBytes(value) : value) != access2.readLong(handle2, offset2 + i))
                return false;
            i += 8L;
        }
        if (len - i >= 4L) {
            int value = access1.readInt(handle1, offset1 + i);
            if ((reverse ? Integer.reverseBytes(value) : value) != access2.readInt(handle2, offset2 + i))
                return false;
            i += 4L;
        }
        if (len - i >= 2L) {
            short value = access1.readShort(handle1, offset1 + i);
            if ((reverse ? Short.reverseBytes(value) : value) != access2.readShort(handle2, offset2 + i))
                return false;
            i += 2L;
        }
        if (i < len) {
            return access1.readByte(handle1, offset1 + i) == access2.readByte(handle2, offset2 + i);
        }
        return true;
    }

    /**
     * Compares and swaps an int value atomically.
     *
     * @param handle   the handle to the underlying data structure
     * @param offset   the offset within the data structure
     * @param expected the expected int value
     * @param value    the new int value to set if the current value equals the expected value
     * @return true if the swap was successful, false otherwise
     */
    boolean compareAndSwapInt(T handle, long offset, int expected, int value);

    /**
     * Compares and swaps a long value atomically.
     *
     * @param handle   the handle to the underlying data structure
     * @param offset   the offset within the data structure
     * @param expected the expected long value
     * @param value    the new long value to set if the current value equals the expected value
     * @return true if the swap was successful, false otherwise
     */
    boolean compareAndSwapLong(T handle, long offset, long expected, long value);
}

/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bitset;

import net.openhft.chronicle.algo.bytes.Access;
import net.openhft.chronicle.core.Jvm;

import static java.lang.Long.numberOfLeadingZeros;
import static java.lang.Long.numberOfTrailingZeros;
import static net.openhft.chronicle.algo.MemoryUnit.LONGS;
import static net.openhft.chronicle.algo.bitset.SingleThreadedFlatBitSetFrame.*;

/**
 * A bit set frame over shared storage with compare-and-swap updates to individual bits.
 * A range operation can update multiple words. Concurrent readers may observe an
 * intermediate state before the whole range has been updated.
 */
public final class ConcurrentFlatBitSetFrame implements BitSetFrame {
    private final long logicalSize;
    private final long longLength;
    private final long lastWordMask;

    /**
     * Constructs a {@code ConcurrentFlatBitSetFrame} with the specified logical size.
     * Backing storage ({@link #sizeInBytes()}) is rounded up to the next 64-bit word while
     * {@link #logicalSize()} and bounds checks enforce the caller's exact logical bit size.
     *
     * @param logicalSize the logical size in bits; must be positive
     * @throws IllegalArgumentException if {@code logicalSize <= 0}
     */
    public ConcurrentFlatBitSetFrame(long logicalSize) {
        if (logicalSize <= 0) {
            throw new IllegalArgumentException("Logical size should be positive, " +
                    logicalSize + " given");
        }
        this.logicalSize = logicalSize;
        this.longLength = ((logicalSize - 1) >>> 6) + 1;
        this.lastWordMask = ALL_ONES >>> -logicalSize;
    }

    private long maskSetBits(long longIndex, long word) {
        return longIndex == longLength - 1 ? word & lastWordMask : word;
    }

    private long maskClearBits(long longIndex, long word) {
        return longIndex == longLength - 1 ? (~word) & lastWordMask : ~word;
    }

    private long maskForClearRunSearch(long longIndex, long word) {
        return longIndex == longLength - 1 ? word | ~lastWordMask : word;
    }

    /**
     * Right shifts a long value with one-fill.
     *
     * @param l     the long value
     * @param shift the shift amount
     * @return the shifted long value
     */
    private static long rightShiftOneFill(long l, long shift) {
        return (l >> shift) | ~(ALL_ONES >>> shift);
    }

    /**
     * Left shifts a long value with one-fill.
     *
     * @param l     the long value
     * @param shift the shift amount
     * @return the shifted long value
     */
    private static long leftShiftOneFill(long l, long shift) {
        return (l << shift) | ((1L << shift) - 1L);
    }

    /**
     * Reads a long value from the given offset and index.
     *
     * @param <T>       the type of the handle
     * @param access    the access object
     * @param handle    the handle to the bit set
     * @param offset    the offset in the bit set
     * @param longIndex the index of the long to read
     * @return the long value read
     */
    private <T> long readLong(Access<T> access, T handle, long offset, long longIndex) {
        return access.readLong(handle, firstByte(offset, longIndex));
    }

    /**
     * Reads a volatile long value from the given offset and index.
     *
     * @param <T>       the type of the handle
     * @param access    the access object
     * @param handle    the handle to the bit set
     * @param offset    the offset in the bit set
     * @param longIndex the index of the long to read
     * @return the volatile long value read
     */
    private <T> long readVolatileLong(Access<T> access, T handle, long offset, long longIndex) {
        return access.readVolatileLong(handle, firstByte(offset, longIndex));
    }

    /**
     * Checks if the bit index is within bounds.
     *
     * @param bitIndex the bit index to check
     */
    private void checkIndex(long bitIndex) {
        if (bitIndex < 0 || bitIndex >= logicalSize) {
            throw new IndexOutOfBoundsException(
                    "index: " + bitIndex + ", logical size: " + logicalSize);
        }
    }

    /**
     * Checks if the from and to indices are within bounds.
     *
     * @param fromIndex        the starting index (inclusive)
     * @param exclusiveToIndex the ending index (exclusive)
     */
    private void checkFromTo(long fromIndex, long exclusiveToIndex) {
        if (fromIndex < 0 || fromIndex > exclusiveToIndex || exclusiveToIndex > logicalSize) {
            throw new IndexOutOfBoundsException(
                    "index range: [" + fromIndex + ", " + exclusiveToIndex + "), " +
                            "logical size: " + logicalSize);
        }
    }

    @Override
    public <T> void flip(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        // only 6 lowest-order bits used, JLS 15.19
        long mask = singleBit(bitIndex);
        while (true) {
            long l = access.readVolatileLong(handle, byteIndex);
            long l2 = l ^ mask; // Flip the bit
            if (access.compareAndSwapLong(handle, byteIndex, l, l2)) // Atomic operation
                return;
            Jvm.nanoPause();
        }
    }

    @Override
    public <T> void flipRange(Access<T> access, T handle, long offset,
                              long fromIndex, long exclusiveToIndex) {
        long fromLongIndex = longWithThisBit(fromIndex);
        long toIndex = exclusiveToIndex - 1;
        long toLongIndex = longWithThisBit(toIndex);
        checkFromTo(fromIndex, exclusiveToIndex);
        if (fromIndex == exclusiveToIndex)
            return;

        if (fromLongIndex != toLongIndex) {
            long firstFullLongIndex = fromLongIndex;
            if ((fromIndex & 63) != 0) {
                long fromByteIndex = firstByte(offset, fromLongIndex);
                long mask = higherBitsIncludingThis(fromIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, fromByteIndex);
                    long l2 = l ^ mask;
                    if (access.compareAndSwapLong(handle, fromByteIndex, l, l2))
                        break;
                    Jvm.nanoPause();
                }
                firstFullLongIndex++;
            }
            if ((exclusiveToIndex & 63) == 0) {
                for (long i = firstFullLongIndex; i <= toLongIndex; i++) {
                    while (true) {
                        long l = readVolatileLong(access, handle, offset, i);
                        long l2 = ~l;
                        if (access.compareAndSwapLong(handle, firstByte(offset, i), l, l2))
                            break;
                        Jvm.nanoPause();
                    }
                }
            } else {
                for (long i = firstFullLongIndex; i < toLongIndex; i++) {
                    while (true) {
                        long l = readVolatileLong(access, handle, offset, i);
                        long l2 = ~l;
                        if (access.compareAndSwapLong(handle, firstByte(offset, i), l, l2))
                            break;
                        Jvm.nanoPause();
                    }
                }
                long toByteIndex = firstByte(offset, toLongIndex);
                long mask = lowerBitsIncludingThis(toIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, toByteIndex);
                    long l2 = l ^ mask;
                    if (access.compareAndSwapLong(handle, toByteIndex, l, l2))
                        return;
                    Jvm.nanoPause();
                }
            }
        } else {
            long byteIndex = firstByte(offset, fromLongIndex);
            long mask = higherBitsIncludingThis(fromIndex) & lowerBitsIncludingThis(toIndex);
            while (true) {
                long l = access.readVolatileLong(handle, byteIndex);
                long l2 = l ^ mask;
                if (access.compareAndSwapLong(handle, byteIndex, l, l2))
                    return;
                Jvm.nanoPause();
            }
        }
    }

    @Override
    public <T> void set(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long mask = singleBit(bitIndex);
        while (true) {
            long l = access.readVolatileLong(handle, byteIndex);
            if ((l & mask) != 0) // If bit is already set, return
                return;
            long l2 = l | mask; // Set the bit
            if (access.compareAndSwapLong(handle, byteIndex, l, l2)) // Atomic operation
                return;
            Jvm.nanoPause();
        }
    }

    @Override
    public <T> boolean setIfClear(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long mask = singleBit(bitIndex);
        while (true) {
            long l = access.readVolatileLong(handle, byteIndex);
            long l2 = l | mask; // Set the bit
            if (l == l2) // If bit was already set, return false
                return false;
            if (access.compareAndSwapLong(handle, byteIndex, l, l2)) // Atomic operation
                return true;
            Jvm.nanoPause();
        }
    }

    @Override
    public <T> void setRange(Access<T> access, T handle, long offset,
                             long fromIndex, long exclusiveToIndex) {
        long fromLongIndex = longWithThisBit(fromIndex);
        long toIndex = exclusiveToIndex - 1;
        long toLongIndex = longWithThisBit(toIndex);
        checkFromTo(fromIndex, exclusiveToIndex);
        if (fromIndex == exclusiveToIndex)
            return;

        if (fromLongIndex != toLongIndex) {
            long firstFullLongIndex = fromLongIndex;
            if ((fromIndex & 63) != 0) {
                long fromByteIndex = firstByte(offset, fromLongIndex);
                long mask = higherBitsIncludingThis(fromIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, fromByteIndex);
                    long l2 = l | mask;
                    if (access.compareAndSwapLong(handle, fromByteIndex, l, l2))
                        break;
                    Jvm.nanoPause();
                }
                firstFullLongIndex++;
            }
            if ((exclusiveToIndex & 63) == 0) {
                for (long i = firstFullLongIndex; i <= toLongIndex; i++) {
                    access.writeOrderedLong(handle, firstByte(offset, i), ALL_ONES);
                }
            } else {
                for (long i = firstFullLongIndex; i < toLongIndex; i++) {
                    access.writeOrderedLong(handle, firstByte(offset, i), ALL_ONES);
                }
                long toByteIndex = firstByte(offset, toLongIndex);
                long mask = lowerBitsIncludingThis(toIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, toByteIndex);
                    long l2 = l | mask;
                    if (access.compareAndSwapLong(handle, toByteIndex, l, l2))
                        return;
                    Jvm.nanoPause();
                }
            }
        } else {
            long byteIndex = firstByte(offset, fromLongIndex);
            long mask = higherBitsIncludingThis(fromIndex) & lowerBitsIncludingThis(toIndex);
            while (true) {
                long l = access.readVolatileLong(handle, byteIndex);
                long l2 = l | mask;
                if (access.compareAndSwapLong(handle, byteIndex, l, l2))
                    return;
                Jvm.nanoPause();
            }
        }
    }

    @Override
    public <T> void setAll(Access<T> access, T handle, long offset) {
        // Set all logical bits to 1, leaving any trailing padding bits clear
        long lastLongIndex = longLength - 1;
        for (long i = 0; i < lastLongIndex; i++) {
            access.writeOrderedLong(handle, firstByte(offset, i), ALL_ONES);
        }
        access.writeOrderedLong(handle, firstByte(offset, lastLongIndex), lastWordMask);
    }

    @Override
    public <T> void clear(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long mask = singleBit(bitIndex);
        while (true) {
            long l = access.readVolatileLong(handle, byteIndex);
            if ((l & mask) == 0) // If the bit is already clear, return
                return;
            long l2 = l & ~mask; // Clear the bit
            if (access.compareAndSwapLong(handle, byteIndex, l, l2)) // Atomic operation
                return;
            Jvm.nanoPause();
        }
    }

    @Override
    public <T> boolean clearIfSet(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long mask = singleBit(bitIndex);
        while (true) {
            long l = access.readVolatileLong(handle, byteIndex);
            if ((l & mask) == 0) // If the bit is already clear, return false
                return false;
            long l2 = l & ~mask; // Clear the bit
            if (access.compareAndSwapLong(handle, byteIndex, l, l2)) // Atomic operation
                return true;
            Jvm.nanoPause();
        }
    }

    @Override
    public <T> void clearRange(Access<T> access, T handle, long offset,
                               long fromIndex, long exclusiveToIndex) {
        long fromLongIndex = longWithThisBit(fromIndex);
        long toIndex = exclusiveToIndex - 1;
        long toLongIndex = longWithThisBit(toIndex);
        checkFromTo(fromIndex, exclusiveToIndex);
        if (fromIndex == exclusiveToIndex)
            return;

        if (fromLongIndex != toLongIndex) {
            long firstFullLongIndex = fromLongIndex;
            if ((fromIndex & 63) != 0) {
                long fromByteIndex = firstByte(offset, fromLongIndex);
                long mask = lowerBitsExcludingThis(fromIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, fromByteIndex);
                    long l2 = l & mask;
                    if (access.compareAndSwapLong(handle, fromByteIndex, l, l2))
                        break;
                    Jvm.nanoPause();
                }
                firstFullLongIndex++;
            }
            if ((exclusiveToIndex & 63) == 0) {
                for (long i = firstFullLongIndex; i <= toLongIndex; i++) {
                    access.writeOrderedLong(handle, firstByte(offset, i), 0L);
                }
            } else {
                for (long i = firstFullLongIndex; i < toLongIndex; i++) {
                    access.writeOrderedLong(handle, firstByte(offset, i), 0L);
                }
                long toByteIndex = firstByte(offset, toLongIndex);
                long mask = higherBitsExcludingThis(toIndex);
                while (true) {
                    long l = access.readVolatileLong(handle, toByteIndex);
                    long l2 = l & mask;
                    if (access.compareAndSwapLong(handle, toByteIndex, l, l2))
                        return;
                    Jvm.nanoPause();
                }
            }
        } else {
            long byteIndex = firstByte(offset, fromLongIndex);
            long mask = lowerBitsExcludingThis(fromIndex) | higherBitsExcludingThis(toIndex);
            while (true) {
                long l = access.readVolatileLong(handle, byteIndex);
                long l2 = l & mask;
                if (access.compareAndSwapLong(handle, byteIndex, l, l2))
                    return;
                Jvm.nanoPause();
            }
        }
    }

    @Override
    public <T> void clearAll(Access<T> access, T handle, long offset) {
        // Clear all bits
        access.writeBytes(handle, offset, LONGS.toBytes(longLength), (byte) 0);
    }

    @Override
    public <T> boolean get(Access<T> access, T handle, long offset, long bitIndex) {
        checkIndex(bitIndex);
        long longIndex = longWithThisBit(bitIndex);
        long l = readVolatileLong(access, handle, offset, longIndex);
        return (l & (singleBit(bitIndex))) != 0; // Check if the bit is set
    }

    @Override
    public <T> boolean isRangeSet(Access<T> access, T handle, long offset,
                                  long fromIndex, long toIndex) {
        throw new UnsupportedOperationException();
    }

    @Override
    public <T> boolean isRangeClear(Access<T> access, T handle, long offset,
                                    long fromIndex, long toIndex) {
        throw new UnsupportedOperationException();
    }

    @Override
    public <T> long nextSetBit(Access<T> access, T handle, long offset, long fromIndex) {
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;
        long fromLongIndex = longWithThisBit(fromIndex);
        long l = maskSetBits(fromLongIndex, readVolatileLong(access, handle, offset, fromLongIndex)) >>> fromIndex;
        if (l != 0) {
            return fromIndex + numberOfTrailingZeros(l); // Return the index of the next set bit
        }
        for (long i = fromLongIndex + 1; i < longLength; i++) {
            l = maskSetBits(i, readLong(access, handle, offset, i));
            if (l != 0)
                return firstBit(i) + numberOfTrailingZeros(l); // Return the index of the next set bit
        }
        return NOT_FOUND;
    }

    @Override
    public Bits setBits() {
        return new SetBits();
    }

    @Override
    public BitSetAlgorithm algorithm() {
        return FlatBitSetAlgorithm.INSTANCE;
    }

    @Override
    public <T> long clearNextSetBit(Access<T> access, T handle, long offset, long fromIndex) {
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;
        long fromLongIndex = longWithThisBit(fromIndex);
        long fromByteIndex = firstByte(offset, fromLongIndex);
        while (true) {
            long w = access.readVolatileLong(handle, fromByteIndex);
            long l = maskSetBits(fromLongIndex, w) >>> fromIndex;
            if (l != 0) {
                long indexOfSetBit = fromIndex + numberOfTrailingZeros(l);
                long mask = singleBit(indexOfSetBit);
                if (access.compareAndSwapLong(handle, fromByteIndex, w, w ^ mask))
                    return indexOfSetBit; // Return the index of the cleared bit
                Jvm.nanoPause();
            } else {
                break;
            }
        }
        longLoop:
        for (long i = fromLongIndex + 1; i < longLength; i++) {
            long byteIndex = firstByte(offset, i);
            while (true) {
                long w = access.readLong(handle, byteIndex);
                long l = maskSetBits(i, w);
                if (l != 0) {
                    long indexOfSetBit = firstBit(i) + numberOfTrailingZeros(l);
                    long mask = singleBit(indexOfSetBit);
                    if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask))
                        return indexOfSetBit; // Return the index of the cleared bit
                    Jvm.nanoPause();
                } else {
                    continue longLoop;
                }
            }
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long nextClearBit(Access<T> access, T handle, long offset, long fromIndex) {
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;
        long fromLongIndex = longWithThisBit(fromIndex);
        long l = maskClearBits(fromLongIndex, readVolatileLong(access, handle, offset, fromLongIndex)) >>> fromIndex;
        if (l != 0) {
            return fromIndex + numberOfTrailingZeros(l); // Return the index of the next clear bit
        }
        for (long i = fromLongIndex + 1; i < longLength; i++) {
            l = maskClearBits(i, readLong(access, handle, offset, i));
            if (l != 0)
                return firstBit(i) + numberOfTrailingZeros(l); // Return the index of the next clear bit
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long setNextClearBit(Access<T> access, T handle, long offset, long fromIndex) {
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;
        long fromLongIndex = longWithThisBit(fromIndex);
        long fromByteIndex = firstByte(offset, fromLongIndex);
        while (true) {
            long w = access.readVolatileLong(handle, fromByteIndex);
            long l = maskClearBits(fromLongIndex, w) >>> fromIndex;
            if (l != 0) {
                long indexOfClearBit =
                        fromIndex + numberOfTrailingZeros(l);
                long mask = singleBit(indexOfClearBit);
                if (access.compareAndSwapLong(handle, fromByteIndex, w, w ^ mask))
                    return indexOfClearBit; // Return the index of the set bit
                Jvm.nanoPause();
            } else {
                break;
            }
        }
        longLoop:
        for (long i = fromLongIndex + 1; i < longLength; i++) {
            long byteIndex = firstByte(offset, i);
            while (true) {
                long w = access.readLong(handle, byteIndex);
                long l = maskClearBits(i, w);
                if (l != 0) {
                    long indexOfClearBit = firstBit(i) + numberOfTrailingZeros(l);
                    long mask = singleBit(indexOfClearBit);
                    if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask))
                        return indexOfClearBit; // Return the index of the set bit
                    Jvm.nanoPause();
                } else {
                    continue longLoop;
                }
            }
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long previousSetBit(Access<T> access, T handle, long offset, long fromIndex) {
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;
        long fromLongIndex;
        if (fromIndex >= logicalSize) {
            // Handle "index out of bounds" situation similar to java.util.BitSet
            fromIndex = logicalSize - 1;
            fromLongIndex = longLength - 1;
        } else {
            fromLongIndex = longWithThisBit(fromIndex);
        }
        // << ~fromIndex === << (63 - (fromIndex & 63))
        long l = readVolatileLong(access, handle, offset, fromLongIndex) << ~fromIndex;
        if (l != 0)
            return fromIndex - numberOfLeadingZeros(l); // Return the index of the previous set bit
        for (long i = fromLongIndex - 1; i >= 0; i--) {
            l = readLong(access, handle, offset, i);
            if (l != 0)
                return lastBit(i) - numberOfLeadingZeros(l); // Return the index of the previous set bit
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long clearPreviousSetBit(Access<T> access, T handle, long offset, long fromIndex) {
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;
        long fromLongIndex;
        if (fromIndex >= logicalSize) {
            fromIndex = logicalSize - 1;
            fromLongIndex = longLength - 1;
        } else {
            fromLongIndex = longWithThisBit(fromIndex);
        }
        long fromByteIndex = firstByte(offset, fromLongIndex);
        while (true) {
            long w = access.readVolatileLong(handle, fromByteIndex);
            long l = w << ~fromIndex;
            if (l != 0) {
                long indexOfSetBit = fromIndex - numberOfLeadingZeros(l);
                long mask = singleBit(indexOfSetBit);
                if (access.compareAndSwapLong(handle, fromByteIndex, w, w ^ mask))
                    return indexOfSetBit; // Return the index of the cleared bit
                Jvm.nanoPause();
            } else {
                break;
            }
        }
        longLoop:
        for (long i = fromLongIndex - 1; i >= 0; i--) {
            long byteIndex = firstByte(offset, i);
            while (true) {
                long l = access.readLong(handle, byteIndex);
                if (l != 0) {
                    long indexOfSetBit = lastBit(i) - numberOfLeadingZeros(l);
                    long mask = singleBit(indexOfSetBit);
                    if (access.compareAndSwapLong(handle, byteIndex, l, l ^ mask))
                        return indexOfSetBit; // Return the index of the cleared bit
                    Jvm.nanoPause();
                } else {
                    continue longLoop;
                }
            }
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long previousClearBit(Access<T> access, T handle, long offset, long fromIndex) {
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;
        long fromLongIndex;
        if (fromIndex >= logicalSize) {
            fromIndex = logicalSize - 1;
            fromLongIndex = longLength - 1;
        } else {
            fromLongIndex = longWithThisBit(fromIndex);
        }
        long l = (~readVolatileLong(access, handle, offset, fromLongIndex)) << ~fromIndex;
        if (l != 0)
            return fromIndex - numberOfLeadingZeros(l); // Return the index of the previous clear bit
        for (long i = fromLongIndex - 1; i >= 0; i--) {
            l = ~readLong(access, handle, offset, i);
            if (l != 0)
                return lastBit(i) - numberOfLeadingZeros(l); // Return the index of the previous clear bit
        }
        return NOT_FOUND;
    }

    @Override
    public <T> long setPreviousClearBit(Access<T> access, T handle, long offset, long fromIndex) {
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;
        long fromLongIndex;
        if (fromIndex >= logicalSize) {
            fromIndex = logicalSize - 1;
            fromLongIndex = longLength - 1;
        } else {
            fromLongIndex = longWithThisBit(fromIndex);
        }
        long fromByteIndex = firstByte(offset, fromLongIndex);
        while (true) {
            long w = access.readVolatileLong(handle, fromByteIndex);
            long l = (~w) << ~fromIndex;
            if (l != 0) {
                long indexOfClearBit = fromIndex - numberOfLeadingZeros(l);
                long mask = singleBit(indexOfClearBit);
                if (access.compareAndSwapLong(handle, fromByteIndex, w, w ^ mask))
                    return indexOfClearBit; // Return the index of the set bit
            } else {
                break;
            }
        }
        longLoop:
        for (long i = fromLongIndex - 1; i >= 0; i--) {
            long byteIndex = firstByte(offset, i);
            while (true) {
                long w = access.readLong(handle, byteIndex);
                long l = ~w;
                if (l != 0) {
                    long indexOfClearBit = lastBit(i) - numberOfLeadingZeros(l);
                    long mask = singleBit(indexOfClearBit);
                    if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask))
                        return indexOfClearBit; // Return the index of the set bit
                } else {
                    continue longLoop;
                }
            }
        }
        return NOT_FOUND;
    }

    @Override
    public long logicalSize() {
        return logicalSize; // Return the logical size in bits
    }

    @Override
    public long sizeInBytes() {
        return LONGS.toBytes(longLength); // Return the size in bytes
    }

    @Override
    public <T> long cardinality(Access<T> access, T handle, long offset) {
        long lastLongIndex = longLength - 1;
        long firstWord = access.readVolatileLong(handle, offset);
        if (lastLongIndex == 0)
            return Long.bitCount(firstWord & lastWordMask);
        long count = Long.bitCount(firstWord);
        for (long i = 1; i < lastLongIndex; i++) {
            count += Long.bitCount(readLong(access, handle, offset, i)); // Sum the count of bits in each long
        }
        count += Long.bitCount(readLong(access, handle, offset, lastLongIndex) & lastWordMask);
        return count; // Return the total count of set bits
    }

    /**
     * WARNING! This implementation doesn't strictly follow the contract
     * from {@code DirectBitSet} interface. For the sake of atomicity, this
     * implementation couldn't find and flip the range crossing the native word
     * boundary, e.g., bits from 55 to 75 (boundary is 64).
     *
     * @throws IllegalArgumentException if {@code numberOfBits}
     *                                  is out of range {@code 0 < numberOfBits && numberOfBits <= 64}
     */
    @Override
    public <T> long setNextNContinuousClearBits(Access<T> access, T handle, long offset,
                                                long fromIndex, int numberOfBits) {
        checkNumberOfBits(numberOfBits);
        if (numberOfBits == 1)
            return setNextClearBit(access, handle, offset, fromIndex);
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;

        int n64Complement = 64 - numberOfBits;
        long nTrailingOnes = ALL_ONES >>> n64Complement;

        long bitIndex = fromIndex;
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long w, l;
        if ((bitIndex & 63) > n64Complement) {
            if (++longIndex >= longLength)
                return NOT_FOUND;
            byteIndex += 8;
            bitIndex = firstBit(longIndex);
            w = access.readVolatileLong(handle, byteIndex);
            l = maskForClearRunSearch(longIndex, w);
        } else {
            w = access.readVolatileLong(handle, byteIndex);
            l = rightShiftOneFill(maskForClearRunSearch(longIndex, w), bitIndex);
        }
        // long loop
        while (true) {
            continueLongLoop:
            {
                // (1)
                if ((l & 1) != 0) {
                    long x = ~l;
                    if (x != 0) {
                        int trailingOnes = numberOfTrailingZeros(x);
                        bitIndex += trailingOnes;
                        // i.e. bitIndex + numberOfBits crosses 64 boundary
                        if ((bitIndex & 63) > n64Complement)
                            break continueLongLoop;
                        // (2)
                        l = rightShiftOneFill(l, trailingOnes);
                    } else {
                        // all bits are ones, go to the next long
                        break continueLongLoop;
                    }
                }
                // bit search within a long
                while (true) {
                    // CAS retry loop
                    while ((l & nTrailingOnes) == 0) {
                        long mask = nTrailingOnes << bitIndex;
                        if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask)) {
                            return bitIndex;
                        } else {
                            w = access.readLong(handle, byteIndex);
                            l = rightShiftOneFill(maskForClearRunSearch(longIndex, w), bitIndex);
                        }
                    }
                    // n > trailing zeros > 0
                    // > 0 ensured by block (1)
                    int trailingZeros = numberOfTrailingZeros(l);
                    bitIndex += trailingZeros;
                    // (3)
                    l = rightShiftOneFill(l, trailingZeros);

                    long x = ~l;
                    if (x != 0) {
                        int trailingOnes = numberOfTrailingZeros(x);
                        bitIndex += trailingOnes;
                        // i.e. bitIndex + numberOfBits crosses 64 boundary
                        if ((bitIndex & 63) > n64Complement)
                            break continueLongLoop;
                        // already shifted with one-filling at least once
                        // at (2) or (3), => garanteed highest bit is 1 =>
                        // "natural" one-filling
                        l >>= trailingOnes;
                    } else {
                        // zeros in this long exhausted, go to the next long
                        break continueLongLoop;
                    }
                }
            }
            if (++longIndex >= longLength)
                return NOT_FOUND;
            byteIndex += 8;
            bitIndex = firstBit(longIndex);
            w = access.readLong(handle, byteIndex);
            l = maskForClearRunSearch(longIndex, w);
        }
    }

    /**
     * WARNING! This implementation doesn't strictly follow the contract
     * from {@code BitSetFrame} interface. For the sake of atomicity, this
     * implementation couldn't find and flip the range crossing the native word
     * boundary, e.g., bits from 55 to 75 (boundary is 64).
     *
     * @throws IllegalArgumentException if {@code numberOfBits}
     *                                  is out of range {@code 0 < numberOfBits && numberOfBits <= 64}
     */
    @Override
    public <T> long clearNextNContinuousSetBits(Access<T> access, T handle, long offset,
                                                long fromIndex, int numberOfBits) {
        checkNumberOfBits(numberOfBits);
        if (numberOfBits == 1)
            return clearNextSetBit(access, handle, offset, fromIndex);
        checkFromIndex(fromIndex);
        if (fromIndex >= logicalSize)
            return NOT_FOUND;

        int n64Complement = 64 - numberOfBits;
        long nTrailingOnes = ALL_ONES >>> n64Complement;

        long bitIndex = fromIndex;
        long longIndex = longWithThisBit(bitIndex);
        long byteIndex = firstByte(offset, longIndex);
        long w, l;
        if ((bitIndex & 63) > n64Complement) {
            if (++longIndex >= longLength)
                return NOT_FOUND;
            byteIndex += 8;
            bitIndex = firstBit(longIndex);
            w = access.readVolatileLong(handle, byteIndex);
            l = maskSetBits(longIndex, w);
        } else {
            w = access.readVolatileLong(handle, byteIndex);
            l = maskSetBits(longIndex, w) >>> bitIndex;
        }
        // long loop
        while (true) {
            continueLongLoop:
            {
                if ((l & 1) == 0) {
                    if (l != 0) {
                        int trailingZeros = numberOfTrailingZeros(l);
                        bitIndex += trailingZeros;
                        // i.e. bitIndex + numberOfBits crosses 64 boundary
                        if ((bitIndex & 63) > n64Complement)
                            break continueLongLoop;
                        l >>>= trailingZeros;
                    } else {
                        // all bits are zeros, go to the next long
                        break continueLongLoop;
                    }
                }
                // bit search within a long
                while (true) {
                    // CAS retry loop
                    while (((~l) & nTrailingOnes) == 0) {
                        long mask = nTrailingOnes << bitIndex;
                        if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask)) {
                            return bitIndex;
                        } else {
                            w = access.readLong(handle, byteIndex);
                            l = maskSetBits(longIndex, w) >>> bitIndex;
                        }
                    }
                    // n > trailing ones > 0
                    int trailingOnes = numberOfTrailingZeros(~l);
                    bitIndex += trailingOnes;
                    l >>>= trailingOnes;

                    if (l != 0) {
                        int trailingZeros = numberOfTrailingZeros(l);
                        bitIndex += trailingZeros;
                        // i.e. bitIndex + numberOfBits crosses 64 boundary
                        if ((bitIndex & 63) > n64Complement)
                            break continueLongLoop;
                        l >>>= trailingZeros;
                    } else {
                        // ones in this long exhausted, go to the next long
                        break continueLongLoop;
                    }
                }
            }
            if (++longIndex >= longLength)
                return NOT_FOUND;
            byteIndex += 8;
            bitIndex = firstBit(longIndex);
            w = access.readLong(handle, byteIndex);
            l = maskSetBits(longIndex, w);
        }
    }

    /**
     * WARNING! This implementation doesn't strictly follow the contract
     * from {@code DirectBitSet} interface. For the sake of atomicity, this
     * implementation couldn't find and flip the range crossing the native word
     * boundary, e.g., bits from 55 to 75 (boundary is 64).
     *
     * @throws IllegalArgumentException if {@code numberOfBits}
     *                                  is out of range {@code 0 < numberOfBits && numberOfBits <= 64}
     */
    @Override
    public <T> long setPreviousNContinuousClearBits(Access<T> access, T handle, long offset,
                                                    long fromIndex, int numberOfBits) {
        checkNumberOfBits(numberOfBits);
        if (numberOfBits == 1)
            return setPreviousClearBit(access, handle, offset, fromIndex);
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;

        int numberOfBitsMinusOne = numberOfBits - 1;
        long nLeadingOnes = ALL_ONES << (64 - numberOfBits);

        long bitIndex = fromIndex;
        long longIndex;
        if (bitIndex >= logicalSize) {
            bitIndex = logicalSize - 1;
            longIndex = longLength - 1;
        } else {
            longIndex = longWithThisBit(bitIndex);
        }
        long byteIndex = firstByte(offset, longIndex);
        long w, l;
        if ((bitIndex & 63) < numberOfBitsMinusOne) {
            if (--longIndex < 0)
                return NOT_FOUND;
            byteIndex -= 8;
            bitIndex = lastBit(longIndex);
            l = w = access.readVolatileLong(handle, byteIndex);
        } else {
            w = access.readVolatileLong(handle, byteIndex);
            // left shift by ~bitIndex === left shift by (63 - (bitIndex & 63))
            l = leftShiftOneFill(w, ~bitIndex);
        }
        // long loop
        while (true) {
            continueLongLoop:
            {
                if (l < 0) { // condition means the highest bit is one
                    long x = ~l;
                    if (x != 0) {
                        int leadingOnes = numberOfLeadingZeros(x);
                        bitIndex -= leadingOnes;
                        if ((bitIndex & 63) < numberOfBitsMinusOne)
                            break continueLongLoop;
                        l = leftShiftOneFill(l, leadingOnes);
                    } else {
                        // all bits are ones, go to the next long
                        break continueLongLoop;
                    }
                }
                // bit search within a long
                while (true) {
                    // CAS retry loop
                    while ((l & nLeadingOnes) == 0) {
                        // >>> ~bitIndex === >>> (63 - (butIndex & 63))
                        long mask = nLeadingOnes >>> ~bitIndex;
                        if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask)) {
                            return bitIndex - numberOfBitsMinusOne; // Return the index of the set bits
                        } else {
                            w = access.readLong(handle, byteIndex);
                            l = leftShiftOneFill(w, ~bitIndex);
                        }
                    }
                    // n > leading zeros > 0
                    int leadingZeros = numberOfLeadingZeros(l);
                    bitIndex -= leadingZeros;
                    l = leftShiftOneFill(l, leadingZeros);

                    long x = ~l;
                    if (x != 0) {
                        int leadingOnes = numberOfLeadingZeros(x);
                        bitIndex -= leadingOnes;
                        if ((bitIndex & 63) < numberOfBitsMinusOne)
                            break continueLongLoop;
                        l = leftShiftOneFill(l, leadingOnes);
                    } else {
                        // zeros in this long exhausted, go to the next long
                        break continueLongLoop;
                    }
                }
            }
            if (--longIndex < 0)
                return NOT_FOUND;
            byteIndex -= 8;
            bitIndex = lastBit(longIndex);
            l = w = access.readLong(handle, byteIndex);
        }
    }

    /**
     * WARNING! This implementation doesn't strictly follow the contract
     * from {@code DirectBitSet} interface. For the sake of atomicity this
     * implementation couldn't find and flip the range crossing native word
     * boundary, e.g. bits from 55 to 75 (boundary is 64).
     *
     * @throws IllegalArgumentException if {@code numberOfBits}
     *                                  is out of range {@code 0 < numberOfBits && numberOfBits <= 64}
     */
    @Override
    public <T> long clearPreviousNContinuousSetBits(Access<T> access, T handle, long offset,
                                                    long fromIndex, int numberOfBits) {
        checkNumberOfBits(numberOfBits);
        if (numberOfBits == 1)
            return clearPreviousSetBit(access, handle, offset, fromIndex);
        if (checkNotFoundIndex(fromIndex))
            return NOT_FOUND;

        int numberOfBitsMinusOne = numberOfBits - 1;
        long nLeadingOnes = ALL_ONES << (64 - numberOfBits);

        long bitIndex = fromIndex;
        long longIndex;
        if (bitIndex >= logicalSize) {
            bitIndex = logicalSize - 1;
            longIndex = longLength - 1;
        } else {
            longIndex = longWithThisBit(bitIndex);
        }
        long byteIndex = firstByte(offset, longIndex);
        long w, l;
        if ((bitIndex & 63) < numberOfBitsMinusOne) {
            if (--longIndex < 0)
                return NOT_FOUND;
            byteIndex -= 8;
            bitIndex = lastBit(longIndex);
            l = w = access.readVolatileLong(handle, byteIndex);
        } else {
            w = access.readVolatileLong(handle, byteIndex);
            // << ~bitIndex === << (63 - (bitIndex & 63))
            l = w << ~bitIndex;
        }
        // long loop
        while (true) {
            continueLongLoop:
            {
                // condition means the highest bit is zero, but not all
                if (l > 0) {
                    int leadingZeros = numberOfLeadingZeros(l);
                    bitIndex -= leadingZeros;
                    if ((bitIndex & 63) < numberOfBitsMinusOne)
                        break continueLongLoop;
                    l <<= leadingZeros;
                } else if (l == 0) {
                    // all bits are zeros, go to the next long
                    break continueLongLoop;
                }
                // bit search within a long
                while (true) {
                    // CAS retry loop
                    while (((~l) & nLeadingOnes) == 0) {
                        // >>> ~bitIndex === >>> (63 - (butIndex & 63))
                        long mask = nLeadingOnes >>> ~bitIndex;
                        if (access.compareAndSwapLong(handle, byteIndex, w, w ^ mask)) {
                            return bitIndex - numberOfBitsMinusOne; // Return the index of the cleared bits
                        } else {
                            w = access.readLong(handle, byteIndex);
                            l = w << ~bitIndex;
                        }
                    }
                    // n > leading ones > 0
                    int leadingOnes = numberOfLeadingZeros(~l);
                    bitIndex -= leadingOnes;
                    l <<= leadingOnes;

                    if (l != 0) {
                        int leadingZeros = numberOfLeadingZeros(l);
                        bitIndex -= leadingZeros;
                        if ((bitIndex & 63) < numberOfBitsMinusOne)
                            break continueLongLoop;
                        l <<= leadingZeros;
                    } else {
                        // ones in this long exhausted, go to the next long
                        break continueLongLoop;
                    }
                }
            }
            if (--longIndex < 0)
                return NOT_FOUND;
            byteIndex -= 8;
            bitIndex = lastBit(longIndex);
            l = w = access.readLong(handle, byteIndex);
        }
    }

    private class SetBits implements Bits {
        private final long byteLength = longLength << 3;
        private long byteIndex = 0;
        private long bitIndex = 0;

        @Override
        public <T> Bits reset(Access<T> access, T handle, long offset) {
            byteIndex = 0;
            bitIndex = 0;
            return this;
        }

        @Override
        public <T> long next(Access<T> access, T handle, long offset) {
            long bitIndex = this.bitIndex;
            if (bitIndex >= 0) {
                long i = byteIndex;
                long word = access.readVolatileLong(handle, offset + i);
                if (i + 8 == byteLength)
                    word &= lastWordMask;
                long l = word >>> bitIndex;
                if (l != 0) {
                    int trailingZeros = numberOfTrailingZeros(l);
                    long index = bitIndex + trailingZeros;
                    if (index + 1 >= logicalSize) {
                        this.bitIndex = -1;
                    } else if (((this.bitIndex = index + 1) & 63) == 0) {
                        if ((byteIndex = i + 8) == byteLength)
                            this.bitIndex = -1;
                    }
                    return index;
                }
                for (long lim = byteLength; (i += 8) < lim; ) {
                    word = access.readLong(handle, offset + i);
                    if (i + 8 == lim)
                        word &= lastWordMask;
                    if (word != 0) {
                        int trailingZeros = numberOfTrailingZeros(word);
                        long index = (i << 3) + trailingZeros;
                        if (index + 1 >= logicalSize) {
                            this.bitIndex = -1;
                        } else if (((this.bitIndex = index + 1) & 63) != 0) {
                            byteIndex = i;
                        } else {
                            if ((byteIndex = i + 8) == lim)
                                this.bitIndex = -1;
                        }
                        return index;
                    }
                }
            }
            this.bitIndex = -1;
            return -1;
        }
    }
}

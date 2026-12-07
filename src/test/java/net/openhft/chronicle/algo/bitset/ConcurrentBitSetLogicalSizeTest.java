/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bitset;

import net.openhft.chronicle.algo.bytes.Access;
import net.openhft.chronicle.algo.locks.VanillaReadWriteWithWaitsLockingStrategy;
import net.openhft.chronicle.bytes.BytesStore;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import static net.openhft.chronicle.algo.bitset.BitSetFrame.NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrentBitSetLogicalSizeTest {

    @Test
    void constructorRoundsBackingStorageUpWhilePreservingExactLogicalSize() {
        ConcurrentFlatBitSetFrame oneBit = new ConcurrentFlatBitSetFrame(1);
        assertEquals(1L, oneBit.logicalSize());
        assertEquals(8L, oneBit.sizeInBytes());

        ConcurrentFlatBitSetFrame sixtyThreeBits = new ConcurrentFlatBitSetFrame(63);
        assertEquals(63L, sixtyThreeBits.logicalSize());
        assertEquals(8L, sixtyThreeBits.sizeInBytes());

        ConcurrentFlatBitSetFrame sixtyFourBits = new ConcurrentFlatBitSetFrame(64);
        assertEquals(64L, sixtyFourBits.logicalSize());
        assertEquals(8L, sixtyFourBits.sizeInBytes());

        ConcurrentFlatBitSetFrame sixtyFiveBits = new ConcurrentFlatBitSetFrame(65);
        assertEquals(65L, sixtyFiveBits.logicalSize());
        assertEquals(16L, sixtyFiveBits.sizeInBytes());

        ConcurrentFlatBitSetFrame hundredBits = new ConcurrentFlatBitSetFrame(100);
        assertEquals(100L, hundredBits.logicalSize());
        assertEquals(16L, hundredBits.sizeInBytes());

        ConcurrentFlatBitSetFrame maxBits = new ConcurrentFlatBitSetFrame(Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, maxBits.logicalSize());
        assertEquals((1L << 57) * 8L, maxBits.sizeInBytes());
    }

    @Test
    void constructorRejectsNonPositiveLogicalSize() {
        assertThrows(IllegalArgumentException.class, () -> new ConcurrentFlatBitSetFrame(0));
        assertThrows(IllegalArgumentException.class, () -> new ConcurrentFlatBitSetFrame(-1));
        assertThrows(IllegalArgumentException.class, () -> new ConcurrentFlatBitSetFrame(-64));
    }

    @Test
    @SuppressWarnings("unchecked")
    void boundsChecksRejectIndicesOutsideLogicalSizeEvenWithinBackingWord() {
        ConcurrentFlatBitSetFrame frame = new ConcurrentFlatBitSetFrame(65);
        BytesStore<?, ByteBuffer> store = BytesStore.wrap(ByteBuffer.allocateDirect((int) frame.sizeInBytes()));
        Access<BytesStore<?, ByteBuffer>> access = (Access) Access.checkedBytesStoreAccess();
        try {
            // Bit 64 is the highest valid logical bit
            assertTrue(frame.setIfClear(access, store, 0, 64));
            assertTrue(frame.get(access, store, 0, 64));
            assertTrue(frame.clearIfSet(access, store, 0, 64));
            assertFalse(frame.get(access, store, 0, 64));

            // Bit 65 is within the second 64-bit word but outside logicalSize == 65
            assertThrows(IndexOutOfBoundsException.class, () -> frame.get(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.set(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.setIfClear(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.clear(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.clearIfSet(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.flip(access, store, 0, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.get(access, store, 0, -1));

            assertThrows(IndexOutOfBoundsException.class, () -> frame.setRange(access, store, 0, 64, 66));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.clearRange(access, store, 0, 64, 66));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.flipRange(access, store, 0, 64, 66));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.setRange(access, store, 0, 66, 66));

            // Full logical range [0, 65) and empty range at logical endpoint [65, 65) are valid
            frame.setRange(access, store, 0, 0, 65);
            assertEquals(65L, frame.cardinality(access, store, 0));
            frame.clearRange(access, store, 0, 65, 65);
            assertEquals(65L, frame.cardinality(access, store, 0));
        } finally {
            store.releaseLast();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void scansAndBulkOperationsHonorExactLogicalSizeForHundredBits() {
        ConcurrentFlatBitSetFrame frame = new ConcurrentFlatBitSetFrame(100);
        BytesStore<?, ByteBuffer> store = BytesStore.wrap(ByteBuffer.allocateDirect((int) frame.sizeInBytes()));
        Access<BytesStore<?, ByteBuffer>> access = (Access) Access.checkedBytesStoreAccess();
        try {
            frame.setAll(access, store, 0);
            assertEquals(100L, frame.cardinality(access, store, 0));
            assertEquals(NOT_FOUND, frame.nextClearBit(access, store, 0, 0));
            assertEquals(NOT_FOUND, frame.setNextClearBit(access, store, 0, 0));
            assertEquals(NOT_FOUND, frame.nextSetBit(access, store, 0, 100));
            assertEquals(NOT_FOUND, frame.clearNextSetBit(access, store, 0, 100));
            assertEquals(99L, frame.previousSetBit(access, store, 0, 127));
            assertEquals(NOT_FOUND, frame.previousClearBit(access, store, 0, 127));
            assertEquals(NOT_FOUND, frame.setPreviousClearBit(access, store, 0, 127));
            assertEquals(NOT_FOUND, frame.setNextNContinuousClearBits(access, store, 0, 0, 2));
            assertEquals(NOT_FOUND, frame.setPreviousNContinuousClearBits(access, store, 0, 127, 2));

            List<Long> iterated = new ArrayList<>();
            BitSetFrame.Bits bits = frame.setBits();
            for (long b = bits.next(access, store, 0); b != NOT_FOUND; b = bits.next(access, store, 0)) {
                iterated.add(b);
            }
            assertEquals(100, iterated.size());
            assertEquals(0L, iterated.get(0));
            assertEquals(99L, iterated.get(99));

            // Clear trailing 3 bits in logical range (97, 98, 99) and verify continuous searches stay in [0, 100)
            assertEquals(97L, frame.clearPreviousNContinuousSetBits(access, store, 0, 127, 3));
            assertFalse(frame.get(access, store, 0, 97));
            assertFalse(frame.get(access, store, 0, 99));
            assertEquals(97L, frame.cardinality(access, store, 0));

            // 4 continuous clear bits do not fit in [97, 100) even though padding bits 100..127 are clear
            assertEquals(NOT_FOUND, frame.setNextNContinuousClearBits(access, store, 0, 96, 4));
            assertEquals(NOT_FOUND, frame.setPreviousNContinuousClearBits(access, store, 0, 127, 4));
            // 3 continuous clear bits fit exactly at [97, 100)
            assertEquals(97L, frame.setNextNContinuousClearBits(access, store, 0, 96, 3));
            assertEquals(100L, frame.cardinality(access, store, 0));

            // Pollute padding bits 100..127 directly in backing storage and verify logical views ignore them
            long rawLastWord = store.readLong(8);
            store.writeLong(8, rawLastWord | ~((1L << 36) - 1L));
            assertEquals(100L, frame.cardinality(access, store, 0));
            assertEquals(NOT_FOUND, frame.nextSetBit(access, store, 0, 100));
            assertEquals(NOT_FOUND, frame.clearNextNContinuousSetBits(access, store, 0, 100, 2));
            assertEquals(99L, frame.clearPreviousSetBit(access, store, 0, 127));
            assertEquals(99L, frame.cardinality(access, store, 0));
        } finally {
            store.releaseLast();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void vanillaReadWriteLockUpgradeAndDowngradeRemainUnsupported() {
        VanillaReadWriteWithWaitsLockingStrategy strategy =
                (VanillaReadWriteWithWaitsLockingStrategy) VanillaReadWriteWithWaitsLockingStrategy.instance();
        BytesStore<?, ByteBuffer> store = BytesStore.wrap(ByteBuffer.allocateDirect(8));
        Access<BytesStore<?, ByteBuffer>> access = (Access) Access.checkedBytesStoreAccess();
        try {
            assertThrows(UnsupportedOperationException.class,
                    () -> strategy.tryUpgradeReadToWriteLock(access, store, 0));
            assertThrows(UnsupportedOperationException.class,
                    () -> strategy.tryUpgradeReadToWriteLockAndDeregisterWait(access, store, 0));
            assertThrows(UnsupportedOperationException.class,
                    () -> strategy.downgradeWriteToReadLock(access, store, 0));
        } finally {
            store.releaseLast();
        }
    }
}

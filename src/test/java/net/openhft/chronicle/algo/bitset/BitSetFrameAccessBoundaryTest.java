/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bitset;

import net.openhft.chronicle.algo.bytes.Access;
import net.openhft.chronicle.algo.bytes.NativeAccess;
import net.openhft.chronicle.core.OS;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BitSetFrameAccessBoundaryTest {
    @SuppressWarnings("unchecked")
    private final Access<Object> noAccess = (Access<Object>) Proxy.newProxyInstance(
            Access.class.getClassLoader(), new Class<?>[] {Access.class},
            (proxy, method, args) -> { throw new AssertionError(method.getName()); });

    @Test void rangesAreCheckedBeforeDispatch() {
        for (BitSetFrame frame : new BitSetFrame[] {
                new SingleThreadedFlatBitSetFrame(64), new ConcurrentFlatBitSetFrame(64)}) {
            assertThrows(IndexOutOfBoundsException.class, () -> frame.get(noAccess, null, 0, 64));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.setRange(noAccess, null, 0, 64, 65));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.clearRange(noAccess, null, 0, 9, 8));
            for (long index : new long[] {-1, frame.logicalSize()}) {
                assertThrows(IndexOutOfBoundsException.class, () -> frame.flip(noAccess, null, 0, index));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.set(noAccess, null, 0, index));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.set(noAccess, null, 0, index, false));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.setIfClear(noAccess, null, 0, index));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.clearIfSet(noAccess, null, 0, index));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.clear(noAccess, null, 0, index));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.get(noAccess, null, 0, index));
            }
            assertThrows(IndexOutOfBoundsException.class, () -> frame.flipRange(noAccess, null, 0, -1, 1));
            assertThrows(IndexOutOfBoundsException.class, () -> frame.setRange(noAccess, null, 0, 1, 65, true));
            if (frame instanceof ConcurrentFlatBitSetFrame) {
                assertThrows(UnsupportedOperationException.class, () -> frame.isRangeSet(noAccess, null, 0, 64, 64));
                assertThrows(UnsupportedOperationException.class, () -> frame.isRangeClear(noAccess, null, 0, 64, 64));
            } else {
                assertTrue(frame.isRangeSet(noAccess, null, 0, 64, 64));
                assertTrue(frame.isRangeClear(noAccess, null, 0, 64, 64));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.isRangeSet(noAccess, null, 0, 64, 65));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.isRangeClear(noAccess, null, 0, -1, 0));
            }
            for (int position : new int[] {0, 19, 64}) {
                frame.setRange(noAccess, null, 0, position, position);
                frame.flipRange(noAccess, null, 0, position, position);
                frame.clearRange(noAccess, null, 0, position, position);
            }
        }
    }

    @Test void largeRunsRejectNegativeStartsBeforeAccess() {
        BitSetFrame frame = new SingleThreadedFlatBitSetFrame(128);
        assertThrows(IndexOutOfBoundsException.class,
                () -> frame.setNextNContinuousClearBits(noAccess, null, 0, -1, 65));
        assertEquals(-1L, frame.setNextNContinuousClearBits(noAccess, null, 0, 64, 65));
        assertEquals(-1L, frame.setNextNContinuousClearBits(noAccess, null, 0, Long.MAX_VALUE, 65));
    }

    @Test void nativeStorageValidAndBoundaryAccesses() {
        long address = OS.memory().allocate(16);
        try {
            OS.memory().setMemory(address, 16, (byte) 0);
            Access<Object> nativeAccess = NativeAccess.instance();
            for (BitSetFrame frame : new BitSetFrame[] {
                    new SingleThreadedFlatBitSetFrame(128), new ConcurrentFlatBitSetFrame(128)}) {
                frame.setRange(nativeAccess, null, address, 0, frame.logicalSize());
                assertEquals(128L, frame.cardinality(nativeAccess, null, address));
                frame.clearRange(nativeAccess, null, address, 0, frame.logicalSize());
                assertEquals(0L, frame.cardinality(nativeAccess, null, address));
                if (frame instanceof SingleThreadedFlatBitSetFrame) {
                    assertEquals(63L, frame.setNextNContinuousClearBits(nativeAccess, null, address, 63, 65));
                    assertEquals(65L, frame.cardinality(nativeAccess, null, address));
                }
                frame.clearAll(nativeAccess, null, address);
                frame.setRange(nativeAccess, null, address, 60, 68);
                assertTrue(frame.get(nativeAccess, null, address, 60));
                assertTrue(frame.get(nativeAccess, null, address, 67));
                assertFalse(frame.get(nativeAccess, null, address, 68));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.get(nativeAccess, null, address, -1));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.get(nativeAccess, null, address, 128));
                assertThrows(IndexOutOfBoundsException.class, () -> frame.setRange(nativeAccess, null, address, 64, 129));
                assertTrue(frame.get(nativeAccess, null, address, 67));
            }
        } finally {
            OS.memory().freeMemory(address, 16);
        }
    }
}

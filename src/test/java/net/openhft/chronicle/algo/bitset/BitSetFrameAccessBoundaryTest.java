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
            for (int position : new int[] {0, 19, 64}) {
                frame.setRange(noAccess, null, 0, position, position);
                frame.flipRange(noAccess, null, 0, position, position);
                frame.clearRange(noAccess, null, 0, position, position);
            }
        }
    }

    @Test void nativeStorageValidAndBoundaryAccesses() {
        long address = OS.memory().allocate(16);
        try {
            OS.memory().setMemory(address, 16, (byte) 0);
            Access<Object> nativeAccess = NativeAccess.instance();
            for (BitSetFrame frame : new BitSetFrame[] {
                    new SingleThreadedFlatBitSetFrame(128), new ConcurrentFlatBitSetFrame(128)}) {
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

/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class BufferAccessByteOrderTest {
    private static final ByteOrder[] ORDERS = {ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN};
    private static final Access<ByteBuffer> CHECKED = Access.checkedByteBufferAccess();

    @Test
    void checkedCopyPreservesBytesInEitherOrder() {
        for (ByteOrder from : ORDERS) {
            ByteBuffer input = source(from);
            for (ByteOrder to : ORDERS) {
                for (int len = 0; len <= 17; len++) {
                    ByteBuffer output = ByteBuffer.allocate(24).order(to);
                    Access.copy(CHECKED, input, 1, CHECKED, output, 2, len);
                    for (int i = 0; i < len; i++)
                        assertEquals(input.get(1 + i), output.get(2 + i));
                    assertEquals(0, output.get(1));
                    assertEquals(0, output.get(2 + len));
                    assertEquals(0, input.position());
                    assertEquals(0, output.position());
                }
            }
        }
    }

    @Test
    void equalBytesCompareEquallyAcrossOrders() {
        for (ByteOrder from : ORDERS) {
            ByteBuffer input = source(from);
            for (ByteOrder to : ORDERS) {
                for (int len = 0; len <= 17; len++) {
                    ByteBuffer output = ByteBuffer.allocate(24).order(to);
                    for (int i = 0; i < len; i++)
                        output.put(2 + i, input.get(1 + i));
                    assertTrue(Access.equivalent(CHECKED, input, 1, CHECKED, output, 2, len));
                    if (len > 0) {
                        output.put(1 + len, (byte) 0);
                        assertFalse(Access.equivalent(CHECKED, input, 1, CHECKED, output, 2, len));
                    }
                }
            }
        }
    }

    private static ByteBuffer source(ByteOrder order) {
        ByteBuffer buffer = ByteBuffer.allocate(24);
        for (int i = 0; i < buffer.capacity(); i++)
            buffer.put(i, (byte) (i + 1));
        return buffer.asReadOnlyBuffer().order(order);
    }
}

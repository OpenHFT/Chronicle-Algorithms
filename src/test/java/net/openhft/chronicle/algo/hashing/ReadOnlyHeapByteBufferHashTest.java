/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.hashing;

import com.sun.management.ThreadMXBean;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Hashing only reads, so a read-only heap {@link ByteBuffer} must hash like the writable buffer
 * over the same bytes, for every byte order, sub-range and slice.
 */
class ReadOnlyHeapByteBufferHashTest {

    private static final LongHashFunction[] FUNCTIONS = {
            LongHashFunction.city_1_1(), LongHashFunction.murmur_3(), LongHashFunction.xx_r39()
    };

    private static byte[] data() {
        byte[] data = new byte[67];
        for (int i = 0; i < data.length; i++)
            data[i] = (byte) (i * 37 + 11);
        return data;
    }

    @Test
    void explicitHashRangeUsesCapacityAndPreservesTheView() {
        byte[] data = data();
        for (ByteBuffer storage : new ByteBuffer[]{ByteBuffer.wrap(data), ByteBuffer.allocateDirect(data.length).put(data)}) {
            for (ByteBuffer buffer : new ByteBuffer[]{storage, storage.asReadOnlyBuffer()}) {
                for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
                    buffer.clear();
                    buffer.order(order).position(2).mark().position(4).limit(6);
                    for (LongHashFunction hash : FUNCTIONS) {
                        assertEquals(hash.hashBytes(data, 3, 21), hash.hashBytes(buffer, 3, 21));
                        assertEquals(4, buffer.position());
                        assertEquals(6, buffer.limit());
                        assertEquals(order, buffer.order());
                    }
                    buffer.reset();
                    assertEquals(2, buffer.position());
                }
            }
        }
    }

    @Test
    void readOnlyHeapBufferHashesLikeWritableBuffer() {
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            ByteBuffer writable = ByteBuffer.wrap(data()).order(order);
            ByteBuffer readOnly = writable.asReadOnlyBuffer().order(order);
            for (LongHashFunction f : FUNCTIONS) {
                String at = f + " " + order;
                assertEquals(f.hashBytes(writable), f.hashBytes(readOnly), at);
                for (int off = 0; off < 9; off++) {
                    for (int len = 0; off + len <= writable.capacity(); len += 7) {
                        assertEquals(f.hashBytes(writable, off, len), f.hashBytes(readOnly, off, len),
                                at + " off=" + off + " len=" + len);
                    }
                }
            }
        }
    }

    @Test
    void readOnlyHeapSliceHashesLikeTheSameBytes() {
        byte[] data = data();
        ByteBuffer source = ByteBuffer.wrap(data);
        source.position(5);
        ByteBuffer readOnlySlice = source.slice().asReadOnlyBuffer();
        for (LongHashFunction f : FUNCTIONS) {
            assertEquals(f.hashBytes(data, 5, data.length - 5), f.hashBytes(readOnlySlice), f.toString());
            assertEquals(f.hashBytes(data, 8, 20), f.hashBytes(readOnlySlice, 3, 20), f.toString());
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void explicitHashBeyondLimitOnReadOnlyHeapSliceDoesNotAllocate() {
        byte[] data = data();
        ByteBuffer source = ByteBuffer.wrap(data);
        source.position(5);
        ByteBuffer slice = source.asReadOnlyBuffer().slice().order(ByteOrder.BIG_ENDIAN);
        slice.position(1).mark().position(3).limit(6);

        long expected = LongHashFunction.xx_r39().hashBytes(data, 8, 48);
        LongHashFunction hash = LongHashFunction.xx_r39();

        long warm = hashLoop(hash, slice, 20_000);
        assertEquals(expected, hash.hashBytes(slice, 3, 48));

        ThreadMXBean bean = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        bean.getThreadAllocatedBytes(tid);
        // Some Java 8 MXBeans allocate arrays for each counter read. Measure the probe alone.
        long probe = Long.MAX_VALUE;
        for (int sample = 0; sample < 16; sample++) {
            long startSample = bean.getThreadAllocatedBytes(tid);
            probe = Math.min(probe, bean.getThreadAllocatedBytes(tid) - startSample);
        }
        long before = bean.getThreadAllocatedBytes(tid);
        long acc = hashLoop(hash, slice, 10_000);
        long after = bean.getThreadAllocatedBytes(tid);

        assertEquals(expected, hash.hashBytes(slice, 3, 48));
        assertEquals(0L, after - before - probe,
                "Steady-state hashing beyond limit on a read-only heap buffer must not allocate (warm="
                        + warm + ", acc=" + acc + ")");
        assertEquals(3, slice.position());
        assertEquals(6, slice.limit());
        assertEquals(ByteOrder.BIG_ENDIAN, slice.order());
        slice.reset();
        assertEquals(1, slice.position());
    }

    private static long hashLoop(LongHashFunction hash, ByteBuffer slice, int iterations) {
        long acc = 0L;
        for (int i = 0; i < iterations; i++) {
            acc ^= hash.hashBytes(slice, 3, 48);
        }
        return acc;
    }
}

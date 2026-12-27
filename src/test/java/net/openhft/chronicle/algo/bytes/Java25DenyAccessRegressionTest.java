/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.algo.hashing.LongHashFunction;
import net.openhft.chronicle.core.Jvm;
import net.openhft.chronicle.core.OS;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

class Java25DenyAccessRegressionTest {

    @Test
    void offHeapNativeAccessRoundTripAndAtomics() {
        long addr = OS.memory().allocate(128);
        try {
            Access<Void> a = Access.nativeAccess();
            a.zeroOut(null, addr, 128);
            assertEquals((byte) 0, a.readByte(null, addr));
            a.writeByte(null, addr, (byte) 0x5A);
            assertEquals((byte) 0x5A, a.readByte(null, addr));
            a.writeShort(null, addr + 2, (short) 0x1234);
            assertEquals((short) 0x1234, a.readShort(null, addr + 2));
            a.writeChar(null, addr + 4, '\u2603');
            assertEquals('\u2603', a.readChar(null, addr + 4));
            a.writeInt(null, addr + 8, 0xCAFEBABE);
            assertEquals(0xCAFEBABE, a.readInt(null, addr + 8));
            a.writeOrderedInt(null, addr + 8, 0x11223344);
            assertTrue(a.compareAndSwapInt(null, addr + 8, 0x11223344, 0x55667788));
            assertFalse(a.compareAndSwapInt(null, addr + 8, 0x11223344, 0x77889900));
            assertEquals(0x55667788, a.readVolatileInt(null, addr + 8));
            a.writeLong(null, addr + 16, 0x0102030405060708L);
            assertEquals(0x0102030405060708L, a.readLong(null, addr + 16));
            a.writeOrderedLong(null, addr + 16, 100L);
            assertTrue(a.compareAndSwapLong(null, addr + 16, 100L, 200L));
            assertFalse(a.compareAndSwapLong(null, addr + 16, 100L, 300L));
            assertEquals(200L, a.readVolatileLong(null, addr + 16));
            a.writeFloat(null, addr + 24, 3.25f);
            assertEquals(3.25f, a.readFloat(null, addr + 24));
            a.writeDouble(null, addr + 32, -42.5d);
            assertEquals(-42.5d, a.readDouble(null, addr + 32));
            a.writeBytes(null, addr + 64, 19, (byte) 0x7F);
            Access.copy(a, null, addr + 64, a, null, addr + 96, 19);
            assertTrue(Access.equivalent(a, null, addr + 64, a, null, addr + 96, 19));
        } finally {
            OS.memory().freeMemory(addr, 128);
        }
    }

    @Test
    void primitiveArrayAccessorsAndAtomicsWorkWithoutUnsafe() {
        Accessor.Full<byte[], byte[]> ba = Accessor.byteArrayAccessor();
        byte[] bytes = new byte[32];
        long bOff = ba.offset(bytes, 4), bLongOff = ba.offset(bytes, 8);
        ba.access().writeOrderedInt(bytes, bOff, 17);
        assertTrue(ba.access().compareAndSwapInt(bytes, bOff, 17, 29));
        assertEquals(29, ba.access().readVolatileInt(bytes, bOff));
        ba.access().writeOrderedLong(bytes, bLongOff, 1000L);
        assertTrue(ba.access().compareAndSwapLong(bytes, bLongOff, 1000L, 2000L));
        assertEquals(2000L, ba.access().readVolatileLong(bytes, bLongOff));

        Accessor.Full<int[], int[]> ia = Accessor.intArrayAccessor();
        int[] ints = new int[8];
        ia.access().writeOrderedInt(ints, ia.offset(ints, 2), 77);
        assertTrue(ia.access().compareAndSwapInt(ints, ia.offset(ints, 2), 77, 88));
        assertEquals(88, ints[2]);
        ia.access().zeroOut(ints, ia.offset(ints, 0), ia.size(ints.length));
        assertEquals(0, ints[2]);

        Accessor.Full<long[], long[]> la = Accessor.longArrayAccessor();
        long[] longs = new long[4];
        la.access().writeOrderedLong(longs, la.offset(longs, 1), 123456789L);
        assertTrue(la.access().compareAndSwapLong(longs, la.offset(longs, 1), 123456789L, 987654321L));
        assertEquals(987654321L, longs[1]);
    }

    @Test
    void stringCharSequenceByteBufferAndAllHashFunctionsConsistent() {
        assertNotNull(Accessor.stringAccessor());
        if (Jvm.isJava9Plus()) {
            assertFalse(HotSpotStringAccessor.AVAILABLE);
            assertThrows(UnsupportedOperationException.class, () -> HotSpotStringAccessor.JAVA9PLUS.handle("abc"));
        }
        LongHashFunction[] fns = {LongHashFunction.xx_r39(), LongHashFunction.city_1_1(), LongHashFunction.murmur_3()};
        String[] samples = {"", "a", "hello-chronicle-algorithms-2026", "mixed-\u00E9-\u03BB-\u65E5\u672C\u8A9E-end"};
        for (LongHashFunction fn : fns) {
            for (String s : samples) {
                char[] chars = s.toCharArray();
                long expected = fn.hashChars(chars);
                assertEquals(expected, fn.hashChars(s));
                assertEquals(expected, fn.hashChars(new StringBuilder(s)));
                ByteBuffer heapBuf = ByteBuffer.allocate(chars.length * 2).order(ByteOrder.nativeOrder());
                heapBuf.asCharBuffer().put(chars);
                assertEquals(expected, fn.hashBytes(heapBuf));
                ByteBuffer directBuf = ByteBuffer.allocateDirect(chars.length * 2).order(ByteOrder.nativeOrder());
                directBuf.asCharBuffer().put(chars);
                assertEquals(expected, fn.hashBytes(directBuf));
                assertEquals(expected, fn.hashMemory(OS.memory().address(directBuf), chars.length * 2L));
            }
            short[] shorts = {0, 0x1234, (short) 0xABCD, 0x5678, 0x09EF, 0};
            ByteBuffer sBuf = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder());
            sBuf.asShortBuffer().put(shorts, 1, 4);
            assertEquals(fn.hashBytes(sBuf), fn.hashShorts(shorts, 1, 4));
        }
    }
}

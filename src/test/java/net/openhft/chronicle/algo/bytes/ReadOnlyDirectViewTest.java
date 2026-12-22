/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReadOnlyDirectViewTest {
    @Test
    void scalarAndVolatileReadsKeepTheNativeCapacityRange() {
        ByteBuffer storage = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());
        storage.putInt(8, 0x12345678);
        storage.putLong(16, 0x0102030405060708L);
        for (ByteOrder order : new ByteOrder[]{ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN}) {
            ByteBuffer view = storage.asReadOnlyBuffer().order(order);
            view.position(2).limit(6);
            verifyReads(Accessor.uncheckedByteBufferAccessor(view), view);
            assertEquals(2, view.position());
            assertEquals(6, view.limit());
            assertEquals(order, view.order());
        }
    }

    private <T> void verifyReads(Accessor.Full<ByteBuffer, T> accessor, ByteBuffer view) {
        T handle = accessor.handle(view);
        Access<T> access = accessor.access();
        long intOffset = accessor.offset(view, 8);
        long longOffset = accessor.offset(view, 16);
        assertEquals(ByteOrder.nativeOrder(), access.byteOrder(handle));
        assertEquals(0x12345678, access.readInt(handle, intOffset));
        assertEquals(0x12345678, access.readVolatileInt(handle, intOffset));
        assertEquals(0x0102030405060708L, access.readLong(handle, longOffset));
        assertEquals(0x0102030405060708L, access.readVolatileLong(handle, longOffset));
    }

    @Test
    void theReadOnlyAccessorRejectsWritesAndAtomicUpdates() {
        ByteBuffer owner = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());
        owner.putLong(8, 73L);
        ByteBuffer view = owner.asReadOnlyBuffer();
        Accessor.Full<ByteBuffer, ?> readOnly = Accessor.uncheckedByteBufferAccessor(view);
        assertNotSame(Accessor.uncheckedByteBufferAccessor(owner).access(), readOnly.access());
        verifyWrites(readOnly, view);
        assertEquals(73L, owner.getLong(8));
    }

    private <T> void verifyWrites(Accessor.Full<ByteBuffer, T> accessor, ByteBuffer view) {
        T handle = accessor.handle(view);
        long offset = accessor.offset(view, 8);
        Access<T> a = accessor.access();
        assertThrows(ReadOnlyBufferException.class, () -> a.writeByte(handle, offset, (byte) 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeShort(handle, offset, (short) 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeInt(handle, offset, 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeLong(handle, offset, 7L));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeFloat(handle, offset, 7F));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeDouble(handle, offset, 7D));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeOrderedInt(handle, offset, 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeOrderedLong(handle, offset, 7L));
        assertThrows(ReadOnlyBufferException.class, () -> a.compareAndSwapInt(handle, offset, 73, 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.compareAndSwapLong(handle, offset, 73L, 7L));
        assertThrows(ReadOnlyBufferException.class, () -> a.writeBytes(handle, offset, 8, (byte) 7));
        assertThrows(ReadOnlyBufferException.class, () -> a.zeroOut(handle, offset, 8));
    }
}

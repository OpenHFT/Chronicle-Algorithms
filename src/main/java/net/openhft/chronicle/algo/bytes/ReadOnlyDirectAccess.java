/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;

/** The existing native read operations for a read-only direct buffer. */
enum ReadOnlyDirectAccess implements Access<Void> {
    INSTANCE;

    private static final ReadAccess<Void> READER = NativeAccess.instance();

    @Override
    public byte readByte(Void handle, long offset) {
        return READER.readByte(handle, offset);
    }

    @Override
    public short readShort(Void handle, long offset) {
        return READER.readShort(handle, offset);
    }

    @Override
    public int readInt(Void handle, long offset) {
        return READER.readInt(handle, offset);
    }

    @Override
    public long readLong(Void handle, long offset) {
        return READER.readLong(handle, offset);
    }

    @Override
    public int readVolatileInt(Void handle, long offset) {
        return READER.readVolatileInt(handle, offset);
    }

    @Override
    public long readVolatileLong(Void handle, long offset) {
        return READER.readVolatileLong(handle, offset);
    }

    @Override
    public ByteOrder byteOrder(Void handle) {
        return READER.byteOrder(handle);
    }

    @Override
    public void writeByte(Void handle, long offset, byte value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeShort(Void handle, long offset, short value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeInt(Void handle, long offset, int value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeLong(Void handle, long offset, long value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeFloat(Void handle, long offset, float value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeDouble(Void handle, long offset, double value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeOrderedInt(Void handle, long offset, int value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public void writeOrderedLong(Void handle, long offset, long value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public boolean compareAndSwapInt(Void handle, long offset, int expected, int value) {
        throw new ReadOnlyBufferException();
    }

    @Override
    public boolean compareAndSwapLong(Void handle, long offset, long expected, long value) {
        throw new ReadOnlyBufferException();
    }
}

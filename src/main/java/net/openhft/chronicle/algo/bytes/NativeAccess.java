/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.bytes;

import net.openhft.chronicle.core.Memory;
import net.openhft.chronicle.core.OS;

import java.lang.reflect.Field;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * NativeAccess provides low-level access to native addresses via {@link OS#memory()} and
 * primitive heap arrays without direct {@code sun.misc.Unsafe} coupling.
 *
 * @param <T> the type of the object being accessed
 */
public final class NativeAccess<T> implements Access<T> {

    private static final boolean NATIVE_LITTLE_ENDIAN = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
    private static final boolean UNSAFE_HEAP_DENIED = detectUnsafeHeapDenied();
    private static final int HEAP_LOCK_MASK = 255;
    private static final Object[] HEAP_LOCKS = UNSAFE_HEAP_DENIED ? createHeapLocks() : null;

    // Singleton instance of NativeAccess
    private static final NativeAccess<Object> INSTANCE = new NativeAccess<>();

    private static final class OffsetProbe {
        @SuppressWarnings("unused")
        int field;
    }

    // Private constructor to prevent instantiation
    private NativeAccess() {
    }

    private static boolean detectUnsafeHeapDenied() {
        try {
            Memory memory = OS.memory();
            if (memory == null)
                return true;
            Field probeField = OffsetProbe.class.getDeclaredField("field");
            memory.objectFieldOffset(probeField);
            return false;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static Object[] createHeapLocks() {
        Object[] locks = new Object[HEAP_LOCK_MASK + 1];
        for (int i = 0; i < locks.length; i++)
            locks[i] = new Object();
        return locks;
    }

    private static Object heapLock(Object handle) {
        return HEAP_LOCKS[System.identityHashCode(handle) & HEAP_LOCK_MASK];
    }

    /**
     * Returns the singleton instance of NativeAccess.
     *
     * @param <T> the type of the object being accessed
     * @return the singleton instance of NativeAccess
     */
    @SuppressWarnings("unchecked")
    public static <T> NativeAccess<T> instance() {
        //noinspection unchecked
        return (NativeAccess<T>) INSTANCE;
    }

    /**
     * Reads a byte from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the byte value at the specified offset
     */
    @Override
    public byte readByte(T handle, long offset) {
        return handle == null ? OS.memory().readByte(offset)
                : UNSAFE_HEAP_DENIED ? readArrayByteAt(handle, toByteIndex(handle, offset))
                : OS.memory().readByte(handle, offset);
    }

    /**
     * Reads a short from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the short value at the specified offset
     */
    @Override
    public short readShort(T handle, long offset) {
        return handle == null ? OS.memory().readShort(offset)
                : UNSAFE_HEAP_DENIED ? (short) readHeapBits(handle, offset, 2)
                : OS.memory().readShort(handle, offset);
    }

    /**
     * Reads a char from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the char value at the specified offset
     */
    @Override
    public char readChar(T handle, long offset) {
        return (char) readShort(handle, offset);
    }

    /**
     * Reads an int from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the int value at the specified offset
     */
    @Override
    public int readInt(T handle, long offset) {
        return handle == null ? OS.memory().readInt(offset)
                : UNSAFE_HEAP_DENIED ? (int) readHeapBits(handle, offset, 4)
                : OS.memory().readInt(handle, offset);
    }

    /**
     * Reads a long from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the long value at the specified offset
     */
    @Override
    public long readLong(T handle, long offset) {
        return handle == null ? OS.memory().readLong(offset)
                : UNSAFE_HEAP_DENIED ? readHeapBits(handle, offset, 8)
                : OS.memory().readLong(handle, offset);
    }

    /**
     * Reads a float from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the float value at the specified offset
     */
    @Override
    public float readFloat(T handle, long offset) {
        return handle == null ? OS.memory().readFloat(offset)
                : UNSAFE_HEAP_DENIED ? Float.intBitsToFloat((int) readHeapBits(handle, offset, 4))
                : OS.memory().readFloat(handle, offset);
    }

    /**
     * Reads a double from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the double value at the specified offset
     */
    @Override
    public double readDouble(T handle, long offset) {
        return handle == null ? OS.memory().readDouble(offset)
                : UNSAFE_HEAP_DENIED ? Double.longBitsToDouble(readHeapBits(handle, offset, 8))
                : OS.memory().readDouble(handle, offset);
    }

    /**
     * Reads a volatile int from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the volatile int value at the specified offset
     */
    @Override
    public int readVolatileInt(T handle, long offset) {
        if (handle == null)
            return OS.memory().readVolatileInt(offset);
        if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                return (int) readHeapBits(handle, offset, 4);
            }
        }
        return OS.memory().readVolatileInt(handle, offset);
    }

    /**
     * Reads a volatile long from the given offset.
     *
     * @param handle the object to read from
     * @param offset the offset to read from
     * @return the volatile long value at the specified offset
     */
    @Override
    public long readVolatileLong(T handle, long offset) {
        if (handle == null)
            return OS.memory().readVolatileLong(offset);
        if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                return readHeapBits(handle, offset, 8);
            }
        }
        return OS.memory().readVolatileLong(handle, offset);
    }

    /**
     * Writes a byte to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i8     the byte value to write
     */
    @Override
    public void writeByte(T handle, long offset, byte i8) {
        if (handle == null)
            OS.memory().writeByte(offset, i8);
        else if (UNSAFE_HEAP_DENIED)
            writeArrayByteAt(handle, toByteIndex(handle, offset), i8);
        else
            OS.memory().writeByte(handle, offset, i8);
    }

    /**
     * Writes a short to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i      the short value to write
     */
    @Override
    public void writeShort(T handle, long offset, short i) {
        if (handle == null)
            OS.memory().writeShort(offset, i);
        else if (UNSAFE_HEAP_DENIED)
            writeHeapBits(handle, offset, 2, i);
        else
            OS.memory().writeShort(handle, offset, i);
    }

    /**
     * Writes a char to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param c      the char value to write
     */
    @Override
    public void writeChar(T handle, long offset, char c) {
        writeShort(handle, offset, (short) c);
    }

    /**
     * Writes an int to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i      the int value to write
     */
    @Override
    public void writeInt(T handle, long offset, int i) {
        if (handle == null)
            OS.memory().writeInt(offset, i);
        else if (UNSAFE_HEAP_DENIED)
            writeHeapBits(handle, offset, 4, i);
        else
            OS.memory().writeInt(handle, offset, i);
    }

    /**
     * Writes an ordered int to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i      the ordered int value to write
     */
    @Override
    public void writeOrderedInt(T handle, long offset, int i) {
        if (handle == null) {
            OS.memory().writeOrderedInt(offset, i);
        } else if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                writeHeapBits(handle, offset, 4, i);
            }
        } else {
            OS.memory().writeOrderedInt(handle, offset, i);
        }
    }

    /**
     * Writes a long to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i      the long value to write
     */
    @Override
    public void writeLong(T handle, long offset, long i) {
        if (handle == null)
            OS.memory().writeLong(offset, i);
        else if (UNSAFE_HEAP_DENIED)
            writeHeapBits(handle, offset, 8, i);
        else
            OS.memory().writeLong(handle, offset, i);
    }

    /**
     * Writes an ordered long to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param i      the ordered long value to write
     */
    @Override
    public void writeOrderedLong(T handle, long offset, long i) {
        if (handle == null) {
            OS.memory().writeOrderedLong(offset, i);
        } else if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                writeHeapBits(handle, offset, 8, i);
            }
        } else {
            OS.memory().writeOrderedLong(handle, offset, i);
        }
    }

    /**
     * Writes a float to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param d      the float value to write
     */
    @Override
    public void writeFloat(T handle, long offset, float d) {
        if (handle == null)
            OS.memory().writeFloat(offset, d);
        else if (UNSAFE_HEAP_DENIED)
            writeHeapBits(handle, offset, 4, Float.floatToRawIntBits(d));
        else
            OS.memory().writeFloat(handle, offset, d);
    }

    /**
     * Writes a double to the given offset.
     *
     * @param handle the object to write to
     * @param offset the offset to write to
     * @param d      the double value to write
     */
    @Override
    public void writeDouble(T handle, long offset, double d) {
        if (handle == null)
            OS.memory().writeDouble(offset, d);
        else if (UNSAFE_HEAP_DENIED)
            writeHeapBits(handle, offset, 8, Double.doubleToRawLongBits(d));
        else
            OS.memory().writeDouble(handle, offset, d);
    }

    /**
     * Performs a compare-and-swap operation on an int value at the given offset.
     *
     * @param handle   the object to modify
     * @param offset   the offset to modify
     * @param expected the expected int value
     * @param value    the new int value
     * @return true if the swap was successful, false otherwise
     */
    @Override
    public boolean compareAndSwapInt(T handle, long offset, int expected, int value) {
        if (handle == null)
            return OS.memory().compareAndSwapInt(offset, expected, value);
        if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                if ((int) readHeapBits(handle, offset, 4) != expected)
                    return false;
                writeHeapBits(handle, offset, 4, value);
                return true;
            }
        }
        return OS.memory().compareAndSwapInt(handle, offset, expected, value);
    }

    /**
     * Performs a compare-and-swap operation on a long value at the given offset.
     *
     * @param handle   the object to modify
     * @param offset   the offset to modify
     * @param expected the expected long value
     * @param value    the new long value
     * @return true if the swap was successful, false otherwise
     */
    @Override
    public boolean compareAndSwapLong(T handle, long offset, long expected, long value) {
        if (handle == null)
            return OS.memory().compareAndSwapLong(offset, expected, value);
        if (UNSAFE_HEAP_DENIED) {
            synchronized (heapLock(handle)) {
                if (readHeapBits(handle, offset, 8) != expected)
                    return false;
                writeHeapBits(handle, offset, 8, value);
                return true;
            }
        }
        return OS.memory().compareAndSwapLong(handle, offset, expected, value);
    }

    /**
     * Returns the byte order of the native platform.
     *
     * @param handle the object being accessed
     * @return the byte order of the native platform
     */
    @Override
    public ByteOrder byteOrder(T handle) {
        return ByteOrder.nativeOrder();
    }

    /**
     * Writes bytes to the specified memory region.
     *
     * @param handle the object to write to
     * @param offset the starting offset
     * @param len    the length of the memory region
     * @param b      the byte value to write
     */
    @Override
    public void writeBytes(T handle, long offset, long len, byte b) {
        if (handle == null)
            OS.memory().setMemory(offset, len, b);
        else if (UNSAFE_HEAP_DENIED)
            fillHeapBytes(handle, offset, len, b);
        else
            OS.memory().setMemory(handle, offset, len, b);
    }

    /**
     * Sets the specified memory region to zero.
     *
     * @param handle the object to modify
     * @param offset the starting offset
     * @param len    the length of the memory region
     */
    @Override
    public void zeroOut(T handle, long offset, long len) {
        writeBytes(handle, offset, len, (byte) 0);
    }

    private static int byteShift(int bytePos, int mask) {
        int sub = bytePos & mask;
        return (NATIVE_LITTLE_ENDIAN ? sub : (mask - sub)) << 3;
    }

    private static int replaceByte(int word, int shift, byte v) {
        return (word & ~(0xFF << shift)) | ((v & 0xFF) << shift);
    }

    private static long replaceByte(long word, int shift, byte v) {
        return (word & ~(0xFFL << shift)) | ((v & 0xFFL) << shift);
    }

    private static int toByteIndex(Object handle, long offset) {
        long base;
        if (handle instanceof byte[]) base = ArrayAccessors.BYTE_BASE;
        else if (handle instanceof boolean[]) base = ArrayAccessors.BOOLEAN_BASE;
        else if (handle instanceof short[]) base = ArrayAccessors.SHORT_BASE;
        else if (handle instanceof char[]) base = ArrayAccessors.CHAR_BASE;
        else if (handle instanceof int[]) base = ArrayAccessors.INT_BASE;
        else if (handle instanceof long[]) base = ArrayAccessors.LONG_BASE;
        else if (handle instanceof float[]) base = ArrayAccessors.FLOAT_BASE;
        else if (handle instanceof double[]) base = ArrayAccessors.DOUBLE_BASE;
        else throw new UnsupportedOperationException(
                "Raw heap object memory access is unsupported under --sun-misc-unsafe-memory-access=deny: "
                        + handle.getClass().getName());
        return Math.toIntExact(offset - base);
    }

    private static byte readArrayByteAt(Object h, int pos) {
        if (h instanceof byte[]) return ((byte[]) h)[pos];
        if (h instanceof boolean[]) return (byte) (((boolean[]) h)[pos] ? 1 : 0);
        if (h instanceof short[]) return (byte) (((short[]) h)[pos >>> 1] >>> byteShift(pos, 1));
        if (h instanceof char[]) return (byte) (((char[]) h)[pos >>> 1] >>> byteShift(pos, 1));
        if (h instanceof int[]) return (byte) (((int[]) h)[pos >>> 2] >>> byteShift(pos, 3));
        if (h instanceof long[]) return (byte) (((long[]) h)[pos >>> 3] >>> byteShift(pos, 7));
        if (h instanceof float[]) return (byte) (Float.floatToRawIntBits(((float[]) h)[pos >>> 2]) >>> byteShift(pos, 3));
        if (h instanceof double[]) return (byte) (Double.doubleToRawLongBits(((double[]) h)[pos >>> 3]) >>> byteShift(pos, 7));
        throw new UnsupportedOperationException("Unsupported array type: " + h.getClass().getName());
    }

    private static void writeArrayByteAt(Object h, int pos, byte v) {
        if (h instanceof byte[]) ((byte[]) h)[pos] = v;
        else if (h instanceof boolean[]) ((boolean[]) h)[pos] = v != 0;
        else if (h instanceof short[]) ((short[]) h)[pos >>> 1] = (short) replaceByte(((short[]) h)[pos >>> 1], byteShift(pos, 1), v);
        else if (h instanceof char[]) ((char[]) h)[pos >>> 1] = (char) replaceByte(((char[]) h)[pos >>> 1], byteShift(pos, 1), v);
        else if (h instanceof int[]) ((int[]) h)[pos >>> 2] = replaceByte(((int[]) h)[pos >>> 2], byteShift(pos, 3), v);
        else if (h instanceof long[]) ((long[]) h)[pos >>> 3] = replaceByte(((long[]) h)[pos >>> 3], byteShift(pos, 7), v);
        else if (h instanceof float[]) ((float[]) h)[pos >>> 2] = Float.intBitsToFloat(replaceByte(Float.floatToRawIntBits(((float[]) h)[pos >>> 2]), byteShift(pos, 3), v));
        else if (h instanceof double[]) ((double[]) h)[pos >>> 3] = Double.longBitsToDouble(replaceByte(Double.doubleToRawLongBits(((double[]) h)[pos >>> 3]), byteShift(pos, 7), v));
        else throw new UnsupportedOperationException("Unsupported array type: " + h.getClass().getName());
    }

    private static long readHeapBits(Object handle, long offset, int size) {
        int pos = toByteIndex(handle, offset);
        long v = 0L;
        for (int k = 0; k < size; k++)
            v |= (readArrayByteAt(handle, pos + k) & 0xFFL) << ((NATIVE_LITTLE_ENDIAN ? k : (size - 1 - k)) << 3);
        return v;
    }

    private static void writeHeapBits(Object handle, long offset, int size, long value) {
        int pos = toByteIndex(handle, offset);
        for (int k = 0; k < size; k++)
            writeArrayByteAt(handle, pos + k, (byte) (value >>> ((NATIVE_LITTLE_ENDIAN ? k : (size - 1 - k)) << 3)));
    }

    private static void fillHeapBytes(Object handle, long offset, long len, byte b) {
        int pos = toByteIndex(handle, offset), count = Math.toIntExact(len);
        if (count < 0)
            throw new IllegalArgumentException("Negative length: " + len);
        if (handle instanceof byte[])
            Arrays.fill((byte[]) handle, pos, pos + count, b);
        else
            for (int i = 0; i < count; i++)
                writeArrayByteAt(handle, pos + i, b);
    }
}

/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.hashing;

import java.lang.reflect.Field;
import java.nio.ByteOrder;

/** Detects String storage that can be hashed directly as native-order UTF-16. */
final class NativeUtf16 {
    /** Only the library's own implementations may receive the String's backing array. */
    interface BuiltIn {
    }

    private static final Field VALUE = findValueField();

    private NativeUtf16() {
    }

    private static Field findValueField() {
        try {
            Field field = String.class.getDeclaredField("value");
            if (field.getType() != byte[].class)
                return null;
            field.setAccessible(true);
            byte[] sample = (byte[]) field.get("\u1234\u5678");
            boolean little = ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN;
            if (sample.length == 4 && sample[0] == (little ? 0x34 : 0x12)
                    && sample[1] == (little ? 0x12 : 0x34) && sample[2] == (little ? 0x78 : 0x56)
                    && sample[3] == (little ? 0x56 : 0x78))
                return field;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // A VM may keep its String representation private or use a different layout.
        }
        return null;
    }

    static byte[] bytes(String text) {
        if (VALUE != null) {
            try {
                byte[] bytes = (byte[]) VALUE.get(text);
                if (bytes.length == 2L * text.length())
                    return bytes;
            } catch (IllegalAccessException unavailable) {
                // Use the character accessor.
            }
        }
        return null;
    }
}

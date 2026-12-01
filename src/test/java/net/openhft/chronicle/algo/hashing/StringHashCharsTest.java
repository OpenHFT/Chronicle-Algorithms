/*
 * Copyright 2013-2026 chronicle.software; SPDX-License-Identifier: Apache-2.0
 */
package net.openhft.chronicle.algo.hashing;

import net.openhft.chronicle.algo.bytes.Accessor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link LongHashFunction#hashChars(String)} must hash the chars of the String, the same as the
 * {@code char[]} and {@code StringBuilder} overloads, whatever the String's internal layout.
 * On Java 9+ a Latin-1 String keeps its chars in a compact {@code byte[]}; it must not be read as
 * if it were a {@code char[]}.
 */
class StringHashCharsTest {

    private static final String LATIN1 = "abcdefgh";
    private static final String LATIN1_ACCENTED = "na\u00efve caf\u00e9 \u00e0 la cr\u00e8me";
    private static final String UTF16 = "abcdefg\u20ac";

    private static LongHashFunction[] functions() {
        return new LongHashFunction[]{
                LongHashFunction.xx_r39(),
                LongHashFunction.xx_r39(42),
                LongHashFunction.city_1_1(),
                LongHashFunction.murmur_3()
        };
    }

    private static void assertSameAsCharArray(String s) {
        // a fresh copy so the value array is not a shared literal
        String str = new String(s.toCharArray());
        char[] chars = str.toCharArray();
        for (LongHashFunction f : functions()) {
            assertEquals(f.hashChars(chars), f.hashChars(str), "hashChars(String) " + f + " \"" + s + "\"");
            assertEquals(f.hashChars(new StringBuilder(str)), f.hashChars(str), "StringBuilder vs String " + f);
            for (int off = 0; off <= chars.length; off++) {
                for (int len = 0; off + len <= chars.length; len++) {
                    assertEquals(f.hashChars(chars, off, len), f.hashChars(str, off, len),
                            "hashChars(String, " + off + ", " + len + ") " + f + " \"" + s + "\"");
                }
            }
        }
    }

    @Test
    void latin1StringHashesLikeCharArray() {
        assertSameAsCharArray(LATIN1);
    }

    @Test
    void accentedLatin1StringHashesLikeCharArray() {
        assertSameAsCharArray(LATIN1_ACCENTED);
    }

    @Test
    void utf16StringHashesLikeCharArray() {
        assertSameAsCharArray(UTF16);
    }

    @Test
    void latin1StringKnownHash() {
        // xxHash r39 of the 16 bytes of "abcdefgh" as little-endian UTF-16, the same value as
        // hashChars("abcdefgh".toCharArray()) on a little-endian machine
        if (java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN)
            assertEquals(0xde82e98c0412a802L, LongHashFunction.xx_r39().hashChars(new String(LATIN1.toCharArray())));
    }

    @Test
    void stringAccessorHashesChars() {
        String str = new String(LATIN1.toCharArray());
        char[] chars = str.toCharArray();
        LongHashFunction f = LongHashFunction.xx_r39();
        assertEquals(f.hashChars(chars), f.hash(Accessor.stringAccessor(), str, 0, chars.length));
        assertEquals(f.hashChars(chars, 1, 2), f.hash(Accessor.stringAccessor(), str, 1, 2));
    }

    @Test
    void emptyAndShortKeysMatchTheirCharArrays() {
        for (String key : new String[]{"", "a", "ab", "caf", "caf\u00e9"})
            assertSameAsCharArray(key);
    }
}

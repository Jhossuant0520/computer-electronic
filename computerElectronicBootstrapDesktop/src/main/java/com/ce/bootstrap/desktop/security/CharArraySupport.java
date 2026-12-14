package com.ce.bootstrap.desktop.security;

/** Limpieza de buffers de contraseña en memoria. */
public final class CharArraySupport {

    private CharArraySupport() {
    }

    public static void clear(char[] value) {
        if (value != null) {
            java.util.Arrays.fill(value, '\0');
        }
    }

    public static boolean contentEquals(char[] left, char[] right) {
        if (left == null || right == null || left.length == 0 || right.length != left.length) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < left.length; i++) {
            diff |= left[i] ^ right[i];
        }
        return diff == 0;
    }
}

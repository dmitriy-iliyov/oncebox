package io.github.dmitriyiliyov.oncebox.core.utils;

public final class StringUtils {

    private StringUtils() { }

    public static boolean isBlank(String str) {
        return str == null || str.isBlank();
    }
}

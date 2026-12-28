package io.github.dmitriyiliyov.oncebox.core.inbox;

import io.github.dmitriyiliyov.oncebox.core.utils.StringUtils;

import java.util.Objects;

public final class ScopeUtils {

    private static final int MAX_LENGTH = 255;

    private ScopeUtils() { }

    public static void validate(String scope) {
        Objects.requireNonNull(scope, "scope cannot be null");
        if (StringUtils.isBlank(scope)) {
            throw new IllegalArgumentException("scope cannot be empty or blank");
        }
        if (!scope.equals(scope.strip())) {
            throw new IllegalArgumentException("scope cannot start or end with whitespace");
        }
        if (scope.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("scope cannot be longer than %d characters".formatted(MAX_LENGTH));
        }
    }
}

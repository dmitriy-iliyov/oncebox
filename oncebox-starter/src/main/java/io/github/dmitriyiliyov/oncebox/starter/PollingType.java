package io.github.dmitriyiliyov.oncebox.starter;

import io.github.dmitriyiliyov.oncebox.core.utils.StringUtils;

/**
 * How often a background task polls the database: at a fixed delay or at one that grows while there is nothing
 * to do.
 */
public enum PollingType {
    FIXED, ADAPTIVE;

    /**
     * Resolves a polling type by its name, ignoring case.
     *
     * @throws IllegalArgumentException if the value is {@code null}, blank or not a polling type
     */
    public static PollingType from(String value) {
        if (StringUtils.isBlank(value)) {
            throw new IllegalArgumentException("PollingType is null or blank");
        }
        try {
            return valueOf(value.toUpperCase());
        } catch (Exception e) {
            throw new IllegalArgumentException("Unsupported polling type '%s'".formatted(value));
        }
    }
}

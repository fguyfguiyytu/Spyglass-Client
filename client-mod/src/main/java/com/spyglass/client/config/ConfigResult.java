package com.spyglass.client.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Outcome of an asynchronous configuration operation.
 *
 * @param <T> result value type (snapshot, preset info, preset list, ...)
 */
public final class ConfigResult<T> {
    private final boolean success;
    private final T value;
    private final String message;
    private final List<String> warnings;

    private ConfigResult(boolean success, T value, String message, List<String> warnings) {
        this.success = success;
        this.value = value;
        this.message = message == null ? "" : message;
        this.warnings = warnings == null || warnings.isEmpty()
                ? Collections.<String>emptyList()
                : Collections.unmodifiableList(new ArrayList<String>(warnings));
    }

    public static <T> ConfigResult<T> success(T value, String message, List<String> warnings) {
        return new ConfigResult<T>(true, value, message, warnings);
    }

    public static <T> ConfigResult<T> success(T value, String message) {
        return new ConfigResult<T>(true, value, message, null);
    }

    public static <T> ConfigResult<T> failure(String message, List<String> warnings) {
        return new ConfigResult<T>(false, null, message, warnings);
    }

    public static <T> ConfigResult<T> failure(String message) {
        return new ConfigResult<T>(false, null, message, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public T getValue() {
        return value;
    }

    public String getMessage() {
        return message;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    public T requireValue() {
        if (!success) {
            throw new IllegalStateException(message);
        }
        return Objects.requireNonNull(value, "Successful result has no value");
    }

    @Override
    public String toString() {
        return "ConfigResult{success=" + success + ", message='" + message + "', warnings=" + warnings.size() + "}";
    }
}

package com.spyglass.client.config;

/**
 * Checked storage failure with a user-readable reason.
 */
public final class ConfigStorageException extends Exception {
    public ConfigStorageException(String message) {
        super(message);
    }

    public ConfigStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}

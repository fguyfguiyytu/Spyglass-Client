package com.spyglass.client.module.setting;

import java.util.Objects;

/**
 * Base type for a named, typed module setting.
 *
 * <p>Subclasses define validation in {@link #normalize(Object)}. Values exposed
 * by {@link #getValue()} are therefore always valid for the concrete setting.</p>
 *
 * @param <T> immutable Java value type held by the setting
 */
public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;
    private T value;

    protected Setting(String name, String description, T defaultValue) {
        this.name = requireText(name, "Setting name");
        this.description = Objects.requireNonNull(description, "Setting description must not be null").trim();
        this.defaultValue = Objects.requireNonNull(defaultValue, "Default value must not be null");
        this.value = defaultValue;
    }

    public final String getName() {
        return name;
    }

    public final String getDescription() {
        return description;
    }

    public final T getDefaultValue() {
        return defaultValue;
    }

    public final T getValue() {
        return value;
    }

    /**
     * Updates this setting after passing the value through {@link #normalize(Object)}.
     *
     * @throws IllegalArgumentException if the value is invalid for this setting
     */
    public final void setValue(T newValue) {
        this.value = normalize(newValue);
    }

    public final void reset() {
        setValue(defaultValue);
    }

    public final boolean isDefaultValue() {
        return defaultValue.equals(value);
    }

    /**
     * Validates and optionally normalises a candidate value.
     *
     * @throws IllegalArgumentException if the value is not allowed
     */
    protected abstract T normalize(T value);

    static String requireText(String text, String label) {
        Objects.requireNonNull(text, label + " must not be null");
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return trimmed;
    }
}

package com.spyglass.client.module.setting;

import com.spyglass.client.render.RenderColor;

import java.util.Objects;

/**
 * An RGBA colour setting backed by the render layer's immutable
 * {@link RenderColor}. Useful for module accent colours and UI themes.
 */
public final class ColorSetting extends Setting<RenderColor> {
    public ColorSetting(String name, String description, RenderColor defaultValue) {
        super(name, description, Objects.requireNonNull(defaultValue, "Default colour must not be null"));
    }

    public ColorSetting(String name, RenderColor defaultValue) {
        this(name, "", defaultValue);
    }

    @Override
    protected RenderColor normalize(RenderColor value) {
        if (value == null) {
            throw new IllegalArgumentException("Setting '" + getName() + "' cannot be null");
        }
        return value;
    }
}

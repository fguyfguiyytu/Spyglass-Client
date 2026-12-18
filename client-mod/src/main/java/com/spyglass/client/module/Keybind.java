package com.spyglass.client.module;

import org.lwjgl.input.Keyboard;

/**
 * A keyboard shortcut assigned to a module.
 *
 * <p>Key codes are LWJGL keyboard codes such as {@link Keyboard#KEY_R}.
 * {@link Keyboard#KEY_NONE} represents an unbound shortcut. The event-driven
 * {@link #matches(int)} method is used for in-game toggling; {@link #isPressed()}
 * is available for polling when a module needs the physical key state.</p>
 */
public final class Keybind {
    public static final int UNBOUND = Keyboard.KEY_NONE;

    private volatile int keyCode;

    public Keybind() {
        this(UNBOUND);
    }

    public Keybind(int keyCode) {
        setKeyCode(keyCode);
    }

    public int getKeyCode() {
        return keyCode;
    }

    /**
     * Changes the shortcut. Negative codes are not valid keyboard keys.
     */
    public void setKeyCode(int keyCode) {
        if (keyCode < UNBOUND) {
            throw new IllegalArgumentException("Key code must be non-negative: " + keyCode);
        }
        this.keyCode = keyCode;
    }

    public boolean isBound() {
        return keyCode != UNBOUND;
    }

    /**
     * Returns whether a key press should activate this shortcut. Unbound
     * shortcuts never match, including when {@code keyCode} is unbound.
     */
    public boolean matches(int pressedKeyCode) {
        return isBound() && keyCode == pressedKeyCode;
    }

    /**
     * Polls the physical keyboard through LWJGL. Prefer {@link #matches(int)}
     * from Forge input events.
     */
    public boolean isPressed() {
        return isBound() && Keyboard.isKeyDown(keyCode);
    }

    /**
     * Human-readable key name for future configuration interfaces.
     */
    public String getDisplayName() {
        if (!isBound()) {
            return "NONE";
        }
        String name = Keyboard.getKeyName(keyCode);
        return name == null ? "KEY_" + keyCode : name;
    }
}

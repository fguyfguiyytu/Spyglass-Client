package com.spyglass.client.module;

import org.junit.Test;
import org.lwjgl.input.Keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class KeybindTest {
    @Test
    public void defaultsToUnboundAndNeverMatches() {
        Keybind keybind = new Keybind();

        assertEquals(Keybind.UNBOUND, keybind.getKeyCode());
        assertFalse(keybind.isBound());
        assertFalse(keybind.matches(Keybind.UNBOUND));
        assertFalse(keybind.matches(Keyboard.KEY_R));
        assertFalse(keybind.isPressed());
        assertEquals("NONE", keybind.getDisplayName());
    }

    @Test
    public void boundKeybindMatchesOnlyItsOwnCode() {
        Keybind keybind = new Keybind(Keyboard.KEY_R);

        assertTrue(keybind.isBound());
        assertEquals(Keyboard.KEY_R, keybind.getKeyCode());
        assertTrue(keybind.matches(Keyboard.KEY_R));
        assertFalse(keybind.matches(Keyboard.KEY_G));
        assertFalse(keybind.matches(Keybind.UNBOUND));
    }

    @Test
    public void keybindCanBeRebound() {
        Keybind keybind = new Keybind(Keyboard.KEY_R);

        keybind.setKeyCode(Keyboard.KEY_G);

        assertEquals(Keyboard.KEY_G, keybind.getKeyCode());
        assertTrue(keybind.matches(Keyboard.KEY_G));
        assertFalse(keybind.matches(Keyboard.KEY_R));

        keybind.setKeyCode(Keybind.UNBOUND);
        assertFalse(keybind.isBound());
        assertFalse(keybind.matches(Keyboard.KEY_G));
    }

    @Test
    public void negativeKeyCodeIsRejectedWithoutChangingExistingBinding() {
        Keybind keybind = new Keybind(Keyboard.KEY_R);

        assertThrows(IllegalArgumentException.class, () -> keybind.setKeyCode(-1));
        assertThrows(IllegalArgumentException.class, () -> new Keybind(-42));
        assertEquals(Keyboard.KEY_R, keybind.getKeyCode());
    }
}

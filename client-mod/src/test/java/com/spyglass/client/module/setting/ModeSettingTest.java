package com.spyglass.client.module.setting;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ModeSettingTest {
    @Test
    public void storesModesInOrderAndAcceptsKnownValues() {
        ModeSetting setting = new ModeSetting(
                "  Mode  ", "  Sorting strategy  ", "Fast", " Fast ", "Safe", "Balanced");

        assertEquals("Mode", setting.getName());
        assertEquals("Sorting strategy", setting.getDescription());
        assertEquals(Arrays.asList("Fast", "Safe", "Balanced"), setting.getModes());
        assertEquals("Fast", setting.getDefaultValue());
        assertEquals("Fast", setting.getValue());
        assertTrue(setting.isDefaultValue());

        setting.setValue(" Safe ");
        assertEquals("Safe", setting.getValue());
        assertFalse(setting.isDefaultValue());
        setting.setValue("Balanced");
        setting.reset();
        assertEquals("Fast", setting.getValue());
        assertTrue(setting.isDefaultValue());
    }

    @Test
    public void nextAndPreviousCycleAndWrap() {
        ModeSetting setting = new ModeSetting("Mode", "", "Fast", "Fast", "Safe", "Balanced");

        assertEquals("Safe", setting.next());
        assertEquals("Balanced", setting.next());
        assertEquals("Fast", setting.next());
        assertEquals("Balanced", setting.previous());
        assertEquals("Safe", setting.previous());
        assertEquals("Fast", setting.previous());
        assertEquals("Fast", setting.getValue());
    }

    @Test
    public void singleModeStillSupportsCycling() {
        ModeSetting setting = new ModeSetting("Mode", "", "Only", "Only");

        assertEquals(Collections.singletonList("Only"), setting.getModes());
        assertEquals("Only", setting.next());
        assertEquals("Only", setting.previous());
    }

    @Test
    public void modeListIsUnmodifiable() {
        ModeSetting setting = new ModeSetting("Mode", "", "Fast", "Fast", "Safe");

        assertThrows(UnsupportedOperationException.class, () -> setting.getModes().add("Unsafe"));
        assertThrows(UnsupportedOperationException.class, () -> setting.getModes().clear());
        assertEquals(Arrays.asList("Fast", "Safe"), setting.getModes());
    }

    @Test
    public void rejectsUnknownAndNullValuesWithoutMutation() {
        ModeSetting setting = new ModeSetting("Mode", "", "Fast", "Fast", "Safe");

        assertThrows(IllegalArgumentException.class, () -> setting.setValue("Unknown"));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue((String) null));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue("   "));
        assertEquals("Fast", setting.getValue());
    }

    @Test
    public void rejectsInvalidModeDefinitions() {
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("No modes", "", "Fast"));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Empty mode", "", "Fast", "Fast", "  "));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Null mode", "", "Fast", "Fast", null));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Duplicate", "", "Fast", "Fast", " Safe ", "Safe"));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Unknown default", "", "Missing", "Fast", "Safe"));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Null default", "", null, "Fast", "Safe"));
        assertThrows(IllegalArgumentException.class,
                () -> new ModeSetting("Null modes", "", "Fast", (String[]) null));
        assertThrows(NullPointerException.class,
                () -> new ModeSetting("Null description", null, "Fast", "Fast", "Safe"));
    }
}

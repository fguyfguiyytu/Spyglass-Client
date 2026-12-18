package com.spyglass.client.module.setting;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class NumberSettingTest {
    @Test
    public void storesBoundsStepAndUpdatesWithinRange() {
        NumberSetting setting = new NumberSetting("  Speed  ", "  Movement speed  ", 5.0D, 0.0D, 10.0D, 0.5D);

        assertEquals("Speed", setting.getName());
        assertEquals("Movement speed", setting.getDescription());
        assertEquals(0.0D, setting.getMin(), 0.0D);
        assertEquals(10.0D, setting.getMax(), 0.0D);
        assertEquals(0.5D, setting.getStep(), 0.0D);
        assertEquals(Double.valueOf(5.0D), setting.getDefaultValue());
        assertEquals(Double.valueOf(5.0D), setting.getValue());
        assertTrue(setting.isDefaultValue());

        setting.setValue(0.0D);
        assertEquals(Double.valueOf(0.0D), setting.getValue());
        assertFalse(setting.isDefaultValue());
        setting.setValue(10.0D);
        assertEquals(Double.valueOf(10.0D), setting.getValue());
        setting.setValue(2.25D);
        assertEquals(Double.valueOf(2.25D), setting.getValue());
        setting.reset();
        assertEquals(Double.valueOf(5.0D), setting.getValue());
        assertTrue(setting.isDefaultValue());
    }

    @Test
    public void acceptsDecimalRangeAndZeroMinimum() {
        NumberSetting setting = new NumberSetting("Brightness", 1.0D, -1.5D, 1.5D, 0.1D);

        setting.setValue(-1.5D);
        setting.setValue(1.5D);
        assertEquals("", setting.getDescription());
        assertEquals(Double.valueOf(1.5D), setting.getValue());
    }

    @Test
    public void rejectsOutOfRangeNonFiniteAndNullValuesWithoutMutation() {
        NumberSetting setting = new NumberSetting("Speed", 5.0D, 0.0D, 10.0D, 0.5D);

        assertThrows(IllegalArgumentException.class, () -> setting.setValue(-0.01D));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue(10.01D));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue(Double.NEGATIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> setting.setValue((Double) null));
        assertEquals(Double.valueOf(5.0D), setting.getValue());
    }

    @Test
    public void rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Bad range", 5.0D, 10.0D, 0.0D, 1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Zero step", 5.0D, 0.0D, 10.0D, 0.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Negative step", 5.0D, 0.0D, 10.0D, -1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("NaN step", 5.0D, 0.0D, 10.0D, Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Infinite min", 5.0D, Double.NEGATIVE_INFINITY, 10.0D, 1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Infinite max", 5.0D, 0.0D, Double.POSITIVE_INFINITY, 1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Default too low", -1.0D, 0.0D, 10.0D, 1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("Default too high", 11.0D, 0.0D, 10.0D, 1.0D));
        assertThrows(IllegalArgumentException.class,
                () -> new NumberSetting("NaN default", Double.NaN, 0.0D, 10.0D, 1.0D));
    }
}

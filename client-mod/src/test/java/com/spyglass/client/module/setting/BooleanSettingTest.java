package com.spyglass.client.module.setting;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class BooleanSettingTest {
    @Test
    public void storesTogglesAndResetsItsValue() {
        BooleanSetting setting = new BooleanSetting("  Sprint  ", "  Sprint setting  ", true);

        assertEquals("Sprint", setting.getName());
        assertEquals("Sprint setting", setting.getDescription());
        assertEquals(Boolean.TRUE, setting.getDefaultValue());
        assertEquals(Boolean.TRUE, setting.getValue());
        assertTrue(setting.isDefaultValue());

        setting.toggle();
        assertEquals(Boolean.FALSE, setting.getValue());
        assertFalse(setting.isDefaultValue());

        setting.setValue(Boolean.TRUE);
        assertEquals(Boolean.TRUE, setting.getValue());
        setting.setValue(Boolean.FALSE);
        setting.reset();
        assertEquals(Boolean.TRUE, setting.getValue());
        assertTrue(setting.isDefaultValue());
    }

    @Test
    public void convenienceConstructorUsesEmptyDescription() {
        BooleanSetting setting = new BooleanSetting("Enabled", false);

        assertEquals("", setting.getDescription());
        assertEquals(Boolean.FALSE, setting.getValue());
        setting.toggle();
        assertEquals(Boolean.TRUE, setting.getValue());
    }

    @Test
    public void rejectsNullValueAndInvalidMetadata() {
        BooleanSetting setting = new BooleanSetting("Enabled", false);

        assertThrows(IllegalArgumentException.class, () -> setting.setValue(null));
        assertEquals(Boolean.FALSE, setting.getValue());
        assertThrows(NullPointerException.class, () -> new BooleanSetting(null, "description", true));
        assertThrows(IllegalArgumentException.class, () -> new BooleanSetting("   ", "description", true));
        assertThrows(NullPointerException.class, () -> new BooleanSetting("Name", null, true));
    }
}

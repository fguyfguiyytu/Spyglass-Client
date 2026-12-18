package com.spyglass.client.module.setting;

import com.spyglass.client.render.CyberPalette;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ColorSettingTest {
    @Test
    public void storesDefaultsValidatesAndResetsColours() {
        ColorSetting setting = new ColorSetting("  Accent  ", "  UI accent colour  ", CyberPalette.CYAN);

        assertEquals("Accent", setting.getName());
        assertEquals("UI accent colour", setting.getDescription());
        assertEquals(CyberPalette.CYAN, setting.getDefaultValue());
        assertEquals(CyberPalette.CYAN, setting.getValue());
        assertTrue(setting.isDefaultValue());

        RenderColor magenta = CyberPalette.MAGENTA.withAlpha(0.6F);
        setting.setValue(magenta);
        assertEquals(magenta, setting.getValue());
        assertFalse(setting.isDefaultValue());
        setting.reset();
        assertEquals(CyberPalette.CYAN, setting.getValue());
    }

    @Test
    public void rejectsNullColourAndInvalidMetadata() {
        assertThrows(NullPointerException.class, () -> new ColorSetting("Accent", null));
        assertThrows(NullPointerException.class, () -> new ColorSetting(null, CyberPalette.CYAN));
        assertThrows(IllegalArgumentException.class, () -> new ColorSetting(" ", CyberPalette.CYAN));
        ColorSetting setting = new ColorSetting("Accent", CyberPalette.CYAN);
        assertThrows(IllegalArgumentException.class, () -> setting.setValue(null));
        assertEquals(CyberPalette.CYAN, setting.getValue());
    }
}

package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HybridPaletteTest {
    @Test
    public void hybridLinearColorsMatchDesignSpecification() {
        assertEquals(0xFF101114, HybridPalette.BACKGROUND.toArgb());
        assertEquals(0xFF1B1D21, HybridPalette.PANEL.toArgb());
        assertEquals(0xFF353940, HybridPalette.DIVIDER.toArgb());
        assertEquals(0xFFA1A6AE, HybridPalette.TEXT_SECONDARY.toArgb());
        assertEquals(0xFFF1F2F4, HybridPalette.TEXT_PRIMARY.toArgb());
        assertEquals(0xFF8CA8C8, HybridPalette.ACCENT.toArgb());
        assertEquals(0.0F, HybridPalette.CORNER_RADIUS - 1.5F, 0.0001F);
        assertEquals(1.0F, HybridPalette.LINE_WIDTH, 0.0F);
        assertEquals(6.0F, HybridPalette.SPACING, 0.0F);
    }

    @Test
    public void surfacesUseRestrainedOpacityAndKeepTheSingleAccent() {
        assertTrue("HUD surface must stay between 35% and 55% alpha",
                HybridPalette.SURFACE.getAlpha() >= 89 && HybridPalette.SURFACE.getAlpha() <= 140);
        assertTrue(HybridPalette.SURFACE_STRONG.getAlpha() > HybridPalette.SURFACE.getAlpha());
        assertEquals(HybridPalette.ACCENT.getRed(), HybridPalette.alpha(HybridPalette.ACCENT, 90).getRed());
        assertEquals(90, HybridPalette.alpha(HybridPalette.ACCENT, 90).getAlpha());
        assertEquals(HybridPalette.PANEL.getRed(), HybridPalette.rgba(HybridPalette.PANEL, 200).getRed());
        assertEquals(200, HybridPalette.rgba(HybridPalette.PANEL, 200).getAlpha());
    }
}

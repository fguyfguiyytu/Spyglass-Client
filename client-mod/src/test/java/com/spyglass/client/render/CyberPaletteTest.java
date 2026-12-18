package com.spyglass.client.render;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CyberPaletteTest {
    @Test
    public void exposesStableCyberTechSurfaceAndAccentTokens() {
        assertEquals(0xFF101114, CyberPalette.CANVAS.toArgb());
        assertEquals(0xF61B1D21, CyberPalette.PANEL.toArgb());
        assertEquals(0xFF1B1D21, CyberPalette.PANEL_ELEVATED.toArgb());
        assertEquals(0xFF353940, CyberPalette.PANEL_BORDER.toArgb());
        assertEquals(0x008CA8C8, CyberPalette.PANEL_GLOW.toArgb());

        assertEquals(RenderColor.rgb(140, 168, 200), CyberPalette.CYAN);
        assertEquals(RenderColor.rgb(120, 145, 174), CyberPalette.ELECTRIC_BLUE);
        assertEquals(RenderColor.rgb(120, 133, 150), CyberPalette.VIOLET);
        assertEquals(RenderColor.rgb(108, 121, 138), CyberPalette.MAGENTA);
        assertEquals(RenderColor.rgb(108, 168, 140), CyberPalette.SUCCESS);
        assertEquals(RenderColor.rgb(205, 168, 112), CyberPalette.WARNING);
        assertEquals(RenderColor.rgb(200, 112, 118), CyberPalette.DANGER);
        assertEquals(RenderColor.rgb(241, 242, 244), CyberPalette.TEXT_PRIMARY);
        assertEquals(RenderColor.rgb(161, 166, 174), CyberPalette.TEXT_SECONDARY);
        assertEquals(RenderColor.rgb(112, 117, 126), CyberPalette.TEXT_DIM);
    }

    @Test
    public void glowsShareAccentHuesWithLowOpacity() {
        assertEquals(CyberPalette.CYAN.withAlpha(0), CyberPalette.PANEL_GLOW);
        assertEquals(CyberPalette.CYAN.withAlpha(0), CyberPalette.GLOW_CYAN);
        assertEquals(CyberPalette.MAGENTA.withAlpha(0), CyberPalette.GLOW_MAGENTA);
        assertEquals(HybridPalette.DIVIDER.getRed(), CyberPalette.PANEL_BORDER.getRed());
        assertEquals(HybridPalette.DIVIDER.getGreen(), CyberPalette.PANEL_BORDER.getGreen());
        assertEquals(HybridPalette.DIVIDER.getBlue(), CyberPalette.PANEL_BORDER.getBlue());
    }

    @Test
    public void paletteIsCohesiveAndHasNoAccidentalDuplicateTokens() {
        RenderColor[] tokens = {
                CyberPalette.CANVAS, CyberPalette.PANEL, CyberPalette.PANEL_ELEVATED,
                CyberPalette.PANEL_BORDER, CyberPalette.CYAN,
                CyberPalette.ELECTRIC_BLUE, CyberPalette.VIOLET, CyberPalette.MAGENTA,
                CyberPalette.SUCCESS, CyberPalette.WARNING, CyberPalette.DANGER,
                CyberPalette.TEXT_PRIMARY, CyberPalette.TEXT_SECONDARY, CyberPalette.TEXT_DIM
        };
        Set<RenderColor> unique = new HashSet<RenderColor>();
        for (RenderColor token : tokens) {
            unique.add(token);
        }
        assertEquals(tokens.length, unique.size());
        assertTrue(CyberPalette.TEXT_PRIMARY.getRed() > CyberPalette.TEXT_SECONDARY.getRed());
        assertTrue(CyberPalette.TEXT_SECONDARY.getRed() > CyberPalette.TEXT_DIM.getRed());
        assertTrue(CyberPalette.PANEL.getAlpha() < 255 && CyberPalette.PANEL.getAlpha() > 200);
    }
}

package com.spyglass.client.render;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CyberPaletteTest {
    @Test
    public void exposesStableCyberTechSurfaceAndAccentTokens() {
        assertEquals(0xFF040812, CyberPalette.CANVAS.toArgb());
        assertEquals(0xE8081020, CyberPalette.PANEL.toArgb());
        assertEquals(0xFF0D182F, CyberPalette.PANEL_ELEVATED.toArgb());
        assertEquals(0x9400E5FF, CyberPalette.PANEL_BORDER.toArgb());
        assertEquals(0x2600E5FF, CyberPalette.PANEL_GLOW.toArgb());

        assertEquals(RenderColor.rgb(0, 229, 255), CyberPalette.CYAN);
        assertEquals(RenderColor.rgb(47, 128, 255), CyberPalette.ELECTRIC_BLUE);
        assertEquals(RenderColor.rgb(139, 92, 246), CyberPalette.VIOLET);
        assertEquals(RenderColor.rgb(255, 43, 214), CyberPalette.MAGENTA);
        assertEquals(RenderColor.rgb(57, 255, 136), CyberPalette.SUCCESS);
        assertEquals(RenderColor.rgb(255, 184, 51), CyberPalette.WARNING);
        assertEquals(RenderColor.rgb(255, 64, 105), CyberPalette.DANGER);
        assertEquals(RenderColor.rgb(230, 247, 255), CyberPalette.TEXT_PRIMARY);
        assertEquals(RenderColor.rgb(140, 166, 204), CyberPalette.TEXT_SECONDARY);
        assertEquals(RenderColor.rgb(87, 108, 145), CyberPalette.TEXT_DIM);
    }

    @Test
    public void glowsShareAccentHuesWithLowOpacity() {
        assertEquals(CyberPalette.CYAN.withAlpha(38), CyberPalette.PANEL_GLOW);
        assertEquals(CyberPalette.CYAN.withAlpha(38), CyberPalette.GLOW_CYAN);
        assertEquals(CyberPalette.MAGENTA.withAlpha(38), CyberPalette.GLOW_MAGENTA);
        assertEquals(CyberPalette.CYAN.getRed(), CyberPalette.PANEL_BORDER.getRed());
        assertEquals(CyberPalette.CYAN.getGreen(), CyberPalette.PANEL_BORDER.getGreen());
        assertEquals(CyberPalette.CYAN.getBlue(), CyberPalette.PANEL_BORDER.getBlue());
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

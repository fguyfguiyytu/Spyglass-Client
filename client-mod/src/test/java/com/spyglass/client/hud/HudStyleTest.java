package com.spyglass.client.hud;

import com.spyglass.client.clickgui.ColorMath;
import com.spyglass.client.render.HybridPalette;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HudStyleTest {
    @Test
    public void hybridLinearDefaultsMatchTheDesignPalette() {
        assertEquals(HybridPalette.BACKGROUND, RenderColor.rgb(16, 17, 20));
        assertEquals(HybridPalette.PANEL, RenderColor.rgb(27, 29, 33));
        assertEquals(HybridPalette.DIVIDER, RenderColor.rgb(53, 57, 64));
        assertEquals(RenderColor.rgb(161, 166, 174), HudStyle.DEFAULT_TEXT_SECONDARY);
        assertEquals(RenderColor.rgb(241, 242, 244), HudStyle.DEFAULT_TEXT_PRIMARY);
        assertEquals(RenderColor.rgb(140, 168, 200), HudStyle.DEFAULT_ACCENT);
        assertEquals(HudStyle.DEFAULT_ACCENT, HudStyle.ACCENT);
        assertEquals(HudStyle.DEFAULT_TEXT_PRIMARY, HudStyle.TEXT_PRIMARY);
        assertEquals(HudStyle.DEFAULT_DIVIDER, HudStyle.DIVIDER);
    }

    @Test
    public void accentIsRestrainedCoolGreyBlueWithLowSaturation() {
        float[] hsv = ColorMath.rgbToHsv(HudStyle.ACCENT);
        assertTrue("Hue should sit in cool blue range", hsv[0] >= 195.0F && hsv[0] <= 225.0F);
        assertTrue("Saturation should stay restrained", hsv[1] > 0.15F && hsv[1] < 0.45F);
        assertTrue("Value should be moderate, not neon", hsv[2] > 0.60F && hsv[2] < 0.90F);
        assertEquals(255, HudStyle.ACCENT.getAlpha());
    }

    @Test
    public void textHierarchyUsesNearNeutralGreys() {
        RenderColor primary = HudStyle.TEXT_PRIMARY;
        RenderColor secondary = HudStyle.TEXT_SECONDARY;
        RenderColor muted = HudStyle.TEXT_MUTED;
        assertTrue(primary.getRed() >= 235 && primary.getGreen() >= 235 && primary.getBlue() >= 235);
        assertTrue(secondary.getRed() > 145 && secondary.getGreen() > 145 && secondary.getBlue() > 145);
        assertTrue(luminance(muted) < luminance(secondary) && luminance(muted) > 0.30F);
        assertTrue(Math.abs(primary.getRed() - primary.getBlue()) <= 10);
        assertTrue(Math.abs(secondary.getRed() - secondary.getBlue()) <= 20);
        assertTrue(Math.abs(muted.getRed() - muted.getBlue()) <= 24);
    }

    @Test
    public void surfacesAreTranslucentDarkWithSmallCornersAndSharedTokens() {
        assertTrue(HudStyle.SURFACE.getAlpha() > 89 && HudStyle.SURFACE.getAlpha() <= 140);
        assertTrue(luminance(HudStyle.SURFACE) < 0.16F);
        assertTrue(HudStyle.SURFACE_ACTIVE.getAlpha() <= 190);
        assertEquals(HybridPalette.DIVIDER_SOFT, HudStyle.BORDER_SUBTLE);
        assertTrue("HUD corners should be small", HudStyle.CORNER_RADIUS >= 0.0F && HudStyle.CORNER_RADIUS <= 2.0F);
        assertTrue(HudStyle.PILL_HEIGHT >= 16.0F && HudStyle.PILL_HEIGHT <= 22.0F);
        assertTrue(HudStyle.FONT_VALUE <= 10.0F && HudStyle.FONT_LABEL < HudStyle.FONT_VALUE);
        assertEquals(1.0F, HudStyle.DEFAULT_LINE_WIDTH, 0.0F);
        assertEquals(6.0F, HudStyle.DEFAULT_SPACING, 0.0F);
    }

    @Test
    public void themeTokensCanCarryLineWidthSpacingAndResetCleanly() {
        HudStyle.applyTheme(RenderColor.rgb(230, 230, 230), RenderColor.rgb(150, 150, 150),
                RenderColor.rgb(140, 168, 200), RenderColor.rgb(20, 21, 24), 1.0F, 1.5F, 8.0F);
        assertEquals(1.5F, HudStyle.stroke(), 0.0F);
        assertEquals(8.0F, HudStyle.spacing(), 0.0F);
        assertEquals(1.0F, HudStyle.CORNER_RADIUS, 0.0F);
        HudStyle.resetThemeTokens();
        assertEquals(HudStyle.DEFAULT_LINE_WIDTH, HudStyle.stroke(), 0.0F);
        assertEquals(HudStyle.DEFAULT_SPACING, HudStyle.spacing(), 0.0F);
        assertEquals(HybridPalette.DIVIDER, HudStyle.DIVIDER);
    }

    private static float luminance(RenderColor color) {
        return (0.2126F * color.getRed() + 0.7152F * color.getGreen() + 0.0722F * color.getBlue()) / 255.0F;
    }
}
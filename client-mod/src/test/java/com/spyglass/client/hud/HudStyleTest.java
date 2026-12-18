package com.spyglass.client.hud;

import com.spyglass.client.clickgui.ColorMath;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HudStyleTest {
    @Test
    public void accentIsLowSaturationCyanRatherThanNeon() {
        float[] hsv = ColorMath.rgbToHsv(HudStyle.ACCENT);
        assertTrue("Hue should sit in cyan/teal range", hsv[0] >= 170.0F && hsv[0] <= 195.0F);
        assertTrue("Saturation should be restrained", hsv[1] > 0.35F && hsv[1] < 0.62F);
        assertTrue("Value should be moderate, not glowing neon", hsv[2] > 0.60F && hsv[2] < 0.85F);
        assertEquals(255, HudStyle.ACCENT.getAlpha());
    }

    @Test
    public void textHierarchyUsesWhiteAndLightGreys() {
        RenderColor primary = HudStyle.TEXT_PRIMARY;
        RenderColor secondary = HudStyle.TEXT_SECONDARY;
        RenderColor muted = HudStyle.TEXT_MUTED;
        assertTrue(primary.getRed() >= 240 && primary.getGreen() >= 240 && primary.getBlue() >= 240);
        assertTrue(secondary.getBlue() >= secondary.getRed() && luminance(secondary) > 0.65F);
        assertTrue(luminance(muted) < luminance(secondary) && luminance(muted) > 0.4F);
        // Near-neutral greys: channel spread stays subtle.
        assertTrue(Math.abs(primary.getRed() - primary.getBlue()) <= 10);
        assertTrue(Math.abs(secondary.getRed() - secondary.getBlue()) <= 24);
        assertTrue(Math.abs(muted.getRed() - muted.getBlue()) <= 28);
    }

    @Test
    public void surfacesAreTranslucentDarkAndCornersStaySmall() {
        assertTrue(HudStyle.SURFACE.getAlpha() > 0 && HudStyle.SURFACE.getAlpha() <= 160);
        assertTrue(luminance(HudStyle.SURFACE) < 0.12F);
        assertTrue(HudStyle.SURFACE_ACTIVE.getAlpha() <= 190);
        assertTrue(HudStyle.BORDER_SUBTLE.getAlpha() < 40);
        assertTrue(HudStyle.TRACK.getAlpha() < 60);
        assertTrue("HUD corners should be subtle", HudStyle.CORNER_RADIUS > 0.0F && HudStyle.CORNER_RADIUS <= 4.0F);
        assertTrue(HudStyle.PILL_HEIGHT >= 16.0F && HudStyle.PILL_HEIGHT <= 22.0F);
        assertTrue(HudStyle.FONT_VALUE <= 10.0F && HudStyle.FONT_LABEL < HudStyle.FONT_VALUE);
        assertEquals(6.0F, HudStyle.GAP, 0.0F);
    }

    private static float luminance(RenderColor color) {
        return (0.2126F * color.getRed() + 0.7152F * color.getGreen() + 0.0722F * color.getBlue()) / 255.0F;
    }
}

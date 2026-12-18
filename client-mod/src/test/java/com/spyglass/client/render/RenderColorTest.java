package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class RenderColorTest {
    @Test
    public void constructsRgbaAndExposesFloatChannels() {
        RenderColor color = RenderColor.rgba(0, 229, 255, 128);

        assertEquals(0, color.getRed());
        assertEquals(229, color.getGreen());
        assertEquals(255, color.getBlue());
        assertEquals(128, color.getAlpha());
        assertEquals(0.0F, color.getRedFloat(), 0.0F);
        assertEquals(229.0F / 255.0F, color.getGreenFloat(), 0.0F);
        assertEquals(1.0F, color.getBlueFloat(), 0.0F);
        assertEquals(128.0F / 255.0F, color.getAlphaFloat(), 0.0F);
        assertEquals(RenderColor.rgb(0, 229, 255), RenderColor.rgba(0, 229, 255, 255));
    }

    @Test
    public void packsAndUnpacksMinecraftArgb() {
        RenderColor color = RenderColor.fromArgb(0x80112233);

        assertEquals(17, color.getRed());
        assertEquals(34, color.getGreen());
        assertEquals(51, color.getBlue());
        assertEquals(128, color.getAlpha());
        assertEquals(0x80112233, color.toArgb());
        assertEquals(RenderColor.rgba(8, 16, 32, 232).toArgb(), 0xE8081020);
        assertEquals(RenderColor.rgb(230, 247, 255).toArgb(), 0xFFE6F7FF);
    }

    @Test
    public void rejectsOutOfRangeComponents() {
        assertThrows(IllegalArgumentException.class, () -> RenderColor.rgb(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> RenderColor.rgb(0, 256, 0));
        assertThrows(IllegalArgumentException.class, () -> RenderColor.rgba(0, 0, 255, -1));
        assertThrows(IllegalArgumentException.class, () -> RenderColor.rgba(0, 0, 255, 256));
    }

    @Test
    public void absoluteAlphaChangesPreserveRgbAndClampOnlyThroughValidation() {
        RenderColor cyan = CyberPalette.CYAN;

        RenderColor translucent = cyan.withAlpha(0.5F);
        assertEquals(128, translucent.getAlpha());
        assertEquals(cyan.getRed(), translucent.getRed());
        assertEquals(cyan.getGreen(), translucent.getGreen());
        assertEquals(cyan.getBlue(), translucent.getBlue());
        assertEquals(0, cyan.withAlpha(0.0F).getAlpha());
        assertEquals(255, cyan.withAlpha(1.0F).getAlpha());
        assertEquals(17, cyan.withAlpha(17).getAlpha());

        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(-0.01F));
        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(1.01F));
        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(-1));
        assertThrows(IllegalArgumentException.class, () -> cyan.withAlpha(256));
    }

    @Test
    public void multipliesOpacityWithoutChangingHue() {
        RenderColor color = RenderColor.rgba(255, 43, 214, 200);

        RenderColor half = color.multiplyAlpha(0.25F);
        assertEquals(50, half.getAlpha());
        assertEquals(color.getRed(), half.getRed());
        assertEquals(color.getGreen(), half.getGreen());
        assertEquals(color.getBlue(), half.getBlue());

        RenderColor invisible = color.multiplyAlpha(0.0F);
        assertEquals(0, invisible.getAlpha());
        assertEquals(255, invisible.getRed());
        assertThrows(IllegalArgumentException.class, () -> color.multiplyAlpha(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> color.multiplyAlpha(1.1F));
        assertThrows(IllegalArgumentException.class, () -> color.multiplyAlpha(Float.NaN));
    }

    @Test
    public void lerpsAllFourChannelsAndClampsProgress() {
        RenderColor black = RenderColor.rgb(0, 0, 0);
        RenderColor white = RenderColor.rgb(255, 255, 255);

        assertEquals(RenderColor.rgba(128, 128, 128, 255), black.lerp(white, 0.5F));
        assertEquals(black, black.lerp(white, -2.0F));
        assertEquals(white, black.lerp(white, 2.0F));
        assertEquals(RenderColor.rgba(128, 128, 128, 128),
                RenderColor.rgba(0, 0, 0, 0).lerp(RenderColor.rgba(255, 255, 255, 255), 0.5F));

        RenderColor cyan = CyberPalette.CYAN;
        RenderColor magenta = CyberPalette.MAGENTA;
        RenderColor midpoint = RenderColor.lerp(cyan, magenta, 0.5F);
        assertEquals(128, midpoint.getRed());
        assertEquals(136, midpoint.getGreen());
        assertEquals(235, midpoint.getBlue());
        assertEquals(255, midpoint.getAlpha());
        assertThrows(NullPointerException.class, () -> RenderColor.lerp(null, white, 0.5F));
        assertThrows(NullPointerException.class, () -> black.lerp(null, 0.5F));
        assertThrows(IllegalArgumentException.class, () -> black.lerp(white, Float.NaN));
    }

    @Test
    public void equalityHashAndHexRepresentationFollowRgbaIdentity() {
        RenderColor first = RenderColor.rgba(255, 43, 214, 128);
        RenderColor second = RenderColor.fromArgb(0x80FF2BD6);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertEquals("#FF2BD680", first.toString());
        assertNotEquals(first, first.withAlpha(129));
        assertNotEquals(first, null);
        assertEquals("#00000000", RenderColor.TRANSPARENT.toString());
        assertEquals("#FFFFFFFF", RenderColor.WHITE.toString());
        assertFalse(first.equals(CyberPalette.MAGENTA));
        assertTrue(CyberPalette.MAGENTA.getAlpha() == 255);
    }
}

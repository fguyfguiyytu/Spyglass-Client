package com.spyglass.client.clickgui;

import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class ColorMathTest {
    private static final float TOLERANCE = 0.002F;

    @Test
    public void convertsPrimarySecondaryAndGrayscaleRgbToHsv() {
        assertHsv(ColorMath.rgbToHsv(255, 0, 0), 0.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(255, 255, 0), 60.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(0, 255, 0), 120.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(0, 255, 255), 180.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(0, 0, 255), 240.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(255, 0, 255), 300.0F, 1.0F, 1.0F);
        assertHsv(ColorMath.rgbToHsv(128, 128, 128), 0.0F, 0.0F, 128.0F / 255.0F);
        assertHsv(ColorMath.rgbToHsv(0, 0, 0), 0.0F, 0.0F, 0.0F);
    }

    @Test
    public void convertsHsvBackToRgbAndPreservesAlpha() {
        assertEquals(RenderColor.rgb(255, 0, 0), ColorMath.hsvToColor(0.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(255, 255, 0), ColorMath.hsvToColor(60.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(0, 255, 0), ColorMath.hsvToColor(120.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(0, 255, 255), ColorMath.hsvToColor(180.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(0, 0, 255), ColorMath.hsvToColor(240.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(255, 0, 255), ColorMath.hsvToColor(300.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgba(255, 0, 0, 128), ColorMath.hsvToColor(360.0F, 1.0F, 1.0F, 128));
        assertEquals(RenderColor.rgb(255, 0, 255), ColorMath.hsvToColor(-60.0F, 1.0F, 1.0F, 255));
        assertEquals(RenderColor.rgb(0, 0, 0), ColorMath.hsvToColor(42.0F, 1.0F, 0.0F, 255));
        assertEquals(RenderColor.rgb(128, 128, 128), ColorMath.hsvToColor(42.0F, 0.0F, 128.0F / 255.0F, 255));
    }

    @Test
    public void roundTripsArbitraryThemeColorsWithinOneByte() {
        RenderColor[] samples = {
                RenderColor.rgb(0, 229, 255), RenderColor.rgb(139, 92, 246), RenderColor.rgb(255, 43, 214),
                RenderColor.rgb(57, 255, 136), RenderColor.rgb(123, 45, 210), RenderColor.rgb(255, 184, 51)
        };
        for (RenderColor sample : samples) {
            float[] hsv = ColorMath.rgbToHsv(sample);
            RenderColor restored = ColorMath.hsvToColor(hsv[0], hsv[1], hsv[2], sample.getAlpha());
            assertEquals(sample.toString(), restored.toString());
        }
    }

    @Test
    public void rejectsNonFiniteAndOutOfRangeInputs() {
        assertThrows(IllegalArgumentException.class, () -> ColorMath.hsvToColor(Float.NaN, 1.0F, 1.0F, 255));
        assertThrows(IllegalArgumentException.class, () -> ColorMath.hsvToColor(0.0F, Float.POSITIVE_INFINITY, 1.0F, 255));
        assertThrows(IllegalArgumentException.class, () -> ColorMath.hsvToColor(0.0F, 1.0F, Float.NaN, 255));
        assertThrows(IllegalArgumentException.class, () -> ColorMath.hsvToColor(0.0F, 1.0F, 1.0F, -1));
        assertThrows(IllegalArgumentException.class, () -> ColorMath.hsvToColor(0.0F, 1.0F, 1.0F, 256));
        assertThrows(NullPointerException.class, () -> ColorMath.rgbToHsv((RenderColor) null));
    }

    private static void assertHsv(float[] hsv, float hue, float saturation, float value) {
        assertEquals(hue, hsv[0], TOLERANCE);
        assertEquals(saturation, hsv[1], TOLERANCE);
        assertEquals(value, hsv[2], TOLERANCE);
    }
}

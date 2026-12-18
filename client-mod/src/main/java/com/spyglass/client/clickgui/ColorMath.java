package com.spyglass.client.clickgui;

import com.spyglass.client.render.RenderColor;

/**
 * Pure RGB/HSV conversions used by the ClickGUI colour setting control.
 */
public final class ColorMath {
    private ColorMath() {
    }

    /**
     * Converts packed unsigned-byte RGB to hue [0,360), saturation [0,1] and
     * value [0,1].
     */
    public static float[] rgbToHsv(int red, int green, int blue) {
        float r = red / 255.0F;
        float g = green / 255.0F;
        float b = blue / 255.0F;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float hue;
        if (delta <= 0.000001F) {
            hue = 0.0F;
        } else if (max == r) {
            hue = 60.0F * (((g - b) / delta) % 6.0F);
        } else if (max == g) {
            hue = 60.0F * (((b - r) / delta) + 2.0F);
        } else {
            hue = 60.0F * (((r - g) / delta) + 4.0F);
        }
        if (hue < 0.0F) {
            hue += 360.0F;
        }
        float saturation = max <= 0.000001F ? 0.0F : delta / max;
        return new float[]{hue, clamp01(saturation), clamp01(max)};
    }

    public static float[] rgbToHsv(RenderColor color) {
        if (color == null) {
            throw new NullPointerException("Colour must not be null");
        }
        return rgbToHsv(color.getRed(), color.getGreen(), color.getBlue());
    }

    /**
     * Converts HSV (hue in degrees, saturation/value in [0,1]) and an alpha
     * byte to an opaque-by-RGB {@link RenderColor}.
     */
    public static RenderColor hsvToColor(float hue, float saturation, float value, int alpha) {
        if (Float.isNaN(hue) || Float.isInfinite(hue)
                || Float.isNaN(saturation) || Float.isInfinite(saturation)
                || Float.isNaN(value) || Float.isInfinite(value)) {
            throw new IllegalArgumentException("HSV components must be finite");
        }
        if (alpha < 0 || alpha > 255) {
            throw new IllegalArgumentException("Alpha must be in [0, 255]");
        }
        float wrappedHue = ((hue % 360.0F) + 360.0F) % 360.0F;
        float s = clamp01(saturation);
        float v = clamp01(value);
        float chroma = v * s;
        float sector = wrappedHue / 60.0F;
        float x = chroma * (1.0F - Math.abs((sector % 2.0F) - 1.0F));
        float r;
        float g;
        float b;
        if (sector < 1.0F) {
            r = chroma;
            g = x;
            b = 0.0F;
        } else if (sector < 2.0F) {
            r = x;
            g = chroma;
            b = 0.0F;
        } else if (sector < 3.0F) {
            r = 0.0F;
            g = chroma;
            b = x;
        } else if (sector < 4.0F) {
            r = 0.0F;
            g = x;
            b = chroma;
        } else if (sector < 5.0F) {
            r = x;
            g = 0.0F;
            b = chroma;
        } else {
            r = chroma;
            g = 0.0F;
            b = x;
        }
        float m = v - chroma;
        return RenderColor.rgba(
                toByte(r + m),
                toByte(g + m),
                toByte(b + m),
                alpha
        );
    }

    private static int toByte(float component) {
        return Math.max(0, Math.min(255, Math.round(component * 255.0F)));
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }
}

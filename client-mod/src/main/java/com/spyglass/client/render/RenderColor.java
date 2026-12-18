package com.spyglass.client.render;

import java.util.Objects;

/**
 * Immutable RGBA colour used by the Spyglass render layer.
 *
 * <p>Components are stored as unsigned bytes (0-255). Alpha is straight
 * (non-premultiplied) opacity. {@link #toArgb()} produces the packed
 * {@code 0xAARRGGBB} integer expected by Minecraft's font renderer, while
 * {@link #lerp(RenderColor, float)} is used by gradients and UI animations.</p>
 */
public final class RenderColor {
    public static final RenderColor TRANSPARENT = rgba(0, 0, 0, 0);
    public static final RenderColor WHITE = rgb(255, 255, 255);
    public static final RenderColor BLACK = rgb(0, 0, 0);

    private final int red;
    private final int green;
    private final int blue;
    private final int alpha;

    private RenderColor(int red, int green, int blue, int alpha) {
        this.red = requireComponent(red, "red");
        this.green = requireComponent(green, "green");
        this.blue = requireComponent(blue, "blue");
        this.alpha = requireComponent(alpha, "alpha");
    }

    public static RenderColor rgb(int red, int green, int blue) {
        return rgba(red, green, blue, 255);
    }

    public static RenderColor rgba(int red, int green, int blue, int alpha) {
        return new RenderColor(red, green, blue, alpha);
    }

    /**
     * Decodes a packed {@code 0xAARRGGBB} value, matching Minecraft's colour format.
     */
    public static RenderColor fromArgb(int argb) {
        return rgba(
                (argb >>> 16) & 0xFF,
                (argb >>> 8) & 0xFF,
                argb & 0xFF,
                (argb >>> 24) & 0xFF
        );
    }

    public int getRed() {
        return red;
    }

    public int getGreen() {
        return green;
    }

    public int getBlue() {
        return blue;
    }

    public int getAlpha() {
        return alpha;
    }

    public float getRedFloat() {
        return red / 255.0F;
    }

    public float getGreenFloat() {
        return green / 255.0F;
    }

    public float getBlueFloat() {
        return blue / 255.0F;
    }

    public float getAlphaFloat() {
        return alpha / 255.0F;
    }

    /**
     * Returns a copy with an absolute opacity in the inclusive range 0.0 to 1.0.
     * RGB channels are left untouched, including on fully transparent colours.
     */
    public RenderColor withAlpha(float alpha) {
        if (Float.isNaN(alpha) || Float.isInfinite(alpha) || alpha < 0.0F || alpha > 1.0F) {
            throw new IllegalArgumentException("Alpha must be a finite value in [0, 1], got " + alpha);
        }
        return new RenderColor(red, green, blue, Math.round(alpha * 255.0F));
    }

    /**
     * Returns a copy with an absolute alpha byte in the inclusive range 0-255.
     */
    public RenderColor withAlpha(int alpha) {
        return new RenderColor(red, green, blue, requireComponent(alpha, "alpha"));
    }

    /**
     * Scales the current opacity by a factor in [0, 1]. A factor of zero makes
     * the colour fully transparent without altering its RGB channels.
     */
    public RenderColor multiplyAlpha(float factor) {
        if (Float.isNaN(factor) || Float.isInfinite(factor) || factor < 0.0F || factor > 1.0F) {
            throw new IllegalArgumentException("Alpha factor must be a finite value in [0, 1], got " + factor);
        }
        return new RenderColor(red, green, blue, Math.round(alpha * factor));
    }

    /**
     * Linearly interpolates each RGBA channel. {@code t} is clamped to [0, 1].
     */
    public RenderColor lerp(RenderColor other, float t) {
        Objects.requireNonNull(other, "Other colour must not be null");
        if (Float.isNaN(t)) {
            throw new IllegalArgumentException("Interpolation factor must not be NaN");
        }
        float amount = Math.max(0.0F, Math.min(1.0F, t));
        return rgba(
                interpolate(red, other.red, amount),
                interpolate(green, other.green, amount),
                interpolate(blue, other.blue, amount),
                interpolate(alpha, other.alpha, amount)
        );
    }

    public static RenderColor lerp(RenderColor start, RenderColor end, float t) {
        Objects.requireNonNull(start, "Start colour must not be null");
        return start.lerp(end, t);
    }

    /**
     * Packs this colour as {@code 0xAARRGGBB}.
     */
    public int toArgb() {
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RenderColor)) {
            return false;
        }
        RenderColor color = (RenderColor) other;
        return red == color.red && green == color.green && blue == color.blue && alpha == color.alpha;
    }

    @Override
    public int hashCode() {
        int result = red;
        result = 31 * result + green;
        result = 31 * result + blue;
        result = 31 * result + alpha;
        return result;
    }

    @Override
    public String toString() {
        return String.format("#%02X%02X%02X%02X", red, green, blue, alpha);
    }

    private static int interpolate(int start, int end, float amount) {
        return Math.round(start + (end - start) * amount);
    }

    private static int requireComponent(int value, String component) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException(
                    "Colour " + component + " must be in [0, 255], got " + value);
        }
        return value;
    }
}

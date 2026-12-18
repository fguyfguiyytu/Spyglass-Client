package com.spyglass.client.render;

/**
 * Hybrid Linear design tokens: technical linework, geometric structure,
 * editorial typography and a restrained monochrome palette with one cool
 * accent. Shared by HUD, ClickGUI, editor and notifications.
 */
public final class HybridPalette {
    public static final RenderColor BACKGROUND = RenderColor.rgb(16, 17, 20);
    public static final RenderColor PANEL = RenderColor.rgb(27, 29, 33);
    public static final RenderColor DIVIDER = RenderColor.rgb(53, 57, 64);
    public static final RenderColor TEXT_SECONDARY = RenderColor.rgb(161, 166, 174);
    public static final RenderColor TEXT_PRIMARY = RenderColor.rgb(241, 242, 244);
    public static final RenderColor ACCENT = RenderColor.rgb(140, 168, 200);

    /** Translucent HUD surfaces stay within the 35-55% background opacity range. */
    public static final RenderColor SURFACE = RenderColor.rgba(27, 29, 33, 125);
    public static final RenderColor SURFACE_STRONG = RenderColor.rgba(27, 29, 33, 176);
    public static final RenderColor SCRIM = RenderColor.rgba(16, 17, 20, 146);
    public static final RenderColor HOVER = RenderColor.rgba(241, 242, 244, 14);
    public static final RenderColor DIVIDER_SOFT = RenderColor.rgba(53, 57, 64, 170);

    public static final float CORNER_RADIUS = 1.5F;
    public static final float LINE_WIDTH = 1.0F;
    public static final float ACCENT_LINE_WIDTH = 2.0F;
    public static final float SPACING = 6.0F;

    private HybridPalette() {
    }

    public static RenderColor rgb(int red, int green, int blue) {
        return RenderColor.rgb(red, green, blue);
    }

    public static RenderColor rgba(RenderColor color, int alpha) {
        return RenderColor.rgba(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    public static RenderColor alpha(RenderColor color, int alpha) {
        return rgba(color, alpha);
    }
}

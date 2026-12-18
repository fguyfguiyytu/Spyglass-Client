package com.spyglass.client.render;

/**
 * Shared render-time palette. Defaults follow the Hybrid Linear monochrome
 * language (background #101114, panel #1B1D21, divider #353940, accent
 * #8CA8C8) while keeping legacy token names for backwards compatibility.
 */
public final class CyberPalette {
    public static final RenderColor DEFAULT_CANVAS = HybridPalette.BACKGROUND;
    public static final RenderColor DEFAULT_PANEL = RenderColor.rgba(27, 29, 33, 246);
    public static final RenderColor DEFAULT_PANEL_ELEVATED = HybridPalette.PANEL;
    public static final RenderColor DEFAULT_PANEL_BORDER = HybridPalette.DIVIDER;
    public static final RenderColor DEFAULT_PANEL_GLOW = HybridPalette.rgba(HybridPalette.ACCENT, 0);
    public static final RenderColor DEFAULT_CYAN = HybridPalette.ACCENT;
    public static final RenderColor DEFAULT_VIOLET = RenderColor.rgb(120, 133, 150);
    public static final RenderColor DEFAULT_TEXT_PRIMARY = HybridPalette.TEXT_PRIMARY;
    public static final RenderColor DEFAULT_TEXT_SECONDARY = HybridPalette.TEXT_SECONDARY;
    public static final RenderColor DEFAULT_TEXT_DIM = RenderColor.rgb(112, 117, 126);

    /** Render-time theme tokens; defaults follow Hybrid Linear. */
    public static RenderColor CANVAS = DEFAULT_CANVAS;
    public static RenderColor PANEL = DEFAULT_PANEL;
    public static RenderColor PANEL_ELEVATED = DEFAULT_PANEL_ELEVATED;
    public static RenderColor PANEL_BORDER = DEFAULT_PANEL_BORDER;
    public static RenderColor PANEL_GLOW = DEFAULT_PANEL_GLOW;
    public static RenderColor CYAN = DEFAULT_CYAN;
    public static final RenderColor ELECTRIC_BLUE = RenderColor.rgb(120, 145, 174);
    public static RenderColor VIOLET = DEFAULT_VIOLET;
    public static final RenderColor MAGENTA = RenderColor.rgb(108, 121, 138);
    public static final RenderColor SUCCESS = RenderColor.rgb(108, 168, 140);
    public static final RenderColor WARNING = HybridPalette.rgb(205, 168, 112);
    public static final RenderColor DANGER = RenderColor.rgb(200, 112, 118);
    public static RenderColor TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
    public static RenderColor TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
    public static RenderColor TEXT_DIM = DEFAULT_TEXT_DIM;
    public static RenderColor GLOW_CYAN = DEFAULT_PANEL_GLOW;
    public static final RenderColor GLOW_MAGENTA = RenderColor.rgba(108, 121, 138, 0);

    private CyberPalette() {
    }

    /** Restores the original cyber palette used by ClickGUI and panels. */
    public static void resetThemeTokens() {
        CANVAS = DEFAULT_CANVAS;
        PANEL = DEFAULT_PANEL;
        PANEL_ELEVATED = DEFAULT_PANEL_ELEVATED;
        PANEL_BORDER = DEFAULT_PANEL_BORDER;
        PANEL_GLOW = DEFAULT_PANEL_GLOW;
        CYAN = DEFAULT_CYAN;
        VIOLET = DEFAULT_VIOLET;
        TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
        TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
        TEXT_DIM = DEFAULT_TEXT_DIM;
        GLOW_CYAN = DEFAULT_PANEL_GLOW;
    }

    /** Applies a resolved global theme to ClickGUI/panel tokens. */
    public static void applyTheme(RenderColor primary, RenderColor secondary,
                                  RenderColor background, RenderColor text) {
        CYAN = RenderColor.rgb(primary.getRed(), primary.getGreen(), primary.getBlue());
        VIOLET = RenderColor.rgb(secondary.getRed(), secondary.getGreen(), secondary.getBlue());
        CANVAS = RenderColor.rgb(background.getRed(), background.getGreen(), background.getBlue());
        RenderColor panel = RenderColor.lerp(background, text, 0.025F);
        PANEL = RenderColor.rgba(panel.getRed(), panel.getGreen(), panel.getBlue(), 246);
        RenderColor elevated = RenderColor.lerp(background, text, 0.055F);
        PANEL_ELEVATED = RenderColor.rgb(elevated.getRed(), elevated.getGreen(), elevated.getBlue());
        RenderColor divider = RenderColor.lerp(background, text, 0.145F);
        PANEL_BORDER = RenderColor.rgb(divider.getRed(), divider.getGreen(), divider.getBlue());
        PANEL_GLOW = RenderColor.rgba(primary.getRed(), primary.getGreen(), primary.getBlue(), 0);
        GLOW_CYAN = PANEL_GLOW;
        TEXT_PRIMARY = RenderColor.rgb(text.getRed(), text.getGreen(), text.getBlue());
        RenderColor secondaryText = RenderColor.lerp(text, secondary, 0.55F);
        TEXT_SECONDARY = RenderColor.rgb(secondaryText.getRed(), secondaryText.getGreen(), secondaryText.getBlue());
        RenderColor dim = RenderColor.lerp(secondary, background, 0.4F);
        TEXT_DIM = RenderColor.rgb(dim.getRed(), dim.getGreen(), dim.getBlue());
    }
}

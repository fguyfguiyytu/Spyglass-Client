package com.spyglass.client.render;

/**
 * Single source of truth for Spyglass Client's cyber-tech colour language.
 *
 * <p>Deep navy surfaces keep overlays readable without hiding the game, while
 * cyan and magenta are reserved for focus, state and glow. Rendering code
 * should derive UI colours from these tokens instead of introducing separate
 * hard-coded palettes.</p>
 */
public final class CyberPalette {
    public static final RenderColor DEFAULT_CANVAS = RenderColor.rgb(4, 8, 18);
    public static final RenderColor DEFAULT_PANEL = RenderColor.rgba(8, 16, 32, 232);
    public static final RenderColor DEFAULT_PANEL_ELEVATED = RenderColor.rgb(13, 24, 47);
    public static final RenderColor DEFAULT_PANEL_BORDER = RenderColor.rgba(0, 229, 255, 148);
    public static final RenderColor DEFAULT_PANEL_GLOW = RenderColor.rgba(0, 229, 255, 38);
    public static final RenderColor DEFAULT_CYAN = RenderColor.rgb(0, 229, 255);
    public static final RenderColor DEFAULT_VIOLET = RenderColor.rgb(139, 92, 246);
    public static final RenderColor DEFAULT_TEXT_PRIMARY = RenderColor.rgb(230, 247, 255);
    public static final RenderColor DEFAULT_TEXT_SECONDARY = RenderColor.rgb(140, 166, 204);
    public static final RenderColor DEFAULT_TEXT_DIM = RenderColor.rgb(87, 108, 145);

    /** Render-time theme tokens; defaults match the original CyberPalette. */
    public static RenderColor CANVAS = DEFAULT_CANVAS;
    public static RenderColor PANEL = DEFAULT_PANEL;
    public static RenderColor PANEL_ELEVATED = DEFAULT_PANEL_ELEVATED;
    public static RenderColor PANEL_BORDER = DEFAULT_PANEL_BORDER;
    public static RenderColor PANEL_GLOW = DEFAULT_PANEL_GLOW;
    public static RenderColor CYAN = DEFAULT_CYAN;
    public static final RenderColor ELECTRIC_BLUE = RenderColor.rgb(47, 128, 255);
    public static RenderColor VIOLET = DEFAULT_VIOLET;
    public static final RenderColor MAGENTA = RenderColor.rgb(255, 43, 214);
    public static final RenderColor SUCCESS = RenderColor.rgb(57, 255, 136);
    public static final RenderColor WARNING = RenderColor.rgb(255, 184, 51);
    public static final RenderColor DANGER = RenderColor.rgb(255, 64, 105);
    public static RenderColor TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
    public static RenderColor TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
    public static RenderColor TEXT_DIM = DEFAULT_TEXT_DIM;
    public static RenderColor GLOW_CYAN = DEFAULT_PANEL_GLOW;
    public static final RenderColor GLOW_MAGENTA = RenderColor.rgba(255, 43, 214, 38);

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
        PANEL = RenderColor.rgba(panel.getRed(), panel.getGreen(), panel.getBlue(), 232);
        RenderColor elevated = RenderColor.lerp(background, text, 0.08F);
        PANEL_ELEVATED = RenderColor.rgb(elevated.getRed(), elevated.getGreen(), elevated.getBlue());
        PANEL_BORDER = RenderColor.rgba(primary.getRed(), primary.getGreen(), primary.getBlue(), 148);
        PANEL_GLOW = RenderColor.rgba(primary.getRed(), primary.getGreen(), primary.getBlue(), 38);
        GLOW_CYAN = PANEL_GLOW;
        TEXT_PRIMARY = RenderColor.rgb(text.getRed(), text.getGreen(), text.getBlue());
        RenderColor secondaryText = RenderColor.lerp(text, secondary, 0.55F);
        TEXT_SECONDARY = RenderColor.rgb(secondaryText.getRed(), secondaryText.getGreen(), secondaryText.getBlue());
        RenderColor dim = RenderColor.lerp(secondary, background, 0.4F);
        TEXT_DIM = RenderColor.rgb(dim.getRed(), dim.getGreen(), dim.getBlue());
    }
}

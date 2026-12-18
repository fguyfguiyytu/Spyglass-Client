package com.spyglass.client.hud;

import com.spyglass.client.render.HybridPalette;
import com.spyglass.client.render.RenderColor;

/**
 * Unified Hybrid Linear design tokens for Spyglass Client HUD widgets.
 *
 * <p>Technical linework establishes structure, typography carries hierarchy
 * and one restrained cool accent marks state. Defaults are monochrome dark
 * surfaces with small radii and shared line-width / spacing tokens.</p>
 */
public final class HudStyle {
    /** Immutable defaults used to restore the Hybrid Linear tokens. */
    public static final RenderColor DEFAULT_TEXT_PRIMARY = HybridPalette.TEXT_PRIMARY;
    public static final RenderColor DEFAULT_TEXT_SECONDARY = HybridPalette.TEXT_SECONDARY;
    public static final RenderColor DEFAULT_TEXT_MUTED = RenderColor.rgb(112, 117, 126);
    public static final RenderColor DEFAULT_ACCENT = HybridPalette.ACCENT;
    public static final RenderColor DEFAULT_SURFACE = HybridPalette.SURFACE;
    public static final RenderColor DEFAULT_SURFACE_ACTIVE = HybridPalette.SURFACE_STRONG;
    public static final RenderColor DEFAULT_EDITOR_SCRIM = HybridPalette.SCRIM;
    public static final RenderColor DEFAULT_STATUS_WARN = RenderColor.rgb(205, 168, 112);
    public static final RenderColor DEFAULT_STATUS_DANGER = RenderColor.rgb(200, 112, 118);

    /** Hybrid Linear primitive defaults. */
    public static final RenderColor DEFAULT_DIVIDER = HybridPalette.DIVIDER;
    public static final float DEFAULT_CORNER_RADIUS = HybridPalette.CORNER_RADIUS;
    public static final float DEFAULT_LINE_WIDTH = HybridPalette.LINE_WIDTH;
    public static final float DEFAULT_SPACING = HybridPalette.SPACING;

    /** Render-time tokens; ThemeManager may apply non-Minimal palette values. */
    public static RenderColor TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
    public static RenderColor TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
    public static RenderColor TEXT_MUTED = DEFAULT_TEXT_MUTED;
    public static RenderColor ACCENT = DEFAULT_ACCENT;

    /** Muted violet/rose alternatives kept for backwards-compatible presets. */
    public static final RenderColor ACCENT_VIOLET = RenderColor.rgb(148, 132, 196);
    public static final RenderColor ACCENT_ROSE = RenderColor.rgb(204, 128, 142);

    /** Subtle translucent surface, derived from the theme background at render time. */
    public static RenderColor SURFACE = DEFAULT_SURFACE;
    public static RenderColor SURFACE_ACTIVE = DEFAULT_SURFACE_ACTIVE;

    /** Hairline divider and border tokens. */
    public static RenderColor DIVIDER = DEFAULT_DIVIDER;
    public static final RenderColor BORDER_SUBTLE = HybridPalette.DIVIDER_SOFT;

    /** Thin progress bar track. */
    public static final RenderColor TRACK = HybridPalette.rgba(HybridPalette.DIVIDER, 190);

    /** Muted semantic status colours remain readable across themes. */
    public static final RenderColor STATUS_WARN = DEFAULT_STATUS_WARN;
    public static final RenderColor STATUS_DANGER = DEFAULT_STATUS_DANGER;

    /** Editor hover outline. */
    public static final RenderColor EDITOR_HOVER = RenderColor.rgba(241, 242, 244, 110);

    /** Editor subtle scrim behind the game world while arranging widgets. */
    public static RenderColor EDITOR_SCRIM = DEFAULT_EDITOR_SCRIM;

    /** Corner radius used by HUD widgets that request the shared default. */
    public static float CORNER_RADIUS = DEFAULT_CORNER_RADIUS;
    /** Shared stroke width for hairlines and frame outlines. */
    public static float LINE_WIDTH = DEFAULT_LINE_WIDTH;
    /** Shared spacing between HUD rows and labels. */
    public static float SPACING = DEFAULT_SPACING;

    /** Restores all mutable HUD tokens to Hybrid Linear defaults. */
    public static void resetThemeTokens() {
        TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
        TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
        TEXT_MUTED = DEFAULT_TEXT_MUTED;
        ACCENT = DEFAULT_ACCENT;
        SURFACE = DEFAULT_SURFACE;
        SURFACE_ACTIVE = DEFAULT_SURFACE_ACTIVE;
        EDITOR_SCRIM = DEFAULT_EDITOR_SCRIM;
        DIVIDER = DEFAULT_DIVIDER;
        CORNER_RADIUS = DEFAULT_CORNER_RADIUS;
        LINE_WIDTH = DEFAULT_LINE_WIDTH;
        SPACING = DEFAULT_SPACING;
    }

    /** Applies a resolved theme palette without touching any HUD component state. */
    public static void applyTheme(RenderColor text, RenderColor secondary, RenderColor accent,
                                  RenderColor background, float cornerRadius) {
        applyTheme(text, secondary, accent, background, cornerRadius, DEFAULT_LINE_WIDTH, DEFAULT_SPACING);
    }

    /**
     * Applies a resolved theme palette plus global line-width and spacing tokens.
     */
    public static void applyTheme(RenderColor text, RenderColor secondary, RenderColor accent,
                                  RenderColor background, float cornerRadius, float lineWidth, float spacing) {
        TEXT_PRIMARY = text;
        TEXT_SECONDARY = secondary;
        RenderColor muted = RenderColor.lerp(secondary, background, 0.34F);
        TEXT_MUTED = RenderColor.rgb(muted.getRed(), muted.getGreen(), muted.getBlue());
        ACCENT = accent;
        SURFACE = RenderColor.rgba(background.getRed(), background.getGreen(), background.getBlue(), 125);
        RenderColor raised = RenderColor.lerp(background, text, 0.055F);
        SURFACE_ACTIVE = RenderColor.rgba(raised.getRed(), raised.getGreen(), raised.getBlue(), 176);
        EDITOR_SCRIM = RenderColor.rgba(background.getRed(), background.getGreen(), background.getBlue(), 146);
        DIVIDER = RenderColor.lerp(background, text, 0.145F);
        CORNER_RADIUS = cornerRadius;
        LINE_WIDTH = lineWidth;
        SPACING = spacing;
    }

    /** Standard horizontal padding inside compact HUD pills/cards. */
    public static final float PADDING_X = 7.0F;

    /** Standard vertical padding inside HUD cards. */
    public static final float PADDING_Y = 4.5F;

    /** Standard spacing between label and value inside horizontal metrics. */
    public static final float GAP = 6.0F;

    /** Returns the active line width clamped to a usable legacy-GL range. */
    public static float stroke() {
        return Math.max(0.5F, Math.min(3.0F, LINE_WIDTH));
    }

    /** Returns the active row/label spacing. */
    public static float spacing() {
        return Math.max(3.0F, Math.min(12.0F, SPACING));
    }

    /** Standard height for single-line metric pills (FPS, CPS, Ping). */
    public static final float PILL_HEIGHT = 18.0F;

    /** Primary HUD value font size (Inter SemiBold). */
    public static final float FONT_VALUE = 9.5F;

    /** Secondary HUD label font size (Inter Regular). */
    public static final float FONT_LABEL = 8.5F;

    /** Micro font size for editor tags and compact metadata. */
    public static final float FONT_MICRO = 7.5F;

    private HudStyle() {
    }
}

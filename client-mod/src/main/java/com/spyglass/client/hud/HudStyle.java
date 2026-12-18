package com.spyglass.client.hud;

import com.spyglass.client.render.RenderColor;

/**
 * Unified Modern Minimalist design tokens for Spyglass Client HUD widgets.
 *
 * <p>Information first, decoration minimal: clean white/light-grey typography,
 * muted cyan accents, subtle translucent dark surfaces, small corner radii,
 * and consistent spacing across every component.</p>
 */
public final class HudStyle {
    /** Immutable defaults used to restore the Minimal theme tokens. */
    public static final RenderColor DEFAULT_TEXT_PRIMARY = RenderColor.rgb(245, 247, 250);
    public static final RenderColor DEFAULT_TEXT_SECONDARY = RenderColor.rgb(176, 184, 196);
    public static final RenderColor DEFAULT_TEXT_MUTED = RenderColor.rgb(122, 130, 143);
    public static final RenderColor DEFAULT_ACCENT = RenderColor.rgb(92, 184, 196);
    public static final RenderColor DEFAULT_SURFACE = RenderColor.rgba(12, 15, 20, 108);
    public static final RenderColor DEFAULT_SURFACE_ACTIVE = RenderColor.rgba(26, 32, 42, 164);
    public static final RenderColor DEFAULT_EDITOR_SCRIM = RenderColor.rgba(8, 10, 14, 72);
    public static final RenderColor DEFAULT_STATUS_WARN = RenderColor.rgb(224, 178, 92);
    public static final RenderColor DEFAULT_STATUS_DANGER = RenderColor.rgb(219, 98, 108);

    /** Render-time tokens; ThemeManager may apply non-Minimal palette values. */
    public static RenderColor TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
    public static RenderColor TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
    public static RenderColor TEXT_MUTED = DEFAULT_TEXT_MUTED;
    public static RenderColor ACCENT = DEFAULT_ACCENT;

    /** Muted violet/rose alternatives used by the HUD Theme module. */
    public static final RenderColor ACCENT_VIOLET = RenderColor.rgb(148, 132, 196);
    public static final RenderColor ACCENT_ROSE = RenderColor.rgb(204, 128, 142);

    /** Subtle translucent surface, derived from the theme background at render time. */
    public static RenderColor SURFACE = DEFAULT_SURFACE;
    public static RenderColor SURFACE_ACTIVE = DEFAULT_SURFACE_ACTIVE;

    /** Hairline subtle border for minimalist cards. */
    public static final RenderColor BORDER_SUBTLE = RenderColor.rgba(255, 255, 255, 22);

    /** Thin progress bar track. */
    public static final RenderColor TRACK = RenderColor.rgba(255, 255, 255, 34);

    /** Muted semantic status colours remain readable across themes. */
    public static final RenderColor STATUS_WARN = DEFAULT_STATUS_WARN;
    public static final RenderColor STATUS_DANGER = DEFAULT_STATUS_DANGER;

    /** Editor hover outline. */
    public static final RenderColor EDITOR_HOVER = RenderColor.rgba(255, 255, 255, 110);

    /** Editor subtle scrim behind the game world while arranging widgets. */
    public static RenderColor EDITOR_SCRIM = DEFAULT_EDITOR_SCRIM;

    /** Corner radius used by HUD widgets that request the shared default. */
    public static float CORNER_RADIUS = 3.0F;

    /** Restores all mutable HUD tokens to the Modern Minimalist defaults. */
    public static void resetThemeTokens() {
        TEXT_PRIMARY = DEFAULT_TEXT_PRIMARY;
        TEXT_SECONDARY = DEFAULT_TEXT_SECONDARY;
        TEXT_MUTED = DEFAULT_TEXT_MUTED;
        ACCENT = DEFAULT_ACCENT;
        SURFACE = DEFAULT_SURFACE;
        SURFACE_ACTIVE = DEFAULT_SURFACE_ACTIVE;
        EDITOR_SCRIM = DEFAULT_EDITOR_SCRIM;
        CORNER_RADIUS = 3.0F;
    }

    /** Applies a resolved theme palette without touching any HUD component state. */
    public static void applyTheme(RenderColor text, RenderColor secondary, RenderColor accent,
                                  RenderColor background, float cornerRadius) {
        TEXT_PRIMARY = text;
        TEXT_SECONDARY = secondary;
        TEXT_MUTED = RenderColor.lerp(secondary, background, 0.28F);
        ACCENT = accent;
        SURFACE = RenderColor.rgba(background.getRed(), background.getGreen(), background.getBlue(), 108);
        RenderColor raised = RenderColor.lerp(background, text, 0.08F);
        SURFACE_ACTIVE = RenderColor.rgba(raised.getRed(), raised.getGreen(), raised.getBlue(), 164);
        EDITOR_SCRIM = RenderColor.rgba(background.getRed(), background.getGreen(), background.getBlue(), 72);
        CORNER_RADIUS = cornerRadius;
    }

    /** Standard horizontal padding inside compact HUD pills/cards. */
    public static final float PADDING_X = 7.0F;

    /** Standard vertical padding inside HUD cards. */
    public static final float PADDING_Y = 4.5F;

    /** Standard spacing between label and value inside horizontal metrics. */
    public static final float GAP = 6.0F;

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

package com.spyglass.client.theme;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.notification.NotificationType;
import com.spyglass.client.render.CyberPalette;
import com.spyglass.client.render.RenderColor;

/**
 * Central render-time theme state. Applying a theme changes palette tokens
 * only; it never toggles modules or mutates HUD positions, scale, opacity,
 * component accent fields or persisted layout values.
 */
public final class ThemeManager {
    private static final ThemeManager INSTANCE = new ThemeManager();

    private volatile ThemeSettings settings = ThemeSettings.defaults();

    private ThemeManager() {
    }

    public static ThemeManager getInstance() {
        return INSTANCE;
    }

    public ThemeSettings getSettings() {
        return settings;
    }

    public synchronized void apply(ThemeSettings next) {
        if (next == null) {
            throw new NullPointerException("Theme settings must not be null");
        }
        settings = next;
        ThemePalette palette = next.resolvePalette();
        boolean styleHudFamily = next.isStyleHud() || next.isStyleEditors() || next.isStyleNotifications();
        if (styleHudFamily) {
            HudStyle.applyTheme(palette.getText(), palette.getSecondary(), palette.getPrimary(),
                    palette.getBackground(), next.getCornerRadius(), next.getLineWidth(), next.getSpacing());
        } else {
            HudStyle.resetThemeTokens();
        }
        if (next.isStyleClickGui()) {
            CyberPalette.applyTheme(palette.getPrimary(), palette.getSecondary(),
                    palette.getBackground(), palette.getText());
        } else {
            CyberPalette.resetThemeTokens();
        }
    }

    public synchronized void resetToDefaults() {
        settings = ThemeSettings.defaults();
        HudStyle.resetThemeTokens();
        CyberPalette.resetThemeTokens();
    }

    /** Minimal preserves component-level accents (including HUD Theme module choices). */
    public RenderColor resolveHudAccent(RenderColor original) {
        ThemeSettings current = settings;
        if (original == null) {
            return RenderColor.WHITE;
        }
        if (!current.isStyleHud() || current.getPreset() == ThemePreset.MINIMAL) {
            return original;
        }
        RenderColor primary = current.resolvePalette().getPrimary();
        return RenderColor.rgba(primary.getRed(), primary.getGreen(), primary.getBlue(), original.getAlpha());
    }

    public float hudOpacityFactor() {
        ThemeSettings current = settings;
        return current.isStyleHud() ? current.getOpacity() : 1.0F;
    }

    public float animationFactor() {
        return settings.getAnimationSpeed();
    }

    public float scaleAnimationDelta(float deltaSeconds) {
        return deltaSeconds * settings.getAnimationSpeed();
    }

    public RenderColor notificationTextPrimary() {
        ThemeSettings current = settings;
        return current.isStyleNotifications() ? current.resolvePalette().getText() : ThemePalette.MINIMAL.getText();
    }

    public RenderColor notificationTextSecondary() {
        ThemeSettings current = settings;
        return current.isStyleNotifications() ? current.resolvePalette().getSecondary() : ThemePalette.MINIMAL.getSecondary();
    }

    public RenderColor notificationSurface() {
        ThemeSettings current = settings;
        ThemePalette palette = current.isStyleNotifications() ? current.resolvePalette() : ThemePalette.MINIMAL;
        return palette.surface(214);
    }

    public RenderColor notificationBorder() {
        ThemeSettings current = settings;
        ThemePalette palette = current.isStyleNotifications() ? current.resolvePalette() : ThemePalette.MINIMAL;
        RenderColor border = palette.getText();
        return RenderColor.rgba(border.getRed(), border.getGreen(), border.getBlue(), 28);
    }

    public RenderColor notificationAccent(NotificationType type) {
        ThemeSettings current = settings;
        ThemePalette palette = current.isStyleNotifications() ? current.resolvePalette() : ThemePalette.MINIMAL;
        switch (type) {
            case SUCCESS:
                return palette.getPrimary();
            case WARNING:
                return HudStyle.DEFAULT_STATUS_WARN;
            case ERROR:
                return HudStyle.DEFAULT_STATUS_DANGER;
            case INFO:
            default:
                return palette.info();
        }
    }
}

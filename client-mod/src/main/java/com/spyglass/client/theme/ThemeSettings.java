package com.spyglass.client.theme;

import com.spyglass.client.render.RenderColor;

import java.util.Objects;

/** Validated appearance settings, independent from module states and HUD layout values. */
public final class ThemeSettings {
    public static final float MIN_OPACITY = 0.5F;
    public static final float MAX_OPACITY = 1.0F;
    public static final float MIN_RADIUS = 0.0F;
    public static final float MAX_RADIUS = 8.0F;
    public static final float MIN_LINE_WIDTH = 0.5F;
    public static final float MAX_LINE_WIDTH = 2.0F;
    public static final float MIN_SPACING = 4.0F;
    public static final float MAX_SPACING = 10.0F;
    public static final float MIN_ANIMATION_SPEED = 0.25F;
    public static final float MAX_ANIMATION_SPEED = 2.0F;

    private final ThemePreset preset;
    private final RenderColor customPrimary;
    private final RenderColor customSecondary;
    private final RenderColor customBackground;
    private final RenderColor customText;
    private final boolean styleClickGui;
    private final boolean styleHud;
    private final boolean styleNotifications;
    private final boolean styleEditors;
    private final float opacity;
    private final float cornerRadius;
    private final float lineWidth;
    private final float spacing;
    private final float animationSpeed;

    private ThemeSettings(Builder builder) {
        this.preset = Objects.requireNonNull(builder.preset, "Theme preset must not be null");
        this.customPrimary = opaque(builder.customPrimary, "customPrimary");
        this.customSecondary = opaque(builder.customSecondary, "customSecondary");
        this.customBackground = opaque(builder.customBackground, "customBackground");
        this.customText = opaque(builder.customText, "customText");
        this.styleClickGui = builder.styleClickGui;
        this.styleHud = builder.styleHud;
        this.styleNotifications = builder.styleNotifications;
        this.styleEditors = builder.styleEditors;
        this.opacity = requireRange(builder.opacity, MIN_OPACITY, MAX_OPACITY, "opacity");
        this.cornerRadius = requireRange(builder.cornerRadius, MIN_RADIUS, MAX_RADIUS, "cornerRadius");
        this.lineWidth = requireRange(builder.lineWidth, MIN_LINE_WIDTH, MAX_LINE_WIDTH, "lineWidth");
        this.spacing = requireRange(builder.spacing, MIN_SPACING, MAX_SPACING, "spacing");
        this.animationSpeed = requireRange(builder.animationSpeed, MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED, "animationSpeed");
    }

    public static ThemeSettings defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public ThemePalette resolvePalette() {
        switch (preset) {
            case VIOLET:
                return ThemePalette.VIOLET;
            case ROSE:
                return ThemePalette.ROSE;
            case CUSTOM:
                return new ThemePalette(customPrimary, customSecondary, customBackground, customText);
            case MINIMAL:
            default:
                return ThemePalette.MINIMAL;
        }
    }

    public ThemePreset getPreset() { return preset; }
    public RenderColor getCustomPrimary() { return customPrimary; }
    public RenderColor getCustomSecondary() { return customSecondary; }
    public RenderColor getCustomBackground() { return customBackground; }
    public RenderColor getCustomText() { return customText; }
    public boolean isStyleClickGui() { return styleClickGui; }
    public boolean isStyleHud() { return styleHud; }
    public boolean isStyleNotifications() { return styleNotifications; }
    public boolean isStyleEditors() { return styleEditors; }
    public float getOpacity() { return opacity; }
    public float getCornerRadius() { return cornerRadius; }
    public float getLineWidth() { return lineWidth; }
    public float getSpacing() { return spacing; }
    public float getAnimationSpeed() { return animationSpeed; }

    public static final class Builder {
        private ThemePreset preset = ThemePreset.MINIMAL;
        private RenderColor customPrimary = ThemePalette.MINIMAL.getPrimary();
        private RenderColor customSecondary = ThemePalette.MINIMAL.getSecondary();
        private RenderColor customBackground = ThemePalette.MINIMAL.getBackground();
        private RenderColor customText = ThemePalette.MINIMAL.getText();
        private boolean styleClickGui = true;
        private boolean styleHud = true;
        private boolean styleNotifications = true;
        private boolean styleEditors = true;
        private float opacity = 1.0F;
        private float cornerRadius = 1.5F;
        private float lineWidth = 1.0F;
        private float spacing = 6.0F;
        private float animationSpeed = 1.0F;

        public Builder preset(ThemePreset preset) { this.preset = preset; return this; }
        public Builder customPrimary(RenderColor value) { this.customPrimary = value; return this; }
        public Builder customSecondary(RenderColor value) { this.customSecondary = value; return this; }
        public Builder customBackground(RenderColor value) { this.customBackground = value; return this; }
        public Builder customText(RenderColor value) { this.customText = value; return this; }
        public Builder styleClickGui(boolean value) { this.styleClickGui = value; return this; }
        public Builder styleHud(boolean value) { this.styleHud = value; return this; }
        public Builder styleNotifications(boolean value) { this.styleNotifications = value; return this; }
        public Builder styleEditors(boolean value) { this.styleEditors = value; return this; }
        public Builder opacity(float value) { this.opacity = value; return this; }
        public Builder cornerRadius(float value) { this.cornerRadius = value; return this; }
        public Builder lineWidth(float value) { this.lineWidth = value; return this; }
        public Builder spacing(float value) { this.spacing = value; return this; }
        public Builder animationSpeed(float value) { this.animationSpeed = value; return this; }

        public ThemeSettings build() {
            return new ThemeSettings(this);
        }
    }

    private static RenderColor opaque(RenderColor color, String name) {
        Objects.requireNonNull(color, name + " must not be null");
        return RenderColor.rgb(color.getRed(), color.getGreen(), color.getBlue());
    }

    private static float requireRange(float value, float min, float max, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be finite and in [" + min + ", " + max + "]");
        }
        return value;
    }
}

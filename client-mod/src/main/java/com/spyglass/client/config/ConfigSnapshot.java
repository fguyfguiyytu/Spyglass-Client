package com.spyglass.client.config;

import com.spyglass.client.render.RenderColor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Immutable, plain-data snapshot of all persisted Spyglass Client state.
 *
 * <p>A snapshot never references live {@code Module}, {@code Setting} or HUD
 * objects, so it can safely be serialized on the configuration I/O thread and
 * applied later on the Minecraft client thread.</p>
 */
public final class ConfigSnapshot {
    public static final int CURRENT_FORMAT_VERSION = 1;

    private final Map<String, ModuleValues> modules;
    private final Map<String, HudValues> huds;

    public ConfigSnapshot(Map<String, ModuleValues> modules, Map<String, HudValues> huds) {
        this.modules = Collections.unmodifiableMap(new LinkedHashMap<String, ModuleValues>(
                modules == null ? Collections.<String, ModuleValues>emptyMap() : modules));
        this.huds = Collections.unmodifiableMap(new LinkedHashMap<String, HudValues>(
                huds == null ? Collections.<String, HudValues>emptyMap() : huds));
    }

    public Map<String, ModuleValues> getModules() {
        return modules;
    }

    public Map<String, HudValues> getHuds() {
        return huds;
    }

    /**
     * Immutable module values. Nullable fields mean "absent from config -> use default".
     */
    public static final class ModuleValues {
        private final Boolean enabled;
        private final Integer keyCode;
        private final Map<String, Object> settings;

        private ModuleValues(Builder builder) {
            this.enabled = builder.enabled;
            this.keyCode = builder.keyCode;
            this.settings = Collections.unmodifiableMap(new LinkedHashMap<String, Object>(builder.settings));
        }

        public static Builder builder() {
            return new Builder();
        }

        public Boolean getEnabled() {
            return enabled;
        }

        public Integer getKeyCode() {
            return keyCode;
        }

        /**
         * Setting name -> Boolean / Double / String / RenderColor value.
         */
        public Map<String, Object> getSettings() {
            return settings;
        }

        public static final class Builder {
            private Boolean enabled;
            private Integer keyCode;
            private final Map<String, Object> settings = new LinkedHashMap<String, Object>();

            public Builder enabled(Boolean enabled) {
                this.enabled = enabled;
                return this;
            }

            public Builder keyCode(Integer keyCode) {
                this.keyCode = keyCode;
                return this;
            }

            public Builder setting(String name, Object value) {
                if (name != null && value != null) {
                    settings.put(name, value);
                }
                return this;
            }

            public Builder settings(Map<String, Object> values) {
                if (values != null) {
                    for (Map.Entry<String, Object> entry : values.entrySet()) {
                        setting(entry.getKey(), entry.getValue());
                    }
                }
                return this;
            }

            public ModuleValues build() {
                return new ModuleValues(this);
            }
        }
    }

    /**
     * Immutable HUD component values. Nullable fields mean "absent or invalid -> use default".
     */
    public static final class HudValues {
        private final Boolean enabled;
        private final Float positionX;
        private final Float positionY;
        private final Float scale;
        private final Float opacity;
        private final Boolean background;
        private final RenderColor color;
        private final String crosshairStyle;
        private final Float crosshairGap;
        private final Float crosshairLength;
        private final Float crosshairThickness;
        private final Float crosshairDotSize;
        private final Boolean crosshairOutline;
        private final Boolean locked;
        private final Integer layer;
        private final Boolean targetShowName;
        private final Boolean targetShowHealth;
        private final Boolean targetShowDistance;
        private final Boolean targetShowArmor;
        private final Boolean targetShowPlayerHead;
        private final Boolean targetHealthAnimation;

        private HudValues(Builder builder) {
            this.enabled = builder.enabled;
            this.positionX = builder.positionX;
            this.positionY = builder.positionY;
            this.scale = builder.scale;
            this.opacity = builder.opacity;
            this.background = builder.background;
            this.color = builder.color;
            this.crosshairStyle = builder.crosshairStyle;
            this.crosshairGap = builder.crosshairGap;
            this.crosshairLength = builder.crosshairLength;
            this.crosshairThickness = builder.crosshairThickness;
            this.crosshairDotSize = builder.crosshairDotSize;
            this.crosshairOutline = builder.crosshairOutline;
            this.locked = builder.locked;
            this.layer = builder.layer;
            this.targetShowName = builder.targetShowName;
            this.targetShowHealth = builder.targetShowHealth;
            this.targetShowDistance = builder.targetShowDistance;
            this.targetShowArmor = builder.targetShowArmor;
            this.targetShowPlayerHead = builder.targetShowPlayerHead;
            this.targetHealthAnimation = builder.targetHealthAnimation;
        }

        public static Builder builder() {
            return new Builder();
        }

        public Boolean getEnabled() {
            return enabled;
        }

        public Float getPositionX() {
            return positionX;
        }

        public Float getPositionY() {
            return positionY;
        }

        public Float getScale() {
            return scale;
        }

        public Float getOpacity() {
            return opacity;
        }

        public Boolean getBackground() {
            return background;
        }

        public RenderColor getColor() {
            return color;
        }

        public String getCrosshairStyle() {
            return crosshairStyle;
        }

        public Float getCrosshairGap() {
            return crosshairGap;
        }

        public Float getCrosshairLength() {
            return crosshairLength;
        }

        public Float getCrosshairThickness() {
            return crosshairThickness;
        }

        public Float getCrosshairDotSize() {
            return crosshairDotSize;
        }

        public Boolean getCrosshairOutline() {
            return crosshairOutline;
        }

        public Boolean getLocked() { return locked; }
        public Integer getLayer() { return layer; }
        public Boolean getTargetShowName() { return targetShowName; }
        public Boolean getTargetShowHealth() { return targetShowHealth; }
        public Boolean getTargetShowDistance() { return targetShowDistance; }
        public Boolean getTargetShowArmor() { return targetShowArmor; }
        public Boolean getTargetShowPlayerHead() { return targetShowPlayerHead; }
        public Boolean getTargetHealthAnimation() { return targetHealthAnimation; }

        public static final class Builder {
            private Boolean enabled;
            private Float positionX;
            private Float positionY;
            private Float scale;
            private Float opacity;
            private Boolean background;
            private RenderColor color;
            private String crosshairStyle;
            private Float crosshairGap;
            private Float crosshairLength;
            private Float crosshairThickness;
            private Float crosshairDotSize;
            private Boolean crosshairOutline;
            private Boolean locked;
            private Integer layer;
            private Boolean targetShowName;
            private Boolean targetShowHealth;
            private Boolean targetShowDistance;
            private Boolean targetShowArmor;
            private Boolean targetShowPlayerHead;
            private Boolean targetHealthAnimation;

            public Builder enabled(Boolean enabled) {
                this.enabled = enabled;
                return this;
            }

            public Builder positionX(Float positionX) {
                this.positionX = positionX;
                return this;
            }

            public Builder positionY(Float positionY) {
                this.positionY = positionY;
                return this;
            }

            public Builder scale(Float scale) {
                this.scale = scale;
                return this;
            }

            public Builder opacity(Float opacity) {
                this.opacity = opacity;
                return this;
            }

            public Builder background(Boolean background) {
                this.background = background;
                return this;
            }

            public Builder color(RenderColor color) {
                this.color = color;
                return this;
            }

            public Builder crosshairStyle(String crosshairStyle) {
                this.crosshairStyle = crosshairStyle;
                return this;
            }

            public Builder crosshairGap(Float crosshairGap) {
                this.crosshairGap = crosshairGap;
                return this;
            }

            public Builder crosshairLength(Float crosshairLength) {
                this.crosshairLength = crosshairLength;
                return this;
            }

            public Builder crosshairThickness(Float crosshairThickness) {
                this.crosshairThickness = crosshairThickness;
                return this;
            }

            public Builder crosshairDotSize(Float crosshairDotSize) {
                this.crosshairDotSize = crosshairDotSize;
                return this;
            }

            public Builder crosshairOutline(Boolean crosshairOutline) {
                this.crosshairOutline = crosshairOutline;
                return this;
            }

            public Builder locked(Boolean locked) {
                this.locked = locked;
                return this;
            }

            public Builder layer(Integer layer) {
                this.layer = layer;
                return this;
            }

            public Builder targetShowName(Boolean value) {
                this.targetShowName = value;
                return this;
            }

            public Builder targetShowHealth(Boolean value) {
                this.targetShowHealth = value;
                return this;
            }

            public Builder targetShowDistance(Boolean value) {
                this.targetShowDistance = value;
                return this;
            }

            public Builder targetShowArmor(Boolean value) {
                this.targetShowArmor = value;
                return this;
            }

            public Builder targetShowPlayerHead(Boolean value) {
                this.targetShowPlayerHead = value;
                return this;
            }

            public Builder targetHealthAnimation(Boolean value) {
                this.targetHealthAnimation = value;
                return this;
            }

            public HudValues build() {
                return new HudValues(this);
            }
        }
    }
}

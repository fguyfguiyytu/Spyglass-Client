package com.spyglass.client.hud;

import com.spyglass.client.clickgui.SmoothValue;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;

import java.util.Objects;

/**
 * Base type for every HUD widget.
 *
 * <p>Layout metadata is expressed in unscaled GUI pixels relative to the
 * component's own top-left corner. {@link HUDManager} applies the configured
 * scale and translates the result to a resolution-independent screen position.
 * Normalised positions use the free-space model: 0 is the left/top edge and 1
 * is the right/bottom edge, so a component never hangs off-screen while it fits
 * within the scaled screen.</p>
 *
 * <p>Concrete HUDs live in their own classes under
 * {@code com.spyglass.client.hud.components}. All visible colours should be
 * derived through {@link #fade(RenderColor)} and accent-based highlights
 * through {@link #getAccentColor()} so the shared opacity setting is honoured.</p>
 */
public abstract class HUDComponent {
    private static final float MAX_SCALE = 16.0F;

    private final String id;
    private final String displayName;
    private final String description;
    private final float defaultPositionX;
    private final float defaultPositionY;
    private final boolean defaultBackgroundEnabled;

    private final SmoothValue visibilityFade = new SmoothValue(1.0F, 14.0F);
    private final SmoothValue renderPosX = new SmoothValue(0.0F, 18.0F);
    private final SmoothValue renderPosY = new SmoothValue(0.0F, 18.0F);
    private boolean positionInitialised;

    private volatile boolean enabled = true;
    private volatile float positionX;
    private volatile float positionY;
    private volatile float scale = 1.0F;
    private volatile float opacity = 1.0F;
    private volatile boolean backgroundEnabled = true;
    private volatile RenderColor color = HudStyle.ACCENT;
    private volatile boolean locked;
    private volatile int layer;

    protected HUDComponent(String id, String displayName, String description,
                           float defaultPositionX, float defaultPositionY) {
        this(id, displayName, description, defaultPositionX, defaultPositionY, true);
    }

    protected HUDComponent(String id, String displayName, String description,
                           float defaultPositionX, float defaultPositionY,
                           boolean defaultBackgroundEnabled) {
        this.id = requireText(id, "HUD component id");
        this.displayName = requireText(displayName, "HUD component name");
        this.description = Objects.requireNonNull(description, "HUD component description must not be null").trim();
        validateNormalised(defaultPositionX, "defaultPositionX");
        validateNormalised(defaultPositionY, "defaultPositionY");
        this.defaultPositionX = defaultPositionX;
        this.defaultPositionY = defaultPositionY;
        this.defaultBackgroundEnabled = defaultBackgroundEnabled;
        this.positionX = defaultPositionX;
        this.positionY = defaultPositionY;
        this.backgroundEnabled = defaultBackgroundEnabled;
    }

    public final String getId() {
        return id;
    }

    public final String getDisplayName() {
        return displayName;
    }

    public final String getDescription() {
        return description;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    public final void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        try {
            if (enabled) {
                onEnable();
            } else {
                onDisable();
            }
        } catch (RuntimeException error) {
            this.enabled = !enabled;
            throw error;
        } catch (Error error) {
            this.enabled = !enabled;
            throw error;
        }
        visibilityFade.setTarget(enabled ? 1.0F : 0.0F);
    }

    public final void enable() {
        setEnabled(true);
    }

    public final void disable() {
        setEnabled(false);
    }

    public final void toggle() {
        setEnabled(!enabled);
    }

    /**
     * Normalised horizontal position in [0, 1] across the available free space.
     */
    public final float getPositionX() {
        return positionX;
    }

    /**
     * Normalised vertical position in [0, 1] across the available free space.
     */
    public final float getPositionY() {
        return positionY;
    }

    public final float getDefaultPositionX() {
        return defaultPositionX;
    }

    public final float getDefaultPositionY() {
        return defaultPositionY;
    }

    public final void setPosition(float normalisedX, float normalisedY) {
        validateNormalised(normalisedX, "normalisedX");
        validateNormalised(normalisedY, "normalisedY");
        this.positionX = normalisedX;
        this.positionY = normalisedY;
    }

    public final void resetPosition() {
        this.positionX = defaultPositionX;
        this.positionY = defaultPositionY;
    }

    /**
     * Restores position, scale, opacity, background toggle and default accent colour.
     */
    public void resetLayout() {
        this.positionX = defaultPositionX;
        this.positionY = defaultPositionY;
        this.scale = 1.0F;
        this.opacity = 1.0F;
        this.backgroundEnabled = defaultBackgroundEnabled;
        this.color = HudStyle.ACCENT;
        this.locked = false;
        this.positionInitialised = false;
    }

    /**
     * Restores only this component's visual and layout properties. The layer
     * and lock flags are editor metadata restored by {@link #resetEditorState()}
     * and by the manager's global reset.
     */
    public void resetComponentDefaults() {
        this.layer = 0;
        this.locked = false;
        resetLayout();
    }

    public final boolean isLocked() {
        return locked;
    }

    /**
     * Locks free dragging in HUD Edit Mode without hiding or disabling the widget.
     */
    public final void setLocked(boolean locked) {
        this.locked = locked;
    }

    public final int getLayer() {
        return layer;
    }

    public final void setLayer(int layer) {
        this.layer = layer;
    }

    public final float getScale() {
        return scale;
    }

    public final void setScale(float scale) {
        if (Float.isNaN(scale) || Float.isInfinite(scale) || scale <= 0.0F || scale > MAX_SCALE) {
            throw new IllegalArgumentException("Scale must be finite and in (0, " + MAX_SCALE + "]");
        }
        this.scale = scale;
    }

    public final RenderColor getColor() {
        return color;
    }

    public final void setColor(RenderColor color) {
        this.color = Objects.requireNonNull(color, "HUD accent colour must not be null");
    }

    public final float getOpacity() {
        return opacity;
    }

    public final void setOpacity(float opacity) {
        if (Float.isNaN(opacity) || Float.isInfinite(opacity) || opacity < 0.0F || opacity > 1.0F) {
            throw new IllegalArgumentException("Opacity must be finite and in [0, 1]");
        }
        this.opacity = opacity;
    }

    public final boolean isBackgroundEnabled() {
        return backgroundEnabled;
    }

    public final void setBackgroundEnabled(boolean backgroundEnabled) {
        this.backgroundEnabled = backgroundEnabled;
    }

    public final void toggleBackground() {
        this.backgroundEnabled = !this.backgroundEnabled;
    }

    public final boolean isDefaultBackgroundEnabled() {
        return defaultBackgroundEnabled;
    }

    /**
     * Whether this component allows free dragging in HUD Edit Mode.
     * Components anchored to the screen centre (such as a crosshair) may
     * override this to return {@code false}.
     */
    public boolean isDraggable() {
        return true;
    }

    /**
     * Accent colour multiplied by the component opacity and fade factor.
     */
    public final RenderColor getAccentColor() {
        RenderColor themed = com.spyglass.client.theme.ThemeManager.getInstance().resolveHudAccent(color);
        return themed.multiplyAlpha(effectiveOpacity());
    }

    /**
     * Applies this component's effective opacity to any palette colour.
     */
    protected final RenderColor fade(RenderColor source) {
        return Objects.requireNonNull(source, "Colour must not be null").multiplyAlpha(effectiveOpacity());
    }

    /**
     * Effective opacity in [0, 1] combining configured opacity with the brief
     * enable/disable fade transition.
     */
    final float effectiveOpacity() {
        float themeOpacity = com.spyglass.client.theme.ThemeManager.getInstance().hudOpacityFactor();
        return Math.max(0.0F, Math.min(1.0F, opacity * visibilityFade.get() * themeOpacity));
    }

    final float updateVisibility(float deltaSeconds, boolean editMode) {
        if (editMode) {
            visibilityFade.snap(enabled ? 1.0F : 0.42F);
            return visibilityFade.get();
        }
        visibilityFade.setTarget(enabled ? 1.0F : 0.0F);
        return visibilityFade.update(com.spyglass.client.theme.ThemeManager.getInstance().scaleAnimationDelta(deltaSeconds));
    }

    final float resolveSmoothedX(float targetX, float deltaSeconds, boolean snap) {
        if (!positionInitialised || snap || Math.abs(targetX - renderPosX.get()) > 240.0F) {
            renderPosX.snap(targetX);
            return targetX;
        }
        renderPosX.setTarget(targetX);
        return renderPosX.update(deltaSeconds);
    }

    final float resolveSmoothedY(float targetY, float deltaSeconds, boolean snap) {
        if (!positionInitialised || snap || Math.abs(targetY - renderPosY.get()) > 240.0F) {
            renderPosY.snap(targetY);
            positionInitialised = true;
            return targetY;
        }
        renderPosY.setTarget(targetY);
        return renderPosY.update(deltaSeconds);
    }

    /**
     * Updates normalised position from a scaled pixel top-left coordinate.
     */
    public final void setPositionFromPixels(float pixelX, float pixelY,
                                            int screenWidth, int screenHeight,
                                            float renderedWidth, float renderedHeight) {
        float freeW = Math.max(0.0F, screenWidth - renderedWidth);
        float freeH = Math.max(0.0F, screenHeight - renderedHeight);
        float normX = freeW <= 0.0001F ? 0.0F : clamp01(pixelX / freeW);
        float normY = freeH <= 0.0001F ? 0.0F : clamp01(pixelY / freeH);
        setPosition(normX, normY);
        renderPosX.snap(normX * freeW);
        renderPosY.snap(normY * freeH);
        positionInitialised = true;
    }

    /**
     * Effective render scale after fitting the component inside the current
     * scaled screen. The configured scale is retained and used verbatim when it
     * fits; it is reduced only when necessary to avoid clipping.
     */
    public final float getEffectiveScale(int screenWidth, int screenHeight, int baseWidth, int baseHeight) {
        float effective = scale;
        if (baseWidth <= 0 || baseHeight <= 0) {
            return effective;
        }
        if (screenWidth <= 0 || screenHeight <= 0) {
            return 0.0F;
        }
        if (baseWidth * effective > screenWidth) {
            effective = screenWidth / (float) baseWidth;
        }
        if (baseHeight * effective > screenHeight) {
            effective = Math.min(effective, screenHeight / (float) baseHeight);
        }
        return effective;
    }

    /**
     * Resolves the normalised x position to a scaled GUI pixel origin.
     */
    public final float resolvePixelX(int screenWidth, float renderedWidth) {
        return positionX * Math.max(0.0F, screenWidth - renderedWidth);
    }

    /**
     * Resolves the normalised y position to a scaled GUI pixel origin.
     */
    public final float resolvePixelY(int screenHeight, float renderedHeight) {
        return positionY * Math.max(0.0F, screenHeight - renderedHeight);
    }

    /**
     * Unscaled width in GUI pixels for the current client data.
     */
    public abstract int getWidth(HUDContext context);

    /**
     * Unscaled height in GUI pixels for the current client data.
     */
    public abstract int getHeight(HUDContext context);

    /**
     * Draws in local unscaled GUI coordinates. The manager has already applied
     * translation and scaling for this component.
     */
    protected abstract void render(HUDContext context);

    /**
     * Draws a clean, minimalist translucent card behind the widget when
     * {@link #isBackgroundEnabled()} is true. No heavy glow, no thick neon border.
     */
    protected final void drawSurface(float width, float height, float radius) {
        if (!backgroundEnabled) {
            drawSurfaceRule(width, height);
            return;
        }
        RenderManager renderer = RenderManager.getInstance();
        float corner = Math.max(0.0F, Math.min(radius, HudStyle.CORNER_RADIUS));
        renderer.drawRoundedRect(0.0F, 0.0F, width, height, corner, fade(HudStyle.SURFACE), 3);
        renderer.drawOutline(0.0F, 0.0F, width, height, fade(HudStyle.BORDER_SUBTLE), HudStyle.stroke());
        renderer.drawLine(0.0F, 0.0F, Math.min(width, 14.0F), 0.0F, fade(HudStyle.ACCENT), HudStyle.stroke());
    }

    /**
     * When backgrounds are disabled, Hybrid Linear still keeps a single thin
     * top rule so structural linework remains visible without a card.
     */
    private void drawSurfaceRule(float width, float height) {
        RenderManager renderer = RenderManager.getInstance();
        renderer.drawLine(0.0F, 0.0F, width, 0.0F, fade(HudStyle.DIVIDER), HudStyle.stroke());
        renderer.drawLine(0.0F, 0.0F, Math.min(width, 12.0F), 0.0F, fade(HudStyle.ACCENT), HudStyle.stroke());
    }

    protected final void drawSurface(float width, float height) {
        drawSurface(width, height, HudStyle.CORNER_RADIUS);
    }

    /**
     * Draws sans-serif text using the bundled modern font with subtle shadow
     * when the background is disabled (ensuring crisp contrast over bright terrain).
     */
    protected final float drawText(UiFont font, String text, float x, float y, float size, RenderColor tint) {
        if (!backgroundEnabled) {
            return font.drawWithSubtleShadow(text, x, y, size, tint);
        }
        return font.draw(text, x, y, size, tint);
    }

    protected void onEnable() {
    }

    protected void onDisable() {
    }

    private static void validateNormalised(float value, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value) || value < 0.0F || value > 1.0F) {
            throw new IllegalArgumentException(name + " must be finite and in [0, 1]");
        }
    }

    private static float clamp01(float value) {
        return Math.max(0.0F, Math.min(1.0F, value));
    }

    private static String requireText(String text, String label) {
        Objects.requireNonNull(text, label + " must not be null");
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return trimmed;
    }
}

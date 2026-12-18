package com.spyglass.client.hud;

import net.minecraft.client.gui.FontRenderer;

import java.util.Objects;

/**
 * Read-only per-frame metrics passed to HUD components.
 */
public final class HUDContext {
    private final int screenWidth;
    private final int screenHeight;
    private final int guiScaleFactor;
    private final FontRenderer fontRenderer;
    private final ClickTracker clickTracker;
    private final boolean editMode;
    private final float deltaSeconds;

    public HUDContext(int screenWidth, int screenHeight, int guiScaleFactor,
                      FontRenderer fontRenderer, ClickTracker clickTracker) {
        this(screenWidth, screenHeight, guiScaleFactor, fontRenderer, clickTracker, false, 1.0F / 60.0F);
    }

    public HUDContext(int screenWidth, int screenHeight, int guiScaleFactor,
                      FontRenderer fontRenderer, ClickTracker clickTracker,
                      boolean editMode, float deltaSeconds) {
        if (screenWidth <= 0 || screenHeight <= 0) {
            throw new IllegalArgumentException("Scaled screen dimensions must be positive");
        }
        if (guiScaleFactor <= 0) {
            throw new IllegalArgumentException("GUI scale factor must be positive");
        }
        if (Float.isNaN(deltaSeconds) || Float.isInfinite(deltaSeconds) || deltaSeconds < 0.0F) {
            throw new IllegalArgumentException("Frame delta must be finite and non-negative");
        }
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.guiScaleFactor = guiScaleFactor;
        // Modern HUD widgets use the bundled UiFont metrics and do not require
        // Minecraft's bitmap FontRenderer. The reference is retained for custom
        // third-party widgets and may be null in headless layout checks.
        this.fontRenderer = fontRenderer;
        this.clickTracker = Objects.requireNonNull(clickTracker, "Click tracker must not be null");
        this.editMode = editMode;
        this.deltaSeconds = deltaSeconds;
    }

    public int getScreenWidth() {
        return screenWidth;
    }

    public int getScreenHeight() {
        return screenHeight;
    }

    public int getGuiScaleFactor() {
        return guiScaleFactor;
    }

    public FontRenderer getFontRenderer() {
        return fontRenderer;
    }

    public ClickTracker getClickTracker() {
        return clickTracker;
    }

    /**
     * Whether the HUD is currently being previewed inside the HUD editor.
     * Components whose content may be empty during normal play (such as Armor
     * or Potion HUD) should render a compact preview while in edit mode.
     */
    public boolean isEditMode() {
        return editMode;
    }

    /**
     * Elapsed seconds since the previous HUD frame, clamped for smooth transitions.
     */
    public float getDeltaSeconds() {
        return deltaSeconds;
    }
}

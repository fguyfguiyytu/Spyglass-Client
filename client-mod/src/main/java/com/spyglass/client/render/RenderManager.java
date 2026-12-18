package com.spyglass.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;

/**
 * High-level render facade for Spyglass Client.
 *
 * <p>The manager is stateless between calls and delegates all OpenGL work to
 * {@link RenderUtils}, which protects and restores Minecraft 1.8.9's render
 * state. Defaults come from {@link CyberPalette}. No HUD or screens are
 * registered here: gameplay modules and future interfaces decide when to draw.</p>
 *
 * <p>All drawing methods must be called on the client render thread during a
 * rendering callback with an active OpenGL context. Animation objects and
 * palette interpolation are pure Java and may be used anywhere.</p>
 */
public final class RenderManager {
    public static final RenderManager INSTANCE = new RenderManager();
    public static final float DEFAULT_PANEL_RADIUS = HybridPalette.CORNER_RADIUS;

    private RenderManager() {
    }

    public static RenderManager getInstance() {
        return INSTANCE;
    }

    /**
     * Draws a solid rectangle in the current scaled GUI/model-view coordinate system.
     */
    public void drawRect(float x, float y, float width, float height, RenderColor color) {
        RenderUtils.fillRect(x, y, width, height, color);
    }

    /**
     * Draws a straight line with the given thickness and restores GL state.
     */
    public void drawLine(float x1, float y1, float x2, float y2, RenderColor color, float thickness) {
        RenderUtils.drawLine(x1, y1, x2, y2, color, thickness);
    }

    /**
     * Draws a sharp rectangular outline using the shared Linear style.
     */
    public void drawOutline(float x, float y, float width, float height, RenderColor color) {
        RenderUtils.drawOutline(x, y, width, height, color);
    }

    public void drawOutline(float x, float y, float width, float height, RenderColor color, float thickness) {
        RenderUtils.drawOutline(x, y, width, height, color, thickness);
    }

    /**
     * Draws four L-shaped corner brackets used for selection and edit bounds.
     */
    public void drawCornerFrame(float x, float y, float width, float height, float size, RenderColor color) {
        RenderUtils.drawCornerFrame(x, y, width, height, size, color);
    }

    public void drawCornerFrame(float x, float y, float width, float height, float size, RenderColor color, float thickness) {
        RenderUtils.drawCornerFrame(x, y, width, height, size, color, thickness);
    }

    /**
     * Draws a horizontal one-pixel divider.
     */
    public void drawDivider(float x, float y, float length, RenderColor color) {
        RenderUtils.drawDivider(x, y, length, color);
    }

    /**
     * Draws the compact section label used throughout the Linear interface.
     */
    public int drawSectionLabel(String text, float x, float y, RenderColor color) {
        return drawText(text, x, y, color);
    }

    /**
     * Draws a vertical gradient from {@code top} to {@code bottom}.
     */
    public void drawGradient(float x, float y, float width, float height,
                             RenderColor top, RenderColor bottom) {
        RenderUtils.drawVerticalGradient(x, y, width, height, top, bottom);
    }

    /**
     * Draws a horizontal gradient from {@code left} to {@code right}.
     */
    public void drawHorizontalGradient(float x, float y, float width, float height,
                                       RenderColor left, RenderColor right) {
        RenderUtils.drawHorizontalGradient(x, y, width, height, left, right);
    }

    /**
     * Draws a solid rounded rectangle. The radius is clamped to half of the
     * shorter side.
     */
    public void drawRoundedRect(float x, float y, float width, float height,
                                float radius, RenderColor color) {
        RenderUtils.fillRoundedRect(x, y, width, height, radius, color);
    }

    /**
     * Draws a rounded rectangle with explicit arc resolution (1-64 segments per corner).
     */
    public void drawRoundedRect(float x, float y, float width, float height,
                                float radius, RenderColor color, int segmentsPerCorner) {
        RenderUtils.fillRoundedRect(x, y, width, height, radius, color, segmentsPerCorner);
    }

    /**
     * Draws a rounded outline with the default arc resolution.
     */
    public void drawRoundedOutline(float x, float y, float width, float height,
                                   float radius, float thickness, RenderColor color) {
        RenderUtils.drawRoundedOutline(x, y, width, height, radius, thickness, color);
    }

    /**
     * Draws a rounded outline with an explicit 1-64 arc segments per corner.
     */
    public void drawRoundedOutline(float x, float y, float width, float height,
                                   float radius, float thickness, RenderColor color,
                                   int segmentsPerCorner) {
        RenderUtils.drawRoundedOutline(x, y, width, height, radius, thickness, color, segmentsPerCorner);
    }

    /**
     * Draws the default cyber-glass panel: a translucent navy fill, a thin cyan
     * border and a soft cyan outer glow. The glow extends two GUI pixels beyond
     * the supplied bounds. Default corner radius is {@value #DEFAULT_PANEL_RADIUS}.
     */
    public void drawPanel(float x, float y, float width, float height) {
        drawPanel(x, y, width, height, DEFAULT_PANEL_RADIUS);
    }

    public void drawPanel(float x, float y, float width, float height, float radius) {
        drawPanel(x, y, width, height, radius,
                CyberPalette.PANEL, CyberPalette.PANEL_BORDER, CyberPalette.PANEL_GLOW);
    }

    /**
     * Draws a cyber panel with custom colours, for example a magenta focus state:
     * {@code drawPanel(x, y, w, h, 10F, CyberPalette.PANEL,
     * CyberPalette.MAGENTA.withAlpha(0.8F), CyberPalette.GLOW_MAGENTA)}.
     *
     * @param radius corner radius in GUI pixels
     * @param fill   panel fill; may be fully transparent to leave only the border/halo
     * @param border outline colour; fully transparent border draws only the fill
     * @param glow   outer halo colour; fully transparent glow disables the halo
     */
    public void drawPanel(float x, float y, float width, float height, float radius,
                          RenderColor fill, RenderColor border, RenderColor glow) {
        RenderUtils.drawStyledPanel(x, y, width, height, radius, fill, border, glow);
    }

    /**
     * Draws text using Minecraft's 1.8.9 font renderer, without a drop shadow.
     *
     * @return the ending x coordinate reported by the font renderer
     */
    public int drawText(String text, float x, float y, RenderColor color) {
        return RenderUtils.drawString(text, x, y, color);
    }

    /**
     * Draws text with optional Minecraft drop shadow.
     */
    public int drawText(String text, float x, float y, RenderColor color, boolean shadow) {
        return RenderUtils.drawString(text, x, y, color, shadow);
    }

    public int drawTextWithShadow(String text, float x, float y, RenderColor color) {
        return RenderUtils.drawStringWithShadow(text, x, y, color);
    }

    /**
     * Draws text horizontally centred around {@code centerX}.
     */
    public int drawCenteredText(String text, float centerX, float y, RenderColor color) {
        return RenderUtils.drawCenteredString(text, centerX, y, color);
    }

    public int drawCenteredText(String text, float centerX, float y, RenderColor color, boolean shadow) {
        return RenderUtils.drawCenteredString(text, centerX, y, color, shadow);
    }

    public int getTextWidth(String text) {
        return RenderUtils.getStringWidth(text);
    }

    public int getTextHeight() {
        return RenderUtils.getFontHeight();
    }

    /**
     * Scaled GUI width from Minecraft 1.8.9's {@link ScaledResolution}.
     */
    public int getScreenWidth() {
        return getScaledResolution().getScaledWidth();
    }

    /**
     * Scaled GUI height from Minecraft 1.8.9's {@link ScaledResolution}.
     */
    public int getScreenHeight() {
        return getScaledResolution().getScaledHeight();
    }

    /**
     * GUI scale factor from Minecraft 1.8.9's {@link ScaledResolution}.
     */
    public int getGuiScaleFactor() {
        return getScaledResolution().getScaleFactor();
    }

    /**
     * Creates a new animation clock using the default smooth ease-out curve.
     * The animation does not run until {@link Animation#start()} is called.
     */
    public Animation createAnimation(float durationSeconds) {
        return new Animation(durationSeconds);
    }

    /**
     * Creates a new animation clock with an explicit easing curve.
     */
    public Animation createAnimation(float durationSeconds, Easing easing) {
        return new Animation(durationSeconds, easing);
    }

    /**
     * Interpolates two palette/state colours, typically using
     * {@link Animation#getProgress()} from a transition.
     */
    public RenderColor lerpColor(RenderColor from, RenderColor to, float progress) {
        return RenderColor.lerp(from, to, progress);
    }

    private static ScaledResolution getScaledResolution() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            throw new IllegalStateException("Minecraft is not available yet");
        }
        return new ScaledResolution(minecraft);
    }
}

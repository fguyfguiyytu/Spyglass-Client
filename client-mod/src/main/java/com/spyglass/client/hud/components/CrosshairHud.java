package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;

/**
 * Minimalist fully vector-procedural crosshair. Supports Cross, Dot, and
 * Cross+Dot styles with configurable gap, arm length, thickness and dot size,
 * plus component colour, opacity, scale and visibility.
 */
public final class CrosshairHud extends HUDComponent {
    public static final String ID = "crosshair";
    public static final float MAX_GAP = 12.0F;
    public static final float MAX_LENGTH = 16.0F;
    public static final float MAX_THICKNESS = 4.0F;
    public static final float MAX_DOT = 6.0F;

    private volatile CrosshairStyle style = CrosshairStyle.CROSS_DOT;
    private volatile float gap = 3.0F;
    private volatile float length = 4.0F;
    private volatile float thickness = 1.25F;
    private volatile float dotSize = 2.0F;
    private volatile boolean outline = true;

    public CrosshairHud() {
        super(ID, "Crosshair", "Customizable minimalist procedural crosshair.", 0.5F, 0.5F, false);
        setColor(HudStyle.TEXT_PRIMARY);
    }

    @Override
    public boolean isDraggable() {
        return false;
    }

    public CrosshairStyle getStyle() {
        return style;
    }

    public void setStyle(CrosshairStyle style) {
        this.style = java.util.Objects.requireNonNull(style, "Crosshair style must not be null");
    }

    public float getGap() {
        return gap;
    }

    public void setGap(float gap) {
        this.gap = validateRange(gap, 0.0F, MAX_GAP, "gap");
    }

    public float getLength() {
        return length;
    }

    public void setLength(float length) {
        this.length = validateRange(length, 1.0F, MAX_LENGTH, "length");
    }

    public float getThickness() {
        return thickness;
    }

    public void setThickness(float thickness) {
        this.thickness = validateRange(thickness, 0.5F, MAX_THICKNESS, "thickness");
    }

    public float getDotSize() {
        return dotSize;
    }

    public void setDotSize(float dotSize) {
        this.dotSize = validateRange(dotSize, 1.0F, MAX_DOT, "dot size");
    }

    public boolean hasOutline() {
        return outline;
    }

    public void setOutline(boolean outline) {
        this.outline = outline;
    }

    @Override
    public void resetLayout() {
        super.resetLayout();
        setColor(HudStyle.TEXT_PRIMARY);
        style = CrosshairStyle.CROSS_DOT;
        gap = 3.0F;
        length = 4.0F;
        thickness = 1.25F;
        dotSize = 2.0F;
        outline = true;
    }

    private float extent() {
        float armExtent = style == CrosshairStyle.DOT ? 0.0F : gap + length;
        float dotExtent = style == CrosshairStyle.CROSS ? 0.0F : dotSize * 0.5F;
        return Math.max(1.0F, Math.max(armExtent, dotExtent) + 1.0F);
    }

    @Override
    public int getWidth(HUDContext context) {
        return (int) Math.ceil(extent() * 2.0F);
    }

    @Override
    public int getHeight(HUDContext context) {
        return getWidth(context);
    }

    @Override
    protected void render(HUDContext context) {
        float width = getWidth(context);
        float height = getHeight(context);
        float cx = width * 0.5F;
        float cy = height * 0.5F;
        RenderColor main = fade(getColor());
        RenderManager renderer = RenderManager.getInstance();
        if (outline) {
            RenderColor halo = fade(RenderColor.rgba(0, 0, 0, 86));
            // A single subtle dark backing pass keeps the crisp light crosshair readable on bright scenes.
            drawArms(renderer, cx + 0.5F, cy + 0.5F, thickness + 1.1F, halo);
            if (style != CrosshairStyle.CROSS) {
                float outlineDot = dotSize + 1.0F;
                renderer.drawRoundedRect(cx - outlineDot * 0.5F + 0.5F, cy - outlineDot * 0.5F + 0.5F,
                        outlineDot, outlineDot, Math.min(outlineDot * 0.5F, 1.5F), halo, 6);
            }
        }
        drawLayer(renderer, cx, cy, main);
    }

    private void drawLayer(RenderManager renderer, float cx, float cy, RenderColor color) {
        if (style != CrosshairStyle.DOT) {
            drawArms(renderer, cx, cy, thickness, color);
        }
        if (style != CrosshairStyle.CROSS) {
            float radius = Math.min(dotSize * 0.5F, 1.5F);
            renderer.drawRoundedRect(cx - dotSize * 0.5F, cy - dotSize * 0.5F, dotSize, dotSize, radius, color, 6);
        }
    }

    private void drawArms(RenderManager renderer, float cx, float cy, float stroke, RenderColor color) {
        float radius = stroke * 0.5F;
        float half = stroke * 0.5F;
        // Left and right arms.
        renderer.drawRoundedRect(cx - gap - length, cy - half, length, stroke, radius, color, 6);
        renderer.drawRoundedRect(cx + gap, cy - half, length, stroke, radius, color, 6);
        // Top and bottom arms.
        renderer.drawRoundedRect(cx - half, cy - gap - length, stroke, length, radius, color, 6);
        renderer.drawRoundedRect(cx - half, cy + gap, stroke, length, radius, color, 6);
    }

    private static float validateRange(float value, float min, float max, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value) || value < min || value > max) {
            throw new IllegalArgumentException(name + " must be finite and in [" + min + ", " + max + "]");
        }
        return value;
    }

    public enum CrosshairStyle {
        CROSS,
        DOT,
        CROSS_DOT
    }
}

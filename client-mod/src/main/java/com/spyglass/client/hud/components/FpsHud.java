package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.HybridPalette;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;

/**
 * Top-left information anchor: editorial SPYGLASS wordmark overline above the
 * live frame-rate readout, separated by a single hairline rule.
 */
public final class FpsHud extends HUDComponent {
    public static final String ID = "fps";
    public static final float HEIGHT = 28.0F;
    private static final float MIN_WIDTH = 72.0F;
    private static final float BRAND_SIZE = 7.2F;
    private static final float VALUE_SIZE = 9.6F;
    private static final float LABEL_SIZE = 8.2F;

    public FpsHud() {
        super(ID, "FPS", "Client frame rate reported by Minecraft with client wordmark.", 0.015F, 0.018F);
    }

    @Override
    public int getWidth(HUDContext context) {
        String value = formatFps(currentFps());
        float content = HudStyle.PADDING_X * 2.0F
                + UiFont.BODY_STRONG.width("SPYGLASS", BRAND_SIZE)
                + HudStyle.GAP
                + UiFont.BODY_STRONG.width(value, VALUE_SIZE)
                + HudStyle.GAP
                + UiFont.BODY.width("FPS", LABEL_SIZE);
        return Math.max((int) MIN_WIDTH, (int) Math.ceil(content));
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        String value = formatFps(currentFps());
        float width = getWidth(context);
        drawSurface(width, HEIGHT, HudStyle.CORNER_RADIUS);
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = getAccentColor();
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fade(HudStyle.TEXT_SECONDARY);
        RenderColor divider = fade(HudStyle.DIVIDER);

        drawText(UiFont.BODY_STRONG, "SPYGLASS", HudStyle.PADDING_X, 3.2F, BRAND_SIZE, accent);
        renderer.drawLine(HudStyle.PADDING_X, 11.5F, width - HudStyle.PADDING_X, 11.5F, divider, HudStyle.stroke());
        float valueY = 14.6F;
        float labelY = 15.4F;
        float x = HudStyle.PADDING_X;
        x += drawText(UiFont.BODY_STRONG, value, x, valueY, VALUE_SIZE, primary);
        drawText(UiFont.BODY, "FPS", x + 4.0F, labelY, LABEL_SIZE, secondary);
    }

    private static int currentFps() {
        return Math.max(0, Minecraft.getDebugFPS());
    }

    static String formatFps(int fps) {
        return Integer.toString(Math.max(0, fps));
    }
}

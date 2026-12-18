package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;

/**
 * Minimalist frame-rate readout using Minecraft's debug FPS counter.
 */
public final class FpsHud extends HUDComponent {
    public static final String ID = "fps";
    private static final float MIN_WIDTH = 56.0F;

    public FpsHud() {
        super(ID, "FPS", "Client frame rate reported by Minecraft.", 0.015F, 0.018F);
    }

    @Override
    public int getWidth(HUDContext context) {
        String value = formatFps(currentFps());
        float content = HudStyle.PADDING_X * 2.0F
                + UiFont.BODY_STRONG.width(value, HudStyle.FONT_VALUE)
                + HudStyle.GAP
                + UiFont.BODY.width("FPS", HudStyle.FONT_LABEL);
        return Math.max((int) MIN_WIDTH, (int) Math.ceil(content));
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HudStyle.PILL_HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        String value = formatFps(currentFps());
        float width = getWidth(context);
        float height = HudStyle.PILL_HEIGHT;
        drawSurface(width, height);

        float valueY = (height - UiFont.BODY_STRONG.getLineHeight(HudStyle.FONT_VALUE)) * 0.5F;
        float labelY = (height - UiFont.BODY.getLineHeight(HudStyle.FONT_LABEL)) * 0.5F + 0.3F;
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor label = fade(HudStyle.TEXT_SECONDARY);

        float x = HudStyle.PADDING_X;
        x += drawText(UiFont.BODY_STRONG, value, x, valueY, HudStyle.FONT_VALUE, primary);
        drawText(UiFont.BODY, "FPS", x + HudStyle.GAP, labelY, HudStyle.FONT_LABEL, label);
    }

    private static int currentFps() {
        return Math.max(0, Minecraft.getDebugFPS());
    }

    static String formatFps(int fps) {
        return Integer.toString(Math.max(0, fps));
    }
}

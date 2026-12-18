package com.spyglass.client.hud.components;

import com.spyglass.client.hud.ClickTracker;
import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;

/**
 * Minimalist left/right clicks-per-second readout over a trailing 1-second window.
 */
public final class CpsHud extends HUDComponent {
    public static final String ID = "cps";
    private static final float MIN_WIDTH = 74.0F;
    private static final float SEP_GAP = 4.0F;

    public CpsHud() {
        super(ID, "CPS", "Left and right mouse clicks per second.", 0.985F, 0.47F);
    }

    @Override
    public int getWidth(HUDContext context) {
        ClickTracker clicks = context.getClickTracker();
        String left = Integer.toString(Math.max(0, clicks.getLeftCps()));
        String right = Integer.toString(Math.max(0, clicks.getRightCps()));
        float content = HudStyle.PADDING_X * 2.0F
                + UiFont.BODY.width("CPS", HudStyle.FONT_LABEL)
                + HudStyle.GAP
                + UiFont.BODY_STRONG.width(left, HudStyle.FONT_VALUE)
                + SEP_GAP * 2.0F + 4.0F
                + UiFont.BODY_STRONG.width(right, HudStyle.FONT_VALUE);
        return Math.max((int) MIN_WIDTH, (int) Math.ceil(content));
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HudStyle.PILL_HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        ClickTracker clicks = context.getClickTracker();
        String left = Integer.toString(Math.max(0, clicks.getLeftCps()));
        String right = Integer.toString(Math.max(0, clicks.getRightCps()));
        float width = getWidth(context);
        float height = HudStyle.PILL_HEIGHT;
        drawSurface(width, height);
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fade(HudStyle.TEXT_SECONDARY);
        RenderColor accent = getAccentColor();
        RenderManager renderer = RenderManager.getInstance();
        float valueY = (height - UiFont.BODY_STRONG.getLineHeight(HudStyle.FONT_VALUE)) * 0.5F;
        float labelY = (height - UiFont.BODY.getLineHeight(HudStyle.FONT_LABEL)) * 0.5F + 0.3F;
        float x = HudStyle.PADDING_X;
        x += drawText(UiFont.BODY, "CPS", x, labelY, HudStyle.FONT_LABEL, secondary) + HudStyle.GAP;
        x += drawText(UiFont.BODY_STRONG, left, x, valueY, HudStyle.FONT_VALUE, primary) + SEP_GAP;
        renderer.drawLine(x, 4.0F, x, height - 4.0F, fade(HudStyle.DIVIDER), HudStyle.stroke());
        x += SEP_GAP + 4.0F;
        drawText(UiFont.BODY_STRONG, right, x, valueY, HudStyle.FONT_VALUE, accent);
    }
}

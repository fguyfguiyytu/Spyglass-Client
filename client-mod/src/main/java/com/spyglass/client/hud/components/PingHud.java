package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.client.network.NetworkPlayerInfo;

/**
 * Quiet network latency readout sourced from the local player's tab-list
 * entry. Shows {@code --} when unavailable (e.g. singleplayer).
 */
public final class PingHud extends HUDComponent {
    public static final String ID = "ping";
    private static final float MIN_WIDTH = 64.0F;

    public PingHud() {
        super(ID, "Ping", "Round-trip latency reported for the local player.", 0.37F, 0.055F);
    }

    @Override
    public int getWidth(HUDContext context) {
        String text = formatPing(currentPing());
        float content = HudStyle.PADDING_X * 2.0F
                + UiFont.BODY_STRONG.width(text, HudStyle.FONT_VALUE)
                + HudStyle.GAP
                + UiFont.BODY.width("PING", HudStyle.FONT_LABEL);
        return Math.max((int) MIN_WIDTH, (int) Math.ceil(content));
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HudStyle.PILL_HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        String text = formatPing(currentPing());
        float width = getWidth(context);
        float height = HudStyle.PILL_HEIGHT;
        drawSurface(width, height);
        float valueY = (height - UiFont.BODY_STRONG.getLineHeight(HudStyle.FONT_VALUE)) * 0.5F;
        float labelY = (height - UiFont.BODY.getLineHeight(HudStyle.FONT_LABEL)) * 0.5F + 0.3F;
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor label = fade(HudStyle.TEXT_SECONDARY);
        float x = HudStyle.PADDING_X;
        x += drawText(UiFont.BODY_STRONG, text, x, valueY, HudStyle.FONT_VALUE, primary);
        drawText(UiFont.BODY, "PING", x + HudStyle.GAP, labelY, HudStyle.FONT_LABEL, label);
        RenderManager.getInstance().drawLine(width - HudStyle.PADDING_X - 8.0F, 4.0F,
                width - HudStyle.PADDING_X - 8.0F, height - 4.0F, fade(HudStyle.DIVIDER), HudStyle.stroke());
    }

    private static int currentPing() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null) {
            return -1;
        }
        NetHandlerPlayClient handler = minecraft.getNetHandler();
        if (handler == null) {
            return -1;
        }
        NetworkPlayerInfo info = handler.getPlayerInfo(minecraft.thePlayer.getUniqueID());
        if (info == null) {
            return -1;
        }
        return Math.max(0, info.getResponseTime());
    }

    static String formatPing(int ping) {
        return ping < 0 ? "--" : ping + " ms";
    }
}

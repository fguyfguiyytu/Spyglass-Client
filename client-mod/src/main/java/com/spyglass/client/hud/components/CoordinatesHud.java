package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;

/**
 * Compact minimalist XYZ position + eight-point facing readout.
 * Sourced entirely from the local client player entity.
 */
public final class CoordinatesHud extends HUDComponent {
    public static final String ID = "coordinates";
    private static final float MIN_WIDTH = 118.0F;
    private static final float LABEL_GAP = 7.0F;
    private static final float COLUMN_GAP = 5.0F;
    private static final float PIPE_GAP = 4.5F;
    private static final float VALUE_SIZE = 9.3F;
    private static final float LABEL_SIZE = 7.8F;
    private static final float DIRECTION_SIZE = 8.2F;
    private static final String[] DIRECTIONS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private final String[] parts = {"0", "0", "0", "S"};
    private float[] columns = new float[3];
    private float directionWidth;
    private float columnWidth;

    public CoordinatesHud() {
        super(ID, "Coordinates", "Player XYZ coordinates and horizontal facing direction.", 0.015F, 0.125F);
    }

    @Override
    public int getWidth(HUDContext context) {
        capture();
        float labelW = UiFont.BODY_STRONG.width("XYZ", LABEL_SIZE);
        return Math.max((int) MIN_WIDTH, (int) Math.ceil(HudStyle.PADDING_X * 2.0F + labelW + LABEL_GAP
                + columnWidth * 3.0F + COLUMN_GAP * 2.0F + PIPE_GAP * 2.0F
                + UiFont.BODY.width("|", LABEL_SIZE) + directionWidth));
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HudStyle.PILL_HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        capture();
        float width = getWidth(context);
        float height = HudStyle.PILL_HEIGHT;
        drawSurface(width, height);

        RenderColor accent = getAccentColor();
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fade(HudStyle.TEXT_SECONDARY);
        RenderColor muted = fade(HudStyle.TEXT_MUTED);
        float labelY = (height - UiFont.BODY_STRONG.getLineHeight(LABEL_SIZE)) * 0.5F + 0.2F;
        float valueY = (height - UiFont.BODY_STRONG.getLineHeight(VALUE_SIZE)) * 0.5F;
        float directionY = (height - UiFont.BODY_STRONG.getLineHeight(DIRECTION_SIZE)) * 0.5F + 0.1F;

        float x = HudStyle.PADDING_X;
        x += drawText(UiFont.BODY_STRONG, "XYZ", x, labelY, LABEL_SIZE, accent) + LABEL_GAP;
        for (int index = 0; index < 3; index++) {
            float valueW = columns[index];
            drawText(UiFont.BODY_STRONG, parts[index], x + columnWidth - valueW, valueY, VALUE_SIZE, primary);
            x += columnWidth + COLUMN_GAP;
        }
        x = drawSeparator(x - COLUMN_GAP + PIPE_GAP, height, muted);
        drawText(UiFont.BODY_STRONG, parts[3], x + PIPE_GAP, directionY, DIRECTION_SIZE, accent);
    }

    private float drawSeparator(float x, float height, RenderColor muted) {
        float top = (height - UiFont.BODY.getLineHeight(LABEL_SIZE)) * 0.5F + 0.2F;
        return x + drawText(UiFont.BODY, "|", x, top, LABEL_SIZE, muted);
    }

    private void capture() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
        if (player == null) {
            parts[0] = "0";
            parts[1] = "0";
            parts[2] = "0";
            parts[3] = "S";
        } else {
            parts[0] = formatCoordinate(player.posX);
            parts[1] = formatCoordinate(player.posY);
            parts[2] = formatCoordinate(player.posZ);
            parts[3] = formatDirection(player.rotationYaw);
        }
        columnWidth = Math.max(UiFont.BODY_STRONG.width("-9999", VALUE_SIZE), UiFont.BODY_STRONG.width("9999", VALUE_SIZE));
        for (int index = 0; index < 3; index++) {
            float width = UiFont.BODY_STRONG.width(parts[index], VALUE_SIZE);
            columns[index] = width;
            if (width > columnWidth) {
                columnWidth = width;
            }
        }
        directionWidth = UiFont.BODY_STRONG.width(parts[3], DIRECTION_SIZE);
    }

    /**
     * Formats a world coordinate as the block coordinate containing it.
     */
    static String formatCoordinate(double value) {
        return Long.toString((long) Math.floor(value));
    }

    /**
     * Maps Minecraft yaw (0 = south, 90 = west, 180 = north, -90 = east)
     * to a compact eight-point compass code.
     */
    static String formatDirection(float yaw) {
        float normalised = ((yaw % 360.0F) + 360.0F) % 360.0F;
        int index = ((int) Math.floor((normalised + 22.5F) / 45.0F)) & 7;
        return DIRECTIONS[index];
    }
}

package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.HybridPalette;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.input.Mouse;

/**
 * Technical square-border keystrokes overlay. Keys are unfilled dark frames;
 * pressing a key brightens the border and shifts the label to the primary
 * text tone instead of flooding the key with accent colour.
 */
public final class KeystrokesHud extends HUDComponent {
    public static final String ID = "keystrokes";

    private static final float KEY_SIZE = 28.0F;
    private static final float KEY_GAP = 4.0F;
    private static final float WIDTH = KEY_SIZE * 3.0F + KEY_GAP * 2.0F;
    private static final float HALF_KEY_WIDTH = (WIDTH - KEY_GAP) * 0.5F;
    private static final float MAIN_ROW_HEIGHT = 20.0F;
    private static final float MOUSE_ROW_HEIGHT = 19.0F;
    private static final float MODIFIER_ROW_HEIGHT = 16.0F;
    private static final float W_Y = 0.0F;
    private static final float ASD_Y = MAIN_ROW_HEIGHT + 3.0F;
    private static final float MOUSE_Y = ASD_Y + MAIN_ROW_HEIGHT + 3.0F;
    private static final float SPACE_Y = MOUSE_Y + MOUSE_ROW_HEIGHT + 3.0F;
    private static final float MODIFIER_Y = SPACE_Y + MODIFIER_ROW_HEIGHT + 3.0F;
    private static final float HEIGHT = MODIFIER_Y + MODIFIER_ROW_HEIGHT;
    private static final float KEY_RADIUS = 1.0F;
    private static final float FONT_SIZE = 8.4F;
    private static final float MODIFIER_FONT_SIZE = 7.4F;

    public KeystrokesHud() {
        super(ID, "Keystrokes", "Keyboard and mouse keys currently held in game.", 0.985F, 0.982F);
    }

    @Override
    public int getWidth(HUDContext context) {
        return (int) WIDTH;
    }

    @Override
    public int getHeight(HUDContext context) {
        return (int) HEIGHT;
    }

    @Override
    protected void render(HUDContext context) {
        Minecraft minecraft = Minecraft.getMinecraft();
        GameSettings settings = minecraft == null ? null : minecraft.gameSettings;

        boolean forward = isKeyDown(settings, Key.FORWARD);
        boolean left = isKeyDown(settings, Key.LEFT);
        boolean back = isKeyDown(settings, Key.BACK);
        boolean right = isKeyDown(settings, Key.RIGHT);
        boolean jump = isKeyDown(settings, Key.JUMP);
        boolean sneak = isKeyDown(settings, Key.SNEAK);
        boolean sprint = isKeyDown(settings, Key.SPRINT);
        boolean leftMouse = Mouse.isButtonDown(0);
        boolean rightMouse = Mouse.isButtonDown(1);

        drawSurface(WIDTH, HEIGHT, HudStyle.CORNER_RADIUS);

        float middleX = KEY_SIZE + KEY_GAP;
        float thirdX = (KEY_SIZE + KEY_GAP) * 2.0F;
        float rightHalfX = HALF_KEY_WIDTH + KEY_GAP;

        drawKey(middleX, W_Y, KEY_SIZE, MAIN_ROW_HEIGHT, "W", forward, FONT_SIZE);
        drawKey(0.0F, ASD_Y, KEY_SIZE, MAIN_ROW_HEIGHT, "A", left, FONT_SIZE);
        drawKey(middleX, ASD_Y, KEY_SIZE, MAIN_ROW_HEIGHT, "S", back, FONT_SIZE);
        drawKey(thirdX, ASD_Y, KEY_SIZE, MAIN_ROW_HEIGHT, "D", right, FONT_SIZE);
        drawKey(0.0F, MOUSE_Y, HALF_KEY_WIDTH, MOUSE_ROW_HEIGHT, "LMB", leftMouse, MODIFIER_FONT_SIZE);
        drawKey(rightHalfX, MOUSE_Y, HALF_KEY_WIDTH, MOUSE_ROW_HEIGHT, "RMB", rightMouse, MODIFIER_FONT_SIZE);
        drawKey(0.0F, SPACE_Y, WIDTH, MODIFIER_ROW_HEIGHT, "SPACE", jump, MODIFIER_FONT_SIZE);
        drawKey(0.0F, MODIFIER_Y, HALF_KEY_WIDTH, MODIFIER_ROW_HEIGHT, "SHIFT", sneak, MODIFIER_FONT_SIZE);
        drawKey(rightHalfX, MODIFIER_Y, HALF_KEY_WIDTH, MODIFIER_ROW_HEIGHT, "SPRINT", sprint, MODIFIER_FONT_SIZE);
    }

    private void drawKey(float x, float y, float width, float height,
                         String label, boolean pressed, float fontSize) {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = getAccentColor();
        RenderColor border = pressed ? accent : fade(HudStyle.DIVIDER);
        RenderColor fill = pressed
                ? accent.multiplyAlpha(0.14F)
                : fade(HybridPalette.rgba(HybridPalette.BACKGROUND, backgroundEnabled() ? 150 : 90));
        RenderColor text = pressed ? fade(HudStyle.TEXT_PRIMARY) : fade(HudStyle.TEXT_SECONDARY);
        renderer.drawRoundedRect(x, y, width, height, KEY_RADIUS, fill, 3);
        renderer.drawOutline(x, y, width, height, border, pressed ? HudStyle.stroke() + 0.6F : HudStyle.stroke());

        float textWidth = UiFont.BODY_STRONG.width(label, fontSize);
        float textHeight = UiFont.BODY_STRONG.getLineHeight(fontSize);
        float textX = x + Math.round((width - textWidth) * 0.5F);
        float textY = y + (height - textHeight) * 0.5F + 0.1F;
        if (!pressed && !backgroundEnabled()) {
            UiFont.BODY_STRONG.drawWithSubtleShadow(label, textX, textY, fontSize, text);
        } else {
            UiFont.BODY_STRONG.draw(label, textX, textY, fontSize, text);
        }
    }

    private boolean backgroundEnabled() {
        return isBackgroundEnabled();
    }

    private static boolean isKeyDown(GameSettings settings, Key key) {
        if (settings == null) {
            return false;
        }
        switch (key) {
            case FORWARD:
                return settings.keyBindForward != null && settings.keyBindForward.isKeyDown();
            case LEFT:
                return settings.keyBindLeft != null && settings.keyBindLeft.isKeyDown();
            case BACK:
                return settings.keyBindBack != null && settings.keyBindBack.isKeyDown();
            case RIGHT:
                return settings.keyBindRight != null && settings.keyBindRight.isKeyDown();
            case JUMP:
                return settings.keyBindJump != null && settings.keyBindJump.isKeyDown();
            case SNEAK:
                return settings.keyBindSneak != null && settings.keyBindSneak.isKeyDown();
            case SPRINT:
                return settings.keyBindSprint != null && settings.keyBindSprint.isKeyDown();
            default:
                return false;
        }
    }

    private enum Key {
        FORWARD,
        LEFT,
        BACK,
        RIGHT,
        JUMP,
        SNEAK,
        SPRINT
    }
}

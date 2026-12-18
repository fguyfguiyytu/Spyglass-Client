package com.spyglass.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

import java.util.Objects;

/**
 * Opens the minimalist HUD Edit Mode from gameplay with Right Control.
 */
public final class HudEditorHandler {
    private final HUDManager hudManager;

    public HudEditorHandler(HUDManager hudManager) {
        this.hudManager = Objects.requireNonNull(hudManager, "HUD manager must not be null");
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (!Keyboard.getEventKeyState() || Keyboard.getEventKey() != HudEditorScreen.TOGGLE_KEY) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null
                || minecraft.thePlayer == null || minecraft.theWorld == null) {
            return;
        }
        minecraft.displayGuiScreen(new HudEditorScreen(hudManager));
    }
}

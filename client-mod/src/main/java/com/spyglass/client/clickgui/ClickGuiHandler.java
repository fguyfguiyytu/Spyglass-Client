package com.spyglass.client.clickgui;

import com.spyglass.client.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Keyboard;

import java.util.Objects;

/**
 * Opens the ClickGUI from in-game Right Shift without interfering with module
 * hotkeys or text entry in other screens.
 */
public final class ClickGuiHandler {
    private final ModuleManager moduleManager;

    public ClickGuiHandler(ModuleManager moduleManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "Module manager must not be null");
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (!Keyboard.getEventKeyState() || Keyboard.getEventKey() != ClickGuiScreen.TOGGLE_KEY) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null
                || minecraft.thePlayer == null || minecraft.theWorld == null) {
            return;
        }
        minecraft.displayGuiScreen(new ClickGuiScreen(moduleManager));
    }
}

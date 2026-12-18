package com.spyglass.client.input;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.ModuleManager;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;

import java.util.Objects;

/**
 * Thin Forge adapter that translates client input into module manager calls.
 *
 * <p>Keeping LWJGL and Minecraft lookups here leaves {@link ModuleManager}
 * usable from ordinary JUnit tests and future non-Forge front ends.</p>
 */
public final class ClientEventHandler {
    private final ModuleManager moduleManager;

    public ClientEventHandler(ModuleManager moduleManager) {
        this.moduleManager = Objects.requireNonNull(moduleManager, "Module manager must not be null");
    }

    @SubscribeEvent
    public void onKeyInput(InputEvent.KeyInputEvent event) {
        if (!Keyboard.getEventKeyState()) {
            return;
        }
        int keyCode = Keyboard.getEventKey();
        if (keyCode <= Keybind.UNBOUND) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null) {
            return;
        }
        moduleManager.onKeyPressed(keyCode);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            moduleManager.onClientTick();
        }
    }
}

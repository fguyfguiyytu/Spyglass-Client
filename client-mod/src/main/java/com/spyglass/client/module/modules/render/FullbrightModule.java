package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import org.lwjgl.input.Keyboard;

/**
 * Brightens the world by raising Minecraft's gamma setting while enabled, then
 * restores the value that was present before the module was enabled.
 *
 * <p>Default shortcut: {@code G}.</p>
 */
public final class FullbrightModule extends Module {
    private final NumberSetting brightness = addSetting(new NumberSetting(
            "Brightness",
            "Gamma value applied while Fullbright is enabled.",
            10.0D,
            1.0D,
            16.0D,
            0.5D
    ));

    private boolean gammaSaved;
    private float previousGamma;

    public FullbrightModule() {
        super(
                "Fullbright",
                "Brightens the world and restores the previous brightness when disabled.",
                ModuleCategory.RENDER,
                new Keybind(Keyboard.KEY_G)
        );
    }

    public NumberSetting getBrightness() {
        return brightness;
    }

    @Override
    protected void onEnable() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.gameSettings == null) {
            throw new IllegalStateException("Cannot enable Fullbright before game settings are available");
        }
        previousGamma = minecraft.gameSettings.gammaSetting;
        gammaSaved = true;
        applyGamma(minecraft);
    }

    @Override
    protected void onClientTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.gameSettings != null) {
            applyGamma(minecraft);
        }
    }

    @Override
    protected void onDisable() {
        if (!gammaSaved) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.gameSettings != null) {
            minecraft.gameSettings.gammaSetting = previousGamma;
        }
        gammaSaved = false;
    }

    private void applyGamma(Minecraft minecraft) {
        minecraft.gameSettings.gammaSetting = brightness.getValue().floatValue();
    }
}

package com.spyglass.client.config;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import org.lwjgl.input.Keyboard;

/**
 * Test module exposing all four setting types and lifecycle failure hooks.
 */
final class ConfigTestModule extends Module {
    final BooleanSetting flag = addSetting(new BooleanSetting("Flag", "Boolean setting", true));
    final NumberSetting amount = addSetting(new NumberSetting("Amount", "Number setting", 5.0D, 0.0D, 10.0D, 0.5D));
    final ModeSetting mode = addSetting(new ModeSetting("Mode", "Mode setting", "Alpha", "Alpha", "Beta", "Gamma"));
    final ColorSetting accent = addSetting(new ColorSetting("Accent", "Colour setting", RenderColor.rgb(1, 2, 3)));
    boolean failOnEnable;
    int enableCount;
    int disableCount;

    ConfigTestModule(String name, int defaultKeyCode) {
        super(name, "Config test module " + name, ModuleCategory.RENDER, new Keybind(defaultKeyCode));
    }

    ConfigTestModule(String name) {
        this(name, Keyboard.KEY_R);
    }

    @Override
    protected void onEnable() {
        enableCount++;
        if (failOnEnable) {
            throw new IllegalStateException("simulated enable failure");
        }
    }

    @Override
    protected void onDisable() {
        disableCount++;
    }
}

package com.spyglass.client.module;

import com.spyglass.client.module.modules.movement.AutoSprintModule;
import com.spyglass.client.module.modules.render.FullbrightModule;
import com.spyglass.client.module.modules.render.HudThemeModule;
import com.spyglass.client.module.modules.render.ThemeModule;
import com.spyglass.client.module.modules.misc.NotificationModule;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import org.junit.Test;
import org.lwjgl.input.Keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ModuleRegistryTest {
    @Test
    public void builtinModulesAreRegisteredSeparatelyAndDisabledByDefault() {
        ModuleManager manager = new ModuleManager();

        ModuleRegistry.registerBuiltinModules(manager);

        assertEquals(15, manager.getModuleCount());
        Module sprint = manager.getModuleByName("Auto Sprint");
        Module fullbright = manager.getModuleByName("Fullbright");
        Module theme = manager.getModuleByName("HUD Theme");
        Module notifications = manager.getModuleByName("Notifications");
        Module appearance = manager.getModuleByName("Theme");
        assertNotNull(sprint);
        assertNotNull(fullbright);
        assertNotNull(theme);
        assertNotNull(notifications);
        assertNotNull(appearance);
        assertTrue(notifications instanceof NotificationModule);
        assertTrue(appearance instanceof ThemeModule);
        assertEquals(ModuleCategory.MISC, notifications.getCategory());
        assertEquals(ModuleCategory.RENDER, appearance.getCategory());
        assertFalse(notifications.isEnabled());
        assertFalse(appearance.isEnabled());
        assertEquals(7, notifications.getSettings().size());
        assertEquals(14, appearance.getSettings().size());
        assertTrue(sprint instanceof AutoSprintModule);
        assertTrue(fullbright instanceof FullbrightModule);
        assertNotSame(sprint, fullbright);
        assertNotSame(fullbright, theme);
        assertEquals(AutoSprintModule.class, sprint.getClass());
        assertEquals(FullbrightModule.class, fullbright.getClass());
        assertEquals(HudThemeModule.class, theme.getClass());
        assertEquals(ModuleCategory.MOVEMENT, sprint.getCategory());
        assertEquals(ModuleCategory.RENDER, fullbright.getCategory());
        assertEquals(ModuleCategory.RENDER, theme.getCategory());
        assertEquals(Keyboard.KEY_R, sprint.getKeybind().getKeyCode());
        assertEquals(Keyboard.KEY_G, fullbright.getKeybind().getKeyCode());
        assertFalse(theme.getKeybind().isBound());
        assertFalse(sprint.isEnabled());
        assertFalse(fullbright.isEnabled());
        assertFalse(theme.isEnabled());
        String[] visualModules = {
                "Hit Indicator", "Direction HUD", "Armor Status", "Zoom", "Item Physics",
                "First Person Animations", "Motion Blur", "Scoreboard HUD", "Block Overlay", "Freelook"
        };
        for (String name : visualModules) {
            Module module = manager.getModuleByName(name);
            assertNotNull(name, module);
            assertEquals(name, ModuleCategory.RENDER, module.getCategory());
            assertFalse(name, module.isEnabled());
        }
        assertEquals(Keyboard.KEY_Z, manager.getModuleByName("Zoom").getKeybind().getKeyCode());
        assertEquals(Keyboard.KEY_V, manager.getModuleByName("Freelook").getKeybind().getKeyCode());
        assertFalse(manager.getModuleByName("Hit Indicator").getKeybind().isBound());
        assertEquals(3, manager.getModuleByName("Hit Indicator").getSettings().size());
        assertEquals(4, manager.getModuleByName("Direction HUD").getSettings().size());
        assertEquals(4, manager.getModuleByName("Armor Status").getSettings().size());
        assertEquals(2, manager.getModuleByName("Zoom").getSettings().size());
        assertEquals(4, manager.getModuleByName("Item Physics").getSettings().size());
        assertEquals(3, manager.getModuleByName("First Person Animations").getSettings().size());
        assertEquals(3, manager.getModuleByName("Motion Blur").getSettings().size());
        assertEquals(4, manager.getModuleByName("Scoreboard HUD").getSettings().size());
        assertEquals(5, manager.getModuleByName("Block Overlay").getSettings().size());
        assertEquals(1, manager.getModuleByName("Freelook").getSettings().size());
    }

    @Test
    public void builtinModulesUseTheBasicSettingTypes() {
        AutoSprintModule sprint = new AutoSprintModule();
        FullbrightModule fullbright = new FullbrightModule();
        HudThemeModule theme = new HudThemeModule();

        assertEquals(2, sprint.getSettings().size());
        assertEquals(Boolean.TRUE, sprint.getRequireHunger().getValue());
        assertEquals(Double.valueOf(6.0D), sprint.getMinimumHunger().getValue());
        assertEquals(1, fullbright.getSettings().size());
        assertEquals(Double.valueOf(10.0D), fullbright.getBrightness().getValue());
        assertEquals(16.0D, fullbright.getBrightness().getMax(), 0.0D);
        assertEquals(4, theme.getSettings().size());
        assertTrue(theme.getSettings().get(0) instanceof ModeSetting);
        assertTrue(theme.getSettings().get(1) instanceof ColorSetting);
        assertTrue(theme.getSettings().get(2) instanceof NumberSetting);
        assertTrue(theme.getSettings().get(3) instanceof BooleanSetting);
        assertEquals("Minimal", theme.getPalette().getValue());
        assertEquals(HudStyle.ACCENT, theme.getCustomAccent().getValue());
        assertEquals(Double.valueOf(1.0D), theme.getHudOpacity().getValue());
        assertEquals(Boolean.TRUE, theme.getShowBackgrounds().getValue());
    }

    @Test
    public void registryRejectsMissingManager() {
        assertThrows(NullPointerException.class, () -> ModuleRegistry.registerBuiltinModules(null));
    }
}

package com.spyglass.client.config;

import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.HudRegistry;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.hud.components.TargetHud;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.ModuleRegistry;
import com.spyglass.client.module.modules.movement.AutoSprintModule;
import com.spyglass.client.module.modules.render.FullbrightModule;
import com.spyglass.client.module.modules.render.HudThemeModule;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Verifies that the production built-in modules and HUD components are fully
 * represented by the codec and can round-trip without starting Minecraft.
 */
public class ConfigBuiltinIntegrationTest {
    @Test
    public void allBuiltinModulesSettingsAndHudComponentsRoundTripThroughJson() throws Exception {
        ModuleManager modules = new ModuleManager();
        ModuleRegistry.registerBuiltinModules(modules);
        HUDManager huds = new HUDManager();
        HudRegistry.registerBuiltinComponents(huds);

        AutoSprintModule sprint = (AutoSprintModule) modules.getModuleByName("Auto Sprint");
        FullbrightModule fullbright = (FullbrightModule) modules.getModuleByName("Fullbright");
        HudThemeModule theme = (HudThemeModule) modules.getModuleByName("HUD Theme");
        sprint.setEnabled(true);
        sprint.getKeybind().setKeyCode(35);
        sprint.getRequireHunger().setValue(Boolean.FALSE);
        sprint.getMinimumHunger().setValue(Double.valueOf(12.0D));
        assertFalse(fullbright.isEnabled());
        fullbright.getKeybind().setKeyCode(0);
        fullbright.getBrightness().setValue(Double.valueOf(14.0D));
        ModeSetting palette = theme.getPalette();
        palette.setValue("Custom");
        RenderColor customAccent = RenderColor.rgba(12, 90, 140, 255);
        theme.getCustomAccent().setValue(customAccent);
        theme.getHudOpacity().setValue(Double.valueOf(0.65D));
        theme.getShowBackgrounds().setValue(Boolean.FALSE);
        theme.getKeybind().setKeyCode(25);

        com.spyglass.client.hud.HUDComponent fps = huds.getComponentById("fps");
        fps.setEnabled(false);
        fps.setPosition(0.33F, 0.44F);
        fps.setScale(1.25F);
        fps.setOpacity(0.8F);
        fps.setBackgroundEnabled(false);
        RenderColor fpsColor = RenderColor.rgb(120, 180, 190);
        fps.setColor(fpsColor);
        CrosshairHud crosshair = (CrosshairHud) huds.getComponentById("crosshair");
        crosshair.setStyle(CrosshairHud.CrosshairStyle.CROSS);
        crosshair.setGap(6.5F);
        crosshair.setLength(7.0F);
        crosshair.setThickness(1.75F);
        crosshair.setDotSize(3.5F);
        crosshair.setOutline(false);
        crosshair.setColor(RenderColor.rgba(240, 230, 220, 210));
        crosshair.setOpacity(0.9F);

        TargetHud target = (TargetHud) huds.getComponentById("target");
        target.setShowName(false);
        target.setShowHealth(false);
        target.setShowDistance(false);
        target.setShowArmor(false);
        target.setShowPlayerHead(false);
        target.setHealthAnimation(false);
        target.setLocked(true);
        target.setLayer(3);
        fps.setLocked(true);
        fps.setLayer(1);

        ConfigSnapshot snapshot = ConfigBindings.capture(modules, huds);
        assertEquals(15, snapshot.getModules().size());
        assertEquals(9, snapshot.getHuds().size());
        assertTrue(snapshot.getModules().get("HUD Theme").getSettings().get("Custom Accent") instanceof RenderColor);
        assertTrue(snapshot.getHuds().containsKey("crosshair"));
        List<String> encodeWarnings = new ArrayList<String>();
        String json = ConfigCodec.encodePreset("builtin", "Built-in Preset", 1L, 2L, snapshot);
        ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(json, "builtin", 0L);
        assertTrue(encodeWarnings.isEmpty());
        assertTrue(decoded.getWarnings().toString(), decoded.getWarnings().isEmpty());

        ModuleManager restoredModules = new ModuleManager();
        ModuleRegistry.registerBuiltinModules(restoredModules);
        HUDManager restoredHuds = new HUDManager();
        HudRegistry.registerBuiltinComponents(restoredHuds);
        List<String> applyWarnings = ConfigBindings.applyTo(decoded.getSnapshot(), restoredModules, restoredHuds);
        assertTrue(applyWarnings.toString(), applyWarnings.isEmpty());

        AutoSprintModule restoredSprint = (AutoSprintModule) restoredModules.getModuleByName("Auto Sprint");
        FullbrightModule restoredFullbright = (FullbrightModule) restoredModules.getModuleByName("Fullbright");
        HudThemeModule restoredTheme = (HudThemeModule) restoredModules.getModuleByName("HUD Theme");
        assertTrue(restoredSprint.isEnabled());
        assertEquals(35, restoredSprint.getKeybind().getKeyCode());
        assertEquals(Boolean.FALSE, restoredSprint.getRequireHunger().getValue());
        assertEquals(Double.valueOf(12.0D), restoredSprint.getMinimumHunger().getValue());
        assertFalse(restoredFullbright.isEnabled());
        assertEquals(0, restoredFullbright.getKeybind().getKeyCode());
        assertEquals(Double.valueOf(14.0D), restoredFullbright.getBrightness().getValue());
        assertFalse(restoredTheme.isEnabled());
        assertEquals(25, restoredTheme.getKeybind().getKeyCode());
        assertEquals("Custom", restoredTheme.getPalette().getValue());
        assertEquals(customAccent, restoredTheme.getCustomAccent().getValue());
        assertEquals(Double.valueOf(0.65D), restoredTheme.getHudOpacity().getValue());
        assertEquals(Boolean.FALSE, restoredTheme.getShowBackgrounds().getValue());

        com.spyglass.client.hud.HUDComponent restoredFps = restoredHuds.getComponentById("fps");
        assertFalse(restoredFps.isEnabled());
        assertEquals(0.33F, restoredFps.getPositionX(), 0.00001F);
        assertEquals(0.44F, restoredFps.getPositionY(), 0.00001F);
        assertEquals(1.25F, restoredFps.getScale(), 0.00001F);
        assertEquals(0.8F, restoredFps.getOpacity(), 0.00001F);
        assertFalse(restoredFps.isBackgroundEnabled());
        assertEquals(fpsColor, restoredFps.getColor());
        CrosshairHud restoredCross = (CrosshairHud) restoredHuds.getComponentById("crosshair");
        assertEquals(CrosshairHud.CrosshairStyle.CROSS, restoredCross.getStyle());
        assertEquals(6.5F, restoredCross.getGap(), 0.0F);
        assertEquals(7.0F, restoredCross.getLength(), 0.0F);
        assertEquals(1.75F, restoredCross.getThickness(), 0.0F);
        assertEquals(3.5F, restoredCross.getDotSize(), 0.0F);
        assertFalse(restoredCross.hasOutline());
        assertEquals(RenderColor.rgba(240, 230, 220, 210), restoredCross.getColor());
        assertEquals(0.9F, restoredCross.getOpacity(), 0.00001F);
        assertEquals(HudStyle.TEXT_PRIMARY, new CrosshairHud().getColor());
        TargetHud restoredTarget = (TargetHud) restoredHuds.getComponentById("target");
        assertFalse(restoredTarget.isShowName());
        assertFalse(restoredTarget.isShowHealth());
        assertFalse(restoredTarget.isShowDistance());
        assertFalse(restoredTarget.isShowArmor());
        assertFalse(restoredTarget.isShowPlayerHead());
        assertFalse(restoredTarget.isHealthAnimation());
        assertTrue(restoredTarget.isLocked());
        assertEquals(3, restoredTarget.getLayer());
        assertTrue(restoredFps.isLocked());
        assertEquals(1, restoredFps.getLayer());
    }
}

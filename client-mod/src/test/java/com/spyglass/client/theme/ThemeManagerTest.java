package com.spyglass.client.theme;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.HudRegistry;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.ModuleRegistry;
import com.spyglass.client.module.modules.render.ThemeModule;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.render.CyberPalette;
import com.spyglass.client.render.RenderColor;
import org.junit.After;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ThemeManagerTest {
    @After
    public void resetGlobalTheme() {
        ThemeManager.getInstance().resetToDefaults();
    }

    @Test
    public void builtInPresetsResolveExpectedPaletteAndCustomUsesColors() {
        assertEquals(ThemePalette.MINIMAL, ThemeSettings.defaults().resolvePalette());
        assertEquals(ThemePalette.VIOLET, ThemeSettings.builder().preset(ThemePreset.VIOLET).build().resolvePalette());
        assertEquals(ThemePalette.ROSE, ThemeSettings.builder().preset(ThemePreset.ROSE).build().resolvePalette());
        RenderColor primary = RenderColor.rgb(10, 20, 30);
        RenderColor secondary = RenderColor.rgb(40, 50, 60);
        RenderColor background = RenderColor.rgb(70, 80, 90);
        RenderColor text = RenderColor.rgb(200, 210, 220);
        ThemePalette custom = ThemeSettings.builder().preset(ThemePreset.CUSTOM)
                .customPrimary(primary).customSecondary(secondary)
                .customBackground(background).customText(text).build().resolvePalette();
        assertEquals(primary, custom.getPrimary());
        assertEquals(secondary, custom.getSecondary());
        assertEquals(background, custom.getBackground());
        assertEquals(text, custom.getText());
        assertEquals(ThemePreset.ROSE, ThemePreset.fromLabel("rose"));
        assertEquals(ThemePreset.MINIMAL, ThemePreset.fromLabel("unknown"));
    }

    @Test
    public void applyingThemeUpdatesRenderTokensAndResetRestoresDefaults() {
        ThemeManager manager = ThemeManager.getInstance();
        manager.apply(ThemeSettings.builder()
                .preset(ThemePreset.VIOLET)
                .styleClickGui(true)
                .styleHud(true)
                .opacity(0.75F).cornerRadius(6.0F).animationSpeed(1.5F)
                .build());

        assertEquals(ThemePalette.VIOLET.getPrimary(), HudStyle.ACCENT);
        assertEquals(ThemePalette.VIOLET.getText(), HudStyle.TEXT_PRIMARY);
        assertEquals(6.0F, HudStyle.CORNER_RADIUS, 0.0F);
        assertEquals(ThemePalette.VIOLET.getPrimary(), CyberPalette.CYAN);
        assertEquals(ThemePalette.VIOLET.getBackground(), CyberPalette.CANVAS);
        assertEquals(0.75F, manager.hudOpacityFactor(), 0.0F);
        assertEquals(1.5F, manager.animationFactor(), 0.0F);
        assertEquals(0.06F, manager.scaleAnimationDelta(0.04F), 0.0001F);
        RenderColor resolved = manager.resolveHudAccent(RenderColor.rgba(1, 2, 3, 120));
        assertEquals(ThemePalette.VIOLET.getPrimary().getRed(), resolved.getRed());
        assertEquals(ThemePalette.VIOLET.getPrimary().getGreen(), resolved.getGreen());
        assertEquals(ThemePalette.VIOLET.getPrimary().getBlue(), resolved.getBlue());
        assertEquals(120, resolved.getAlpha());

        manager.resetToDefaults();
        assertEquals(HudStyle.DEFAULT_ACCENT, HudStyle.ACCENT);
        assertEquals(HudStyle.DEFAULT_TEXT_PRIMARY, HudStyle.TEXT_PRIMARY);
        assertEquals(HudStyle.DEFAULT_CORNER_RADIUS, HudStyle.CORNER_RADIUS, 0.0F);
        assertEquals(CyberPalette.DEFAULT_CYAN, CyberPalette.CYAN);
        assertEquals(CyberPalette.DEFAULT_CANVAS, CyberPalette.CANVAS);
        assertEquals(1.0F, manager.hudOpacityFactor(), 0.0F);
        assertEquals(1.0F, manager.animationFactor(), 0.0F);
        assertEquals(HudStyle.DEFAULT_LINE_WIDTH, HudStyle.LINE_WIDTH, 0.0F);
        assertEquals(HudStyle.DEFAULT_SPACING, HudStyle.SPACING, 0.0F);
    }

    @Test
    public void switchingThemesNeverChangesModuleStateOrHudLayoutValues() {
        ModuleManager modules = new ModuleManager();
        ModuleRegistry.registerBuiltinModules(modules);
        HUDManager huds = new HUDManager();
        HudRegistry.registerBuiltinComponents(huds);
        Module sprint = modules.getModuleByName("Auto Sprint");
        sprint.setEnabled(true);
        HUDComponent fps = huds.getComponentById("fps");
        RenderColor custom = RenderColor.rgb(12, 34, 56);
        fps.setPosition(0.33F, 0.44F);
        fps.setScale(1.25F);
        fps.setOpacity(0.8F);
        fps.setColor(custom);
        fps.setBackgroundEnabled(false);
        fps.setLocked(true);
        fps.setLayer(4);
        RenderColor beforeAccent = fps.getColor();

        ThemeManager manager = ThemeManager.getInstance();
        manager.apply(ThemeSettings.builder().preset(ThemePreset.ROSE).opacity(0.6F).cornerRadius(7.0F).build());
        manager.apply(ThemeSettings.builder().preset(ThemePreset.CUSTOM)
                .customPrimary(RenderColor.rgb(9, 99, 199)).opacity(0.7F).build());

        assertTrue(sprint.isEnabled());
        assertEquals(0.33F, fps.getPositionX(), 0.0F);
        assertEquals(0.44F, fps.getPositionY(), 0.0F);
        assertEquals(1.25F, fps.getScale(), 0.0F);
        assertEquals(0.8F, fps.getOpacity(), 0.0F);
        assertEquals(custom, fps.getColor());
        assertEquals(beforeAccent, fps.getColor());
        assertFalse(fps.isBackgroundEnabled());
        assertTrue(fps.isLocked());
        assertEquals(4, fps.getLayer());
        // Component accent resolves to the active CUSTOM palette at render time.
        RenderColor themed = manager.resolveHudAccent(fps.getColor());
        assertEquals(RenderColor.rgb(9, 99, 199), RenderColor.rgb(themed.getRed(), themed.getGreen(), themed.getBlue()));
        assertNotEquals(custom, themed);
    }

    @Test
    public void themeModuleAppliesSettingsThroughExistingModuleTickAndResetsOnDisable() {
        ModuleManager manager = new ModuleManager();
        ModuleRegistry.registerBuiltinModules(manager);
        ThemeModule theme = (ThemeModule) manager.getModuleByName("Theme");
        theme.setEnabled(true);
        ModeSetting preset = (ModeSetting) theme.getSetting("Preset");
        preset.setValue("Rose");
        manager.onClientTick();
        assertEquals(ThemePalette.ROSE.getPrimary(), HudStyle.ACCENT);
        assertEquals(ThemePalette.ROSE.getPrimary(), CyberPalette.CYAN);

        theme.setEnabled(false);
        assertEquals(HudStyle.DEFAULT_ACCENT, HudStyle.ACCENT);
        assertEquals(CyberPalette.DEFAULT_CYAN, CyberPalette.CYAN);
    }

    @Test
    public void invalidAppearanceValuesAreRejectedAndMinimalKeepsComponentColors() {
        assertThrows(IllegalArgumentException.class, () -> ThemeSettings.builder().opacity(0.1F).build());
        assertThrows(IllegalArgumentException.class, () -> ThemeSettings.builder().cornerRadius(20.0F).build());
        assertThrows(IllegalArgumentException.class, () -> ThemeSettings.builder().animationSpeed(0.0F).build());
        assertThrows(IllegalArgumentException.class, () -> ThemeSettings.builder().opacity(Float.NaN).build());
        assertThrows(NullPointerException.class, () -> ThemeSettings.builder().customText(null).build());
        ThemeManager manager = ThemeManager.getInstance();
        RenderColor componentColor = RenderColor.rgb(1, 2, 3);
        assertEquals(componentColor, manager.resolveHudAccent(componentColor));
        manager.apply(ThemeSettings.builder().preset(ThemePreset.VIOLET).styleHud(false).build());
        assertEquals(componentColor, manager.resolveHudAccent(componentColor));
    }
}

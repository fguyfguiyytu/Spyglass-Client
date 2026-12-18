package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.theme.ThemeManager;
import com.spyglass.client.theme.ThemePalette;
import com.spyglass.client.theme.ThemePreset;
import com.spyglass.client.theme.ThemeSettings;
import org.lwjgl.input.Keyboard;

/**
 * User-facing controller for the global Theme System. Its settings are stored
 * with normal configuration, but applying a theme only changes palette tokens
 * and appearance parameters at render time; module states and HUD layout are
 * never modified.
 */
public final class ThemeModule extends Module {
    private final ModeSetting preset = addSetting(new ModeSetting(
            "Preset", "Global appearance palette preset.", "Minimal", "Minimal", "Violet", "Rose", "Custom"));
    private final ColorSetting primary = addSetting(new ColorSetting(
            "Primary", "Custom primary accent colour.", ThemePalette.MINIMAL.getPrimary()));
    private final ColorSetting secondary = addSetting(new ColorSetting(
            "Secondary", "Custom secondary colour.", ThemePalette.MINIMAL.getSecondary()));
    private final ColorSetting background = addSetting(new ColorSetting(
            "Background", "Custom background base colour.", ThemePalette.MINIMAL.getBackground()));
    private final ColorSetting text = addSetting(new ColorSetting(
            "Text", "Custom primary text colour.", ThemePalette.MINIMAL.getText()));
    private final BooleanSetting styleClickGui = addSetting(new BooleanSetting(
            "Style ClickGUI", "Apply the theme palette to ClickGUI tokens.", true));
    private final BooleanSetting styleHud = addSetting(new BooleanSetting(
            "Style HUD", "Apply palette, opacity and corner radius to HUD widgets.", true));
    private final BooleanSetting styleNotifications = addSetting(new BooleanSetting(
            "Style Notifications", "Apply notification palette and opacity.", true));
    private final BooleanSetting styleEditors = addSetting(new BooleanSetting(
            "Style Editors", "Apply editor palette tokens.", true));
    private final NumberSetting opacity = addSetting(new NumberSetting(
            "Opacity", "Global HUD/notification opacity applied at render time.",
            1.0D, 0.5D, 1.0D, 0.05D));
    private final NumberSetting cornerRadius = addSetting(new NumberSetting(
            "Corner Radius", "Shared default corner radius for HUD surfaces.",
            1.5D, 0.0D, 8.0D, 0.5D));
    private final NumberSetting lineWidth = addSetting(new NumberSetting(
            "Line Width", "Shared stroke width for HUD frames, dividers and editors.",
            1.0D, 0.5D, 2.0D, 0.25D));
    private final NumberSetting spacing = addSetting(new NumberSetting(
            "Spacing", "Shared spacing between HUD rows, labels and control groups.",
            6.0D, 4.0D, 10.0D, 0.5D));
    private final NumberSetting animationSpeed = addSetting(new NumberSetting(
            "Animation Speed", "Multiplier for ClickGUI, HUD editor and HUD transitions.",
            1.0D, 0.25D, 2.0D, 0.05D));

    public ThemeModule() {
        super("Theme", "Global palette, opacity, corner radius and animation speed theme.",
                ModuleCategory.RENDER, new Keybind(Keyboard.KEY_NONE));
    }

    @Override
    protected void onEnable() {
        applyTheme();
    }

    @Override
    protected void onDisable() {
        ThemeManager.getInstance().resetToDefaults();
    }

    @Override
    protected void onClientTick() {
        applyTheme();
    }

    private void applyTheme() {
        ThemeSettings settings = ThemeSettings.builder()
                .preset(ThemePreset.fromLabel(preset.getValue()))
                .customPrimary(primary.getValue())
                .customSecondary(secondary.getValue())
                .customBackground(background.getValue())
                .customText(text.getValue())
                .styleClickGui(styleClickGui.getValue().booleanValue())
                .styleHud(styleHud.getValue().booleanValue())
                .styleNotifications(styleNotifications.getValue().booleanValue())
                .styleEditors(styleEditors.getValue().booleanValue())
                .opacity(opacity.getValue().floatValue())
                .cornerRadius(cornerRadius.getValue().floatValue())
                .lineWidth(lineWidth.getValue().floatValue())
                .spacing(spacing.getValue().floatValue())
                .animationSpeed(animationSpeed.getValue().floatValue())
                .build();
        ThemeManager.getInstance().apply(settings);
    }
}

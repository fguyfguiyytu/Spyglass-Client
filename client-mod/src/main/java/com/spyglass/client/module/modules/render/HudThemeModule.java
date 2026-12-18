package com.spyglass.client.module.modules.render;

import com.spyglass.client.SpyglassClient;
import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import org.lwjgl.input.Keyboard;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Live HUD appearance theme with Mode, Color, Number and Boolean settings.
 * While enabled it applies a restrained Modern Minimalist accent, opacity and
 * optional background switch to every registered HUD widget. Disabling the
 * module restores each widget's previous accent, opacity and background state.
 */
public final class HudThemeModule extends Module {
    private final ModeSetting palette = addSetting(new ModeSetting(
            "Palette",
            "Restrained accent family applied to HUD widgets; choose Custom to use the colour below.",
            "Minimal", "Minimal", "Violet", "Rose", "Custom"));
    private final ColorSetting customAccent = addSetting(new ColorSetting(
            "Custom Accent",
            "Accent color used when Palette is set to Custom.",
            HudStyle.ACCENT));
    private final NumberSetting hudOpacity = addSetting(new NumberSetting(
            "HUD Opacity",
            "Overall opacity applied to HUD widgets while this theme is enabled.",
            1.0D, 0.25D, 1.0D, 0.05D));
    private final BooleanSetting showBackgrounds = addSetting(new BooleanSetting(
            "Show Backgrounds",
            "Draw the subtle translucent dark card behind each HUD widget.",
            true));
    private final Map<HUDComponent, RenderColor> previousColors = new IdentityHashMap<HUDComponent, RenderColor>();
    private final Map<HUDComponent, Float> previousOpacity = new IdentityHashMap<HUDComponent, Float>();
    private final Map<HUDComponent, Boolean> previousBackgrounds = new IdentityHashMap<HUDComponent, Boolean>();

    public HudThemeModule() {
        super("HUD Theme", "Live accent palette and opacity theme for all HUD components.",
                ModuleCategory.RENDER, new Keybind(Keyboard.KEY_NONE));
    }

    public ModeSetting getPalette() {
        return palette;
    }

    public ColorSetting getCustomAccent() {
        return customAccent;
    }

    public NumberSetting getHudOpacity() {
        return hudOpacity;
    }

    public BooleanSetting getShowBackgrounds() {
        return showBackgrounds;
    }

    @Override
    protected void onEnable() {
        HUDManager manager = SpyglassClient.getHudManager();
        previousColors.clear();
        previousOpacity.clear();
        previousBackgrounds.clear();
        for (HUDComponent component : manager.getComponents()) {
            previousColors.put(component, component.getColor());
            previousOpacity.put(component, Float.valueOf(component.getOpacity()));
            previousBackgrounds.put(component, Boolean.valueOf(component.isBackgroundEnabled()));
        }
        applyTheme(manager);
    }

    @Override
    protected void onDisable() {
        HUDManager manager = SpyglassClient.getHudManager();
        for (HUDComponent component : manager.getComponents()) {
            RenderColor color = previousColors.get(component);
            if (color != null) {
                component.setColor(color);
            }
            Float opacity = previousOpacity.get(component);
            if (opacity != null) {
                component.setOpacity(opacity.floatValue());
            }
            Boolean background = previousBackgrounds.get(component);
            if (background != null) {
                component.setBackgroundEnabled(background.booleanValue());
            }
        }
        previousColors.clear();
        previousOpacity.clear();
        previousBackgrounds.clear();
    }

    @Override
    protected void onClientTick() {
        applyTheme(SpyglassClient.getHudManager());
    }

    private void applyTheme(HUDManager manager) {
        RenderColor accent = resolveAccent();
        float opacity = hudOpacity.getValue().floatValue();
        boolean backgrounds = showBackgrounds.getValue().booleanValue();
        for (HUDComponent component : manager.getComponents()) {
            component.setColor(accent);
            component.setOpacity(opacity);
            component.setBackgroundEnabled(backgrounds);
        }
    }

    private RenderColor resolveAccent() {
        String mode = palette.getValue();
        if ("Violet".equals(mode)) {
            return HudStyle.ACCENT_VIOLET;
        }
        if ("Rose".equals(mode)) {
            return HudStyle.ACCENT_ROSE;
        }
        if ("Custom".equals(mode)) {
            return customAccent.getValue();
        }
        return HudStyle.ACCENT;
    }
}

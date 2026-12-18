package com.spyglass.client.config;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.hud.components.TargetHud;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.module.setting.Setting;
import com.spyglass.client.render.RenderColor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Maps live modules/settings/HUD widgets to immutable {@link ConfigSnapshot}s
 * and applies snapshots back on the client thread with per-field fallback.
 */
public final class ConfigBindings {
    private ConfigBindings() {
    }

    public static ConfigSnapshot capture(ModuleManager moduleManager, HUDManager hudManager) {
        Objects.requireNonNull(moduleManager, "Module manager must not be null");
        Objects.requireNonNull(hudManager, "HUD manager must not be null");

        Map<String, ConfigSnapshot.ModuleValues> modules = new LinkedHashMap<String, ConfigSnapshot.ModuleValues>();
        List<Module> moduleList = moduleManager.getModules();
        for (int index = 0; index < moduleList.size(); index++) {
            Module module = moduleList.get(index);
            ConfigSnapshot.ModuleValues.Builder builder = ConfigSnapshot.ModuleValues.builder()
                    .enabled(Boolean.valueOf(module.isEnabled()))
                    .keyCode(Integer.valueOf(module.getKeybind().getKeyCode()));
            List<Setting<?>> settings = module.getSettings();
            for (int settingIndex = 0; settingIndex < settings.size(); settingIndex++) {
                Setting<?> setting = settings.get(settingIndex);
                Object value = captureSetting(setting);
                if (value != null) {
                    builder.setting(setting.getName(), value);
                }
            }
            modules.put(module.getName(), builder.build());
        }

        Map<String, ConfigSnapshot.HudValues> huds = new LinkedHashMap<String, ConfigSnapshot.HudValues>();
        List<HUDComponent> components = hudManager.getComponents();
        for (int index = 0; index < components.size(); index++) {
            HUDComponent component = components.get(index);
            ConfigSnapshot.HudValues.Builder builder = ConfigSnapshot.HudValues.builder()
                    .enabled(Boolean.valueOf(component.isEnabled()))
                    .positionX(Float.valueOf(component.getPositionX()))
                    .positionY(Float.valueOf(component.getPositionY()))
                    .scale(Float.valueOf(component.getScale()))
                    .opacity(Float.valueOf(component.getOpacity()))
                    .background(Boolean.valueOf(component.isBackgroundEnabled()))
                    .color(component.getColor())
                    .locked(Boolean.valueOf(component.isLocked()))
                    .layer(Integer.valueOf(component.getLayer()));
            if (component instanceof CrosshairHud) {
                CrosshairHud crosshair = (CrosshairHud) component;
                builder.crosshairStyle(crosshair.getStyle().name())
                        .crosshairGap(Float.valueOf(crosshair.getGap()))
                        .crosshairLength(Float.valueOf(crosshair.getLength()))
                        .crosshairThickness(Float.valueOf(crosshair.getThickness()))
                        .crosshairDotSize(Float.valueOf(crosshair.getDotSize()))
                        .crosshairOutline(Boolean.valueOf(crosshair.hasOutline()));
            }
            if (component instanceof TargetHud) {
                TargetHud target = (TargetHud) component;
                builder.targetShowName(Boolean.valueOf(target.isShowName()))
                        .targetShowHealth(Boolean.valueOf(target.isShowHealth()))
                        .targetShowDistance(Boolean.valueOf(target.isShowDistance()))
                        .targetShowArmor(Boolean.valueOf(target.isShowArmor()))
                        .targetShowPlayerHead(Boolean.valueOf(target.isShowPlayerHead()))
                        .targetHealthAnimation(Boolean.valueOf(target.isHealthAnimation()));
            }
            huds.put(component.getId(), builder.build());
        }
        return new ConfigSnapshot(modules, huds);
    }

    /**
     * Applies snapshot values. Missing or invalid fields fall back to each
     * object's constructor defaults. Returns non-fatal warnings for rejected or
     * unknown fields so loading never aborts the whole preset for one bad value.
     */
    public static List<String> applyTo(ConfigSnapshot snapshot, ModuleManager moduleManager, HUDManager hudManager) {
        Objects.requireNonNull(snapshot, "Snapshot must not be null");
        Objects.requireNonNull(moduleManager, "Module manager must not be null");
        Objects.requireNonNull(hudManager, "HUD manager must not be null");
        List<String> warnings = new ArrayList<String>();

        // Reset active modules first, so theme-like modules release/reset any
        // HUD state they previously applied before we restore HUD layout values.
        for (Module module : moduleManager.getModules()) {
            try {
                module.resetToDefaults();
            } catch (RuntimeException error) {
                warnings.add("Could not reset module '" + module.getName() + "': " + safeMessage(error));
            }
        }

        applyHuds(snapshot, hudManager, warnings);
        applyModules(snapshot, moduleManager, warnings);
        return warnings;
    }

    private static void applyHuds(ConfigSnapshot snapshot, HUDManager hudManager, List<String> warnings) {
        Set<String> matched = new HashSet<String>();
        for (HUDComponent component : hudManager.getComponents()) {
            try {
                component.resetComponentDefaults();
                component.setEnabled(true);
            } catch (RuntimeException error) {
                warnings.add("Could not reset HUD component '" + component.getId() + "': " + safeMessage(error));
            }
            ConfigSnapshot.HudValues values = findIgnoreCase(snapshot.getHuds(), component.getId());
            if (values == null) {
                continue;
            }
            matched.add(component.getId().toLowerCase(Locale.ROOT));
            applyHud(component, values, warnings);
        }
        for (String key : snapshot.getHuds().keySet()) {
            if (!matched.contains(key.trim().toLowerCase(Locale.ROOT))) {
                warnings.add("Ignoring unknown HUD component '" + key + "'");
            }
        }
    }

    private static void applyHud(HUDComponent component, ConfigSnapshot.HudValues values, List<String> warnings) {
        if (component instanceof CrosshairHud) {
            CrosshairHud crosshair = (CrosshairHud) component;
            if (values.getCrosshairStyle() != null) {
                try {
                    crosshair.setStyle(CrosshairHud.CrosshairStyle.valueOf(values.getCrosshairStyle()));
                } catch (RuntimeException invalid) {
                    warnings.add("Invalid crosshair style for '" + component.getId() + "'; using default");
                }
            }
            setCrosshairGap(crosshair, values.getCrosshairGap(), warnings);
            setCrosshairLength(crosshair, values.getCrosshairLength(), warnings);
            setCrosshairThickness(crosshair, values.getCrosshairThickness(), warnings);
            setCrosshairDotSize(crosshair, values.getCrosshairDotSize(), warnings);
            if (values.getCrosshairOutline() != null) {
                crosshair.setOutline(values.getCrosshairOutline().booleanValue());
            }
        }
        if (component instanceof TargetHud) {
            TargetHud target = (TargetHud) component;
            if (values.getTargetShowName() != null) {
                target.setShowName(values.getTargetShowName().booleanValue());
            }
            if (values.getTargetShowHealth() != null) {
                target.setShowHealth(values.getTargetShowHealth().booleanValue());
            }
            if (values.getTargetShowDistance() != null) {
                target.setShowDistance(values.getTargetShowDistance().booleanValue());
            }
            if (values.getTargetShowArmor() != null) {
                target.setShowArmor(values.getTargetShowArmor().booleanValue());
            }
            if (values.getTargetShowPlayerHead() != null) {
                target.setShowPlayerHead(values.getTargetShowPlayerHead().booleanValue());
            }
            if (values.getTargetHealthAnimation() != null) {
                target.setHealthAnimation(values.getTargetHealthAnimation().booleanValue());
            }
        }
        if (values.getLocked() != null) {
            component.setLocked(values.getLocked().booleanValue());
        }
        if (values.getLayer() != null) {
            component.setLayer(values.getLayer().intValue());
        }
        if (values.getPositionX() != null) {
            try {
                component.setPosition(values.getPositionX().floatValue(), component.getPositionY());
            } catch (RuntimeException invalid) {
                warnings.add("Invalid x position for '" + component.getId() + "'; using default");
            }
        }
        if (values.getPositionY() != null) {
            try {
                component.setPosition(component.getPositionX(), values.getPositionY().floatValue());
            } catch (RuntimeException invalid) {
                warnings.add("Invalid y position for '" + component.getId() + "'; using default");
            }
        }
        if (values.getScale() != null) {
            try {
                component.setScale(values.getScale().floatValue());
            } catch (RuntimeException invalid) {
                warnings.add("Invalid scale for '" + component.getId() + "'; using default");
            }
        }
        if (values.getOpacity() != null) {
            try {
                component.setOpacity(values.getOpacity().floatValue());
            } catch (RuntimeException invalid) {
                warnings.add("Invalid opacity for '" + component.getId() + "'; using default");
            }
        }
        if (values.getBackground() != null) {
            component.setBackgroundEnabled(values.getBackground().booleanValue());
        }
        if (values.getColor() != null) {
            component.setColor(values.getColor());
        }
        if (values.getEnabled() != null) {
            try {
                component.setEnabled(values.getEnabled().booleanValue());
            } catch (RuntimeException error) {
                warnings.add("Could not set visibility for HUD component '" + component.getId() + "': "
                        + safeMessage(error));
            }
        }
    }

    private static void setCrosshairGap(CrosshairHud crosshair, Float value, List<String> warnings) {
        if (value == null) {
            return;
        }
        try {
            crosshair.setGap(value.floatValue());
        } catch (RuntimeException invalid) {
            warnings.add("Invalid crosshair gap; using default");
        }
    }

    private static void setCrosshairLength(CrosshairHud crosshair, Float value, List<String> warnings) {
        if (value == null) {
            return;
        }
        try {
            crosshair.setLength(value.floatValue());
        } catch (RuntimeException invalid) {
            warnings.add("Invalid crosshair length; using default");
        }
    }

    private static void setCrosshairThickness(CrosshairHud crosshair, Float value, List<String> warnings) {
        if (value == null) {
            return;
        }
        try {
            crosshair.setThickness(value.floatValue());
        } catch (RuntimeException invalid) {
            warnings.add("Invalid crosshair thickness; using default");
        }
    }

    private static void setCrosshairDotSize(CrosshairHud crosshair, Float value, List<String> warnings) {
        if (value == null) {
            return;
        }
        try {
            crosshair.setDotSize(value.floatValue());
        } catch (RuntimeException invalid) {
            warnings.add("Invalid crosshair dot size; using default");
        }
    }

    private static void applyModules(ConfigSnapshot snapshot, ModuleManager moduleManager, List<String> warnings) {
        Set<String> matchedModules = new HashSet<String>();
        for (Module module : moduleManager.getModules()) {
            ConfigSnapshot.ModuleValues values = findIgnoreCase(snapshot.getModules(), module.getName());
            if (values == null) {
                continue;
            }
            matchedModules.add(module.getName().toLowerCase(Locale.ROOT));
            if (values.getKeyCode() != null) {
                try {
                    module.getKeybind().setKeyCode(values.getKeyCode().intValue());
                } catch (RuntimeException invalid) {
                    warnings.add("Invalid keybind for module '" + module.getName() + "'; using default");
                    try {
                        module.getKeybind().setKeyCode(module.getDefaultKeyCode());
                    } catch (RuntimeException ignored) {
                        // default key code was validated at construction
                    }
                }
            }
            for (Map.Entry<String, Object> entry : values.getSettings().entrySet()) {
                Setting<?> setting = module.getSetting(entry.getKey());
                if (setting == null) {
                    warnings.add("Ignoring unknown setting '" + module.getName() + "." + entry.getKey() + "'");
                    continue;
                }
                applySetting(setting, entry.getValue(), module.getName(), warnings);
            }
            // Unknown setting names are already reported while iterating entries.
            if (values.getEnabled() != null) {
                try {
                    module.setEnabled(values.getEnabled().booleanValue());
                } catch (RuntimeException error) {
                    warnings.add("Could not set enabled state for module '" + module.getName() + "': "
                            + safeMessage(error));
                }
            }
        }
        for (String key : snapshot.getModules().keySet()) {
            if (!matchedModules.contains(key.trim().toLowerCase(Locale.ROOT))) {
                warnings.add("Ignoring unknown module '" + key + "'");
            }
        }
    }

    private static void applySetting(Setting<?> setting, Object value, String moduleName, List<String> warnings) {
        String label = moduleName + "." + setting.getName();
        try {
            if (setting instanceof BooleanSetting) {
                if (value instanceof Boolean) {
                    ((BooleanSetting) setting).setValue((Boolean) value);
                } else {
                    setting.reset();
                    warnings.add("Invalid boolean for " + label + "; using default");
                }
            } else if (setting instanceof NumberSetting) {
                if (value instanceof Number) {
                    double number = ((Number) value).doubleValue();
                    ((NumberSetting) setting).setValue(Double.valueOf(number));
                } else {
                    setting.reset();
                    warnings.add("Invalid number for " + label + "; using default");
                }
            } else if (setting instanceof ModeSetting) {
                if (value instanceof String) {
                    ((ModeSetting) setting).setValue((String) value);
                } else {
                    setting.reset();
                    warnings.add("Invalid mode for " + label + "; using default");
                }
            } else if (setting instanceof ColorSetting) {
                RenderColor color = null;
                if (value instanceof RenderColor) {
                    color = (RenderColor) value;
                } else if (value instanceof String) {
                    color = ConfigCodec.parseColor((String) value);
                }
                if (color != null) {
                    ((ColorSetting) setting).setValue(color);
                } else {
                    setting.reset();
                    warnings.add("Invalid colour for " + label + "; using default");
                }
            } else {
                warnings.add("Unsupported setting type for " + label + "; keeping default");
            }
        } catch (RuntimeException invalid) {
            try {
                setting.reset();
            } catch (RuntimeException ignored) {
                // default value was validated by the setting constructor
            }
            warnings.add("Invalid value for " + label + "; using default");
        }
    }

    private static Object captureSetting(Setting<?> setting) {
        if (setting instanceof BooleanSetting) {
            return ((BooleanSetting) setting).getValue();
        }
        if (setting instanceof NumberSetting) {
            return ((NumberSetting) setting).getValue();
        }
        if (setting instanceof ModeSetting) {
            return ((ModeSetting) setting).getValue();
        }
        if (setting instanceof ColorSetting) {
            return ((ColorSetting) setting).getValue();
        }
        // Unknown setting subclasses are ignored until the codec supports them.
        return null;
    }

    private static <T> T findIgnoreCase(Map<String, T> map, String key) {
        if (key == null || map.isEmpty()) {
            return null;
        }
        T exact = map.get(key);
        if (exact != null) {
            return exact;
        }
        for (Map.Entry<String, T> entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getKey().trim().equalsIgnoreCase(key.trim())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }
}

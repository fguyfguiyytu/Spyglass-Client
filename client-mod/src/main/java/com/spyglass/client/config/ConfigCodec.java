package com.spyglass.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.render.RenderColor;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Versioned JSON codec for Spyglass Client configuration files.
 *
 * <p>Uses only Gson 2.2.4 APIs available in the Minecraft 1.8.9 runtime. Every
 * field is validated independently: a missing or invalid field is recorded as
 * absent so the live object falls back to its constructor default, while
 * unknown fields are ignored for forward compatibility.</p>
 */
public final class ConfigCodec {
    public static final String CLIENT_ID = "spyglassclient";
    public static final String PRESET_FORMAT = "spyglass-config";
    public static final String STATE_FORMAT = "spyglass-config-state";
    public static final String KIND_PRESET = "preset";
    public static final String KIND_STATE = "state";
    public static final int CURRENT_FORMAT_VERSION = ConfigSnapshot.CURRENT_FORMAT_VERSION;
    public static final int MAX_DISPLAY_NAME_LENGTH = 64;
    public static final int MAX_PRESET_ID_LENGTH = 40;

    private static final Pattern PRESET_ID = Pattern.compile("[a-z][a-z0-9_-]{0,39}");
    private static final Pattern SLUG_SEPARATORS = Pattern.compile("[^a-z0-9]+");
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();
    private static final String[] CROSSHAIR_STYLES = {"CROSS", "DOT", "CROSS_DOT"};

    private ConfigCodec() {
    }

    public static String encodePreset(String id, String displayName, long createdAt, long updatedAt,
                                      ConfigSnapshot snapshot) {
        requireValidId(id);
        if (snapshot == null) {
            throw new IllegalArgumentException("Snapshot must not be null");
        }
        JsonObject root = new JsonObject();
        root.addProperty("format", PRESET_FORMAT);
        root.addProperty("formatVersion", CURRENT_FORMAT_VERSION);
        root.addProperty("client", CLIENT_ID);
        root.addProperty("kind", KIND_PRESET);
        root.addProperty("id", id);
        root.addProperty("name", sanitizeDisplayName(displayName, id));
        root.addProperty("createdAt", createdAt);
        root.addProperty("updatedAt", updatedAt);

        JsonObject modules = new JsonObject();
        for (Map.Entry<String, ConfigSnapshot.ModuleValues> entry : snapshot.getModules().entrySet()) {
            ConfigSnapshot.ModuleValues values = entry.getValue();
            JsonObject module = new JsonObject();
            if (values.getEnabled() != null) {
                module.addProperty("enabled", values.getEnabled().booleanValue());
            }
            if (values.getKeyCode() != null) {
                module.addProperty("keybind", values.getKeyCode().intValue());
            }
            JsonObject settings = new JsonObject();
            for (Map.Entry<String, Object> setting : values.getSettings().entrySet()) {
                Object value = setting.getValue();
                if (value == null) {
                    continue;
                }
                if (value instanceof Boolean) {
                    settings.addProperty(setting.getKey(), (Boolean) value);
                } else if (value instanceof Number) {
                    double number = ((Number) value).doubleValue();
                    if (!Double.isNaN(number) && !Double.isInfinite(number)) {
                        settings.addProperty(setting.getKey(), Double.valueOf(number));
                    }
                } else if (value instanceof RenderColor) {
                    settings.addProperty(setting.getKey(), ((RenderColor) value).toString());
                } else {
                    settings.addProperty(setting.getKey(), String.valueOf(value));
                }
            }
            module.add("settings", settings);
            modules.add(entry.getKey(), module);
        }
        root.add("modules", modules);

        JsonObject hud = new JsonObject();
        JsonObject components = new JsonObject();
        for (Map.Entry<String, ConfigSnapshot.HudValues> entry : snapshot.getHuds().entrySet()) {
            ConfigSnapshot.HudValues values = entry.getValue();
            JsonObject component = new JsonObject();
            if (values.getEnabled() != null) {
                component.addProperty("enabled", values.getEnabled().booleanValue());
            }
            if (values.getPositionX() != null) {
                component.addProperty("x", values.getPositionX().floatValue());
            }
            if (values.getPositionY() != null) {
                component.addProperty("y", values.getPositionY().floatValue());
            }
            if (values.getScale() != null) {
                component.addProperty("scale", values.getScale().floatValue());
            }
            if (values.getOpacity() != null) {
                component.addProperty("opacity", values.getOpacity().floatValue());
            }
            if (values.getBackground() != null) {
                component.addProperty("background", values.getBackground().booleanValue());
            }
            if (values.getColor() != null) {
                component.addProperty("color", values.getColor().toString());
            }
            if (values.getCrosshairStyle() != null) {
                component.addProperty("style", values.getCrosshairStyle());
            }
            if (values.getCrosshairGap() != null) {
                component.addProperty("gap", values.getCrosshairGap().floatValue());
            }
            if (values.getCrosshairLength() != null) {
                component.addProperty("length", values.getCrosshairLength().floatValue());
            }
            if (values.getCrosshairThickness() != null) {
                component.addProperty("thickness", values.getCrosshairThickness().floatValue());
            }
            if (values.getCrosshairDotSize() != null) {
                component.addProperty("dotSize", values.getCrosshairDotSize().floatValue());
            }
            if (values.getCrosshairOutline() != null) {
                component.addProperty("outline", values.getCrosshairOutline().booleanValue());
            }
            if (values.getLocked() != null) {
                component.addProperty("locked", values.getLocked().booleanValue());
            }
            if (values.getLayer() != null) {
                component.addProperty("layer", values.getLayer().intValue());
            }
            if (values.getTargetShowName() != null) {
                component.addProperty("showName", values.getTargetShowName().booleanValue());
            }
            if (values.getTargetShowHealth() != null) {
                component.addProperty("showHealth", values.getTargetShowHealth().booleanValue());
            }
            if (values.getTargetShowDistance() != null) {
                component.addProperty("showDistance", values.getTargetShowDistance().booleanValue());
            }
            if (values.getTargetShowArmor() != null) {
                component.addProperty("showArmor", values.getTargetShowArmor().booleanValue());
            }
            if (values.getTargetShowPlayerHead() != null) {
                component.addProperty("showPlayerHead", values.getTargetShowPlayerHead().booleanValue());
            }
            if (values.getTargetHealthAnimation() != null) {
                component.addProperty("healthAnimation", values.getTargetHealthAnimation().booleanValue());
            }
            components.add(entry.getKey(), component);
        }
        hud.add("components", components);
        root.add("hud", hud);
        return GSON.toJson(root);
    }

    public static String encodeState(String activePresetId, String activePresetName, long updatedAt) {
        requireValidId(activePresetId);
        JsonObject root = new JsonObject();
        root.addProperty("format", STATE_FORMAT);
        root.addProperty("formatVersion", CURRENT_FORMAT_VERSION);
        root.addProperty("client", CLIENT_ID);
        root.addProperty("kind", KIND_STATE);
        root.addProperty("activePreset", activePresetId);
        root.addProperty("activeName", sanitizeDisplayName(activePresetName, activePresetId));
        root.addProperty("updatedAt", updatedAt);
        return GSON.toJson(root);
    }

    /**
     * Decodes a preset with a strict ownership/format header and per-field fallback.
     */
    public static DecodedPreset decodePreset(String json, String expectedId, long fallbackUpdatedAt)
            throws ConfigFormatException {
        requireValidId(expectedId);
        List<String> warnings = new ArrayList<String>();
        JsonObject root = parseRoot(json);
        validateHeader(root, KIND_PRESET, warnings);

        String rawId = optionalString(root, "id", warnings, "preset id");
        if (rawId != null && !rawId.trim().equals(expectedId)) {
            warnings.add("Preset id '" + rawId + "' does not match filename id '" + expectedId
                    + "'; using filename id");
        }
        String name = sanitizeDisplayName(optionalString(root, "name", warnings, "preset name"), expectedId);
        long createdAt = optionalLong(root, "createdAt", 0L, warnings);
        long updatedAt = optionalLong(root, "updatedAt",
                fallbackUpdatedAt > 0L ? fallbackUpdatedAt : createdAt, warnings);
        Map<String, ConfigSnapshot.ModuleValues> modules = decodeModules(root, warnings);
        Map<String, ConfigSnapshot.HudValues> huds = decodeHuds(root, warnings);
        ConfigPresetInfo info = new ConfigPresetInfo(expectedId, name, createdAt, updatedAt);
        return new DecodedPreset(info, new ConfigSnapshot(modules, huds), warnings);
    }

    public static DecodedState decodeState(String json) throws ConfigFormatException {
        List<String> warnings = new ArrayList<String>();
        JsonObject root = parseRoot(json);
        validateHeader(root, KIND_STATE, warnings);
        String activePreset = optionalString(root, "activePreset", warnings, "activePreset");
        if (activePreset == null || !isValidPresetId(activePreset.trim())) {
            throw new ConfigFormatException("State file has an invalid or missing activePreset id");
        }
        activePreset = activePreset.trim();
        String activeName = sanitizeDisplayName(optionalString(root, "activeName", warnings, "activeName"), activePreset);
        long updatedAt = optionalLong(root, "updatedAt", 0L, warnings);
        return new DecodedState(activePreset, activeName, updatedAt, warnings);
    }

    /**
     * Checks whether a file carries our supported format/kind header. Unknown
     * files, corrupt JSON and newer unsupported format versions return false.
     */
    public static boolean isOwnedByKind(String json, String expectedKind) {
        try {
            JsonObject root = parseRoot(json);
            validateHeader(root, expectedKind, new ArrayList<String>());
            return true;
        } catch (ConfigFormatException invalid) {
            return false;
        }
    }

    public static boolean isValidPresetId(String id) {
        return id != null && PRESET_ID.matcher(id).matches();
    }

    /**
     * Generates a safe lower-case ASCII file id from a display name.
     */
    public static String slugify(String displayName) {
        if (displayName == null) {
            return "preset";
        }
        String lower = displayName.trim().toLowerCase(Locale.ROOT);
        String slug = SLUG_SEPARATORS.matcher(lower).replaceAll("-");
        while (slug.startsWith("-")) {
            slug = slug.substring(1);
        }
        while (slug.endsWith("-")) {
            slug = slug.substring(0, slug.length() - 1);
        }
        if (slug.isEmpty()) {
            slug = "preset";
        }
        if (!Character.isLetter(slug.charAt(0)) || slug.charAt(0) > 'z') {
            slug = "p-" + slug;
        }
        int maxBase = MAX_PRESET_ID_LENGTH - 4;
        if (slug.length() > maxBase) {
            slug = slug.substring(0, maxBase);
        }
        while (slug.endsWith("-")) {
            slug = slug.substring(0, slug.length() - 1);
        }
        return slug;
    }

    public static String sanitizeDisplayName(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }
        StringBuilder clean = new StringBuilder();
        String trimmed = raw.trim();
        for (int index = 0; index < trimmed.length() && clean.length() < MAX_DISPLAY_NAME_LENGTH; index++) {
            char character = trimmed.charAt(index);
            if (character >= 32 && character != 127) {
                clean.append(character);
            }
        }
        String result = clean.toString().trim();
        return result.isEmpty() ? fallback : result;
    }

    /**
     * Parses {@code #RRGGBBAA} or {@code #RRGGBB} (alpha=FF). Returns null on invalid input.
     */
    public static RenderColor parseColor(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.startsWith("#")) {
            value = value.substring(1);
        }
        if (value.length() == 6) {
            value = value + "FF";
        }
        if (value.length() != 8) {
            return null;
        }
        for (int index = 0; index < 8; index++) {
            char character = value.charAt(index);
            boolean hex = (character >= '0' && character <= '9')
                    || (character >= 'a' && character <= 'f')
                    || (character >= 'A' && character <= 'F');
            if (!hex) {
                return null;
            }
        }
        int red = Integer.parseInt(value.substring(0, 2), 16);
        int green = Integer.parseInt(value.substring(2, 4), 16);
        int blue = Integer.parseInt(value.substring(4, 6), 16);
        int alpha = Integer.parseInt(value.substring(6, 8), 16);
        return RenderColor.rgba(red, green, blue, alpha);
    }

    private static JsonObject parseRoot(String json) throws ConfigFormatException {
        if (json == null || json.trim().isEmpty()) {
            throw new ConfigFormatException("Config file is empty");
        }
        final JsonElement element;
        try {
            element = new JsonParser().parse(json);
        } catch (RuntimeException error) {
            throw new ConfigFormatException("Malformed JSON: " + safeMessage(error));
        }
        if (element == null || !element.isJsonObject()) {
            throw new ConfigFormatException("Config root must be a JSON object");
        }
        return element.getAsJsonObject();
    }

    private static void validateHeader(JsonObject root, String expectedKind, List<String> warnings)
            throws ConfigFormatException {
        String format = strictString(root, "format");
        if (!PRESET_FORMAT.equals(format) && !STATE_FORMAT.equals(format)) {
            throw new ConfigFormatException("Not a Spyglass Client configuration file (missing format marker)");
        }
        if (!CLIENT_ID.equals(strictString(root, "client"))) {
            throw new ConfigFormatException("Configuration client marker does not match spyglassclient");
        }
        String kind = strictString(root, "kind");
        if (!expectedKind.equals(kind)) {
            throw new ConfigFormatException("Expected config kind '" + expectedKind + "', found '" + kind + "'");
        }
        if ((KIND_PRESET.equals(expectedKind) && !PRESET_FORMAT.equals(format))
                || (KIND_STATE.equals(expectedKind) && !STATE_FORMAT.equals(format))) {
            throw new ConfigFormatException("Config format and kind markers are inconsistent");
        }
        JsonElement versionElement = root.get("formatVersion");
        if (versionElement == null) {
            versionElement = root.get("schemaVersion");
        }
        int version = CURRENT_FORMAT_VERSION;
        if (versionElement == null) {
            if (warnings != null) {
                warnings.add("formatVersion is missing; assuming legacy formatVersion 1");
            }
        } else if (versionElement.isJsonPrimitive() && versionElement.getAsJsonPrimitive().isNumber()) {
            try {
                double rawVersion = versionElement.getAsDouble();
                if (Double.isNaN(rawVersion) || Double.isInfinite(rawVersion) || rawVersion != Math.rint(rawVersion)) {
                    throw new ConfigFormatException("formatVersion must be an integer");
                }
                long parsed = versionElement.getAsLong();
                if (parsed < 1L) {
                    throw new ConfigFormatException("formatVersion must be positive");
                }
                if (parsed > CURRENT_FORMAT_VERSION) {
                    throw new ConfigFormatException("Unsupported newer config formatVersion " + parsed
                            + " (this client supports up to " + CURRENT_FORMAT_VERSION + ")");
                }
                version = (int) parsed;
            } catch (ConfigFormatException error) {
                throw error;
            } catch (RuntimeException error) {
                throw new ConfigFormatException("Invalid formatVersion: " + safeMessage(error));
            }
        } else {
            throw new ConfigFormatException("formatVersion must be a number");
        }
        if (version < CURRENT_FORMAT_VERSION && warnings != null) {
            warnings.add("Loading older formatVersion " + version + " using backward-compatible defaults");
        }
    }

    private static Map<String, ConfigSnapshot.ModuleValues> decodeModules(JsonObject root, List<String> warnings) {
        Map<String, ConfigSnapshot.ModuleValues> result = new LinkedHashMap<String, ConfigSnapshot.ModuleValues>();
        JsonElement modulesElement = root.get("modules");
        if (modulesElement == null || modulesElement.isJsonNull()) {
            return result;
        }
        if (!modulesElement.isJsonObject()) {
            warnings.add("Field 'modules' is not an object; using default module state");
            return result;
        }
        for (Map.Entry<String, JsonElement> entry : modulesElement.getAsJsonObject().entrySet()) {
            String moduleName = entry.getKey() == null ? "" : entry.getKey().trim();
            if (moduleName.isEmpty()) {
                warnings.add("Ignoring module with blank name");
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                warnings.add("Module '" + moduleName + "' is not an object; using defaults");
                continue;
            }
            JsonObject module = entry.getValue().getAsJsonObject();
            Boolean enabled = optionalBoolean(module, "enabled", warnings, moduleName + ".enabled");
            Integer keyCode = readKeyCode(module, warnings, moduleName);
            Map<String, Object> settings = new LinkedHashMap<String, Object>();
            JsonElement settingsElement = module.get("settings");
            if (settingsElement != null && !settingsElement.isJsonNull()) {
                if (!settingsElement.isJsonObject()) {
                    warnings.add("Module '" + moduleName + "'.settings is not an object; using defaults");
                } else {
                    for (Map.Entry<String, JsonElement> settingEntry : settingsElement.getAsJsonObject().entrySet()) {
                        String settingName = settingEntry.getKey() == null ? "" : settingEntry.getKey().trim();
                        if (settingName.isEmpty()) {
                            warnings.add("Ignoring blank setting name in module '" + moduleName + "'");
                            continue;
                        }
                        Object value = decodeSettingValue(settingEntry.getValue());
                        if (value != null) {
                            settings.put(settingName, value);
                        } else {
                            warnings.add("Invalid value for " + moduleName + "." + settingName + "; using default");
                        }
                    }
                }
            }
            result.put(moduleName, ConfigSnapshot.ModuleValues.builder()
                    .enabled(enabled)
                    .keyCode(keyCode)
                    .settings(settings)
                    .build());
        }
        return result;
    }

    private static Object decodeSettingValue(JsonElement element) {
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return Boolean.valueOf(primitive.getAsBoolean());
        }
        if (primitive.isNumber()) {
            try {
                double value = primitive.getAsDouble();
                return Double.isNaN(value) || Double.isInfinite(value) ? null : Double.valueOf(value);
            } catch (RuntimeException invalid) {
                return null;
            }
        }
        if (primitive.isString()) {
            String value = primitive.getAsString();
            return value.length() <= 256 ? value : null;
        }
        return null;
    }

    private static Integer readKeyCode(JsonObject module, List<String> warnings, String moduleName) {
        JsonElement element = module.get("keybind");
        if (element == null) {
            element = module.get("keyCode");
        }
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                try {
                    double raw = primitive.getAsDouble();
                    if (!Double.isNaN(raw) && !Double.isInfinite(raw) && raw == Math.rint(raw)
                            && raw >= 0.0D && raw <= 255.0D) {
                        return Integer.valueOf((int) raw);
                    }
                } catch (RuntimeException invalidNumber) {
                    // fall through to warning
                }
            } else if (primitive.isString()) {
                String name = primitive.getAsString().trim();
                if (name.equalsIgnoreCase("NONE")) {
                    return Integer.valueOf(0);
                }
                try {
                    int numeric = Integer.parseInt(name);
                    if (numeric >= 0 && numeric <= 255) {
                        return Integer.valueOf(numeric);
                    }
                } catch (NumberFormatException ignored) {
                    // not numeric - try a key name
                }
                int keyIndex = Keyboard.getKeyIndex(name.toUpperCase(Locale.ROOT));
                if (keyIndex > 0) {
                    return Integer.valueOf(keyIndex);
                }
            }
        }
        warnings.add("Invalid keybind for " + moduleName + "; using module default");
        return null;
    }

    private static Map<String, ConfigSnapshot.HudValues> decodeHuds(JsonObject root, List<String> warnings) {
        Map<String, ConfigSnapshot.HudValues> result = new LinkedHashMap<String, ConfigSnapshot.HudValues>();
        JsonElement hudElement = root.get("hud");
        if (hudElement == null || hudElement.isJsonNull()) {
            return result;
        }
        if (!hudElement.isJsonObject()) {
            warnings.add("Field 'hud' is not an object; using default HUD layout");
            return result;
        }
        JsonObject hudObject = hudElement.getAsJsonObject();
        JsonObject componentsObject = hudObject;
        JsonElement componentsElement = hudObject.get("components");
        if (componentsElement != null) {
            if (componentsElement.isJsonObject()) {
                componentsObject = componentsElement.getAsJsonObject();
            } else if (!componentsElement.isJsonNull()) {
                warnings.add("Field 'hud.components' is not an object; using default HUD layout");
                return result;
            }
        }
        for (Map.Entry<String, JsonElement> entry : componentsObject.entrySet()) {
            if ("components".equals(entry.getKey()) && componentsObject == hudObject) {
                continue;
            }
            String componentId = entry.getKey() == null ? "" : entry.getKey().trim().toLowerCase(Locale.ROOT);
            if (componentId.isEmpty()) {
                continue;
            }
            if (!entry.getValue().isJsonObject()) {
                warnings.add("HUD component '" + componentId + "' is not an object; using defaults");
                continue;
            }
            JsonObject component = entry.getValue().getAsJsonObject();
            String label = "hud." + componentId;
            ConfigSnapshot.HudValues.Builder builder = ConfigSnapshot.HudValues.builder()
                    .enabled(optionalBoolean(component, "enabled", warnings, label + ".enabled"))
                    .positionX(readFloat(component, new String[]{"x", "positionX", "posX"}, 0.0D, 1.0D,
                            label + ".x", warnings))
                    .positionY(readFloat(component, new String[]{"y", "positionY", "posY"}, 0.0D, 1.0D,
                            label + ".y", warnings))
                    .scale(readFloat(component, new String[]{"scale"}, 0.0001D, 16.0D, label + ".scale", warnings))
                    .opacity(readFloat(component, new String[]{"opacity"}, 0.0D, 1.0D, label + ".opacity", warnings))
                    .background(optionalBoolean(component, new String[]{"background", "backgroundEnabled"},
                            warnings, label + ".background"))
                    .color(readColor(component, warnings, label + ".color"))
                    .crosshairStyle(readCrosshairStyle(component, warnings, label + ".style"))
                    .crosshairGap(readFloat(component, new String[]{"gap"}, 0.0D, CrosshairHud.MAX_GAP,
                            label + ".gap", warnings))
                    .crosshairLength(readFloat(component, new String[]{"length"}, 1.0D, CrosshairHud.MAX_LENGTH,
                            label + ".length", warnings))
                    .crosshairThickness(readFloat(component, new String[]{"thickness"}, 0.5D, CrosshairHud.MAX_THICKNESS,
                            label + ".thickness", warnings))
                    .crosshairDotSize(readFloat(component, new String[]{"dotSize"}, 1.0D, CrosshairHud.MAX_DOT,
                            label + ".dotSize", warnings))
                    .crosshairOutline(optionalBoolean(component, new String[]{"outline"}, warnings, label + ".outline"))
                    .locked(optionalBoolean(component, new String[]{"locked"}, warnings, label + ".locked"))
                    .layer(optionalInteger(component, "layer", -1024, 1024, warnings, label + ".layer"))
                    .targetShowName(optionalBoolean(component, new String[]{"showName"}, warnings, label + ".showName"))
                    .targetShowHealth(optionalBoolean(component, new String[]{"showHealth"}, warnings, label + ".showHealth"))
                    .targetShowDistance(optionalBoolean(component, new String[]{"showDistance"}, warnings, label + ".showDistance"))
                    .targetShowArmor(optionalBoolean(component, new String[]{"showArmor"}, warnings, label + ".showArmor"))
                    .targetShowPlayerHead(optionalBoolean(component, new String[]{"showPlayerHead"}, warnings, label + ".showPlayerHead"))
                    .targetHealthAnimation(optionalBoolean(component, new String[]{"healthAnimation"}, warnings, label + ".healthAnimation"));
            result.put(componentId, builder.build());
        }
        return result;
    }

    private static String readCrosshairStyle(JsonObject component, List<String> warnings, String label) {
        JsonElement element = component.get("style");
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            String value = element.getAsString().trim().toUpperCase(Locale.ROOT);
            for (String allowed : CROSSHAIR_STYLES) {
                if (allowed.equals(value)) {
                    return value;
                }
            }
        }
        warnings.add("Invalid " + label + "; using default crosshair style");
        return null;
    }

    private static RenderColor readColor(JsonObject object, List<String> warnings, String label) {
        JsonElement element = object.get("color");
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isString()) {
                RenderColor parsed = parseColor(primitive.getAsString());
                if (parsed != null) {
                    return parsed;
                }
            } else if (primitive.isNumber()) {
                try {
                    double raw = primitive.getAsDouble();
                    if (!Double.isNaN(raw) && !Double.isInfinite(raw) && raw == Math.rint(raw)) {
                        long longValue = primitive.getAsLong();
                        if (longValue >= 0L && longValue <= 0xFFFFFFFFL) {
                            return RenderColor.fromArgb((int) longValue);
                        }
                    }
                } catch (RuntimeException ignored) {
                    // warning below
                }
            }
        }
        warnings.add("Invalid " + label + "; using default colour");
        return null;
    }

    private static Boolean optionalBoolean(JsonObject object, String key, List<String> warnings, String label) {
        return optionalBoolean(object, new String[]{key}, warnings, label);
    }

    private static Boolean optionalBoolean(JsonObject object, String[] keys, List<String> warnings, String label) {
        JsonElement element = firstPresent(object, keys);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
            return Boolean.valueOf(element.getAsBoolean());
        }
        warnings.add("Invalid boolean " + label + "; using default");
        return null;
    }

    private static Integer optionalInteger(JsonObject object, String key, int min, int max,
                                           List<String> warnings, String label) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        try {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
                throw new NumberFormatException("not a number");
            }
            double value = element.getAsDouble();
            if (Double.isNaN(value) || Double.isInfinite(value) || value != Math.rint(value)
                    || value < min || value > max) {
                throw new NumberFormatException("out of range");
            }
            return Integer.valueOf((int) value);
        } catch (RuntimeException invalid) {
            warnings.add("Invalid " + label + "; using default");
            return null;
        }
    }

    private static Float readFloat(JsonObject object, String[] keys, double min, double max,
                                   String label, List<String> warnings) {
        boolean sawValue = false;
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element == null || element.isJsonNull()) {
                continue;
            }
            sawValue = true;
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
                try {
                    double raw = element.getAsDouble();
                    float asFloat = (float) raw;
                    if (!Double.isNaN(raw) && !Double.isInfinite(raw) && !Float.isNaN(asFloat)
                            && !Float.isInfinite(asFloat) && raw >= min && raw <= max) {
                        return Float.valueOf(asFloat);
                    }
                } catch (RuntimeException ignored) {
                    // fall through to warning/next alias
                }
            }
        }
        if (sawValue) {
            warnings.add("Invalid number " + label + "; using default");
        }
        return null;
    }

    private static String optionalString(JsonObject object, String key, List<String> warnings, String label) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return element.getAsString();
        }
        warnings.add("Invalid string " + label + "; using default");
        return null;
    }

    private static long optionalLong(JsonObject object, String key, long fallback, List<String> warnings) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) {
            return fallback;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            try {
                double raw = element.getAsDouble();
                if (!Double.isNaN(raw) && !Double.isInfinite(raw) && raw == Math.rint(raw) && raw >= 0.0D) {
                    return element.getAsLong();
                }
            } catch (RuntimeException ignored) {
                // warning below
            }
        }
        warnings.add("Invalid number " + key + "; using default");
        return fallback;
    }

    private static JsonElement firstPresent(JsonObject object, String[] keys) {
        for (String key : keys) {
            JsonElement element = object.get(key);
            if (element != null && !element.isJsonNull()) {
                return element;
            }
        }
        return null;
    }

    private static String strictString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        return element.getAsString();
    }

    private static void requireValidId(String id) {
        if (!isValidPresetId(id)) {
            throw new IllegalArgumentException("Invalid configuration preset id: " + id);
        }
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }

    public static final class DecodedPreset {
        private final ConfigPresetInfo info;
        private final ConfigSnapshot snapshot;
        private final List<String> warnings;

        private DecodedPreset(ConfigPresetInfo info, ConfigSnapshot snapshot, List<String> warnings) {
            this.info = info;
            this.snapshot = snapshot;
            this.warnings = warnings;
        }

        public ConfigPresetInfo getInfo() {
            return info;
        }

        public ConfigSnapshot getSnapshot() {
            return snapshot;
        }

        public List<String> getWarnings() {
            return warnings;
        }
    }

    public static final class DecodedState {
        private final String activePresetId;
        private final String activePresetName;
        private final long updatedAt;
        private final List<String> warnings;

        private DecodedState(String activePresetId, String activePresetName, long updatedAt, List<String> warnings) {
            this.activePresetId = activePresetId;
            this.activePresetName = activePresetName;
            this.updatedAt = updatedAt;
            this.warnings = warnings;
        }

        public String getActivePresetId() {
            return activePresetId;
        }

        public String getActivePresetName() {
            return activePresetName;
        }

        public long getUpdatedAt() {
            return updatedAt;
        }

        public List<String> getWarnings() {
            return warnings;
        }
    }

    /**
     * Checked exception used when a configuration file is not valid/owned/readable.
     */
    public static final class ConfigFormatException extends Exception {
        public ConfigFormatException(String message) {
            super(message);
        }

        public ConfigFormatException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

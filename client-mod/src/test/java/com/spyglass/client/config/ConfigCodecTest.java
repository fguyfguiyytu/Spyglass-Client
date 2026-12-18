package com.spyglass.client.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ConfigCodecTest {
    @Test
    public void presetRoundTripsAllSupportedState() throws Exception {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(7.5D));
        fixture.main.mode.setValue("Gamma");
        RenderColor custom = RenderColor.rgba(10, 20, 30, 128);
        fixture.main.accent.setValue(custom);
        fixture.main.getKeybind().setKeyCode(35);
        fixture.secondary.setEnabled(true);
        fixture.secondary.getKeybind().setKeyCode(0);

        fixture.hud.setEnabled(false);
        fixture.hud.setPosition(0.12F, 0.86F);
        fixture.hud.setScale(1.5F);
        fixture.hud.setOpacity(0.7F);
        fixture.hud.setBackgroundEnabled(false);
        fixture.hud.setColor(RenderColor.rgb(4, 5, 6));
        fixture.crosshair.setStyle(com.spyglass.client.hud.components.CrosshairHud.CrosshairStyle.DOT);
        fixture.crosshair.setGap(5.0F);
        fixture.crosshair.setLength(8.0F);
        fixture.crosshair.setThickness(2.0F);
        fixture.crosshair.setDotSize(4.0F);
        fixture.crosshair.setOutline(false);
        fixture.crosshair.setColor(RenderColor.rgba(250, 240, 230, 200));

        ConfigSnapshot snapshot = ConfigBindings.capture(fixture.modules, fixture.huds);
        String json = ConfigCodec.encodePreset("pvp", "PvP Preset", 100L, 200L, snapshot);

        JsonObject root = new JsonParser().parse(json).getAsJsonObject();
        assertEquals("spyglass-config", root.get("format").getAsString());
        assertEquals(1, root.get("formatVersion").getAsInt());
        assertEquals("spyglassclient", root.get("client").getAsString());
        assertEquals("preset", root.get("kind").getAsString());
        assertEquals("pvp", root.get("id").getAsString());
        assertEquals("PvP Preset", root.get("name").getAsString());
        assertEquals(100L, root.get("createdAt").getAsLong());
        assertEquals(200L, root.get("updatedAt").getAsLong());
        JsonObject mainJson = root.getAsJsonObject("modules").getAsJsonObject("Main Module");
        assertTrue(mainJson.get("enabled").getAsBoolean());
        assertEquals(35, mainJson.get("keybind").getAsInt());
        assertEquals("#0A141E80", mainJson.getAsJsonObject("settings").get("Accent").getAsString());
        JsonObject crossJson = root.getAsJsonObject("hud").getAsJsonObject("components").getAsJsonObject("crosshair");
        assertEquals("DOT", crossJson.get("style").getAsString());
        assertEquals(2.0F, crossJson.get("thickness").getAsFloat(), 0.00001F);
        assertFalse(crossJson.get("outline").getAsBoolean());
        assertTrue(ConfigCodec.isOwnedByKind(json, ConfigCodec.KIND_PRESET));

        ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(json, "pvp", 0L);
        assertEquals("pvp", decoded.getInfo().getId());
        assertEquals("PvP Preset", decoded.getInfo().getDisplayName());
        assertEquals(100L, decoded.getInfo().getCreatedAt());
        assertEquals(200L, decoded.getInfo().getUpdatedAt());
        ConfigSnapshot restored = decoded.getSnapshot();
        ConfigSnapshot.ModuleValues main = restored.getModules().get("Main Module");
        assertNotNull(main);
        assertEquals(Boolean.TRUE, main.getEnabled());
        assertEquals(Integer.valueOf(35), main.getKeyCode());
        assertEquals(Boolean.FALSE, main.getSettings().get("Flag"));
        assertEquals(Double.valueOf(7.5D), main.getSettings().get("Amount"));
        assertEquals("Gamma", main.getSettings().get("Mode"));
        assertEquals(custom, ConfigCodec.parseColor((String) main.getSettings().get("Accent")));
        assertEquals(Integer.valueOf(0), restored.getModules().get("Second Module").getKeyCode());

        ConfigSnapshot.HudValues hud = restored.getHuds().get("testhud");
        assertEquals(Boolean.FALSE, hud.getEnabled());
        assertEquals(Float.valueOf(0.12F), hud.getPositionX());
        assertEquals(Float.valueOf(0.86F), hud.getPositionY());
        assertEquals(Float.valueOf(1.5F), hud.getScale());
        assertEquals(Float.valueOf(0.7F), hud.getOpacity());
        assertEquals(Boolean.FALSE, hud.getBackground());
        assertEquals(RenderColor.rgb(4, 5, 6), hud.getColor());
        ConfigSnapshot.HudValues cross = restored.getHuds().get("crosshair");
        assertEquals("DOT", cross.getCrosshairStyle());
        assertEquals(Float.valueOf(5.0F), cross.getCrosshairGap());
        assertEquals(Float.valueOf(8.0F), cross.getCrosshairLength());
        assertEquals(Float.valueOf(2.0F), cross.getCrosshairThickness());
        assertEquals(Float.valueOf(4.0F), cross.getCrosshairDotSize());
        assertEquals(Boolean.FALSE, cross.getCrosshairOutline());
        assertEquals(RenderColor.rgba(250, 240, 230, 200), cross.getColor());
        assertTrue(decoded.getWarnings().isEmpty());
    }

    @Test
    public void stateRoundTripsAndRejectsUnsafeOrMalformedValues() throws Exception {
        String json = ConfigCodec.encodeState("combat-loadout", "Combat Loadout", 12345L);
        ConfigCodec.DecodedState state = ConfigCodec.decodeState(json);
        assertEquals("combat-loadout", state.getActivePresetId());
        assertEquals("Combat Loadout", state.getActivePresetName());
        assertEquals(12345L, state.getUpdatedAt());
        assertTrue(ConfigCodec.isOwnedByKind(json, ConfigCodec.KIND_STATE));
        assertFalse(ConfigCodec.isOwnedByKind(json, ConfigCodec.KIND_PRESET));

        String traversal = "{\"format\":\"spyglass-config-state\",\"formatVersion\":1,\"client\":\"spyglassclient\","
                + "\"kind\":\"state\",\"activePreset\":\"../outside\"}";
        assertThrows(ConfigCodec.ConfigFormatException.class, () -> ConfigCodec.decodeState(traversal));
        assertThrows(IllegalArgumentException.class, () -> ConfigCodec.encodeState("../outside", "x", 1L));
        assertThrows(ConfigCodec.ConfigFormatException.class, () -> ConfigCodec.decodeState("{broken"));
        assertThrows(ConfigCodec.ConfigFormatException.class, () -> ConfigCodec.decodeState("[]"));
        assertThrows(ConfigCodec.ConfigFormatException.class, () -> ConfigCodec.decodeState("   "));
    }

    @Test
    public void corruptOrUnrelatedFilesAreNeverTreatedAsOwned() {
        assertFalse(ConfigCodec.isOwnedByKind("not json", ConfigCodec.KIND_PRESET));
        assertFalse(ConfigCodec.isOwnedByKind("{\"hello\":\"user data\"}", ConfigCodec.KIND_PRESET));
        assertFalse(ConfigCodec.isOwnedByKind("{\"format\":\"other-app\",\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"formatVersion\":1}", ConfigCodec.KIND_PRESET));
        assertFalse(ConfigCodec.isOwnedByKind("{\"format\":\"spyglass-config\",\"client\":\"other\","
                + "\"kind\":\"preset\",\"formatVersion\":1}", ConfigCodec.KIND_PRESET));
        assertFalse(ConfigCodec.isOwnedByKind("{\"format\":\"spyglass-config\",\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"formatVersion\":99}", ConfigCodec.KIND_PRESET));
        assertFalse(ConfigCodec.isOwnedByKind("{\"format\":\"spyglass-config\",\"client\":\"spyglassclient\","
                + "\"kind\":\"state\",\"formatVersion\":1}", ConfigCodec.KIND_PRESET));
    }

    @Test
    public void newerFormatAndMissingIdentityAreRejectedSafely() {
        String newer = "{\"format\":\"spyglass-config\",\"formatVersion\":2,\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"id\":\"future\",\"modules\":{},\"hud\":{}}";
        ConfigCodec.ConfigFormatException error = assertThrows(ConfigCodec.ConfigFormatException.class,
                () -> ConfigCodec.decodePreset(newer, "future", 0L));
        assertTrue(error.getMessage().contains("Unsupported newer"));

        String unknown = "{\"foo\":1,\"name\":\"Mine\"}";
        assertThrows(ConfigCodec.ConfigFormatException.class, () -> ConfigCodec.decodePreset(unknown, "unknown", 0L));
    }

    @Test
    public void missingVersionAndFieldsFallBackWithoutThrowing() throws Exception {
        String legacy = "{\"format\":\"spyglass-config\",\"client\":\"spyglassclient\",\"kind\":\"preset\"}";
        ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(legacy, "legacy", 555L);
        assertEquals("legacy", decoded.getInfo().getDisplayName());
        assertEquals("legacy", decoded.getInfo().getId());
        assertEquals(555L, decoded.getInfo().getUpdatedAt());
        assertTrue(decoded.getWarnings().toString().contains("formatVersion"));
        assertTrue(decoded.getSnapshot().getModules().isEmpty());
        assertTrue(decoded.getSnapshot().getHuds().isEmpty());

        String versionSchema = "{\"format\":\"spyglass-config\",\"schemaVersion\":1,\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"name\":\"Schema Alias\",\"unknownRoot\":{\"x\":1}}";
        ConfigCodec.DecodedPreset schemaDecoded = ConfigCodec.decodePreset(versionSchema, "schema", 1L);
        assertEquals("Schema Alias", schemaDecoded.getInfo().getDisplayName());
        assertTrue(schemaDecoded.getSnapshot().getModules().isEmpty());
    }

    @Test
    public void invalidFieldTypesAreDroppedIndividuallyAndRecordWarnings() throws Exception {
        String json = "{\"format\":\"spyglass-config\",\"formatVersion\":1,\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"id\":\"wrong-id\",\"name\":\"  Mixed  \",\"createdAt\":\"bad\","
                + "\"modules\":{"
                + "\"Main Module\":{\"enabled\":\"yes\",\"keybind\":-4,\"settings\":{\"Flag\":{\"bad\":1},\"Amount\":\"nan\",\"Mode\":true,\"Accent\":[1,2]}},"
                + "\"Bad Module\":42"
                + "},"
                + "\"hud\":{\"components\":{"
                + "\"testhud\":{\"enabled\":\"no\",\"x\":2.0,\"y\":0.4,\"positionX\":0.7,\"scale\":0,\"opacity\":1.5,\"background\":\"no\",\"color\":\"#GGGGGG\"},"
                + "\"crosshair\":{\"style\":\"NOPE\",\"gap\":-1,\"length\":99,\"thickness\":0,\"dotSize\":10,\"outline\":true,\"color\":\"#123456\"}"
                + "}}}";
        ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(json, "expected", 0L);
        assertEquals("expected", decoded.getInfo().getId());
        assertEquals("Mixed", decoded.getInfo().getDisplayName());
        assertEquals(0L, decoded.getInfo().getCreatedAt());
        assertTrue(decoded.getWarnings().size() >= 8);
        ConfigSnapshot.ModuleValues main = decoded.getSnapshot().getModules().get("Main Module");
        assertNotNull(main);
        assertNull(main.getEnabled());
        assertNull(main.getKeyCode());
        assertFalse("object setting value is dropped", main.getSettings().containsKey("Flag"));
        assertFalse("array setting value is dropped", main.getSettings().containsKey("Accent"));
        assertEquals("scalar values are retained for type-aware binding validation", 2, main.getSettings().size());
        assertEquals("nan", main.getSettings().get("Amount"));
        assertEquals(Boolean.TRUE, main.getSettings().get("Mode"));
        assertNull(decoded.getSnapshot().getModules().get("Bad Module"));
        ConfigSnapshot.HudValues hud = decoded.getSnapshot().getHuds().get("testhud");
        assertNotNull(hud);
        assertNull(hud.getEnabled());
        assertEquals(Float.valueOf(0.4F), hud.getPositionY());
        assertEquals("alias positionX is accepted", Float.valueOf(0.7F), hud.getPositionX());
        assertNull(hud.getScale());
        assertNull(hud.getOpacity());
        assertNull(hud.getBackground());
        assertNull(hud.getColor());
        ConfigSnapshot.HudValues cross = decoded.getSnapshot().getHuds().get("crosshair");
        assertNull(cross.getCrosshairStyle());
        assertNull(cross.getCrosshairGap());
        assertNull(cross.getCrosshairLength());
        assertNull(cross.getCrosshairThickness());
        assertNull(cross.getCrosshairDotSize());
        assertEquals(Boolean.TRUE, cross.getCrosshairOutline());
        assertEquals(RenderColor.rgb(0x12, 0x34, 0x56), cross.getColor());
    }

    @Test
    public void keybindAcceptsNumericStringsAndFriendlyNames() throws Exception {
        String base = "{\"format\":\"spyglass-config\",\"formatVersion\":1,\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"modules\":{\"M\":{\"keybind\":\"%s\"}}}";
        assertEquals(Integer.valueOf(0), decodeFirstModuleKey(String.format(base, "NONE")).getKeyCode());
        assertEquals(Integer.valueOf(33), decodeFirstModuleKey(String.format(base, "33")).getKeyCode());
        assertEquals(Integer.valueOf(19), decodeFirstModuleKey(String.format(base, "R")).getKeyCode());
        assertNull(decodeFirstModuleKey(String.format(base, "NOT_A_KEY")).getKeyCode());
    }

    private static ConfigSnapshot.ModuleValues decodeFirstModuleKey(String json) throws Exception {
        return ConfigCodec.decodePreset(json, "keytest", 0L).getSnapshot().getModules().get("M");
    }

    @Test
    public void colorParsingSupportsSixAndEightDigitHexAndRejectsInvalid() {
        assertEquals(RenderColor.rgba(0x12, 0xAB, 0xEF, 0xFF), ConfigCodec.parseColor("#12abef"));
        assertEquals(RenderColor.rgba(0, 229, 255, 0x80), ConfigCodec.parseColor("00E5FF80"));
        assertNull(ConfigCodec.parseColor(null));
        assertNull(ConfigCodec.parseColor(""));
        assertNull(ConfigCodec.parseColor("#12345"));
        assertNull(ConfigCodec.parseColor("#GGGGGG"));
        assertNull(ConfigCodec.parseColor("not-a-colour"));
        assertEquals(RenderColor.rgba(1, 2, 3, 4), ConfigCodec.parseColor(RenderColor.rgba(1, 2, 3, 4).toString()));
    }

    @Test
    public void displayNamesAndIdsAreSanitisedAgainstTraversal() {
        assertTrue(ConfigCodec.isValidPresetId("default"));
        assertTrue(ConfigCodec.isValidPresetId("pvp-2"));
        assertTrue(ConfigCodec.isValidPresetId("p-123"));
        assertFalse(ConfigCodec.isValidPresetId("../outside"));
        assertFalse(ConfigCodec.isValidPresetId("..\\outside"));
        assertFalse(ConfigCodec.isValidPresetId("a/b"));
        assertFalse(ConfigCodec.isValidPresetId("UPPER"));
        assertFalse(ConfigCodec.isValidPresetId(""));
        assertFalse(ConfigCodec.isValidPresetId("1leading-digit"));
        assertFalse(ConfigCodec.isValidPresetId(repeat('a', 41)));

        String slug = ConfigCodec.slugify("  ../../My PvP Preset!!  ");
        assertTrue(slug, ConfigCodec.isValidPresetId(slug));
        assertFalse(slug.contains(".."));
        assertFalse(slug.contains("/"));
        assertFalse(ConfigCodec.slugify("../../etc/passwd").contains(".."));
        assertEquals("preset", ConfigCodec.slugify("..."));
        assertEquals("preset", ConfigCodec.slugify(null));
        assertTrue(ConfigCodec.slugify("123").startsWith("p-"));
        assertTrue(ConfigCodec.slugify(repeat('a', 100)).length() <= ConfigCodec.MAX_PRESET_ID_LENGTH);

        String cleaned = ConfigCodec.sanitizeDisplayName("  My\u0000\nPreset  ", "fallback");
        assertEquals("MyPreset", cleaned);
        assertEquals("fallback", ConfigCodec.sanitizeDisplayName("   ", "fallback"));
        assertEquals(ConfigCodec.MAX_DISPLAY_NAME_LENGTH,
                ConfigCodec.sanitizeDisplayName(repeat('x', 100), "fallback").length());
    }

    private static String repeat(char character, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int index = 0; index < count; index++) {
            builder.append(character);
        }
        return builder.toString();
    }

    @Test
    public void largeInvalidStructureDoesNotThrowUnchecked() throws Exception {
        String bad = "{\"format\":\"spyglass-config\",\"formatVersion\":1,\"client\":\"spyglassclient\","
                + "\"kind\":\"preset\",\"modules\":[],\"hud\":{\"components\":[]}}";
        ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(bad, "badshape", 0L);
        assertTrue(decoded.getSnapshot().getModules().isEmpty());
        assertTrue(decoded.getSnapshot().getHuds().isEmpty());
        List<String> warnings = decoded.getWarnings();
        assertFalse(warnings.isEmpty());
    }
}

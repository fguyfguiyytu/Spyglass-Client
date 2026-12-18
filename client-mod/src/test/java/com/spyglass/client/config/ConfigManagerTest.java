package com.spyglass.client.config;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.render.RenderColor;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ConfigManagerTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private final List<ConfigManager> managers = new ArrayList<ConfigManager>();

    @After
    public void tearDown() {
        for (ConfigManager manager : managers) {
            manager.shutdown();
        }
    }

    private ConfigManager track(ConfigManager manager) {
        managers.add(manager);
        return manager;
    }

    @Test
    public void startupReturnsImmediatelyAndCreatesDefaultPresetOnWorker() throws Exception {
        Path root = temporaryFolder.newFolder("startup").toPath();
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));

        CompletableFuture<ConfigResult<ConfigPresetInfo>> future = manager.startAsync();
        assertFalse("startup must not apply synchronously on the caller/render thread", manager.isReady());
        assertSame("repeated start returns the same operation", future, manager.startAsync());
        CompletableFuture<String> completionThread = future.thenApply(result -> Thread.currentThread().getName());

        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, future);
        assertTrue(result.getMessage(), result.isSuccess());
        assertEquals(ConfigManager.DEFAULT_PRESET_ID, result.getValue().getId());
        assertEquals(ConfigManager.DEFAULT_PRESET_NAME, result.getValue().getDisplayName());
        assertTrue(manager.isReady());
        assertEquals("default", manager.getActivePresetId());
        assertEquals("default", manager.getActivePreset().getId());
        assertEquals("spyglass-config-io", ConfigTestSupport.await(manager, completionThread));
        assertEquals(1, manager.getPresets().size());

        ProviderPaths paths = new ProviderPaths(root);
        assertTrue(Files.isRegularFile(paths.defaultPreset));
        assertTrue(Files.isRegularFile(paths.state));
        ConfigStorage.DecodedState state = new ConfigStorage(root).readState();
        assertNotNull(state);
        assertEquals("default", state.getActivePresetId());
        String presetJson = new String(Files.readAllBytes(paths.defaultPreset), StandardCharsets.UTF_8);
        assertTrue(presetJson.contains("\"format\": \"spyglass-config\""));
        assertTrue(presetJson.contains("\"kind\": \"preset\""));
        assertTrue(presetJson.contains("\"Main Module\""));
        assertTrue(presetJson.contains("\"Second Module\""));
        assertTrue(presetJson.contains("\"components\""));
        assertFalse(fixture.main.isEnabled());
        assertFalse(fixture.secondary.isEnabled());
    }

    @Test
    public void saveWritesAllStateAndNewManagerAutoLoadsLastUsedPreset() throws Exception {
        Path root = temporaryFolder.newFolder("roundtrip").toPath();
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));
        ConfigTestSupport.startAndAwait(manager);

        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(7.5D));
        fixture.main.mode.setValue("Gamma");
        RenderColor accent = RenderColor.rgba(10, 20, 30, 128);
        fixture.main.accent.setValue(accent);
        fixture.main.getKeybind().setKeyCode(35);
        fixture.hud.setEnabled(false);
        fixture.hud.setPosition(0.12F, 0.86F);
        fixture.hud.setScale(1.5F);
        fixture.hud.setOpacity(0.7F);
        fixture.hud.setBackgroundEnabled(false);
        fixture.hud.setColor(RenderColor.rgb(77, 88, 99));
        fixture.crosshair.setStyle(CrosshairHud.CrosshairStyle.DOT);
        fixture.crosshair.setGap(5.0F);
        fixture.crosshair.setLength(8.0F);
        fixture.crosshair.setThickness(2.0F);
        fixture.crosshair.setDotSize(4.0F);
        fixture.crosshair.setOutline(false);
        fixture.crosshair.setColor(RenderColor.rgba(250, 240, 230, 200));

        CompletableFuture<ConfigResult<ConfigPresetInfo>> saveFuture = manager.saveActiveAsync();
        CompletableFuture<String> saveThread = saveFuture.thenApply(result -> Thread.currentThread().getName());
        ConfigResult<ConfigPresetInfo> save = ConfigTestSupport.awaitPreset(manager, saveFuture);
        assertTrue(save.getMessage(), save.isSuccess());
        assertEquals("default", save.getValue().getId());
        assertTrue(save.getValue().getUpdatedAt() >= save.getValue().getCreatedAt());
        assertEquals("spyglass-config-io", ConfigTestSupport.await(manager, saveThread));
        assertTrue("not completed on the caller/render thread",
                !Thread.currentThread().getName().equals("spyglass-config-io"));

        String json = new String(Files.readAllBytes(root.resolve("presets").resolve("default.json")),
                StandardCharsets.UTF_8);
        assertTrue(json.contains("\"enabled\": true"));
        assertTrue(json.contains("\"keybind\": 35"));
        assertTrue(json.contains("\"Gamma\""));
        assertTrue(json.contains("#0A141E80"));
        assertTrue(json.contains("\"background\": false"));
        assertTrue(json.contains("\"style\": \"DOT\""));
        assertTrue(json.contains("\"scale\": 1.5"));
        assertTrue(json.contains("\"x\": 0.12"));

        // Simulate a fresh game start with constructor defaults and a new manager.
        ConfigTestSupport.Fixture restored = new ConfigTestSupport.Fixture();
        ConfigManager restarted = track(restored.newManager(root));
        ConfigTestSupport.startAndAwait(restarted);
        assertEquals("default", restarted.getActivePresetId());
        assertTrue(restored.main.isEnabled());
        assertEquals(Boolean.FALSE, restored.main.flag.getValue());
        assertEquals(Double.valueOf(7.5D), restored.main.amount.getValue());
        assertEquals("Gamma", restored.main.mode.getValue());
        assertEquals(accent, restored.main.accent.getValue());
        assertEquals(35, restored.main.getKeybind().getKeyCode());
        assertFalse(restored.secondary.isEnabled());
        assertEquals(33, restored.secondary.getKeybind().getKeyCode());

        assertFalse(restored.hud.isEnabled());
        assertEquals(0.12F, restored.hud.getPositionX(), 0.00001F);
        assertEquals(0.86F, restored.hud.getPositionY(), 0.00001F);
        assertEquals(1.5F, restored.hud.getScale(), 0.00001F);
        assertEquals(0.7F, restored.hud.getOpacity(), 0.00001F);
        assertFalse(restored.hud.isBackgroundEnabled());
        assertEquals(RenderColor.rgb(77, 88, 99), restored.hud.getColor());
        assertEquals(CrosshairHud.CrosshairStyle.DOT, restored.crosshair.getStyle());
        assertEquals(5.0F, restored.crosshair.getGap(), 0.0F);
        assertEquals(8.0F, restored.crosshair.getLength(), 0.0F);
        assertEquals(2.0F, restored.crosshair.getThickness(), 0.0F);
        assertEquals(4.0F, restored.crosshair.getDotSize(), 0.0F);
        assertFalse(restored.crosshair.hasOutline());
        assertEquals(RenderColor.rgba(250, 240, 230, 200), restored.crosshair.getColor());
    }

    @Test
    public void multiplePresetsCanBeCreatedReadSavedSwitchedAndDeleted() throws Exception {
        Path root = temporaryFolder.newFolder("presets").toPath();
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));
        ConfigTestSupport.startAndAwait(manager);

        // Snapshot A in Default.
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(7.5D));
        fixture.main.mode.setValue("Beta");
        fixture.main.getKeybind().setKeyCode(19);
        fixture.hud.setPosition(0.12F, 0.86F);
        assertTrue(ConfigTestSupport.awaitPreset(manager, manager.saveActiveAsync()).isSuccess());

        // Create PvP from current live state (does not switch).
        ConfigResult<ConfigPresetInfo> created = ConfigTestSupport.awaitPreset(
                manager, manager.createPresetAsync("PvP"));
        assertTrue(created.getMessage(), created.isSuccess());
        assertEquals("pvp", created.getValue().getId());
        assertEquals("PvP", created.getValue().getDisplayName());
        assertEquals("default", manager.getActivePresetId());
        assertEquals(2, manager.getPresets().size());
        assertTrue(Files.isRegularFile(root.resolve("presets").resolve("pvp.json")));
        assertFalse("create must not switch active preset", manager.getActivePresetId().equals("pvp"));

        // Mutate live to state B and save it into active Default.
        fixture.main.mode.setValue("Gamma");
        fixture.main.getKeybind().setKeyCode(33);
        fixture.hud.setPosition(0.8F, 0.2F);
        assertTrue(ConfigTestSupport.awaitPreset(manager, manager.saveActiveAsync()).isSuccess());
        assertTrue(readJson(root.resolve("presets").resolve("default.json")).contains("\"Gamma\""));

        // Read by id/name must not change live state.
        ConfigResult<ConfigSnapshot> read = ConfigTestSupport.await(manager, manager.readPresetAsync("PvP"));
        assertTrue(read.getMessage(), read.isSuccess());
        assertEquals(Integer.valueOf(19), read.getValue().getModules().get("Main Module").getKeyCode());
        assertEquals("Beta", read.getValue().getModules().get("Main Module").getSettings().get("Mode"));
        assertEquals(Float.valueOf(0.12F), read.getValue().getHuds().get("testhud").getPositionX());
        assertEquals("Gamma", fixture.main.mode.getValue());
        assertEquals(33, fixture.main.getKeybind().getKeyCode());

        // Switch to PvP by display name: auto-saves Default (state B), loads PvP (state A).
        ConfigResult<ConfigPresetInfo> switched = awaitPresetWithSwitch(manager, "PvP");
        assertTrue(switched.getMessage(), switched.isSuccess());
        assertEquals("pvp", manager.getActivePresetId());
        assertEquals("Beta", fixture.main.mode.getValue());
        assertEquals(19, fixture.main.getKeybind().getKeyCode());
        assertEquals(0.12F, fixture.hud.getPositionX(), 0.00001F);
        String stateJson = readJson(root.resolve("state.json"));
        assertTrue(stateJson.contains("\"activePreset\": \"pvp\""));
        ConfigSnapshot savedDefault = ConfigTestSupport.await(manager, manager.readPresetAsync("default")).getValue();
        assertEquals("Gamma", savedDefault.getModules().get("Main Module").getSettings().get("Mode"));
        assertEquals(Integer.valueOf(33), savedDefault.getModules().get("Main Module").getKeyCode());

        // A fresh manager auto-loads last-used PvP.
        ConfigTestSupport.Fixture restartedFixture = new ConfigTestSupport.Fixture();
        ConfigManager restarted = track(restartedFixture.newManager(root));
        ConfigTestSupport.startAndAwait(restarted);
        assertEquals("pvp", restarted.getActivePresetId());
        assertEquals("Beta", restartedFixture.main.mode.getValue());
        assertEquals(19, restartedFixture.main.getKeybind().getKeyCode());
        assertEquals(RenderColor.rgb(1, 2, 3), restartedFixture.main.accent.getValue());

        // Modify live PvP and switch back: PvP changes are auto-saved before loading Default.
        fixture.main.getKeybind().setKeyCode(35);
        ConfigResult<ConfigPresetInfo> switchedBack = awaitPresetWithSwitch(manager, "default");
        assertTrue(switchedBack.getMessage(), switchedBack.isSuccess());
        assertEquals("default", manager.getActivePresetId());
        assertEquals(33, fixture.main.getKeybind().getKeyCode());
        assertEquals("Gamma", fixture.main.mode.getValue());
        assertEquals(0.8F, fixture.hud.getPositionX(), 0.00001F);
        ConfigSnapshot savedPvp = ConfigTestSupport.await(manager, manager.readPresetAsync("pvp")).getValue();
        assertEquals(Integer.valueOf(35), savedPvp.getModules().get("Main Module").getKeyCode());

        // Active preset cannot be deleted; missing preset switch fails without state change.
        ConfigResult<ConfigPresetInfo> deleteActive = ConfigTestSupport.awaitPreset(
                manager, manager.deletePresetAsync("default"));
        assertFalse(deleteActive.isSuccess());
        assertTrue(deleteActive.getMessage().contains("active"));
        assertTrue(Files.isRegularFile(root.resolve("presets").resolve("default.json")));
        ConfigResult<ConfigPresetInfo> missingSwitch = awaitPresetWithSwitch(manager, "no-such-preset");
        assertFalse(missingSwitch.isSuccess());
        assertEquals("default", manager.getActivePresetId());
        assertEquals("Gamma", fixture.main.mode.getValue());

        // Duplicate and invalid names are rejected safely.
        assertFalse(ConfigTestSupport.awaitPreset(manager, manager.createPresetAsync("  pVp  ")).isSuccess());
        assertFalse(ConfigTestSupport.awaitPreset(manager, manager.createPresetAsync("   ")).isSuccess());
        assertFalse(ConfigTestSupport.awaitPreset(manager, manager.createPresetAsync(null)).isSuccess());
        assertFalse(ConfigTestSupport.awaitPreset(manager, manager.createPresetAsync(repeat('x', 65))).isSuccess());
        assertFalse(ConfigTestSupport.awaitPreset(manager, manager.deletePresetAsync(null)).isSuccess());

        // Non-active preset can be deleted and disappears from cache and disk.
        ConfigResult<ConfigPresetInfo> deleted = ConfigTestSupport.awaitPreset(manager, manager.deletePresetAsync("pvp"));
        assertTrue(deleted.getMessage(), deleted.isSuccess());
        assertEquals("pvp", deleted.getValue().getId());
        assertFalse(Files.exists(root.resolve("presets").resolve("pvp.json")));
        assertEquals(1, manager.getPresets().size());
        assertFalse(ConfigTestSupport.await(manager, manager.readPresetAsync("pvp")).isSuccess());
        assertFalse(awaitPresetWithSwitch(manager, "pvp").isSuccess());
    }

    @Test
    public void missingAndInvalidFieldsInAStoredPresetUseDefaultsAndWarn() throws Exception {
        Path root = temporaryFolder.newFolder("missing-fields").toPath();
        Files.createDirectories(root.resolve("presets"));
        String partial = "{"
                + "\"format\":\"spyglass-config\",\"formatVersion\":1,\"client\":\"spyglassclient\",\"kind\":\"preset\","
                + "\"id\":\"partial\",\"name\":\"Partial Preset\",\"createdAt\":123,\"updatedAt\":456,"
                + "\"modules\":{\"Main Module\":{\"enabled\":true,\"keybind\":35,\"settings\":{"
                + "\"Amount\":\"not-a-number\",\"Mode\":\"NotAMode\",\"Flag\":{\"nested\":true}}},"
                + "\"Ghost Module\":{\"enabled\":true},\"Second Module\":{\"enabled\":\"wrong\"}},"
                + "\"hud\":{\"components\":{"
                + "\"testhud\":{\"enabled\":true,\"x\":2.5,\"y\":0.4,\"scale\":0,\"opacity\":3,\"background\":false,\"color\":\"#NOPE\"},"
                + "\"crosshair\":{\"style\":\"BOGUS\",\"gap\":-5,\"length\":1,\"outline\":false},"
                + "\"Ghost HUD\":{\"x\":0.1}"
                + "}}}";
        Files.write(root.resolve("presets").resolve("partial.json"), partial.getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("state.json"),
                ConfigCodec.encodeState("partial", "Partial Preset", 999L).getBytes(StandardCharsets.UTF_8));

        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(9.0D));
        fixture.main.mode.setValue("Gamma");
        fixture.main.accent.setValue(RenderColor.WHITE);
        fixture.main.getKeybind().setKeyCode(77);
        fixture.secondary.setEnabled(true);
        fixture.hud.disable();
        fixture.hud.setPosition(0.9F, 0.1F);
        fixture.hud.setScale(2.0F);
        fixture.hud.setOpacity(0.2F);
        fixture.hud.setBackgroundEnabled(false);
        fixture.hud.setColor(RenderColor.WHITE);
        fixture.crosshair.setStyle(CrosshairHud.CrosshairStyle.DOT);
        fixture.crosshair.setGap(11.0F);
        fixture.crosshair.setColor(RenderColor.BLACK);

        ConfigManager manager = track(fixture.newManager(root));
        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, manager.startAsync());
        assertTrue(result.getMessage(), result.isSuccess());
        assertEquals("partial", manager.getActivePresetId());
        assertEquals("Partial Preset", manager.getActivePreset().getDisplayName());
        assertFalse("invalid stored fields must produce warnings", result.getWarnings().isEmpty());

        assertTrue(fixture.main.isEnabled());
        assertEquals(35, fixture.main.getKeybind().getKeyCode());
        assertEquals("missing/invalid settings use defaults", Boolean.TRUE, fixture.main.flag.getValue());
        assertEquals(Double.valueOf(5.0D), fixture.main.amount.getValue());
        assertEquals("Alpha", fixture.main.mode.getValue());
        assertEquals(RenderColor.rgb(1, 2, 3), fixture.main.accent.getValue());
        assertFalse("invalid enabled field uses default disabled", fixture.secondary.isEnabled());
        assertEquals(33, fixture.secondary.getKeybind().getKeyCode());

        assertTrue(fixture.hud.isEnabled());
        assertEquals("invalid x uses default", 0.25F, fixture.hud.getPositionX(), 0.00001F);
        assertEquals(0.4F, fixture.hud.getPositionY(), 0.00001F);
        assertEquals(1.0F, fixture.hud.getScale(), 0.0F);
        assertEquals(1.0F, fixture.hud.getOpacity(), 0.0F);
        assertFalse("valid background field is preserved", fixture.hud.isBackgroundEnabled());
        assertEquals(HudStyle.ACCENT, fixture.hud.getColor());
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, fixture.crosshair.getStyle());
        assertEquals("invalid negative gap uses default", 3.0F, fixture.crosshair.getGap(), 0.0F);
        assertEquals(1.0F, fixture.crosshair.getLength(), 0.0F);
        assertFalse(fixture.crosshair.hasOutline());
        assertEquals(HudStyle.TEXT_PRIMARY, fixture.crosshair.getColor());
    }

    @Test
    public void corruptActivePresetFallsBackSafelyWithoutTouchingCorruptFile() throws Exception {
        Path root = temporaryFolder.newFolder("corrupt-active").toPath();
        ConfigTestSupport.Fixture initial = new ConfigTestSupport.Fixture();
        ConfigManager creator = track(initial.newManager(root));
        ConfigTestSupport.startAndAwait(creator);
        initial.main.setEnabled(true);
        initial.main.mode.setValue("Gamma");
        assertTrue(ConfigTestSupport.awaitPreset(creator, creator.saveActiveAsync()).isSuccess());
        creator.shutdown();

        Path corrupt = root.resolve("presets").resolve("corrupt.json");
        byte[] garbage = "{ not valid json".getBytes(StandardCharsets.UTF_8);
        Files.write(corrupt, garbage);
        Files.write(root.resolve("state.json"),
                ConfigCodec.encodeState("corrupt", "Corrupt", 1L).getBytes(StandardCharsets.UTF_8));

        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));
        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, manager.startAsync());
        assertTrue(result.getMessage(), result.isSuccess());
        assertEquals("corrupt active preset must fall back to valid default", "default", manager.getActivePresetId());
        assertTrue(fixture.main.isEnabled());
        assertEquals("Gamma", fixture.main.mode.getValue());
        assertFalse(result.getWarnings().isEmpty());
        assertArrayEquals("corrupt file is preserved for inspection", garbage, Files.readAllBytes(corrupt));
        assertEquals("default", new ConfigStorage(root).readState().getActivePresetId());
    }

    @Test
    public void corruptOrUnknownStateFileFallsBackToDefaultsAndIsNeverOverwritten() throws Exception {
        Path root = temporaryFolder.newFolder("corrupt-state").toPath();
        ConfigTestSupport.Fixture seed = new ConfigTestSupport.Fixture();
        ConfigStorage storage = new ConfigStorage(root);
        ConfigSnapshot seedSnapshot = ConfigBindings.capture(seed.modules, seed.huds);
        storage.writePreset("default", "Default", 10L, 20L, seedSnapshot);
        byte[] userState = "{ broken state data".getBytes(StandardCharsets.UTF_8);
        Files.write(root.resolve("state.json"), userState);

        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));
        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, manager.startAsync());
        assertTrue(result.getMessage(), result.isSuccess());
        assertTrue(manager.isReady());
        assertEquals("default", manager.getActivePresetId());
        assertFalse(fixture.main.isEnabled());
        assertArrayEquals("unknown/corrupt state file must not be overwritten", userState,
                Files.readAllBytes(root.resolve("state.json")));
        assertTrue(result.getWarnings().toString().contains("Could not update state file"));
    }

    @Test
    public void unknownUserFilesAtDefaultAndStatePathsAreSkippedAndNeverOverwritten() throws Exception {
        Path root = temporaryFolder.newFolder("unknown-files").toPath();
        Path presets = root.resolve("presets");
        Files.createDirectories(presets);
        byte[] userDefault = "{ \"userOwned\": \"default\" }".getBytes(StandardCharsets.UTF_8);
        Files.write(presets.resolve("default.json"), userDefault);
        byte[] userState = "{ \"userOwned\": \"state\" }".getBytes(StandardCharsets.UTF_8);
        Files.write(root.resolve("state.json"), userState);

        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        ConfigManager manager = track(fixture.newManager(root));
        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, manager.startAsync());
        assertTrue(result.getMessage(), result.isSuccess());
        assertTrue(manager.isReady());
        String activeId = manager.getActivePresetId();
        assertTrue("allocated a fresh id beside unknown default.json: " + activeId,
                activeId.startsWith("default-") && !activeId.equals("default"));
        assertTrue(Files.isRegularFile(presets.resolve(activeId + ".json")));
        assertArrayEquals(userDefault, Files.readAllBytes(presets.resolve("default.json")));
        assertArrayEquals(userState, Files.readAllBytes(root.resolve("state.json")));
        assertFalse(result.getWarnings().isEmpty());

        // Explicit save still only writes our own newly-created preset.
        fixture.main.mode.setValue("Gamma");
        ConfigResult<ConfigPresetInfo> saved = ConfigTestSupport.awaitPreset(manager, manager.saveActiveAsync());
        assertTrue(saved.getMessage(), saved.isSuccess());
        assertArrayEquals(userDefault, Files.readAllBytes(presets.resolve("default.json")));
        assertArrayEquals(userState, Files.readAllBytes(root.resolve("state.json")));
        String own = new String(Files.readAllBytes(presets.resolve(activeId + ".json")), StandardCharsets.UTF_8);
        assertTrue(own.contains("\"Gamma\""));
    }

    @Test
    public void corruptPresetAndNestedDirectHudFormatAreHandledSafely() throws Exception {
        Path root = temporaryFolder.newFolder("legacy-hud").toPath();
        Path presets = root.resolve("presets");
        Files.createDirectories(presets);
        // Legacy/direct hud map (without "components"), no formatVersion field.
        String legacy = "{"
                + "\"format\":\"spyglass-config\",\"client\":\"spyglassclient\",\"kind\":\"preset\","
                + "\"modules\":{\"Main Module\":{\"enabled\":true,\"keybind\":\"F\",\"settings\":{\"Mode\":\"Gamma\"}}},"
                + "\"hud\":{\"testhud\":{\"enabled\":false,\"x\":0.3,\"y\":0.6,\"scale\":1.2,\"opacity\":0.8,"
                + "\"background\":true,\"color\":\"#123456\"}}"
                + "}";
        Files.write(presets.resolve("legacy.json"), legacy.getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("state.json"),
                ConfigCodec.encodeState("legacy", "Legacy", 1L).getBytes(StandardCharsets.UTF_8));

        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigManager manager = track(fixture.newManager(root));
        ConfigResult<ConfigPresetInfo> result = ConfigTestSupport.awaitPreset(manager, manager.startAsync());
        assertTrue(result.getMessage(), result.isSuccess());
        assertEquals("legacy", manager.getActivePresetId());
        assertTrue(fixture.main.isEnabled());
        assertEquals(33, fixture.main.getKeybind().getKeyCode());
        assertEquals("Gamma", fixture.main.mode.getValue());
        assertFalse(fixture.hud.isEnabled());
        assertEquals(0.3F, fixture.hud.getPositionX(), 0.00001F);
        assertEquals(0.6F, fixture.hud.getPositionY(), 0.00001F);
        assertEquals(1.2F, fixture.hud.getScale(), 0.00001F);
        assertEquals(0.8F, fixture.hud.getOpacity(), 0.00001F);
        assertEquals(RenderColor.rgb(0x12, 0x34, 0x56), fixture.hud.getColor());
        assertTrue("missing formatVersion warning expected", result.getWarnings().toString().contains("formatVersion"));
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, fixture.crosshair.getStyle());
        assertEquals(HudStyle.TEXT_PRIMARY, fixture.crosshair.getColor());
    }

    private ConfigResult<ConfigPresetInfo> awaitPresetWithSwitch(ConfigManager manager, String identifier)
            throws Exception {
        return ConfigTestSupport.awaitPreset(manager, manager.switchPresetAsync(identifier));
    }

    private static String readJson(Path path) throws Exception {
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    private static String repeat(char character, int count) {
        StringBuilder builder = new StringBuilder(count);
        for (int index = 0; index < count; index++) {
            builder.append(character);
        }
        return builder.toString();
    }

    private static final class ProviderPaths {
        final Path defaultPreset;
        final Path state;

        ProviderPaths(Path root) {
            this.defaultPreset = root.resolve("presets").resolve("default.json");
            this.state = root.resolve("state.json");
        }
    }
}

package com.spyglass.client.config;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ConfigStorageTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void writesReadsScansAndOverwritesOnlyOwnedPresetFiles() throws Exception {
        Path root = temporaryFolder.newFolder("owned").toPath();
        ConfigStorage storage = new ConfigStorage(root);
        ConfigSnapshot empty = new ConfigSnapshot(Collections.<String, ConfigSnapshot.ModuleValues>emptyMap(),
                Collections.<String, ConfigSnapshot.HudValues>emptyMap());
        storage.writePreset("default", "Default", 100L, 200L, empty);
        storage.writeState("default", "Default", 200L);

        assertTrue(Files.isRegularFile(storage.presetFile("default")));
        assertTrue(Files.isRegularFile(storage.getStateFile()));
        List<String> names = new ArrayList<String>();
        try (java.nio.file.DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
            for (Path path : stream) {
                names.add(path.getFileName().toString());
            }
        }
        assertTrue("no temporary files should remain: " + names, names.containsAll(Arrays.asList("presets", "state.json")));
        try (java.nio.file.DirectoryStream<Path> stream = Files.newDirectoryStream(storage.getPresetsDirectory())) {
            for (Path path : stream) {
                assertFalse("temp file leaked: " + path, path.getFileName().toString().contains(".tmp"));
            }
        }

        ConfigStorage.DecodedPreset decoded = storage.readPreset("default");
        assertEquals("Default", decoded.getInfo().getDisplayName());
        assertEquals(100L, decoded.getInfo().getCreatedAt());
        assertEquals(200L, decoded.getInfo().getUpdatedAt());
        assertTrue(decoded.getSnapshot().getModules().isEmpty());
        ConfigStorage.DecodedState state = storage.readState();
        assertNotNull(state);
        assertEquals("default", state.getActivePresetId());
        assertEquals("Default", state.getActivePresetName());
        List<String> warnings = new ArrayList<String>();
        List<ConfigStorage.DecodedPreset> presets = storage.scanPresets(warnings);
        assertEquals(1, presets.size());
        assertTrue(warnings.isEmpty());

        // Overwriting our own marked file is allowed.
        ConfigSnapshot changed = new ConfigSnapshot(Collections.singletonMap("Main Module",
                ConfigSnapshot.ModuleValues.builder().enabled(Boolean.TRUE).build()), null);
        storage.writePreset("default", "Renamed", 100L, 300L, changed);
        ConfigStorage.DecodedPreset updated = storage.readPreset("default");
        assertEquals("Renamed", updated.getInfo().getDisplayName());
        assertEquals(300L, updated.getInfo().getUpdatedAt());
        assertEquals(Boolean.TRUE, updated.getSnapshot().getModules().get("Main Module").getEnabled());
    }

    @Test
    public void unknownPresetFileIsNeverOverwrittenDeletedOrListed() throws Exception {
        Path root = temporaryFolder.newFolder("unknown-preset").toPath();
        Path presets = root.resolve("presets");
        Files.createDirectories(presets);
        Path userFile = presets.resolve("default.json");
        byte[] userContent = "{ \"myOwnApp\": true, \"note\": \"keep me\" }".getBytes(StandardCharsets.UTF_8);
        Files.write(userFile, userContent);
        Path notes = presets.resolve("notes.txt");
        Files.write(notes, "personal notes".getBytes(StandardCharsets.UTF_8));

        ConfigStorage storage = new ConfigStorage(root);
        assertEquals("default-2", storage.allocatePresetId("default"));
        ConfigSnapshot empty = new ConfigSnapshot(null, null);
        ConfigStorageException writeError = assertThrows(ConfigStorageException.class,
                () -> storage.writePreset("default", "Mine", 1L, 1L, empty));
        assertTrue(writeError.getMessage().toLowerCase().contains("refusing"));
        assertArrayEquals(userContent, Files.readAllBytes(userFile));
        assertThrows(ConfigStorageException.class, () -> storage.deletePreset("default"));
        assertArrayEquals(userContent, Files.readAllBytes(userFile));

        List<String> warnings = new ArrayList<String>();
        List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
        assertTrue(scanned.isEmpty());
        assertFalse(warnings.isEmpty());
        assertTrue(Files.exists(notes));
        assertThrows(ConfigStorageException.class, () -> storage.readPreset("default"));

        // A newly allocated id safely writes beside the unknown file.
        storage.writePreset("default-2", "Default", 1L, 2L, empty);
        assertTrue(Files.isRegularFile(presets.resolve("default-2.json")));
        assertArrayEquals(userContent, Files.readAllBytes(userFile));
        assertEquals(1, storage.scanPresets(new ArrayList<String>()).size());
        assertTrue(Files.exists(notes));
    }

    @Test
    public void unknownStateFileIsNeverOverwritten() throws Exception {
        Path root = temporaryFolder.newFolder("unknown-state").toPath();
        Files.createDirectories(root);
        Path stateFile = root.resolve("state.json");
        byte[] userContent = "{\"someOtherTool\":\"data\"}".getBytes(StandardCharsets.UTF_8);
        Files.write(stateFile, userContent);
        ConfigStorage storage = new ConfigStorage(root);

        assertThrows(ConfigStorageException.class, () -> storage.writeState("default", "Default", 1L));
        assertArrayEquals(userContent, Files.readAllBytes(stateFile));
        assertThrows(ConfigStorageException.class, () -> storage.readState());
        assertFalse(storage.isOwnedFile(stateFile, ConfigCodec.KIND_STATE));
    }

    @Test
    public void corruptFilesAreRejectedAndNeverOverwrittenOrDeleted() throws Exception {
        Path root = temporaryFolder.newFolder("corrupt").toPath();
        Path presets = root.resolve("presets");
        Files.createDirectories(presets);
        Path corrupt = presets.resolve("broken.json");
        byte[] garbage = "this is not json {{{".getBytes(StandardCharsets.UTF_8);
        Files.write(corrupt, garbage);
        Path badShape = presets.resolve("shape.json");
        byte[] invalidJson = "{\"format\":\"spyglass-config\",\"formatVersion\":1,\"client\":\"spyglassclient\","
                .concat("\"kind\":\"preset\",\"modules\":{\"incomplete\":").getBytes(StandardCharsets.UTF_8);
        Files.write(badShape, invalidJson);
        ConfigStorage storage = new ConfigStorage(root);

        List<String> warnings = new ArrayList<String>();
        assertTrue(storage.scanPresets(warnings).isEmpty());
        assertTrue(warnings.size() >= 2);
        assertThrows(ConfigStorageException.class, () -> storage.readPreset("broken"));
        assertThrows(ConfigStorageException.class, () -> storage.writePreset("broken", "X", 1L, 2L, new ConfigSnapshot(null, null)));
        assertThrows(ConfigStorageException.class, () -> storage.deletePreset("broken"));
        assertArrayEquals(garbage, Files.readAllBytes(corrupt));
        assertArrayEquals(invalidJson, Files.readAllBytes(badShape));
    }

    @Test
    public void invalidPathNamesAreRejectedAndSymlinksAreNotFollowed() throws Exception {
        Path root = temporaryFolder.newFolder("paths").toPath();
        ConfigStorage storage = new ConfigStorage(root);
        assertThrows(IllegalArgumentException.class, () -> storage.presetFile("../outside"));
        assertThrows(IllegalArgumentException.class, () -> storage.presetFile("..\\outside"));
        assertThrows(IllegalArgumentException.class, () -> storage.presetFile("sub/dir"));
        assertThrows(IllegalArgumentException.class, () -> storage.writePreset("/absolute", "x", 1L, 1L,
                new ConfigSnapshot(null, null)));
        assertEquals("preset", new ConfigStorage(root).allocatePresetId("../evil"));

        Path outside = temporaryFolder.newFile("outside.json").toPath();
        String validOutside = ConfigCodec.encodeState("hidden", "Hidden", 1L);
        Files.write(outside, validOutside.getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(root.resolve("presets"));
        Path link = root.resolve("presets").resolve("linked.json");
        try {
            Files.createSymbolicLink(link, outside);
        } catch (UnsupportedOperationException | SecurityException | java.io.IOException unsupported) {
            // Windows without symlink privilege: traversal checks above still apply.
            return;
        }
        assertThrows(ConfigStorageException.class, () -> storage.readPreset("linked"));
        assertFalse(storage.isOwnedFile(link, ConfigCodec.KIND_PRESET));
        assertArrayEquals(validOutside.getBytes(StandardCharsets.UTF_8), Files.readAllBytes(outside));
    }

    @Test
    public void oversizedAndUnreadableStructuresFailSafely() throws Exception {
        Path root = temporaryFolder.newFolder("limits").toPath();
        Path presets = root.resolve("presets");
        Files.createDirectories(presets);
        Path huge = presets.resolve("huge.json");
        StringBuilder builder = new StringBuilder(2 * 1024 * 1024 + 256);
        builder.append("{\"format\":\"spyglass-config\",\"pad\":\"");
        for (int index = 0; index < 2 * 1024 * 1024; index++) {
            builder.append('x');
        }
        builder.append("\"}");
        Files.write(huge, builder.toString().getBytes(StandardCharsets.UTF_8));
        ConfigStorage storage = new ConfigStorage(root);
        List<String> warnings = new ArrayList<String>();
        assertTrue(storage.scanPresets(warnings).isEmpty());
        assertTrue(warnings.toString().contains("too large"));
        assertThrows(ConfigStorageException.class, () -> storage.readPreset("huge"));
        assertTrue(Files.exists(huge));

        // A directory named like a preset file is not a readable preset.
        Files.createDirectory(presets.resolve("folder.json"));
        assertFalse(storage.isPresetFilePresent("missing"));
        assertTrue(storage.isPresetFilePresent("folder"));
        assertThrows(ConfigStorageException.class, () -> storage.readPreset("folder"));
    }

    @Test
    public void missingStateOrPresetIsReportedWithoutThrowingUnexpectedly() throws Exception {
        Path root = temporaryFolder.newFolder("missing").toPath();
        ConfigStorage storage = new ConfigStorage(root);
        assertNull(storage.readState());
        assertTrue(storage.scanPresets(new ArrayList<String>()).isEmpty());
        assertEquals("default", storage.allocatePresetId("default"));
        assertFalse(storage.isPresetFilePresent("default"));
        ConfigStorageException missing = assertThrows(ConfigStorageException.class, () -> storage.readPreset("default"));
        assertTrue(missing.getMessage().contains("does not exist"));
        assertFalse(Files.exists(root.resolve("presets").resolve("default.json")));
    }
}

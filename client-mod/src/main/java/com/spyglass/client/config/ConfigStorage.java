package com.spyglass.client.config;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Safe, atomic JSON storage for Spyglass Client presets.
 *
 * <p>All methods in this class perform blocking file I/O and must only be
 * invoked from {@link ConfigManager}'s dedicated worker thread (or in tests).</p>
 *
 * <p>Every write checks the existing target first. A target file is overwritten
 * only when it carries the matching Spyglass format/kind marker and a supported
 * format version. Unknown, symlinked or unparseable files are never overwritten
 * or deleted.</p>
 */
final class ConfigStorage {
    static final String STATE_FILE_NAME = "state.json";
    static final String PRESET_DIRECTORY = "presets";
    static final String JSON_SUFFIX = ".json";
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_PRESET_ID_SUFFIX = 9999;
    private static final Charset UTF_8 = StandardCharsets.UTF_8;

    private final Path root;
    private final Path presetsDirectory;
    private final Path stateFile;

    ConfigStorage(Path root) {
        Objects.requireNonNull(root, "Config root must not be null");
        this.root = root.toAbsolutePath().normalize();
        this.presetsDirectory = this.root.resolve(PRESET_DIRECTORY).normalize();
        this.stateFile = this.root.resolve(STATE_FILE_NAME).normalize();
        ensureWithinRoot(this.root);
        ensureWithinRoot(this.presetsDirectory);
        ensureWithinRoot(this.stateFile);
    }

    Path getRoot() {
        return root;
    }

    Path getPresetsDirectory() {
        return presetsDirectory;
    }

    Path getStateFile() {
        return stateFile;
    }

    Path presetFile(String id) {
        if (!ConfigCodec.isValidPresetId(id)) {
            throw new IllegalArgumentException("Invalid preset id: " + id);
        }
        Path path = presetsDirectory.resolve(id + JSON_SUFFIX).normalize();
        ensureWithinRoot(path);
        if (!presetsDirectory.equals(path.getParent())) {
            throw new IllegalArgumentException("Preset path escapes presets directory: " + id);
        }
        return path;
    }

    boolean isPresetFilePresent(String id) {
        return Files.exists(presetFile(id), LinkOption.NOFOLLOW_LINKS);
    }

    synchronized String allocatePresetId(String baseId) throws ConfigStorageException {
        if (!Files.exists(presetsDirectory, LinkOption.NOFOLLOW_LINKS)) {
            if (!ConfigCodec.isValidPresetId(baseId)) {
                return "preset";
            }
            return baseId;
        }
        validateOwnedDirectory(presetsDirectory);
        String base = ConfigCodec.isValidPresetId(baseId) ? baseId : "preset";
        for (int suffix = 1; suffix <= MAX_PRESET_ID_SUFFIX; suffix++) {
            String suffixText = suffix == 1 ? "" : "-" + suffix;
            int allowedBaseLength = ConfigCodec.MAX_PRESET_ID_LENGTH - suffixText.length();
            String candidateBase = base.length() > allowedBaseLength
                    ? base.substring(0, Math.max(1, allowedBaseLength)) : base;
            while (candidateBase.endsWith("-") && candidateBase.length() > 1) {
                candidateBase = candidateBase.substring(0, candidateBase.length() - 1);
            }
            String candidate = candidateBase + suffixText;
            if (!ConfigCodec.isValidPresetId(candidate)) {
                continue;
            }
            if (!isPresetFilePresent(candidate)) {
                return candidate;
            }
        }
        throw new ConfigStorageException("Could not allocate a free file name for preset");
    }

    DecodedPreset readPreset(String id) throws ConfigStorageException {
        Path file = presetFile(id);
        requireRegularNonSymlinkFile(file, "Preset");
        long modified = 0L;
        try {
            modified = Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis();
        } catch (IOException ignored) {
            // fallback timestamp remains zero
        }
        String raw = readText(file);
        try {
            ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(raw, id, modified);
            return new DecodedPreset(decoded.getInfo(), decoded.getSnapshot(), decoded.getWarnings());
        } catch (ConfigCodec.ConfigFormatException error) {
            throw new ConfigStorageException("Preset '" + id + "' is invalid: " + error.getMessage(), error);
        }
    }

    List<DecodedPreset> scanPresets(List<String> warnings) throws ConfigStorageException {
        if (!Files.exists(presetsDirectory, LinkOption.NOFOLLOW_LINKS)) {
            return Collections.emptyList();
        }
        validateOwnedDirectory(presetsDirectory);
        List<DecodedPreset> result = new ArrayList<DecodedPreset>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(presetsDirectory)) {
            for (Path entry : stream) {
                String fileName = entry.getFileName() == null ? "" : entry.getFileName().toString();
                if (!fileName.endsWith(JSON_SUFFIX)) {
                    continue;
                }
                String id = fileName.substring(0, fileName.length() - JSON_SUFFIX.length());
                if (!ConfigCodec.isValidPresetId(id)) {
                    continue;
                }
                try {
                    if (!Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(entry)) {
                        warnings.add("Skipping non-regular preset file '" + fileName + "'");
                        continue;
                    }
                    long modified = 0L;
                    try {
                        modified = Files.getLastModifiedTime(entry, LinkOption.NOFOLLOW_LINKS).toMillis();
                    } catch (IOException ignored) {
                        // fallback timestamp remains zero
                    }
                    String raw = readText(entry);
                    ConfigCodec.DecodedPreset decoded = ConfigCodec.decodePreset(raw, id, modified);
                    result.add(new DecodedPreset(decoded.getInfo(), decoded.getSnapshot(), decoded.getWarnings()));
                } catch (ConfigCodec.ConfigFormatException invalid) {
                    warnings.add("Ignoring corrupt or unknown preset file '" + fileName + "': " + invalid.getMessage());
                } catch (ConfigStorageException unreadable) {
                    warnings.add("Ignoring unreadable preset file '" + fileName + "': " + unreadable.getMessage());
                }
            }
        } catch (IOException error) {
            throw new ConfigStorageException("Could not scan presets directory: " + safeMessage(error), error);
        }
        Collections.sort(result, new Comparator<DecodedPreset>() {
            @Override
            public int compare(DecodedPreset first, DecodedPreset second) {
                int byName = first.getInfo().getDisplayName().compareToIgnoreCase(second.getInfo().getDisplayName());
                return byName != 0 ? byName : first.getInfo().getId().compareTo(second.getInfo().getId());
            }
        });
        return result;
    }

    DecodedState readState() throws ConfigStorageException {
        if (!Files.exists(stateFile, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        requireRegularNonSymlinkFile(stateFile, "State");
        String raw = readText(stateFile);
        try {
            ConfigCodec.DecodedState decoded = ConfigCodec.decodeState(raw);
            return new DecodedState(decoded.getActivePresetId(), decoded.getActivePresetName(),
                    decoded.getUpdatedAt(), decoded.getWarnings());
        } catch (ConfigCodec.ConfigFormatException error) {
            throw new ConfigStorageException("State file is invalid: " + error.getMessage(), error);
        }
    }

    void writePreset(String id, String displayName, long createdAt, long updatedAt, ConfigSnapshot snapshot)
            throws ConfigStorageException {
        Path file = presetFile(id);
        ensureDirectories();
        String json = ConfigCodec.encodePreset(id, displayName, createdAt, updatedAt, snapshot);
        writeAtomic(file, json, ConfigCodec.KIND_PRESET);
    }

    void writeState(String activePresetId, String activePresetName, long updatedAt) throws ConfigStorageException {
        ensureDirectories();
        String json = ConfigCodec.encodeState(activePresetId, activePresetName, updatedAt);
        writeAtomic(stateFile, json, ConfigCodec.KIND_STATE);
    }

    void deletePreset(String id) throws ConfigStorageException {
        Path file = presetFile(id);
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ConfigStorageException("Preset file does not exist: " + id);
        }
        requireRegularNonSymlinkFile(file, "Preset");
        if (!isOwnedFile(file, ConfigCodec.KIND_PRESET)) {
            throw new ConfigStorageException("Refusing to delete unknown or invalid preset file: " + id);
        }
        try {
            Files.delete(file);
        } catch (IOException error) {
            throw new ConfigStorageException("Could not delete preset '" + id + "': " + safeMessage(error), error);
        }
    }

    boolean isOwnedFile(Path file, String expectedKind) {
        try {
            if (!file.toAbsolutePath().normalize().startsWith(root)) {
                return false;
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(file)) {
                return false;
            }
            return ConfigCodec.isOwnedByKind(readText(file), expectedKind);
        } catch (ConfigStorageException | RuntimeException ignored) {
            return false;
        }
    }

    private void writeAtomic(Path target, String content, String expectedKind) throws ConfigStorageException {
        ensureWithinRoot(target);
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            requireRegularNonSymlinkFile(target, "Existing target");
            if (!isOwnedFile(target, expectedKind)) {
                throw new ConfigStorageException(
                        "Refusing to overwrite unknown, unreadable or newer file: " + target.getFileName());
            }
        }
        Path temporary = null;
        try {
            for (int attempt = 0; attempt < 8 && temporary == null; attempt++) {
                Path candidate = target.resolveSibling("." + target.getFileName() + "."
                        + UUID.randomUUID() + ".tmp").normalize();
                ensureWithinRoot(candidate);
                if (!Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
                    temporary = candidate;
                }
            }
            if (temporary == null) {
                throw new ConfigStorageException("Could not allocate temporary config file");
            }
            byte[] bytes = content.getBytes(UTF_8);
            try (FileOutputStream output = new FileOutputStream(temporary.toFile())) {
                output.write(bytes);
                output.flush();
                output.getFD().sync();
            }
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException error) {
            throw new ConfigStorageException("Could not write " + target.getFileName() + ": "
                    + safeMessage(error), error);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // best-effort cleanup of our own temp file
                }
            }
        }
    }

    private void ensureDirectories() throws ConfigStorageException {
        try {
            if (Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
                validateOwnedDirectory(root);
            } else {
                Files.createDirectories(root);
            }
            if (Files.exists(presetsDirectory, LinkOption.NOFOLLOW_LINKS)) {
                validateOwnedDirectory(presetsDirectory);
            } else {
                Files.createDirectories(presetsDirectory);
            }
        } catch (IOException error) {
            throw new ConfigStorageException("Could not prepare config directories: " + safeMessage(error), error);
        }
    }

    private void validateOwnedDirectory(Path directory) throws ConfigStorageException {
        if (Files.isSymbolicLink(directory)
                || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new ConfigStorageException("Config path is not a real directory: " + directory);
        }
    }

    private void requireRegularNonSymlinkFile(Path file, String label) throws ConfigStorageException {
        if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ConfigStorageException(label + " file does not exist: " + file.getFileName());
        }
        if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ConfigStorageException(label + " path is not a regular file: " + file.getFileName());
        }
    }

    private String readText(Path file) throws ConfigStorageException {
        ensureWithinRoot(file.toAbsolutePath().normalize());
        try {
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new ConfigStorageException("Config file does not exist: " + file.getFileName());
            }
            if (Files.isSymbolicLink(file) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                throw new ConfigStorageException("Config path is not a regular file: " + file.getFileName());
            }
            long size = Files.size(file);
            if (size > MAX_FILE_BYTES) {
                throw new ConfigStorageException("Config file is too large: " + file.getFileName());
            }
            byte[] bytes = Files.readAllBytes(file);
            if (bytes.length > MAX_FILE_BYTES) {
                throw new ConfigStorageException("Config file is too large: " + file.getFileName());
            }
            return new String(bytes, UTF_8);
        } catch (IOException error) {
            throw new ConfigStorageException("Could not read " + file.getFileName() + ": "
                    + safeMessage(error), error);
        }
    }

    private void ensureWithinRoot(Path path) {
        Path normalized = path.toAbsolutePath().normalize();
        if (!normalized.startsWith(root)) {
            throw new IllegalArgumentException("Config path escapes config root: " + path);
        }
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }

    static final class DecodedPreset {
        private final ConfigPresetInfo info;
        private final ConfigSnapshot snapshot;
        private final List<String> warnings;

        DecodedPreset(ConfigPresetInfo info, ConfigSnapshot snapshot, List<String> warnings) {
            this.info = info;
            this.snapshot = snapshot;
            this.warnings = warnings;
        }

        ConfigPresetInfo getInfo() {
            return info;
        }

        ConfigSnapshot getSnapshot() {
            return snapshot;
        }

        List<String> getWarnings() {
            return warnings;
        }
    }

    static final class DecodedState {
        private final String activePresetId;
        private final String activePresetName;
        private final long updatedAt;
        private final List<String> warnings;

        DecodedState(String activePresetId, String activePresetName, long updatedAt, List<String> warnings) {
            this.activePresetId = activePresetId;
            this.activePresetName = activePresetName;
            this.updatedAt = updatedAt;
            this.warnings = warnings;
        }

        String getActivePresetId() {
            return activePresetId;
        }

        String getActivePresetName() {
            return activePresetName;
        }

        long getUpdatedAt() {
            return updatedAt;
        }

        List<String> getWarnings() {
            return warnings;
        }
    }
}

package com.spyglass.client.config;

import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.module.ModuleManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Asynchronous configuration and preset manager.
 *
 * <p>All file I/O and JSON parsing/serialization happen on one daemon I/O
 * thread. Capturing a snapshot from live objects is a quick in-memory operation
 * on the caller/client thread, and applying a loaded snapshot is queued to the
 * client thread and drained from Forge's client tick. No disk access ever occurs
 * on the rendering or client tick thread.</p>
 */
public final class ConfigManager {
    private static final Logger LOGGER = LogManager.getLogger("spyglassclient-config");
    public static final String DEFAULT_PRESET_ID = "default";
    public static final String DEFAULT_PRESET_NAME = "Default";

    private volatile ConfigEventListener eventListener;

    public void setEventListener(ConfigEventListener eventListener) {
        this.eventListener = eventListener;
    }

    private void notifyEvent(boolean success, String message) {
        ConfigEventListener listener = eventListener;
        if (listener != null) {
            try {
                listener.onConfigOperation(success, message);
            } catch (RuntimeException ignored) {
                // Notification adapters must never break configuration operations.
            }
        }
    }

    private final ModuleManager moduleManager;
    private final HUDManager hudManager;
    private final ConfigStorage storage;
    private final ExecutorService worker;
    private final ConcurrentLinkedQueue<Runnable> clientTasks = new ConcurrentLinkedQueue<Runnable>();
    private final AtomicReference<List<ConfigPresetInfo>> presets =
            new AtomicReference<List<ConfigPresetInfo>>(Collections.<ConfigPresetInfo>emptyList());
    private final Object presetLock = new Object();

    private volatile boolean started;
    private volatile boolean ready;
    private volatile String activePresetId;
    private volatile ConfigPresetInfo activePresetInfo;
    private volatile String lastError;
    private CompletableFuture<ConfigResult<ConfigPresetInfo>> startFuture;

    public ConfigManager(Path configRoot, ModuleManager moduleManager, HUDManager hudManager) {
        this.storage = new ConfigStorage(configRoot);
        this.moduleManager = Objects.requireNonNull(moduleManager, "Module manager must not be null");
        this.hudManager = Objects.requireNonNull(hudManager, "HUD manager must not be null");
        this.worker = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable runnable) {
                Thread thread = new Thread(runnable, "spyglass-config-io");
                thread.setDaemon(true);
                return thread;
            }
        });
    }

    public Path getConfigRoot() {
        return storage.getRoot();
    }

    /**
     * Last-known presets cache; never performs file I/O. Updated asynchronously.
     */
    public List<ConfigPresetInfo> getPresets() {
        return presets.get();
    }

    public String getActivePresetId() {
        return activePresetId;
    }

    public ConfigPresetInfo getActivePreset() {
        return activePresetInfo;
    }

    public boolean isReady() {
        return ready;
    }

    public String getLastError() {
        return lastError;
    }

    /**
     * Starts background loading of the last-used preset (or creates/loads the
     * default one when no usable configuration exists).
     */
    public synchronized CompletableFuture<ConfigResult<ConfigPresetInfo>> startAsync() {
        if (startFuture != null) {
            return startFuture;
        }
        if (worker.isShutdown()) {
            return failedFuture("Config manager is shut down");
        }
        started = true;
        final ConfigSnapshot defaults = ConfigBindings.capture(moduleManager, hudManager);
        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future =
                new CompletableFuture<ConfigResult<ConfigPresetInfo>>();
        startFuture = future;
        submit(new Runnable() {
            @Override
            public void run() {
                doStart(defaults, future);
            }
        }, future);
        return future;
    }

    /**
     * Saves the current live modules/settings/HUD state into the active preset.
     * File IO happens asynchronously on the config worker thread.
     */
    public CompletableFuture<ConfigResult<ConfigPresetInfo>> saveActiveAsync() {
        if (!ready || activePresetId == null || activePresetInfo == null) {
            return failedFuture("Config system is not ready; no active preset to save");
        }
        final String id = activePresetId;
        final ConfigPresetInfo info = activePresetInfo;
        final ConfigSnapshot snapshot = ConfigBindings.capture(moduleManager, hudManager);
        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future =
                new CompletableFuture<ConfigResult<ConfigPresetInfo>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doSave(id, info, snapshot, future);
            }
        }, future);
        return future;
    }

    /**
     * Creates a new preset from the current live state without switching to it.
     */
    public CompletableFuture<ConfigResult<ConfigPresetInfo>> createPresetAsync(String displayName) {
        final String name = requestedName(displayName);
        if (name == null) {
            return failedFuture("Preset name must be non-blank and at most "
                    + ConfigCodec.MAX_DISPLAY_NAME_LENGTH + " visible characters");
        }
        final ConfigSnapshot snapshot = ConfigBindings.capture(moduleManager, hudManager);
        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future =
                new CompletableFuture<ConfigResult<ConfigPresetInfo>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doCreate(name, snapshot, future);
            }
        }, future);
        return future;
    }

    /**
     * Reads a preset by id or display name without changing live state.
     */
    public CompletableFuture<ConfigResult<ConfigSnapshot>> readPresetAsync(String identifier) {
        final String target = normalizedIdentifier(identifier);
        if (target == null) {
            return failedFuture("Preset identifier must not be blank");
        }
        final CompletableFuture<ConfigResult<ConfigSnapshot>> future =
                new CompletableFuture<ConfigResult<ConfigSnapshot>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doRead(target, future);
            }
        }, future);
        return future;
    }

    /**
     * Saves the current active preset (best effort), reads the target preset on
     * the I/O thread, then applies it on the client thread.
     */
    public CompletableFuture<ConfigResult<ConfigPresetInfo>> switchPresetAsync(String identifier) {
        final String target = normalizedIdentifier(identifier);
        if (target == null) {
            return failedFuture("Preset identifier must not be blank");
        }
        if (!ready || activePresetId == null || activePresetInfo == null) {
            return failedFuture("Config system is not ready; cannot switch presets yet");
        }
        final String previousId = activePresetId;
        final ConfigPresetInfo previousInfo = activePresetInfo;
        final ConfigSnapshot currentSnapshot = ConfigBindings.capture(moduleManager, hudManager);
        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future =
                new CompletableFuture<ConfigResult<ConfigPresetInfo>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doSwitch(target, previousId, previousInfo, currentSnapshot, future);
            }
        }, future);
        return future;
    }

    /**
     * Deletes a non-active, valid Spyglass preset file.
     */
    public CompletableFuture<ConfigResult<ConfigPresetInfo>> deletePresetAsync(String identifier) {
        final String target = normalizedIdentifier(identifier);
        if (target == null) {
            return failedFuture("Preset identifier must not be blank");
        }
        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future =
                new CompletableFuture<ConfigResult<ConfigPresetInfo>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doDelete(target, future);
            }
        }, future);
        return future;
    }

    /**
     * Re-scans the presets directory on the worker thread and refreshes the cache.
     */
    public CompletableFuture<ConfigResult<List<ConfigPresetInfo>>> refreshPresetsAsync() {
        final CompletableFuture<ConfigResult<List<ConfigPresetInfo>>> future =
                new CompletableFuture<ConfigResult<List<ConfigPresetInfo>>>();
        submit(new Runnable() {
            @Override
            public void run() {
                doRefresh(future);
            }
        }, future);
        return future;
    }

    /**
     * Drains tasks that must run on the Minecraft client thread (applying a
     * loaded config). Call from Forge's client tick; never blocks.
     */
    public void tick() {
        Runnable task;
        while ((task = clientTasks.poll()) != null) {
            try {
                task.run();
            } catch (Throwable error) {
                lastError = "Client config task failed: " + safeMessage(error);
                LOGGER.error("Client config task failed", error);
            }
        }
    }

    /**
     * Stops the background worker. Primarily for tests and orderly game exit;
     * does not block render threads during normal gameplay.
     */
    public void shutdown() {
        worker.shutdown();
        try {
            worker.awaitTermination(5L, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        tick();
    }

    private void doStart(final ConfigSnapshot defaults,
                         final CompletableFuture<ConfigResult<ConfigPresetInfo>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            ConfigStorage.DecodedState storedState = null;
            try {
                storedState = storage.readState();
                if (storedState != null) {
                    warnings.addAll(storedState.getWarnings());
                }
            } catch (ConfigStorageException error) {
                warnings.add(error.getMessage());
            }

            List<ConfigStorage.DecodedPreset> scanned = new ArrayList<ConfigStorage.DecodedPreset>();
            try {
                scanned.addAll(storage.scanPresets(warnings));
            } catch (ConfigStorageException error) {
                warnings.add(error.getMessage());
            }

            ConfigStorage.DecodedPreset chosen = null;
            if (storedState != null) {
                chosen = resolve(scanned, storedState.getActivePresetId());
                if (chosen == null) {
                    warnings.add("Last-used preset '" + storedState.getActivePresetId()
                            + "' is missing or unreadable; using fallback");
                }
            }
            if (chosen == null) {
                chosen = resolve(scanned, DEFAULT_PRESET_ID);
            }
            if (chosen == null && !scanned.isEmpty()) {
                chosen = scanned.get(0);
            }
            if (chosen == null) {
                String newId = storage.allocatePresetId(DEFAULT_PRESET_ID);
                long now = System.currentTimeMillis();
                storage.writePreset(newId, DEFAULT_PRESET_NAME, now, now, defaults);
                ConfigPresetInfo created = new ConfigPresetInfo(newId, DEFAULT_PRESET_NAME, now, now);
                chosen = new ConfigStorage.DecodedPreset(created, defaults, Collections.<String>emptyList());
                scanned.add(chosen);
                warnings.add("Created default configuration preset '" + newId + "'");
            }

            final ConfigStorage.DecodedPreset selected = chosen;
            publishScanned(scanned);
            warnings.addAll(selected.getWarnings());
            final List<String> startupWarnings = new ArrayList<String>(warnings);
            enqueueClientApply(selected, future, startupWarnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not initialize config: " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not initialize config: " + safeMessage(error), warnings);
        }
    }

    private void enqueueClientApply(final ConfigStorage.DecodedPreset selected,
                                    final CompletableFuture<ConfigResult<ConfigPresetInfo>> future,
                                    final List<String> initialWarnings) {
        enqueueClientTask(new Runnable() {
            @Override
            public void run() {
                final List<String> warnings = new ArrayList<String>(initialWarnings);
                warnings.addAll(ConfigBindings.applyTo(selected.getSnapshot(), moduleManager, hudManager));
                final ConfigPresetInfo info = selected.getInfo();
                activePresetId = info.getId();
                activePresetInfo = info;
                ready = true;
                lastError = null;
                updateCachedPreset(info);
                if (worker.isShutdown()) {
                    finishResult(future, info, "Loaded preset '" + info.getDisplayName() + "'", warnings);
                    return;
                }
                try {
                    worker.execute(new Runnable() {
                        @Override
                        public void run() {
                            List<String> finalWarnings = new ArrayList<String>(warnings);
                            try {
                                storage.writeState(info.getId(), info.getDisplayName(), System.currentTimeMillis());
                            } catch (ConfigStorageException stateError) {
                                finalWarnings.add("Could not update state file: " + stateError.getMessage());
                            }
                            logWarnings("load preset '" + info.getId() + "'", finalWarnings);
                            finishResult(future, info, "Loaded preset '" + info.getDisplayName() + "'", finalWarnings);
                        }
                    });
                } catch (RejectedExecutionException rejected) {
                    finishResult(future, info, "Loaded preset '" + info.getDisplayName() + "'", warnings);
                }
            }
        }, future);
    }

    private void doSave(final String id, final ConfigPresetInfo info, final ConfigSnapshot snapshot,
                        final CompletableFuture<ConfigResult<ConfigPresetInfo>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            long now = System.currentTimeMillis();
            storage.writePreset(id, info.getDisplayName(), info.getCreatedAt(), now, snapshot);
            ConfigPresetInfo updated = new ConfigPresetInfo(id, info.getDisplayName(), info.getCreatedAt(), now);
            updateCachedPreset(updated);
            if (id.equals(activePresetId)) {
                activePresetInfo = updated;
            }
            finishResult(future, updated, "Saved preset '" + updated.getDisplayName() + "'", warnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not save preset '" + info.getDisplayName() + "': " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not save preset '" + info.getDisplayName() + "': " + safeMessage(error), warnings);
        }
    }

    private void doCreate(final String displayName, final ConfigSnapshot snapshot,
                          final CompletableFuture<ConfigResult<ConfigPresetInfo>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
            publishScanned(scanned);
            for (ConfigStorage.DecodedPreset preset : scanned) {
                if (preset.getInfo().getDisplayName().equalsIgnoreCase(displayName)) {
                    fail(future, "A preset named '" + preset.getInfo().getDisplayName() + "' already exists", warnings);
                    return;
                }
            }
            String baseId = ConfigCodec.slugify(displayName);
            String id = storage.allocatePresetId(baseId);
            long now = System.currentTimeMillis();
            storage.writePreset(id, displayName, now, now, snapshot);
            ConfigPresetInfo info = new ConfigPresetInfo(id, displayName, now, now);
            addCachedPreset(info);
            finishResult(future, info, "Created preset '" + displayName + "' (" + id + ")", warnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not create preset '" + displayName + "': " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not create preset '" + displayName + "': " + safeMessage(error), warnings);
        }
    }

    private void doRead(final String identifier, final CompletableFuture<ConfigResult<ConfigSnapshot>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
            publishScanned(scanned);
            ConfigStorage.DecodedPreset target = resolve(scanned, identifier);
            if (target == null) {
                fail(future, "Preset not found: " + identifier, warnings);
                return;
            }
            ConfigStorage.DecodedPreset fresh = storage.readPreset(target.getInfo().getId());
            warnings.addAll(fresh.getWarnings());
            updateCachedPreset(fresh.getInfo());
            finishResult(future, fresh.getSnapshot(), "Read preset '" + fresh.getInfo().getDisplayName() + "'", warnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not read preset '" + identifier + "': " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not read preset '" + identifier + "': " + safeMessage(error), warnings);
        }
    }

    private void doSwitch(final String identifier, final String previousId, final ConfigPresetInfo previousInfo,
                          final ConfigSnapshot currentSnapshot,
                          final CompletableFuture<ConfigResult<ConfigPresetInfo>> future) {
        final List<String> warnings = new ArrayList<String>();
        try {
            List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
            publishScanned(scanned);
            ConfigStorage.DecodedPreset target = resolve(scanned, identifier);
            if (target == null) {
                fail(future, "Preset not found: " + identifier, warnings);
                return;
            }
            if (previousId != null && previousInfo != null && currentSnapshot != null) {
                try {
                    long now = System.currentTimeMillis();
                    storage.writePreset(previousId, previousInfo.getDisplayName(), previousInfo.getCreatedAt(),
                            now, currentSnapshot);
                    updateCachedPreset(new ConfigPresetInfo(previousId, previousInfo.getDisplayName(),
                            previousInfo.getCreatedAt(), now));
                } catch (ConfigStorageException saveError) {
                    warnings.add("Could not auto-save current preset '" + previousInfo.getDisplayName()
                            + "': " + saveError.getMessage());
                }
            }
            final ConfigStorage.DecodedPreset selected = storage.readPreset(target.getInfo().getId());
            warnings.addAll(selected.getWarnings());
            final List<String> initialWarnings = new ArrayList<String>(warnings);
            enqueueClientApply(selected, future, initialWarnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not switch preset to '" + identifier + "': " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not switch preset to '" + identifier + "': " + safeMessage(error), warnings);
        }
    }

    private void doDelete(final String identifier, final CompletableFuture<ConfigResult<ConfigPresetInfo>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
            publishScanned(scanned);
            ConfigStorage.DecodedPreset target = resolve(scanned, identifier);
            if (target == null) {
                fail(future, "Preset not found: " + identifier, warnings);
                return;
            }
            if (target.getInfo().getId().equals(activePresetId)) {
                fail(future, "Cannot delete the active preset '" + target.getInfo().getDisplayName()
                        + "'; switch to another preset first", warnings);
                return;
            }
            storage.deletePreset(target.getInfo().getId());
            removeCachedPreset(target.getInfo().getId());
            finishResult(future, target.getInfo(), "Deleted preset '" + target.getInfo().getDisplayName() + "'", warnings);
        } catch (ConfigStorageException error) {
            fail(future, "Could not delete preset '" + identifier + "': " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not delete preset '" + identifier + "': " + safeMessage(error), warnings);
        }
    }

    private void doRefresh(final CompletableFuture<ConfigResult<List<ConfigPresetInfo>>> future) {
        List<String> warnings = new ArrayList<String>();
        try {
            List<ConfigStorage.DecodedPreset> scanned = storage.scanPresets(warnings);
            publishScanned(scanned);
            List<ConfigPresetInfo> list = infos(scanned);
            logWarnings("refresh presets", warnings);
            future.complete(ConfigResult.success(list, "Refreshed preset list", warnings));
        } catch (ConfigStorageException error) {
            fail(future, "Could not scan presets: " + error.getMessage(), warnings);
        } catch (RuntimeException error) {
            fail(future, "Could not scan presets: " + safeMessage(error), warnings);
        }
    }

    private void enqueueClientTask(final Runnable task, final CompletableFuture<?> future) {
        clientTasks.add(new Runnable() {
            @Override
            public void run() {
                try {
                    task.run();
                } catch (Throwable error) {
                    failUnchecked(future, "Client config apply failed: " + safeMessage(error));
                }
            }
        });
    }

    private <T> void submit(final Runnable task, final CompletableFuture<ConfigResult<T>> future) {
        try {
            worker.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        task.run();
                    } catch (Throwable error) {
                        fail(future, "Config task failed: " + safeMessage(error), null);
                    }
                }
            });
        } catch (RejectedExecutionException rejected) {
            fail(future, "Config manager is shut down", null);
        }
    }

    private <T> void finishResult(CompletableFuture<ConfigResult<T>> future, T value,
                                  String message, List<String> warnings) {
        LOGGER.info("Config: {}", message);
        if (warnings == null || warnings.isEmpty()) {
            future.complete(ConfigResult.success(value, message));
        } else {
            future.complete(ConfigResult.success(value, message, warnings));
        }
        notifyEvent(true, message);
    }

    private <T> void fail(CompletableFuture<ConfigResult<T>> future, String message, List<String> warnings) {
        lastError = message;
        LOGGER.warn(message);
        future.complete(ConfigResult.<T>failure(message, warnings));
        notifyEvent(false, message);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void failUnchecked(CompletableFuture<?> future, String message) {
        lastError = message;
        LOGGER.warn(message);
        if (!future.isDone()) {
            CompletableFuture raw = future;
            raw.complete(ConfigResult.failure(message));
        }
    }

    private void logWarnings(String context, List<String> warnings) {
        for (String warning : warnings) {
            LOGGER.warn("Config {}: {}", context, warning);
        }
    }

    private static ConfigStorage.DecodedPreset resolve(List<ConfigStorage.DecodedPreset> scanned,
                                                       String identifier) {
        if (identifier == null) {
            return null;
        }
        String wanted = identifier.trim();
        if (wanted.isEmpty()) {
            return null;
        }
        for (ConfigStorage.DecodedPreset preset : scanned) {
            if (preset.getInfo().getId().equalsIgnoreCase(wanted)) {
                return preset;
            }
        }
        for (ConfigStorage.DecodedPreset preset : scanned) {
            if (preset.getInfo().getDisplayName().equalsIgnoreCase(wanted)) {
                return preset;
            }
        }
        return null;
    }

    private static List<ConfigPresetInfo> infos(List<ConfigStorage.DecodedPreset> scanned) {
        List<ConfigPresetInfo> list = new ArrayList<ConfigPresetInfo>(scanned.size());
        for (ConfigStorage.DecodedPreset preset : scanned) {
            list.add(preset.getInfo());
        }
        Collections.sort(list, new java.util.Comparator<ConfigPresetInfo>() {
            @Override
            public int compare(ConfigPresetInfo first, ConfigPresetInfo second) {
                int byName = first.getDisplayName().compareToIgnoreCase(second.getDisplayName());
                return byName != 0 ? byName : first.getId().compareTo(second.getId());
            }
        });
        return Collections.unmodifiableList(list);
    }

    private void publishScanned(List<ConfigStorage.DecodedPreset> scanned) {
        synchronized (presetLock) {
            List<ConfigPresetInfo> list = new ArrayList<ConfigPresetInfo>(scanned.size());
            for (ConfigStorage.DecodedPreset preset : scanned) {
                list.add(preset.getInfo());
            }
            publishSorted(list);
        }
    }

    private void addCachedPreset(ConfigPresetInfo info) {
        synchronized (presetLock) {
            List<ConfigPresetInfo> list = new ArrayList<ConfigPresetInfo>(presets.get());
            removeById(list, info.getId());
            list.add(info);
            publishSorted(list);
        }
    }

    private void updateCachedPreset(ConfigPresetInfo info) {
        synchronized (presetLock) {
            List<ConfigPresetInfo> list = new ArrayList<ConfigPresetInfo>(presets.get());
            boolean replaced = false;
            for (int index = 0; index < list.size(); index++) {
                if (list.get(index).getId().equals(info.getId())) {
                    list.set(index, info);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                list.add(info);
            }
            publishSorted(list);
        }
    }

    private void removeCachedPreset(String id) {
        synchronized (presetLock) {
            List<ConfigPresetInfo> list = new ArrayList<ConfigPresetInfo>(presets.get());
            removeById(list, id);
            publishSorted(list);
        }
    }

    private static void removeById(List<ConfigPresetInfo> list, String id) {
        for (int index = list.size() - 1; index >= 0; index--) {
            if (list.get(index).getId().equals(id)) {
                list.remove(index);
            }
        }
    }

    private void publishSorted(List<ConfigPresetInfo> list) {
        Collections.sort(list, new java.util.Comparator<ConfigPresetInfo>() {
            @Override
            public int compare(ConfigPresetInfo first, ConfigPresetInfo second) {
                int byName = first.getDisplayName().compareToIgnoreCase(second.getDisplayName());
                return byName != 0 ? byName : first.getId().compareTo(second.getId());
            }
        });
        presets.set(Collections.unmodifiableList(list));
    }

    private static String requestedName(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int visibleCharacters = 0;
        for (int index = 0; index < trimmed.length(); index++) {
            char character = trimmed.charAt(index);
            if (character >= 32 && character != 127 && ++visibleCharacters > ConfigCodec.MAX_DISPLAY_NAME_LENGTH) {
                return null;
            }
        }
        // Reject names that would only become empty after control-character cleanup.
        String cleaned = ConfigCodec.sanitizeDisplayName(trimmed, null);
        return cleaned == null ? null : cleaned;
    }

    private static String normalizedIdentifier(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static <T> CompletableFuture<ConfigResult<T>> failedFuture(String message) {
        CompletableFuture<ConfigResult<T>> future = new CompletableFuture<ConfigResult<T>>();
        future.complete(ConfigResult.<T>failure(message));
        return future;
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }

}

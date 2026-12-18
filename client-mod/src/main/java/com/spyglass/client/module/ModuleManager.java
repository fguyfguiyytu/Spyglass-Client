package com.spyglass.client.module;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Registry and lifecycle coordinator for Spyglass Client modules.
 *
 * <p>This class has no Minecraft dependency, so registration, lookup and
 * dispatch rules can be tested without starting the game. The Forge event
 * adapter forwards keyboard and client tick events to this manager.</p>
 *
 * <p>Module names are unique ignoring case. Registration order is preserved
 * for deterministic lookups and iteration.</p>
 */
public final class ModuleManager {
    private final List<Module> modules = new ArrayList<Module>();
    private final Map<String, Module> modulesByName = new LinkedHashMap<String, Module>();
    private final List<ModuleStateListener> stateListeners = new ArrayList<ModuleStateListener>();

    /**
     * Registers a module under its name.
     *
     * @throws IllegalArgumentException when a module with that name is already registered
     */
    public void register(Module module) {
        Objects.requireNonNull(module, "Module must not be null");
        String key = normalizeName(module.getName());
        Module existing = modulesByName.get(key);
        if (existing != null) {
            throw new IllegalArgumentException(
                    "A module named '" + existing.getName() + "' is already registered");
        }
        modulesByName.put(key, module);
        modules.add(module);
    }

    public void registerAll(Module... modules) {
        Objects.requireNonNull(modules, "Modules must not be null");
        for (Module module : modules) {
            register(module);
        }
    }

    /**
     * Removes a module. An enabled module is disabled first so it releases any
     * client state it acquired while active.
     *
     * @return {@code true} if this manager contained the module
     */
    public boolean unregister(Module module) {
        if (module == null) {
            return false;
        }
        String key = normalizeName(module.getName());
        if (modulesByName.get(key) != module) {
            return false;
        }
        module.setEnabled(false);
        modulesByName.remove(key);
        modules.remove(module);
        return true;
    }

    /**
     * Finds a registered module by display name, ignoring surrounding whitespace
     * and case.
     *
     * @return the module, or {@code null} when no module has that name
     */
    public Module getModuleByName(String name) {
        if (name == null) {
            return null;
        }
        String key = normalizeName(name);
        if (key.isEmpty()) {
            return null;
        }
        return modulesByName.get(key);
    }

    /**
     * Returns a snapshot of all modules in registration order.
     */
    public List<Module> getModules() {
        return immutableSnapshot(modules);
    }

    /**
     * Returns a snapshot of modules in the given category, in registration order.
     */
    public List<Module> getModules(ModuleCategory category) {
        Objects.requireNonNull(category, "Module category must not be null");
        List<Module> matching = new ArrayList<Module>();
        for (Module module : modules) {
            if (module.getCategory() == category) {
                matching.add(module);
            }
        }
        return Collections.unmodifiableList(matching);
    }

    /**
     * Returns a snapshot of enabled modules in registration order.
     */
    public List<Module> getEnabledModules() {
        List<Module> active = new ArrayList<Module>();
        for (Module module : modules) {
            if (module.isEnabled()) {
                active.add(module);
            }
        }
        return Collections.unmodifiableList(active);
    }

    public int getModuleCount() {
        return modules.size();
    }

    public void addStateListener(ModuleStateListener listener) {
        if (listener != null && !stateListeners.contains(listener)) {
            stateListeners.add(listener);
        }
    }

    /**
     * Toggles a registered module and notifies UI listeners when its state
     * actually changed. Used by shortcuts and ClickGUI.
     */
    public void toggleModule(Module module) {
        if (module == null || !isRegistered(module)) {
            return;
        }
        boolean before = module.isEnabled();
        module.toggle();
        boolean after = module.isEnabled();
        if (before != after) {
            for (int index = 0; index < stateListeners.size(); index++) {
                try {
                    stateListeners.get(index).onModuleStateChanged(module, after);
                } catch (RuntimeException ignored) {
                    // Listener failures must never break module toggling.
                }
            }
        }
    }

    /**
     * Toggles every module whose shortcut matches a single key press.
     *
     * <p>The caller supplies edge-triggered presses; the Forge adapter filters
     * key releases and screens before calling this method. Unbound shortcuts
     * are never activated.</p>
     */
    public void onKeyPressed(int keyCode) {
        if (keyCode <= Keybind.UNBOUND) {
            return;
        }
        for (Module module : new ArrayList<Module>(modules)) {
            // A lifecycle callback may unregister another module (or register a
            // replacement); never act on an entry that is no longer registered.
            if (isRegistered(module) && module.getKeybind().matches(keyCode)) {
                toggleModule(module);
            }
        }
    }

    /**
     * Forwards one client tick to enabled modules. Called by the Forge adapter
     * only for the {@code END} phase of a client tick.
     */
    public void onClientTick() {
        for (Module module : new ArrayList<Module>(modules)) {
            if (isRegistered(module)) {
                module.dispatchClientTick();
            }
        }
    }

    private boolean isRegistered(Module module) {
        return modulesByName.get(normalizeName(module.getName())) == module;
    }

    private static String normalizeName(String name) {
        return name.trim().toLowerCase(Locale.ROOT);
    }

    private static List<Module> immutableSnapshot(List<Module> source) {
        return Collections.unmodifiableList(new ArrayList<Module>(source));
    }
}

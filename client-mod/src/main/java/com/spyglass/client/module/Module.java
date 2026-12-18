package com.spyglass.client.module;

import com.spyglass.client.module.setting.Setting;
import org.lwjgl.input.Keyboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Base class for every Spyglass Client module.
 *
 * <p>A module owns its state transition in {@link #setEnabled(boolean)} and
 * subclasses react through {@link #onEnable()}, {@link #onDisable()} and
 * {@link #onClientTick()}. Each concrete feature belongs in its own subclass
 * and file; {@link ModuleRegistry} only composes those classes.</p>
 *
 * <p>Modules start disabled and with an unbound shortcut. Registration is
 * handled separately by {@link ModuleManager}.</p>
 */
public abstract class Module {
    private final String name;
    private final String description;
    private final ModuleCategory category;
    private final List<Setting<?>> settings = new ArrayList<Setting<?>>();
    private final int defaultKeyCode;

    private volatile Keybind keybind;
    private volatile boolean enabled;

    protected Module(String name, String description, ModuleCategory category) {
        this(name, description, category, new Keybind());
    }

    protected Module(String name, String description, ModuleCategory category, Keybind keybind) {
        this.name = requireText(name, "Module name");
        this.description = Objects.requireNonNull(description, "Module description must not be null").trim();
        this.category = Objects.requireNonNull(category, "Module category must not be null");
        this.keybind = Objects.requireNonNull(keybind, "Module keybind must not be null");
        this.defaultKeyCode = keybind.getKeyCode();
    }

    public final String getName() {
        return name;
    }

    public final String getDescription() {
        return description;
    }

    public final ModuleCategory getCategory() {
        return category;
    }

    public final Keybind getKeybind() {
        return keybind;
    }

    public final void setKeybind(Keybind keybind) {
        this.keybind = Objects.requireNonNull(keybind, "Module keybind must not be null");
    }

    /**
     * Constructor-time shortcut used as the default when restoring a config.
     */
    public final int getDefaultKeyCode() {
        return defaultKeyCode;
    }

    /**
     * Restores this module's initial runtime state: disabled, default shortcut
     * and default values for every setting. Used by configuration snapshots.
     */
    public final void resetToDefaults() {
        if (enabled) {
            setEnabled(false);
        }
        keybind.setKeyCode(defaultKeyCode);
        for (Setting<?> setting : settings) {
            setting.reset();
        }
    }

    /**
     * Returns an unmodifiable view of the settings in registration order.
     */
    public final List<Setting<?>> getSettings() {
        return Collections.unmodifiableList(new ArrayList<Setting<?>>(settings));
    }

    /**
     * Looks up one of this module's settings by its display name, ignoring case.
     *
     * @return the setting, or {@code null} when this module has no such setting
     */
    public final Setting<?> getSetting(String name) {
        if (name == null) {
            return null;
        }
        String wanted = name.trim();
        for (Setting<?> setting : settings) {
            if (setting.getName().equalsIgnoreCase(wanted)) {
                return setting;
            }
        }
        return null;
    }

    /**
     * Registers a setting owned by this module and returns it for field assignment.
     * Setting names are unique within a module, ignoring case.
     */
    protected final <S extends Setting<?>> S addSetting(S setting) {
        Objects.requireNonNull(setting, "Setting must not be null");
        if (getSetting(setting.getName()) != null) {
            throw new IllegalArgumentException(
                    "Module '" + name + "' already has a setting named '" + setting.getName() + "'");
        }
        settings.add(setting);
        return setting;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    /**
     * Enables or disables this module. Repeated calls with the current state
     * are ignored. Lifecycle hooks run once per transition and observe the new
     * state; if a hook throws, the state is rolled back before rethrowing.
     */
    public final void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }

        this.enabled = enabled;
        try {
            if (enabled) {
                onEnable();
            } else {
                onDisable();
            }
        } catch (RuntimeException e) {
            this.enabled = !enabled;
            throw e;
        } catch (Error e) {
            this.enabled = !enabled;
            throw e;
        }
    }

    public final void toggle() {
        setEnabled(!enabled);
    }

    /**
     * Called once after this module becomes enabled.
     */
    protected void onEnable() {
    }

    /**
     * Called once after this module becomes disabled.
     */
    protected void onDisable() {
    }

    /**
     * Called at the end of each client tick while this module is enabled.
     */
    protected void onClientTick() {
    }

    final void dispatchClientTick() {
        if (enabled) {
            onClientTick();
        }
    }

    private static String requireText(String text, String label) {
        Objects.requireNonNull(text, label + " must not be null");
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return trimmed;
    }
}

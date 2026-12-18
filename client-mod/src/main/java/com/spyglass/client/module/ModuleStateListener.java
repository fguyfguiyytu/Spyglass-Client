package com.spyglass.client.module;

/**
 * Notified when a module is toggled through {@link ModuleManager} input paths
 * (shortcut or ClickGUI), not when configuration snapshots reset state.
 */
public interface ModuleStateListener {
    void onModuleStateChanged(Module module, boolean enabled);
}

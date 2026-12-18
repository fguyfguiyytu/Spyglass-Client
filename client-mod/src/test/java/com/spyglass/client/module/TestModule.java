package com.spyglass.client.module;

import java.util.ArrayList;
import java.util.List;

/**
 * Test double that records lifecycle and tick callbacks.
 */
public class TestModule extends Module {
    final List<String> events = new ArrayList<String>();
    private int tickCount;
    boolean failOnEnable;
    boolean failOnDisable;
    Runnable onEnableAction;

    public TestModule(String name, ModuleCategory category) {
        this(name, category, new Keybind());
    }

    public TestModule(String name, ModuleCategory category, Keybind keybind) {
        super(name, "  Test module description  ", category, keybind);
    }

    @Override
    protected void onEnable() {
        events.add("enable:" + isEnabled());
        if (failOnEnable) {
            throw new IllegalStateException("enable failed");
        }
        if (onEnableAction != null) {
            onEnableAction.run();
        }
    }

    @Override
    protected void onDisable() {
        events.add("disable:" + isEnabled());
        if (failOnDisable) {
            throw new IllegalStateException("disable failed");
        }
    }

    @Override
    protected void onClientTick() {
        tickCount++;
        events.add("tick");
    }

    public int getTickCount() {
        return tickCount;
    }
}

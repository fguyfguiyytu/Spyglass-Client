package com.spyglass.client.config;

import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.Objects;

/**
 * Forge 1.8.9 client-thread adapter for {@link ConfigManager}.
 *
 * <p>Runs at HIGHEST priority on the END phase so loaded configuration is
 * applied before module client-tick logic in the same tick. Only in-memory
 * queued runnables are drained here; no file I/O occurs on the client thread.</p>
 */
public final class ConfigClientHandler {
    private final ConfigManager configManager;

    public ConfigClientHandler(ConfigManager configManager) {
        this.configManager = Objects.requireNonNull(configManager, "Config manager must not be null");
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            configManager.tick();
        }
    }
}

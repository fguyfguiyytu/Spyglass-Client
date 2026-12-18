package com.spyglass.client.config;

import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.module.ModuleManager;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Shared asynchronous pumping helpers for configuration tests.
 */
final class ConfigTestSupport {
    private ConfigTestSupport() {
    }

    static <T> T await(ConfigManager manager, CompletableFuture<T> future) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8L);
        while (!future.isDone()) {
            manager.tick();
            if (System.nanoTime() > deadline) {
                manager.tick();
                if (future.isDone()) {
                    break;
                }
                throw new AssertionError("Timed out waiting for async config operation");
            }
            Thread.sleep(2L);
        }
        manager.tick();
        try {
            return future.get(5L, TimeUnit.SECONDS);
        } catch (ExecutionException error) {
            Throwable cause = error.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new AssertionError(cause);
        } catch (TimeoutException error) {
            throw new AssertionError("Future did not complete", error);
        }
    }

    static ConfigResult<ConfigPresetInfo> awaitPreset(ConfigManager manager,
                                                      CompletableFuture<ConfigResult<ConfigPresetInfo>> future)
            throws Exception {
        return await(manager, future);
    }

    static void startAndAwait(ConfigManager manager) throws Exception {
        ConfigResult<ConfigPresetInfo> result = await(manager, manager.startAsync());
        if (!result.isSuccess()) {
            throw new AssertionError("Expected startup success: " + result.getMessage());
        }
    }

    static final class Fixture {
        final ModuleManager modules = new ModuleManager();
        final HUDManager huds = new HUDManager();
        final ConfigTestModule main = new ConfigTestModule("Main Module", 19);
        final ConfigTestModule secondary = new ConfigTestModule("Second Module", 33);
        final ConfigTestHud hud = new ConfigTestHud("testhud");
        final CrosshairHud crosshair = new CrosshairHud();

        Fixture() {
            modules.registerAll(main, secondary);
            huds.registerAll(hud, crosshair);
        }

        ConfigManager newManager(java.nio.file.Path root) {
            return new ConfigManager(root, modules, huds);
        }
    }
}

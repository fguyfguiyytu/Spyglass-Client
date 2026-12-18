package com.spyglass.client;

import com.spyglass.client.config.ConfigClientHandler;
import com.spyglass.client.config.ConfigCommand;
import com.spyglass.client.config.ConfigManager;
import com.spyglass.client.clickgui.ClickGuiHandler;
import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.HudEditorHandler;
import com.spyglass.client.hud.HudRegistry;
import com.spyglass.client.hud.HudRenderHandler;
import com.spyglass.client.input.ClientEventHandler;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.ModuleRegistry;
import com.spyglass.client.module.ModuleStateListener;
import com.spyglass.client.notification.NotificationManager;
import com.spyglass.client.notification.NotificationOverlay;
import com.spyglass.client.notification.NotificationType;
import com.spyglass.client.hud.TargetTracker;
import com.spyglass.client.render.AnimationManager;
import com.spyglass.client.render.RenderManager;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;

/**
 * Main entry point for Spyglass Client.
 *
 * <p>The entry point wires the module system to Forge and owns its manager.
 * Concrete modules live in their own classes under {@code module.modules} and
 * are composed by {@link ModuleRegistry}; this class never implements features
 * itself.</p>
 */
@Mod(
        modid = SpyglassClient.MOD_ID,
        name = SpyglassClient.MOD_NAME,
        version = SpyglassClient.VERSION,
        acceptedMinecraftVersions = "[1.8.9]",
        clientSideOnly = true
)
public final class SpyglassClient {
    public static final String MOD_ID = "spyglassclient";
    public static final String MOD_NAME = "Spyglass Client";
    public static final String VERSION = "0.1.0";
    public static final String MINECRAFT_VERSION = "1.8.9";
    public static final String FORGE_VERSION = "11.15.1.2318";

    private static final Logger LOGGER = LogManager.getLogger(MOD_ID);
    private static final ModuleManager MODULE_MANAGER = new ModuleManager();
    private static final ClientEventHandler CLIENT_EVENT_HANDLER = new ClientEventHandler(MODULE_MANAGER);
    private static final RenderManager RENDER_MANAGER = RenderManager.getInstance();
    private static final HUDManager HUD_MANAGER = new HUDManager();
    private static final HudRenderHandler HUD_RENDER_HANDLER = new HudRenderHandler(HUD_MANAGER);
    private static final HudEditorHandler HUD_EDITOR_HANDLER = new HudEditorHandler(HUD_MANAGER);
    private static final ClickGuiHandler CLICK_GUI_HANDLER = new ClickGuiHandler(MODULE_MANAGER);
    private static volatile ConfigManager configManager;

    static {
        ModuleRegistry.registerBuiltinModules(MODULE_MANAGER);
        HudRegistry.registerBuiltinComponents(HUD_MANAGER);
    }

    /**
     * Returns the module registry used by the running game client.
     */
    public static ModuleManager getModuleManager() {
        return MODULE_MANAGER;
    }

    /**
     * Returns the shared render facade for client rendering callbacks.
     */
    public static RenderManager getRenderManager() {
        return RENDER_MANAGER;
    }

    /**
     * Returns the shared HUD registry, layout engine and click tracker.
     */
    public static HUDManager getHudManager() {
        return HUD_MANAGER;
    }

    /**
     * Returns the asynchronous configuration manager, or {@code null} before
     * Forge pre-initialization has completed.
     */
    public static ConfigManager getConfigManager() {
        return configManager;
    }

    /**
     * Returns the unified animation registry/scheduler used by client screens.
     * Screens must release their own key prefix when closed.
     */
    public static AnimationManager getAnimationManager() {
        return AnimationManager.getInstance();
    }

    @Mod.EventHandler
    public void onPreInitialization(FMLPreInitializationEvent event) {
        LOGGER.info(
                "Initializing {} v{} for Minecraft {} (Forge {})",
                MOD_NAME,
                VERSION,
                MINECRAFT_VERSION,
                FORGE_VERSION
        );
        MinecraftForge.EVENT_BUS.register(CLIENT_EVENT_HANDLER);
        MinecraftForge.EVENT_BUS.register(HUD_RENDER_HANDLER);
        MinecraftForge.EVENT_BUS.register(HUD_EDITOR_HANDLER);
        MinecraftForge.EVENT_BUS.register(CLICK_GUI_HANDLER);
        MinecraftForge.EVENT_BUS.register(TargetTracker.getInstance());
        MinecraftForge.EVENT_BUS.register(new NotificationOverlay());

        MODULE_MANAGER.addStateListener(new ModuleStateListener() {
            @Override
            public void onModuleStateChanged(Module module, boolean enabled) {
                String message = module.getName() + (enabled ? " enabled" : " disabled");
                if (enabled) {
                    NotificationManager.success("Module", message);
                } else {
                    NotificationManager.info("Module", message);
                }
            }
        });
        Module notifications = MODULE_MANAGER.getModuleByName("Notifications");
        if (notifications != null) {
            notifications.setEnabled(true);
        }
        Module theme = MODULE_MANAGER.getModuleByName("Theme");
        if (theme != null) {
            theme.setEnabled(true);
        }

        Path configRoot = event.getModConfigurationDirectory().toPath().resolve(MOD_ID);
        ConfigManager manager = new ConfigManager(configRoot, MODULE_MANAGER, HUD_MANAGER);
        manager.setEventListener((success, message) -> {
            if (success) {
                NotificationManager.success("Configuration", message);
            } else {
                NotificationManager.error("Configuration", message);
            }
        });
        configManager = manager;
        MinecraftForge.EVENT_BUS.register(new ConfigClientHandler(manager));
        ClientCommandHandler.instance.registerCommand(new ConfigCommand(manager));
        manager.startAsync();
        LOGGER.info("Config system loading preset asynchronously from {}", configRoot);

        LOGGER.info("Module system ready with {} built-in modules.", MODULE_MANAGER.getModuleCount());
        LOGGER.info("HUD system ready with {} built-in components.", HUD_MANAGER.getComponentCount());
    }

    @Mod.EventHandler
    public void onInitialization(FMLInitializationEvent event) {
        LOGGER.info("{} v{} initialized successfully.", MOD_NAME, VERSION);
    }
}

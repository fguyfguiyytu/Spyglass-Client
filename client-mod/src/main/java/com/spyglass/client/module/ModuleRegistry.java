package com.spyglass.client.module;

import com.spyglass.client.module.modules.movement.AutoSprintModule;
import com.spyglass.client.module.modules.render.ArmorStatusModule;
import com.spyglass.client.module.modules.render.BlockOverlayModule;
import com.spyglass.client.module.modules.render.DirectionHudModule;
import com.spyglass.client.module.modules.render.FirstPersonAnimationsModule;
import com.spyglass.client.module.modules.render.FreelookModule;
import com.spyglass.client.module.modules.render.FullbrightModule;
import com.spyglass.client.module.modules.render.HitIndicatorModule;
import com.spyglass.client.module.modules.render.HudThemeModule;
import com.spyglass.client.module.modules.render.ItemPhysicsModule;
import com.spyglass.client.module.modules.render.MotionBlurModule;
import com.spyglass.client.module.modules.render.ScoreboardHudModule;
import com.spyglass.client.module.modules.render.ThemeModule;
import com.spyglass.client.module.modules.render.ZoomModule;
import com.spyglass.client.module.modules.misc.NotificationModule;

import java.util.Objects;

/**
 * Composition root for Spyglass Client's built-in modules.
 *
 * <p>Adding a feature means adding a focused {@link Module} subclass in its own
 * file and one registration line here (or registering it from another
 * composition root). The manager itself never needs to know concrete types.</p>
 */
public final class ModuleRegistry {
    private ModuleRegistry() {
    }

    /**
     * Registers the modules shipped with Spyglass Client. Registration is
     * intentionally separate from construction so tests and future plugins can
     * compose their own managers.
     */
    public static void registerBuiltinModules(ModuleManager manager) {
        Objects.requireNonNull(manager, "Module manager must not be null");
        manager.registerAll(
                new AutoSprintModule(),
                new FullbrightModule(),
                new HudThemeModule(),
                new NotificationModule(),
                new ThemeModule(),
                new HitIndicatorModule(),
                new DirectionHudModule(),
                new ArmorStatusModule(),
                new ZoomModule(),
                new ItemPhysicsModule(),
                new FirstPersonAnimationsModule(),
                new MotionBlurModule(),
                new ScoreboardHudModule(),
                new BlockOverlayModule(),
                new FreelookModule()
        );
    }
}

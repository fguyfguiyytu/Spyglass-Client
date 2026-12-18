package com.spyglass.client.hud;

import com.spyglass.client.hud.components.ArmorHud;
import com.spyglass.client.hud.components.CoordinatesHud;
import com.spyglass.client.hud.components.CpsHud;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.hud.components.FpsHud;
import com.spyglass.client.hud.components.KeystrokesHud;
import com.spyglass.client.hud.components.ModuleListHud;
import com.spyglass.client.hud.components.PingHud;
import com.spyglass.client.hud.components.PotionHud;
import com.spyglass.client.hud.components.TargetHud;

import java.util.Objects;

/**
 * Composition root for the built-in HUD widgets. Each component is implemented
 * in its own class; the manager itself contains no widget-specific logic.
 */
public final class HudRegistry {
    private HudRegistry() {
    }

    public static void registerBuiltinComponents(HUDManager manager) {
        Objects.requireNonNull(manager, "HUD manager must not be null");
        manager.registerAll(
                new FpsHud(),
                new CpsHud(),
                new PingHud(),
                new CoordinatesHud(),
                new KeystrokesHud(),
                new ArmorHud(),
                new PotionHud(),
                new CrosshairHud(),
                new TargetHud(),
                new ModuleListHud()
        );
    }
}

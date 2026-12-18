package com.spyglass.client.config;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;

/**
 * Minimal HUD component for config capture/apply tests.
 */
final class ConfigTestHud extends HUDComponent {
    ConfigTestHud(String id) {
        super(id, "Test HUD " + id, "Config test HUD", 0.25F, 0.75F);
    }

    @Override
    public int getWidth(HUDContext context) {
        return 50;
    }

    @Override
    public int getHeight(HUDContext context) {
        return 20;
    }

    @Override
    protected void render(HUDContext context) {
        // Config tests do not render.
    }
}

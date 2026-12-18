package com.spyglass.client.hud;

import com.spyglass.client.render.RenderColor;

import java.util.ArrayList;
import java.util.List;

final class StubHud extends HUDComponent {
    final List<String> events = new ArrayList<String>();
    int baseWidth;
    int baseHeight;
    boolean failOnEnable;
    boolean failOnDisable;

    StubHud(String id) {
        this(id, "Stub " + id, "  Stub HUD component  ", 0.25F, 0.75F, 74, 22);
    }

    StubHud(String id, String displayName, String description,
            float defaultX, float defaultY, int baseWidth, int baseHeight) {
        super(id, displayName, description, defaultX, defaultY);
        this.baseWidth = baseWidth;
        this.baseHeight = baseHeight;
    }

    @Override
    public int getWidth(HUDContext context) {
        return baseWidth;
    }

    @Override
    public int getHeight(HUDContext context) {
        return baseHeight;
    }

    @Override
    protected void render(HUDContext context) {
        events.add("render");
    }

    @Override
    protected void onEnable() {
        events.add("enable:" + isEnabled());
        if (failOnEnable) {
            throw new IllegalStateException("enable failed");
        }
    }

    @Override
    protected void onDisable() {
        events.add("disable:" + isEnabled());
        if (failOnDisable) {
            throw new IllegalStateException("disable failed");
        }
    }

    RenderColor exposedFade(RenderColor color) {
        return fade(color);
    }
}

package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class RenderManagerTest {
    @Test
    public void exposesSharedStatelessInstance() {
        RenderManager manager = RenderManager.getInstance();

        assertNotNull(manager);
        assertSame(manager, RenderManager.getInstance());
        assertSame(RenderManager.INSTANCE, manager);
        assertEquals(1.5F, RenderManager.DEFAULT_PANEL_RADIUS, 0.0F);
    }

    @Test
    public void createsAnimationsWithDefaultOrExplicitEasing() {
        RenderManager manager = RenderManager.getInstance();

        Animation defaultEased = manager.createAnimation(0.25F);
        assertEquals(0.25F, defaultEased.getDurationSeconds(), 0.0F);
        assertSame(Easing.EASE_OUT_CUBIC, defaultEased.getEasing());

        Animation linear = manager.createAnimation(0.5F, Easing.LINEAR).start();
        assertEquals(0.5F, linear.getDurationSeconds(), 0.0F);
        assertSame(Easing.LINEAR, linear.getEasing());
        assertEquals(0.5F, linear.update(0.25F), 0.00001F);
        assertThrows(NullPointerException.class, () -> manager.createAnimation(0.5F, null));
        assertThrows(IllegalArgumentException.class, () -> manager.createAnimation(0.0F));
    }

    @Test
    public void interpolatesColoursThroughTheSharedPalette() {
        RenderManager manager = RenderManager.getInstance();

        RenderColor midway = manager.lerpColor(CyberPalette.CYAN, CyberPalette.MAGENTA, 0.5F);

        assertEquals(CyberPalette.CYAN.lerp(CyberPalette.MAGENTA, 0.5F), midway);
        assertEquals(255, midway.getAlpha());
        assertThrows(NullPointerException.class, () -> manager.lerpColor(null, CyberPalette.CYAN, 0.5F));
    }
}

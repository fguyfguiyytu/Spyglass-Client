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
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertThrows;

public class HudRegistryTest {
    private static final List<String> EXPECTED_IDS = Arrays.asList(
            "fps", "cps", "ping", "coordinates", "keystrokes", "armor", "potion", "crosshair", "target", "active_modules");

    @Test
    public void registersTenSeparateEnabledComponentsInStableOrder() {
        HUDManager manager = new HUDManager();
        HudRegistry.registerBuiltinComponents(manager);
        assertEquals(10, manager.getComponentCount());
        assertEquals(EXPECTED_IDS.size(), manager.getEnabledComponents().size());
        Class<?>[] expectedTypes = {
                FpsHud.class, CpsHud.class, PingHud.class, CoordinatesHud.class, KeystrokesHud.class,
                ArmorHud.class, PotionHud.class, CrosshairHud.class, TargetHud.class, ModuleListHud.class
        };
        Set<String> ids = new HashSet<String>();
        for (int index = 0; index < EXPECTED_IDS.size(); index++) {
            String id = EXPECTED_IDS.get(index);
            HUDComponent component = manager.getComponentById(id);
            assertNotNull(id, component);
            assertEquals(expectedTypes[index], component.getClass());
            assertTrue(component.isEnabled());
            ids.add(component.getId());
        }
        assertEquals(10, ids.size());
        assertNotNull(manager.getClickTracker());
        assertThrows(NullPointerException.class, () -> HudRegistry.registerBuiltinComponents(null));
    }

    @Test
    public void builtinsUseHybridLinearCornerSlotsAndDefaults() {
        HUDManager manager = new HUDManager();
        HudRegistry.registerBuiltinComponents(manager);
        for (HUDComponent component : manager.getComponents()) {
            assertEquals(1.0F, component.getScale(), 0.0F);
            assertEquals(1.0F, component.getOpacity(), 0.0F);
            assertTrue(component.getPositionX() >= 0.0F && component.getPositionX() <= 1.0F);
            assertTrue(component.getPositionY() >= 0.0F && component.getPositionY() <= 1.0F);
            if (component instanceof CrosshairHud) {
                assertEquals(HudStyle.TEXT_PRIMARY, component.getColor());
                assertFalse(component.isBackgroundEnabled());
                assertFalse(component.isDraggable());
            } else {
                assertEquals(HudStyle.ACCENT, component.getColor());
                assertTrue(component.isBackgroundEnabled());
                assertTrue(component.isDraggable());
            }
        }
        assertEquals(0.015F, manager.getComponentById("fps").getPositionX(), 0.0F);
        assertEquals(0.985F, manager.getComponentById("cps").getPositionX(), 0.0F);
        assertEquals(0.47F, manager.getComponentById("cps").getPositionY(), 0.0F);
        assertEquals(0.37F, manager.getComponentById("ping").getPositionX(), 0.0F);
        assertEquals(0.055F, manager.getComponentById("ping").getPositionY(), 0.0F);
        assertEquals(0.015F, manager.getComponentById("coordinates").getPositionX(), 0.0F);
        assertEquals(0.17F, manager.getComponentById("coordinates").getPositionY(), 0.0F);
        assertEquals(0.982F, manager.getComponentById("keystrokes").getPositionY(), 0.0F);
        assertEquals(0.68F, manager.getComponentById("potion").getPositionY(), 0.0F);
        assertEquals(0.985F, manager.getComponentById("active_modules").getPositionX(), 0.0F);
        assertEquals(0.018F, manager.getComponentById("active_modules").getPositionY(), 0.0F);
        assertEquals(0.5F, manager.getComponentById("crosshair").getPositionX(), 0.0F);
        assertEquals(0.5F, manager.getComponentById("crosshair").getPositionY(), 0.0F);
    }

    @Test
    public void renderHandlerRequiresManager() {
        HUDManager manager = new HUDManager();
        assertNotNull(new HudRenderHandler(manager));
        assertThrows(NullPointerException.class, () -> new HudRenderHandler(null));
    }
}
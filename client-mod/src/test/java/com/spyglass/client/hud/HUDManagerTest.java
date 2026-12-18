package com.spyglass.client.hud;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class HUDManagerTest {
    private static final long MS = 1_000_000L;

    @Test
    public void registersComponentsInOrderAndLooksThemUpByNormalisedId() {
        HUDManager manager = new HUDManager();
        StubHud fps = new StubHud("fps");
        StubHud cps = new StubHud("cps");

        manager.register(fps);
        manager.register(cps);

        assertEquals(2, manager.getComponentCount());
        assertEquals(Arrays.asList(fps, cps), manager.getComponents());
        assertSame(fps, manager.getComponentById("fps"));
        assertSame(fps, manager.getComponentById("  FPS  "));
        assertSame(cps, manager.getComponentById("Cps"));
        assertNull(manager.getComponentById("ping"));
        assertNull(manager.getComponentById(null));
        assertNull(manager.getComponentById("   "));
        assertThrows(UnsupportedOperationException.class, () -> manager.getComponents().clear());
    }

    @Test
    public void registerAllAndDuplicateProtectionPreserveExistingRegistration() {
        HUDManager manager = new HUDManager();
        StubHud first = new StubHud("fps");
        StubHud duplicate = new StubHud(" FPS ");
        StubHud third = new StubHud("ping");

        manager.registerAll(first, third);
        assertEquals(2, manager.getComponentCount());
        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class, () -> manager.register(duplicate));
        assertTrue(error.getMessage().contains("fps"));
        assertEquals(2, manager.getComponentCount());
        assertSame(first, manager.getComponentById("fps"));
        assertThrows(NullPointerException.class, () -> manager.register(null));
        assertThrows(NullPointerException.class, () -> manager.registerAll((HUDComponent[]) null));
    }

    @Test
    public void unregisterDisablesComponentAndRemovesItFromLookup() {
        HUDManager manager = new HUDManager();
        StubHud component = new StubHud("cps");
        manager.register(component);

        assertTrue(manager.unregister(component));
        assertFalse(component.isEnabled());
        assertEquals(Arrays.asList("disable:false"), component.events);
        assertEquals(0, manager.getComponentCount());
        assertNull(manager.getComponentById("cps"));
        assertFalse(manager.unregister(component));
        assertFalse(manager.unregister(new StubHud("cps")));
        assertFalse(manager.unregister(null));
    }

    @Test
    public void enabledSnapshotTracksFutureChangesWithoutThrowingOnMutation() {
        HUDManager manager = new HUDManager();
        StubHud a = new StubHud("a");
        StubHud b = new StubHud("b");
        StubHud c = new StubHud("c");
        manager.registerAll(a, b, c);
        a.disable();
        c.disable();

        assertEquals(Arrays.asList(b), manager.getEnabledComponents());
        List<HUDComponent> snapshot = manager.getEnabledComponents();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.remove(b));
        assertEquals(Arrays.asList(b), manager.getEnabledComponents());
        assertThrows(UnsupportedOperationException.class, () -> manager.getEnabledComponents().add(a));

        a.enable();
        c.enable();
        assertEquals(Arrays.asList(a, b, c), manager.getEnabledComponents());
        b.disable();
        assertEquals(Arrays.asList(a, c), manager.getEnabledComponents());
    }

    @Test
    public void mousePressesAreForwardedToInjectedTracker() {
        final long[] now = {0L};
        ClickTracker tracker = new ClickTracker(() -> now[0]);
        HUDManager manager = new HUDManager(tracker);
        assertSame(tracker, manager.getClickTracker());

        manager.recordMouseClick(ClickTracker.LEFT_BUTTON);
        now[0] = 250L * MS;
        manager.recordMouseClick(ClickTracker.LEFT_BUTTON);
        manager.recordMouseClick(ClickTracker.RIGHT_BUTTON);
        manager.recordMouseClick(42);

        assertEquals(2, tracker.getLeftCps());
        assertEquals(1, tracker.getRightCps());
        assertEquals(3, tracker.getTotalCps());
        now[0] = 1_000L * MS;
        assertEquals(1, tracker.getLeftCps());
        assertEquals(1, tracker.getRightCps());
        assertThrows(NullPointerException.class, () -> new HUDManager(null));
    }

    @Test
    public void resetDefaultLayoutRestoresPositionStyleAndVisibilityForEveryWidget() {
        HUDManager manager = new HUDManager();
        StubHud fps = new StubHud("fps");
        StubHud cps = new StubHud("cps");
        manager.registerAll(fps, cps);
        fps.setPosition(0.9F, 0.1F);
        fps.setScale(1.5F);
        fps.setOpacity(0.6F);
        fps.setBackgroundEnabled(false);
        fps.setColor(com.spyglass.client.render.CyberPalette.MAGENTA);
        fps.disable();
        cps.setPosition(0.1F, 0.9F);
        cps.setScale(2.0F);
        cps.disable();

        manager.resetDefaultLayout();

        for (HUDComponent component : manager.getComponents()) {
            assertTrue(component.isEnabled());
            assertEquals(0.25F, component.getPositionX(), 0.0F);
            assertEquals(0.75F, component.getPositionY(), 0.0F);
            assertEquals(1.0F, component.getScale(), 0.0F);
            assertEquals(1.0F, component.getOpacity(), 0.0F);
            assertTrue(component.isBackgroundEnabled());
            assertSame(HudStyle.ACCENT, component.getColor());
        }
    }

    @Test
    public void editModeFlagTracksEditorSessionIndependentlyOfComponentState() {
        HUDManager manager = new HUDManager();
        StubHud fps = new StubHud("fps");
        manager.register(fps);
        assertFalse(manager.isEditModeActive());
        manager.setEditModeActive(true);
        assertTrue(manager.isEditModeActive());
        assertTrue(fps.isEnabled());
        manager.setEditModeActive(false);
        assertFalse(manager.isEditModeActive());
    }
}

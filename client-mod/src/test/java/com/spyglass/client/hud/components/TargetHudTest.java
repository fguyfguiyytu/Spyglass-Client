package com.spyglass.client.hud.components;

import com.spyglass.client.hud.ClickTracker;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HUDManager;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.hud.TargetProbe;
import com.spyglass.client.hud.TargetSelector;
import com.spyglass.client.hud.TargetSnapshot;
import com.spyglass.client.hud.TargetTracker;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class TargetHudTest {
    @Test
    public void crosshairWinsAndLastAttackedTargetIsRememberedOnlyWhileValid() {
        TargetProbe crosshair = TargetProbe.from(1, "Alice", true, 3.0D);
        TargetProbe attacked = TargetProbe.from(2, "Bob", true, 4.0D);
        long now = 10_000_000_000L;

        assertSame(crosshair, TargetSelector.select(crosshair, attacked, now, now - 1_000_000_000L));
        assertSame(attacked, TargetSelector.select(null, attacked, now, now - 1_000_000_000L));
        assertSame(attacked, TargetSelector.select(TargetProbe.from(1, "Dead", false, 2.0D),
                attacked, now, now - 1_000_000_000L));
        // Far or dead candidates are never valid targets.
        assertFalse(TargetProbe.from(3, "Far", true, 9.0D).isUsable());
        assertFalse(TargetProbe.from(3, "ZeroHealth", false, 2.0D).isUsable());
        assertFalse(TargetProbe.from(3, "  ", true, 2.0D).isUsable());
        assertNull(TargetSelector.select(null, TargetProbe.from(3, "Far", true, 9.0D), now, now));
        // Stale attack memory expires after five seconds.
        assertNull(TargetSelector.select(null, attacked, now, now - TargetSelector.ATTACK_MEMORY_NANOS - 1L));
        assertNull(TargetSelector.select(null, null, now, now));
    }

    @Test
    public void previewIsVisibleInEditorOnlyAndShowsAllFlagsByDefault() {
        TargetTracker.getInstance().clear();
        TargetHud target = new TargetHud();
        HUDContext normal = new HUDContext(427, 240, 2, null, new ClickTracker(), false, 0.016F);
        HUDContext editor = new HUDContext(427, 240, 2, null, new ClickTracker(), true, 0.016F);

        assertNull(TargetTracker.getInstance().getSnapshot());
        assertEquals(0, target.getWidth(normal));
        assertEquals(0, target.getHeight(normal));
        assertEquals((int) Math.ceil(TargetHud.CARD_WIDTH), target.getWidth(editor));
        assertTrue(target.getHeight(editor) > 40);
        assertTrue(target.isShowName());
        assertTrue(target.isShowHealth());
        assertTrue(target.isShowDistance());
        assertTrue(target.isShowArmor());
        assertTrue(target.isShowPlayerHead());
        assertTrue(target.isHealthAnimation());
        assertEquals(HudStyle.ACCENT, target.getColor());
    }

    @Test
    public void snapshotCopiesHealthArmorAndResetsComponentFlags() {
        TargetSnapshot snapshot = new TargetSnapshot(7, "Alex", 12.5F, 20.0F, 2.0F, 3.4D, true, null,
                new net.minecraft.item.ItemStack[0]);
        assertEquals("Alex", snapshot.getName());
        assertEquals(12.5F, snapshot.getHealth(), 0.0F);
        assertEquals(0.625F, snapshot.getHealthFraction(), 0.0001F);
        assertTrue(snapshot.isHurt());
        assertEquals(4, snapshot.getArmor().length);
        assertFalse(snapshot.hasArmor());

        TargetHud target = new TargetHud();
        target.setShowName(false);
        target.setShowHealth(false);
        target.setShowDistance(false);
        target.setShowArmor(false);
        target.setShowPlayerHead(false);
        target.setHealthAnimation(false);
        target.setLocked(true);
        target.setLayer(5);
        target.resetComponentDefaults();
        assertTrue(target.isShowName());
        assertTrue(target.isShowHealth());
        assertTrue(target.isShowArmor());
        assertTrue(target.isHealthAnimation());
        assertFalse(target.isLocked());
        assertEquals(0, target.getLayer());
    }

    @Test
    public void hudManagerSupportsLockAndLayerOrdering() {
        HUDManager manager = new HUDManager();
        FpsHud fps = new FpsHud();
        CpsHud cps = new CpsHud();
        TargetHud target = new TargetHud();
        manager.registerAll(fps, cps, target);
        assertSame(fps, manager.getOrderedComponents().get(0));
        assertTrue(manager.moveComponentOrder(target, -1));
        assertSame(target, manager.getOrderedComponents().get(1));
        assertTrue(manager.moveComponentOrder(target, -1));
        assertSame(target, manager.getOrderedComponents().get(0));
        assertFalse(manager.moveComponentOrder(target, -1));
        target.setLocked(true);
        target.setLayer(7);
        manager.resetDefaultLayout();
        assertFalse(target.isLocked());
        assertEquals(0, target.getLayer());
        assertNotNull(manager.getComponentById(TargetHud.ID));
    }
}

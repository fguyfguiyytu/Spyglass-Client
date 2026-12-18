package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.CyberPalette;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class CrosshairHudTest {
    @Test
    public void defaultsAreCenteredTransparentAndNonDraggable() {
        CrosshairHud crosshair = new CrosshairHud();

        assertEquals("crosshair", crosshair.getId());
        assertEquals(0.5F, crosshair.getPositionX(), 0.0F);
        assertEquals(0.5F, crosshair.getPositionY(), 0.0F);
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, crosshair.getStyle());
        assertEquals(3.0F, crosshair.getGap(), 0.0F);
        assertEquals(4.0F, crosshair.getLength(), 0.0F);
        assertEquals(1.25F, crosshair.getThickness(), 0.0F);
        assertEquals(2.0F, crosshair.getDotSize(), 0.0F);
        assertTrue(crosshair.hasOutline());
        assertFalse(crosshair.isBackgroundEnabled());
        assertFalse(crosshair.isDraggable());
        assertSame(HudStyle.TEXT_PRIMARY, crosshair.getColor());
        assertEquals(16, crosshair.getWidth(null));
        assertEquals(16, crosshair.getHeight(null));
    }

    @Test
    public void geometryCanBeCustomisedWithinSafeLimits() {
        CrosshairHud crosshair = new CrosshairHud();
        crosshair.setStyle(CrosshairHud.CrosshairStyle.CROSS);
        crosshair.setGap(5.0F);
        crosshair.setLength(8.0F);
        crosshair.setThickness(2.0F);
        crosshair.setOutline(false);
        assertEquals(CrosshairHud.CrosshairStyle.CROSS, crosshair.getStyle());
        assertEquals(5.0F, crosshair.getGap(), 0.0F);
        assertEquals(8.0F, crosshair.getLength(), 0.0F);
        assertEquals(2.0F, crosshair.getThickness(), 0.0F);
        assertFalse(crosshair.hasOutline());
        // Extent = gap + length + 1px anti-aliasing margin = 14, doubled = 28.
        assertEquals(28, crosshair.getWidth(null));
        assertEquals(28, crosshair.getHeight(null));

        crosshair.setStyle(CrosshairHud.CrosshairStyle.DOT);
        crosshair.setDotSize(4.0F);
        // Extent = max(1, dot/2) + 1 = 3, doubled = 6.
        assertEquals(6, crosshair.getWidth(null));
        crosshair.setThickness(CrosshairHud.MAX_THICKNESS);
        crosshair.setDotSize(CrosshairHud.MAX_DOT);
        assertEquals(8, crosshair.getWidth(null));
    }

    @Test
    public void invalidStyleAndRangesAreRejectedWithoutMutation() {
        CrosshairHud crosshair = new CrosshairHud();
        assertThrows(NullPointerException.class, () -> crosshair.setStyle(null));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setGap(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setGap(CrosshairHud.MAX_GAP + 0.1F));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setGap(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setLength(0.5F));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setLength(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setThickness(0.2F));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setDotSize(0.5F));
        assertThrows(IllegalArgumentException.class, () -> crosshair.setDotSize(7.0F));
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, crosshair.getStyle());
        assertEquals(3.0F, crosshair.getGap(), 0.0F);
        assertEquals(4.0F, crosshair.getLength(), 0.0F);
        assertEquals(1.25F, crosshair.getThickness(), 0.0F);
        assertEquals(2.0F, crosshair.getDotSize(), 0.0F);
    }

    @Test
    public void resetLayoutRestoresDefaultGeometryColorAndVisibility() {
        CrosshairHud crosshair = new CrosshairHud();
        crosshair.setStyle(CrosshairHud.CrosshairStyle.DOT);
        crosshair.setGap(11.0F);
        crosshair.setLength(12.0F);
        crosshair.setThickness(3.0F);
        crosshair.setDotSize(5.0F);
        crosshair.setOutline(false);
        crosshair.setColor(CyberPalette.MAGENTA);
        crosshair.setBackgroundEnabled(true);
        crosshair.setScale(2.0F);
        crosshair.setOpacity(0.4F);
        crosshair.disable();

        crosshair.resetLayout();

        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, crosshair.getStyle());
        assertEquals(3.0F, crosshair.getGap(), 0.0F);
        assertEquals(4.0F, crosshair.getLength(), 0.0F);
        assertEquals(1.25F, crosshair.getThickness(), 0.0F);
        assertEquals(2.0F, crosshair.getDotSize(), 0.0F);
        assertTrue(crosshair.hasOutline());
        assertSame(HudStyle.TEXT_PRIMARY, crosshair.getColor());
        assertFalse(crosshair.isBackgroundEnabled());
        assertEquals(0.5F, crosshair.getPositionX(), 0.0F);
        assertEquals(0.5F, crosshair.getPositionY(), 0.0F);
        assertEquals(1.0F, crosshair.getScale(), 0.0F);
        assertEquals(1.0F, crosshair.getOpacity(), 0.0F);
        assertFalse(crosshair.isEnabled());
    }
}

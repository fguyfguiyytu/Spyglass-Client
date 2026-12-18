package com.spyglass.client.hud;

import com.spyglass.client.render.CyberPalette;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class HUDComponentTest {
    private static final float TOLERANCE = 0.0001F;

    @Test
    public void newComponentExposesNormalisedMetadataAndDefaults() {
        StubHud component = new StubHud("demo");

        assertEquals("demo", component.getId());
        assertEquals("Stub demo", component.getDisplayName());
        assertEquals("Stub HUD component", component.getDescription());
        assertTrue(component.isEnabled());
        assertEquals(0.25F, component.getPositionX(), 0.0F);
        assertEquals(0.75F, component.getPositionY(), 0.0F);
        assertEquals(0.25F, component.getDefaultPositionX(), 0.0F);
        assertEquals(0.75F, component.getDefaultPositionY(), 0.0F);
        assertEquals(1.0F, component.getScale(), 0.0F);
        assertEquals(1.0F, component.getOpacity(), 0.0F);
        assertTrue(component.isBackgroundEnabled());
        assertTrue(component.isDefaultBackgroundEnabled());
        assertTrue(component.isDraggable());
        assertSame(HudStyle.ACCENT, component.getColor());
        assertEquals(HudStyle.ACCENT, component.getAccentColor());
    }

    @Test
    public void constructorValidatesMetadataAndDefaultPosition() {
        assertThrows(NullPointerException.class,
                () -> new StubHud(null, "name", "desc", 0.0F, 0.0F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("  ", "name", "desc", 0.0F, 0.0F, 1, 1));
        assertThrows(NullPointerException.class,
                () -> new StubHud("id", null, "desc", 0.0F, 0.0F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("id", " ", "desc", 0.0F, 0.0F, 1, 1));
        assertThrows(NullPointerException.class,
                () -> new StubHud("id", "name", null, 0.0F, 0.0F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("id", "name", "desc", -0.01F, 0.0F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("id", "name", "desc", 0.0F, 1.01F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("id", "name", "desc", Float.NaN, 0.0F, 1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new StubHud("id", "name", "desc", 0.0F, Float.POSITIVE_INFINITY, 1, 1));
    }

    @Test
    public void enableDisableAndToggleRunHooksOnlyOnTransitions() {
        StubHud component = new StubHud("lifecycle");

        component.enable();
        assertTrue(component.isEnabled());
        assertTrue(component.events.isEmpty());

        component.disable();
        component.disable();
        assertFalse(component.isEnabled());
        assertEquals(Arrays.asList("disable:false"), component.events);

        component.toggle();
        component.enable();
        assertTrue(component.isEnabled());
        assertEquals(Arrays.asList("disable:false", "enable:true"), component.events);
    }

    @Test
    public void failedLifecycleHooksRollBackEnabledState() {
        StubHud component = new StubHud("failure");
        component.disable();
        component.failOnEnable = true;
        assertThrows(IllegalStateException.class, component::enable);
        assertFalse(component.isEnabled());

        component.failOnEnable = false;
        component.enable();
        component.failOnDisable = true;
        assertThrows(IllegalStateException.class, component::disable);
        assertTrue(component.isEnabled());
    }

    @Test
    public void positionIsNormalisedAndCanBeReset() {
        StubHud component = new StubHud("position");

        component.setPosition(0.0F, 1.0F);
        assertEquals(0.0F, component.getPositionX(), 0.0F);
        assertEquals(1.0F, component.getPositionY(), 0.0F);
        component.setPosition(0.6F, 0.2F);
        assertEquals(0.6F, component.getPositionX(), 0.0F);
        assertEquals(0.2F, component.getPositionY(), 0.0F);
        component.resetPosition();
        assertEquals(0.25F, component.getPositionX(), 0.0F);
        assertEquals(0.75F, component.getPositionY(), 0.0F);

        assertThrows(IllegalArgumentException.class, () -> component.setPosition(-0.1F, 0.5F));
        assertThrows(IllegalArgumentException.class, () -> component.setPosition(0.5F, 1.1F));
        assertThrows(IllegalArgumentException.class, () -> component.setPosition(Float.NaN, 0.5F));
        assertThrows(IllegalArgumentException.class, () -> component.setPosition(0.5F, Float.NEGATIVE_INFINITY));
        assertEquals(0.25F, component.getPositionX(), 0.0F);
    }

    @Test
    public void scaleAcceptsOnlyFinitePositiveValuesUpToSixteen() {
        StubHud component = new StubHud("scale");
        component.setScale(0.5F);
        assertEquals(0.5F, component.getScale(), 0.0F);
        component.setScale(2.0F);
        assertEquals(2.0F, component.getScale(), 0.0F);
        component.setScale(16.0F);
        assertEquals(16.0F, component.getScale(), 0.0F);

        assertThrows(IllegalArgumentException.class, () -> component.setScale(0.0F));
        assertThrows(IllegalArgumentException.class, () -> component.setScale(-1.0F));
        assertThrows(IllegalArgumentException.class, () -> component.setScale(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> component.setScale(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> component.setScale(16.01F));
        assertEquals(16.0F, component.getScale(), 0.0F);
    }

    @Test
    public void colourOpacityAndFadeComposeConsistently() {
        StubHud component = new StubHud("style");
        RenderColor magenta = CyberPalette.MAGENTA.withAlpha(0.8F);

        component.setColor(magenta);
        component.setOpacity(0.5F);

        assertSame(magenta, component.getColor());
        assertEquals(0.5F, component.getOpacity(), 0.0F);
        RenderColor accent = component.getAccentColor();
        assertEquals(magenta.getRed(), accent.getRed());
        assertEquals(magenta.getGreen(), accent.getGreen());
        assertEquals(magenta.getBlue(), accent.getBlue());
        assertEquals(Math.round(255 * 0.8F * 0.5F), accent.getAlpha());
        assertEquals(component.exposedFade(CyberPalette.WARNING),
                CyberPalette.WARNING.multiplyAlpha(0.5F));
        assertTrue(accent.getAlpha() > 0);

        component.setOpacity(1.0F);
        component.setOpacity(0.0F);
        assertEquals(0, component.getAccentColor().getAlpha());
        assertEquals(CyberPalette.WARNING.getRed(), component.exposedFade(CyberPalette.WARNING).getRed());
        assertThrows(IllegalArgumentException.class, () -> component.setOpacity(-0.01F));
        assertThrows(IllegalArgumentException.class, () -> component.setOpacity(1.01F));
        assertThrows(IllegalArgumentException.class, () -> component.setOpacity(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> component.setOpacity(Float.POSITIVE_INFINITY));
        assertThrows(NullPointerException.class, () -> component.setColor(null));
        assertThrows(NullPointerException.class, () -> component.exposedFade(null));
    }

    @Test
    public void effectiveScaleKeepsConfiguredScaleUntilItWouldClip() {
        StubHud component = new StubHud("fit");

        assertEquals(1.0F, component.getEffectiveScale(427, 240, 74, 22), TOLERANCE);
        component.setScale(2.0F);
        assertEquals(2.0F, component.getEffectiveScale(427, 240, 74, 22), TOLERANCE);

        // 200 * 2 = 400 would clip in a 320-wide viewport.
        assertEquals(1.6F, component.getEffectiveScale(320, 240, 200, 100), TOLERANCE);
        // 100 * 2 = 200 would clip in a 180-tall viewport.
        assertEquals(1.8F, component.getEffectiveScale(800, 180, 200, 100), TOLERANCE);
        // Shrink to the tighter of the two constraints.
        assertEquals(0.5F, component.getEffectiveScale(100, 300, 200, 100), TOLERANCE);
        assertEquals(0.0F, component.getEffectiveScale(0, 240, 200, 100), 0.0F);
        assertEquals(2.0F, component.getEffectiveScale(320, 240, 0, 0), 0.0F);
    }

    @Test
    public void pixelOriginsUseFreeSpaceAnchorsAndNeverGoNegative() {
        StubHud component = new StubHud("origin", "Origin", "desc", 0.0F, 1.0F, 80, 20);

        assertEquals(0.0F, component.resolvePixelX(427, 80.0F), TOLERANCE);
        assertEquals(220.0F, component.resolvePixelY(240, 20.0F), TOLERANCE);
        component.setPosition(1.0F, 0.5F);
        assertEquals(347.0F, component.resolvePixelX(427, 80.0F), TOLERANCE);
        assertEquals(110.0F, component.resolvePixelY(240, 20.0F), TOLERANCE);
        component.setPosition(0.5F, 0.5F);
        assertEquals(173.5F, component.resolvePixelX(427, 80.0F), TOLERANCE);

        // An oversized item is pinned to the top-left of its free-space axis.
        assertEquals(0.0F, component.resolvePixelX(50, 80.0F), 0.0F);
        assertEquals(0.0F, component.resolvePixelY(10, 20.0F), 0.0F);
    }

    @Test
    public void backgroundToggleAndResetLayoutRestoreModernDefaults() {
        StubHud component = new StubHud("reset");
        assertTrue(component.isBackgroundEnabled());
        component.toggleBackground();
        assertFalse(component.isBackgroundEnabled());
        component.setBackgroundEnabled(true);
        assertTrue(component.isBackgroundEnabled());

        component.setPosition(0.9F, 0.1F);
        component.setScale(2.0F);
        component.setOpacity(0.4F);
        component.setBackgroundEnabled(false);
        component.setColor(CyberPalette.MAGENTA);
        component.disable();

        component.resetLayout();
        assertEquals(0.25F, component.getPositionX(), 0.0F);
        assertEquals(0.75F, component.getPositionY(), 0.0F);
        assertEquals(1.0F, component.getScale(), 0.0F);
        assertEquals(1.0F, component.getOpacity(), 0.0F);
        assertTrue(component.isBackgroundEnabled());
        assertSame(HudStyle.ACCENT, component.getColor());
        assertFalse("resetLayout must not implicitly re-enable a widget", component.isEnabled());
    }

    @Test
    public void visibilityFadeIsBriefAndHonoursEditModePreview() {
        StubHud component = new StubHud("fade");
        assertEquals(1.0F, component.updateVisibility(0.016F, false), TOLERANCE);
        component.disable();
        float first = component.updateVisibility(0.016F, false);
        assertTrue(first < 1.0F && first > 0.5F);
        float later = first;
        for (int frame = 0; frame < 60; frame++) {
            float next = component.updateVisibility(0.016F, false);
            assertTrue(next <= later);
            later = next;
        }
        assertEquals(0.0F, later, 0.001F);

        // Editor mode keeps hidden widgets visible as a dimmed preview.
        assertEquals(0.42F, component.updateVisibility(0.016F, true), TOLERANCE);
        assertEquals(0.42F, component.exposedFade(HudStyle.TEXT_PRIMARY).getAlpha() / 255.0F, 0.01F);
        component.enable();
        assertEquals(1.0F, component.updateVisibility(0.016F, true), TOLERANCE);
    }

    @Test
    public void pixelPositionConversionClampsAndNormalises() {
        StubHud component = new StubHud("drag");
        component.setPositionFromPixels(100.0F, 50.0F, 427, 240, 80.0F, 20.0F);
        assertEquals(100.0F / 347.0F, component.getPositionX(), TOLERANCE);
        assertEquals(50.0F / 220.0F, component.getPositionY(), TOLERANCE);
        component.setPositionFromPixels(-50.0F, 999.0F, 427, 240, 80.0F, 20.0F);
        assertEquals(0.0F, component.getPositionX(), 0.0F);
        assertEquals(1.0F, component.getPositionY(), 0.0F);
        component.setPositionFromPixels(15.0F, 20.0F, 50, 240, 80.0F, 20.0F);
        assertEquals(0.0F, component.getPositionX(), 0.0F);
    }
}

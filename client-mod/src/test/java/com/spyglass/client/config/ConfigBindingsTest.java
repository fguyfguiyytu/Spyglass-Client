package com.spyglass.client.config;

import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.render.RenderColor;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ConfigBindingsTest {
    @Test
    public void captureAndApplyRoundTripLiveModulesSettingsAndHud() {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(8.5D));
        fixture.main.mode.setValue("Beta");
        RenderColor accent = RenderColor.rgba(22, 33, 44, 160);
        fixture.main.accent.setValue(accent);
        fixture.main.getKeybind().setKeyCode(42);

        fixture.hud.setEnabled(false);
        fixture.hud.setPosition(0.11F, 0.92F);
        fixture.hud.setScale(1.35F);
        fixture.hud.setOpacity(0.62F);
        fixture.hud.setBackgroundEnabled(false);
        fixture.hud.setColor(RenderColor.rgb(90, 100, 110));
        fixture.crosshair.setStyle(CrosshairHud.CrosshairStyle.CROSS);
        fixture.crosshair.setGap(6.0F);
        fixture.crosshair.setLength(9.0F);
        fixture.crosshair.setThickness(2.25F);
        fixture.crosshair.setDotSize(3.0F);
        fixture.crosshair.setOutline(false);
        fixture.crosshair.setColor(RenderColor.rgb(200, 210, 220));
        fixture.crosshair.setScale(1.4F);

        ConfigSnapshot snapshot = ConfigBindings.capture(fixture.modules, fixture.huds);
        fixture.main.resetToDefaults();
        fixture.secondary.setEnabled(true);
        fixture.secondary.flag.setValue(Boolean.FALSE);
        fixture.hud.resetLayout();
        fixture.crosshair.resetLayout();

        List<String> warnings = ConfigBindings.applyTo(snapshot, fixture.modules, fixture.huds);
        assertTrue(warnings.toString(), warnings.isEmpty());
        assertTrue(fixture.main.isEnabled());
        assertEquals(Boolean.FALSE, fixture.main.flag.getValue());
        assertEquals(Double.valueOf(8.5D), fixture.main.amount.getValue());
        assertEquals("Beta", fixture.main.mode.getValue());
        assertEquals(accent, fixture.main.accent.getValue());
        assertEquals(42, fixture.main.getKeybind().getKeyCode());
        assertFalse(fixture.secondary.isEnabled());
        assertEquals(Boolean.TRUE, fixture.secondary.flag.getValue());
        assertEquals(5.0D, fixture.secondary.amount.getValue(), 0.0D);
        assertEquals("Alpha", fixture.secondary.mode.getValue());
        assertEquals(33, fixture.secondary.getKeybind().getKeyCode());

        assertFalse(fixture.hud.isEnabled());
        assertEquals(0.11F, fixture.hud.getPositionX(), 0.00001F);
        assertEquals(0.92F, fixture.hud.getPositionY(), 0.00001F);
        assertEquals(1.35F, fixture.hud.getScale(), 0.00001F);
        assertEquals(0.62F, fixture.hud.getOpacity(), 0.00001F);
        assertFalse(fixture.hud.isBackgroundEnabled());
        assertEquals(RenderColor.rgb(90, 100, 110), fixture.hud.getColor());
        assertEquals(CrosshairHud.CrosshairStyle.CROSS, fixture.crosshair.getStyle());
        assertEquals(6.0F, fixture.crosshair.getGap(), 0.0F);
        assertEquals(9.0F, fixture.crosshair.getLength(), 0.0F);
        assertEquals(2.25F, fixture.crosshair.getThickness(), 0.0F);
        assertEquals(3.0F, fixture.crosshair.getDotSize(), 0.0F);
        assertFalse(fixture.crosshair.hasOutline());
        assertEquals(RenderColor.rgb(200, 210, 220), fixture.crosshair.getColor());
        assertEquals(1.4F, fixture.crosshair.getScale(), 0.00001F);
        assertTrue(fixture.crosshair.isEnabled());
        assertEquals(0.5F, fixture.crosshair.getPositionX(), 0.0F);
    }

    @Test
    public void missingFieldsResetToConstructorDefaultsInsteadOfKeepingOldValues() {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(1.0D));
        fixture.main.mode.setValue("Gamma");
        fixture.main.accent.setValue(RenderColor.WHITE);
        fixture.main.getKeybind().setKeyCode(77);
        fixture.hud.setPosition(0.9F, 0.1F);
        fixture.hud.setScale(2.0F);
        fixture.hud.setOpacity(0.2F);
        fixture.hud.setBackgroundEnabled(false);
        fixture.hud.setColor(RenderColor.WHITE);
        fixture.crosshair.setStyle(CrosshairHud.CrosshairStyle.DOT);
        fixture.crosshair.setGap(11.0F);
        fixture.crosshair.setColor(RenderColor.BLACK);
        fixture.hud.disable();

        ConfigSnapshot sparse = new ConfigSnapshot(
                java.util.Collections.singletonMap("Main Module", ConfigSnapshot.ModuleValues.builder()
                        .enabled(Boolean.TRUE)
                        .build()),
                java.util.Collections.singletonMap("testhud", ConfigSnapshot.HudValues.builder()
                        .positionY(Float.valueOf(0.4F))
                        .enabled(Boolean.TRUE)
                        .build()));

        List<String> warnings = ConfigBindings.applyTo(sparse, fixture.modules, fixture.huds);
        assertTrue(warnings.toString(), warnings.isEmpty());
        assertTrue(fixture.main.isEnabled());
        assertEquals("missing keybind uses constructor default", 19, fixture.main.getKeybind().getKeyCode());
        assertEquals(Boolean.TRUE, fixture.main.flag.getValue());
        assertEquals(Double.valueOf(5.0D), fixture.main.amount.getValue());
        assertEquals("Alpha", fixture.main.mode.getValue());
        assertEquals(RenderColor.rgb(1, 2, 3), fixture.main.accent.getValue());
        assertFalse(fixture.secondary.isEnabled());
        assertEquals(33, fixture.secondary.getKeybind().getKeyCode());

        assertTrue(fixture.hud.isEnabled());
        assertEquals(0.25F, fixture.hud.getPositionX(), 0.00001F);
        assertEquals(0.4F, fixture.hud.getPositionY(), 0.00001F);
        assertEquals(1.0F, fixture.hud.getScale(), 0.0F);
        assertEquals(1.0F, fixture.hud.getOpacity(), 0.0F);
        assertTrue(fixture.hud.isBackgroundEnabled());
        assertEquals(com.spyglass.client.hud.HudStyle.ACCENT, fixture.hud.getColor());
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, fixture.crosshair.getStyle());
        assertEquals(3.0F, fixture.crosshair.getGap(), 0.0F);
        assertEquals(com.spyglass.client.hud.HudStyle.TEXT_PRIMARY, fixture.crosshair.getColor());
    }

    @Test
    public void invalidValuesAndUnknownEntriesAreReportedAndFallBackToDefaults() {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        ConfigSnapshot.ModuleValues badMain = ConfigSnapshot.ModuleValues.builder()
                .enabled(Boolean.TRUE)
                .keyCode(Integer.valueOf(-5))
                .setting("Flag", "wrong")
                .setting("Amount", Double.valueOf(99.0D))
                .setting("Mode", "Unknown")
                .setting("Accent", "#NOTHEX")
                .setting("Unknown Setting", Boolean.TRUE)
                .build();
        ConfigSnapshot.ModuleValues badHud = ConfigSnapshot.ModuleValues.builder().enabled(Boolean.FALSE).build();
        java.util.Map<String, ConfigSnapshot.ModuleValues> modules =
                new java.util.LinkedHashMap<String, ConfigSnapshot.ModuleValues>();
        modules.put("Main Module", badMain);
        modules.put("Ghost Module", badHud);
        ConfigSnapshot.HudValues invalidHud = ConfigSnapshot.HudValues.builder()
                .enabled(Boolean.FALSE)
                .positionX(Float.valueOf(5.0F))
                .positionY(Float.valueOf(0.8F))
                .scale(Float.valueOf(0.0F))
                .opacity(Float.valueOf(2.0F))
                .background(Boolean.FALSE)
                .color(RenderColor.rgb(7, 8, 9))
                .build();
        ConfigSnapshot.HudValues invalidCross = ConfigSnapshot.HudValues.builder()
                .positionX(Float.valueOf(-1.0F))
                .scale(Float.valueOf(-3.0F))
                .crosshairStyle("NOPE")
                .crosshairGap(Float.valueOf(-1.0F))
                .crosshairLength(Float.valueOf(99.0F))
                .crosshairThickness(Float.valueOf(0.0F))
                .crosshairDotSize(Float.valueOf(10.0F))
                .crosshairOutline(Boolean.FALSE)
                .build();
        java.util.Map<String, ConfigSnapshot.HudValues> huds =
                new java.util.LinkedHashMap<String, ConfigSnapshot.HudValues>();
        huds.put("testhud", invalidHud);
        huds.put("crosshair", invalidCross);
        huds.put("Ghost HUD", invalidCross);

        List<String> warnings = ConfigBindings.applyTo(new ConfigSnapshot(modules, huds),
                fixture.modules, fixture.huds);
        assertTrue(warnings.size() >= 10);
        assertTrue(fixture.main.isEnabled());
        assertEquals("invalid keybind falls back to module default", 19, fixture.main.getKeybind().getKeyCode());
        assertEquals(Boolean.TRUE, fixture.main.flag.getValue());
        assertEquals(Double.valueOf(5.0D), fixture.main.amount.getValue());
        assertEquals("Alpha", fixture.main.mode.getValue());
        assertEquals(RenderColor.rgb(1, 2, 3), fixture.main.accent.getValue());
        assertFalse(fixture.hud.isEnabled());
        assertEquals(0.25F, fixture.hud.getPositionX(), 0.00001F);
        assertEquals(0.8F, fixture.hud.getPositionY(), 0.00001F);
        assertEquals(1.0F, fixture.hud.getScale(), 0.0F);
        assertEquals(1.0F, fixture.hud.getOpacity(), 0.0F);
        assertFalse(fixture.hud.isBackgroundEnabled());
        assertEquals(RenderColor.rgb(7, 8, 9), fixture.hud.getColor());
        assertEquals(CrosshairHud.CrosshairStyle.CROSS_DOT, fixture.crosshair.getStyle());
        assertEquals(3.0F, fixture.crosshair.getGap(), 0.0F);
        assertEquals(4.0F, fixture.crosshair.getLength(), 0.0F);
        assertEquals(1.25F, fixture.crosshair.getThickness(), 0.0F);
        assertEquals(2.0F, fixture.crosshair.getDotSize(), 0.0F);
        assertFalse(fixture.crosshair.hasOutline());
        assertEquals(0.5F, fixture.crosshair.getPositionX(), 0.0F);
        assertEquals(1.0F, fixture.crosshair.getScale(), 0.0F);
        assertTrue(warnings.toString().contains("Ghost Module"));
        assertTrue(warnings.toString().contains("Ghost HUD"));
        assertTrue(warnings.toString().contains("Unknown Setting"));
    }

    @Test
    public void failingEnableHookLeavesModuleDisabledAndIsReported() {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.failOnEnable = true;
        ConfigSnapshot snapshot = new ConfigSnapshot(
                java.util.Collections.singletonMap("Main Module", ConfigSnapshot.ModuleValues.builder()
                        .enabled(Boolean.TRUE)
                        .keyCode(Integer.valueOf(35))
                        .build()),
                java.util.Collections.<String, ConfigSnapshot.HudValues>emptyMap());
        List<String> warnings = ConfigBindings.applyTo(snapshot, fixture.modules, fixture.huds);
        assertFalse(fixture.main.isEnabled());
        assertEquals(35, fixture.main.getKeybind().getKeyCode());
        assertTrue(warnings.toString().contains("Could not set enabled state"));
    }

    @Test
    public void moduleResetRestoresDefaultKeybindSettingsAndDisabledState() {
        ConfigTestSupport.Fixture fixture = new ConfigTestSupport.Fixture();
        fixture.main.setEnabled(true);
        fixture.main.flag.setValue(Boolean.FALSE);
        fixture.main.amount.setValue(Double.valueOf(1.0D));
        fixture.main.mode.setValue("Gamma");
        fixture.main.accent.setValue(RenderColor.WHITE);
        fixture.main.getKeybind().setKeyCode(77);
        assertEquals(19, fixture.main.getDefaultKeyCode());
        fixture.main.resetToDefaults();
        assertFalse(fixture.main.isEnabled());
        assertEquals(19, fixture.main.getKeybind().getKeyCode());
        assertEquals(Boolean.TRUE, fixture.main.flag.getValue());
        assertEquals(Double.valueOf(5.0D), fixture.main.amount.getValue());
        assertEquals("Alpha", fixture.main.mode.getValue());
        assertEquals(RenderColor.rgb(1, 2, 3), fixture.main.accent.getValue());
        assertNull(fixture.main.getSetting("Missing"));
    }
}

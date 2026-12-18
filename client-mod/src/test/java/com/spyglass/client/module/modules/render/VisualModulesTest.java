package com.spyglass.client.module.modules.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VisualModulesTest {
    @Test
    public void hitIndicatorFadesOverConfiguredDuration() {
        HitIndicatorModule module = new HitIndicatorModule();
        long start = 1_000_000_000L;
        assertEquals(0.0F, module.visibility(start), 0.0001F);
        module.triggerHit(start);
        assertEquals(1.0F, module.visibility(start), 0.0001F);
        long total = (long) (module.getDuration().getValue().doubleValue() * 1_000_000.0D);
        assertEquals(0.5F, module.visibility(start + total / 2L), 0.02F);
        assertEquals(0.0F, module.visibility(start + total), 0.0F);
        assertEquals(0.0F, module.visibility(start - 1L), 0.0F);
        assertEquals(8.0D, module.getSize().getValue().doubleValue(), 0.0D);
    }

    @Test
    public void zoomAppliesFactorAndClampsMinAndMaxFov() {
        assertEquals(70.0F, ZoomModule.zoomedFov(70.0F, 1.0D), 0.001F);
        assertEquals(23.333F, ZoomModule.zoomedFov(70.0F, 3.0D), 0.01F);
        assertEquals(8.75F, ZoomModule.zoomedFov(70.0F, 8.0D), 0.001F);
        assertEquals(5.0F, ZoomModule.zoomedFov(10.0F, 8.0D), 0.001F);
        float nan = Float.NaN;
        assertTrue(Float.isNaN(ZoomModule.zoomedFov(nan, 3.0D)));
        assertEquals(3.0D, new ZoomModule().getFactor().getValue().doubleValue(), 0.0D);
    }

    @Test
    public void directionHudMapsMinecraftYawToCompassHeading() {
        assertEquals(180.0F, DirectionHudModule.headingFromYaw(0.0F), 0.001F);
        assertEquals(90.0F, DirectionHudModule.headingFromYaw(-90.0F), 0.001F);
        assertEquals(270.0F, DirectionHudModule.headingFromYaw(90.0F), 0.001F);
        assertEquals(0.0F, DirectionHudModule.headingFromYaw(180.0F), 0.001F);
        assertEquals(0.0F, DirectionHudModule.headingFromYaw(-180.0F), 0.001F);
        assertEquals(0.0F, DirectionHudModule.headingFromYaw(540.0F), 0.001F);
        assertEquals("N", DirectionHudModule.cardinal(0.0F));
        assertEquals("NE", DirectionHudModule.cardinal(44.0F));
        assertEquals("E", DirectionHudModule.cardinal(90.0F));
        assertEquals("S", DirectionHudModule.cardinal(180.0F));
        assertEquals("SW", DirectionHudModule.cardinal(225.0F));
        assertEquals("NW", DirectionHudModule.cardinal(320.0F));
        assertEquals("N", DirectionHudModule.cardinal(359.0F));
        assertEquals("S  180\u00B0", DirectionHudModule.formatHeading(0.0F, true));
        assertEquals("E", DirectionHudModule.formatHeading(-90.0F, false));
    }

    @Test
    public void armorStatusCalculatesDurabilityAndWarnLevels() {
        assertEquals(100, ArmorStatusModule.durabilityPercent(0, 0));
        assertEquals(100, ArmorStatusModule.durabilityPercent(100, 0));
        assertEquals(50, ArmorStatusModule.durabilityPercent(100, 50));
        assertEquals(1, ArmorStatusModule.durabilityPercent(100, 99));
        assertEquals(0, ArmorStatusModule.durabilityPercent(100, 100));
        assertEquals("broken", ArmorStatusModule.statusFor(0, 25.0D));
        assertEquals("warn", ArmorStatusModule.statusFor(25, 25.0D));
        assertEquals("normal", ArmorStatusModule.statusFor(26, 25.0D));
        assertEquals(25.0D, new ArmorStatusModule().getWarnThreshold().getValue().doubleValue(), 0.0D);
    }

    @Test
    public void itemPhysicsHelpersProduceBoundedRotationAndBob() {
        assertEquals(25.0F, ItemPhysicsModule.orbitAngle(10.0D, 2.5D), 0.001F);
        assertEquals(40.0F, ItemPhysicsModule.orbitAngle(200.0D, 2.0D), 0.001F);
        assertEquals(0.0D, ItemPhysicsModule.bobOffset(0.0D, 0.06D), 0.000001D);
        double bob = ItemPhysicsModule.bobOffset((Math.PI / 2.0D) / 0.16D, 0.06D);
        assertEquals(0.06D, bob, 0.00001D);
        ItemPhysicsModule module = new ItemPhysicsModule();
        assertTrue(module.getFlat().getValue().booleanValue());
        assertFalse(module.getKeybind().isBound());
    }

    @Test
    public void firstPersonAnimationsAreZeroAtRestAndDipOnLanding() {
        assertEquals(0.0F, FirstPersonAnimationsModule.swayYaw(1.2F, 0.8F, 0.0D), 0.0001F);
        assertTrue(Math.abs(FirstPersonAnimationsModule.swayYaw(1.2F, 0.8F, 50.0D)) > 0.0F);
        assertTrue(Math.abs(FirstPersonAnimationsModule.swayYaw(1.2F, 0.8F, 50.0D))
                <= Math.abs(FirstPersonAnimationsModule.swayYaw(1.2F, 0.8F, 100.0D)));
        assertTrue(Math.abs(FirstPersonAnimationsModule.swayRoll(0.0F, 1.0F, 100.0D)) > 0.0F);
        assertEquals(0.0F, FirstPersonAnimationsModule.dipOffset(0), 0.0001F);
        assertEquals(0.4F, FirstPersonAnimationsModule.dipOffset(4), 0.0001F);
        assertEquals(1.6F, FirstPersonAnimationsModule.dipOffset(8), 0.0001F);
        assertEquals(1.6F, FirstPersonAnimationsModule.dipOffset(20), 0.0001F);
    }

    @Test
    public void motionBlurResponseIsClampedAndSmoothedInputsStayBounded() {
        assertEquals(0.0F, MotionBlurModule.rollFromTurn(0.0F, 50.0D), 0.0001F);
        assertEquals(-0.9F, MotionBlurModule.rollFromTurn(10.0F, 50.0D), 0.0001F);
        assertEquals(-3.24F, MotionBlurModule.rollFromTurn(80.0F, 100.0D), 0.0001F);
        assertEquals(90.7F, MotionBlurModule.fovStretch(90.0F, 0.1D, 50.0D), 0.001F);
        assertEquals(104.9F, MotionBlurModule.fovStretch(100.0F, 0.9D, 100.0D), 0.001F);
        assertEquals(90.0F, MotionBlurModule.fovStretch(90.0F, 0.1D, 0.0D), 0.0F);
        assertEquals(10.0F, MotionBlurModule.wrapDegrees(370.0F), 0.001F);
        assertEquals(170.0F, MotionBlurModule.wrapDegrees(-190.0F), 0.001F);
        assertEquals(-170.0F, MotionBlurModule.wrapDegrees(190.0F), 0.001F);
    }

    @Test
    public void scoreboardFormattingStripsColorCodes() {
        assertEquals("Hello World", ScoreboardHudModule.stripFormatting("\u00A7aHello \u00A7lWorld"));
        assertEquals("", ScoreboardHudModule.stripFormatting(null));
        assertEquals("plain", ScoreboardHudModule.stripFormatting("plain"));
        assertEquals(15.0D, new ScoreboardHudModule().getMaxLines().getValue().doubleValue(), 0.0D);
    }

    @Test
    public void blockOverlayTranslatesBoundsAroundCamera() {
        double[] bounds = BlockOverlayModule.overlayBounds(10, 64, -3, 10.5D, 65.0D, -2.5D, 0.0025D);
        assertEquals(-0.5025D, bounds[0], 0.000001D);
        assertEquals(-1.0025D, bounds[1], 0.000001D);
        assertEquals(-0.5025D, bounds[2], 0.000001D);
        assertEquals(0.5025D, bounds[3], 0.000001D);
        assertEquals(0.0025D, bounds[4], 0.000001D);
        assertEquals(0.5025D, bounds[5], 0.000001D);
        BlockOverlayModule module = new BlockOverlayModule();
        assertEquals(24.0D, module.getFillOpacity().getValue().doubleValue(), 0.0D);
        assertTrue(module.getThroughWalls().getValue().booleanValue());
    }

    @Test
    public void freelookNormalizesMouseDeltasAndClampsPitch() {
        assertEquals(20.0F, FreelookModule.wrapAngleDelta(350.0F, 10.0F), 0.001F);
        assertEquals(-20.0F, FreelookModule.wrapAngleDelta(10.0F, 350.0F), 0.001F);
        assertEquals(0.0F, FreelookModule.wrapAngleDelta(45.0F, 45.0F), 0.001F);
        assertEquals(-90.0F, FreelookModule.clampPitch(-120.0F), 0.001F);
        assertEquals(90.0F, FreelookModule.clampPitch(100.0F), 0.001F);
        assertEquals(35.5F, FreelookModule.clampPitch(35.5F), 0.001F);
        FreelookModule module = new FreelookModule();
        assertFalse(module.isCaptured());
        assertEquals(0.0F, module.getFreeYaw(), 0.0F);
        assertEquals(0.0F, module.getFreePitch(), 0.0F);
        assertEquals(1.0D, module.getSensitivity().getValue().doubleValue(), 0.0D);
    }
}

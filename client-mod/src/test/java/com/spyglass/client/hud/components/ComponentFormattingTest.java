package com.spyglass.client.hud.components;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ComponentFormattingTest {
    @Test
    public void fpsFormattingNeverDisplaysANegativeValue() {
        assertEquals("0", FpsHud.formatFps(-5));
        assertEquals("0", FpsHud.formatFps(0));
        assertEquals("60", FpsHud.formatFps(60));
        assertEquals("144", FpsHud.formatFps(144));
        assertEquals("1000", FpsHud.formatFps(1000));
    }

    @Test
    public void pingFormattingShowsUnavailableInsteadOfInventingLatency() {
        assertEquals("--", PingHud.formatPing(-1));
        assertEquals("--", PingHud.formatPing(-500));
        assertEquals("0 ms", PingHud.formatPing(0));
        assertEquals("42 ms", PingHud.formatPing(42));
        assertEquals("1234 ms", PingHud.formatPing(1234));
    }

    @Test
    public void armorDurabilityIsAWholePercentageClampedToZeroThroughOneHundred() {
        assertEquals(100, ArmorHud.calculateDurabilityPercent(0, 0));
        assertEquals(100, ArmorHud.calculateDurabilityPercent(528, 0));
        assertEquals(100, ArmorHud.calculateDurabilityPercent(528, -10));
        assertEquals(94, ArmorHud.calculateDurabilityPercent(528, 33));
        assertEquals(50, ArmorHud.calculateDurabilityPercent(528, 264));
        assertEquals(1, ArmorHud.calculateDurabilityPercent(1000, 999));
        assertEquals(0, ArmorHud.calculateDurabilityPercent(528, 528));
        assertEquals(0, ArmorHud.calculateDurabilityPercent(528, 900));
        assertEquals(100, ArmorHud.durabilityPercent(null));
    }

    @Test
    public void potionDurationRoundsPartialSecondsUpAndHandlesLongEffects() {
        assertEquals("0:00", PotionHud.formatDuration(0));
        assertEquals("0:00", PotionHud.formatDuration(-20));
        assertEquals("0:01", PotionHud.formatDuration(1));
        assertEquals("0:01", PotionHud.formatDuration(19));
        assertEquals("0:01", PotionHud.formatDuration(20));
        assertEquals("0:02", PotionHud.formatDuration(21));
        assertEquals("0:59", PotionHud.formatDuration(20 * 59));
        assertEquals("1:00", PotionHud.formatDuration(20 * 60));
        assertEquals("1:01", PotionHud.formatDuration(20 * 61));
        assertEquals("59:59", PotionHud.formatDuration(20 * 3599));
        assertEquals("1:00:00", PotionHud.formatDuration(20 * 3600));
        assertEquals("1:01:01", PotionHud.formatDuration(20 * 3661));
        assertEquals("29826:09:43", PotionHud.formatDuration(Integer.MAX_VALUE));
    }

    @Test
    public void potionAmplifierUsesRomanNumeralsWithNumericFallback() {
        assertEquals("I", PotionHud.toRoman(1));
        assertEquals("II", PotionHud.toRoman(2));
        assertEquals("III", PotionHud.toRoman(3));
        assertEquals("IV", PotionHud.toRoman(4));
        assertEquals("V", PotionHud.toRoman(5));
        assertEquals("IX", PotionHud.toRoman(9));
        assertEquals("X", PotionHud.toRoman(10));
        assertEquals("XIV", PotionHud.toRoman(14));
        assertEquals("XL", PotionHud.toRoman(40));
        assertEquals("MMMCMXCIX", PotionHud.toRoman(3999));
        assertEquals("4000", PotionHud.toRoman(4000));
        assertEquals("0", PotionHud.toRoman(0));
        assertEquals("-1", PotionHud.toRoman(-1));
    }

    @Test
    public void coordinatesFloorWorldPositionSoNegativeValuesStayInTheirBlock() {
        assertEquals("0", CoordinatesHud.formatCoordinate(0.0D));
        assertEquals("12", CoordinatesHud.formatCoordinate(12.999D));
        assertEquals("-1", CoordinatesHud.formatCoordinate(-0.001D));
        assertEquals("-65", CoordinatesHud.formatCoordinate(-64.2D));
        assertEquals("30000000", CoordinatesHud.formatCoordinate(30000000.0D));
    }

    @Test
    public void coordinatesMapMinecraftYawToEightCompassDirections() {
        assertEquals("S", CoordinatesHud.formatDirection(0.0F));
        assertEquals("SW", CoordinatesHud.formatDirection(45.0F));
        assertEquals("W", CoordinatesHud.formatDirection(90.0F));
        assertEquals("NW", CoordinatesHud.formatDirection(135.0F));
        assertEquals("N", CoordinatesHud.formatDirection(180.0F));
        assertEquals("NE", CoordinatesHud.formatDirection(225.0F));
        assertEquals("E", CoordinatesHud.formatDirection(270.0F));
        assertEquals("SE", CoordinatesHud.formatDirection(315.0F));
        assertEquals("SE", CoordinatesHud.formatDirection(-45.0F));
        assertEquals("N", CoordinatesHud.formatDirection(-180.0F));
        assertEquals("S", CoordinatesHud.formatDirection(360.0F));
        assertEquals("S", CoordinatesHud.formatDirection(720.0F));
        assertEquals("E", CoordinatesHud.formatDirection(270.0F + 360.0F * 12.0F));
    }
}

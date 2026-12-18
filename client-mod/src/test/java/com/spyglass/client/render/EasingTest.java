package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class EasingTest {
    private static final float TOLERANCE = 0.00001F;

    @Test
    public void everyCurveHasCorrectEndpointsAndStaysInRange() {
        for (Easing easing : Easing.values()) {
            assertEquals(easing.name(), 0.0F, easing.apply(0.0F), TOLERANCE);
            assertEquals(easing.name(), 1.0F, easing.apply(1.0F), TOLERANCE);
            float previous = 0.0F;
            for (int step = 1; step <= 100; step++) {
                float value = easing.apply(step / 100.0F);
                assertTrue(easing.name() + " should not decrease", value >= previous);
                assertTrue(easing.name() + " should remain in [0, 1]", value >= 0.0F && value <= 1.0F);
                previous = value;
            }
        }
    }

    @Test
    public void linearQuadAndCubicCurvesMatchKnownValues() {
        assertEquals(0.25F, Easing.LINEAR.apply(0.25F), TOLERANCE);

        assertEquals(0.25F, Easing.EASE_IN_QUAD.apply(0.5F), TOLERANCE);
        assertEquals(0.75F, Easing.EASE_OUT_QUAD.apply(0.5F), TOLERANCE);
        assertEquals(0.125F, Easing.EASE_IN_OUT_QUAD.apply(0.25F), TOLERANCE);
        assertEquals(0.5F, Easing.EASE_IN_OUT_QUAD.apply(0.5F), TOLERANCE);
        assertEquals(0.875F, Easing.EASE_IN_OUT_QUAD.apply(0.75F), TOLERANCE);

        assertEquals(0.125F, Easing.EASE_IN_CUBIC.apply(0.5F), TOLERANCE);
        assertEquals(0.875F, Easing.EASE_OUT_CUBIC.apply(0.5F), TOLERANCE);
        assertEquals(0.0625F, Easing.EASE_IN_OUT_CUBIC.apply(0.25F), TOLERANCE);
        assertEquals(0.5F, Easing.EASE_IN_OUT_CUBIC.apply(0.5F), TOLERANCE);
        assertEquals(0.9375F, Easing.EASE_IN_OUT_CUBIC.apply(0.75F), TOLERANCE);

        float quarterSine = (float) Math.sin(Math.PI * 0.25D);
        assertEquals(1.0F - 0.70710678F, Easing.EASE_IN_SINE.apply(0.5F), TOLERANCE);
        assertEquals(0.70710678F, Easing.EASE_OUT_SINE.apply(0.5F), TOLERANCE);
        assertEquals(0.5F, Easing.EASE_IN_OUT_SINE.apply(0.5F), TOLERANCE);
        assertEquals((1.0F - (float) Math.cos(Math.PI * 0.25D)) * 0.5F,
                Easing.EASE_IN_OUT_SINE.apply(0.25F), TOLERANCE);
        assertEquals(quarterSine, Easing.EASE_OUT_SINE.apply(0.5F), TOLERANCE);
    }

    @Test
    public void progressOutsideUnitIntervalIsClamped() {
        for (Easing easing : Easing.values()) {
            assertEquals(0.0F, easing.apply(-10.0F), TOLERANCE);
            assertEquals(1.0F, easing.apply(10.0F), TOLERANCE);
            assertEquals(0.0F, easing.apply(Float.NEGATIVE_INFINITY), TOLERANCE);
            assertEquals(1.0F, easing.apply(Float.POSITIVE_INFINITY), TOLERANCE);
            assertThrows(IllegalArgumentException.class, () -> easing.apply(Float.NaN));
        }
    }
}

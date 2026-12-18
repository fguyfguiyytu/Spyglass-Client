package com.spyglass.client.clickgui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class SmoothValueTest {
    @Test
    public void exponentialSmoothingApproachesTargetWithoutOvershoot() {
        SmoothValue value = new SmoothValue(0.0F, 12.0F);
        value.setTarget(1.0F);

        float previous = 0.0F;
        for (int frame = 0; frame < 120; frame++) {
            float current = value.update(1.0F / 60.0F);
            assertTrue(current >= previous);
            assertTrue(current <= 1.0F);
            previous = current;
        }
        assertEquals(1.0F, value.get(), 0.0006F);
        assertEquals(1.0F, value.getTarget(), 0.0F);
        assertEquals(1.0F, value.update(10.0F), 0.0F);
    }

    @Test
    public void smoothingIsFrameRateIndependentAndSupportsReversalAndSnap() {
        SmoothValue coarse = new SmoothValue(0.0F, 10.0F);
        SmoothValue fine = new SmoothValue(0.0F, 10.0F);
        coarse.setTarget(100.0F);
        fine.setTarget(100.0F);
        coarse.update(0.25F);
        for (int frame = 0; frame < 15; frame++) {
            fine.update(0.25F / 15.0F);
        }
        assertEquals(coarse.get(), fine.get(), 0.01F);

        coarse.setTarget(0.0F);
        float reversed = coarse.update(0.1F);
        assertTrue(reversed < coarse.getTarget() + 0.0001F || reversed < 100.0F);
        assertTrue(reversed >= 0.0F && reversed < 100.0F);

        coarse.snap(42.5F);
        assertEquals(42.5F, coarse.get(), 0.0F);
        assertEquals(42.5F, coarse.getTarget(), 0.0F);
        assertEquals(42.5F, coarse.update(1.0F), 0.0F);
    }

    @Test
    public void rejectsInvalidConfigurationTargetsAndDeltas() {
        assertThrows(IllegalArgumentException.class, () -> new SmoothValue(Float.NaN, 10.0F));
        assertThrows(IllegalArgumentException.class, () -> new SmoothValue(0.0F, 0.0F));
        assertThrows(IllegalArgumentException.class, () -> new SmoothValue(0.0F, Float.NaN));
        SmoothValue value = new SmoothValue(0.0F, 10.0F);
        assertThrows(IllegalArgumentException.class, () -> value.setTarget(Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> value.update(-0.01F));
        assertThrows(IllegalArgumentException.class, () -> value.update(Float.NaN));
        assertEquals(0.0F, value.update(0.0F), 0.0F);
    }
}

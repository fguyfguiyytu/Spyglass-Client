package com.spyglass.client.hud;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HudAlignmentTest {
    private static List<float[]> other() {
        List<float[]> others = new ArrayList<float[]>();
        others.add(new float[]{100.0F, 50.0F, 40.0F, 20.0F});
        return others;
    }

    @Test
    public void snapsLeftEdgeToOtherLeftEdgeWithinThreshold() {
        HudAlignment.Result result = HudAlignment.snap(97.0F, 200.0F, 30.0F, 10.0F,
                other(), 400.0F, 300.0F, 4.0F);
        assertEquals(100.0F, result.getX(), 0.0001F);
        assertTrue(result.hasVerticalGuide());
        assertEquals(100.0F, result.getGuideX(), 0.0001F);
        assertFalse(result.hasHorizontalGuide());
        assertEquals(200.0F, result.getY(), 0.0001F);
    }

    @Test
    public void snapsCenterToOtherCenterAndBottomToOtherBottom() {
        // Other centre is x=120,y=60. Dragged 30x10 centre x is 120; centre y is 59 -> snaps +1 to 60.
        HudAlignment.Result result = HudAlignment.snap(105.0F, 54.0F, 30.0F, 10.0F,
                other(), 400.0F, 300.0F, 4.0F);
        assertEquals(105.0F, result.getX(), 0.0001F);
        assertEquals(120.0F, result.getGuideX(), 0.0001F);
        assertTrue(result.hasHorizontalGuide());
        assertEquals(55.0F, result.getY(), 0.0001F);
        assertEquals(60.0F, result.getGuideY(), 0.0001F);
    }

    @Test
    public void snapsToCanvasCentreWhenNoOtherIsNear() {
        HudAlignment.Result result = HudAlignment.snap(97.5F, 197.0F, 100.0F, 100.0F,
                new ArrayList<float[]>(), 400.0F, 300.0F, 4.0F);
        // Left 97.5 -> drag centre 147.5, 2.5 from canvas centre 200 on horizontal? No, centre axis at 147.5+50=197.5 -> snaps +2.5.
        assertEquals(100.0F, result.getX(), 0.0001F);
        assertEquals(200.0F, result.getGuideX(), 0.0001F);
        // Top 197 + height 100 => centre 247, bottom 297; top edge 197 is 47 from canvas centre 150, no snap.
        assertFalse(result.hasHorizontalGuide());
        assertEquals(197.0F, result.getY(), 0.0001F);
    }

    @Test
    public void leavesPositionUntouchedOutsideThresholdAndNeverReturnsNaN() {
        HudAlignment.Result far = HudAlignment.snap(20.0F, 200.0F, 30.0F, 10.0F,
                other(), 400.0F, 300.0F, 2.0F);
        assertEquals(20.0F, far.getX(), 0.0001F);
        assertEquals(200.0F, far.getY(), 0.0001F);
        assertFalse(far.hasVerticalGuide());
        assertFalse(far.hasHorizontalGuide());
        // Threshold zero still permits exact matches.
        HudAlignment.Result exact = HudAlignment.snap(100.0F, 50.0F, 30.0F, 10.0F,
                other(), 400.0F, 300.0F, 0.0F);
        assertEquals(100.0F, exact.getX(), 0.0001F);
        assertEquals(50.0F, exact.getY(), 0.0001F);
        assertTrue(exact.hasVerticalGuide());
        assertTrue(exact.hasHorizontalGuide());
        HudAlignment.Result empty = HudAlignment.snap(180.0F, 20.0F, 20.0F, 20.0F,
                new ArrayList<float[]>(), 400.0F, 300.0F, 1.0F);
        assertEquals(180.0F, empty.getX(), 0.0001F);
        assertEquals(20.0F, empty.getY(), 0.0001F);
    }
}

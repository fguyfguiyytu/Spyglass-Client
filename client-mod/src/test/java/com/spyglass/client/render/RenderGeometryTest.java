package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class RenderGeometryTest {
    private static final float TOLERANCE = 0.0002F;

    @Test
    public void roundedFanStartsWithCentreAndClosesFourCornerArcs() {
        float[] vertices = RenderGeometry.roundedRectFan(10.0F, 20.0F, 100.0F, 50.0F, 8.0F, 4);

        int perimeterPoints = 4 * (4 + 1);
        assertEquals(2 + (perimeterPoints + 1) * 2, vertices.length);
        assertEquals(60.0F, vertices[0], TOLERANCE);
        assertEquals(45.0F, vertices[1], TOLERANCE);

        // First perimeter point is the left edge of the top-left arc.
        assertEquals(10.0F, vertices[2], TOLERANCE);
        assertEquals(28.0F, vertices[3], TOLERANCE);
        // The last distinct perimeter point is the left edge of the bottom-left arc.
        int beforeClosing = vertices.length - 4;
        assertEquals(10.0F, vertices[beforeClosing], TOLERANCE);
        assertEquals(62.0F, vertices[beforeClosing + 1], TOLERANCE);
        // The final fan vertex repeats the first perimeter point and closes the seam.
        int closing = vertices.length - 2;
        assertEquals(vertices[2], vertices[closing], 0.0F);
        assertEquals(vertices[3], vertices[closing + 1], 0.0F);
    }

    @Test
    public void roundedFanStaysWithinBoundsAndClampsOversizedRadius() {
        float x = 10.0F;
        float y = 20.0F;
        float width = 100.0F;
        float height = 40.0F;
        float[] vertices = RenderGeometry.roundedRectFan(x, y, width, height, 500.0F, 8);

        float minX = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        for (int index = 0; index < vertices.length; index += 2) {
            float px = vertices[index];
            float py = vertices[index + 1];
            assertTrue(px >= x - TOLERANCE && px <= x + width + TOLERANCE);
            assertTrue(py >= y - TOLERANCE && py <= y + height + TOLERANCE);
            minX = Math.min(minX, px);
            maxX = Math.max(maxX, px);
            minY = Math.min(minY, py);
            maxY = Math.max(maxY, py);
        }
        assertEquals(x, minX, TOLERANCE);
        assertEquals(x + width, maxX, TOLERANCE);
        assertEquals(y, minY, TOLERANCE);
        assertEquals(y + height, maxY, TOLERANCE);
    }

    @Test
    public void fanHandleZeroAndTinyRectangles() {
        assertEquals(0, RenderGeometry.roundedRectFan(0.0F, 0.0F, 0.0F, 10.0F, 4.0F, 4).length);
        assertEquals(0, RenderGeometry.roundedRectFan(0.0F, 0.0F, 10.0F, 0.0F, 4.0F, 4).length);
        assertEquals(0, RenderGeometry.roundedRectFan(0.0F, 0.0F, -5.0F, 10.0F, 4.0F, 4).length);

        float[] vertices = RenderGeometry.roundedRectFan(0.0F, 0.0F, 10.0F, 10.0F, 4.0F, 1);
        assertEquals(2 + (4 * 2 + 1) * 2, vertices.length);
        for (int index = 2; index < vertices.length; index += 2) {
            assertTrue(vertices[index] >= -TOLERANCE && vertices[index] <= 10.0F + TOLERANCE);
            assertTrue(vertices[index + 1] >= -TOLERANCE && vertices[index + 1] <= 10.0F + TOLERANCE);
        }
        assertThrows(IllegalArgumentException.class,
                () -> RenderGeometry.roundedRectFan(0.0F, 0.0F, 10.0F, 10.0F, 4.0F, 0));
    }

    @Test
    public void outlineProducesClosedOuterInnerStrip() {
        float[] vertices = RenderGeometry.roundedRectOutline(10.0F, 20.0F, 100.0F, 50.0F, 8.0F, 1.5F, 4);

        int perimeterPoints = 4 * (4 + 1);
        assertEquals((perimeterPoints + 1) * 4, vertices.length);
        // First outer/inner pair: left edge of the top-left arc.
        assertEquals(10.0F, vertices[0], TOLERANCE);
        assertEquals(28.0F, vertices[1], TOLERANCE);
        assertEquals(11.5F, vertices[2], TOLERANCE);
        assertEquals(28.0F, vertices[3], TOLERANCE);

        int closingPair = vertices.length - 4;
        assertArrayEquals(
                new float[]{vertices[0], vertices[1], vertices[2], vertices[3]},
                new float[]{vertices[closingPair], vertices[closingPair + 1],
                        vertices[closingPair + 2], vertices[closingPair + 3]},
                0.0F
        );
    }

    @Test
    public void outlineKeepsAllContoursInsideOriginalBounds() {
        float[] vertices = RenderGeometry.roundedRectOutline(10.0F, 20.0F, 100.0F, 40.0F, 50.0F, 100.0F, 6);

        for (int index = 0; index < vertices.length; index += 2) {
            float px = vertices[index];
            float py = vertices[index + 1];
            assertTrue("x=" + px, px >= 10.0F - TOLERANCE && px <= 110.0F + TOLERANCE);
            assertTrue("y=" + py, py >= 20.0F - TOLERANCE && py <= 60.0F + TOLERANCE);
        }
        assertEquals(0, RenderGeometry.roundedRectOutline(0.0F, 0.0F, 0.0F, 40.0F, 4.0F, 1.0F, 4).length);
        assertThrows(IllegalArgumentException.class,
                () -> RenderGeometry.roundedRectOutline(0.0F, 0.0F, 40.0F, 40.0F, 4.0F, 1.0F, 0));
    }
}

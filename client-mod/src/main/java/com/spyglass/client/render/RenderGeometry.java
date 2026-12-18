package com.spyglass.client.render;

/**
 * CPU-side geometry shared by the legacy OpenGL tessellator backend. Keeping
 * vertex generation separate makes rounded shapes testable without a GL
 * context.
 */
final class RenderGeometry {
    private static final double HALF_PI = Math.PI / 2.0D;
    private static final double PI = Math.PI;
    private static final double THREE_HALF_PI = Math.PI * 1.5D;
    private static final double TWO_PI = Math.PI * 2.0D;

    private RenderGeometry() {
    }

    /**
     * Builds a clockwise triangle-fan outline for a rounded rectangle.
     *
     * <p>The first pair is the fan centre. It is followed by
     * {@code segmentsPerCorner + 1} points for each of the four corner arcs.
     * Radius is clamped to half of the shorter side.</p>
     *
     * @return interleaved x/y coordinates
     */
    static float[] roundedRectFan(float x, float y, float width, float height,
                                  float radius, int segmentsPerCorner) {
        if (width <= 0.0F || height <= 0.0F) {
            return new float[0];
        }
        if (segmentsPerCorner < 1) {
            throw new IllegalArgumentException("segmentsPerCorner must be positive");
        }

        float clampedRadius = Math.max(0.0F, Math.min(radius, Math.min(width, height) / 2.0F));
        int perimeterPoints = 4 * (segmentsPerCorner + 1);
        // A triangle fan does not implicitly close its loop. Repeat the first
        // perimeter point so the final triangle covers the seam between the
        // last and first boundary points (the left edge of a rounded rect).
        float[] vertices = new float[2 + (perimeterPoints + 1) * 2];
        int index = 0;

        // Fan centre.
        vertices[index++] = x + width / 2.0F;
        vertices[index++] = y + height / 2.0F;

        index = appendPerimeter(vertices, index, x, y, width, height, clampedRadius, segmentsPerCorner);
        vertices[index++] = vertices[2];
        vertices[index] = vertices[3];
        return vertices;
    }

    /**
     * Builds interleaved outer/inner vertex pairs for a closed rounded-rectangle
     * outline as consumed by {@code GL_TRIANGLE_STRIP}. The first pair is
     * repeated at the end to close the strip.
     */
    static float[] roundedRectOutline(float x, float y, float width, float height,
                                      float radius, float thickness, int segmentsPerCorner) {
        if (width <= 0.0F || height <= 0.0F) {
            return new float[0];
        }
        if (segmentsPerCorner < 1) {
            throw new IllegalArgumentException("segmentsPerCorner must be positive");
        }

        float clampedRadius = Math.max(0.0F, Math.min(radius, Math.min(width, height) / 2.0F));
        float inset = Math.max(0.0F, Math.min(thickness, Math.min(width, height) / 2.0F));
        float innerRadius = Math.max(0.0F, clampedRadius - inset);
        float innerWidth = width - inset * 2.0F;
        float innerHeight = height - inset * 2.0F;
        int perimeterPoints = 4 * (segmentsPerCorner + 1);

        float[] outer = new float[perimeterPoints * 2];
        appendPerimeter(outer, 0, x, y, width, height, clampedRadius, segmentsPerCorner);
        float[] inner = new float[perimeterPoints * 2];
        appendPerimeter(inner, 0, x + inset, y + inset, innerWidth, innerHeight,
                innerRadius, segmentsPerCorner);

        float[] strip = new float[(perimeterPoints + 1) * 4];
        int target = 0;
        for (int point = 0; point < perimeterPoints; point++) {
            int index = point * 2;
            strip[target++] = outer[index];
            strip[target++] = outer[index + 1];
            strip[target++] = inner[index];
            strip[target++] = inner[index + 1];
        }
        // Close the loop by repeating the first outer/inner pair.
        strip[target++] = outer[0];
        strip[target] = outer[1];
        strip[target + 1] = inner[0];
        strip[target + 2] = inner[1];
        return strip;
    }

    private static int appendPerimeter(float[] vertices, int index, float x, float y,
                                       float width, float height, float radius, int segments) {
        // Top-left arc: left edge -> top edge.
        index = appendArc(vertices, index, x + radius, y + radius,
                radius, PI, THREE_HALF_PI, segments);
        // Top-right arc: top edge -> right edge.
        index = appendArc(vertices, index, x + width - radius, y + radius,
                radius, THREE_HALF_PI, TWO_PI, segments);
        // Bottom-right arc: right edge -> bottom edge.
        index = appendArc(vertices, index, x + width - radius, y + height - radius,
                radius, 0.0D, HALF_PI, segments);
        // Bottom-left arc: bottom edge -> left edge.
        return appendArc(vertices, index, x + radius, y + height - radius,
                radius, HALF_PI, PI, segments);
    }

    private static int appendArc(float[] vertices, int index, float centerX, float centerY,
                                 float radius, double startAngle, double endAngle, int segments) {
        for (int step = 0; step <= segments; step++) {
            double angle = startAngle + (endAngle - startAngle) * step / segments;
            vertices[index++] = (float) (centerX + Math.cos(angle) * radius);
            vertices[index++] = (float) (centerY + Math.sin(angle) * radius);
        }
        return index;
    }
}

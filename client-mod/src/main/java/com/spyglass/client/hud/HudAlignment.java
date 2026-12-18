package com.spyglass.client.hud;

import java.util.List;

/**
 * Pure snapping and alignment-guide calculation for the HUD editor. Compares
 * left/centre/right and top/middle/bottom edges against every other component
 * and the canvas centre, choosing the closest match inside the snap threshold.
 */
public final class HudAlignment {
    private HudAlignment() {
    }

    public static final class Result {
        private final float x;
        private final float y;
        private final boolean verticalGuide;
        private final float guideX;
        private final boolean horizontalGuide;
        private final float guideY;

        private Result(float x, float y, boolean verticalGuide, float guideX,
                       boolean horizontalGuide, float guideY) {
            this.x = x;
            this.y = y;
            this.verticalGuide = verticalGuide;
            this.guideX = guideX;
            this.horizontalGuide = horizontalGuide;
            this.guideY = guideY;
        }

        public float getX() { return x; }
        public float getY() { return y; }
        public boolean hasVerticalGuide() { return verticalGuide; }
        public float getGuideX() { return guideX; }
        public boolean hasHorizontalGuide() { return horizontalGuide; }
        public float getGuideY() { return guideY; }
    }

    /**
     * @param x proposed top-left x in canvas pixels
     * @param y proposed top-left y in canvas pixels
     * @param width component rendered width
     * @param height component rendered height
     * @param others other component rectangles as {x, y, width, height}
     */
    public static Result snap(float x, float y, float width, float height,
                              List<float[]> others, float canvasWidth, float canvasHeight, float threshold) {
        float safeThreshold = Math.max(0.0F, threshold);
        float[] xs = {x, x + width * 0.5F, x + width};
        float[] ys = {y, y + height * 0.5F, y + height};
        float centerX = canvasWidth * 0.5F;
        float centerY = canvasHeight * 0.5F;

        float bestXDx = safeThreshold + 1.0F;
        float guideX = 0.0F;
        boolean hasX = false;
        for (int axis = 0; axis < 3; axis++) {
            float candidateDx = centerX - xs[axis];
            if (Math.abs(candidateDx) <= safeThreshold && Math.abs(candidateDx) < Math.abs(bestXDx)) {
                bestXDx = candidateDx;
                guideX = centerX;
                hasX = true;
            }
        }
        if (others != null) {
            for (float[] other : others) {
                if (other == null || other.length < 4) {
                    continue;
                }
                float[] targets = {other[0], other[0] + other[2] * 0.5F, other[0] + other[2]};
                for (int axis = 0; axis < 3; axis++) {
                    for (float target : targets) {
                        float dx = target - xs[axis];
                        if (Math.abs(dx) <= safeThreshold && Math.abs(dx) < Math.abs(bestXDx)) {
                            bestXDx = dx;
                            guideX = target;
                            hasX = true;
                        }
                    }
                }
            }
        }

        float bestYDy = safeThreshold + 1.0F;
        float guideY = 0.0F;
        boolean hasY = false;
        for (int axis = 0; axis < 3; axis++) {
            float candidateDy = centerY - ys[axis];
            if (Math.abs(candidateDy) <= safeThreshold && Math.abs(candidateDy) < Math.abs(bestYDy)) {
                bestYDy = candidateDy;
                guideY = centerY;
                hasY = true;
            }
        }
        if (others != null) {
            for (float[] other : others) {
                if (other == null || other.length < 4) {
                    continue;
                }
                float[] targets = {other[1], other[1] + other[3] * 0.5F, other[1] + other[3]};
                for (int axis = 0; axis < 3; axis++) {
                    for (float target : targets) {
                        float dy = target - ys[axis];
                        if (Math.abs(dy) <= safeThreshold && Math.abs(dy) < Math.abs(bestYDy)) {
                            bestYDy = dy;
                            guideY = target;
                            hasY = true;
                        }
                    }
                }
            }
        }
        return new Result(x + (hasX ? bestXDx : 0.0F), y + (hasY ? bestYDy : 0.0F),
                hasX, guideX, hasY, guideY);
    }
}

package com.spyglass.client.render.animation;

import com.spyglass.client.render.Easing;

/**
 * Timeline animation interpolating a two-dimensional screen position.
 */
public final class PositionAnimation extends Vector2Animation {
    public PositionAnimation(float durationSeconds, Easing easing,
                             float fromX, float fromY, float toX, float toY) {
        super(durationSeconds, easing, fromX, fromY, toX, toY);
    }

    public PositionAnimation(float durationSeconds, float fromX, float fromY, float toX, float toY) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromX, fromY, toX, toY);
    }

    @Override
    public PositionAnimation configure(float fromX, float fromY, float toX, float toY,
                                       float durationSeconds, Easing easing) {
        super.configure(fromX, fromY, toX, toY, durationSeconds, easing);
        return this;
    }

    public float getPosX() {
        return getX();
    }

    public float getPosY() {
        return getY();
    }
}

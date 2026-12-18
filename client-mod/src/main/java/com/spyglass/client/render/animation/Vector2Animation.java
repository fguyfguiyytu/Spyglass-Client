package com.spyglass.client.render.animation;

import com.spyglass.client.render.Animation;
import com.spyglass.client.render.Easing;

/**
 * Base timeline animation for two coupled properties such as position or size.
 */
public class Vector2Animation extends Animation {
    private float fromX;
    private float fromY;
    private float toX;
    private float toY;

    public Vector2Animation(float durationSeconds, Easing easing,
                            float fromX, float fromY, float toX, float toY) {
        super(durationSeconds, easing);
        setRange(fromX, fromY, toX, toY);
    }

    public Vector2Animation(float durationSeconds, float fromX, float fromY, float toX, float toY) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromX, fromY, toX, toY);
    }

    public Vector2Animation configure(float fromX, float fromY, float toX, float toY,
                                      float durationSeconds, Easing easing) {
        setRange(fromX, fromY, toX, toY);
        setDurationSeconds(durationSeconds);
        setEasing(easing);
        return this;
    }

    public Vector2Animation setRange(float fromX, float fromY, float toX, float toY) {
        requireFinite(fromX, "fromX");
        requireFinite(fromY, "fromY");
        requireFinite(toX, "toX");
        requireFinite(toY, "toY");
        this.fromX = fromX;
        this.fromY = fromY;
        this.toX = toX;
        this.toY = toY;
        return this;
    }

    public float getFromX() {
        return fromX;
    }

    public float getFromY() {
        return fromY;
    }

    public float getToX() {
        return toX;
    }

    public float getToY() {
        return toY;
    }

    public float getX() {
        return fromX + (toX - fromX) * getProgress();
    }

    public float getY() {
        return fromY + (toY - fromY) * getProgress();
    }

    protected static void requireFinite(float value, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }
}

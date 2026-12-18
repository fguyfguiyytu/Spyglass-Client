package com.spyglass.client.render.animation;

import com.spyglass.client.render.Easing;

/**
 * Timeline animation interpolating width and height. Values must be finite
 * and non-negative.
 */
public final class SizeAnimation extends Vector2Animation {
    public SizeAnimation(float durationSeconds, Easing easing,
                         float fromWidth, float fromHeight, float toWidth, float toHeight) {
        super(durationSeconds, easing, validateSize(fromWidth, "fromWidth"), validateSize(fromHeight, "fromHeight"),
                validateSize(toWidth, "toWidth"), validateSize(toHeight, "toHeight"));
    }

    public SizeAnimation(float durationSeconds, float fromWidth, float fromHeight, float toWidth, float toHeight) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromWidth, fromHeight, toWidth, toHeight);
    }

    @Override
    public SizeAnimation configure(float fromWidth, float fromHeight, float toWidth, float toHeight,
                                   float durationSeconds, Easing easing) {
        setRange(fromWidth, fromHeight, toWidth, toHeight);
        setDurationSeconds(durationSeconds);
        setEasing(easing);
        return this;
    }

    @Override
    public SizeAnimation setRange(float fromWidth, float fromHeight, float toWidth, float toHeight) {
        return (SizeAnimation) super.setRange(validateSize(fromWidth, "fromWidth"),
                validateSize(fromHeight, "fromHeight"), validateSize(toWidth, "toWidth"),
                validateSize(toHeight, "toHeight"));
    }

    public float getFromWidth() {
        return getFromX();
    }

    public float getFromHeight() {
        return getFromY();
    }

    public float getToWidth() {
        return getToX();
    }

    public float getToHeight() {
        return getToY();
    }

    public float getWidth() {
        return getX();
    }

    public float getHeight() {
        return getY();
    }

    private static float validateSize(float value, String name) {
        requireFinite(value, name);
        if (value < 0.0F) {
            throw new IllegalArgumentException(name + " must not be negative");
        }
        return value;
    }
}

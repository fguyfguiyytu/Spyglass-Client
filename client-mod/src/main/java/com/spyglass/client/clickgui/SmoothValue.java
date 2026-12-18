package com.spyglass.client.clickgui;

/**
 * Exponential frame-rate independent smoothing for hover states, toggle knobs
 * and scrolling. Unlike a one-shot {@code Animation}, the value keeps tracking
 * a changing target without restarting.
 */
public final class SmoothValue {
    private final float speed;
    private float value;
    private float target;

    public SmoothValue(float initialValue, float speed) {
        if (Float.isNaN(initialValue) || Float.isInfinite(initialValue)) {
            throw new IllegalArgumentException("Initial value must be finite");
        }
        if (Float.isNaN(speed) || Float.isInfinite(speed) || speed <= 0.0F) {
            throw new IllegalArgumentException("Smoothing speed must be finite and positive");
        }
        this.value = initialValue;
        this.target = initialValue;
        this.speed = speed;
    }

    public void setTarget(float target) {
        if (Float.isNaN(target) || Float.isInfinite(target)) {
            throw new IllegalArgumentException("Target value must be finite");
        }
        this.target = target;
    }

    /**
     * Jumps immediately to a value without animation.
     */
    public void snap(float value) {
        setTarget(value);
        this.value = value;
    }

    public float getTarget() {
        return target;
    }

    public float get() {
        return value;
    }

    /**
     * Advances toward the target using exponential decay; large or unstable
     * frame deltas cannot overshoot. Negative or non-finite deltas are rejected.
     */
    public float update(float deltaSeconds) {
        if (Float.isNaN(deltaSeconds) || Float.isInfinite(deltaSeconds) || deltaSeconds < 0.0F) {
            throw new IllegalArgumentException("Delta must be finite and non-negative");
        }
        if (deltaSeconds > 0.0F && value != target) {
            float factor = 1.0F - (float) Math.exp(-speed * deltaSeconds);
            value += (target - value) * factor;
            if (Math.abs(target - value) < 0.0005F) {
                value = target;
            }
        }
        return value;
    }
}

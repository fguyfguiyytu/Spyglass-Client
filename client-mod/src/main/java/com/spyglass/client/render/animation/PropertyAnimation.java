package com.spyglass.client.render.animation;

import com.spyglass.client.render.Animation;
import com.spyglass.client.render.Easing;

/**
 * Timeline animation that interpolates one numeric property with an eased curve.
 * Instances are reusable through {@link #configure(float, float, float, Easing)}
 * and are normally owned by {@link com.spyglass.client.render.AnimationManager}.
 */
public class PropertyAnimation extends Animation {
    private float fromValue;
    private float toValue;

    public PropertyAnimation(float durationSeconds, Easing easing, float fromValue, float toValue) {
        super(durationSeconds, easing);
        setRange(fromValue, toValue);
    }

    public PropertyAnimation(float durationSeconds, float fromValue, float toValue) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromValue, toValue);
    }

    /**
     * Changes endpoints without starting; use {@link #start()} or
     * {@code AnimationManager} factories to play.
     */
    public PropertyAnimation configure(float fromValue, float toValue, float durationSeconds, Easing easing) {
        setRange(fromValue, toValue);
        setDurationSeconds(durationSeconds);
        setEasing(easing);
        return this;
    }

    public PropertyAnimation setRange(float fromValue, float toValue) {
        if (Float.isNaN(fromValue) || Float.isInfinite(fromValue)
                || Float.isNaN(toValue) || Float.isInfinite(toValue)) {
            throw new IllegalArgumentException("Animation values must be finite");
        }
        this.fromValue = fromValue;
        this.toValue = toValue;
        return this;
    }

    public float getFromValue() {
        return fromValue;
    }

    public float getToValue() {
        return toValue;
    }

    /**
     * Current interpolated numeric value.
     */
    public float getValue() {
        return fromValue + (toValue - fromValue) * getProgress();
    }

    public float getCurrentValue() {
        return getValue();
    }
}

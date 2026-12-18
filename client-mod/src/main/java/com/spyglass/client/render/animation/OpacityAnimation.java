package com.spyglass.client.render.animation;

import com.spyglass.client.render.Easing;

/**
 * Numeric animation constrained to the opacity range [0, 1].
 */
public final class OpacityAnimation extends PropertyAnimation {
    public OpacityAnimation(float durationSeconds, Easing easing, float fromValue, float toValue) {
        super(durationSeconds, easing, validateOpacity(fromValue), validateOpacity(toValue));
    }

    public OpacityAnimation(float durationSeconds, float fromValue, float toValue) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromValue, toValue);
    }

    @Override
    public OpacityAnimation configure(float fromValue, float toValue, float durationSeconds, Easing easing) {
        setRange(validateOpacity(fromValue), validateOpacity(toValue));
        setDurationSeconds(durationSeconds);
        setEasing(easing);
        return this;
    }

    @Override
    public OpacityAnimation setRange(float fromValue, float toValue) {
        return (OpacityAnimation) super.setRange(validateOpacity(fromValue), validateOpacity(toValue));
    }

    /**
     * Returns a copy of a colour scaled by this opacity animation's current
     * eased value.
     */
    public com.spyglass.client.render.RenderColor applyAlpha(com.spyglass.client.render.RenderColor color) {
        if (color == null) {
            throw new NullPointerException("Colour must not be null");
        }
        return color.multiplyAlpha(getValue());
    }

    private static float validateOpacity(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value) || value < 0.0F || value > 1.0F) {
            throw new IllegalArgumentException("Opacity must be finite and in [0, 1]");
        }
        return value;
    }
}

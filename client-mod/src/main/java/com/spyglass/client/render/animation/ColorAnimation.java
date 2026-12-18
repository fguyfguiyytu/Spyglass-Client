package com.spyglass.client.render.animation;

import com.spyglass.client.render.Animation;
import com.spyglass.client.render.Easing;
import com.spyglass.client.render.RenderColor;

import java.util.Objects;

/**
 * Timeline animation interpolating all RGBA channels between two colours.
 */
public final class ColorAnimation extends Animation {
    private RenderColor fromColor;
    private RenderColor toColor;

    public ColorAnimation(float durationSeconds, Easing easing, RenderColor fromColor, RenderColor toColor) {
        super(durationSeconds, easing);
        setColors(fromColor, toColor);
    }

    public ColorAnimation(float durationSeconds, RenderColor fromColor, RenderColor toColor) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC, fromColor, toColor);
    }

    public ColorAnimation configure(RenderColor fromColor, RenderColor toColor,
                                    float durationSeconds, Easing easing) {
        setColors(fromColor, toColor);
        setDurationSeconds(durationSeconds);
        setEasing(easing);
        return this;
    }

    public ColorAnimation setColors(RenderColor fromColor, RenderColor toColor) {
        this.fromColor = Objects.requireNonNull(fromColor, "From colour must not be null");
        this.toColor = Objects.requireNonNull(toColor, "To colour must not be null");
        return this;
    }

    public RenderColor getFromColor() {
        return fromColor;
    }

    public RenderColor getToColor() {
        return toColor;
    }

    /**
     * Current interpolated RGBA colour.
     */
    public RenderColor getValue() {
        return RenderColor.lerp(fromColor, toColor, getProgress());
    }

    public RenderColor getCurrentColor() {
        return getValue();
    }
}

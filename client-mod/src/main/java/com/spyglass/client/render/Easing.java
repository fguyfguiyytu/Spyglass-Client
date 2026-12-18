package com.spyglass.client.render;

/**
 * Pure easing curves for UI transitions. Input is clamped to [0, 1].
 */
public enum Easing {
    LINEAR {
        @Override
        float transform(float t) {
            return t;
        }
    },
    EASE_IN_QUAD {
        @Override
        float transform(float t) {
            return t * t;
        }
    },
    EASE_OUT_QUAD {
        @Override
        float transform(float t) {
            float inverse = 1.0F - t;
            return 1.0F - inverse * inverse;
        }
    },
    EASE_IN_OUT_QUAD {
        @Override
        float transform(float t) {
            if (t < 0.5F) {
                return 2.0F * t * t;
            }
            float inverse = -2.0F * t + 2.0F;
            return 1.0F - (inverse * inverse) / 2.0F;
        }
    },
    EASE_IN_CUBIC {
        @Override
        float transform(float t) {
            return t * t * t;
        }
    },
    EASE_OUT_CUBIC {
        @Override
        float transform(float t) {
            float inverse = 1.0F - t;
            return 1.0F - inverse * inverse * inverse;
        }
    },
    EASE_IN_OUT_CUBIC {
        @Override
        float transform(float t) {
            if (t < 0.5F) {
                return 4.0F * t * t * t;
            }
            float inverse = -2.0F * t + 2.0F;
            return 1.0F - (inverse * inverse * inverse) / 2.0F;
        }
    },
    EASE_IN_SINE {
        @Override
        float transform(float t) {
            return 1.0F - (float) Math.cos(t * Math.PI * 0.5D);
        }
    },
    EASE_OUT_SINE {
        @Override
        float transform(float t) {
            return (float) Math.sin(t * Math.PI * 0.5D);
        }
    },
    EASE_IN_OUT_SINE {
        @Override
        float transform(float t) {
            return -(float) (Math.cos(Math.PI * t) - 1.0D) * 0.5F;
        }
    };

    /**
     * Applies the curve to a progress value. Values below zero or above one
     * are clamped; NaN is rejected.
     */
    public float apply(float progress) {
        if (Float.isNaN(progress)) {
            throw new IllegalArgumentException("Progress must not be NaN");
        }
        float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        return transform(clamped);
    }

    abstract float transform(float progress);
}

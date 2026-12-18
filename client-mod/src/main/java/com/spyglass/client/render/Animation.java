package com.spyglass.client.render;

import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Base class for all frame-delta driven UI animations.
 *
 * <p>Time advances by elapsed seconds supplied to {@link #update(float)}, never
 * by a fixed frame assumption. The base implementation is a pure progress clock
 * (kept source-compatible with the original Spyglass Animation API) and owns
 * duration, easing, start/pause/resume/reset, true backward playback,
 * completion callbacks and lifecycle state. Property subclasses use
 * {@link #getProgress()} to interpolate numbers, opacity, colours, positions
 * and sizes.</p>
 *
 * <p>Instances are independent of Minecraft and OpenGL and therefore safe to
 * use in plain unit tests. Long-lived UI code should let
 * {@link AnimationManager} own and reuse its animations.</p>
 */
public class Animation {
    private static final Logger LOGGER = Logger.getLogger(Animation.class.getName());

    private float durationSeconds;
    private Easing easing;
    /** Double-precision elapsed time avoids drift when summing small frame deltas. */
    private double elapsedSeconds;
    private float direction = 1.0F;
    private boolean running;
    private boolean paused;
    private boolean completedNotified;
    private Runnable onComplete;

    public Animation(float durationSeconds, Easing easing) {
        setDurationSeconds(durationSeconds);
        this.easing = Objects.requireNonNull(easing, "Easing must not be null");
    }

    public Animation(float durationSeconds) {
        this(durationSeconds, Easing.EASE_OUT_CUBIC);
    }

    /**
     * Starts (or restarts) the animation from zero in the forward direction.
     */
    public Animation start() {
        elapsedSeconds = 0.0D;
        direction = 1.0F;
        running = true;
        paused = false;
        completedNotified = false;
        return this;
    }

    /**
     * Pauses gameplay without clearing elapsed progress. Pausing an idle or
     * completed animation is a no-op.
     */
    public void pause() {
        if (running) {
            running = false;
            paused = true;
        }
    }

    /**
     * Resumes an animation previously paused by {@link #pause()}.
     */
    public Animation resume() {
        if (paused && !isFinished()) {
            running = true;
            paused = false;
        }
        return this;
    }

    /**
     * Stops and rewinds to the beginning in the forward direction.
     */
    public void reset() {
        elapsedSeconds = 0.0D;
        direction = 1.0F;
        running = false;
        paused = false;
        completedNotified = false;
    }

    /**
     * Mirrors the current timeline position and continues. This preserves the
     * original Spyglass API semantics: progress becomes {@code 1 - linear}
     * and then advances at normal speed from there.
     */
    public Animation reverse() {
        elapsedSeconds = durationSeconds - elapsedSeconds;
        direction = 1.0F;
        running = true;
        paused = false;
        completedNotified = false;
        return this;
    }

    /**
     * Reverses playback direction from the current position. A running
     * forward animation now plays toward the start; a completed forward
     * animation begins at the end and plays back to zero. Returns {@code this}
     * for fluent use.
     */
    public Animation reversePlayback() {
        if (direction >= 0.0F) {
            if (elapsedSeconds >= durationSeconds) {
                elapsedSeconds = durationSeconds;
            }
            direction = -1.0F;
        } else {
            if (elapsedSeconds <= 0.0F) {
                elapsedSeconds = 0.0F;
            }
            direction = 1.0F;
        }
        running = true;
        paused = false;
        completedNotified = false;
        return this;
    }

    /**
     * Plays backward from the end toward zero. If already at zero the playback
     * starts from the end; otherwise it continues from the current position.
     */
    public Animation playBackward() {
        if (elapsedSeconds <= 0.0F && direction >= 0.0F) {
            elapsedSeconds = durationSeconds;
        }
        direction = -1.0F;
        running = true;
        paused = false;
        completedNotified = false;
        return this;
    }

    /**
     * Plays forward toward the end. If already at the end playback resumes
     * from zero; otherwise it continues from the current position.
     */
    public Animation playForward() {
        if (elapsedSeconds >= durationSeconds && direction < 0.0F) {
            elapsedSeconds = 0.0F;
        }
        direction = 1.0F;
        running = true;
        paused = false;
        completedNotified = false;
        return this;
    }

    /**
     * Advances the animation when running.
     *
     * @param deltaSeconds non-negative elapsed frame time in seconds
     * @return the current eased progress in [0, 1]
     */
    public float update(float deltaSeconds) {
        if (Float.isNaN(deltaSeconds) || Float.isInfinite(deltaSeconds) || deltaSeconds < 0.0F) {
            throw new IllegalArgumentException("Delta must be a finite non-negative number of seconds");
        }
        if (running) {
            double next = elapsedSeconds + deltaSeconds * (double) direction;
            if (direction >= 0.0F) {
                if (next >= durationSeconds) {
                    elapsedSeconds = durationSeconds;
                    complete();
                } else {
                    elapsedSeconds = next;
                }
            } else {
                if (next <= 0.0D) {
                    elapsedSeconds = 0.0D;
                    complete();
                } else {
                    elapsedSeconds = next;
                }
            }
        }
        return getProgress();
    }

    /**
     * Eased progress in [0, 1].
     */
    public float getProgress() {
        return easing.apply(getLinearProgress());
    }

    /**
     * Unmodified time progress in [0, 1].
     */
    public float getLinearProgress() {
        return (float) Math.max(0.0D, Math.min(1.0D, elapsedSeconds / durationSeconds));
    }

    /**
     * Interpolates a scalar using the current eased progress.
     */
    public float getValue(float from, float to) {
        return from + (to - from) * getProgress();
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isFinished() {
        if (direction >= 0.0F) {
            return elapsedSeconds >= durationSeconds;
        }
        return elapsedSeconds <= 0.0F && !running && !paused;
    }

    /**
     * Current playback direction: {@code 1} forward, {@code -1} backward.
     */
    public float getDirection() {
        return direction;
    }

    public float getDurationSeconds() {
        return durationSeconds;
    }

    /**
     * Changes duration while keeping elapsed seconds clamped. Useful when
     * reusing an animation from {@link AnimationManager}.
     */
    public Animation setDurationSeconds(float durationSeconds) {
        if (Float.isNaN(durationSeconds) || Float.isInfinite(durationSeconds) || durationSeconds <= 0.0F) {
            throw new IllegalArgumentException("Duration must be a finite positive number of seconds");
        }
        this.durationSeconds = durationSeconds;
        if (elapsedSeconds > durationSeconds) {
            elapsedSeconds = durationSeconds;
        }
        return this;
    }

    public Easing getEasing() {
        return easing;
    }

    public Animation setEasing(Easing easing) {
        this.easing = Objects.requireNonNull(easing, "Easing must not be null");
        return this;
    }

    /**
     * Registers a completion callback invoked once when a running animation
     * reaches its endpoint. The callback is not fired by pause/reset/reverse.
     */
    public Animation setOnCompleteListener(Runnable listener) {
        this.onComplete = listener;
        return this;
    }

    public Animation onComplete(Runnable listener) {
        return setOnCompleteListener(listener);
    }

    public Animation clearOnCompleteListener() {
        this.onComplete = null;
        return this;
    }

    public Runnable getOnCompleteListener() {
        return onComplete;
    }

    public float getRemainingSeconds() {
        return direction >= 0.0F ? (float) Math.max(0.0D, durationSeconds - elapsedSeconds)
                : (float) Math.max(0.0D, elapsedSeconds);
    }

    private void complete() {
        running = false;
        paused = false;
        if (completedNotified) {
            return;
        }
        completedNotified = true;
        Runnable callback = onComplete;
        if (callback != null) {
            try {
                callback.run();
            } catch (RuntimeException error) {
                LOGGER.log(Level.WARNING, "Animation completion callback failed", error);
            } catch (Error error) {
                LOGGER.log(Level.WARNING, "Animation completion callback failed", error);
            }
        }
    }
}

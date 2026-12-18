package com.spyglass.client.render;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AnimationTest {
    private static final float TOLERANCE = 0.00001F;

    @Test
    public void startsStoppedAtZeroWithDefaultEaseOutCubic() {
        Animation animation = new Animation(0.4F);

        assertEquals(0.4F, animation.getDurationSeconds(), 0.0F);
        assertSame(Easing.EASE_OUT_CUBIC, animation.getEasing());
        assertFalse(animation.isRunning());
        assertFalse(animation.isFinished());
        assertEquals(0.0F, animation.getProgress(), 0.0F);
        assertEquals(0.0F, animation.update(1.0F), 0.0F);
        assertFalse(animation.isFinished());
    }

    @Test
    public void updateAccumulatesTimeAndAppliesEasing() {
        Animation animation = new Animation(1.0F, Easing.LINEAR);

        assertSame(animation, animation.start());
        assertTrue(animation.isRunning());
        assertEquals(0.25F, animation.update(0.25F), TOLERANCE);
        assertEquals(0.25F, animation.getLinearProgress(), TOLERANCE);
        assertEquals(0.75F, animation.update(0.5F), TOLERANCE);
        assertEquals(0.75F, animation.getValue(0.0F, 1.0F), TOLERANCE);
        assertEquals(25.0F, animation.getValue(10.0F, 30.0F), TOLERANCE);
        assertFalse(animation.isFinished());
        assertTrue(animation.isRunning());

        Animation eased = new Animation(0.5F, Easing.EASE_OUT_CUBIC).start();
        assertEquals(0.875F, eased.update(0.25F), TOLERANCE);
        assertEquals(0.5F, eased.getLinearProgress(), TOLERANCE);
    }

    @Test
    public void completionClampsProgressAndStopsAdvancing() {
        Animation animation = new Animation(0.5F, Easing.LINEAR).start();

        assertEquals(0.4F, animation.update(0.2F), TOLERANCE);
        assertEquals(1.0F, animation.update(0.3F), TOLERANCE);
        assertTrue(animation.isFinished());
        assertFalse(animation.isRunning());
        assertEquals(1.0F, animation.getLinearProgress(), 0.0F);
        assertEquals(1.0F, animation.update(5.0F), TOLERANCE);
        assertEquals(1.0F, animation.getProgress(), 0.0F);
    }

    @Test
    public void pauseResetAndStartControlPlayback() {
        Animation animation = new Animation(1.0F, Easing.LINEAR).start();
        animation.update(0.25F);

        animation.pause();
        assertFalse(animation.isRunning());
        assertEquals(0.25F, animation.update(0.5F), TOLERANCE);
        assertTrue(animation.update(0.0F) == 0.25F);

        animation.start();
        assertTrue(animation.isRunning());
        assertEquals(0.0F, animation.getProgress(), 0.0F);
        animation.update(0.5F);
        animation.reset();
        assertFalse(animation.isRunning());
        assertEquals(0.0F, animation.getLinearProgress(), 0.0F);
    }

    @Test
    public void reverseContinuesFromCurrentPosition() {
        Animation animation = new Animation(1.0F, Easing.LINEAR).start();
        animation.update(0.25F);

        assertSame(animation, animation.reverse());
        assertTrue(animation.isRunning());
        assertEquals(0.75F, animation.getLinearProgress(), TOLERANCE);
        assertEquals(0.75F, animation.update(0.0F), TOLERANCE);
        assertEquals(0.875F, animation.update(0.125F), TOLERANCE);
        assertEquals(1.0F, animation.update(1.0F), TOLERANCE);
        assertTrue(animation.isFinished());
        assertFalse(animation.isRunning());

        animation.reverse();
        assertTrue(animation.isRunning());
        assertEquals(0.0F, animation.getLinearProgress(), TOLERANCE);
        assertEquals(0.25F, animation.update(0.25F), TOLERANCE);
    }

    @Test
    public void rejectsInvalidConfigurationAndDeltasWithoutCorruptingProgress() {
        assertThrows(IllegalArgumentException.class, () -> new Animation(0.0F));
        assertThrows(IllegalArgumentException.class, () -> new Animation(-1.0F));
        assertThrows(IllegalArgumentException.class, () -> new Animation(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> new Animation(Float.POSITIVE_INFINITY));
        assertThrows(NullPointerException.class, () -> new Animation(1.0F, null));

        Animation animation = new Animation(1.0F, Easing.LINEAR).start();
        animation.update(0.4F);
        assertThrows(IllegalArgumentException.class, () -> animation.update(-0.1F));
        assertThrows(IllegalArgumentException.class, () -> animation.update(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> animation.update(Float.POSITIVE_INFINITY));
        assertEquals(0.4F, animation.getProgress(), TOLERANCE);
        assertTrue(animation.isRunning());
    }

    @Test
    public void resumeContinuesPausedAnimationAndCompletionCallbackFiresOnce() {
        final int[] completions = {0};
        Animation animation = new Animation(1.0F, Easing.LINEAR)
                .setOnCompleteListener(new Runnable() {
                    @Override
                    public void run() {
                        completions[0]++;
                    }
                }).start();
        assertEquals(0.25F, animation.update(0.25F), TOLERANCE);
        animation.pause();
        assertTrue(animation.isPaused());
        assertFalse(animation.isRunning());
        assertEquals(0, completions[0]);
        assertEquals(0.25F, animation.update(0.5F), TOLERANCE);
        animation.resume();
        assertFalse(animation.isPaused());
        assertTrue(animation.isRunning());
        assertEquals(0.5F, animation.update(0.25F), TOLERANCE);
        assertEquals(0.75F, animation.update(0.25F), TOLERANCE);
        assertEquals("callback must not fire before endpoint", 0, completions[0]);
        assertEquals(1.0F, animation.update(0.25F), TOLERANCE);
        assertEquals(1, completions[0]);
        assertFalse(animation.isRunning());
        animation.update(2.0F);
        assertEquals("completion callback must fire exactly once", 1, completions[0]);

        // Restarting allows the callback to fire once again on the next completion.
        animation.start();
        animation.update(5.0F);
        assertEquals(2, completions[0]);
    }

    @Test
    public void backwardPlaybackRunsFromEndToZeroAndFiresCallback() {
        final int[] completed = {0};
        Animation animation = new Animation(1.0F, Easing.LINEAR)
                .onComplete(new Runnable() {
                    @Override
                    public void run() {
                        completed[0]++;
                    }
                });
        animation.start();
        animation.update(1.0F);
        assertEquals(1, completed[0]);

        animation.playBackward();
        assertTrue(animation.isRunning());
        assertEquals(-1.0F, animation.getDirection(), 0.0F);
        assertFalse(animation.isFinished());
        assertEquals(1.0F, animation.getLinearProgress(), TOLERANCE);
        assertEquals(0.75F, animation.update(0.25F), TOLERANCE);
        animation.pause();
        assertEquals(0.75F, animation.getLinearProgress(), TOLERANCE);
        animation.resume();
        assertEquals(0.5F, animation.update(0.25F), TOLERANCE);
        assertEquals(0.0F, animation.update(0.5F), TOLERANCE);
        assertTrue(animation.isFinished());
        assertFalse(animation.isRunning());
        assertEquals(0.0F, animation.getLinearProgress(), TOLERANCE);
        assertEquals("completion callback fires at end of backward playback", 2, completed[0]);
        animation.update(1.0F);
        assertEquals(2, completed[0]);
    }

    @Test
    public void reversePlaybackTogglesDirectionFromCurrentPosition() {
        Animation animation = new Animation(1.0F, Easing.LINEAR).start();
        animation.update(0.6F);
        animation.reversePlayback();
        assertEquals(-1.0F, animation.getDirection(), 0.0F);
        assertTrue(animation.isRunning());
        assertEquals(0.4F, animation.update(0.2F), TOLERANCE);
        animation.reversePlayback();
        assertEquals(1.0F, animation.getDirection(), 0.0F);
        assertTrue(animation.isRunning());
        assertEquals(0.6F, animation.update(0.2F), TOLERANCE);
    }

    @Test
    public void durationAndEasingCanBeChangedForReusedAnimations() {
        Animation animation = new Animation(1.0F, Easing.LINEAR);
        animation.setDurationSeconds(2.0F).setEasing(Easing.EASE_OUT_QUAD);
        assertEquals(2.0F, animation.getDurationSeconds(), 0.0F);
        assertSame(Easing.EASE_OUT_QUAD, animation.getEasing());
        animation.start();
        assertEquals(0.75F, animation.update(1.0F), TOLERANCE);
        assertEquals(1.0F, animation.getRemainingSeconds(), TOLERANCE);
        assertThrows(IllegalArgumentException.class, () -> animation.setDurationSeconds(0.0F));
        assertThrows(NullPointerException.class, () -> animation.setEasing(null));
    }

    @Test
    public void callbackFailuresDoNotBreakAnimationTimeline() {
        Animation animation = new Animation(0.1F, Easing.LINEAR).start();
        animation.setOnCompleteListener(new Runnable() {
            @Override
            public void run() {
                throw new IllegalStateException("callback failure");
            }
        });
        assertEquals(1.0F, animation.update(1.0F), TOLERANCE);
        assertFalse(animation.isRunning());
        assertTrue(animation.isFinished());
        animation.clearOnCompleteListener();
        animation.start();
        assertEquals(1.0F, animation.update(1.0F), TOLERANCE);
    }
}

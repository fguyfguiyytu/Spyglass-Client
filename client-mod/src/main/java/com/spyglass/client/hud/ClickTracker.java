package com.spyglass.client.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Client-side sliding-window counter for left and right mouse clicks.
 *
 * <p>Only press edges forwarded while no screen is open should be recorded by
 * the Forge adapter. Time is represented as monotonic nanoseconds so the CPS
 * display decays smoothly even when no new click arrives.</p>
 */
public final class ClickTracker {
    public static final int LEFT_BUTTON = 0;
    public static final int RIGHT_BUTTON = 1;
    public static final long WINDOW_NANOS = 1_000_000_000L;

    private final LongSupplier nanoClock;
    private final Deque<Long> leftClicks = new ArrayDeque<Long>();
    private final Deque<Long> rightClicks = new ArrayDeque<Long>();

    public ClickTracker() {
        this(new LongSupplier() {
            @Override
            public long getAsLong() {
                return System.nanoTime();
            }
        });
    }

    /**
     * Creates a tracker with an injectable monotonic clock, primarily for tests.
     */
    public ClickTracker(LongSupplier nanoClock) {
        this.nanoClock = Objects.requireNonNull(nanoClock, "Nano clock must not be null");
    }

    /**
     * Records a press edge for button 0 (left) or 1 (right). Other buttons are
     * ignored. Each press is counted once; releasing a button is not a click.
     */
    public synchronized void recordClick(int button) {
        if (button != LEFT_BUTTON && button != RIGHT_BUTTON) {
            return;
        }
        long now = nanoClock.getAsLong();
        prune(leftClicks, now);
        prune(rightClicks, now);
        if (button == LEFT_BUTTON) {
            leftClicks.addLast(Long.valueOf(now));
        } else {
            rightClicks.addLast(Long.valueOf(now));
        }
    }

    public synchronized int getLeftCps() {
        return count(leftClicks, nanoClock.getAsLong());
    }

    public synchronized int getRightCps() {
        return count(rightClicks, nanoClock.getAsLong());
    }

    public synchronized int getTotalCps() {
        return getLeftCps() + getRightCps();
    }

    public synchronized void clear() {
        leftClicks.clear();
        rightClicks.clear();
    }

    private static void prune(Deque<Long> clicks, long now) {
        long cutoff = now - WINDOW_NANOS;
        while (!clicks.isEmpty() && clicks.peekFirst().longValue() <= cutoff) {
            clicks.removeFirst();
        }
    }

    private static int count(Deque<Long> clicks, long now) {
        prune(clicks, now);
        return clicks.size();
    }
}

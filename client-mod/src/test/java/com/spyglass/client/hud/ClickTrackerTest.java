package com.spyglass.client.hud;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class ClickTrackerTest {
    private static final long MS = 1_000_000L;

    @Test
    public void startsAtZeroAndCountsLeftAndRightPressesSeparately() {
        final long[] now = {0L};
        ClickTracker tracker = new ClickTracker(() -> now[0]);

        assertEquals(0, tracker.getLeftCps());
        assertEquals(0, tracker.getRightCps());
        assertEquals(0, tracker.getTotalCps());

        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        tracker.recordClick(ClickTracker.RIGHT_BUTTON);

        assertEquals(2, tracker.getLeftCps());
        assertEquals(1, tracker.getRightCps());
        assertEquals(3, tracker.getTotalCps());
    }

    @Test
    public void countsOnlyClicksWithinTheTrailingOneSecondWindow() {
        final long[] now = {0L};
        ClickTracker tracker = new ClickTracker(() -> now[0]);
        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        tracker.recordClick(ClickTracker.RIGHT_BUTTON);

        now[0] = 500L * MS;
        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        assertEquals(3, tracker.getLeftCps());
        assertEquals(1, tracker.getRightCps());

        now[0] = 999L * MS + 999_999L;
        assertEquals(3, tracker.getLeftCps());
        assertEquals(1, tracker.getRightCps());
        assertEquals(4, tracker.getTotalCps());

        now[0] = 1_000L * MS;
        assertEquals(1, tracker.getLeftCps());
        assertEquals(0, tracker.getRightCps());
        assertEquals(1, tracker.getTotalCps());

        now[0] = 1_499L * MS + 999_999L;
        assertEquals(1, tracker.getLeftCps());

        now[0] = 1_500L * MS;
        assertEquals(0, tracker.getLeftCps());
        assertEquals(0, tracker.getTotalCps());
    }

    @Test
    public void ignoresNonClickButtonsAndClearResetsBothCounters() {
        final long[] now = {10L * MS};
        AtomicLong reads = new AtomicLong();
        LongSupplier clock = () -> {
            reads.incrementAndGet();
            return now[0];
        };
        ClickTracker tracker = new ClickTracker(clock);

        tracker.recordClick(-1);
        tracker.recordClick(2);
        tracker.recordClick(99);
        assertEquals(0L, reads.get());
        assertEquals(0, tracker.getTotalCps());
        assertEquals(2L, reads.get());

        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        tracker.recordClick(ClickTracker.RIGHT_BUTTON);
        assertEquals(2, tracker.getTotalCps());
        tracker.clear();
        assertEquals(0, tracker.getTotalCps());
    }

    @Test
    public void handlesBurstsAndDecaysWithoutNewInput() {
        final long[] now = {0L};
        ClickTracker tracker = new ClickTracker(() -> now[0]);
        for (int click = 0; click < 100; click++) {
            tracker.recordClick(click % 2 == 0 ? ClickTracker.LEFT_BUTTON : ClickTracker.RIGHT_BUTTON);
        }
        assertEquals(50, tracker.getLeftCps());
        assertEquals(50, tracker.getRightCps());
        assertEquals(100, tracker.getTotalCps());

        now[0] = 600L * MS;
        assertEquals(100, tracker.getTotalCps());
        now[0] = ClickTracker.WINDOW_NANOS + 1L;
        assertEquals(0, tracker.getTotalCps());
    }

    @Test
    public void defaultTrackerUsesMonotonicTimeAndRejectsNullClock() {
        ClickTracker tracker = new ClickTracker();
        tracker.recordClick(ClickTracker.LEFT_BUTTON);
        assertEquals(1, tracker.getLeftCps());
        tracker.recordClick(ClickTracker.RIGHT_BUTTON);
        assertEquals(1, tracker.getRightCps());
        assertThrows(NullPointerException.class, () -> new ClickTracker(null));
    }
}

package com.spyglass.client.notification;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * Thread-safe notification queue with bounded capacity, duplicate suppression,
 * automatic expiry and delta-time enter/exit animation.
 *
 * <p>Posting never touches OpenGL and never blocks on rendering. File/config
 * worker threads may post; {@link #tick(float)} is called on the client thread
 * before the overlay draws the active notifications.</p>
 */
public final class NotificationManager {
    public static final int DEFAULT_MAX_VISIBLE = 4;
    public static final long DEFAULT_DURATION_MS = 3000L;
    public static final float DEFAULT_ANIMATION_SECONDS = 0.18F;
    public static final float DEFAULT_OPACITY = 0.95F;
    private static final int HARD_QUEUE_LIMIT = 24;
    private static final int MAX_TITLE_LENGTH = 32;
    private static final int MAX_MESSAGE_LENGTH = 110;

    private static final NotificationManager INSTANCE = new NotificationManager(System::nanoTime);

    private final LongSupplier clock;
    private final ArrayDeque<Notification> active = new ArrayDeque<Notification>();
    private long nextId = 1L;

    private volatile boolean enabled = true;
    private volatile NotificationPosition position = NotificationPosition.TOP_RIGHT;
    private volatile long durationMillis = DEFAULT_DURATION_MS;
    private volatile float animationSeconds = DEFAULT_ANIMATION_SECONDS;
    private volatile int maxVisible = DEFAULT_MAX_VISIBLE;
    private volatile boolean background = true;
    private volatile float opacity = DEFAULT_OPACITY;
    private volatile boolean sound = false;
    private boolean soundRequested;

    public NotificationManager(LongSupplier nanoClock) {
        this.clock = nanoClock == null ? System::nanoTime : nanoClock;
    }

    public static NotificationManager getInstance() {
        return INSTANCE;
    }

    public static void info(String title, String message) {
        INSTANCE.post(NotificationType.INFO, title, message);
    }

    public static void success(String title, String message) {
        INSTANCE.post(NotificationType.SUCCESS, title, message);
    }

    public static void warning(String title, String message) {
        INSTANCE.post(NotificationType.WARNING, title, message);
    }

    public static void error(String title, String message) {
        INSTANCE.post(NotificationType.ERROR, title, message);
    }

    public synchronized long post(NotificationType type, String title, String message) {
        if (!enabled || type == null) {
            return -1L;
        }
        String safeTitle = clean(title, "Spyglass", MAX_TITLE_LENGTH);
        String safeMessage = clean(message, "", MAX_MESSAGE_LENGTH);
        if (safeMessage.isEmpty() && safeTitle.isEmpty()) {
            return -1L;
        }
        for (Notification existing : active) {
            if (existing.matches(type, safeTitle, safeMessage)) {
                return -1L;
            }
        }
        while (active.size() >= HARD_QUEUE_LIMIT) {
            Notification oldest = active.peekFirst();
            if (oldest == null) {
                break;
            }
            active.pollFirst();
        }
        Notification notification = new Notification(nextId++, type, safeTitle, safeMessage,
                Math.max(250_000_000L, durationMillis * 1_000_000L));
        active.addLast(notification);
        trimToVisibleLimit();
        soundRequested = true;
        return notification.getId();
    }

    /**
     * Advances enter/exit animations and removes expired notifications.
     */
    public synchronized void tick(float deltaSeconds) {
        if (active.isEmpty()) {
            return;
        }
        double delta = Float.isNaN(deltaSeconds) || Float.isInfinite(deltaSeconds)
                ? 0.0D : Math.max(0.0D, Math.min(0.1F, deltaSeconds));
        Iterator<Notification> iterator = active.iterator();
        while (iterator.hasNext()) {
            Notification notification = iterator.next();
            if (notification.advance(delta, animationSeconds)) {
                iterator.remove();
            }
        }
        trimToVisibleLimit();
    }

    private void trimToVisibleLimit() {
        int limit = Math.max(1, maxVisible);
        if (active.size() <= limit) {
            return;
        }
        int nonExiting = 0;
        Iterator<Notification> newestFirst = active.descendingIterator();
        while (newestFirst.hasNext()) {
            Notification notification = newestFirst.next();
            if (!notification.isExiting()) {
                nonExiting++;
                if (nonExiting > limit) {
                    notification.beginExit();
                }
            }
        }
    }

    /**
     * Copies active items into a caller-provided scratch list to avoid per-frame
     * allocations in the renderer.
     */
    public synchronized void copyActive(List<Notification> destination) {
        destination.clear();
        destination.addAll(active);
    }

    public synchronized List<Notification> getActive() {
        return Collections.unmodifiableList(new ArrayList<Notification>(active));
    }

    public synchronized int getActiveCount() {
        return active.size();
    }

    public synchronized void clear() {
        active.clear();
        soundRequested = false;
    }

    public synchronized boolean consumeSoundRequest() {
        boolean requested = soundRequested && sound && enabled;
        soundRequested = false;
        return requested;
    }

    public synchronized void configure(boolean enabled, NotificationPosition position, long durationMillis,
                                       float animationSeconds, int maxVisible, boolean background,
                                       float opacity, boolean sound) {
        this.enabled = enabled;
        this.position = position == null ? NotificationPosition.TOP_RIGHT : position;
        this.durationMillis = Math.max(500L, Math.min(60_000L, durationMillis));
        this.animationSeconds = Float.isNaN(animationSeconds) || Float.isInfinite(animationSeconds)
                ? DEFAULT_ANIMATION_SECONDS : Math.max(0.0F, Math.min(2.0F, animationSeconds));
        this.maxVisible = Math.max(1, Math.min(8, maxVisible));
        this.background = background;
        this.opacity = Float.isNaN(opacity) || Float.isInfinite(opacity)
                ? DEFAULT_OPACITY : Math.max(0.1F, Math.min(1.0F, opacity));
        this.sound = sound;
        if (!enabled) {
            active.clear();
            soundRequested = false;
        }
        trimToVisibleLimit();
    }

    public boolean isEnabled() { return enabled; }
    public NotificationPosition getPosition() { return position; }
    public long getDurationMillis() { return durationMillis; }
    public float getAnimationSeconds() { return animationSeconds; }
    public int getMaxVisible() { return maxVisible; }
    public boolean isBackground() { return background; }
    public float getOpacity() { return opacity; }
    public boolean isSound() { return sound; }
    public long nowNanos() { return clock.getAsLong(); }

    private static String clean(String value, String fallback, int maxLength) {
        if (value == null) {
            return fallback;
        }
        StringBuilder builder = new StringBuilder();
        String trimmed = value.trim();
        for (int index = 0; index < trimmed.length() && builder.length() < maxLength; index++) {
            char character = trimmed.charAt(index);
            if (character >= 32 && character != 127) {
                builder.append(character);
            }
        }
        String result = builder.toString().trim();
        return result.isEmpty() ? fallback : result;
    }
}

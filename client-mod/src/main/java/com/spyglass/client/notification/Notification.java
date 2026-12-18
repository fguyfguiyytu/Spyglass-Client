package com.spyglass.client.notification;

/**
 * One queued toast. Animation progress is advanced by {@link NotificationManager}
 * using elapsed seconds so behaviour is independent of frame rate.
 */
public final class Notification {
    private final long id;
    private final NotificationType type;
    private final String title;
    private final String message;
    private final long durationNanos;
    private double ageSeconds;
    private double animation;
    private boolean exiting;

    Notification(long id, NotificationType type, String title, String message, long durationNanos) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.message = message;
        this.durationNanos = durationNanos;
        this.ageSeconds = 0.0D;
        this.animation = 0.0D;
    }

    public long getId() {
        return id;
    }

    public NotificationType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public String getMessage() {
        return message;
    }

    public float getAnimation() {
        return (float) Math.max(0.0D, Math.min(1.0D, animation));
    }

    public boolean isExiting() {
        return exiting;
    }

    public double getAgeSeconds() {
        return ageSeconds;
    }

    public double getDurationSeconds() {
        return durationNanos / 1_000_000_000.0D;
    }

    boolean advance(double deltaSeconds, double animationSeconds) {
        if (deltaSeconds > 0.0D) {
            ageSeconds += deltaSeconds;
        }
        double step = animationSeconds <= 0.0001D ? 1.0D : deltaSeconds / animationSeconds;
        if (!exiting) {
            animation = Math.min(1.0D, animation + step);
            if (ageSeconds >= durationNanos / 1_000_000_000.0D) {
                exiting = true;
            }
        } else {
            animation -= step;
        }
        return exiting && animation <= 0.0001D;
    }

    boolean matches(NotificationType type, String title, String message) {
        return this.type == type && this.title.equals(title) && this.message.equals(message);
    }

    void beginExit() {
        exiting = true;
    }
}

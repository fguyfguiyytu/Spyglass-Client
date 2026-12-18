package com.spyglass.client.notification;

/**
 * Screen corner for the notification stack.
 */
public enum NotificationPosition {
    TOP_RIGHT("Top Right"),
    TOP_LEFT("Top Left"),
    BOTTOM_RIGHT("Bottom Right"),
    BOTTOM_LEFT("Bottom Left");

    private final String label;

    NotificationPosition(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public boolean isRight() {
        return this == TOP_RIGHT || this == BOTTOM_RIGHT;
    }

    public boolean isBottom() {
        return this == BOTTOM_RIGHT || this == BOTTOM_LEFT;
    }

    public static NotificationPosition fromLabel(String label) {
        for (NotificationPosition position : values()) {
            if (position.label.equalsIgnoreCase(label) || position.name().equalsIgnoreCase(label)) {
                return position;
            }
        }
        return TOP_RIGHT;
    }
}

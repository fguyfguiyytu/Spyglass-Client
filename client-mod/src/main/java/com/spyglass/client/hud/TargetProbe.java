package com.spyglass.client.hud;

/**
 * Pure-Java target description used by {@link TargetSelector}. The Forge
 * adapter fills it from real client entities; keeping the validity rules here
 * makes switching, death and range handling unit-testable without Minecraft.
 */
public final class TargetProbe {
    public static final double MAX_DISTANCE = 8.0D;

    private final int entityId;
    private final String name;
    private final double distance;
    private final boolean usable;

    private TargetProbe(int entityId, String name, double distance, boolean usable) {
        this.entityId = entityId;
        this.name = name;
        this.distance = distance;
        this.usable = usable;
    }

    public static TargetProbe from(int entityId, String name, boolean alive, double distance) {
        boolean validName = name != null && !name.trim().isEmpty();
        boolean validDistance = !Double.isNaN(distance) && !Double.isInfinite(distance)
                && distance >= 0.0D && distance <= MAX_DISTANCE;
        return new TargetProbe(entityId, validName ? name.trim() : "", distance, alive && validName && validDistance);
    }

    public int getEntityId() {
        return entityId;
    }

    public String getName() {
        return name;
    }

    public double getDistance() {
        return distance;
    }

    public boolean isUsable() {
        return usable;
    }
}

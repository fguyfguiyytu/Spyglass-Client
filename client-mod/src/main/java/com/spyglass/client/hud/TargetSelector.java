package com.spyglass.client.hud;

/**
 * Deterministic target priority for Target HUD.
 *
 * <p>The crosshair target wins when valid; otherwise the last player attacked
 * by the local player remains tracked for a short window while alive and within
 * range. No combat input is generated or modified.</p>
 */
public final class TargetSelector {
    public static final long ATTACK_MEMORY_NANOS = 5_000_000_000L;

    private TargetSelector() {
    }

    public static TargetProbe select(TargetProbe crosshair, TargetProbe attacked,
                                     long nowNanos, long attackedAtNanos) {
        if (crosshair != null && crosshair.isUsable()) {
            return crosshair;
        }
        if (attacked != null && attacked.isUsable()) {
            long age = nowNanos - attackedAtNanos;
            if (age >= 0L && age <= ATTACK_MEMORY_NANOS) {
                return attacked;
            }
        }
        return null;
    }
}

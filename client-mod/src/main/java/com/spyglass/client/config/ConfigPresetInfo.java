package com.spyglass.client.config;

import java.util.Objects;

/**
 * Lightweight metadata for one stored configuration preset.
 */
public final class ConfigPresetInfo {
    private final String id;
    private final String displayName;
    private final long createdAt;
    private final long updatedAt;

    public ConfigPresetInfo(String id, String displayName, long createdAt, long updatedAt) {
        this.id = Objects.requireNonNull(id, "Preset id must not be null");
        this.displayName = Objects.requireNonNull(displayName, "Preset display name must not be null");
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /**
     * Safe ASCII file identifier (without extension).
     */
    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getName() {
        return displayName;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    public ConfigPresetInfo withUpdatedAt(long newUpdatedAt) {
        return new ConfigPresetInfo(id, displayName, createdAt, newUpdatedAt);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ConfigPresetInfo)) {
            return false;
        }
        ConfigPresetInfo info = (ConfigPresetInfo) other;
        return createdAt == info.createdAt && updatedAt == info.updatedAt
                && id.equals(info.id) && displayName.equals(info.displayName);
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + displayName.hashCode();
        result = 31 * result + (int) (createdAt ^ (createdAt >>> 32));
        result = 31 * result + (int) (updatedAt ^ (updatedAt >>> 32));
        return result;
    }

    @Override
    public String toString() {
        return displayName + " (" + id + ")";
    }
}

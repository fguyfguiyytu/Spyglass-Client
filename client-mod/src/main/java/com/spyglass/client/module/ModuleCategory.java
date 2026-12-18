package com.spyglass.client.module;

/**
 * Broad functional groups used to organise and present modules.
 *
 * <p>Categories are deliberately independent of any user interface so that
 * future front ends can lay them out differently without touching modules.</p>
 */
public enum ModuleCategory {
    COMBAT("Combat"),
    MOVEMENT("Movement"),
    RENDER("Render"),
    PLAYER("Player"),
    MISC("Misc");

    private final String displayName;

    ModuleCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }
}

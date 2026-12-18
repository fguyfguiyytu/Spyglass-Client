package com.spyglass.client.theme;

/** Built-in Spyglass appearance presets; CUSTOM uses user-selected global colours. */
public enum ThemePreset {
    MINIMAL("Minimal"),
    VIOLET("Violet"),
    ROSE("Rose"),
    CUSTOM("Custom");

    private final String label;

    ThemePreset(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static ThemePreset fromLabel(String label) {
        for (ThemePreset preset : values()) {
            if (preset.label.equalsIgnoreCase(label) || preset.name().equalsIgnoreCase(label)) {
                return preset;
            }
        }
        return MINIMAL;
    }
}

package com.spyglass.client.module.setting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A named choice from a fixed, ordered list of text modes.
 */
public final class ModeSetting extends Setting<String> {
    private final List<String> modes;

    public ModeSetting(String name, String description, String defaultValue, String... modes) {
        super(name, description, validateDefault(defaultValue, normalizeModes(modes)));
        this.modes = normalizeModes(modes);
    }

    public List<String> getModes() {
        return modes;
    }

    /**
     * Selects the next mode in declaration order, wrapping at the end.
     *
     * @return the newly selected mode
     */
    public String next() {
        int index = modes.indexOf(getValue());
        String next = modes.get((index + 1) % modes.size());
        setValue(next);
        return next;
    }

    /**
     * Selects the previous mode in declaration order, wrapping at the start.
     *
     * @return the newly selected mode
     */
    public String previous() {
        int index = modes.indexOf(getValue());
        String previous = modes.get((index - 1 + modes.size()) % modes.size());
        setValue(previous);
        return previous;
    }

    @Override
    protected String normalize(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Setting '" + getName() + "' cannot be null");
        }
        String trimmed = value.trim();
        if (!modes.contains(trimmed)) {
            throw new IllegalArgumentException(
                    "Unknown mode '" + value + "' for setting '" + getName() + "'; expected one of " + modes);
        }
        return trimmed;
    }

    private static List<String> normalizeModes(String[] modes) {
        if (modes == null || modes.length == 0) {
            throw new IllegalArgumentException("A mode setting requires at least one mode");
        }

        List<String> normalized = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        for (String mode : modes) {
            if (mode == null) {
                throw new IllegalArgumentException("Mode must not be null");
            }
            String trimmed = requireText(mode, "Mode");
            if (!seen.add(trimmed)) {
                throw new IllegalArgumentException("Duplicate mode '" + trimmed + "'");
            }
            normalized.add(trimmed);
        }
        return Collections.unmodifiableList(normalized);
    }

    private static String validateDefault(String defaultValue, List<String> modes) {
        if (defaultValue == null) {
            throw new IllegalArgumentException("Default mode must not be null");
        }
        String trimmed = defaultValue.trim();
        if (!modes.contains(trimmed)) {
            throw new IllegalArgumentException(
                    "Default mode '" + defaultValue + "' is not one of " + modes);
        }
        return trimmed;
    }
}

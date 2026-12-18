package com.spyglass.client.module.setting;

/**
 * A simple on/off setting.
 */
public final class BooleanSetting extends Setting<Boolean> {
    public BooleanSetting(String name, String description, boolean defaultValue) {
        super(name, description, Boolean.valueOf(defaultValue));
    }

    public BooleanSetting(String name, boolean defaultValue) {
        this(name, "", defaultValue);
    }

    public void toggle() {
        setValue(Boolean.valueOf(!getValue().booleanValue()));
    }

    @Override
    protected Boolean normalize(Boolean value) {
        if (value == null) {
            throw new IllegalArgumentException("Setting '" + getName() + "' cannot be null");
        }
        return value;
    }
}

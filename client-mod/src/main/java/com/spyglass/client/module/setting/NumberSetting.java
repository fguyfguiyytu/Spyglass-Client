package com.spyglass.client.module.setting;

/**
 * A bounded floating-point setting with a UI-facing increment.
 *
 * <p>Values must be finite and inside the inclusive {@code [min, max]} range.
 * The step describes the preferred increment for future controls; it does not
 * reject otherwise valid in-range values.</p>
 */
public final class NumberSetting extends Setting<Double> {
    private final double min;
    private final double max;
    private final double step;

    public NumberSetting(String name, String description, double defaultValue,
                         double min, double max, double step) {
        super(name, description, Double.valueOf(validateConfiguration(name, defaultValue, min, max, step)));
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public NumberSetting(String name, double defaultValue, double min, double max, double step) {
        this(name, "", defaultValue, min, max, step);
    }

    public double getMin() {
        return min;
    }

    public double getMax() {
        return max;
    }

    public double getStep() {
        return step;
    }

    @Override
    protected Double normalize(Double value) {
        if (value == null) {
            throw new IllegalArgumentException("Setting '" + getName() + "' cannot be null");
        }
        double number = value.doubleValue();
        if (!isFinite(number) || number < min || number > max) {
            throw new IllegalArgumentException(
                    "Setting '" + getName() + "' must be a finite number between "
                            + min + " and " + max + ", got " + value);
        }
        return value;
    }

    private static double validateConfiguration(String name, double defaultValue,
                                                double min, double max, double step) {
        requireFinite(min, "Minimum");
        requireFinite(max, "Maximum");
        requireFinite(step, "Step");
        if (min > max) {
            throw new IllegalArgumentException("Minimum must not exceed maximum for setting '" + name + "'");
        }
        if (step <= 0.0D) {
            throw new IllegalArgumentException("Step must be positive for setting '" + name + "'");
        }
        if (!isFinite(defaultValue) || defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException(
                    "Default value for setting '" + name + "' must be between " + min + " and " + max);
        }
        return defaultValue;
    }

    private static void requireFinite(double value, String label) {
        if (!isFinite(value)) {
            throw new IllegalArgumentException(label + " must be finite");
        }
    }

    private static boolean isFinite(double value) {
        return !Double.isNaN(value) && !Double.isInfinite(value);
    }
}

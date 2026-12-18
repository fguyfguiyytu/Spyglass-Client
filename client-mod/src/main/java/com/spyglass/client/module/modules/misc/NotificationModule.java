package com.spyglass.client.module.modules.misc;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.notification.NotificationManager;
import com.spyglass.client.notification.NotificationPosition;
import org.lwjgl.input.Keyboard;

/**
 * Settings holder for the global notification system. Enabled by the client
 * entry point so notifications work out of the box, and persisted through the
 * existing module/settings configuration pipeline.
 */
public final class NotificationModule extends Module {
    private final ModeSetting position = addSetting(new ModeSetting(
            "Position", "Screen corner where notifications stack.",
            "Top Right", "Top Right", "Top Left", "Bottom Right", "Bottom Left"));
    private final NumberSetting duration = addSetting(new NumberSetting(
            "Duration (ms)", "Time a notification stays visible before fading out.",
            3000.0D, 1000.0D, 10000.0D, 250.0D));
    private final NumberSetting animation = addSetting(new NumberSetting(
            "Animation (ms)", "Enter and exit animation duration.",
            180.0D, 0.0D, 600.0D, 20.0D));
    private final NumberSetting maximum = addSetting(new NumberSetting(
            "Maximum Notifications", "Maximum visible notifications before older ones fade.",
            4.0D, 1.0D, 8.0D, 1.0D));
    private final BooleanSetting background = addSetting(new BooleanSetting(
            "Background", "Draw the subtle dark notification card.", true));
    private final NumberSetting opacity = addSetting(new NumberSetting(
            "Opacity", "Notification card and text opacity.",
            0.95D, 0.25D, 1.0D, 0.05D));
    private final BooleanSetting sound = addSetting(new BooleanSetting(
            "Sound", "Play a quiet vanilla UI click when a notification appears.", false));

    public NotificationModule() {
        super("Notifications", "Global toast notifications for module and configuration events.",
                ModuleCategory.MISC, new Keybind(Keyboard.KEY_NONE));
    }

    @Override
    protected void onEnable() {
        apply(NotificationManager.getInstance(), true);
    }

    @Override
    protected void onDisable() {
        apply(NotificationManager.getInstance(), false);
    }

    @Override
    protected void onClientTick() {
        apply(NotificationManager.getInstance(), true);
    }

    private void apply(NotificationManager manager, boolean enabled) {
        manager.configure(enabled, NotificationPosition.fromLabel(position.getValue()),
                Math.round(duration.getValue().doubleValue()),
                animation.getValue().floatValue() / 1000.0F,
                (int) Math.round(maximum.getValue().doubleValue()),
                background.getValue().booleanValue(),
                opacity.getValue().floatValue(),
                sound.getValue().booleanValue());
    }
}

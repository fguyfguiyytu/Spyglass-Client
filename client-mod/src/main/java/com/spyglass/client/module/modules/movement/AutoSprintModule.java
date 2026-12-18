package com.spyglass.client.module.modules.movement;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.util.MovementInput;
import org.lwjgl.input.Keyboard;

/**
 * Keeps the player sprinting while they are moving forward.
 *
 * <p>Default shortcut: {@code R}. The module backs off while sneaking, using
 * an item, in a screen, or when the configured hunger threshold is not met.</p>
 */
public final class AutoSprintModule extends Module {
    private final BooleanSetting requireHunger = addSetting(new BooleanSetting(
            "Require Hunger",
            "Only sprint automatically while hunger is above the minimum.",
            true
    ));

    private final NumberSetting minimumHunger = addSetting(new NumberSetting(
            "Minimum Hunger",
            "Hunger level that must be exceeded before Auto Sprint acts.",
            6.0D,
            0.0D,
            20.0D,
            1.0D
    ));

    public AutoSprintModule() {
        super(
                "Auto Sprint",
                "Automatically sprints while moving forward when it is safe to do so.",
                ModuleCategory.MOVEMENT,
                new Keybind(Keyboard.KEY_R)
        );
    }

    public BooleanSetting getRequireHunger() {
        return requireHunger;
    }

    public NumberSetting getMinimumHunger() {
        return minimumHunger;
    }

    @Override
    protected void onClientTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null
                || minecraft.currentScreen != null || minecraft.thePlayer.isUsingItem()) {
            return;
        }

        EntityPlayerSP player = minecraft.thePlayer;
        MovementInput input = player.movementInput;
        if (input == null || input.moveForward <= 0.0F || input.sneak || player.isSneaking()) {
            return;
        }
        if (requireHunger.getValue().booleanValue()
                && player.getFoodStats().getFoodLevel() <= minimumHunger.getValue().doubleValue()) {
            return;
        }
        player.setSprinting(true);
    }
}

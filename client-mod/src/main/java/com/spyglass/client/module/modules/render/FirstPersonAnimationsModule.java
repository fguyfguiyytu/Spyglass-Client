package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Adds subtle first-person camera sway while walking, optional roll and a
 * short landing dip. It reacts only to local player movement and never changes
 * hitboxes, reach or combat behaviour.
 */
public final class FirstPersonAnimationsModule extends Module {
    private final NumberSetting sway = addSetting(new NumberSetting(
            "Sway", "Strength of walking camera sway in percent.", 35.0D, 0.0D, 100.0D, 1.0D));
    private final BooleanSetting roll = addSetting(new BooleanSetting(
            "Roll", "Add a gentle camera roll to walking sway.", true));
    private final BooleanSetting landingDip = addSetting(new BooleanSetting(
            "Landing Dip", "Add a brief camera dip when landing from a fall.", true));

    private boolean registered;
    private boolean wasOnGround;
    private boolean groundInitialised;
    private int dipTicks;

    public FirstPersonAnimationsModule() {
        super("First Person Animations", "Adds walking camera sway, roll and landing dip to the first-person view.",
                ModuleCategory.RENDER, new Keybind());
    }

    public NumberSetting getSway() {
        return sway;
    }

    public BooleanSetting getRoll() {
        return roll;
    }

    public BooleanSetting getLandingDip() {
        return landingDip;
    }

    public static float swayYaw(float limbSwing, float limbAmount, double strengthPercent) {
        return (float) (Math.sin(limbSwing) * Math.min(1.0F, Math.abs(limbAmount)) * 0.65D * (strengthPercent / 100.0D));
    }

    public static float swayRoll(float limbSwing, float limbAmount, double strengthPercent) {
        return (float) (-Math.cos(limbSwing) * Math.min(1.0F, Math.abs(limbAmount)) * 0.55D * (strengthPercent / 100.0D));
    }

    public static float dipOffset(int remainingTicks) {
        if (remainingTicks <= 0) {
            return 0.0F;
        }
        float progress = Math.min(8, remainingTicks) / 8.0F;
        return progress * progress * 1.6F;
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
        groundInitialised = false;
        wasOnGround = true;
        dipTicks = 0;
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
        dipTicks = 0;
        groundInitialised = false;
    }

    @Override
    protected void onClientTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
        if (player == null) {
            groundInitialised = false;
            return;
        }
        boolean onGround = player.onGround;
        if (!groundInitialised) {
            wasOnGround = onGround;
            groundInitialised = true;
        } else if (!wasOnGround && onGround && landingDip.getValue().booleanValue()) {
            dipTicks = 8;
        }
        wasOnGround = onGround;
        if (dipTicks > 0) {
            dipTicks--;
        }
    }

    @SubscribeEvent
    public void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
        if (player == null || event.entity != player) {
            return;
        }
        double strength = sway.getValue().doubleValue();
        float amount = player.onGround ? player.limbSwingAmount : 0.0F;
        event.yaw += swayYaw(player.limbSwing, amount, strength);
        event.pitch += swayYaw(player.limbSwing + 1.1F, amount, strength * 0.5D);
        if (roll.getValue().booleanValue()) {
            event.roll += swayRoll(player.limbSwing, amount, strength);
        }
        if (landingDip.getValue().booleanValue()) {
            event.pitch -= dipOffset(dipTicks);
        }
    }
}

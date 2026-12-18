package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Lightweight motion response without shader packs: turning introduces a
 * smoothed subtle camera roll and movement stretches the field of view. All
 * effects are visual and disabled cleanly when the module is turned off.
 */
public final class MotionBlurModule extends Module {
    private final NumberSetting strength = addSetting(new NumberSetting(
            "Strength", "Overall camera motion response in percent.", 45.0D, 0.0D, 100.0D, 1.0D));
    private final BooleanSetting roll = addSetting(new BooleanSetting(
            "Turn Roll", "Tilt the camera slightly while turning.", true));
    private final BooleanSetting fovStretch = addSetting(new BooleanSetting(
            "FOV Stretch", "Stretch field of view gently while moving quickly.", true));

    private boolean registered;
    private float previousYaw;
    private float previousPitch;
    private boolean hasPrevious;
    private float smoothedTurn;
    private float smoothedRoll;
    private float currentRoll;
    private float currentFovBoost;

    public MotionBlurModule() {
        super("Motion Blur", "Adds smooth turn roll and movement FOV stretch for a fluid first-person motion feel.",
                ModuleCategory.RENDER, new Keybind());
    }

    public NumberSetting getStrength() {
        return strength;
    }

    public BooleanSetting getRoll() {
        return roll;
    }

    public BooleanSetting getFovStretch() {
        return fovStretch;
    }

    public static float rollFromTurn(float yawDelta, double strengthPercent) {
        double clamped = Math.max(-18.0D, Math.min(18.0D, yawDelta));
        return (float) (-clamped * 0.18D * (strengthPercent / 100.0D));
    }

    public static float fovStretch(float baseFov, double horizontalSpeed, double strengthPercent) {
        if (Float.isNaN(baseFov) || baseFov <= 0.0F) {
            return baseFov;
        }
        double speed = Math.min(0.35D, Math.max(0.0D, horizontalSpeed));
        double boost = speed * 14.0D * (strengthPercent / 100.0D);
        return (float) Math.min(baseFov + 12.0D, baseFov + boost);
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
        hasPrevious = false;
        smoothedTurn = 0.0F;
        smoothedRoll = 0.0F;
        currentRoll = 0.0F;
        currentFovBoost = 0.0F;
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
        hasPrevious = false;
        smoothedTurn = 0.0F;
        smoothedRoll = 0.0F;
        currentRoll = 0.0F;
        currentFovBoost = 0.0F;
    }

    @Override
    protected void onClientTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
        if (player == null) {
            hasPrevious = false;
            return;
        }
        if (!hasPrevious) {
            previousYaw = player.rotationYaw;
            previousPitch = player.rotationPitch;
            hasPrevious = true;
            return;
        }
        float deltaYaw = wrapDegrees(player.rotationYaw - previousYaw);
        float deltaPitch = player.rotationPitch - previousPitch;
        previousYaw = player.rotationYaw;
        previousPitch = player.rotationPitch;
        float turn = (float) Math.sqrt(deltaYaw * deltaYaw + deltaPitch * deltaPitch);
        smoothedTurn += (turn - smoothedTurn) * 0.22F;
        float targetRoll = roll.getValue().booleanValue()
                ? rollFromTurn(deltaYaw, strength.getValue().doubleValue()) : 0.0F;
        smoothedRoll += (targetRoll - smoothedRoll) * 0.18F;
        currentRoll = smoothedRoll;
        double horizontalSpeed = Math.sqrt(player.motionX * player.motionX + player.motionZ * player.motionZ);
        float targetBoost = fovStretch.getValue().booleanValue()
                ? fovStretch(120.0F, horizontalSpeed * 0.5D, strength.getValue().doubleValue()) - 120.0F : 0.0F;
        currentFovBoost += (targetBoost - currentFovBoost) * 0.12F;
    }

    @SubscribeEvent
    public void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || event.entity != minecraft.thePlayer) {
            return;
        }
        event.roll += currentRoll;
    }

    @SubscribeEvent
    public void onFovUpdate(FOVUpdateEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || event.entity != minecraft.thePlayer) {
            return;
        }
        if (fovStretch.getValue().booleanValue()) {
            event.newfov += currentFovBoost;
        }
    }

    static float wrapDegrees(float angle) {
        float wrapped = angle % 360.0F;
        if (wrapped >= 180.0F) {
            wrapped -= 360.0F;
        }
        if (wrapped < -180.0F) {
            wrapped += 360.0F;
        }
        return wrapped;
    }
}

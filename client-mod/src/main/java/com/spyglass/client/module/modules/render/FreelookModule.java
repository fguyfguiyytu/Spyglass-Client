package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;

/**
 * Detaches the camera from the player's body while active. Mouse look is
 * captured into a separate free yaw/pitch and the player's body orientation
 * is held fixed, so attacks and movement continue in the original direction.
 * Toggle the module again (default shortcut V) to return to the body view.
 */
public final class FreelookModule extends Module {
    private final NumberSetting sensitivity = addSetting(new NumberSetting(
            "Sensitivity", "Multiplier for mouse movement while in free look.", 1.0D, 0.25D, 2.0D, 0.05D));

    private boolean registered;
    private boolean captured;
    private float savedYaw;
    private float savedPitch;
    private float freeYaw;
    private float freePitch;

    public FreelookModule() {
        super("Freelook", "Detaches the camera while keeping your body facing and moving in the original direction.",
                ModuleCategory.RENDER, new Keybind(Keyboard.KEY_V));
    }

    public NumberSetting getSensitivity() {
        return sensitivity;
    }

    public static float wrapAngleDelta(float from, float to) {
        float delta = (to - from) % 360.0F;
        if (delta >= 180.0F) {
            delta -= 360.0F;
        }
        if (delta < -180.0F) {
            delta += 360.0F;
        }
        return delta;
    }

    public static float clampPitch(float pitch) {
        return Math.max(-90.0F, Math.min(90.0F, pitch));
    }

    public float getFreeYaw() {
        return freeYaw;
    }

    public float getFreePitch() {
        return freePitch;
    }

    public boolean isCaptured() {
        return captured;
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
        captured = false;
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (captured && minecraft != null && minecraft.thePlayer != null) {
            restoreBody(minecraft.thePlayer);
        }
        captured = false;
    }

    @Override
    protected void onClientTick() {
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayerSP player = minecraft == null ? null : minecraft.thePlayer;
        if (player == null) {
            captured = false;
            return;
        }
        if (!captured) {
            savedYaw = player.rotationYaw;
            savedPitch = player.rotationPitch;
            freeYaw = savedYaw;
            freePitch = savedPitch;
            restoreBody(player);
            captured = true;
            return;
        }
        double factor = sensitivity.getValue().doubleValue();
        float deltaYaw = wrapAngleDelta(savedYaw, player.rotationYaw);
        float deltaPitch = player.rotationPitch - savedPitch;
        freeYaw += (float) (deltaYaw * factor);
        freePitch = clampPitch(freePitch + (float) (deltaPitch * factor));
        restoreBody(player);
    }

    private void restoreBody(EntityPlayerSP player) {
        player.rotationYaw = savedYaw;
        player.prevRotationYaw = savedYaw;
        player.rotationPitch = savedPitch;
        player.prevRotationPitch = savedPitch;
        player.rotationYawHead = savedYaw;
        player.prevRotationYawHead = savedYaw;
        player.renderYawOffset = savedYaw;
        player.prevRenderYawOffset = savedYaw;
    }

    @SubscribeEvent
    public void onCameraSetup(EntityViewRenderEvent.CameraSetup event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || event.entity != minecraft.thePlayer || !captured) {
            return;
        }
        event.yaw = freeYaw;
        event.pitch = freePitch;
    }
}

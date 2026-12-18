package com.spyglass.client.module.modules.render;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Draws a short, animated geometric hit marker when the local player attacks
 * an entity. The marker is rendered in scaled GUI space and never alters
 * damage, reach or attack behaviour.
 */
public final class HitIndicatorModule extends Module {
    private final NumberSetting duration = addSetting(new NumberSetting(
            "Duration", "Lifetime of the hit marker in milliseconds.", 260.0D, 60.0D, 1000.0D, 10.0D));
    private final NumberSetting size = addSetting(new NumberSetting(
            "Size", "Base arm length of the hit marker in GUI pixels.", 8.0D, 4.0D, 20.0D, 0.5D));
    private final ColorSetting color = addSetting(new ColorSetting(
            "Color", "Accent color of the hit marker.", HudStyle.ACCENT));

    private boolean registered;
    private volatile long hitNanos;

    public HitIndicatorModule() {
        super("Hit Indicator", "Shows an animated visual marker when your attack connects.",
                ModuleCategory.RENDER, new Keybind());
    }

    public NumberSetting getDuration() {
        return duration;
    }

    public NumberSetting getSize() {
        return size;
    }

    public ColorSetting getColor() {
        return color;
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
        hitNanos = 0L;
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
        hitNanos = 0L;
    }

    public void triggerHit(long nowNanos) {
        this.hitNanos = nowNanos;
    }

    /**
     * Returns normalized remaining visibility in [0, 1], or 0 when inactive.
     */
    public float visibility(long nowNanos) {
        if (hitNanos == 0L) {
            return 0.0F;
        }
        long elapsed = nowNanos - hitNanos;
        long total = (long) (duration.getValue().doubleValue() * 1_000_000.0D);
        if (elapsed < 0L || elapsed >= total || total <= 0L) {
            return 0.0F;
        }
        return 1.0F - (elapsed / (float) total);
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null
                || !minecraft.theWorld.isRemote || event.entityPlayer != minecraft.thePlayer
                || event.target == null || event.target == minecraft.thePlayer) {
            return;
        }
        triggerHit(System.nanoTime());
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) {
            return;
        }
        long now = System.nanoTime();
        float visibility = visibility(now);
        if (visibility <= 0.0F) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null
                || (minecraft.gameSettings != null && minecraft.gameSettings.hideGUI)) {
            return;
        }
        ScaledResolution resolution = event.resolution;
        if (resolution == null) {
            return;
        }
        float progress = 1.0F - visibility;
        float arm = (float) (size.getValue().doubleValue() * (0.72D + 0.55D * progress));
        float thickness = Math.max(1.2F, arm * 0.22F);
        float length = arm * 1.35F;
        RenderColor tint = color.getValue().multiplyAlpha(visibility);
        RenderColor shadow = RenderColor.rgba(0, 0, 0, 150).multiplyAlpha(visibility * 0.7F);
        float cx = resolution.getScaledWidth() * 0.5F;
        float cy = resolution.getScaledHeight() * 0.5F;
        try (com.spyglass.client.render.RenderUtils.RenderBatch ignored = com.spyglass.client.render.RenderUtils.beginBatch()) {
            RenderManager renderer = RenderManager.getInstance();
            net.minecraft.client.renderer.GlStateManager.pushMatrix();
            net.minecraft.client.renderer.GlStateManager.translate(cx, cy, 0.0F);
            net.minecraft.client.renderer.GlStateManager.rotate(45.0F, 0.0F, 0.0F, 1.0F);
            for (int pass = 0; pass < 2; pass++) {
                float stroke = pass == 0 ? thickness + 1.2F : thickness;
                float len = pass == 0 ? length + 1.0F : length;
                RenderColor passColor = pass == 0 ? shadow : tint;
                renderer.drawRoundedRect(-len * 0.5F, -stroke * 0.5F, len, stroke, stroke * 0.5F, passColor, 6);
                renderer.drawRoundedRect(-stroke * 0.5F, -len * 0.5F, stroke, len, stroke * 0.5F, passColor, 6);
            }
            net.minecraft.client.renderer.GlStateManager.popMatrix();
        }
    }
}

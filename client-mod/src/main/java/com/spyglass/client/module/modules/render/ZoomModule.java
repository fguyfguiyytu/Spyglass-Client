package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.FOVUpdateEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.input.Keyboard;

/**
 * Toggles a narrower field of view for optical-style zoom without changing
 * movement, reach or mouse look sensitivity handling in the game.
 */
public final class ZoomModule extends Module {
    private final NumberSetting factor = addSetting(new NumberSetting(
            "Factor", "Field of view divisor while zoom is active.", 3.0D, 1.5D, 8.0D, 0.5D));
    private final BooleanSetting showIndicator = addSetting(new BooleanSetting(
            "Show Indicator", "Show a small zoom factor indicator at the top of the screen.", true));

    private boolean registered;

    public ZoomModule() {
        super("Zoom", "Narrows the field of view while enabled for a clean optical zoom.",
                ModuleCategory.RENDER, new Keybind(Keyboard.KEY_Z));
    }

    public NumberSetting getFactor() {
        return factor;
    }

    public BooleanSetting getShowIndicator() {
        return showIndicator;
    }

    public static float zoomedFov(float baseFov, double zoomFactor) {
        if (!(zoomFactor > 1.0D) || Float.isNaN(baseFov) || Float.isInfinite(baseFov)) {
            return baseFov;
        }
        return (float) Math.max(5.0D, baseFov / zoomFactor);
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
    }

    @SubscribeEvent
    public void onFovUpdate(FOVUpdateEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || event.entity != minecraft.thePlayer) {
            return;
        }
        event.newfov = zoomedFov(event.fov, factor.getValue().doubleValue());
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL || !showIndicator.getValue().booleanValue()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.gameSettings == null
                || minecraft.gameSettings.hideGUI) {
            return;
        }
        ScaledResolution resolution = event.resolution;
        if (resolution == null) {
            return;
        }
        String label = String.format(java.util.Locale.ROOT, "ZOOM %.1fx", factor.getValue().doubleValue());
        int textWidth = RenderManager.getInstance().getTextWidth(label);
        float width = textWidth + 18.0F;
        float x = (resolution.getScaledWidth() - width) * 0.5F;
        float y = 8.0F;
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            RenderManager renderer = RenderManager.getInstance();
            renderer.drawRoundedRect(x, y, width, 16.0F, 6.0F, RenderColor.rgba(8, 11, 20, 150), 6);
            renderer.drawRoundedOutline(x, y, width, 16.0F, 6.0F, 0.6F, RenderColor.rgba(39, 217, 242, 90), 6);
            renderer.drawCenteredText(label, resolution.getScaledWidth() * 0.5F, y + 4.0F, RenderColor.rgb(208, 242, 250));
        }
    }
}

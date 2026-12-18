package com.spyglass.client.module.modules.render;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Compact compass strip showing the facing cardinal, heading in degrees and
 * optional pitch. Reads only the local player's rotation.
 */
public final class DirectionHudModule extends Module {
    private static final String[] CARDINALS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private final ModeSetting position = addSetting(new ModeSetting(
            "Position", "Screen anchor for the direction HUD.", "Top Center", "Top Center", "Above Hotbar"));
    private final BooleanSetting showDegrees = addSetting(new BooleanSetting(
            "Show Degrees", "Display the numeric heading next to the cardinal direction.", true));
    private final BooleanSetting showPitch = addSetting(new BooleanSetting(
            "Show Pitch", "Display the player's vertical look angle.", false));
    private final ColorSetting color = addSetting(new ColorSetting(
            "Accent", "Accent color for the active cardinal direction.", HudStyle.ACCENT));

    private boolean registered;

    public DirectionHudModule() {
        super("Direction HUD", "Displays a compact compass with cardinal direction, heading and optional pitch.",
                ModuleCategory.RENDER, new Keybind());
    }

    public ModeSetting getPosition() {
        return position;
    }

    public BooleanSetting getShowDegrees() {
        return showDegrees;
    }

    public BooleanSetting getShowPitch() {
        return showPitch;
    }

    public ColorSetting getColor() {
        return color;
    }

    public static float headingFromYaw(float yaw) {
        double heading = (yaw + 180.0D) % 360.0D;
        if (heading < 0.0D) {
            heading += 360.0D;
        }
        return (float) heading;
    }

    public static String cardinal(float heading) {
        float normalized = heading % 360.0F;
        if (normalized < 0.0F) {
            normalized += 360.0F;
        }
        int index = Math.round(normalized / 45.0F) % CARDINALS.length;
        return CARDINALS[index];
    }

    public static String formatHeading(float yaw, boolean degrees) {
        float heading = headingFromYaw(yaw);
        String cardinal = cardinal(heading);
        return degrees ? cardinal + "  " + Math.round(heading) + "\u00B0" : cardinal;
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
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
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
        boolean pitchEnabled = showPitch.getValue().booleanValue();
        String heading = formatHeading(minecraft.thePlayer.rotationYaw, showDegrees.getValue().booleanValue());
        String pitch = String.format(java.util.Locale.ROOT, "PITCH %+d\u00B0", Math.round(minecraft.thePlayer.rotationPitch));
        float width = 156.0F;
        float height = pitchEnabled ? 29.0F : 20.0F;
        float x = (resolution.getScaledWidth() - width) * 0.5F;
        float y = "Above Hotbar".equals(position.getValue())
                ? resolution.getScaledHeight() - 60.0F : 6.0F;
        RenderColor accent = color.getValue();
        RenderManager renderer = RenderManager.getInstance();
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            renderer.drawRoundedRect(x, y, width, height, 7.0F, RenderColor.rgba(8, 11, 20, 150), 6);
            renderer.drawRoundedOutline(x, y, width, height, 7.0F, 0.6F, accent.withAlpha(0.35F), 6);
            float headingWidth = renderer.getTextWidth(heading);
            renderer.drawText(heading, x + (width - headingWidth) * 0.5F, y + 5.0F, RenderColor.rgb(222, 238, 252));
            renderer.drawRoundedRect(x + (width - 24.0F) * 0.5F, y + (pitchEnabled ? 18.0F : 16.5F), 24.0F, 1.2F, 0.6F, accent, 4);
            if (pitchEnabled) {
                float pitchWidth = renderer.getTextWidth(pitch);
                renderer.drawText(pitch, x + (width - pitchWidth) * 0.5F, y + 19.0F, RenderColor.rgb(145, 164, 190));
            }
        }
    }
}

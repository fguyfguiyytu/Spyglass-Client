package com.spyglass.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.InputEvent;
import org.lwjgl.input.Mouse;

import java.util.Objects;

/**
 * Forge 1.8.9 adapter for HUD rendering and mouse click edges.
 *
 * <p>Only the final {@code Post(ALL)} overlay pass is used. The
 * {@link ScaledResolution} carried by Forge is forwarded as the sole layout
 * viewport, keeping HUD coordinates in Minecraft's scaled GUI space at every
 * GUI scale and window resolution.</p>
 */
public final class HudRenderHandler {
    private final HUDManager hudManager;

    public HudRenderHandler(HUDManager hudManager) {
        this.hudManager = Objects.requireNonNull(hudManager, "HUD manager must not be null");
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        if (hudManager.isEditModeActive()) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.fontRendererObj == null || minecraft.gameSettings == null
                || minecraft.gameSettings.hideGUI || minecraft.thePlayer == null || minecraft.theWorld == null) {
            return;
        }
        ScaledResolution resolution = event.resolution;
        if (resolution == null) {
            return;
        }
        hudManager.render(
                resolution.getScaledWidth(),
                resolution.getScaledHeight(),
                resolution.getScaleFactor(),
                minecraft.fontRendererObj
        );
    }

    @SubscribeEvent
    public void onMouseInput(InputEvent.MouseInputEvent event) {
        if (!Mouse.getEventButtonState()) {
            return;
        }
        int button = Mouse.getEventButton();
        if (button != ClickTracker.LEFT_BUTTON && button != ClickTracker.RIGHT_BUTTON) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.currentScreen != null) {
            return;
        }
        hudManager.recordMouseClick(button);
    }
}

package com.spyglass.client.notification;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Modern Minimalist notification renderer. Stacks cards in the configured
 * corner, animates enter/exit with the manager's delta-time progress, and
 * performs all drawing inside one RenderUtils batch so GL state is restored.
 */
public final class NotificationOverlay {
    private static final float CARD_HEIGHT = 34.0F;
    private static final float CARD_GAP = 4.0F;
    private static final float MARGIN = 8.0F;
    private static final float TITLE_SIZE = 8.8F;
    private static final float MESSAGE_SIZE = 7.6F;

    private final List<Notification> scratch = new ArrayList<Notification>();
    private long lastFrameNanos;

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null) {
            lastFrameNanos = 0L;
            return;
        }
        if (minecraft.gameSettings != null && minecraft.gameSettings.hideGUI && minecraft.currentScreen == null) {
            return;
        }
        NotificationManager manager = NotificationManager.getInstance();
        float delta = nextDelta();
        manager.tick(delta);
        if (!manager.isEnabled()) {
            return;
        }
        if (manager.consumeSoundRequest() && minecraft.getSoundHandler() != null) {
            minecraft.getSoundHandler().playSound(
                    PositionedSoundRecord.create(new ResourceLocation("gui.button.press"), 0.35F));
        }
        manager.copyActive(scratch);
        if (scratch.isEmpty()) {
            return;
        }
        ScaledResolution resolution = event.resolution;
        int screenWidth = resolution.getScaledWidth();
        int screenHeight = resolution.getScaledHeight();
        float cardWidth = Math.min(192.0F, Math.max(132.0F, screenWidth - MARGIN * 2.0F));
        NotificationPosition position = manager.getPosition();
        int stack = 0;
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            for (int index = scratch.size() - 1; index >= 0; index--) {
                Notification notification = scratch.get(index);
                float animation = notification.getAnimation();
                if (animation <= 0.001F) {
                    continue;
                }
                float alpha = manager.getOpacity() * animation;
                float slide = (1.0F - animation) * 11.0F;
                float x = position.isRight() ? screenWidth - MARGIN - cardWidth + slide
                        : MARGIN - slide;
                float y = position.isBottom()
                        ? screenHeight - MARGIN - CARD_HEIGHT - stack * (CARD_HEIGHT + CARD_GAP)
                        : MARGIN + stack * (CARD_HEIGHT + CARD_GAP);
                drawCard(manager, notification, x, y, cardWidth, alpha);
                stack++;
            }
        }
    }

    private void drawCard(NotificationManager manager, Notification notification, float x, float y,
                          float width, float alpha) {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = typeColor(notification.getType());
        com.spyglass.client.theme.ThemeManager themes = com.spyglass.client.theme.ThemeManager.getInstance();
        float themeOpacity = themes.getSettings().isStyleNotifications()
                ? themes.getSettings().getOpacity() : 1.0F;
        float cardAlpha = alpha * themeOpacity;
        if (manager.isBackground()) {
            // Hybrid Linear: dark flat surface, 1px divider frame, no large coloured card.
            renderer.drawRect(x, y, width, CARD_HEIGHT,
                    com.spyglass.client.render.HybridPalette.alpha(themes.notificationSurface(), 205).multiplyAlpha(cardAlpha));
            renderer.drawOutline(x, y, width, CARD_HEIGHT,
                    themes.notificationBorder().multiplyAlpha(cardAlpha), 1.0F);
        }
        // Left recognition line plus bottom divider carry structure and state.
        renderer.drawLine(x, y + 5.0F, x, y + CARD_HEIGHT - 5.0F, accent.multiplyAlpha(cardAlpha), 2.0F);
        renderer.drawLine(x + 7.0F, y + CARD_HEIGHT - 1.0F, x + width - 7.0F, y + CARD_HEIGHT - 1.0F,
                com.spyglass.client.render.HybridPalette.rgba(
                        com.spyglass.client.render.HybridPalette.DIVIDER, 170).multiplyAlpha(cardAlpha), 1.0F);
        RenderColor title = themes.notificationTextPrimary().multiplyAlpha(alpha);
        RenderColor message = themes.notificationTextSecondary().multiplyAlpha(alpha);
        float textX = x + 10.0F;
        float maxTextWidth = width - 18.0F;
        String titleText = truncate(UiFont.BODY_STRONG, notification.getTitle(), maxTextWidth, TITLE_SIZE);
        String messageText = truncate(UiFont.BODY, notification.getMessage(), maxTextWidth, MESSAGE_SIZE);
        if (messageText.isEmpty()) {
            float th = UiFont.BODY_STRONG.getLineHeight(TITLE_SIZE);
            drawOrShadow(UiFont.BODY_STRONG, titleText, textX, y + (CARD_HEIGHT - th) * 0.5F,
                    TITLE_SIZE, title, manager.isBackground());
        } else {
            drawOrShadow(UiFont.BODY_STRONG, titleText, textX, y + 5.5F, TITLE_SIZE, title,
                    manager.isBackground());
            drawOrShadow(UiFont.BODY, messageText, textX, y + 18.5F, MESSAGE_SIZE, message,
                    manager.isBackground());
        }
    }

    private static void drawOrShadow(UiFont font, String text, float x, float y, float size,
                                     RenderColor color, boolean background) {
        if (background) {
            font.draw(text, x, y, size, color);
        } else {
            font.drawWithSubtleShadow(text, x, y, size, color);
        }
    }

    private static RenderColor typeColor(NotificationType type) {
        return com.spyglass.client.theme.ThemeManager.getInstance().notificationAccent(type);
    }

    private static String truncate(UiFont font, String text, float maxWidth, float size) {
        if (text == null || text.isEmpty() || font.width(text, size) <= maxWidth) {
            return text == null ? "" : text;
        }
        String result = text;
        while (result.length() > 1 && font.width(result + "..", size) > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "..";
    }

    private float nextDelta() {
        long now = System.nanoTime();
        float delta;
        if (lastFrameNanos == 0L) {
            delta = 1.0F / 60.0F;
        } else {
            delta = (now - lastFrameNanos) / 1_000_000_000.0F;
            delta = Math.max(0.0001F, Math.min(0.1F, delta));
        }
        lastFrameNanos = now;
        return delta;
    }
}

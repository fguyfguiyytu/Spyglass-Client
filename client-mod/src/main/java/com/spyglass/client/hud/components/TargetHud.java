package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.hud.TargetSnapshot;
import com.spyglass.client.hud.TargetTracker;
import com.spyglass.client.render.AnimationManager;
import com.spyglass.client.render.Easing;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import com.spyglass.client.render.animation.PropertyAnimation;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.item.ItemStack;

import java.util.Locale;

/**
 * Modern Minimalist player target card fed by {@link TargetTracker}'s cached
 * client-side snapshot. Never queries entities while rendering.
 */
public final class TargetHud extends HUDComponent {
    public static final String ID = "target";
    public static final float CARD_WIDTH = 152.0F;
    private static final float PADDING = 7.0F;
    private static final float HEAD_SIZE = 28.0F;
    private static final float CONTENT_X = PADDING + HEAD_SIZE + 7.0F;
    private static final float RIGHT = CARD_WIDTH - PADDING;
    private static final float BASE_HEIGHT = 40.0F;
    private static final float ARMOR_ROW_HEIGHT = 12.0F;
    private static final float BAR_HEIGHT = 3.0F;
    private static final float NAME_SIZE = 9.4F;
    private static final float SMALL_SIZE = 7.4F;
    private static final float TINY_SIZE = 6.8F;
    private static final String[] ARMOR_PLACEHOLDERS = {"H", "C", "L", "B"};

    private final AnimationManager animations = AnimationManager.getInstance();
    private volatile boolean showName = true;
    private volatile boolean showHealth = true;
    private volatile boolean showDistance = true;
    private volatile boolean showArmor = true;
    private volatile boolean showPlayerHead = true;
    private volatile boolean healthAnimation = true;

    private static final TargetSnapshot PREVIEW = new TargetSnapshot(
            -1, "Target Preview", 16.0F, 20.0F, 0.0F, 3.2D, false, null, null);

    public TargetHud() {
        super(ID, "Target HUD", "Minimalist target card: name, health, distance, armor and head.",
                0.5F, 0.085F);
    }

    public boolean isShowName() { return showName; }
    public void setShowName(boolean showName) { this.showName = showName; }

    public boolean isShowHealth() { return showHealth; }
    public void setShowHealth(boolean showHealth) { this.showHealth = showHealth; }

    public boolean isShowDistance() { return showDistance; }
    public void setShowDistance(boolean showDistance) { this.showDistance = showDistance; }

    public boolean isShowArmor() { return showArmor; }
    public void setShowArmor(boolean showArmor) { this.showArmor = showArmor; }

    public boolean isShowPlayerHead() { return showPlayerHead; }
    public void setShowPlayerHead(boolean showPlayerHead) { this.showPlayerHead = showPlayerHead; }

    public boolean isHealthAnimation() { return healthAnimation; }
    public void setHealthAnimation(boolean healthAnimation) { this.healthAnimation = healthAnimation; }

    @Override
    public void resetLayout() {
        super.resetLayout();
        showName = true;
        showHealth = true;
        showDistance = true;
        showArmor = true;
        showPlayerHead = true;
        healthAnimation = true;
    }

    private TargetSnapshot resolve(HUDContext context) {
        TargetSnapshot live = TargetTracker.getInstance().getSnapshot();
        if (live != null && live.getHealth() > 0.0F) {
            return live;
        }
        return context.isEditMode() ? PREVIEW : null;
    }

    @Override
    public int getWidth(HUDContext context) {
        return resolve(context) == null ? 0 : (int) Math.ceil(CARD_WIDTH);
    }

    @Override
    public int getHeight(HUDContext context) {
        TargetSnapshot target = resolve(context);
        if (target == null) {
            return 0;
        }
        return (int) Math.ceil(BASE_HEIGHT + (showArmor ? ARMOR_ROW_HEIGHT : 0.0F));
    }

    @Override
    protected void render(HUDContext context) {
        TargetSnapshot target = resolve(context);
        if (target == null) {
            return;
        }
        float height = BASE_HEIGHT + (showArmor ? ARMOR_ROW_HEIGHT : 0.0F);
        boolean preview = context.isEditMode() && target == PREVIEW;
        float hurt = animations.transitionFloat("hud:target:hurt", target.isHurt() ? 1.0F : 0.0F,
                0.12F, Easing.EASE_OUT_QUAD, target.isHurt() ? 1.0F : 0.0F).getValue();
        drawSurface(CARD_WIDTH, height, 4.0F);
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = getAccentColor();
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fade(HudStyle.TEXT_SECONDARY);
        RenderColor muted = fade(HudStyle.TEXT_MUTED);

        if (hurt > 0.02F) {
            RenderColor danger = fade(HudStyle.STATUS_DANGER);
            renderer.drawRoundedOutline(0.0F, 0.0F, CARD_WIDTH, height, 4.0F, 0.9F,
                    danger.multiplyAlpha(0.55F * hurt), 6);
        }

        float contentLeft = showPlayerHead ? CONTENT_X : PADDING;
        if (showPlayerHead) {
            renderPlayerHead(target, preview);
        }

        if (showName) {
            float distanceWidth = 0.0F;
            if (showDistance) {
                String distance = preview ? "3.2m" : String.format(Locale.ROOT, "%.1fm", target.getDistance());
                distanceWidth = UiFont.BODY.width(distance, TINY_SIZE);
                UiFont.BODY.draw(distance, RIGHT - distanceWidth, PADDING + 0.9F, TINY_SIZE, muted);
            }
            String name = truncate(target.getName(), RIGHT - contentLeft - distanceWidth - 4.0F, NAME_SIZE, true);
            RenderColor nameColor = RenderColor.lerp(primary, fade(HudStyle.STATUS_DANGER), hurt * 0.65F);
            drawText(UiFont.BODY_STRONG, name, contentLeft, PADDING, NAME_SIZE, nameColor);
        }

        float barX = contentLeft;
        float barWidth = Math.max(20.0F, RIGHT - barX);
        float barY = PADDING + 15.5F;
        float targetFraction = target.getHealthFraction();
        PropertyAnimation health = animations.transitionFloat("hud:target:health", targetFraction,
                healthAnimation ? 0.22F : 0.0F, Easing.EASE_OUT_CUBIC, targetFraction);
        float fraction = healthAnimation ? health.getValue() : targetFraction;
        fraction = Math.max(0.0F, Math.min(1.0F, fraction));
        if (showHealth) {
            renderer.drawRoundedRect(barX, barY, barWidth, BAR_HEIGHT, BAR_HEIGHT * 0.5F, fade(HudStyle.TRACK), 6);
            RenderColor fillColor = fraction <= 0.25F ? fade(HudStyle.STATUS_DANGER)
                    : fraction <= 0.5F ? fade(HudStyle.STATUS_WARN) : accent;
            float fillWidth = barWidth * fraction;
            if (fillWidth > 0.05F) {
                renderer.drawRoundedRect(barX, barY, Math.max(BAR_HEIGHT, fillWidth), BAR_HEIGHT,
                        BAR_HEIGHT * 0.5F, fillColor, 6);
            }
            String hp = preview ? "16.0 / 20" : formatHealth(target);
            UiFont.BODY.draw(hp, barX, barY + 6.0F, SMALL_SIZE, secondary);
            if (target.getAbsorption() > 0.0F) {
                String extra = String.format(Locale.ROOT, "+%.0f", target.getAbsorption());
                UiFont.BODY.draw(extra, RIGHT - UiFont.BODY.width(extra, TINY_SIZE), barY + 6.2F, TINY_SIZE, muted);
            }
        }

        if (showArmor) {
            float armorY = PADDING + 30.5F;
            boolean any = false;
            for (int index = 0; index < 4; index++) {
                ItemStack stack = preview ? null : target.getArmorSlot(index);
                float x = contentLeft + index * 11.0F;
                if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                    RenderUtils.drawItemIcon(stack, x, armorY, 9.0F);
                    any = true;
                } else if (preview) {
                    renderer.drawRoundedRect(x, armorY, 9.0F, 9.0F, 2.0F,
                            fade(RenderColor.rgba(255, 255, 255, 14)), 5);
                    UiFont.BODY_STRONG.draw(ARMOR_PLACEHOLDERS[index], x + 2.3F, armorY + 1.1F, 6.0F, muted);
                }
            }
            if (!any && !preview) {
                UiFont.BODY.draw("No armor", contentLeft, armorY + 1.0F, TINY_SIZE, muted);
            }
        }
    }

    private void renderPlayerHead(TargetSnapshot target, boolean preview) {
        RenderManager renderer = RenderManager.getInstance();
        float x = PADDING;
        float y = PADDING;
        renderer.drawRoundedRect(x, y, HEAD_SIZE, HEAD_SIZE, 4.0F,
                fade(RenderColor.rgba(255, 255, 255, 16)), 6);
        boolean drewSkin = false;
        if (!preview && target.getSkin() != null) {
            try {
                RenderUtils.drawPlayerHead(target.getSkin(), x + 1.0F, y + 1.0F, HEAD_SIZE - 2.0F);
                drewSkin = true;
            } catch (RuntimeException ignored) {
                drewSkin = false;
            }
        }
        if (!drewSkin) {
            String initial = target.getName().isEmpty() ? "?" : target.getName().substring(0, 1).toUpperCase(Locale.ROOT);
            RenderColor accent = getAccentColor();
            renderer.drawRoundedRect(x + 3.0F, y + 3.0F, HEAD_SIZE - 6.0F, HEAD_SIZE - 6.0F, 5.0F,
                    accent.multiplyAlpha(0.20F), 6);
            float w = UiFont.BODY_STRONG.width(initial, 11.0F);
            float h = UiFont.BODY_STRONG.getLineHeight(11.0F);
            UiFont.BODY_STRONG.draw(initial, x + (HEAD_SIZE - w) * 0.5F, y + (HEAD_SIZE - h) * 0.5F,
                    11.0F, fade(HudStyle.TEXT_PRIMARY));
        }
        renderer.drawRoundedOutline(x, y, HEAD_SIZE, HEAD_SIZE, 4.0F, 0.75F, fade(HudStyle.BORDER_SUBTLE), 6);
    }

    private static String formatHealth(TargetSnapshot target) {
        float rounded = Math.round(target.getHealth() * 10.0F) / 10.0F;
        float max = Math.round(target.getMaxHealth() * 10.0F) / 10.0F;
        if (rounded == Math.round(rounded)) {
            return String.format(Locale.ROOT, "%.0f / %.0f", rounded, max);
        }
        return String.format(Locale.ROOT, "%.1f / %.0f", rounded, max);
    }

    private static String truncate(String text, float maxWidth, float size, boolean strong) {
        UiFont font = strong ? UiFont.BODY_STRONG : UiFont.BODY;
        if (font.width(text, size) <= maxWidth) {
            return text;
        }
        String result = text;
        while (result.length() > 1 && font.width(result + "..", size) > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "..";
    }
}

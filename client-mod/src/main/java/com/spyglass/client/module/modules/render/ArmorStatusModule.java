package com.spyglass.client.module.modules.render;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Enhanced equipped-armor status list with live durability percentages and
 * low-durability warning colors. Complements the draggable Armor HUD with a
 * fixed side panel for quick PvP readability.
 */
public final class ArmorStatusModule extends Module {
    private final ModeSetting position = addSetting(new ModeSetting(
            "Position", "Screen side used by the armor status panel.", "Left", "Left", "Right"));
    private final BooleanSetting showPercentage = addSetting(new BooleanSetting(
            "Show Percentage", "Show remaining durability percentage for each piece.", true));
    private final NumberSetting warnThreshold = addSetting(new NumberSetting(
            "Warn Threshold", "Durability percentage at or below which a piece is highlighted.", 25.0D, 5.0D, 60.0D, 1.0D));
    private final ColorSetting color = addSetting(new ColorSetting(
            "Accent", "Accent color for healthy armor pieces.", HudStyle.ACCENT));

    private boolean registered;

    public ArmorStatusModule() {
        super("Armor Status", "Shows equipped armor with durability percentages and low-durability alerts.",
                ModuleCategory.RENDER, new Keybind());
    }

    public ModeSetting getPosition() {
        return position;
    }

    public BooleanSetting getShowPercentage() {
        return showPercentage;
    }

    public NumberSetting getWarnThreshold() {
        return warnThreshold;
    }

    public ColorSetting getColor() {
        return color;
    }

    public static int durabilityPercent(int maxDamage, int itemDamage) {
        if (maxDamage <= 0) {
            return 100;
        }
        long remaining = (long) maxDamage - (long) itemDamage;
        if (remaining <= 0L) {
            return 0;
        }
        if (remaining >= maxDamage) {
            return 100;
        }
        return Math.max(1, (int) Math.round(remaining * 100.0D / maxDamage));
    }

    /**
     * Returns "broken", "warn" or "normal" for a durability percentage and
     * warning threshold.
     */
    public static String statusFor(int percent, double threshold) {
        if (percent <= 0) {
            return "broken";
        }
        if (percent <= threshold) {
            return "warn";
        }
        return "normal";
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
        List<ItemStack> pieces = collectArmor(minecraft.thePlayer);
        if (pieces.isEmpty()) {
            return;
        }
        ScaledResolution resolution = event.resolution;
        if (resolution == null) {
            return;
        }
        float width = 112.0F;
        float height = 10.0F + pieces.size() * 20.0F;
        float x = "Right".equals(position.getValue()) ? resolution.getScaledWidth() - width - 6.0F : 6.0F;
        float y = (resolution.getScaledHeight() - height) * 0.5F;
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = color.getValue();
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            renderer.drawRoundedRect(x, y, width, height, 7.0F, RenderColor.rgba(8, 11, 20, 150), 6);
            renderer.drawRoundedOutline(x, y, width, height, 7.0F, 0.6F, accent.withAlpha(0.32F), 6);
            for (int index = 0; index < pieces.size(); index++) {
                ItemStack stack = pieces.get(index);
                float rowY = y + 5.0F + index * 20.0F;
                RenderUtils.drawItemIcon(stack, x + 6.0F, rowY + 1.0F, 16.0F);
                String name = shortName(stack);
                renderer.drawText(name, x + 27.0F, rowY + 1.0F, RenderColor.rgb(190, 205, 225));
                if (showPercentage.getValue().booleanValue()) {
                    int percent = stack.isItemStackDamageable()
                            ? durabilityPercent(stack.getMaxDamage(), stack.getItemDamage()) : 100;
                    String status = statusFor(percent, warnThreshold.getValue().doubleValue());
                    RenderColor statusColor = "broken".equals(status) ? HudStyle.STATUS_DANGER
                            : "warn".equals(status) ? HudStyle.STATUS_WARN : accent;
                    String percentText = percent + "%";
                    renderer.drawText(percentText, x + width - 8.0F - renderer.getTextWidth(percentText),
                            rowY + 9.0F, statusColor);
                }
            }
        }
    }

    private static List<ItemStack> collectArmor(EntityPlayerSP player) {
        List<ItemStack> pieces = new ArrayList<ItemStack>();
        if (player.inventory == null || player.inventory.armorInventory == null) {
            return pieces;
        }
        ItemStack[] armor = player.inventory.armorInventory;
        for (int slot = armor.length - 1; slot >= 0; slot--) {
            ItemStack stack = armor[slot];
            if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                pieces.add(stack);
            }
        }
        return pieces;
    }

    private static String shortName(ItemStack stack) {
        String name = stack.getDisplayName();
        if (name == null || name.trim().isEmpty()) {
            return "Armor";
        }
        name = name.trim();
        int space = name.indexOf(' ');
        String result = space > 0 && space <= 10 ? name.substring(0, space) : name;
        return result.length() > 10 ? result.substring(0, 10) : result;
    }
}

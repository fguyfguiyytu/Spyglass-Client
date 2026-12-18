package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Clean horizontal armor strip showing native 1.8.9 item icons with a slim
 * durability bar and percentage under each equipped piece. Empty components
 * are hidden during normal play and show quiet placeholders in HUD Edit Mode.
 */
public final class ArmorHud extends HUDComponent {
    public static final String ID = "armor";

    private static final float PADDING_X = 6.0F;
    private static final float PADDING_Y = 4.0F;
    private static final float CELL_WIDTH = 22.0F;
    private static final float CELL_GAP = 1.5F;
    private static final float ICON_SIZE = 16.0F;
    private static final float BAR_WIDTH = 16.0F;
    private static final float BAR_HEIGHT = 1.5F;
    private static final float PERCENT_SIZE = 7.0F;
    private static final float BAR_TOP_GAP = 2.0F;
    private static final float TEXT_TOP_GAP = 1.5F;
    private static final float BOTTOM_PADDING = 3.5F;
    private static final String[] SLOT_LABELS = {"H", "C", "L", "B"};

    public ArmorHud() {
        super(ID, "Armor HUD", "Equipped armor icons and remaining durability.", 0.015F, 0.984F);
    }

    @Override
    public int getWidth(HUDContext context) {
        List<Entry> entries = collectEquipment(context);
        if (entries.isEmpty()) {
            return 0;
        }
        float width = PADDING_X * 2.0F + entries.size() * CELL_WIDTH + (entries.size() - 1) * CELL_GAP;
        return (int) Math.ceil(width);
    }

    @Override
    public int getHeight(HUDContext context) {
        if (collectEquipment(context).isEmpty()) {
            return 0;
        }
        return (int) Math.ceil(contentHeight());
    }

    private static float contentHeight() {
        return PADDING_Y + ICON_SIZE + BAR_TOP_GAP + BAR_HEIGHT + TEXT_TOP_GAP
                + UiFont.BODY.getLineHeight(PERCENT_SIZE) + BOTTOM_PADDING;
    }

    @Override
    protected void render(HUDContext context) {
        List<Entry> entries = collectEquipment(context);
        if (entries.isEmpty()) {
            return;
        }
        float width = getWidth(context);
        float height = contentHeight();
        drawSurface(width, height, HudStyle.CORNER_RADIUS);

        RenderManager renderer = RenderManager.getInstance();
        RenderColor normalBar = getAccentColor();
        float barY = PADDING_Y + ICON_SIZE + BAR_TOP_GAP;
        float percentY = barY + BAR_HEIGHT + TEXT_TOP_GAP;
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            float cellX = PADDING_X + index * (CELL_WIDTH + CELL_GAP);
            float iconX = cellX + (CELL_WIDTH - ICON_SIZE) * 0.5F;
            float barX = cellX + (CELL_WIDTH - BAR_WIDTH) * 0.5F;
            if (entry.stack != null) {
                RenderUtils.drawItemIcon(entry.stack, iconX, PADDING_Y, ICON_SIZE);
            } else {
                renderer.drawRect(iconX, PADDING_Y, ICON_SIZE, ICON_SIZE, fade(RenderColor.rgba(16, 17, 20, 120)));
                renderer.drawOutline(iconX, PADDING_Y, ICON_SIZE, ICON_SIZE, fade(HudStyle.DIVIDER), HudStyle.stroke());
                String glyph = entry.placeholder;
                float gw = UiFont.BODY_STRONG.width(glyph, 8.0F);
                float gh = UiFont.BODY_STRONG.getLineHeight(8.0F);
                UiFont.BODY_STRONG.draw(glyph, iconX + (ICON_SIZE - gw) * 0.5F,
                        PADDING_Y + (ICON_SIZE - gh) * 0.5F, 8.0F, fade(HudStyle.TEXT_SECONDARY));
            }

            renderer.drawRect(barX, barY, BAR_WIDTH, BAR_HEIGHT, fade(HudStyle.DIVIDER));
            RenderColor emphasis;
            String percentText;
            if (entry.percent < 0) {
                emphasis = fade(HudStyle.TEXT_MUTED);
                percentText = "--";
            } else {
                emphasis = entry.percent > 50 ? normalBar
                        : entry.percent > 25 ? fade(HudStyle.STATUS_WARN) : fade(HudStyle.STATUS_DANGER);
                percentText = entry.percent + "%";
                float fillWidth = BAR_WIDTH * entry.percent / 100.0F;
                if (fillWidth > 0.0F) {
                    renderer.drawRect(barX, barY, fillWidth, BAR_HEIGHT, emphasis);
                }
            }
            float textWidth = UiFont.BODY.width(percentText, PERCENT_SIZE);
            RenderColor textTint = entry.percent < 0 || entry.percent > 50
                    ? HudStyle.TEXT_SECONDARY : entry.percent > 25 ? HudStyle.STATUS_WARN : HudStyle.STATUS_DANGER;
            drawText(UiFont.BODY, percentText, cellX + (CELL_WIDTH - textWidth) * 0.5F, percentY, PERCENT_SIZE,
                    fade(textTint));
        }
    }

    private static List<Entry> collectEquipment(HUDContext context) {
        List<Entry> entries = new ArrayList<Entry>();
        boolean editMode = context.isEditMode();
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return editMode ? placeholderEntries() : entries;
        }
        EntityPlayerSP player = minecraft.thePlayer;
        if (player == null || player.inventory == null || player.inventory.armorInventory == null) {
            return editMode ? placeholderEntries() : entries;
        }
        ItemStack[] armor = player.inventory.armorInventory;
        // Slot 3 is helmet, then chestplate, leggings and boots in slot 0.
        for (int slot = armor.length - 1; slot >= 0; slot--) {
            ItemStack stack = armor[slot];
            boolean present = stack != null && stack.stackSize > 0 && stack.getItem() != null;
            if (present) {
                entries.add(new Entry(stack, null, durabilityPercent(stack)));
            } else if (editMode) {
                int labelIndex = Math.min(SLOT_LABELS.length - 1, Math.max(0, armor.length - 1 - slot));
                entries.add(new Entry(null, SLOT_LABELS[labelIndex], -1));
            }
        }
        if (editMode && entries.isEmpty()) {
            return placeholderEntries();
        }
        return entries;
    }

    private static List<Entry> placeholderEntries() {
        List<Entry> placeholders = new ArrayList<Entry>(4);
        for (int index = 0; index < SLOT_LABELS.length; index++) {
            placeholders.add(new Entry(null, SLOT_LABELS[index], -1));
        }
        return placeholders;
    }

    /**
     * Remaining durability as a whole percentage in [0, 100]. Items that do
     * not use durability are treated as fully intact.
     */
    static int durabilityPercent(ItemStack stack) {
        if (stack == null || !stack.isItemStackDamageable()) {
            return 100;
        }
        return calculateDurabilityPercent(stack.getMaxDamage(), stack.getItemDamage());
    }

    static int calculateDurabilityPercent(int maxDamage, int itemDamage) {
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

    private static final class Entry {
        private final ItemStack stack;
        private final String placeholder;
        private final int percent;

        private Entry(ItemStack stack, String placeholder, int percent) {
            this.stack = stack;
            this.placeholder = placeholder;
            this.percent = percent;
        }
    }
}

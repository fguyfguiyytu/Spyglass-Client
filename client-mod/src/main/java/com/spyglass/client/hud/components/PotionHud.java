package com.spyglass.client.hud.components;

import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.PotionEffect;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Quiet, aligned active potion effect list. Each row shows a tiny accent dot,
 * localized effect name, Roman level, and right-aligned remaining duration.
 * Hidden when no effects are active; shows a muted placeholder in edit mode.
 */
public final class PotionHud extends HUDComponent {
    public static final String ID = "potion";

    private static final float PADDING_X = 7.0F;
    private static final float PADDING_Y = 4.5F;
    private static final float ROW_HEIGHT = 14.0F;
    private static final float DOT_SIZE = 2.5F;
    private static final float DOT_GAP = 5.0F;
    private static final float LEVEL_GAP = 3.2F;
    private static final float TIME_GAP = 10.0F;
    private static final float NAME_SIZE = 9.0F;
    private static final float LEVEL_SIZE = 7.8F;
    private static final float TIME_SIZE = 8.3F;
    private static final float MIN_WIDTH = 104.0F;
    private static final float MAX_NAME_WIDTH = 68.0F;
    private static final float EDIT_PREVIEW_WIDTH = 126.0F;
    private static final float EDIT_PREVIEW_HEIGHT = 24.0F;
    private static final String EMPTY_PREVIEW = "No active effects";

    public PotionHud() {
        super(ID, "Potion HUD", "Active potion effects, levels and remaining duration.", 0.015F, 0.68F);
    }

    @Override
    public int getWidth(HUDContext context) {
        List<Entry> entries = collectEffects(context);
        if (entries.isEmpty()) {
            return context.isEditMode() ? (int) EDIT_PREVIEW_WIDTH : 0;
        }
        float width = MIN_WIDTH;
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            float needed = PADDING_X + DOT_SIZE + DOT_GAP
                    + UiFont.BODY.width(entry.displayName(), NAME_SIZE)
                    + LEVEL_GAP + UiFont.BODY_STRONG.width(entry.level, LEVEL_SIZE)
                    + TIME_GAP + UiFont.BODY.width(entry.duration, TIME_SIZE) + PADDING_X;
            width = Math.max(width, needed);
        }
        return (int) Math.ceil(width);
    }

    @Override
    public int getHeight(HUDContext context) {
        int count = collectEffects(context).size();
        if (count == 0) {
            return context.isEditMode() ? (int) EDIT_PREVIEW_HEIGHT : 0;
        }
        return (int) Math.ceil(PADDING_Y * 2.0F + count * ROW_HEIGHT);
    }

    @Override
    protected void render(HUDContext context) {
        List<Entry> entries = collectEffects(context);
        if (entries.isEmpty()) {
            if (!context.isEditMode()) {
                return;
            }
            drawSurface(EDIT_PREVIEW_WIDTH, EDIT_PREVIEW_HEIGHT, HudStyle.CORNER_RADIUS);
            float size = 8.6F;
            float textY = (EDIT_PREVIEW_HEIGHT - UiFont.BODY.getLineHeight(size)) * 0.5F;
            drawText(UiFont.BODY, EMPTY_PREVIEW, PADDING_X, textY, size, fade(HudStyle.TEXT_SECONDARY));
            return;
        }
        float width = getWidth(context);
        float height = PADDING_Y * 2.0F + entries.size() * ROW_HEIGHT;
        drawSurface(width, height, HudStyle.CORNER_RADIUS);

        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = getAccentColor();
        RenderColor nameColor = fade(HudStyle.TEXT_PRIMARY);
        RenderColor levelColor = accent;
        RenderColor timeColor = fade(HudStyle.TEXT_SECONDARY);
        RenderColor divider = fade(HudStyle.DIVIDER);
        float nameHeight = UiFont.BODY.getLineHeight(NAME_SIZE);
        float levelHeight = UiFont.BODY_STRONG.getLineHeight(LEVEL_SIZE);
        float timeHeight = UiFont.BODY.getLineHeight(TIME_SIZE);
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            float rowY = PADDING_Y + index * ROW_HEIGHT;
            renderer.drawLine(PADDING_X, rowY + 2.0F, PADDING_X, rowY + ROW_HEIGHT - 2.0F, accent, 1.6F);
            if (index > 0) {
                renderer.drawLine(PADDING_X + DOT_SIZE + DOT_GAP, rowY - 0.5F, width - PADDING_X, rowY - 0.5F,
                        divider, 0.75F);
            }
            float x = PADDING_X + DOT_SIZE + DOT_GAP;
            float nameY = rowY + (ROW_HEIGHT - nameHeight) * 0.5F;
            drawText(UiFont.BODY, entry.displayName(), x, nameY, NAME_SIZE, nameColor);
            x += UiFont.BODY.width(entry.displayName(), NAME_SIZE) + LEVEL_GAP;
            drawText(UiFont.BODY_STRONG, entry.level, x,
                    rowY + (ROW_HEIGHT - levelHeight) * 0.5F, LEVEL_SIZE, levelColor);
            float durationWidth = UiFont.BODY.width(entry.duration, TIME_SIZE);
            drawText(UiFont.BODY, entry.duration, width - PADDING_X - durationWidth,
                    rowY + (ROW_HEIGHT - timeHeight) * 0.5F, TIME_SIZE, timeColor);
        }
    }

    private static List<Entry> collectEffects(HUDContext context) {
        List<Entry> entries = new ArrayList<Entry>();
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return entries;
        }
        EntityPlayer player = minecraft.thePlayer;
        if (player == null) {
            return entries;
        }
        Collection<PotionEffect> active = player.getActivePotionEffects();
        if (active == null || active.isEmpty()) {
            return entries;
        }
        for (PotionEffect effect : new ArrayList<PotionEffect>(active)) {
            if (effect == null) {
                continue;
            }
            String localized;
            try {
                localized = I18n.format(effect.getEffectName());
            } catch (RuntimeException missingTranslation) {
                localized = effect.getEffectName();
            }
            if (localized == null || localized.isEmpty()) {
                localized = "Potion";
            }
            localized = sanitizeAscii(localized);
            String fitted = UiFont.BODY.fitWidth(localized, MAX_NAME_WIDTH, NAME_SIZE);
            long rawLevel = (long) effect.getAmplifier() + 1L;
            int level = rawLevel < 1L ? 1 : rawLevel > 3999L ? 3999 : (int) rawLevel;
            String duration = effect.getIsPotionDurationMax()
                    ? "**:**" : formatDuration(effect.getDuration());
            entries.add(new Entry(fitted, toRoman(level), duration));
        }
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry first, Entry second) {
                int byName = first.name.toLowerCase(Locale.ROOT).compareTo(second.name.toLowerCase(Locale.ROOT));
                return byName != 0 ? byName : first.level.compareTo(second.level);
            }
        });
        return entries;
    }

    private static String sanitizeAscii(String input) {
        StringBuilder clean = new StringBuilder(input.length());
        for (int index = 0; index < input.length(); index++) {
            char c = input.charAt(index);
            clean.append(c >= 32 && c <= 126 ? c : ' ');
        }
        return clean.toString().trim();
    }

    /**
     * Formats a tick duration as {@code M:SS} or {@code H:MM:SS}. Remaining
     * partial seconds are rounded up.
     */
    static String formatDuration(int ticks) {
        long safeTicks = Math.max(0L, ticks);
        long totalSeconds = (safeTicks + 19L) / 20L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.ROOT, "%d:%02d", totalSeconds / 60L, seconds);
    }

    /**
     * Converts a potion amplifier level to Roman numerals for display.
     */
    static String toRoman(int level) {
        if (level < 1 || level > 3999) {
            return Integer.toString(level);
        }
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        StringBuilder roman = new StringBuilder();
        int remaining = level;
        for (int index = 0; index < values.length; index++) {
            while (remaining >= values[index]) {
                roman.append(symbols[index]);
                remaining -= values[index];
            }
        }
        return roman.toString();
    }

    private static final class Entry {
        private final String name;
        private final String level;
        private final String duration;

        private Entry(String name, String level, String duration) {
            this.name = name;
            this.level = level;
            this.duration = duration;
        }

        private String displayName() {
            return name;
        }
    }
}

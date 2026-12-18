package com.spyglass.client.module.modules.render;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.scoreboard.Score;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraftforge.client.GuiIngameForge;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Minimal redesigned sidebar scoreboard. While enabled it hides Forge's
 * vanilla sidebar through the supported {@code GuiIngameForge.renderObjective}
 * switch and draws server-provided objective lines in a clean cyber panel.
 */
public final class ScoreboardHudModule extends Module {
    private final BooleanSetting background = addSetting(new BooleanSetting(
            "Background", "Draw a translucent dark panel behind the scoreboard.", true));
    private final BooleanSetting showScores = addSetting(new BooleanSetting(
            "Show Scores", "Show the numeric score column on the right.", true));
    private final NumberSetting maxLines = addSetting(new NumberSetting(
            "Max Lines", "Maximum number of scoreboard lines displayed.", 15.0D, 3.0D, 15.0D, 1.0D));
    private final ColorSetting accent = addSetting(new ColorSetting(
            "Accent", "Accent color for title, separator and side bar.", HudStyle.ACCENT));

    private boolean hiddenVanilla;
    private boolean previousRenderObjective;

    public ScoreboardHudModule() {
        super("Scoreboard HUD", "Replaces the vanilla sidebar with a clean minimalist scoreboard panel.",
                ModuleCategory.RENDER, new Keybind());
    }

    public BooleanSetting getBackground() {
        return background;
    }

    public BooleanSetting getShowScores() {
        return showScores;
    }

    public NumberSetting getMaxLines() {
        return maxLines;
    }

    public ColorSetting getAccent() {
        return accent;
    }

    public static String stripFormatting(String text) {
        if (text == null) {
            return "";
        }
        return text.replaceAll("\u00A7.", "");
    }

    public static List<Score> sortedScores(java.util.Collection<Score> source, int limit) {
        List<Score> sorted = new ArrayList<Score>(source);
        Collections.sort(sorted, new Comparator<Score>() {
            @Override
            public int compare(Score first, Score second) {
                int byPoints = Integer.compare(second.getScorePoints(), first.getScorePoints());
                if (byPoints != 0) {
                    return byPoints;
                }
                return first.getPlayerName().compareTo(second.getPlayerName());
            }
        });
        if (sorted.size() > limit) {
            return new ArrayList<Score>(sorted.subList(0, Math.max(0, limit)));
        }
        return sorted;
    }

    @Override
    protected void onEnable() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft != null && minecraft.ingameGUI instanceof GuiIngameForge && !hiddenVanilla) {
            previousRenderObjective = GuiIngameForge.renderObjective;
            GuiIngameForge.renderObjective = false;
            hiddenVanilla = true;
        }
        if (minecraft != null) {
            MinecraftForge.EVENT_BUS.register(this);
        }
    }

    @Override
    protected void onDisable() {
        if (hiddenVanilla) {
            GuiIngameForge.renderObjective = previousRenderObjective;
            hiddenVanilla = false;
        }
        MinecraftForge.EVENT_BUS.unregister(this);
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null || minecraft.gameSettings == null
                || minecraft.gameSettings.hideGUI || event.resolution == null) {
            return;
        }
        Scoreboard scoreboard = minecraft.theWorld.getScoreboard();
        if (scoreboard == null) {
            return;
        }
        ScoreObjective objective = scoreboard.getObjectiveInDisplaySlot(1);
        if (objective == null) {
            return;
        }
        List<Score> scores = sortedScores(scoreboard.getSortedScores(objective), (int) Math.round(maxLines.getValue().doubleValue()));
        List<String> lines = new ArrayList<String>();
        for (Score score : scores) {
            ScorePlayerTeam team = scoreboard.getPlayersTeam(score.getPlayerName());
            String text = team == null ? score.getPlayerName() : ScorePlayerTeam.formatPlayerName(team, score.getPlayerName());
            lines.add(truncate(stripFormatting(text), 34));
        }
        String title = truncate(stripFormatting(objective.getDisplayName()), 32);
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accentColor = accent.getValue();
        boolean scoresShown = showScores.getValue().booleanValue();
        int contentWidth = renderer.getTextWidth(title);
        for (int index = 0; index < lines.size(); index++) {
            int lineWidth = renderer.getTextWidth(lines.get(index));
            if (scoresShown) {
                lineWidth += 6 + renderer.getTextWidth(String.valueOf(scores.get(index).getScorePoints()));
            }
            contentWidth = Math.max(contentWidth, lineWidth);
        }
        float width = Math.max(82.0F, contentWidth + 18.0F);
        float height = 16.0F + (lines.isEmpty() ? 4.0F : lines.size() * 10.0F + 3.0F);
        ScaledResolution resolution = event.resolution;
        float x = resolution.getScaledWidth() - width - 4.0F;
        float y = (resolution.getScaledHeight() - height) * 0.5F;
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            if (background.getValue().booleanValue()) {
                renderer.drawRoundedRect(x, y, width, height, 5.0F, RenderColor.rgba(8, 11, 20, 168), 6);
                renderer.drawRoundedOutline(x, y, width, height, 5.0F, 0.6F, accentColor.withAlpha(0.35F), 6);
            }
            renderer.drawRoundedRect(x + 5.0F, y + 4.0F, 2.0F, height - 8.0F, 1.0F, accentColor, 5);
            renderer.drawCenteredText(title, x + width * 0.5F + 1.0F, y + 4.0F, RenderColor.rgb(232, 242, 252));
            renderer.drawRoundedRect(x + 9.0F, y + 14.0F, width - 14.0F, 0.7F, 0.35F, accentColor.withAlpha(0.45F), 4);
            for (int index = 0; index < lines.size(); index++) {
                float rowY = y + 19.0F + index * 10.0F;
                renderer.drawText(lines.get(index), x + 10.0F, rowY, RenderColor.rgb(196, 211, 232));
                if (scoresShown) {
                    String points = String.valueOf(scores.get(index).getScorePoints());
                    renderer.drawText(points, x + width - 7.0F - renderer.getTextWidth(points), rowY,
                            index == 0 ? accentColor : RenderColor.rgb(132, 151, 178));
                }
            }
        }
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + ".";
    }
}

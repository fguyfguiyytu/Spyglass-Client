package com.spyglass.client.hud.components;

import com.spyglass.client.SpyglassClient;
import com.spyglass.client.hud.HUDComponent;
import com.spyglass.client.hud.HUDContext;
import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.render.AnimationManager;
import com.spyglass.client.render.Easing;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.font.UiFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Right-top "active modules" ledger. Only enabled modules are listed, each
 * preceded by a thin vertical recognition mark whose height extends briefly
 * when the module is enabled. The list never blocks gameplay and hides when
 * empty outside HUD Edit Mode.
 */
public final class ModuleListHud extends HUDComponent {
    public static final String ID = "active_modules";
    private static final float ROW_HEIGHT = 13.0F;
    private static final float TOP_HEIGHT = 16.0F;
    private static final float PAD_RIGHT = 7.0F;
    private static final float LINE_GAP = 6.0F;
    private static final float NAME_SIZE = 9.0F;
    private static final float TITLE_SIZE = 7.2F;
    private static final int MAX_MODULES = 14;

    private final AnimationManager animations = AnimationManager.getInstance();
    private final List<Module> scratch = new ArrayList<Module>();

    public ModuleListHud() {
        super(ID, "Active Modules", "Enabled modules listed with thin vertical markers.", 0.985F, 0.018F);
    }

    private List<Module> collect() {
        scratch.clear();
        ModuleManager manager = SpyglassClient.getModuleManager();
        if (manager == null) {
            return scratch;
        }
        for (Module module : manager.getEnabledModules()) {
            if (scratch.size() < MAX_MODULES) {
                scratch.add(module);
            }
        }
        return scratch;
    }

    @Override
    public int getWidth(HUDContext context) {
        List<Module> modules = collect();
        if (modules.isEmpty()) {
            return context.isEditMode() ? 112 : 0;
        }
        float widest = UiFont.BODY_STRONG.width("ACTIVE MODULES", TITLE_SIZE);
        for (Module module : modules) {
            widest = Math.max(widest, UiFont.BODY_STRONG.width(module.getName(), NAME_SIZE));
        }
        return (int) Math.ceil(10.0F + 2.0F + LINE_GAP + widest + PAD_RIGHT);
    }

    @Override
    public int getHeight(HUDContext context) {
        List<Module> modules = collect();
        if (modules.isEmpty()) {
            return context.isEditMode() ? 32 : 0;
        }
        return (int) Math.ceil(TOP_HEIGHT + modules.size() * ROW_HEIGHT + 4.0F);
    }

    @Override
    protected void render(HUDContext context) {
        List<Module> modules = collect();
        boolean edit = context.isEditMode();
        if (modules.isEmpty() && !edit) {
            return;
        }
        float width = getWidth(context);
        float height = getHeight(context);
        drawSurface(width, height, HudStyle.CORNER_RADIUS);
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = getAccentColor();
        RenderColor primary = fade(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fade(HudStyle.TEXT_SECONDARY);
        RenderColor divider = fade(HudStyle.DIVIDER);

        drawText(UiFont.BODY_STRONG, "ACTIVE MODULES", 10.0F, 4.5F, TITLE_SIZE, secondary);
        renderer.drawLine(0.0F, TOP_HEIGHT - 3.0F, width, TOP_HEIGHT - 3.0F, divider, HudStyle.stroke());
        if (modules.isEmpty()) {
            drawText(UiFont.BODY, "NO ACTIVE MODULES", 10.0F, TOP_HEIGHT + 2.0F, 7.4F, fade(HudStyle.TEXT_MUTED));
            return;
        }
        float rowY = TOP_HEIGHT;
        for (int index = 0; index < modules.size(); index++) {
            Module module = modules.get(index);
            float extend = animations.transitionFloat("hud:modules:line:" + module.getName(),
                    1.0F, 0.16F, Easing.EASE_OUT_CUBIC, 1.0F).getValue();
            float barHeight = ROW_HEIGHT * 0.72F * Math.max(0.15F, Math.min(1.0F, extend));
            float barY = rowY + (ROW_HEIGHT - barHeight) * 0.5F;
            renderer.drawLine(7.0F, barY, 7.0F, barY + barHeight, accent, 1.6F);
            String name = module.getName();
            drawText(UiFont.BODY_STRONG, name, 7.0F + 2.0F + LINE_GAP, rowY + 1.6F, NAME_SIZE, primary);
            if (index < modules.size() - 1) {
                renderer.drawLine(17.0F, rowY + ROW_HEIGHT, width - 4.0F, rowY + ROW_HEIGHT,
                        HybridDivider.soft(divider), 0.75F);
            }
            rowY += ROW_HEIGHT;
        }
    }

    private static final class HybridDivider {
        private static RenderColor soft(RenderColor color) {
            return color.withAlpha(Math.round(color.getAlpha() * 0.45F));
        }
    }
}

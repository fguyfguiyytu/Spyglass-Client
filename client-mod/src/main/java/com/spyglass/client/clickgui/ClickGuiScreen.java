package com.spyglass.client.clickgui;

import com.spyglass.client.SpyglassClient;
import com.spyglass.client.config.ConfigManager;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.ModuleManager;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.ModeSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.module.setting.Setting;
import com.spyglass.client.render.AnimationManager;
import com.spyglass.client.render.CyberPalette;
import com.spyglass.client.render.Easing;
import com.spyglass.client.render.HybridPalette;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import com.spyglass.client.render.font.UiFont;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Full-screen, fluid three-column cyber ClickGUI for Spyglass Client.
 *
 * <p>Left: category rail. Centre: searchable/scrollable module cards. Right:
 * selected module details with keybind capture and live Boolean, Number, Mode
 * and Color controls. All visuals are drawn procedurally with the legacy 1.8.9
 * renderer; text uses bundled antialiased Inter/Rajdhani atlases instead of
 * Minecraft's pixel font. No texture-pack images are used as controls.</p>
 */
public final class ClickGuiScreen extends GuiScreen {
    /** Right Shift toggles the screen from gameplay; Escape/Right Shift close it. */
    public static final int TOGGLE_KEY = Keyboard.KEY_RSHIFT;

    /** Hybrid Linear initial window: compact 625x390 scaled-GUI target. */
    private static final float MAX_PANEL_WIDTH = 625.0F;
    private static final float MAX_PANEL_HEIGHT = 390.0F;
    private static final float TOP_BAR_HEIGHT = 30.0F;
    private static final float COMPACT_TOP_BAR_HEIGHT = 24.0F;
    private static final String ANIM_PREFIX = "clickgui:";
    private static final float OPEN_SECONDS = 0.14F;
    private static final float CLOSE_SECONDS = 0.10F;
    private static final float OPEN_SCALE_FROM = 0.985F;
    private static final float CLOSE_SCALE_TO = 0.99F;
    private static final float OPEN_SLIDE_FROM = 3.0F;
    private static final float CLOSE_SLIDE_DISTANCE = 2.0F;
    private static final int MAX_DROPDOWN_ITEMS = 8;
    private static final RenderColor[] COLOR_PRESETS = {
            CyberPalette.CYAN, CyberPalette.VIOLET, CyberPalette.MAGENTA,
            CyberPalette.SUCCESS, CyberPalette.WARNING, CyberPalette.DANGER
    };

    private final ModuleManager moduleManager;
    private final ClickGuiState state;
    private final List<HitRegion> hits = new ArrayList<HitRegion>();
    private final Map<String, SmoothValue> motions = new HashMap<String, SmoothValue>();
    private final Map<ColorSetting, ColorState> colorStates = new IdentityHashMap<ColorSetting, ColorState>();
    private final SmoothValue listScroll = new SmoothValue(0.0F, 15.0F);
    private final SmoothValue settingsScroll = new SmoothValue(0.0F, 15.0F);
    private final AnimationManager animations = AnimationManager.getInstance();
    private final Layout layout = new Layout();
    private final StringBuilder textScratch = new StringBuilder();

    private boolean started;
    private boolean closing;
    private boolean closeDispatched;
    private boolean closeCompleted;
    private long lastFrameNanos;
    private float elapsedSeconds;
    private float frameDelta = 1.0F / 60.0F;
    private float frameOpacity = 1.0F;
    private float sectionFade = 1.0F;
    private String lastModuleListKey = "";
    private boolean dropdownOpen;
    private float dropdownOpenProgress;
    private float dropdownButtonX;
    private float dropdownButtonY;
    private float dropdownButtonW;
    private float dropdownButtonH;
    private float pointerX;
    private float pointerY;
    private boolean searchFocused;
    private Module keybindModule;
    private Module lastSettingsModule;
    private DragMode dragMode = DragMode.NONE;
    private HitRegion activeDrag;
    private float scrollGrabOffset;
    private float listMaxScroll;
    private float settingsMaxScroll;
    private boolean minimized;

    public ClickGuiScreen(ModuleManager moduleManager) {
        this.moduleManager = moduleManager;
        this.state = new ClickGuiState(moduleManager);
    }

    public ClickGuiState getState() {
        return state;
    }

    @Override
    public void initGui() {
        super.initGui();
        hits.clear();
        if (!started) {
            started = true;
            lastFrameNanos = 0L;
            animations.releasePrefix(ANIM_PREFIX);
            animations.animateOpacity(ANIM_PREFIX + "open:opacity", 0.0F, 1.0F,
                    OPEN_SECONDS, Easing.EASE_OUT_CUBIC);
            animations.animateFloat(ANIM_PREFIX + "open:scale", OPEN_SCALE_FROM, 1.0F,
                    OPEN_SECONDS, Easing.EASE_OUT_CUBIC);
            animations.animatePosition(ANIM_PREFIX + "open:slide", 0.0F, OPEN_SLIDE_FROM, 0.0F, 0.0F,
                    OPEN_SECONDS, Easing.EASE_OUT_CUBIC);
            lastModuleListKey = "";
            minimized = false;
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (closing && closeCompleted) {
            dispatchClose();
        }
    }

    @Override
    public void onGuiClosed() {
        super.onGuiClosed();
        dragMode = DragMode.NONE;
        activeDrag = null;
        keybindModule = null;
        searchFocused = false;
        dropdownOpen = false;
        animations.releasePrefix(ANIM_PREFIX);
        ConfigManager config = SpyglassClient.getConfigManager();
        if (config != null && config.isReady()) {
            config.saveActiveAsync();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        long now = System.nanoTime();
        if (lastFrameNanos == 0L) {
            frameDelta = 1.0F / 60.0F;
        } else {
            frameDelta = Math.max(0.0001F, Math.min(0.1F, (now - lastFrameNanos) / 1_000_000_000.0F));
        }
        lastFrameNanos = now;
        elapsedSeconds += frameDelta;
        pointerX = mouseX;
        pointerY = mouseY;
        animations.tick(com.spyglass.client.theme.ThemeManager.getInstance().scaleAnimationDelta(frameDelta));

        float openFade = animations.getOpacity(ANIM_PREFIX + "open:opacity", 1.0F);
        float closeFade = animations.getOpacity(ANIM_PREFIX + "close:opacity", 0.0F);
        float openScale = animations.getFloat(ANIM_PREFIX + "open:scale", 1.0F);
        float closeScale = animations.getFloat(ANIM_PREFIX + "close:scale", 1.0F);
        float openSlide = animations.getPositionY(ANIM_PREFIX + "open:slide", 0.0F);
        float closeSlide = animations.getPositionY(ANIM_PREFIX + "close:slide", 0.0F);
        frameOpacity = clamp(closing ? closeFade : openFade, 0.0F, 1.0F);
        float scale = closing ? closeScale : openScale;
        float slide = closing ? closeSlide : openSlide;
        sectionFade = 1.0F;
        layout.compute(width, height, slide, minimized);
        layout.guiScale = new ScaledResolution(mc).getScaleFactor();
        hits.clear();

        RenderManager renderer = RenderManager.getInstance();
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            GlStateManager.pushMatrix();
            try {
                if (Math.abs(scale - 1.0F) > 0.0001F) {
                    float centerX = width * 0.5F;
                    float centerY = height * 0.5F;
                    GlStateManager.translate(centerX, centerY, 0.0F);
                    GlStateManager.scale(scale, scale, 1.0F);
                    GlStateManager.translate(-centerX, -centerY, 0.0F);
                }
                drawBackdrop(renderer);
                drawWindow(renderer);
                if (!minimized) {
                    drawSidebar(renderer, mouseX, mouseY);
                    drawModuleColumn(renderer, mouseX, mouseY);
                    drawSettingsColumn(renderer, mouseX, mouseY);
                }
            } finally {
                GlStateManager.popMatrix();
            }
        }
        if (closing && closeCompleted) {
            dispatchClose();
        }
    }

    private void dispatchClose() {
        if (!closeDispatched) {
            closeDispatched = true;
            if (mc != null) {
                mc.displayGuiScreen(null);
            }
        }
    }

    // ---------------------------------------------------------------------
    // Presentation
    // ---------------------------------------------------------------------

    private void drawBackdrop(RenderManager renderer) {
        if (frameOpacity <= 0.0F) {
            return;
        }
        // Flat dark scrim instead of coloured ambient glows.
        renderer.drawRect(0.0F, 0.0F, width, height,
                fade(RenderColor.rgba(16, 17, 20, 186), 1.0F));
    }

    private void drawWindow(RenderManager renderer) {
        float x = layout.panelX;
        float y = layout.panelY;
        float w = layout.panelW;
        float h = layout.panelH;
        RenderColor line = fade(CyberPalette.PANEL_BORDER, 1.0F);
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        renderer.drawRect(x + 5.0F, y + 6.0F, w, h, fade(RenderColor.rgba(0, 0, 0, 120), 1.0F));
        renderer.drawRect(x, y, w, h, fade(RenderColor.rgba(16, 17, 20, 250), 1.0F));
        renderer.drawOutline(x, y, w, h, line, 1.0F);
        // Top bar with brand, version and window controls.
        renderer.drawRect(x + 1.0F, y + 1.0F, w - 2.0F, layout.topBarH - 1.0F,
                fade(RenderColor.rgba(27, 29, 33, 250), 1.0F));
        renderer.drawLine(x, y + layout.topBarH, x + w, y + layout.topBarH, line, 1.0F);
        float brandSize = layout.compact ? 11.0F : 13.0F;
        UiFont.DISPLAY_BOLD.draw("SPYGLASS", x + 12.0F, y + (layout.topBarH - UiFont.DISPLAY_BOLD.getLineHeight(brandSize)) * 0.5F,
                brandSize, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        renderer.drawLine(x + 12.0F, y + layout.topBarH - 1.0F, x + 12.0F + 28.0F,
                y + layout.topBarH - 1.0F, accent, 1.6F);
        float right = x + w - 8.0F;
        drawTopControl(renderer, right - 16.0F, y + 5.0F, "x", HitAction.CLOSE, false);
        drawTopControl(renderer, right - 38.0F, y + 5.0F, minimized ? "+" : "-", HitAction.MINIMIZE, minimized);
        String version = "1.8.9";
        float versionSize = layout.compact ? 8.0F : 9.0F;
        float versionW = UiFont.BODY_STRONG.width(version, versionSize);
        UiFont.BODY_STRONG.draw(version, right - 64.0F - versionW,
                y + (layout.topBarH - UiFont.BODY_STRONG.getLineHeight(versionSize)) * 0.5F,
                versionSize, fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        if (!minimized) {
            // Vertical column dividers establish the three-column structure.
            renderer.drawLine(layout.sideX + layout.sideW, layout.colY, layout.sideX + layout.sideW,
                    layout.colY + layout.colH, line, 1.0F);
            renderer.drawLine(layout.midX + layout.midW, layout.colY, layout.midX + layout.midW,
                    layout.colY + layout.colH, line, 1.0F);
        }
    }

    private void drawTopControl(RenderManager renderer, float x, float y, String glyph, HitAction action, boolean active) {
        float size = layout.compact ? 14.0F : 16.0F;
        boolean hovered = inside(pointerX, pointerY, x, y, size, size);
        RenderColor border = hovered || active ? fade(CyberPalette.CYAN, 1.0F) : fade(CyberPalette.PANEL_BORDER, 1.0F);
        renderer.drawRect(x, y, size, size, fade(RenderColor.rgba(27, 29, 33, 220), 1.0F));
        renderer.drawOutline(x, y, size, size, border, 1.0F);
        float gw = UiFont.BODY_STRONG.width(glyph, 8.2F);
        float gh = UiFont.BODY_STRONG.getLineHeight(8.2F);
        UiFont.BODY_STRONG.draw(glyph, x + (size - gw) * 0.5F, y + (size - gh) * 0.5F, 8.2F,
                hovered || active ? fade(CyberPalette.TEXT_PRIMARY, 1.0F) : fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        addHit(x, y, size, size, action, null, 0);
    }

    private void drawSidebar(RenderManager renderer, float mx, float my) {
        float x = layout.sideX;
        float y = layout.colY;
        float w = layout.sideW;
        float h = layout.colH;
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        RenderColor divider = fade(CyberPalette.PANEL_BORDER, 1.0F);
        float innerPad = layout.compact ? 10.0F : 14.0F;
        float headerY = y + (layout.compact ? 10.0F : 14.0F);
        float headerSize = layout.compact ? 8.0F : 9.0F;
        UiFont.BODY_STRONG.draw("CATEGORIES", x + innerPad, headerY, headerSize, fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        renderer.drawLine(x + innerPad, headerY + 13.0F, x + w - innerPad, headerY + 13.0F, divider, 1.0F);
        float cursorY = headerY + (layout.compact ? 21.0F : 27.0F);
        float itemHeight = layout.compact ? (layout.colH < 200.0F ? 23.0F : 26.0F) : 32.0F;
        float itemGap = layout.compact ? 1.0F : 2.0F;
        float labelSize = layout.compact ? 9.2F : 10.4F;
        ModuleCategory[] categories = ModuleCategory.values();
        if (!layout.compact && layout.colH > 300.0F) {
            float footerSize = 7.6F;
            UiFont.BODY.draw("SPYGLASS CLIENT / v0.1.0", x + innerPad,
                    y + h - 10.0F - UiFont.BODY.getLineHeight(footerSize), footerSize,
                    fade(CyberPalette.TEXT_DIM, 1.0F));
        }
        for (ModuleCategory category : categories) {
            boolean selected = category == state.getSelectedCategory();
            boolean hovered = inside(mx, my, x, cursorY, w, itemHeight);
            float hover = motion("hover:category:" + category.name(), hovered ? 1.0F : 0.0F, 0.0F, 14.0F);
            float selectedAnim = animations.transitionFloat(
                    ANIM_PREFIX + "category:selected:" + category.name(),
                    selected ? 1.0F : 0.0F, 0.12F, Easing.EASE_OUT_CUBIC, selected ? 1.0F : 0.0F).getValue();
            float mix = Math.max(selectedAnim, hover * 0.55F * (1.0F - selectedAnim));
            if (mix > 0.01F) {
                renderer.drawRect(x, cursorY, w, itemHeight,
                        fade(RenderColor.rgba(27, 29, 33, 230), Math.min(1.0F, mix)));
            }
            if (selectedAnim > 0.02F) {
                renderer.drawRect(x, cursorY, 2.0F, itemHeight * selectedAnim, accent.multiplyAlpha(selectedAnim));
            }
            RenderColor text = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F),
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.max(selectedAnim, hover * 0.5F));
            String label = category.getDisplayName().toUpperCase(Locale.ROOT);
            float textX = x + innerPad + selectedAnim * 3.0F;
            float lineH = UiFont.BODY_STRONG.getLineHeight(labelSize);
            float textY = cursorY + (itemHeight - lineH) * 0.5F;
            UiFont.BODY_STRONG.draw(label, textX, textY, labelSize, text);
            int count = moduleManager.getModules(category).size();
            String countText = Integer.toString(count);
            float countW = UiFont.BODY_STRONG.width(countText, layout.compact ? 8.0F : 8.8F);
            UiFont.BODY_STRONG.draw(countText, x + w - innerPad - countW, textY + 0.4F,
                    layout.compact ? 8.0F : 8.8F,
                    RenderColor.lerp(fade(CyberPalette.TEXT_DIM, 1.0F), accent, selectedAnim));
            addHit(x, cursorY, w, itemHeight, HitAction.CATEGORY, category, 0);
            cursorY += itemHeight + itemGap;
        }
    }
    private void drawModuleColumn(RenderManager renderer, float mx, float my) {
        float x = layout.midX;
        float y = layout.colY;
        float w = layout.midW;
        float h = layout.colH;
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        String contentKey = state.isSearchActive() ? "search:" + state.getSearchQuery()
                : "category:" + state.getSelectedCategory().name();
        if (!contentKey.equals(lastModuleListKey)) {
            lastModuleListKey = contentKey;
            animations.animateFloat(ANIM_PREFIX + "moduleList:transition", 0.0F, 1.0F,
                    0.12F, Easing.EASE_OUT_CUBIC);
        }
        float listProgress = animations.getFloat(ANIM_PREFIX + "moduleList:transition", 1.0F);
        float pad = layout.compact ? 10.0F : 14.0F;
        float titleSize = layout.compact ? 9.0F : 10.0F;
        boolean searching = state.isSearchActive();
        String heading = searching ? "SEARCH" : "MODULES";
        UiFont.BODY_STRONG.draw(heading, x + pad, y + (layout.compact ? 10.0F : 14.0F),
                titleSize, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        List<Module> visible = state.getVisibleModules();
        int enabledCount = 0;
        for (Module module : visible) {
            if (module.isEnabled()) {
                enabledCount++;
            }
        }
        String summary = (searching ? state.getSearchQuery() : state.getSelectedCategory().getDisplayName().toUpperCase(Locale.ROOT))
                + "  " + visible.size() + " / " + enabledCount + " ON";
        if (!layout.compact) {
            renderer.drawHorizontalGradient(x + pad, y + 27.0F, Math.max(24.0F, w - pad * 2.0F), 1.0F,
                    fade(CyberPalette.CYAN, 0.85F), fade(CyberPalette.PANEL_BORDER, 1.0F));
            UiFont.BODY.draw(summary, x + pad, y + 32.0F, 8.2F, fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        } else {
            renderer.drawLine(x + pad, y + 23.0F, x + w - pad, y + 23.0F, fade(CyberPalette.PANEL_BORDER, 1.0F), 1.0F);
        }
        float searchH = layout.compact ? 24.0F : 28.0F;
        float searchY = y + (layout.compact ? 29.0F : 45.0F);
        boolean searchHover = inside(mx, my, x + pad, searchY, w - pad * 2.0F, searchH);
        float focusAnim = motion("search:focus", searchFocused ? 1.0F : 0.0F, 0.0F, 15.0F);
        float hoverAnim = motion("search:hover", searchHover ? 1.0F : 0.0F, 0.0F, 15.0F);
        float sx = x + pad;
        float sw = w - pad * 2.0F;
        renderer.drawRect(sx, searchY, sw, searchH, fade(RenderColor.rgba(16, 17, 20, 220), 1.0F));
        RenderColor searchBorder = RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F), accent,
                Math.max(focusAnim, hoverAnim * 0.35F));
        renderer.drawOutline(sx, searchY, sw, searchH, searchBorder, focusAnim > 0.1F ? 1.25F : 1.0F);
        addHit(sx, searchY, sw, searchH, HitAction.SEARCH, null, 0);
        float inputPad = layout.compact ? 7.0F : 9.0F;
        float inputSize = layout.compact ? 9.5F : 10.5F;
        String shown = state.getSearchQuery();
        float textLineH = UiFont.BODY.getLineHeight(inputSize);
        float textYPos = searchY + (searchH - textLineH) * 0.5F;
        if (shown.isEmpty() && !searchFocused) {
            String placeholder = layout.compact && sw < 105.0F ? "Search" : "Search modules";
            UiFont.BODY.draw(placeholder, sx + inputPad, textYPos, inputSize, fade(CyberPalette.TEXT_DIM, 1.0F));
        } else {
            float maxTextW = sw - inputPad * 2.0F - (shown.isEmpty() ? 0.0F : 17.0F);
            String renderText = fitWidth(UiFont.BODY, shown, maxTextW, inputSize);
            float drawnW = UiFont.BODY.draw(renderText, sx + inputPad, textYPos, inputSize,
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F));
            if (searchFocused && (long) (elapsedSeconds * 2.2F) % 2L == 0L) {
                renderer.drawRect(sx + inputPad + drawnW + 1.4F, searchY + searchH * 0.24F,
                        1.2F, searchH * 0.52F, accent);
            }
            if (!shown.isEmpty()) {
                float clearSize = 13.0F;
                float cx = sx + sw - inputPad - clearSize + 2.0F;
                float cy = searchY + (searchH - clearSize) * 0.5F;
                boolean ch = inside(mx, my, cx, cy, clearSize, clearSize);
                float chAnim = motion("search:clear-hover", ch ? 1.0F : 0.0F, 0.0F, 18.0F);
                renderer.drawOutline(cx, cy, clearSize, clearSize,
                        RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F), accent, chAnim), 1.0F);
                float gw = UiFont.BODY_STRONG.width("x", 8.0F);
                UiFont.BODY_STRONG.draw("x", cx + (clearSize - gw) * 0.5F,
                        cy + (clearSize - UiFont.BODY_STRONG.getLineHeight(8.0F)) * 0.5F, 8.0F,
                        RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F), fade(CyberPalette.TEXT_PRIMARY, 1.0F), chAnim));
                addHit(cx, cy, clearSize, clearSize, HitAction.SEARCH_CLEAR, null, 0);
            }
        }
        float listY = searchY + searchH + (layout.compact ? 7.0F : 10.0F);
        float listH = Math.max(0.0F, y + h - pad - listY);
        float gap = layout.compact ? 1.0F : 2.0F;
        float rowH = layout.compact ? (layout.colH < 210.0F ? 27.0F : 30.0F) : 36.0F;
        float contentHeight = visible.isEmpty() ? 0.0F : visible.size() * rowH + (visible.size() - 1) * gap;
        listMaxScroll = Math.max(0.0F, contentHeight - listH);
        listScroll.setTarget(clamp(listScroll.getTarget(), 0.0F, listMaxScroll));
        float scroll = listScroll.update(frameDelta);
        if (scroll > listMaxScroll + 0.01F) {
            scroll = listMaxScroll;
            listScroll.snap(scroll);
        }
        if (visible.isEmpty()) {
            String emptyTitle = searching ? "NO MATCH" : "NO MODULES";
            float es = layout.compact ? 10.0F : 11.0F;
            float tw = UiFont.BODY_STRONG.width(emptyTitle, es);
            float emptyY = listY + listH * 0.32F;
            UiFont.BODY_STRONG.draw(emptyTitle, x + (w - tw) * 0.5F, emptyY, es,
                    fade(CyberPalette.TEXT_SECONDARY, 1.0F));
            String sub = searching ? "Try another keyword" : "Choose another category";
            float subSize = layout.compact ? 8.6F : 9.2F;
            float subW = UiFont.BODY.width(sub, subSize);
            UiFont.BODY.draw(sub, x + (w - subW) * 0.5F, emptyY + es + 7.0F, subSize,
                    fade(CyberPalette.TEXT_DIM, 1.0F));
            return;
        }
        if (listH <= 0.0F) {
            return;
        }
        RenderUtils.setScissorRect(x, listY, w, listH, layout.guiScale, mc.displayWidth, mc.displayHeight);
        float rowY = listY - scroll + (1.0F - listProgress) * 4.0F;
        float previousSectionFade = sectionFade;
        sectionFade = previousSectionFade * (0.35F + 0.65F * clamp(listProgress, 0.0F, 1.0F));
        try {
            for (Module module : visible) {
                if (rowY + rowH >= listY && rowY <= listY + listH) {
                    drawModuleRow(renderer, module, x, rowY, w, rowH, mx, my, listY, listH);
                }
                rowY += rowH + gap;
            }
        } finally {
            sectionFade = previousSectionFade;
        }
        RenderUtils.clearScissorRect();
        if (listMaxScroll > 0.01F) {
            float trackW = 2.0F;
            float trackX = x + w - trackW - 3.0F;
            float trackY = listY + 2.0F;
            float trackH = Math.max(8.0F, listH - 4.0F);
            float thumbH = Math.max(20.0F, trackH * listH / Math.max(listH, contentHeight));
            float travel = Math.max(0.0F, trackH - thumbH);
            float thumbY = trackY + travel * (scroll / listMaxScroll);
            renderer.drawRect(trackX, trackY, trackW, trackH, fade(CyberPalette.PANEL_BORDER, 1.0F));
            renderer.drawRect(trackX, thumbY, trackW, thumbH,
                    fade(dragMode == DragMode.LIST_SCROLLBAR ? CyberPalette.CYAN : CyberPalette.TEXT_SECONDARY, 1.0F));
            addScrollHit(trackX - 2.0F, thumbY, trackW + 4.0F, thumbH, HitAction.LIST_SCROLLBAR,
                    trackY, trackH, listMaxScroll);
        }
    }
    private void drawModuleRow(RenderManager renderer, Module module, float x, float rowY, float w,
                               float rowH, float mx, float my, float clipY, float clipH) {
        boolean hovered = inside(mx, my, x, rowY, w, rowH) && inside(mx, my, x, clipY - 1.0F, w, clipH + 2.0F);
        float hover = motion("hover:module:" + module.getName(), hovered ? 1.0F : 0.0F, 0.0F, 15.0F);
        boolean selected = state.getSelectedModule() == module;
        float selAnim = animations.transitionFloat(ANIM_PREFIX + "module:selected:" + module.getName(),
                selected ? 1.0F : 0.0F, 0.15F, Easing.EASE_OUT_CUBIC, selected ? 1.0F : 0.0F).getValue();
        float enabled = animations.transitionFloat(ANIM_PREFIX + "module:enabled:" + module.getName(),
                module.isEnabled() ? 1.0F : 0.0F, 0.14F, Easing.EASE_OUT_CUBIC,
                module.isEnabled() ? 1.0F : 0.0F).getValue();
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        RenderColor line = fade(CyberPalette.PANEL_BORDER, 1.0F);
        if (selAnim > 0.01F) {
            renderer.drawRect(x, rowY, w, rowH,
                    fade(RenderColor.rgba(27, 29, 33, 235), selAnim));
            renderer.drawRect(x, rowY, 2.0F, rowH * selAnim, accent.multiplyAlpha(selAnim));
        } else if (hover > 0.01F) {
            renderer.drawRect(x, rowY, w, rowH,
                    fade(CyberPalette.TEXT_PRIMARY.withAlpha(0.055F), hover));
            renderer.drawRect(x, rowY, 1.0F, rowH, accent.multiplyAlpha(hover * 0.65F));
        }
        renderer.drawLine(x + (layout.compact ? 8.0F : 14.0F), rowY + rowH,
                x + w - (layout.compact ? 8.0F : 14.0F), rowY + rowH, line.withAlpha(0.55F), 1.0F);

        float pad = layout.compact ? 10.0F : 14.0F;
        float nameSize = layout.compact ? (w < 140.0F ? 9.4F : 10.0F) : 11.0F;
        float statusSize = layout.compact ? 7.4F : 7.8F;
        String status = module.isEnabled() ? "ON" : "OFF";
        float statusW = UiFont.BODY_STRONG.width(status, statusSize);
        float statusX = x + w - pad - statusW;
        float nameMax = Math.max(20.0F, statusX - (x + pad) - 8.0F);
        String name = fitWidth(UiFont.BODY_STRONG, module.getName(), nameMax, nameSize);
        RenderColor nameColor = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F),
                fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.max(selAnim, enabled * 0.85F));
        float lineH = UiFont.BODY_STRONG.getLineHeight(nameSize);
        if (layout.compact) {
            UiFont.BODY_STRONG.draw(name, x + pad, rowY + (rowH - lineH) * 0.5F, nameSize, nameColor);
            UiFont.BODY_STRONG.draw(status, statusX, rowY + (rowH - UiFont.BODY_STRONG.getLineHeight(statusSize)) * 0.5F,
                    statusSize, RenderColor.lerp(fade(CyberPalette.TEXT_DIM, 1.0F), accent, enabled));
        } else {
            UiFont.BODY_STRONG.draw(name, x + pad, rowY + 7.0F, nameSize, nameColor);
            UiFont.BODY_STRONG.draw(status, statusX, rowY + 8.0F, statusSize,
                    RenderColor.lerp(fade(CyberPalette.TEXT_DIM, 1.0F), accent, enabled));
            float descSize = 8.4F;
            String description = fitWidth(UiFont.BODY, module.getDescription(), Math.max(20.0F, w - pad * 2.0F), descSize);
            UiFont.BODY.draw(description, x + pad, rowY + 20.0F, descSize,
                    fade(CyberPalette.TEXT_DIM, 0.95F));
        }
        if (enabled > 0.02F) {
            // Small right-edge indicator echoes the active category rail.
            renderer.drawLine(x + w - 1.0F, rowY + rowH * 0.32F, x + w - 1.0F,
                    rowY + rowH * 0.32F + rowH * 0.36F * enabled, accent.multiplyAlpha(enabled), 1.6F);
        }
        float hitTop = Math.max(rowY, clipY);
        float hitBottom = Math.min(rowY + rowH, clipY + clipH);
        if (hitBottom > hitTop) {
            addHit(x, hitTop, w, hitBottom - hitTop, HitAction.MODULE_ROW, module, 0);
        }
    }

    private void drawSwitch(RenderManager renderer, float x, float y, float w, float h, float on, float strength) {
        RenderColor accent = fade(CyberPalette.CYAN, strength);
        RenderColor border = RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, strength), accent, on);
        renderer.drawRect(x, y, w, h, fade(RenderColor.rgba(16, 17, 20, 180), strength));
        renderer.drawOutline(x, y, w, h, border, 1.0F);
        float knobW = Math.max(6.0F, h - 6.0F);
        float travel = w - knobW - 6.0F;
        float knobX = x + 3.0F + travel * on;
        renderer.drawRect(knobX, y + 3.0F, knobW, h - 6.0F,
                RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, strength), fade(CyberPalette.TEXT_PRIMARY, strength), on));
        if (on > 0.03F) {
            renderer.drawRect(x, y + h - 2.0F, w * on, 2.0F, accent.multiplyAlpha(on));
        }
    }
    // ---------------------------------------------------------------------
    // Right settings column
    // ---------------------------------------------------------------------

    private void drawSettingsColumn(RenderManager renderer, float mx, float my) {
        float x = layout.rightX;
        float y = layout.colY;
        float w = layout.rightW;
        float h = layout.colH;
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        RenderColor line = fade(CyberPalette.PANEL_BORDER, 1.0F);
        RenderColor primary = fade(CyberPalette.TEXT_PRIMARY, 1.0F);
        RenderColor secondary = fade(CyberPalette.TEXT_SECONDARY, 1.0F);
        renderer.drawRect(x, y, w, h, fade(RenderColor.rgba(17, 18, 22, 188), 1.0F));

        Module selected = state.getSelectedModule();
        if (selected != lastSettingsModule) {
            lastSettingsModule = selected;
            settingsScroll.snap(0.0F);
            keybindModule = null;
            dropdownOpen = false;
            animations.animateFloat(ANIM_PREFIX + "settings:transition", 0.0F, 1.0F, 0.14F, Easing.EASE_OUT_CUBIC);
        }
        float settingsProgress = animations.getFloat(ANIM_PREFIX + "settings:transition", 1.0F);
        if (selected == null) {
            float savedFade = sectionFade;
            sectionFade = savedFade * (0.35F + 0.65F * clamp(settingsProgress, 0.0F, 1.0F));
            drawSettingsEmptyState(renderer, x, y, w, h);
            sectionFade = savedFade;
            settingsMaxScroll = 0.0F;
            dropdownOpenProgress = 0.0F;
            return;
        }
        float previousSectionFade = sectionFade;
        sectionFade = previousSectionFade * (0.35F + 0.65F * clamp(settingsProgress, 0.0F, 1.0F));
        dropdownOpenProgress = animations.transitionFloat(ANIM_PREFIX + "settings:dropdown",
                dropdownOpen ? 1.0F : 0.0F, 0.12F, Easing.EASE_OUT_CUBIC, dropdownOpen ? 1.0F : 0.0F).getValue();

        float pad = layout.compact ? 10.0F : 16.0F;
        float contentX = x + pad;
        float contentW = Math.max(10.0F, w - pad * 2.0F);
        float viewportTop = y + 1.0F;
        float viewportBottom = y + h - 1.0F;
        float topPad = layout.compact ? 11.0F : 16.0F;
        float scroll = settingsScroll.update(frameDelta);
        float originY = y + topPad - scroll + (1.0F - clamp(settingsProgress, 0.0F, 1.0F)) * 4.0F;
        RenderUtils.setScissorRect(x, viewportTop, w, Math.max(0.0F, viewportBottom - viewportTop),
                layout.guiScale, mc.displayWidth, mc.displayHeight);

        float localY = 0.0F;
        float overSize = layout.compact ? 7.4F : 7.8F;
        String category = selected.getCategory().getDisplayName().toUpperCase(Locale.ROOT);
        UiFont.BODY_STRONG.draw(category + "  /  MODULE", contentX, originY + localY, overSize, accent);
        localY += UiFont.BODY_STRONG.getLineHeight(overSize) + 5.0F;

        float dropdownH = layout.compact ? 21.0F : 24.0F;
        float dropdownY = originY + localY;
        boolean dropdownHovered = inside(mx, my, contentX, dropdownY, contentW, dropdownH);
        float dropdownHover = motion("hover:settings:dropdown", dropdownHovered ? 1.0F : 0.0F, 0.0F, 16.0F);
        dropdownButtonX = contentX;
        dropdownButtonY = dropdownY;
        dropdownButtonW = contentW;
        dropdownButtonH = dropdownH;
        renderer.drawRect(contentX, dropdownY, contentW, dropdownH, fade(RenderColor.rgba(27, 29, 33, 210), 1.0F));
        renderer.drawOutline(contentX, dropdownY, contentW, dropdownH,
                RenderColor.lerp(line, accent, Math.max(dropdownHover * 0.6F, dropdownOpenProgress)), 1.0F);
        float ddTextSize = layout.compact ? 9.0F : 9.8F;
        String ddText = fitWidth(UiFont.BODY_STRONG, selected.getName(), Math.max(12.0F, contentW - 24.0F), ddTextSize);
        float ddLineH = UiFont.BODY_STRONG.getLineHeight(ddTextSize);
        UiFont.BODY_STRONG.draw(ddText, contentX + 8.0F, dropdownY + (dropdownH - ddLineH) * 0.5F, ddTextSize, primary);
        String chevron = dropdownOpen ? "^" : "v";
        float chevronW = UiFont.BODY_STRONG.width(chevron, ddTextSize);
        UiFont.BODY_STRONG.draw(chevron, contentX + contentW - 8.0F - chevronW,
                dropdownY + (dropdownH - ddLineH) * 0.5F, ddTextSize, accent);
        addClippedHit(contentX, dropdownY, contentW, dropdownH, HitAction.DROPDOWN_TOGGLE, selected, 0,
                viewportTop, viewportBottom);
        localY += dropdownH + (layout.compact ? 8.0F : 11.0F);

        String titleName = selected.getName().toUpperCase(Locale.ROOT);
        float switchW = layout.compact ? 28.0F : 32.0F;
        float switchH = layout.compact ? 14.0F : 15.0F;
        float nameSize = layout.compact ? (w < 130.0F ? 13.5F : 15.0F) : 18.0F;
        String fittedName = fitWidth(UiFont.DISPLAY_BOLD, titleName, Math.max(24.0F, contentW - switchW - 8.0F), nameSize);
        UiFont.DISPLAY_BOLD.draw(fittedName, contentX, originY + localY, nameSize, primary);
        float toggleAnim = animations.transitionFloat(ANIM_PREFIX + "settings:toggle:" + selected.getName(),
                selected.isEnabled() ? 1.0F : 0.0F, 0.14F, Easing.EASE_OUT_CUBIC, selected.isEnabled() ? 1.0F : 0.0F).getValue();
        float headerSwitchX = contentX + contentW - switchW;
        float headerSwitchY = originY + localY + (UiFont.DISPLAY_BOLD.getLineHeight(nameSize) - switchH) * 0.5F;
        drawSwitch(renderer, headerSwitchX, headerSwitchY, switchW, switchH, toggleAnim, 1.0F);
        addClippedHit(headerSwitchX - 3.0F, headerSwitchY - 3.0F, switchW + 6.0F, switchH + 6.0F,
                HitAction.SETTINGS_TOGGLE, selected, 0, viewportTop, viewportBottom);
        localY += UiFont.DISPLAY_BOLD.getLineHeight(nameSize) + 6.0F;

        float descSize = layout.compact ? 8.8F : 9.6F;
        List<String> descLines = wrapText(UiFont.BODY, selected.getDescription(), contentW, descSize);
        float descLineH = UiFont.BODY.getLineHeight(descSize);
        for (String lineText : descLines) {
            UiFont.BODY.draw(lineText, contentX, originY + localY, descSize, secondary);
            localY += descLineH;
        }
        localY += layout.compact ? 7.0F : 10.0F;
        renderer.drawLine(contentX, originY + localY, contentX + contentW, originY + localY, line, 1.0F);
        localY += layout.compact ? 9.0F : 12.0F;

        float labelSize = layout.compact ? 8.0F : 8.4F;
        UiFont.BODY_STRONG.draw("GENERAL", contentX, originY + localY, labelSize, secondary);
        localY += UiFont.BODY_STRONG.getLineHeight(labelSize) + 5.0F;
        float enabledRowH = layout.compact ? 18.0F : 20.0F;
        float enabledSize = layout.compact ? 9.0F : 9.6F;
        UiFont.BODY.draw("Enabled", contentX + 4.0F, originY + localY + (enabledRowH - UiFont.BODY.getLineHeight(enabledSize)) * 0.5F,
                enabledSize, primary);
        String enabledText = selected.isEnabled() ? "ON" : "OFF";
        float enabledW = UiFont.BODY_STRONG.width(enabledText, labelSize);
        UiFont.BODY_STRONG.draw(enabledText, contentX + contentW - enabledW - 4.0F,
                originY + localY + (enabledRowH - UiFont.BODY_STRONG.getLineHeight(labelSize)) * 0.5F,
                labelSize, selected.isEnabled() ? accent : fade(CyberPalette.TEXT_DIM, 1.0F));
        localY += enabledRowH + 4.0F;
        localY = drawKeybindControl(renderer, selected, contentX, originY + localY, contentW, localY, originY,
                mx, my, viewportTop, viewportBottom);
        localY += layout.compact ? 11.0F : 14.0F;

        List<Setting<?>> settings = selected.getSettings();
        UiFont.BODY_STRONG.draw(settings.isEmpty() ? "MISC" : "BEHAVIOR", contentX, originY + localY, labelSize, secondary);
        String count = Integer.toString(settings.size());
        float countW = UiFont.BODY_STRONG.width(count, labelSize);
        UiFont.BODY_STRONG.draw(count, contentX + contentW - countW, originY + localY, labelSize, accent);
        localY += UiFont.BODY_STRONG.getLineHeight(labelSize) + 6.0F;
        if (settings.isEmpty()) {
            UiFont.BODY.draw("No tunable parameters", contentX, originY + localY,
                    layout.compact ? 9.0F : 9.8F, fade(CyberPalette.TEXT_DIM, 1.0F));
            localY += 18.0F;
        } else {
            for (Setting<?> setting : settings) {
                if (setting instanceof BooleanSetting) {
                    localY = drawBooleanSetting(renderer, (BooleanSetting) setting, selected, contentX, originY,
                            contentW, localY, mx, my, viewportTop, viewportBottom);
                } else if (setting instanceof NumberSetting) {
                    localY = drawNumberSetting(renderer, (NumberSetting) setting, selected, contentX, originY,
                            contentW, localY, mx, my, viewportTop, viewportBottom);
                } else if (setting instanceof ModeSetting) {
                    localY = drawModeSetting(renderer, (ModeSetting) setting, selected, contentX, originY,
                            contentW, localY, mx, my, viewportTop, viewportBottom);
                } else if (setting instanceof ColorSetting) {
                    localY = drawColorSetting(renderer, (ColorSetting) setting, selected, contentX, originY,
                            contentW, localY, mx, my, viewportTop, viewportBottom);
                } else {
                    localY = drawGenericSetting(renderer, setting, contentX, originY, contentW, localY);
                }
            }
        }
        localY += layout.compact ? 8.0F : 12.0F;
        renderer.drawLine(contentX, originY + localY, contentX + contentW, originY + localY, line, 1.0F);
        localY += 7.0F;
        boolean resetHover = inside(mx, my, contentX, originY + localY, contentW, 20.0F);
        float resetAnim = motion("hover:settings:reset", resetHover ? 1.0F : 0.0F, 0.0F, 16.0F);
        UiFont.BODY_STRONG.draw("RESET SETTINGS", contentX + 4.0F, originY + localY + 4.0F, labelSize,
                RenderColor.lerp(secondary, accent, resetAnim));
        if (resetHover) {
            renderer.drawRect(contentX, originY + localY, 1.6F, 16.0F, accent);
        }
        addClippedHit(contentX, originY + localY, contentW, 20.0F, HitAction.RESET_MODULE, selected, 0,
                viewportTop, viewportBottom);
        localY += layout.compact ? 26.0F : 30.0F;
        RenderUtils.clearScissorRect();

        settingsMaxScroll = Math.max(0.0F, localY + topPad - h);
        settingsScroll.setTarget(clamp(settingsScroll.getTarget(), 0.0F, settingsMaxScroll));
        if (settingsScroll.get() > settingsMaxScroll + 0.01F && dragMode != DragMode.SETTINGS_SCROLLBAR) {
            settingsScroll.snap(settingsMaxScroll);
        }
        if (settingsMaxScroll > 0.01F) {
            float current = Math.min(settingsScroll.get(), settingsMaxScroll);
            float trackW = 2.0F;
            float trackX = x + w - trackW - 3.0F;
            float trackY = y + 8.0F;
            float trackH = Math.max(8.0F, h - 16.0F);
            float visibleFraction = Math.max(0.18F, h / (h + settingsMaxScroll));
            float thumbH = Math.max(22.0F, trackH * visibleFraction);
            float travel = Math.max(0.0F, trackH - thumbH);
            float thumbY = trackY + travel * (current / settingsMaxScroll);
            renderer.drawRect(trackX, trackY, trackW, trackH, line);
            renderer.drawRect(trackX, thumbY, trackW, thumbH,
                    dragMode == DragMode.SETTINGS_SCROLLBAR ? primary : accent);
            addScrollHit(trackX - 2.0F, thumbY, trackW + 4.0F, thumbH, HitAction.SETTINGS_SCROLLBAR,
                    trackY, trackH, settingsMaxScroll);
        }
        sectionFade = previousSectionFade;
        drawSettingsDropdown(renderer, selected, mx, my);
    }

    private void drawSettingsDropdown(RenderManager renderer, Module selected, float mx, float my) {
        float progress = clamp(dropdownOpenProgress, 0.0F, 1.0F);
        if (progress <= 0.005F) {
            return;
        }
        List<Module> visible = state.getVisibleModules();
        int count = Math.min(visible.size(), MAX_DROPDOWN_ITEMS);
        if (count == 0) {
            return;
        }
        float rowH = layout.compact ? 17.0F : 20.0F;
        float fullHeight = count * rowH + 4.0F;
        float listX = dropdownButtonX;
        float listY = dropdownButtonY + dropdownButtonH + 2.0F;
        float listW = dropdownButtonW;
        if (listY >= layout.colY + layout.colH) {
            listY = Math.max(layout.colY, dropdownButtonY - fullHeight - 2.0F);
        }
        float listH = fullHeight * progress;
        renderer.drawRect(listX, listY, listW, fullHeight, fade(RenderColor.rgba(27, 29, 33, 252), progress));
        renderer.drawOutline(listX, listY, listW, fullHeight, fade(CyberPalette.PANEL_BORDER, progress), 1.0F);
        RenderUtils.setScissorRect(listX + 1.0F, listY, listW - 2.0F, Math.max(0.0F, listH),
                layout.guiScale, mc.displayWidth, mc.displayHeight);
        float contentShift = (1.0F - progress) * 5.0F;
        float previousFade = sectionFade;
        sectionFade = previousFade * (0.3F + 0.7F * progress);
        try {
            for (int index = 0; index < count; index++) {
                Module module = visible.get(index);
                float itemY = listY + 2.0F + index * rowH - contentShift;
                boolean current = module == selected;
                boolean hovered = dropdownOpen && progress > 0.6F
                        && inside(mx, my, listX + 3.0F, itemY, listW - 6.0F, rowH);
                if (current || hovered) {
                    renderer.drawRect(listX + 3.0F, itemY, listW - 6.0F, rowH,
                            fade(RenderColor.rgba(241, 242, 244, hovered ? 18 : 10), 1.0F));
                }
                if (current) {
                    renderer.drawRect(listX + 3.0F, itemY, 2.0F, rowH, fade(CyberPalette.CYAN, 1.0F));
                }
                float textSize = layout.compact ? 9.4F : 10.4F;
                String text = fitWidth(UiFont.BODY_STRONG, module.getName(), listW - 20.0F, textSize);
                float lineH = UiFont.BODY_STRONG.getLineHeight(textSize);
                UiFont.BODY_STRONG.draw(text, listX + 9.0F, itemY + (rowH - lineH) * 0.5F, textSize,
                        current ? fade(CyberPalette.CYAN, 1.0F) : fade(CyberPalette.TEXT_PRIMARY, hovered ? 1.0F : 0.86F));
                if (dropdownOpen && progress > 0.6F) {
                    addHit(listX + 3.0F, itemY, listW - 6.0F, rowH, HitAction.DROPDOWN_ITEM, module, 0);
                }
            }
        } finally {
            sectionFade = previousFade;
            RenderUtils.clearScissorRect();
        }
    }

    private void drawSettingsEmptyState(RenderManager renderer, float x, float y, float w, float h) {
        float size = layout.compact ? 9.5F : 10.5F;
        String title = "SETTINGS";
        float tw = UiFont.BODY_STRONG.width(title, size);
        float centerY = y + h * 0.4F;
        UiFont.BODY_STRONG.draw(title, x + (w - tw) * 0.5F, centerY, size,
                fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        String message = "Select a module to configure it";
        float ms = layout.compact ? 8.6F : 9.2F;
        List<String> lines = wrapText(UiFont.BODY, message, Math.max(30.0F, w - 24.0F), ms);
        float my = centerY + size + 8.0F;
        float lineH = UiFont.BODY.getLineHeight(ms);
        for (String line : lines) {
            float lw = UiFont.BODY.width(line, ms);
            UiFont.BODY.draw(line, x + (w - lw) * 0.5F, my, ms, fade(CyberPalette.TEXT_DIM, 1.0F));
            my += lineH;
        }
        float lineW = Math.min(56.0F, w * 0.36F);
        renderer.drawLine(x + (w - lineW) * 0.5F, centerY - 9.0F, x + (w + lineW) * 0.5F, centerY - 9.0F,
                fade(CyberPalette.CYAN, 0.85F), 1.0F);
    }

    private float drawKeybindControl(RenderManager renderer, Module module, float x, float y, float w,
                                     float localY, float originY, float mx, float my,
                                     float viewportTop, float viewportBottom) {
        float height = layout.compact ? 29.0F : 36.0F;
        boolean capturing = keybindModule == module;
        boolean hovered = inside(mx, my, x, y, w, height);
        float hover = motion("hover:keybind:" + module.getName(), hovered ? 1.0F : 0.0F, 0.0F, 15.0F);
        renderer.drawRect(x, y, w, height, fade(RenderColor.rgba(27, 29, 33, capturing ? 235 : 190), 1.0F));
        RenderColor border = RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F),
                fade(CyberPalette.CYAN, 1.0F), Math.max(hover * 0.55F, capturing ? 1.0F : 0.0F));
        renderer.drawOutline(x, y, w, height, border, capturing ? 1.3F : 1.0F);
        float size = layout.compact ? 10.0F : 11.5F;
        float lineH = UiFont.BODY_STRONG.getLineHeight(size);
        addClippedHit(x, y, w, height, HitAction.KEYBIND, module, 0, viewportTop, viewportBottom);
        float labelSize = layout.compact ? 8.2F : 8.8F;
        UiFont.BODY.draw("KEYBIND", x + 8.0F, y + (height - UiFont.BODY.getLineHeight(labelSize)) * 0.5F,
                labelSize, fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        if (capturing) {
            boolean pulse = (long) (elapsedSeconds * 3.0F) % 2L == 0L;
            String prompt = "PRESS A KEY";
            float pw = UiFont.BODY_STRONG.width(prompt, size);
            UiFont.BODY_STRONG.draw(prompt, x + w - pw - 9.0F, y + (height - lineH) * 0.5F, size,
                    fade(CyberPalette.CYAN, pulse ? 1.0F : 0.66F));
        } else {
            String key = module.getKeybind().isBound()
                    ? module.getKeybind().getDisplayName().toUpperCase(Locale.ROOT) : "NONE";
            float keySize = layout.compact ? 10.0F : 11.5F;
            float clearSpace = module.getKeybind().isBound() ? (layout.compact ? 18.0F : 21.0F) : 0.0F;
            float avail = Math.max(20.0F, w - 58.0F - clearSpace);
            float keyW = UiFont.BODY_STRONG.width(key, keySize);
            if (keyW > avail) {
                key = fitWidth(UiFont.BODY_STRONG, key, avail, keySize);
                keyW = UiFont.BODY_STRONG.width(key, keySize);
            }
            UiFont.BODY_STRONG.draw(key, x + w - 9.0F - clearSpace - keyW, y + (height - lineH) * 0.5F,
                    keySize, module.getKeybind().isBound() ? fade(CyberPalette.CYAN, 1.0F) : fade(CyberPalette.TEXT_DIM, 1.0F));
            if (module.getKeybind().isBound()) {
                float clearW = layout.compact ? 14.0F : 16.0F;
                float clearH = layout.compact ? 14.0F : 16.0F;
                float clearX = x + w - 6.0F - clearW;
                float clearY = y + (height - clearH) * 0.5F;
                boolean ch = inside(mx, my, clearX, clearY, clearW, clearH);
                float ca = motion("hover:keyclear:" + module.getName(), ch ? 1.0F : 0.0F, 0.0F, 18.0F);
                renderer.drawOutline(clearX, clearY, clearW, clearH,
                        RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F), fade(CyberPalette.DANGER, 1.0F), ca), 1.0F);
                String xGlyph = "x";
                float xs = layout.compact ? 8.6F : 9.4F;
                float xw = UiFont.BODY_STRONG.width(xGlyph, xs);
                UiFont.BODY_STRONG.draw(xGlyph, clearX + (clearW - xw) * 0.5F,
                        clearY + (clearH - UiFont.BODY_STRONG.getLineHeight(xs)) * 0.5F, xs, fade(CyberPalette.DANGER, 1.0F));
                addClippedHit(clearX, clearY, clearW, clearH, HitAction.KEYBIND_CLEAR, module, 0,
                        viewportTop, viewportBottom);
            }
        }
        return localY + height;
    }

    private float drawBooleanSetting(RenderManager renderer, BooleanSetting setting, Module module,
                                     float x, float originY, float w, float localY, float mx, float my,
                                     float viewportTop, float viewportBottom) {
        float y = originY + localY;
        float height = layout.compact ? 24.0F : 28.0F;
        boolean hovered = inside(mx, my, x, y, w, height);
        float hover = motion("hover:bool:" + module.getName() + ":" + setting.getName(), hovered ? 1.0F : 0.0F, 0.0F, 16.0F);
        if (hover > 0.01F) {
            renderer.drawRect(x, y, w, height, fade(RenderColor.rgba(241, 242, 244, 8), hover));
            renderer.drawRect(x, y, 1.5F, height, fade(CyberPalette.CYAN, hover * 0.8F));
        }
        float pad = 6.0F;
        float switchW = layout.compact ? 26.0F : 30.0F;
        float switchH = layout.compact ? 13.0F : 14.0F;
        float size = layout.compact ? 9.0F : 9.6F;
        String label = fitWidth(UiFont.BODY, setting.getName(), Math.max(18.0F, w - pad * 2.0F - switchW - 7.0F), size);
        UiFont.BODY.draw(label, x + pad, y + (height - UiFont.BODY.getLineHeight(size)) * 0.5F, size,
                fade(CyberPalette.TEXT_PRIMARY, 0.94F));
        float on = animations.transitionFloat(ANIM_PREFIX + "toggle:bool:" + module.getName() + ":" + setting.getName(),
                setting.getValue().booleanValue() ? 1.0F : 0.0F, 0.14F, Easing.EASE_OUT_CUBIC,
                setting.getValue().booleanValue() ? 1.0F : 0.0F).getValue();
        drawSwitch(renderer, x + w - pad - switchW - 2.0F, y + (height - switchH) * 0.5F, switchW, switchH, on, 1.0F);
        renderer.drawLine(x, y + height, x + w, y + height, fade(CyberPalette.PANEL_BORDER, 0.55F), 1.0F);
        addClippedHit(x, y, w, height, HitAction.BOOLEAN, setting, 0, viewportTop, viewportBottom);
        return localY + height + (layout.compact ? 3.0F : 5.0F);
    }

    private float drawNumberSetting(RenderManager renderer, NumberSetting setting, Module module,
                                    float x, float originY, float w, float localY, float mx, float my,
                                    float viewportTop, float viewportBottom) {
        float y = originY + localY;
        float height = layout.compact ? 34.0F : 39.0F;
        float actual = clamp((float) ((setting.getValue().doubleValue() - setting.getMin()) / Math.max(0.000001D, setting.getMax() - setting.getMin())), 0.0F, 1.0F);
        float pad = 6.0F;
        float trackW = Math.max(12.0F, w - pad * 2.0F);
        float trackX = x + pad;
        float trackY = y + height - (layout.compact ? 11.0F : 12.0F);
        boolean hovered = inside(mx, my, x, y, w, height);
        float hover = motion("hover:number:" + module.getName() + ":" + setting.getName(), hovered ? 1.0F : 0.0F, 0.0F, 17.0F);
        if (hover > 0.01F) {
            renderer.drawRect(x, y, w, height, fade(RenderColor.rgba(241, 242, 244, 8), hover));
            renderer.drawRect(x, y, 1.5F, height, fade(CyberPalette.CYAN, hover * 0.8F));
        }
        float labelSize = layout.compact ? 9.0F : 9.6F;
        String valueText = formatNumber(setting.getValue().doubleValue());
        float valueSize = layout.compact ? 8.8F : 9.2F;
        float valueW = UiFont.BODY_STRONG.width(valueText, valueSize);
        String label = fitWidth(UiFont.BODY, setting.getName(), Math.max(18.0F, w - pad * 2.0F - valueW - 8.0F), labelSize);
        UiFont.BODY.draw(label, x + pad, y + (layout.compact ? 6.0F : 7.0F), labelSize, fade(CyberPalette.TEXT_PRIMARY, 0.94F));
        UiFont.BODY_STRONG.draw(valueText, x + w - pad - valueW, y + (layout.compact ? 6.5F : 7.5F), valueSize,
                fade(CyberPalette.CYAN, 1.0F));
        float on = motion("slider:number:" + module.getName() + ":" + setting.getName(), actual, actual, 16.0F);
        renderer.drawLine(trackX, trackY, trackX + trackW, trackY, fade(CyberPalette.PANEL_BORDER, 1.0F), 1.0F);
        if (on > 0.002F) {
            renderer.drawLine(trackX, trackY, trackX + trackW * on, trackY, fade(CyberPalette.CYAN, 1.0F), 2.0F);
        }
        float knobX = trackX + trackW * on;
        renderer.drawRect(knobX - 2.0F, trackY - 4.0F, 4.0F, 8.0F, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        addClippedHit(trackX, y + 8.0F, trackW, height - 8.0F, HitAction.NUMBER_SLIDER, setting, 0,
                viewportTop, viewportBottom);
        renderer.drawLine(x, y + height, x + w, y + height, fade(CyberPalette.PANEL_BORDER, 0.55F), 1.0F);
        return localY + height + (layout.compact ? 3.0F : 4.0F);
    }

    private float drawModeSetting(RenderManager renderer, ModeSetting setting, Module module,
                                  float x, float originY, float w, float localY, float mx, float my,
                                  float viewportTop, float viewportBottom) {
        float pad = layout.compact ? 9.0F : 13.0F;
        float labelSize = layout.compact ? 10.0F : 11.3F;
        float labelLine = UiFont.BODY.getLineHeight(labelSize);
        float avail = Math.max(24.0F, w - pad * 2.0F);
        float chipSize = layout.compact ? (w < 160.0F ? 8.8F : 9.5F) : 10.3F;
        float chipTextH = UiFont.BODY_STRONG.getLineHeight(chipSize);
        float chipH = layout.compact ? 21.0F : 24.0F;
        float chipGap = layout.compact ? 4.0F : 6.0F;
        float chipPadX = layout.compact ? 8.0F : 11.0F;
        List<String> modes = setting.getModes();
        List<float[]> chips = new ArrayList<float[]>();
        float lineX = 0.0F;
        float chipsY = 0.0F;
        for (int index = 0; index < modes.size(); index++) {
            String text = fitWidth(UiFont.BODY_STRONG, modes.get(index), Math.max(16.0F, avail - chipPadX * 2.0F), chipSize);
            float chipW = Math.min(avail, Math.max(chipH, UiFont.BODY_STRONG.width(text, chipSize) + chipPadX * 2.0F));
            if (lineX > 0.0F && lineX + chipW > avail) {
                lineX = 0.0F;
                chipsY += chipH + chipGap;
            }
            chips.add(new float[]{lineX, chipsY, chipW});
            lineX += chipW + chipGap;
        }
        float chipsH = chipsY + chipH;
        float height = pad + labelLine + (layout.compact ? 6.0F : 8.0F) + chipsH + pad;
        float y = originY + localY;
        String current = setting.getValue();
        float valueSize = layout.compact ? 8.7F : 9.7F;
        float valueW = UiFont.BODY_STRONG.width(current, valueSize);
        float labelMax = Math.max(20.0F, avail - valueW - 9.0F);
        String label = fitWidth(UiFont.BODY, setting.getName(), labelMax, labelSize);
        UiFont.BODY.draw(label, x + pad, y + pad, labelSize, fade(CyberPalette.TEXT_PRIMARY, 0.94F));
        UiFont.BODY_STRONG.draw(current, x + w - pad - valueW, y + pad + 1.0F, valueSize, fade(CyberPalette.VIOLET, 1.0F));
        float rowBase = y + pad + labelLine + (layout.compact ? 6.0F : 8.0F);
        for (int index = 0; index < modes.size(); index++) {
            String mode = modes.get(index);
            float[] chip = chips.get(index);
            float cx = x + pad + chip[0];
            float cy = rowBase + chip[1];
            float cw = chip[2];
            boolean selected = mode.equals(current);
            boolean hov = inside(mx, my, cx, cy, cw, chipH);
            float hover = motion("hover:mode:" + module.getName() + ":" + setting.getName() + ":" + index,
                    hov ? 1.0F : 0.0F, 0.0F, 17.0F);
            float sel = animations.transitionFloat(ANIM_PREFIX + "mode:selected:" + module.getName() + ":" + setting.getName() + ":" + index,
                    selected ? 1.0F : 0.0F, 0.18F, Easing.EASE_OUT_CUBIC, selected ? 1.0F : 0.0F).getValue();
            if (hover > 0.01F) {
                renderer.drawRect(cx, cy, cw, chipH, fade(RenderColor.rgba(241, 242, 244, 8), hover));
            }
            renderer.drawOutline(cx, cy, cw, chipH,
                    RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F), fade(CyberPalette.CYAN, 1.0F),
                            Math.max(sel * 0.75F, hover * 0.4F)), selected ? 1.25F : 1.0F);
            if (sel > 0.01F) {
                renderer.drawRect(cx, cy + chipH - 2.0F, cw * sel, 2.0F, fade(CyberPalette.CYAN, 1.0F));
            }
            String shown = fitWidth(UiFont.BODY_STRONG, mode, Math.max(12.0F, cw - 8.0F), chipSize);
            float tw = UiFont.BODY_STRONG.width(shown, chipSize);
            RenderColor text = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F),
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.max(sel, hover * 0.6F));
            UiFont.BODY_STRONG.draw(shown, cx + (cw - tw) * 0.5F, cy + (chipH - chipTextH) * 0.5F, chipSize, text);
            addClippedHit(cx, cy, cw, chipH, HitAction.MODE_OPTION, setting, index, viewportTop, viewportBottom);
        }
        renderer.drawLine(x, y + height, x + w, y + height, fade(CyberPalette.PANEL_BORDER, 0.55F), 1.0F);
        return localY + height + (layout.compact ? 4.0F : 6.0F);
    }

    private float drawColorSetting(RenderManager renderer, ColorSetting setting, Module module,
                                   float x, float originY, float w, float localY, float mx, float my,
                                   float viewportTop, float viewportBottom) {
        float pad = layout.compact ? 9.0F : 13.0F;
        float labelSize = layout.compact ? 10.0F : 11.3F;
        float labelLine = UiFont.BODY.getLineHeight(labelSize);
        float previewH = layout.compact ? 18.0F : 22.0F;
        float previewW = layout.compact ? 27.0F : 35.0F;
        float presetSize = layout.compact ? (w < 160.0F ? 12.0F : 14.0F) : 17.0F;
        float presetGap = layout.compact ? 4.0F : 6.0F;
        float rowH = layout.compact ? 18.0F : 21.0F;
        float height = pad + labelLine + (layout.compact ? 7.0F : 9.0F) + previewH
                + (layout.compact ? 7.0F : 10.0F) + rowH * 4.0F + pad;
        float y = originY + localY;
        ColorState cs = colorState(setting);
        RenderColor color = setting.getValue();
        String hex = String.format(Locale.ROOT, "#%02X%02X%02X%02X",
                color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
        float hexSize = layout.compact ? 8.0F : 8.8F;
        float hexW = UiFont.BODY_STRONG.width(hex, hexSize);
        String label = fitWidth(UiFont.BODY, setting.getName(), Math.max(18.0F, w - pad * 2.0F - hexW - 8.0F), labelSize);
        UiFont.BODY.draw(label, x + pad, y + pad, labelSize, fade(CyberPalette.TEXT_PRIMARY, 0.94F));
        UiFont.BODY_STRONG.draw(hex, x + w - pad - hexW, y + pad + 1.0F, hexSize, fade(CyberPalette.CYAN, 1.0F));

        float rowY = y + pad + labelLine + (layout.compact ? 7.0F : 9.0F);
        float previewX = x + pad;
        renderer.drawRect(previewX, rowY, previewW, previewH, fade(color, 1.0F));
        renderer.drawOutline(previewX, rowY, previewW, previewH, fade(CyberPalette.PANEL_BORDER, 1.0F), 1.0F);
        float presetsX = previewX + previewW + (layout.compact ? 7.0F : 10.0F);
        float presetsY = rowY + (previewH - presetSize) * 0.5F;
        for (int index = 0; index < COLOR_PRESETS.length; index++) {
            RenderColor preset = COLOR_PRESETS[index];
            float px = presetsX + index * (presetSize + presetGap);
            if (px + presetSize > x + w - pad + 0.5F) {
                break;
            }
            boolean same = preset.getRed() == color.getRed() && preset.getGreen() == color.getGreen() && preset.getBlue() == color.getBlue();
            boolean ph = inside(mx, my, px, presetsY, presetSize, presetSize);
            float hov = motion("hover:preset:" + module.getName() + ":" + setting.getName() + ":" + index,
                    ph ? 1.0F : 0.0F, 0.0F, 18.0F);
            renderer.drawRect(px, presetsY, presetSize, presetSize, fade(preset, 1.0F));
            renderer.drawOutline(px, presetsY, presetSize, presetSize,
                    same ? fade(CyberPalette.TEXT_PRIMARY, 1.0F)
                            : RenderColor.lerp(fade(CyberPalette.PANEL_BORDER, 1.0F), fade(CyberPalette.TEXT_SECONDARY, 1.0F), hov),
                    same ? 2.0F : 1.0F);
            addClippedHit(px - 1.0F, presetsY - 2.0F, presetSize + 3.0F, presetSize + 4.0F,
                    HitAction.COLOR_PRESET, setting, index, viewportTop, viewportBottom);
        }

        float sliderY = rowY + previewH + (layout.compact ? 7.0F : 10.0F);
        float labelW = layout.compact ? (w < 160.0F ? 30.0F : 36.0F) : 45.0F;
        float trackX = x + pad + labelW;
        float trackW = Math.max(10.0F, x + w - pad - trackX);
        String[] names = {"Hue", "Sat", "Val", "Alpha"};
        float[] fractions = {cs.hue / 360.0F, cs.saturation, cs.value, cs.alpha / 255.0F};
        float labelSmall = layout.compact ? 8.6F : 9.5F;
        for (int component = 0; component < 4; component++) {
            float sy = sliderY + component * rowH;
            float trackY = sy + (rowH - 4.0F) * 0.5F;
            boolean hov = inside(mx, my, trackX, sy, trackW, rowH);
            float hover = motion("hover:color:" + module.getName() + ":" + setting.getName() + ":" + component,
                    hov ? 1.0F : 0.0F, 0.0F, 19.0F);
            float anim = motion("color:" + module.getName() + ":" + setting.getName() + ":" + component,
                    clamp(fractions[component], 0.0F, 1.0F), clamp(fractions[component], 0.0F, 1.0F), 18.0F);
            UiFont.BODY.draw(names[component], x + pad, sy + (rowH - UiFont.BODY.getLineHeight(labelSmall)) * 0.5F,
                    labelSmall, RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 0.88F), fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.max(hover, anim * 0.4F)));
            drawColorTrack(renderer, component, cs, trackX, trackY, trackW);
            renderer.drawOutline(trackX, trackY, trackW, 4.0F, fade(CyberPalette.PANEL_BORDER, 0.7F), 1.0F);
            float knobX = trackX + trackW * anim;
            renderer.drawRect(knobX - 1.5F, trackY - 3.0F, 3.0F, 10.0F, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
            addClippedHit(trackX, sy, trackW, rowH, HitAction.COLOR_SLIDER, setting, component,
                    viewportTop, viewportBottom);
        }
        renderer.drawLine(x, y + height, x + w, y + height, fade(CyberPalette.PANEL_BORDER, 0.55F), 1.0F);
        return localY + height + (layout.compact ? 4.0F : 6.0F);
    }

    private void drawColorTrack(RenderManager renderer, int component, ColorState cs,
                                float x, float y, float w) {
        if (component == 0) {
            RenderColor[] stops = {
                    RenderColor.rgb(255, 0, 0), RenderColor.rgb(255, 255, 0), RenderColor.rgb(0, 255, 0),
                    RenderColor.rgb(0, 255, 255), RenderColor.rgb(0, 0, 255), RenderColor.rgb(255, 0, 255),
                    RenderColor.rgb(255, 0, 0)
            };
            float segment = w / 6.0F;
            for (int index = 0; index < 6; index++) {
                float sx = x + index * segment;
                float ew = index == 5 ? w - segment * 5 : segment + 0.15F;
                renderer.drawHorizontalGradient(sx, y, ew, 4.0F, fade(stops[index], 1.0F), fade(stops[index + 1], 1.0F));
            }
        } else if (component == 1) {
            RenderColor start = ColorMath.hsvToColor(cs.hue, 0.0F, cs.value, 255);
            RenderColor end = ColorMath.hsvToColor(cs.hue, 1.0F, cs.value, 255);
            renderer.drawHorizontalGradient(x, y, w, 4.0F, fade(start, 1.0F), fade(end, 1.0F));
        } else if (component == 2) {
            RenderColor end = ColorMath.hsvToColor(cs.hue, cs.saturation, 1.0F, 255);
            renderer.drawHorizontalGradient(x, y, w, 4.0F, fade(RenderColor.BLACK, 1.0F), fade(end, 1.0F));
        } else {
            RenderColor opaque = ColorMath.hsvToColor(cs.hue, cs.saturation, cs.value, 255);
            renderer.drawHorizontalGradient(x, y, w, 4.0F, fade(opaque.withAlpha(0), 1.0F), fade(opaque, 1.0F));
        }
    }

    private float drawGenericSetting(RenderManager renderer, Setting<?> setting,
                                     float x, float originY, float w, float localY) {
        float y = originY + localY;
        float height = layout.compact ? 24.0F : 28.0F;
        float size = layout.compact ? 9.0F : 9.6F;
        String label = fitWidth(UiFont.BODY, setting.getName(), w - 12.0F, size);
        UiFont.BODY.draw(label, x + 6.0F, y + (height - UiFont.BODY.getLineHeight(size)) * 0.5F, size,
                fade(CyberPalette.TEXT_SECONDARY, 1.0F));
        renderer.drawLine(x, y + height, x + w, y + height, fade(CyberPalette.PANEL_BORDER, 0.55F), 1.0F);
        return localY + height + 2.0F;
    }

    private void drawDivider(RenderManager renderer, float x, float y, float width, RenderColor accent) {
        renderer.drawLine(x, y, x + width, y, fade(CyberPalette.PANEL_BORDER, 1.0F), 1.0F);
    }

    // ---------------------------------------------------------------------
    // Input
    // ---------------------------------------------------------------------

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        pointerX = mouseX;
        pointerY = mouseY;
        if (closing || mouseButton != 0 || openingBlocked()) {
            return;
        }
        if (keybindModule != null) {
            keybindModule = null;
            return;
        }
        HitRegion hit = findHit(mouseX, mouseY);
        if (hit == null) {
            searchFocused = false;
            dropdownOpen = false;
            return;
        }
        if (hit.action == HitAction.CLOSE) {
            beginClose();
            return;
        }
        if (hit.action == HitAction.MINIMIZE) {
            minimized = !minimized;
            searchFocused = false;
            dropdownOpen = false;
            keybindModule = null;
            return;
        }
        if (hit.action == HitAction.DROPDOWN_TOGGLE) {
            dropdownOpen = !dropdownOpen;
            keybindModule = null;
            return;
        }
        if (hit.action == HitAction.DROPDOWN_ITEM) {
            state.selectModule((Module) hit.target);
            dropdownOpen = false;
            settingsScroll.snap(0.0F);
            keybindModule = null;
            return;
        }
        dropdownOpen = false;
        switch (hit.action) {
            case SEARCH:
                searchFocused = true;
                break;
            case SEARCH_CLEAR:
                state.clearSearch();
                searchFocused = true;
                listScroll.snap(0.0F);
                break;
            case CATEGORY:
                state.selectCategory((ModuleCategory) hit.target);
                searchFocused = false;
                listScroll.snap(0.0F);
                settingsScroll.snap(0.0F);
                break;
            case MODULE_ROW:
                Module module = (Module) hit.target;
                state.selectModule(module);
                moduleManager.toggleModule(module);
                break;
            case SETTINGS_TOGGLE:
                moduleManager.toggleModule((Module) hit.target);
                break;
            case KEYBIND:
                keybindModule = (Module) hit.target;
                searchFocused = false;
                break;
            case KEYBIND_CLEAR:
                ((Module) hit.target).setKeybind(new Keybind(Keyboard.KEY_NONE));
                keybindModule = null;
                break;
            case RESET_MODULE:
                Module resetTarget = (Module) hit.target;
                for (Setting<?> setting : resetTarget.getSettings()) {
                    setting.reset();
                }
                resetTarget.setKeybind(new Keybind(resetTarget.getDefaultKeyCode()));
                break;
            case BOOLEAN:
                ((BooleanSetting) hit.target).toggle();
                break;
            case MODE_OPTION:
                ModeSetting modeSetting = (ModeSetting) hit.target;
                modeSetting.setValue(modeSetting.getModes().get(hit.index));
                break;
            case NUMBER_SLIDER:
                dragMode = DragMode.NUMBER;
                activeDrag = hit;
                updateNumberDrag((NumberSetting) hit.target, hit, mouseX);
                break;
            case COLOR_SLIDER:
                dragMode = DragMode.COLOR;
                activeDrag = hit;
                updateColorDrag((ColorSetting) hit.target, hit.index, hit, mouseX);
                break;
            case COLOR_PRESET:
                ColorSetting colorSetting = (ColorSetting) hit.target;
                RenderColor preset = COLOR_PRESETS[hit.index];
                colorSetting.setValue(preset);
                colorState(colorSetting).setFrom(preset);
                break;
            case LIST_SCROLLBAR:
                dragMode = DragMode.LIST_SCROLLBAR;
                activeDrag = hit;
                scrollGrabOffset = mouseY - hit.y;
                break;
            case SETTINGS_SCROLLBAR:
                dragMode = DragMode.SETTINGS_SCROLLBAR;
                activeDrag = hit;
                scrollGrabOffset = mouseY - hit.y;
                break;
            default:
                break;
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state == 0) {
            dragMode = DragMode.NONE;
            activeDrag = null;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        pointerX = mouseX;
        pointerY = mouseY;
        if (closing || clickedMouseButton != 0 || dragMode == DragMode.NONE || activeDrag == null) {
            return;
        }
        if (dragMode == DragMode.NUMBER) {
            updateNumberDrag((NumberSetting) activeDrag.target, activeDrag, mouseX);
        } else if (dragMode == DragMode.COLOR) {
            updateColorDrag((ColorSetting) activeDrag.target, activeDrag.index, activeDrag, mouseX);
        } else if (dragMode == DragMode.LIST_SCROLLBAR) {
            listScroll.snap(scrollFromThumb(activeDrag, mouseY - scrollGrabOffset));
        } else if (dragMode == DragMode.SETTINGS_SCROLLBAR) {
            settingsScroll.snap(scrollFromThumb(activeDrag, mouseY - scrollGrabOffset));
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && !closing && mc != null && mc.displayWidth > 0 && mc.displayHeight > 0) {
            int scaledX = Mouse.getEventX() * width / mc.displayWidth;
            int scaledY = height - Mouse.getEventY() * height / mc.displayHeight - 1;
            handleScroll(scaledX, scaledY, wheel);
        }
        super.handleMouseInput();
    }

    private void handleScroll(float mx, float my, int wheel) {
        if (openingBlocked() || minimized) {
            return;
        }
        float notches = wheel / 120.0F;
        if (Math.abs(notches) < 0.05F) {
            notches = Math.signum(wheel);
        }
        float amount = notches * (layout.compact ? 30.0F : 42.0F);
        float searchH = layout.compact ? 27.0F : 34.0F;
        float searchY = layout.colY + (layout.compact ? 42.0F : 58.0F);
        float listY = searchY + searchH + (layout.compact ? 9.0F : 13.0F);
        if (inside(mx, my, layout.midX, listY, layout.midW, Math.max(0.0F, layout.colY + layout.colH - listY))) {
            listScroll.setTarget(clamp(listScroll.getTarget() - amount, 0.0F, listMaxScroll));
        } else if (inside(mx, my, layout.rightX, layout.colY, layout.rightW, layout.colH)) {
            settingsScroll.setTarget(clamp(settingsScroll.getTarget() - amount, 0.0F, settingsMaxScroll));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (closing) {
            return;
        }
        if (keybindModule != null) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                keybindModule = null;
            } else if (keyCode == Keyboard.KEY_DELETE || keyCode == Keyboard.KEY_BACK) {
                keybindModule.setKeybind(new Keybind(Keyboard.KEY_NONE));
                keybindModule = null;
            } else if (keyCode >= 0) {
                keybindModule.getKeybind().setKeyCode(keyCode);
                keybindModule = null;
            }
            return;
        }
        if (dropdownOpen && keyCode == Keyboard.KEY_ESCAPE) {
            dropdownOpen = false;
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == TOGGLE_KEY) {
            beginClose();
            return;
        }
        if (searchFocused) {
            if (keyCode == Keyboard.KEY_BACK) {
                state.backspaceSearch();
                listScroll.snap(0.0F);
            } else if (keyCode == Keyboard.KEY_DELETE) {
                state.clearSearch();
                listScroll.snap(0.0F);
            } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                searchFocused = false;
            } else if (keyCode == Keyboard.KEY_V && isCtrlKeyDown()) {
                String clipboard = GuiScreen.getClipboardString();
                if (clipboard != null) {
                    state.setSearchQuery(state.getSearchQuery() + clipboard);
                    listScroll.snap(0.0F);
                }
            } else if (typedChar >= 32 && typedChar <= 126 && !isCtrlKeyDown()) {
                state.appendSearchCharacter(typedChar);
                listScroll.snap(0.0F);
            }
            return;
        }
        if (typedChar >= 32 && typedChar <= 126 && !isCtrlKeyDown()) {
            searchFocused = true;
            state.appendSearchCharacter(typedChar);
            listScroll.snap(0.0F);
        } else if (keyCode == Keyboard.KEY_DOWN) {
            state.moveSelection(1);
            settingsScroll.snap(0.0F);
        } else if (keyCode == Keyboard.KEY_UP) {
            state.moveSelection(-1);
            settingsScroll.snap(0.0F);
        } else if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            Module selected = state.getSelectedModule();
            if (selected != null) {
                moduleManager.toggleModule(selected);
            }
        }
    }

    private void beginClose() {
        if (closing) {
            return;
        }
        closing = true;
        closeDispatched = false;
        closeCompleted = false;
        dropdownOpen = false;
        float currentOpacity = Math.max(0.0F, animations.getOpacity(ANIM_PREFIX + "open:opacity", frameOpacity));
        float currentScale = animations.getFloat(ANIM_PREFIX + "open:scale", 1.0F);
        float currentSlide = animations.getPositionY(ANIM_PREFIX + "open:slide", 0.0F);
        animations.animateOpacity(ANIM_PREFIX + "close:opacity", currentOpacity, 0.0F,
                CLOSE_SECONDS, Easing.EASE_IN_QUAD, new Runnable() {
                    @Override
                    public void run() {
                        closeCompleted = true;
                    }
                });
        animations.animateFloat(ANIM_PREFIX + "close:scale", currentScale,
                Math.min(currentScale, 1.0F) * CLOSE_SCALE_TO, CLOSE_SECONDS, Easing.EASE_IN_QUAD);
        animations.animatePosition(ANIM_PREFIX + "close:slide", 0.0F, currentSlide, 0.0F,
                currentSlide + CLOSE_SLIDE_DISTANCE, CLOSE_SECONDS, Easing.EASE_IN_QUAD);
        dragMode = DragMode.NONE;
        activeDrag = null;
        keybindModule = null;
        searchFocused = false;
    }

    private boolean openingBlocked() {
        if (closing) {
            return true;
        }
        return animations.getOpacity(ANIM_PREFIX + "open:opacity", frameOpacity) < 0.55F;
    }

    private void updateNumberDrag(NumberSetting setting, HitRegion region, float mouseX) {
        float ratio = clamp((mouseX - region.x) / Math.max(1.0F, region.w), 0.0F, 1.0F);
        double raw = setting.getMin() + ratio * (setting.getMax() - setting.getMin());
        double step = setting.getStep();
        double snapped = setting.getMin() + Math.round((raw - setting.getMin()) / step) * step;
        double value = Math.max(setting.getMin(), Math.min(setting.getMax(), snapped));
        setting.setValue(Double.valueOf(value));
    }

    private void updateColorDrag(ColorSetting setting, int component, HitRegion region, float mouseX) {
        float fraction = clamp((mouseX - region.x) / Math.max(1.0F, region.w), 0.0F, 1.0F);
        ColorState cs = colorState(setting);
        if (component == 0) {
            cs.hue = fraction * 360.0F;
        } else if (component == 1) {
            cs.saturation = fraction;
        } else if (component == 2) {
            cs.value = fraction;
        } else {
            cs.alpha = Math.round(fraction * 255.0F);
        }
        RenderColor updated = ColorMath.hsvToColor(cs.hue, cs.saturation, cs.value, cs.alpha);
        cs.last = updated;
        setting.setValue(updated);
    }

    private float scrollFromThumb(HitRegion thumb, float desiredThumbY) {
        float travel = Math.max(0.001F, thumb.trackHeight - thumb.h);
        float ratio = clamp((desiredThumbY - thumb.trackTop) / travel, 0.0F, 1.0F);
        return ratio * thumb.aux;
    }

    private ColorState colorState(ColorSetting setting) {
        ColorState cs = colorStates.get(setting);
        if (cs == null) {
            cs = new ColorState();
            cs.setFrom(setting.getValue());
            colorStates.put(setting, cs);
        } else if (!setting.getValue().equals(cs.last)) {
            cs.setFrom(setting.getValue());
        }
        return cs;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private RenderColor fade(RenderColor color, float strength) {
        return color.multiplyAlpha(clamp(strength * frameOpacity * sectionFade, 0.0F, 1.0F));
    }

    private float motion(String key, float target, float initial, float speed) {
        SmoothValue value = motions.get(key);
        if (value == null) {
            value = new SmoothValue(initial, speed);
            motions.put(key, value);
        }
        value.setTarget(target);
        return value.update(frameDelta);
    }

    private void addHit(float x, float y, float w, float h, HitAction action, Object target, int index) {
        hits.add(new HitRegion(x, y, w, h, action, target, index));
    }

    private void addClippedHit(float x, float y, float w, float h, HitAction action, Object target, int index,
                               float clipTop, float clipBottom) {
        float top = Math.max(y, clipTop);
        float bottom = Math.min(y + h, clipBottom);
        if (bottom > top) {
            hits.add(new HitRegion(x, top, w, bottom - top, action, target, index));
        }
    }

    private void addScrollHit(float x, float y, float w, float h, HitAction action,
                              float trackTop, float trackHeight, float maxScroll) {
        HitRegion region = new HitRegion(x, y, w, h, action, null, 0);
        region.trackTop = trackTop;
        region.trackHeight = trackHeight;
        region.aux = maxScroll;
        hits.add(region);
    }

    private HitRegion findHit(float x, float y) {
        for (int index = hits.size() - 1; index >= 0; index--) {
            HitRegion hit = hits.get(index);
            if (hit.contains(x, y)) {
                return hit;
            }
        }
        return null;
    }

    private static boolean inside(float px, float py, float x, float y, float w, float h) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String formatNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001D) {
            return Long.toString(Math.round(value));
        }
        String text = String.format(Locale.ROOT, "%.2f", value);
        while (text.endsWith("0")) {
            text = text.substring(0, text.length() - 1);
        }
        if (text.endsWith(".")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }

    private String fitWidth(UiFont font, String text, float maxWidth, float size) {
        if (font.width(text, size) <= maxWidth) {
            return text;
        }
        String ellipsis = "..";
        float available = Math.max(0.0F, maxWidth - font.width(ellipsis, size));
        textScratch.setLength(0);
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index);
            if (font.width(textScratch.toString() + c, size) > available) {
                break;
            }
            textScratch.append(c);
        }
        return textScratch.toString() + ellipsis;
    }

    private List<String> wrapText(UiFont font, String text, float maxWidth, float size) {
        List<String> lines = new ArrayList<String>();
        if (text == null || text.isEmpty()) {
            return lines;
        }
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (font.width(candidate, size) <= maxWidth || line.length() == 0) {
                if (font.width(candidate, size) > maxWidth) {
                    lines.add(fitWidth(font, candidate, maxWidth, size));
                    line.setLength(0);
                } else {
                    line.setLength(0);
                    line.append(candidate);
                }
            } else {
                lines.add(line.toString());
                line.setLength(0);
                if (font.width(word, size) > maxWidth) {
                    lines.add(fitWidth(font, word, maxWidth, size));
                } else {
                    line.append(word);
                }
            }
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }

    // ---------------------------------------------------------------------
    // Small value types
    // ---------------------------------------------------------------------

    private enum DragMode {
        NONE,
        NUMBER,
        COLOR,
        LIST_SCROLLBAR,
        SETTINGS_SCROLLBAR
    }

    private enum HitAction {
        SEARCH,
        SEARCH_CLEAR,
        CATEGORY,
        MODULE_ROW,
        SETTINGS_TOGGLE,
        DROPDOWN_TOGGLE,
        DROPDOWN_ITEM,
        KEYBIND,
        KEYBIND_CLEAR,
        BOOLEAN,
        NUMBER_SLIDER,
        MODE_OPTION,
        COLOR_SLIDER,
        COLOR_PRESET,
        LIST_SCROLLBAR,
        SETTINGS_SCROLLBAR,
        CLOSE,
        MINIMIZE,
        RESET_MODULE
    }

    private static final class HitRegion {
        private final float x;
        private final float y;
        private final float w;
        private final float h;
        private final HitAction action;
        private final Object target;
        private final int index;
        private float trackTop;
        private float trackHeight;
        private float aux;

        private HitRegion(float x, float y, float w, float h, HitAction action, Object target, int index) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
            this.target = target;
            this.index = index;
        }

        private boolean contains(float px, float py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private static final class ColorState {
        private float hue;
        private float saturation;
        private float value;
        private int alpha;
        private RenderColor last;

        private void setFrom(RenderColor color) {
            float[] hsv = ColorMath.rgbToHsv(color);
            hue = hsv[0];
            saturation = hsv[1];
            value = hsv[2];
            alpha = color.getAlpha();
            last = color;
        }
    }

    private static final class Layout {
        private float panelX;
        private float panelY;
        private float panelW;
        private float panelH;
        private float radius;
        private float topBarH;
        private float sideX;
        private float sideW;
        private float midX;
        private float midW;
        private float rightX;
        private float rightW;
        private float colY;
        private float colH;
        private boolean compact;
        private int guiScale = 1;

        private void compute(int screenWidth, int screenHeight, float slide, boolean minimized) {
            int margin = screenWidth < 520 || screenHeight < 290 ? 8 : 16;
            float targetW = Math.min(screenWidth - margin * 2.0F, MAX_PANEL_WIDTH);
            float targetH = Math.min(screenHeight - margin * 2.0F, MAX_PANEL_HEIGHT);
            compact = targetW < 560.0F || targetH < 330.0F;
            topBarH = compact ? COMPACT_TOP_BAR_HEIGHT : TOP_BAR_HEIGHT;
            panelW = Math.max(0.0F, targetW);
            panelH = minimized ? topBarH : Math.max(topBarH, targetH);
            panelX = (screenWidth - panelW) * 0.5F;
            panelY = (screenHeight - panelH) * 0.5F + slide;
            radius = HybridPalette.CORNER_RADIUS;
            float gap = 0.0F;
            if (panelW < 420.0F) {
                sideW = clamp(panelW * 0.22F, 72.0F, 110.0F);
                midW = clamp(panelW * 0.32F, 106.0F, 168.0F);
            } else if (compact) {
                sideW = clamp(panelW * 0.225F, 100.0F, 135.0F);
                midW = clamp(panelW * 0.365F, 150.0F, 215.0F);
            } else {
                // At the 625px baseline this yields the specified 145 / 230 / 250 split.
                sideW = clamp(panelW * 0.232F, 145.0F, 145.0F);
                midW = clamp(panelW * 0.368F, 230.0F, 230.0F);
            }
            rightW = Math.max(40.0F, panelW - sideW - midW - gap * 2.0F);
            sideX = panelX;
            midX = sideX + sideW + gap;
            rightX = midX + midW + gap;
            colY = panelY + topBarH;
            colH = Math.max(0.0F, panelH - topBarH);
            guiScale = Math.max(1, guiScale);
        }
    }
}

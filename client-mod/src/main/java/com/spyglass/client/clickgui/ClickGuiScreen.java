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

    private static final float MAX_PANEL_WIDTH = 880.0F;
    private static final float MAX_PANEL_HEIGHT = 548.0F;
    private static final String ANIM_PREFIX = "clickgui:";
    private static final float OPEN_SECONDS = 0.36F;
    private static final float CLOSE_SECONDS = 0.17F;
    private static final float OPEN_SCALE_FROM = 0.94F;
    private static final float CLOSE_SCALE_TO = 0.97F;
    private static final float OPEN_SLIDE_FROM = 12.0F;
    private static final float CLOSE_SLIDE_DISTANCE = 8.0F;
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
        layout.compute(width, height, slide);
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
                drawSidebar(renderer, mouseX, mouseY);
                drawModuleColumn(renderer, mouseX, mouseY);
                drawSettingsColumn(renderer, mouseX, mouseY);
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
        renderer.drawGradient(0.0F, 0.0F, width, height,
                fade(RenderColor.rgba(2, 5, 14, 224), 1.0F),
                fade(RenderColor.rgba(8, 11, 28, 232), 1.0F));

        float pulse = 0.5F + 0.5F * (float) Math.sin(elapsedSeconds * 1.15F);
        float cyanSize = 330.0F + pulse * 22.0F;
        renderer.drawRoundedRect(layout.panelX - 110.0F, layout.panelY - 170.0F,
                cyanSize, cyanSize, cyanSize / 2.0F,
                fade(CyberPalette.CYAN.withAlpha(0.085F), 0.82F + pulse * 0.18F), 48);
        float violetSize = 360.0F + (1.0F - pulse) * 26.0F;
        renderer.drawRoundedRect(layout.panelX + layout.panelW - violetSize + 130.0F,
                layout.panelY + layout.panelH - violetSize + 150.0F,
                violetSize, violetSize, violetSize / 2.0F,
                fade(CyberPalette.VIOLET.withAlpha(0.095F), 0.82F + (1.0F - pulse) * 0.18F), 48);
        float magentaSize = 188.0F;
        renderer.drawRoundedRect(layout.panelX + layout.panelW * 0.52F,
                layout.panelY - magentaSize * 0.72F, magentaSize, magentaSize, magentaSize / 2.0F,
                fade(CyberPalette.MAGENTA.withAlpha(0.055F), 1.0F), 48);
    }

    private void drawWindow(RenderManager renderer) {
        float x = layout.panelX;
        float y = layout.panelY;
        float w = layout.panelW;
        float h = layout.panelH;
        float r = layout.radius;
        renderer.drawRoundedRect(x - 9.0F, y + 10.0F, w + 18.0F, h + 18.0F, r + 10.0F,
                fade(RenderColor.BLACK, 0.22F));
        renderer.drawRoundedRect(x - 4.0F, y + 6.0F, w + 8.0F, h + 8.0F, r + 5.0F,
                fade(RenderColor.BLACK, 0.34F));
        renderer.drawRoundedRect(x - 2.0F, y - 2.0F, w + 4.0F, h + 4.0F, r + 2.0F,
                fade(CyberPalette.CYAN.withAlpha(0.11F), 1.0F));
        renderer.drawRoundedRect(x, y, w, h, r, fade(RenderColor.rgba(6, 11, 25, 240), 1.0F));
        renderer.drawRoundedOutline(x, y, w, h, r, 1.15F, fade(CyberPalette.CYAN.withAlpha(0.50F), 1.0F));
        renderer.drawRoundedOutline(x + 2.5F, y + 2.5F, w - 5.0F, h - 5.0F, Math.max(2.0F, r - 2.5F),
                0.7F, fade(CyberPalette.VIOLET.withAlpha(0.20F), 1.0F));

        float railInset = r + 14.0F;
        float railWidth = Math.max(0.0F, w - railInset * 2.0F);
        float half = railWidth * 0.5F;
        renderer.drawHorizontalGradient(x + railInset, y + 1.0F, half, 1.4F,
                fade(CyberPalette.CYAN.withAlpha(0.0F), 1.0F),
                fade(CyberPalette.CYAN.withAlpha(0.78F), 1.0F));
        renderer.drawHorizontalGradient(x + railInset + half, y + 1.0F, half, 1.4F,
                fade(CyberPalette.VIOLET.withAlpha(0.72F), 1.0F),
                fade(CyberPalette.MAGENTA.withAlpha(0.0F), 1.0F));
    }

    private void drawSidebar(RenderManager renderer, float mx, float my) {
        float x = layout.sideX;
        float y = layout.colY;
        float w = layout.sideW;
        float h = layout.colH;
        renderer.drawRoundedRect(x, y, w, h, Math.max(4.0F, layout.radius - 5.0F),
                fade(RenderColor.rgba(10, 18, 39, 234), 1.0F));
        renderer.drawRoundedOutline(x, y, w, h, Math.max(4.0F, layout.radius - 5.0F), 0.8F,
                fade(CyberPalette.CYAN.withAlpha(0.17F), 1.0F));

        float compact = layout.compact ? 1.0F : 0.0F;
        float innerPad = layout.sideW < 92.0F ? 8.0F : (layout.compact ? 10.0F : 16.0F);
        float brandSize = layout.sideW < 92.0F ? 15.0F : (layout.compact ? 18.5F : 30.0F);
        float brandY = y + (layout.compact ? 14.0F : 23.0F);
        RenderColor cyan = fade(CyberPalette.CYAN, 1.0F);
        UiFont.DISPLAY_BOLD.drawWithShadow("SPYGLASS", x + innerPad, brandY, brandSize, cyan);
        float brandRailY = brandY + UiFont.DISPLAY_BOLD.getLineHeight(brandSize) + 3.0F;
        float railWidth = Math.max(22.0F, w - innerPad * 2.0F);
        renderer.drawHorizontalGradient(x + innerPad, brandRailY, railWidth * 0.62F, 1.7F,
                cyan, fade(CyberPalette.VIOLET, 1.0F));
        renderer.drawHorizontalGradient(x + innerPad + railWidth * 0.62F, brandRailY, railWidth * 0.38F, 1.7F,
                fade(CyberPalette.VIOLET, 0.68F), fade(CyberPalette.MAGENTA, 0.0F));
        if (!layout.compact) {
            UiFont.BODY_STRONG.draw("CONTROL DECK", x + innerPad, brandRailY + 8.0F, 8.4F,
                    fade(CyberPalette.TEXT_SECONDARY, 0.92F));
        }
        float cursorY = brandRailY + (layout.compact ? 15.0F : 32.0F);
        float itemHeight = layout.compact ? (layout.colH < 200.0F ? 24.0F : 27.0F) : 38.0F;
        float itemGap = layout.compact ? 3.0F : 5.0F;
        float labelSize = layout.sideW < 92.0F ? 9.3F : (layout.compact ? 10.0F : 11.6F);
        ModuleCategory[] categories = ModuleCategory.values();
        float usedBottom = cursorY + categories.length * (itemHeight + itemGap);
        if (!layout.compact || layout.colH >= 215.0F) {
            float footerSize = 8.2F;
            String footer = layout.compact ? "v0.1.0" : "SPYGLASS CLIENT  //  v0.1.0";
            UiFont.BODY.draw(footer, x + innerPad, y + h - innerPad - UiFont.BODY.getLineHeight(footerSize),
                    footerSize, fade(CyberPalette.TEXT_DIM, 0.9F));
        }

        for (ModuleCategory category : categories) {
            boolean selected = category == state.getSelectedCategory();
            boolean hovered = inside(mx, my, x + 5.0F, cursorY, w - 10.0F, itemHeight);
            float hover = motion("hover:category:" + category.name(), hovered ? 1.0F : 0.0F, 0.0F, 14.0F);
            float selectedAnim = animations.transitionFloat(
                    ANIM_PREFIX + "category:selected:" + category.name(),
                    selected ? 1.0F : 0.0F, 0.18F, Easing.EASE_OUT_CUBIC, selected ? 1.0F : 0.0F).getValue();
            float selectedMix = Math.min(1.0F, selectedAnim * 1.08F + hover * 0.38F * (1.0F - selectedAnim));
            float radius = layout.compact ? 8.0F : 11.0F;
            float left = x + 5.0F;
            float itemWidth = w - 10.0F;
            RenderColor fill = RenderColor.lerp(fade(RenderColor.rgba(14, 28, 54, 210), 1.0F),
                    fade(RenderColor.rgb(8, 66, 86), 1.0F), Math.min(1.0F, selectedMix * 0.94F + hover * 0.08F));
            renderer.drawRoundedRect(left, cursorY, itemWidth, itemHeight, radius, fill);
            if (selectedMix > 0.02F) {
                renderer.drawRoundedOutline(left, cursorY, itemWidth, itemHeight, radius, 0.8F,
                        fade(CyberPalette.CYAN.withAlpha(0.55F), Math.min(1.0F, selectedMix)));
                float barHeight = itemHeight * 0.48F;
                renderer.drawRoundedRect(left, cursorY + (itemHeight - barHeight) * 0.5F, 3.0F,
                        barHeight, 1.5F, fade(CyberPalette.CYAN, Math.min(1.0F, selectedMix)));
            }
            RenderColor text = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 0.90F),
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.min(1.0F, selectedMix));
            String label = category.getDisplayName().toUpperCase(Locale.ROOT);
            float textX = left + (layout.compact ? 10.0F : 14.0F);
            float lineH = UiFont.BODY_STRONG.getLineHeight(labelSize);
            float textY = cursorY + (itemHeight - lineH) * 0.5F;
            if (layout.sideW >= 150.0F) {
                int count = moduleManager.getModules(category).size();
                String countText = Integer.toString(count);
                float countW = UiFont.BODY_STRONG.width(countText, 9.2F);
                renderer.drawRoundedRect(left + itemWidth - 25.0F, cursorY + itemHeight * 0.5F - 8.0F,
                        17.0F, 16.0F, 8.0F, RenderColor.lerp(
                                fade(RenderColor.rgba(18, 33, 60, 210), 1.0F),
                                fade(CyberPalette.CYAN.withAlpha(0.9F), 0.20F), Math.min(1.0F, selectedMix)));
                UiFont.BODY_STRONG.draw(countText, left + itemWidth - 25.0F + (17.0F - countW) * 0.5F,
                        cursorY + itemHeight * 0.5F - UiFont.BODY_STRONG.getLineHeight(9.2F) * 0.5F,
                        9.2F, RenderColor.lerp(fade(CyberPalette.TEXT_DIM, 1.0F), cyan, Math.min(1.0F, selectedMix)));
            } else if (selected) {
                renderer.drawRoundedRect(left + itemWidth - 11.0F, cursorY + itemHeight * 0.5F - 2.0F,
                        4.0F, 4.0F, 2.0F, cyan);
            }
            UiFont.BODY_STRONG.draw(label, textX, textY, labelSize, text);
            addHit(left, cursorY, itemWidth, itemHeight, HitAction.CATEGORY, category, 0);
            cursorY += itemHeight + itemGap;
        }
    }

    private void drawModuleColumn(RenderManager renderer, float mx, float my) {
        float x = layout.midX;
        float y = layout.colY;
        float w = layout.midW;
        float h = layout.colH;
        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        RenderColor violet = fade(CyberPalette.VIOLET, 1.0F);
        String contentKey = state.isSearchActive() ? "search:" + state.getSearchQuery()
                : "category:" + state.getSelectedCategory().name();
        if (!contentKey.equals(lastModuleListKey)) {
            lastModuleListKey = contentKey;
            animations.animateFloat(ANIM_PREFIX + "moduleList:transition", 0.0F, 1.0F,
                    0.20F, Easing.EASE_OUT_CUBIC);
        }
        float listProgress = animations.getFloat(ANIM_PREFIX + "moduleList:transition", 1.0F);

        float pad = layout.compact ? (w < 120.0F ? 7.0F : 10.0F) : 16.0F;
        float titleSize = layout.compact ? (w < 120.0F ? 15.0F : 17.5F) : 23.0F;
        boolean searching = state.isSearchActive();
        String heading = searching ? "SEARCH" : state.getSelectedCategory().getDisplayName().toUpperCase(Locale.ROOT);
        UiFont.DISPLAY_BOLD.drawWithShadow(heading, x + pad, y + (layout.compact ? 10.0F : 16.0F),
                titleSize, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        List<Module> visible = state.getVisibleModules();
        int enabledCount = 0;
        for (Module module : visible) {
            if (module.isEnabled()) {
                enabledCount++;
            }
        }
        String summary = visible.size() + (visible.size() == 1 ? " MODULE" : " MODULES");
        if (!layout.compact) {
            String enabledText = enabledCount + " ACTIVE";
            float sumW = UiFont.BODY_STRONG.width(summary, 8.8F);
            UiFont.BODY_STRONG.draw(summary, x + w - pad - sumW, y + 22.0F, 8.8F, fade(CyberPalette.TEXT_DIM, 1.0F));
            float enW = UiFont.BODY_STRONG.width(enabledText, 8.8F);
            UiFont.BODY_STRONG.draw(enabledText, x + w - pad - enW, y + 35.0F, 8.8F, violet);
        }

        float searchH = layout.compact ? 27.0F : 34.0F;
        float searchY = y + (layout.compact ? 42.0F : 58.0F);
        boolean searchHover = inside(mx, my, x, searchY, w, searchH);
        float focusAnim = motion("search:focus", searchFocused ? 1.0F : 0.0F, 0.0F, 15.0F);
        float hoverAnim = motion("search:hover", searchHover ? 1.0F : 0.0F, 0.0F, 15.0F);
        float searchRadius = layout.compact ? 8.0F : 10.0F;
        RenderColor searchFill = RenderColor.lerp(fade(RenderColor.rgba(7, 14, 30, 225), 1.0F),
                fade(RenderColor.rgba(11, 26, 49, 238), 1.0F), Math.max(focusAnim, hoverAnim * 0.55F));
        renderer.drawRoundedRect(x, searchY, w, searchH, searchRadius, searchFill);
        RenderColor searchBorder = RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.20F), 1.0F), accent, focusAnim);
        renderer.drawRoundedOutline(x, searchY, w, searchH, searchRadius, focusAnim > 0.1F ? 1.05F : 0.8F, searchBorder);
        addHit(x, searchY, w, searchH, HitAction.SEARCH, null, 0);
        if (focusAnim > 0.05F) {
            renderer.drawRoundedRect(x - 1.0F, searchY - 1.0F, w + 2.0F, searchH + 2.0F, searchRadius + 1.0F,
                    fade(CyberPalette.CYAN.withAlpha(0.085F), focusAnim));
        }
        float inputPad = layout.compact ? 11.0F : 14.0F;
        float inputSize = layout.compact ? 10.2F : 11.4F;
        String shown = state.getSearchQuery();
        float textLineH = UiFont.BODY.getLineHeight(inputSize);
        float textYPos = searchY + (searchH - textLineH) * 0.5F;
        if (shown.isEmpty() && !searchFocused) {
            String placeholder = layout.compact && w < 125.0F ? "Search..." : "Search modules...";
            UiFont.BODY.draw(placeholder, x + inputPad, textYPos, inputSize, fade(CyberPalette.TEXT_DIM, 1.0F));
        } else {
            float maxTextW = w - inputPad * 2.0F - (shown.isEmpty() ? 0.0F : 19.0F);
            String renderText = fitWidth(UiFont.BODY, shown, maxTextW, inputSize);
            float drawnW = UiFont.BODY.draw(renderText, x + inputPad, textYPos, inputSize,
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F));
            if (searchFocused) {
                boolean on = (long) (elapsedSeconds * 2.2F) % 2L == 0L;
                if (on) {
                    renderer.drawRoundedRect(x + inputPad + drawnW + 1.4F, searchY + searchH * 0.25F,
                            1.25F, searchH * 0.5F, 0.6F, accent);
                }
            }
            if (!shown.isEmpty()) {
                float clearSize = 15.0F;
                float cx = x + w - inputPad - clearSize + 3.0F;
                float cy = searchY + (searchH - clearSize) * 0.5F;
                boolean ch = inside(mx, my, cx, cy, clearSize, clearSize);
                float chAnim = motion("search:clear-hover", ch ? 1.0F : 0.0F, 0.0F, 18.0F);
                renderer.drawRoundedRect(cx, cy, clearSize, clearSize, clearSize * 0.5F,
                        fade(CyberPalette.VIOLET.withAlpha(0.22F), 0.6F + chAnim * 0.4F));
                float glyphSize = 9.0F;
                float gw = UiFont.BODY_STRONG.width("x", glyphSize);
                UiFont.BODY_STRONG.draw("x", cx + (clearSize - gw) * 0.5F,
                        cy + (clearSize - UiFont.BODY_STRONG.getLineHeight(glyphSize)) * 0.5F, glyphSize,
                        RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F), fade(CyberPalette.TEXT_PRIMARY, 1.0F), chAnim));
                addHit(cx, cy, clearSize, clearSize, HitAction.SEARCH_CLEAR, null, 0);
            }
        }
        float listY = searchY + searchH + (layout.compact ? 9.0F : 13.0F);
        float listH = Math.max(0.0F, y + h - pad - listY);
        float gap = layout.compact ? 6.0F : 10.0F;
        float rowH = layout.compact ? (layout.colH < 200.0F ? 39.0F : 46.0F) : 60.0F;
        float contentHeight = visible.isEmpty() ? 0.0F : visible.size() * rowH + (visible.size() - 1) * gap;
        listMaxScroll = Math.max(0.0F, contentHeight - listH);
        listScroll.setTarget(clamp(listScroll.getTarget(), 0.0F, listMaxScroll));
        float scroll = listScroll.update(frameDelta);
        if (scroll > listMaxScroll + 0.01F) {
            scroll = listMaxScroll;
            listScroll.snap(scroll);
        }
        if (visible.isEmpty()) {
            String emptyTitle = searching ? "NOTHING FOUND" : "NO MODULES YET";
            float es = layout.compact ? 16.0F : 23.0F;
            float tw = UiFont.DISPLAY_MEDIUM.width(emptyTitle, es);
            float emptyY = listY + listH * 0.34F;
            UiFont.DISPLAY_MEDIUM.draw(emptyTitle, x + (w - tw) * 0.5F, emptyY, es,
                    fade(CyberPalette.MAGENTA.withAlpha(0.72F), 1.0F));
            String sub = searching ? "Try another keyword" : "Choose another category";
            float subSize = layout.compact ? 9.2F : 10.5F;
            float sw = UiFont.BODY.width(sub, subSize);
            UiFont.BODY.draw(sub, x + (w - sw) * 0.5F, emptyY + es + 8.0F, subSize,
                    fade(CyberPalette.TEXT_SECONDARY, 0.86F));
            return;
        }

        if (listH <= 0.0F) {
            return;
        }
        RenderUtils.setScissorRect(x, listY, w, listH, layout.guiScale, mc.displayWidth, mc.displayHeight);
        float rowY = listY - scroll + (1.0F - listProgress) * 7.0F;
        float previousSectionFade = sectionFade;
        sectionFade = previousSectionFade * (0.25F + 0.75F * clamp(listProgress, 0.0F, 1.0F));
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
            float trackW = 3.0F;
            float trackX = x + w - trackW - 0.5F;
            float trackY = listY + 3.0F;
            float trackH = Math.max(8.0F, listH - 6.0F);
            float thumbH = Math.max(24.0F, trackH * listH / Math.max(listH, contentHeight));
            float travel = Math.max(0.0F, trackH - thumbH);
            float thumbY = trackY + travel * (scroll / listMaxScroll);
            renderer.drawRoundedRect(trackX, trackY, trackW, trackH, trackW * 0.5F,
                    fade(CyberPalette.TEXT_DIM.withAlpha(0.28F), 1.0F));
            renderer.drawRoundedRect(trackX, thumbY, trackW, thumbH, trackW * 0.5F,
                    fade(dragMode == DragMode.LIST_SCROLLBAR ? CyberPalette.MAGENTA : CyberPalette.CYAN, 0.86F));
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
                selected ? 1.0F : 0.0F, 0.20F, Easing.EASE_OUT_CUBIC, selected ? 1.0F : 0.0F).getValue();
        float enabled = animations.transitionFloat(ANIM_PREFIX + "module:enabled:" + module.getName(),
                module.isEnabled() ? 1.0F : 0.0F, 0.17F, Easing.EASE_OUT_CUBIC,
                module.isEnabled() ? 1.0F : 0.0F).getValue();
        float radius = layout.compact ? 9.0F : 13.0F;
        RenderColor base = RenderColor.lerp(fade(RenderColor.rgba(12, 23, 45, 238), 1.0F),
                fade(RenderColor.rgba(20, 36, 65, 242), 1.0F), hover * 0.7F);
        RenderColor tinted = RenderColor.lerp(base, fade(RenderColor.rgb(9, 62, 82), 1.0F), selAnim * 0.88F);
        if (selAnim > 0.04F) {
            renderer.drawRoundedRect(x - 2.0F, rowY - 2.0F, w + 4.0F, rowH + 4.0F, radius + 2.0F,
                    fade(CyberPalette.CYAN.withAlpha(0.055F), selAnim));
        }
        renderer.drawRoundedRect(x, rowY, w, rowH, radius, tinted);
        renderer.drawRoundedOutline(x, rowY, w, rowH, radius, selAnim > 0.1F ? 1.0F : 0.75F,
                RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.15F), 1.0F),
                        fade(CyberPalette.CYAN.withAlpha(0.68F), 1.0F), Math.max(selAnim, hover * 0.35F)));
        float accentH = rowH * 0.44F;
        if (selAnim > 0.02F) {
            renderer.drawRoundedRect(x, rowY + (rowH - accentH) * 0.5F, 3.0F, accentH, 1.5F,
                    fade(CyberPalette.CYAN, Math.min(1.0F, selAnim)));
        }

        float pad = layout.compact ? 11.0F : 16.0F;
        float switchW = layout.compact ? 28.0F : 34.0F;
        float switchH = layout.compact ? 15.0F : 18.0F;
        float switchX = x + w - pad - switchW + (layout.compact ? 3.0F : 0.0F);
        float switchY = rowY + (rowH - switchH) * 0.5F;
        float nameSize = layout.compact ? (w < 120.0F ? 11.0F : 12.0F) : 14.0F;
        float nameMax = Math.max(20.0F, switchX - (x + pad) - 6.0F);
        String name = fitWidth(UiFont.BODY_STRONG, module.getName(), nameMax, nameSize);
        RenderColor nameColor = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F),
                fade(CyberPalette.TEXT_PRIMARY, 1.0F), 0.35F + 0.65F * Math.max(selAnim, enabled * 0.75F));
        if (layout.compact) {
            float lineH = UiFont.BODY_STRONG.getLineHeight(nameSize);
            UiFont.BODY_STRONG.draw(name, x + pad, rowY + (rowH - lineH) * 0.5F, nameSize, nameColor);
        } else {
            UiFont.BODY_STRONG.draw(name, x + pad, rowY + 12.0F, nameSize, nameColor);
            float descSize = 10.0F;
            float descMax = Math.max(20.0F, w - pad * 2.0F);
            String description = fitWidth(UiFont.BODY, module.getDescription(), descMax, descSize);
            UiFont.BODY.draw(description, x + pad, rowY + 32.0F, descSize,
                    fade(CyberPalette.TEXT_SECONDARY, 0.74F + hover * 0.12F));
        }
        drawSwitch(renderer, switchX, switchY, switchW, switchH, enabled, 1.0F);

        float hitTop = Math.max(rowY, clipY);
        float hitBottom = Math.min(rowY + rowH, clipY + clipH);
        if (hitBottom > hitTop) {
            addHit(x, hitTop, w, hitBottom - hitTop, HitAction.MODULE_ROW, module, 0);
        }
    }

    private void drawSwitch(RenderManager renderer, float x, float y, float w, float h, float on, float strength) {
        RenderColor accent = fade(CyberPalette.CYAN, strength);
        RenderColor off = fade(RenderColor.rgb(28, 43, 72), strength);
        RenderColor track = RenderColor.lerp(off, accent, on);
        float radius = h * 0.5F;
        if (on > 0.03F) {
            renderer.drawRoundedRect(x - 2.0F, y - 2.0F, w + 4.0F, h + 4.0F, radius + 2.0F,
                    fade(CyberPalette.CYAN.withAlpha(0.13F), on * strength));
        }
        renderer.drawRoundedRect(x, y, w, h, radius, track);
        renderer.drawRoundedOutline(x, y, w, h, radius, 0.75F,
                RenderColor.lerp(fade(CyberPalette.TEXT_DIM.withAlpha(0.55F), strength), fade(CyberPalette.CYAN, strength), on));
        float knobDiameter = h - 5.0F;
        float travel = w - knobDiameter - 5.0F;
        float knobX = x + 2.5F + travel * on;
        RenderColor knob = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, strength), fade(CyberPalette.TEXT_PRIMARY, strength), on);
        renderer.drawRoundedRect(knobX, y + 2.5F, knobDiameter, knobDiameter, knobDiameter * 0.5F, knob);
    }

    // ---------------------------------------------------------------------
    // Right settings column
    // ---------------------------------------------------------------------

    private void drawSettingsColumn(RenderManager renderer, float mx, float my) {
        float x = layout.rightX;
        float y = layout.colY;
        float w = layout.rightW;
        float h = layout.colH;
        float radius = Math.max(4.0F, layout.radius - 5.0F);
        renderer.drawRoundedRect(x, y, w, h, radius, fade(RenderColor.rgba(8, 15, 32, 196), 1.0F));
        renderer.drawRoundedOutline(x, y, w, h, radius, 0.8F, fade(CyberPalette.VIOLET.withAlpha(0.24F), 1.0F));

        Module selected = state.getSelectedModule();
        if (selected != lastSettingsModule) {
            lastSettingsModule = selected;
            settingsScroll.snap(0.0F);
            keybindModule = null;
            dropdownOpen = false;
            animations.animateFloat(ANIM_PREFIX + "settings:transition", 0.0F, 1.0F,
                    0.22F, Easing.EASE_OUT_CUBIC);
        }
        float settingsProgress = animations.getFloat(ANIM_PREFIX + "settings:transition", 1.0F);
        if (selected == null) {
            float savedFade = sectionFade;
            sectionFade = savedFade * (0.25F + 0.75F * clamp(settingsProgress, 0.0F, 1.0F));
            drawSettingsEmptyState(renderer, x, y, w, h);
            sectionFade = savedFade;
            settingsMaxScroll = 0.0F;
            dropdownOpenProgress = 0.0F;
            return;
        }
        float previousSectionFade = sectionFade;
        sectionFade = previousSectionFade * (0.25F + 0.75F * clamp(settingsProgress, 0.0F, 1.0F));
        dropdownOpenProgress = animations.transitionFloat(ANIM_PREFIX + "settings:dropdown",
                dropdownOpen ? 1.0F : 0.0F, 0.16F, Easing.EASE_OUT_CUBIC,
                dropdownOpen ? 1.0F : 0.0F).getValue();

        RenderColor accent = fade(CyberPalette.CYAN, 1.0F);
        RenderColor violet = fade(CyberPalette.VIOLET, 1.0F);
        float pad = layout.compact ? (w < 130.0F ? 7.0F : 10.0F) : 17.0F;
        float contentX = x + pad;
        float contentW = Math.max(10.0F, w - pad * 2.0F);
        float viewportTop = y + 2.0F;
        float viewportBottom = y + h - 2.0F;
        float topPad = layout.compact ? 10.0F : 16.0F;
        float scroll = settingsScroll.update(frameDelta);
        float originY = y + topPad - scroll + (1.0F - clamp(settingsProgress, 0.0F, 1.0F)) * 6.0F;
        RenderUtils.setScissorRect(x + 1.0F, viewportTop, w - 2.0F, Math.max(0.0F, viewportBottom - viewportTop),
                layout.guiScale, mc.displayWidth, mc.displayHeight);

        float localY = 0.0F;
        float switchW = layout.compact ? 31.0F : 38.0F;
        float switchH = layout.compact ? 16.0F : 19.0F;
        float overSize = layout.compact ? 8.3F : 9.3F;
        String overline = selected.getCategory().getDisplayName().toUpperCase(Locale.ROOT) + "  /  MODULE";
        UiFont.BODY_STRONG.draw(overline, contentX, originY + localY, overSize, fade(CyberPalette.CYAN.withAlpha(0.86F), 1.0F));
        float headerSwitchX = contentX + contentW - switchW;
        float headerSwitchY = originY + localY - 2.0F;
        float toggleAnim = animations.transitionFloat(ANIM_PREFIX + "settings:toggle:" + selected.getName(),
                selected.isEnabled() ? 1.0F : 0.0F, 0.17F, Easing.EASE_OUT_CUBIC,
                selected.isEnabled() ? 1.0F : 0.0F).getValue();
        drawSwitch(renderer, headerSwitchX, headerSwitchY, switchW, switchH, toggleAnim, 1.0F);
        addClippedHit(headerSwitchX - 3.0F, headerSwitchY - 3.0F, switchW + 6.0F, switchH + 6.0F,
                HitAction.SETTINGS_TOGGLE, selected, 0, viewportTop, viewportBottom);
        localY += UiFont.BODY_STRONG.getLineHeight(overSize) + 5.0F;

        float dropdownH = layout.compact ? 18.0F : 22.0F;
        float dropdownY = originY + localY;
        boolean dropdownHovered = inside(mx, my, contentX, dropdownY, contentW, dropdownH);
        float dropdownHover = motion("hover:settings:dropdown", dropdownHovered ? 1.0F : 0.0F, 0.0F, 16.0F);
        dropdownButtonX = contentX;
        dropdownButtonY = dropdownY;
        dropdownButtonW = contentW;
        dropdownButtonH = dropdownH;
        RenderColor dropdownFill = RenderColor.lerp(fade(RenderColor.rgba(13, 25, 47, 220), 1.0F),
                fade(RenderColor.rgba(20, 36, 65, 235), 1.0F), dropdownHover * 0.8F);
        renderer.drawRoundedRect(contentX, dropdownY, contentW, dropdownH, layout.compact ? 6.0F : 8.0F, dropdownFill);
        renderer.drawRoundedOutline(contentX, dropdownY, contentW, dropdownH, layout.compact ? 6.0F : 8.0F,
                0.8F, RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.26F), 1.0F),
                        fade(CyberPalette.CYAN.withAlpha(0.62F), 1.0F), Math.max(dropdownHover * 0.6F, dropdownOpenProgress)));
        float ddTextSize = layout.compact ? (w < 130.0F ? 8.8F : 9.4F) : 10.4F;
        String ddText = fitWidth(UiFont.BODY_STRONG, selected.getName(), Math.max(12.0F, contentW - 24.0F), ddTextSize);
        float ddLineH = UiFont.BODY_STRONG.getLineHeight(ddTextSize);
        UiFont.BODY_STRONG.draw(ddText, contentX + 8.0F, dropdownY + (dropdownH - ddLineH) * 0.5F,
                ddTextSize, fade(CyberPalette.TEXT_PRIMARY, 0.95F));
        String chevron = dropdownOpen ? "^" : "v";
        float chevronW = UiFont.BODY_STRONG.width(chevron, ddTextSize);
        UiFont.BODY_STRONG.draw(chevron, contentX + contentW - 8.0F - chevronW,
                dropdownY + (dropdownH - ddLineH) * 0.5F, ddTextSize,
                fade(CyberPalette.CYAN, 0.85F + 0.15F * dropdownOpenProgress));
        addClippedHit(contentX, dropdownY, contentW, dropdownH, HitAction.DROPDOWN_TOGGLE, selected, 0,
                viewportTop, viewportBottom);
        localY += dropdownH + (layout.compact ? 6.0F : 8.0F);

        float nameSize = layout.compact ? (w < 130.0F ? 19.0F : 22.0F) : 29.0F;
        UiFont.DISPLAY_BOLD.drawWithShadow(selected.getName(), contentX, originY + localY, nameSize,
                fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        localY += UiFont.DISPLAY_BOLD.getLineHeight(nameSize) + 1.0F;

        float descSize = layout.compact ? (w < 130.0F ? 9.0F : 10.0F) : 11.2F;
        List<String> descLines = wrapText(UiFont.BODY, selected.getDescription(), contentW, descSize);
        float descLineH = UiFont.BODY.getLineHeight(descSize);
        for (String line : descLines) {
            UiFont.BODY.draw(line, contentX, originY + localY, descSize, fade(CyberPalette.TEXT_SECONDARY, 0.88F));
            localY += descLineH;
        }
        localY += layout.compact ? 8.0F : 12.0F;
        drawDivider(renderer, contentX, originY + localY, contentW, accent);
        localY += layout.compact ? 9.0F : 13.0F;

        float labelSize = layout.compact ? 8.4F : 9.4F;
        UiFont.BODY_STRONG.draw("KEYBIND", contentX, originY + localY, labelSize, violet);
        localY += UiFont.BODY_STRONG.getLineHeight(labelSize) + 5.0F;
        localY = drawKeybindControl(renderer, selected, contentX, originY + localY, contentW, localY, originY, mx, my, viewportTop, viewportBottom);
        localY += layout.compact ? 12.0F : 16.0F;

        List<Setting<?>> settings = selected.getSettings();
        if (settings.isEmpty()) {
            UiFont.BODY_STRONG.draw("PARAMETERS", contentX, originY + localY, labelSize, violet);
            localY += UiFont.BODY_STRONG.getLineHeight(labelSize) + 7.0F;
            float emptyH = layout.compact ? 36.0F : 46.0F;
            renderer.drawRoundedRect(contentX, originY + localY, contentW, emptyH, 9.0F,
                    fade(RenderColor.rgba(11, 22, 42, 160), 1.0F));
            renderer.drawRoundedOutline(contentX, originY + localY, contentW, emptyH, 9.0F, 0.75F,
                    fade(CyberPalette.CYAN.withAlpha(0.15F), 1.0F));
            String noSettings = "No tunable parameters";
            float ns = layout.compact ? 9.2F : 10.3F;
            float nsw = UiFont.BODY.width(noSettings, ns);
            UiFont.BODY.draw(noSettings, contentX + (contentW - nsw) * 0.5F,
                    originY + localY + (emptyH - UiFont.BODY.getLineHeight(ns)) * 0.5F, ns,
                    fade(CyberPalette.TEXT_DIM, 1.0F));
            localY += emptyH;
        } else {
            UiFont.BODY_STRONG.draw("PARAMETERS", contentX, originY + localY, labelSize, violet);
            String count = Integer.toString(settings.size());
            float countW = UiFont.BODY_STRONG.width(count, labelSize);
            renderer.drawRoundedRect(contentX + contentW - 20.0F, originY + localY - 2.0F, 20.0F, 14.0F, 7.0F,
                    fade(CyberPalette.VIOLET.withAlpha(0.16F), 1.0F));
            UiFont.BODY_STRONG.draw(count, contentX + contentW - 10.0F - countW * 0.5F, originY + localY + 1.0F,
                    labelSize, fade(CyberPalette.TEXT_PRIMARY, 0.88F));
            localY += UiFont.BODY_STRONG.getLineHeight(labelSize) + 8.0F;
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
        localY += layout.compact ? 10.0F : 16.0F;
        RenderUtils.clearScissorRect();

        settingsMaxScroll = Math.max(0.0F, localY + topPad - h);
        settingsScroll.setTarget(clamp(settingsScroll.getTarget(), 0.0F, settingsMaxScroll));
        if (settingsScroll.get() > settingsMaxScroll + 0.01F && dragMode != DragMode.SETTINGS_SCROLLBAR) {
            settingsScroll.snap(settingsMaxScroll);
        }
        if (settingsMaxScroll > 0.01F) {
            float current = Math.min(settingsScroll.get(), settingsMaxScroll);
            float trackW = 3.0F;
            float trackX = x + w - trackW - 1.0F;
            float trackY = y + 8.0F;
            float trackH = Math.max(8.0F, h - 16.0F);
            float visibleFraction = Math.max(0.18F, h / (h + settingsMaxScroll));
            float thumbH = Math.max(22.0F, trackH * visibleFraction);
            float travel = Math.max(0.0F, trackH - thumbH);
            float thumbY = trackY + travel * (current / settingsMaxScroll);
            renderer.drawRoundedRect(trackX, trackY, trackW, trackH, trackW * 0.5F,
                    fade(CyberPalette.TEXT_DIM.withAlpha(0.24F), 1.0F));
            renderer.drawRoundedRect(trackX, thumbY, trackW, thumbH, trackW * 0.5F,
                    fade(dragMode == DragMode.SETTINGS_SCROLLBAR ? CyberPalette.MAGENTA : CyberPalette.VIOLET, 0.9F));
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
        renderer.drawRoundedRect(listX, listY, listW, fullHeight,
                layout.compact ? 7.0F : 9.0F, fade(RenderColor.rgba(8, 16, 33, 250), progress));
        renderer.drawRoundedOutline(listX, listY, listW, fullHeight,
                layout.compact ? 7.0F : 9.0F, 0.85F, fade(CyberPalette.CYAN.withAlpha(0.34F), progress));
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
                    renderer.drawRoundedRect(listX + 3.0F, itemY, listW - 6.0F, rowH, layout.compact ? 4.0F : 6.0F,
                            current ? fade(CyberPalette.CYAN.withAlpha(0.20F), 1.0F)
                                    : fade(RenderColor.rgba(255, 255, 255, 20), 1.0F));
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
        float size = layout.compact ? 19.0F : 27.0F;
        String title = "SETTINGS";
        float tw = UiFont.DISPLAY_BOLD.width(title, size);
        float centerY = y + h * 0.38F;
        UiFont.DISPLAY_BOLD.draw(title, x + (w - tw) * 0.5F, centerY, size,
                fade(CyberPalette.TEXT_PRIMARY, 0.88F));
        String message = "Select a module to configure it";
        float ms = layout.compact ? 9.4F : 10.6F;
        List<String> lines = wrapText(UiFont.BODY, message, Math.max(30.0F, w - 22.0F), ms);
        float my = centerY + size + 8.0F;
        float lineH = UiFont.BODY.getLineHeight(ms);
        for (String line : lines) {
            float lw = UiFont.BODY.width(line, ms);
            UiFont.BODY.draw(line, x + (w - lw) * 0.5F, my, ms, fade(CyberPalette.TEXT_SECONDARY, 0.78F));
            my += lineH;
        }
        float lineW = Math.min(72.0F, w * 0.44F);
        float lx = x + (w - lineW) * 0.5F;
        float ly = centerY - 10.0F;
        renderer.drawHorizontalGradient(lx, ly, lineW * 0.5F, 1.4F,
                fade(CyberPalette.CYAN.withAlpha(0.0F), 1.0F), fade(CyberPalette.CYAN.withAlpha(0.7F), 1.0F));
        renderer.drawHorizontalGradient(lx + lineW * 0.5F, ly, lineW * 0.5F, 1.4F,
                fade(CyberPalette.VIOLET.withAlpha(0.7F), 1.0F), fade(CyberPalette.VIOLET.withAlpha(0.0F), 1.0F));
    }

    private float drawKeybindControl(RenderManager renderer, Module module, float x, float y, float w,
                                     float localY, float originY, float mx, float my,
                                     float viewportTop, float viewportBottom) {
        float height = layout.compact ? 29.0F : 36.0F;
        boolean capturing = keybindModule == module;
        boolean hovered = inside(mx, my, x, y, w, height);
        float hover = motion("hover:keybind:" + module.getName(), hovered ? 1.0F : 0.0F, 0.0F, 15.0F);
        float radius = layout.compact ? 8.0F : 10.0F;
        RenderColor base = RenderColor.lerp(fade(RenderColor.rgba(10, 20, 39, 225), 1.0F),
                fade(RenderColor.rgba(16, 31, 58, 235), 1.0F), hover * 0.7F);
        RenderColor fill = RenderColor.lerp(base, fade(CyberPalette.CYAN.withAlpha(0.18F), 1.0F), capturing ? 1.0F : 0.0F);
        renderer.drawRoundedRect(x, y, w, height, radius, fill);
        RenderColor border = RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.23F), 1.0F),
                fade(CyberPalette.CYAN.withAlpha(0.92F), 1.0F), Math.max(hover * 0.55F, capturing ? 1.0F : 0.0F));
        renderer.drawRoundedOutline(x, y, w, height, radius, capturing ? 1.15F : 0.8F, border);
        float size = layout.compact ? 10.0F : 11.5F;
        float lineH = UiFont.BODY_STRONG.getLineHeight(size);
        addClippedHit(x, y, w, height, HitAction.KEYBIND, module, 0, viewportTop, viewportBottom);
        if (capturing) {
            boolean pulse = (long) (elapsedSeconds * 3.0F) % 2L == 0L;
            String prompt = "PRESS A KEY";
            float pw = UiFont.BODY_STRONG.width(prompt, size);
            UiFont.BODY_STRONG.draw(prompt, x + (w - pw) * 0.5F, y + (height - lineH) * 0.5F, size,
                    fade(CyberPalette.CYAN, pulse ? 1.0F : 0.66F));
        } else {
            String key = module.getKeybind().isBound()
                    ? module.getKeybind().getDisplayName().toUpperCase(Locale.ROOT) : "NONE";
            float keySize = layout.compact ? 10.0F : 11.5F;
            float keyW = UiFont.BODY_STRONG.width(key, keySize);
            float leftPad = layout.compact ? 10.0F : 13.0F;
            float avail = w - leftPad * 2.0F - (module.getKeybind().isBound() ? (layout.compact ? 21.0F : 26.0F) : 0.0F);
            if (keyW > avail) {
                key = fitWidth(UiFont.BODY_STRONG, key, avail, keySize);
            }
            UiFont.BODY_STRONG.draw(key, x + leftPad, y + (height - UiFont.BODY_STRONG.getLineHeight(keySize)) * 0.5F,
                    keySize, fade(CyberPalette.CYAN, 1.0F));
            String hint = module.getKeybind().isBound() ? "REBIND" : "BIND";
            float hintSize = layout.compact ? 7.7F : 8.4F;
            float hintW = UiFont.BODY_STRONG.width(hint, hintSize);
            float hintX = x + w - leftPad - hintW - (module.getKeybind().isBound() ? (layout.compact ? 19.0F : 24.0F) : 0.0F);
            if (hintX > x + leftPad + 20.0F) {
                UiFont.BODY_STRONG.draw(hint, hintX, y + (height - UiFont.BODY_STRONG.getLineHeight(hintSize)) * 0.5F,
                        hintSize, fade(CyberPalette.TEXT_DIM, 0.95F));
            }
            if (module.getKeybind().isBound()) {
                float clearW = layout.compact ? 17.0F : 20.0F;
                float clearH = layout.compact ? 17.0F : 20.0F;
                float clearX = x + w - leftPad - clearW + (layout.compact ? 3.0F : 2.0F);
                float clearY = y + (height - clearH) * 0.5F;
                boolean ch = inside(mx, my, clearX, clearY, clearW, clearH);
                float ca = motion("hover:keyclear:" + module.getName(), ch ? 1.0F : 0.0F, 0.0F, 18.0F);
                renderer.drawRoundedRect(clearX, clearY, clearW, clearH, clearW * 0.5F,
                        fade(RenderColor.rgba(255, 64, 105, 50), 0.7F + ca * 0.3F));
                renderer.drawRoundedOutline(clearX, clearY, clearW, clearH, clearW * 0.5F, 0.7F,
                        RenderColor.lerp(fade(CyberPalette.DANGER.withAlpha(0.35F), 1.0F), fade(CyberPalette.DANGER, 1.0F), ca));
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
        float height = layout.compact ? 29.0F : 35.0F;
        boolean hovered = inside(mx, my, x, y, w, height);
        float hover = motion("hover:bool:" + module.getName() + ":" + setting.getName(), hovered ? 1.0F : 0.0F, 0.0F, 16.0F);
        float radius = layout.compact ? 8.0F : 10.0F;
        RenderColor fill = RenderColor.lerp(fade(RenderColor.rgba(11, 22, 42, 170), 1.0F),
                fade(CyberPalette.CYAN.withAlpha(0.18F), 1.0F), hover * 0.76F);
        renderer.drawRoundedRect(x, y, w, height, radius, fill);
        renderer.drawRoundedOutline(x, y, w, height, radius, 0.75F,
                RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.13F), 1.0F), fade(CyberPalette.CYAN.withAlpha(0.42F), 1.0F), hover));
        float pad = layout.compact ? 9.0F : 12.0F;
        float switchW = layout.compact ? 29.0F : 34.0F;
        float switchH = layout.compact ? 15.0F : 18.0F;
        float size = layout.compact ? (w < 160.0F ? 9.8F : 10.5F) : 11.4F;
        String label = fitWidth(UiFont.BODY, setting.getName(), Math.max(18.0F, w - pad * 2.0F - switchW - 7.0F), size);
        UiFont.BODY.draw(label, x + pad, y + (height - UiFont.BODY.getLineHeight(size)) * 0.5F, size,
                fade(CyberPalette.TEXT_PRIMARY, 0.92F));
        float on = animations.transitionFloat(ANIM_PREFIX + "toggle:bool:" + module.getName() + ":" + setting.getName(),
                setting.getValue().booleanValue() ? 1.0F : 0.0F, 0.17F, Easing.EASE_OUT_CUBIC,
                setting.getValue().booleanValue() ? 1.0F : 0.0F).getValue();
        drawSwitch(renderer, x + w - pad - switchW, y + (height - switchH) * 0.5F, switchW, switchH, on, 1.0F);
        addClippedHit(x, y, w, height, HitAction.BOOLEAN, setting, 0, viewportTop, viewportBottom);
        return localY + height + (layout.compact ? 6.0F : 8.0F);
    }

    private float drawNumberSetting(RenderManager renderer, NumberSetting setting, Module module,
                                    float x, float originY, float w, float localY, float mx, float my,
                                    float viewportTop, float viewportBottom) {
        float y = originY + localY;
        float height = layout.compact ? 47.0F : 57.0F;
        float radius = layout.compact ? 9.0F : 11.0F;
        float range = Math.max(0.000001F, (float) (setting.getMax() - setting.getMin()));
        float actual = clamp((float) ((setting.getValue().doubleValue() - setting.getMin()) / (setting.getMax() - setting.getMin())), 0.0F, 1.0F);
        float pad = layout.compact ? 9.0F : 13.0F;
        float trackH = 4.0F;
        float trackW = Math.max(12.0F, w - pad * 2.0F);
        float trackX = x + pad;
        float trackY = y + height - (layout.compact ? 14.0F : 17.0F);
        boolean hovered = inside(mx, my, trackX, trackY - 7.0F, trackW, 18.0F);
        float hover = motion("hover:number:" + module.getName() + ":" + setting.getName(), hovered ? 1.0F : 0.0F, 0.0F, 17.0F);
        RenderColor fill = RenderColor.lerp(fade(RenderColor.rgba(11, 22, 42, 180), 1.0F),
                fade(RenderColor.rgba(14, 28, 52, 222), 1.0F), hover * 0.8F);
        renderer.drawRoundedRect(x, y, w, height, radius, fill);
        renderer.drawRoundedOutline(x, y, w, height, radius, 0.75F,
                RenderColor.lerp(fade(CyberPalette.CYAN.withAlpha(0.13F), 1.0F), fade(CyberPalette.CYAN.withAlpha(0.40F), 1.0F), hover));
        float labelSize = layout.compact ? 10.0F : 11.3F;
        String valueText = formatNumber(setting.getValue().doubleValue());
        float valueSize = layout.compact ? 9.8F : 11.0F;
        float valueW = UiFont.BODY_STRONG.width(valueText, valueSize);
        String label = fitWidth(UiFont.BODY, setting.getName(), Math.max(18.0F, w - pad * 2.0F - valueW - 8.0F), labelSize);
        UiFont.BODY.draw(label, x + pad, y + (layout.compact ? 8.0F : 10.0F), labelSize, fade(CyberPalette.TEXT_PRIMARY, 0.94F));
        UiFont.BODY_STRONG.draw(valueText, x + w - pad - valueW, y + (layout.compact ? 8.0F : 10.0F), valueSize,
                fade(CyberPalette.CYAN, 1.0F));
        float on = motion("slider:number:" + module.getName() + ":" + setting.getName(), actual, actual, 16.0F);
        renderer.drawRoundedRect(trackX, trackY, trackW, trackH, trackH * 0.5F,
                fade(RenderColor.rgb(25, 41, 72), 1.0F));
        float knobX = trackX + trackW * on;
        float fillW = Math.max(0.0F, trackW * on);
        if (fillW > 0.5F) {
            float mid = Math.min(fillW, trackW * 0.5F);
            renderer.drawRoundedRect(trackX, trackY, fillW, trackH, trackH * 0.5F,
                    fade(RenderColor.lerp(CyberPalette.CYAN, CyberPalette.VIOLET, on * 0.55F), 1.0F));
        }
        float knob = layout.compact ? 9.0F : 10.0F;
        renderer.drawRoundedRect(knobX - knob * 0.5F, trackY + trackH * 0.5F - knob * 0.5F + 1.0F,
                knob, knob, knob * 0.5F, fade(RenderColor.BLACK, 0.36F));
        renderer.drawRoundedRect(knobX - knob * 0.5F, trackY + trackH * 0.5F - knob * 0.5F,
                knob, knob, knob * 0.5F, fade(CyberPalette.TEXT_PRIMARY, 1.0F));
        addClippedHit(trackX, trackY - 7.0F, trackW, 18.0F, HitAction.NUMBER_SLIDER, setting, 0,
                viewportTop, viewportBottom);
        return localY + height + (layout.compact ? 7.0F : 9.0F);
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
        float radius = layout.compact ? 9.0F : 11.0F;
        renderer.drawRoundedRect(x, y, w, height, radius, fade(RenderColor.rgba(11, 22, 42, 175), 1.0F));
        renderer.drawRoundedOutline(x, y, w, height, radius, 0.75F, fade(CyberPalette.VIOLET.withAlpha(0.22F), 1.0F));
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
            RenderColor fill = RenderColor.lerp(fade(RenderColor.rgba(15, 29, 54, 205), 1.0F),
                    fade(CyberPalette.VIOLET.withAlpha(0.36F), 1.0F), Math.max(sel, hover * 0.36F));
            float chipRadius = chipH * 0.42F;
            renderer.drawRoundedRect(cx, cy, cw, chipH, chipRadius, fill);
            renderer.drawRoundedOutline(cx, cy, cw, chipH, chipRadius, selected ? 1.0F : 0.75F,
                    RenderColor.lerp(fade(CyberPalette.VIOLET.withAlpha(0.22F), 1.0F),
                            fade(CyberPalette.CYAN, 1.0F), Math.max(sel * 0.65F, hover * 0.3F)));
            String shown = fitWidth(UiFont.BODY_STRONG, mode, Math.max(12.0F, cw - 8.0F), chipSize);
            float tw = UiFont.BODY_STRONG.width(shown, chipSize);
            RenderColor text = RenderColor.lerp(fade(CyberPalette.TEXT_SECONDARY, 1.0F),
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F), Math.max(sel, hover * 0.6F));
            UiFont.BODY_STRONG.draw(shown, cx + (cw - tw) * 0.5F, cy + (chipH - chipTextH) * 0.5F, chipSize, text);
            addClippedHit(cx, cy, cw, chipH, HitAction.MODE_OPTION, setting, index, viewportTop, viewportBottom);
        }
        return localY + height + (layout.compact ? 7.0F : 9.0F);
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
        float radius = layout.compact ? 9.0F : 11.0F;
        renderer.drawRoundedRect(x, y, w, height, radius, fade(RenderColor.rgba(11, 22, 42, 185), 1.0F));
        renderer.drawRoundedOutline(x, y, w, height, radius, 0.75F, fade(CyberPalette.CYAN.withAlpha(0.20F), 1.0F));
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
        renderer.drawRoundedRect(previewX, rowY, previewW, previewH, previewH * 0.38F,
                fade(RenderColor.rgb(19, 33, 57), 1.0F));
        renderer.drawRoundedRect(previewX + 1.2F, rowY + 1.2F, previewW - 2.4F, previewH - 2.4F, previewH * 0.32F,
                fade(color, 1.0F));
        renderer.drawRoundedOutline(previewX, rowY, previewW, previewH, previewH * 0.38F, 0.8F,
                fade(CyberPalette.CYAN.withAlpha(0.45F), 1.0F));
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
            float ps = presetSize + (same ? 1.0F : 0.0F);
            float po = (presetSize - ps) * 0.5F;
            float pr = ps * 0.5F;
            renderer.drawRoundedRect(px + po - 1.7F, presetsY + po - 1.7F, ps + 3.4F, ps + 3.4F, pr + 1.7F,
                    fade(CyberPalette.CYAN.withAlpha(0.0F), 1.0F));
            if (same || hov > 0.04F) {
                renderer.drawRoundedRect(px + po - 2.0F, presetsY + po - 2.0F, ps + 4.0F, ps + 4.0F, pr + 2.0F,
                        same ? fade(CyberPalette.TEXT_PRIMARY, 0.9F) : fade(preset.withAlpha(0.28F), hov));
            }
            renderer.drawRoundedRect(px + po, presetsY + po, ps, ps, pr, fade(preset, 1.0F));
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
            renderer.drawRoundedRect(trackX, trackY, trackW, 4.0F, 2.0F, fade(RenderColor.rgb(25, 41, 72), 1.0F));
            drawColorTrack(renderer, component, cs, trackX, trackY, trackW);
            float knobX = trackX + trackW * anim;
            float knob = layout.compact ? 8.5F : 10.0F;
            renderer.drawRoundedRect(knobX - knob * 0.5F - 0.7F, trackY + 2.0F - knob * 0.5F - 0.5F,
                    knob + 1.4F, knob + 1.4F, (knob + 1.4F) * 0.5F, fade(CyberPalette.CYAN.withAlpha(0.26F + hover * 0.22F), 1.0F));
            renderer.drawRoundedRect(knobX - knob * 0.5F, trackY + 2.0F - knob * 0.5F, knob, knob, knob * 0.5F,
                    fade(CyberPalette.TEXT_PRIMARY, 1.0F));
            renderer.drawRoundedOutline(knobX - knob * 0.5F, trackY + 2.0F - knob * 0.5F, knob, knob, knob * 0.5F,
                    0.65F, fade(CyberPalette.CYAN.withAlpha(0.72F), 1.0F));
            addClippedHit(trackX, sy, trackW, rowH, HitAction.COLOR_SLIDER, setting, component,
                    viewportTop, viewportBottom);
        }
        return localY + height + (layout.compact ? 7.0F : 9.0F);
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
        float height = layout.compact ? 28.0F : 34.0F;
        renderer.drawRoundedRect(x, y, w, height, 8.0F, fade(RenderColor.rgba(11, 22, 42, 170), 1.0F));
        float size = layout.compact ? 9.5F : 10.8F;
        String label = fitWidth(UiFont.BODY, setting.getName(), w - 16.0F, size);
        UiFont.BODY.draw(label, x + 8.0F, y + (height - UiFont.BODY.getLineHeight(size)) * 0.5F, size,
                fade(CyberPalette.TEXT_SECONDARY, 0.9F));
        return localY + height + 7.0F;
    }

    private void drawDivider(RenderManager renderer, float x, float y, float width, RenderColor accent) {
        float half = width * 0.5F;
        renderer.drawHorizontalGradient(x, y, half, 1.0F, fade(CyberPalette.CYAN.withAlpha(0.52F), 1.0F), fade(CyberPalette.VIOLET.withAlpha(0.52F), 1.0F));
        renderer.drawHorizontalGradient(x + half, y, half, 1.0F, fade(CyberPalette.VIOLET.withAlpha(0.52F), 1.0F), fade(CyberPalette.VIOLET.withAlpha(0.0F), 1.0F));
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
        if (openingBlocked()) {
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
        SETTINGS_SCROLLBAR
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

        private void compute(int screenWidth, int screenHeight, float slide) {
            int margin = screenWidth < 520 || screenHeight < 290 ? 8 : 16;
            panelW = Math.max(0.0F, Math.min(screenWidth - margin * 2.0F, MAX_PANEL_WIDTH));
            panelH = Math.max(0.0F, Math.min(screenHeight - margin * 2.0F, MAX_PANEL_HEIGHT));
            panelX = (screenWidth - panelW) * 0.5F;
            panelY = (screenHeight - panelH) * 0.5F + slide;
            compact = panelW < 620.0F || panelH < 350.0F;
            float padding;
            float gap;
            if (panelW < 400.0F) {
                padding = 6.0F;
                gap = 4.0F;
                radius = 14.0F;
                sideW = clamp(panelW * 0.245F, 74.0F, 128.0F);
                midW = clamp(panelW * 0.32F, 100.0F, 185.0F);
            } else if (compact) {
                padding = 8.0F;
                gap = 6.0F;
                radius = 15.0F;
                sideW = clamp(panelW * 0.215F, 86.0F, 128.0F);
                midW = clamp(panelW * 0.305F, 118.0F, 185.0F);
            } else {
                padding = 18.0F;
                gap = 14.0F;
                radius = 21.0F;
                sideW = clamp(panelW * 0.22F, 170.0F, 200.0F);
                midW = clamp(panelW * 0.31F, 220.0F, 286.0F);
            }
            rightW = Math.max(40.0F, panelW - padding * 2.0F - gap * 2.0F - sideW - midW);
            sideX = panelX + padding;
            midX = sideX + sideW + gap;
            rightX = midX + midW + gap;
            colY = panelY + padding;
            colH = Math.max(0.0F, panelH - padding * 2.0F);
            guiScale = Math.max(1, guiScale);
        }
    }
}

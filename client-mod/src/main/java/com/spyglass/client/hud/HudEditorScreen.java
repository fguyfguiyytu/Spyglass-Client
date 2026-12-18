package com.spyglass.client.hud;

import com.spyglass.client.SpyglassClient;
import com.spyglass.client.clickgui.ColorMath;
import com.spyglass.client.config.ConfigManager;
import com.spyglass.client.notification.NotificationManager;
import com.spyglass.client.render.AnimationManager;
import com.spyglass.client.render.Easing;
import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderManager;
import com.spyglass.client.render.RenderUtils;
import com.spyglass.client.render.font.UiFont;
import com.spyglass.client.hud.components.CrosshairHud;
import com.spyglass.client.hud.components.TargetHud;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Keyboard;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimalist in-game HUD layout editor. Right Control opens/closes it.
 *
 * <p>All HUD components are previewed in place (including dimmed hidden ones)
 * with quiet selection boundaries and small names. Left-drag repositions
 * components, right-click toggles visibility, and the compact bottom toolbar
 * offers contextual show/hide, reset-to-defaults and done actions.</p>
 */
public final class HudEditorScreen extends GuiScreen {
    public static final int TOGGLE_KEY = Keyboard.KEY_RCONTROL;
    private static final float TOOLBAR_HEIGHT = 30.0F;
    private static final float TOOLBAR_BOTTOM_GAP = 8.0F;
    private static final float BUTTON_HEIGHT = 20.0F;
    private static final float BUTTON_RADIUS = 3.0F;
    private static final float BUTTON_TEXT_SIZE = 8.7F;
    private static final float TITLE_SIZE = 10.2F;
    private static final float HINT_SIZE = 8.4F;
    private static final float NAME_SIZE = 8.3F;
    private static final String ANIM_PREFIX = "editor:";
    private static final float OPEN_SECONDS = 0.22F;
    private static final float CLOSE_SECONDS = 0.15F;
    private static final float OPEN_SLIDE_FROM = 5.0F;
    private static final float CLOSE_SLIDE_DISTANCE = 4.0F;

    private final HUDManager hudManager;
    private final AnimationManager animations = AnimationManager.getInstance();
    private final List<HUDManager.LayoutBox> boxes = new ArrayList<HUDManager.LayoutBox>();
    private HUDComponent selected;
    private HUDComponent dragging;
    private boolean started;
    private boolean closing;
    private boolean closeCompleted;
    private boolean closeDispatched;
    private float frameOpacity = 1.0F;
    private float editorSlide;
    private float dragOffsetX;
    private float dragOffsetY;
    private float pointerX;
    private float pointerY;
    private HudAlignment.Result snapGuide;

    private float resetButtonX;
    private float visibilityButtonX;
    private float doneButtonX;
    private float buttonY;
    private float resetButtonWidth;
    private float visibilityButtonWidth;
    private float doneButtonWidth;
    private boolean resetButtonEnabled;
    private boolean visibilityButtonEnabled;

    private static final float PANEL_MARGIN = 6.0F;
    private static final float PANEL_WIDTH_MAX = 154.0F;
    private static final float PANEL_WIDTH_MIN = 126.0F;
    private static final float CONTROL_HEIGHT = 15.0F;
    private static final float PANEL_TEXT = 7.4F;
    private static final RenderColor[] ACCENT_SWATCHES = {
            HudStyle.ACCENT, HudStyle.TEXT_PRIMARY, HudStyle.ACCENT_VIOLET,
            HudStyle.ACCENT_ROSE, HudStyle.STATUS_WARN
    };

    private enum PropertyDrag {
        NONE, SCALE, OPACITY, HUE, CROSS_GAP, CROSS_LENGTH, CROSS_THICKNESS, CROSS_DOT
    }

    private float crossStyleX, crossStyleY, crossStyleW;
    private float crossOutlineX, crossOutlineY, crossOutlineW;
    private float crossGapX, crossGapY, crossGapW;
    private float crossLengthX, crossLengthY, crossLengthW;
    private float crossThicknessX, crossThicknessY, crossThicknessW;
    private float crossDotX, crossDotY, crossDotW;
    private float targetButtonsX, targetButtonsY, targetButtonW;
    private static final String[] TARGET_LABELS = {"Name", "Health", "Distance", "Armor", "Head", "Anim"};

    private PropertyDrag propertyDrag = PropertyDrag.NONE;
    private float panelX;
    private float panelY;
    private float panelWidth;
    private float panelHeight;
    private float controlsX;
    private float controlsW;
    private float visX, visY, visW;
    private float bgX, bgY, bgW;
    private float lockX, lockY, lockW;
    private float upX, upY, upW;
    private float downX, downY, downW;
    private float scaleX, scaleY, scaleW;
    private float opacityX, opacityY, opacityW;
    private float paletteStartX, paletteY, paletteSize;
    private float hueX, hueY, hueW;
    private float resetCompX, resetCompY, resetCompW;

    public HudEditorScreen(HUDManager hudManager) {
        this.hudManager = hudManager;
    }

    @Override
    public void initGui() {
        super.initGui();
        hudManager.setEditModeActive(true);
        dragging = null;
        boxes.clear();
        if (!started) {
            started = true;
            closing = false;
            closeCompleted = false;
            closeDispatched = false;
            animations.releasePrefix(ANIM_PREFIX);
            animations.animateOpacity(ANIM_PREFIX + "open:opacity", 0.0F, 1.0F,
                    OPEN_SECONDS, Easing.EASE_OUT_CUBIC);
            animations.animatePosition(ANIM_PREFIX + "open:slide", 0.0F, OPEN_SLIDE_FROM, 0.0F, 0.0F,
                    OPEN_SECONDS, Easing.EASE_OUT_CUBIC);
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
        hudManager.setEditModeActive(false);
        dragging = null;
        propertyDrag = PropertyDrag.NONE;
        selected = null;
        boxes.clear();
        closing = false;
        closeCompleted = false;
        started = false;
        animations.releasePrefix(ANIM_PREFIX);
        ConfigManager config = SpyglassClient.getConfigManager();
        if (config != null && config.isReady()) {
            config.saveActiveAsync();
        }
    }

    public HUDComponent getSelectedComponent() {
        return selected;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        pointerX = mouseX;
        pointerY = mouseY;
        float delta = hudManager.nextFrameDelta();
        animations.tick(com.spyglass.client.theme.ThemeManager.getInstance().scaleAnimationDelta(delta));
        if (closing) {
            frameOpacity = clamp(animations.getOpacity(ANIM_PREFIX + "close:opacity", 1.0F), 0.0F, 1.0F);
            editorSlide = animations.getPositionY(ANIM_PREFIX + "close:slide", 0.0F);
        } else {
            frameOpacity = clamp(animations.getOpacity(ANIM_PREFIX + "open:opacity", 1.0F), 0.0F, 1.0F);
            editorSlide = animations.getPositionY(ANIM_PREFIX + "open:slide", 0.0F);
        }
        int guiScale = new ScaledResolution(mc).getScaleFactor();
        HUDContext context = new HUDContext(width, height, guiScale, mc.fontRendererObj,
                hudManager.getClickTracker(), true, delta);
        if (selected != null && !hudManager.getComponents().contains(selected)) {
            selected = null;
            dragging = null;
        }
        // Subtle neutral scrim keeps the preview readable without stealing attention.
        RenderManager.getInstance().drawRect(0.0F, 0.0F, width, height,
                HudStyle.EDITOR_SCRIM.multiplyAlpha(frameOpacity));
        panelWidth = clamp(width * 0.34F, PANEL_WIDTH_MIN, PANEL_WIDTH_MAX);
        panelX = width - panelWidth - PANEL_MARGIN;
        panelY = PANEL_MARGIN;
        panelHeight = Math.max(120.0F, height - TOOLBAR_HEIGHT - TOOLBAR_BOTTOM_GAP - PANEL_MARGIN * 2.0F - 8.0F);
        int rightInset = (int) Math.ceil(width - panelX + 4.0F);
        hudManager.renderForEditor(context, dragging, boxes, rightInset);
        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            drawBoundaries(mouseX, mouseY);
            drawAlignmentGuides();
            drawPropertiesPanel();
            drawToolbar();
        }
        if (closing && closeCompleted) {
            dispatchClose();
        }
    }

    private void drawBoundaries(float mx, float my) {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor accent = HudStyle.ACCENT;
        for (int index = 0; index < boxes.size(); index++) {
            HUDManager.LayoutBox box = boxes.get(index);
            HUDComponent component = box.getComponent();
            boolean isSelected = component == selected;
            boolean isHovered = box.contains(mx, my) && !isOverToolbar(mx, my);
            boolean isDragging = dragging == component;
            boolean hidden = !component.isEnabled();
            String componentId = component.getId();
            float select = animations.transitionFloat(ANIM_PREFIX + "select:" + componentId,
                    isSelected ? 1.0F : 0.0F, 0.18F, Easing.EASE_OUT_CUBIC,
                    isSelected ? 1.0F : 0.0F).getValue();
            float hover = animations.transitionFloat(ANIM_PREFIX + "hover:" + componentId,
                    isHovered ? 1.0F : 0.0F, 0.15F, Easing.EASE_OUT_CUBIC,
                    isHovered ? 1.0F : 0.0F).getValue();
            float drag = animations.transitionFloat(ANIM_PREFIX + "drag:" + componentId,
                    isDragging ? 1.0F : 0.0F, 0.13F, Easing.EASE_OUT_CUBIC,
                    isDragging ? 1.0F : 0.0F).getValue();
            float pad = 2.0F + select * 1.0F + drag * 1.1F;
            float bx = box.getX() - pad;
            float by = box.getY() - pad;
            float bw = box.getWidth() + pad * 2.0F;
            float bh = box.getHeight() + pad * 2.0F;
            if (select > 0.01F || drag > 0.01F) {
                RenderColor border = accent.multiplyAlpha(clamp((0.68F + 0.30F * drag) * frameOpacity * select, 0.0F, 1.0F));
                renderer.drawOutline(bx, by, bw, bh, border, HudStyle.stroke());
                float cornerAlpha = clamp((select * 0.95F + drag * 0.05F) * frameOpacity, 0.0F, 1.0F);
                renderer.drawCornerFrame(bx - 1.0F, by - 1.0F, bw + 2.0F, bh + 2.0F, 6.0F,
                        accent.multiplyAlpha(cornerAlpha), HudStyle.stroke() + 0.8F);
            } else if (hover > 0.01F) {
                renderer.drawOutline(bx, by, bw, bh,
                        HudStyle.EDITOR_HOVER.multiplyAlpha(hover * frameOpacity), HudStyle.stroke());
            }
            // Unselected components draw no border; the game world remains clean.

            // Names are auxiliary: show them only for the selected or hovered
            // widget so small adjacent cards never fight over label space.
            if (select <= 0.04F && hover <= 0.04F) {
                continue;
            }
            String label = component.getDisplayName() + (hidden ? "  hidden" : "")
                    + (component.isLocked() ? "  locked" : "");
            float size = NAME_SIZE + 0.25F * select;
            float[] labelPosition = findLabelPosition(box, label, size);
            RenderColor labelColor;
            if (select > 0.04F) {
                labelColor = accent.multiplyAlpha(clamp((0.78F + 0.22F * drag) * frameOpacity * select, 0.0F, 1.0F));
            } else if (hidden) {
                labelColor = HudStyle.TEXT_MUTED.multiplyAlpha(hover * frameOpacity);
            } else {
                labelColor = HudStyle.TEXT_SECONDARY.multiplyAlpha(hover * frameOpacity);
            }
            UiFont.BODY_STRONG.drawWithSubtleShadow(label, labelPosition[0], labelPosition[1], size, labelColor);
        }
    }

    /**
     * Draws alignment guides only while dragging. They disappear on release
     * and when the editor closes, so normal HUD rendering is unaffected.
     */
    private void drawAlignmentGuides() {
        if (dragging == null || snapGuide == null) {
            return;
        }
        RenderManager renderer = RenderManager.getInstance();
        RenderColor guide = HudStyle.ACCENT.multiplyAlpha(0.62F * frameOpacity);
        float canvasW = Math.max(1.0F, panelX - 4.0F);
        float canvasH = height;
        if (snapGuide.hasVerticalGuide()) {
            renderer.drawLine(snapGuide.getGuideX(), 0.0F, snapGuide.getGuideX(), canvasH,
                    guide, HudStyle.stroke());
            renderer.drawCornerFrame(snapGuide.getGuideX() - 3.0F, 2.0F, 6.0F, 6.0F, 3.0F, guide, 1.0F);
        }
        if (snapGuide.hasHorizontalGuide()) {
            renderer.drawLine(0.0F, snapGuide.getGuideY(), canvasW, snapGuide.getGuideY(),
                    guide, HudStyle.stroke());
            renderer.drawCornerFrame(2.0F, snapGuide.getGuideY() - 3.0F, 6.0F, 6.0F, 3.0F, guide, 1.0F);
        }
    }

    /**
     * Finds a quiet spot for a small widget name: preferred above, then below,
     * right or left, skipping spots that would cover another widget's bounds.
     */
    private float[] findLabelPosition(HUDManager.LayoutBox own, String label, float size) {
        float labelW = UiFont.BODY_STRONG.width(label, size);
        float labelH = UiFont.BODY_STRONG.getLineHeight(size);
        float pad = 3.0F;
        float gap = 4.0F;
        float[] xs = {
                own.getX(), own.getX(),
                own.getX() + own.getWidth() + pad + gap,
                own.getX() - pad - gap - labelW
        };
        float[] ys = {
                own.getY() - labelH - gap,
                own.getY() + own.getHeight() + gap,
                own.getY() + (own.getHeight() - labelH) * 0.5F,
                own.getY() + (own.getHeight() - labelH) * 0.5F
        };
        for (int candidate = 0; candidate < xs.length; candidate++) {
            float x = xs[candidate];
            float y = ys[candidate];
            if (x < 3.0F || y < 3.0F || x + labelW > width - 3.0F || y + labelH > height - 3.0F) {
                continue;
            }
            if (!labelCollides(own, x, y, labelW, labelH)) {
                return new float[]{x, y};
            }
        }
        return new float[]{clamp(own.getX() + 4.0F, 3.0F, width - labelW - 3.0F),
                clamp(own.getY() + 4.0F, 3.0F, height - labelH - 3.0F)};
    }

    private boolean labelCollides(HUDManager.LayoutBox own, float x, float y, float labelW, float labelH) {
        float margin = 5.0F;
        for (int index = 0; index < boxes.size(); index++) {
            HUDManager.LayoutBox other = boxes.get(index);
            if (other == own) {
                continue;
            }
            if (x < other.getX() + other.getWidth() + margin
                    && x + labelW > other.getX() - margin
                    && y < other.getY() + other.getHeight() + margin
                    && y + labelH > other.getY() - margin) {
                return true;
            }
        }
        // Keep names clear of the editor's bottom toolbar as well.
        if (buttonY > 0.0F && x < doneButtonX + doneButtonWidth + 10.0F && x + labelW > resetButtonX - 10.0F
                && y + labelH > buttonY - 8.0F && y < buttonY + BUTTON_HEIGHT + 8.0F) {
            return true;
        }
        return false;
    }

    private void drawPropertiesPanel() {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor card = RenderColor.rgba(16, 17, 20, 238).multiplyAlpha(frameOpacity);
        RenderColor border = HudStyle.DIVIDER.multiplyAlpha(frameOpacity);
        renderer.drawRect(panelX, panelY, panelWidth, panelHeight, card);
        renderer.drawOutline(panelX, panelY, panelWidth, panelHeight, border, HudStyle.stroke());

        controlsX = panelX + 8.0F;
        controlsW = panelWidth - 16.0F;
        float titleY = panelY + 7.0F;
        UiFont.BODY_STRONG.draw("PROPERTIES", controlsX, titleY, 8.4F, fadeLocal(HudStyle.ACCENT));
        String count = hudManager.getComponentCount() + " ITEMS";
        UiFont.BODY.draw(count, controlsX + controlsW - UiFont.BODY.width(count, 6.6F), titleY + 0.9F,
                6.6F, fadeLocal(HudStyle.TEXT_MUTED));

        if (selected == null) {
            UiFont.BODY_STRONG.draw("No selection", controlsX, panelY + 27.0F, 9.0F,
                    fadeLocal(HudStyle.TEXT_SECONDARY));
            String[] hints = {"Click a component to edit", "Right-click hides or shows", "Drag to reposition"};
            for (int index = 0; index < hints.length; index++) {
                String hint = hints[index];
                if (UiFont.BODY.width(hint, 7.0F) > controlsW) {
                    hint = "Select a component";
                }
                UiFont.BODY.draw(hint, controlsX, panelY + 42.0F + index * 12.0F, 7.0F,
                        fadeLocal(HudStyle.TEXT_MUTED));
            }
            return;
        }

        RenderColor primary = fadeLocal(HudStyle.TEXT_PRIMARY);
        RenderColor secondary = fadeLocal(HudStyle.TEXT_SECONDARY);
        RenderColor muted = fadeLocal(HudStyle.TEXT_MUTED);
        String selectedName = selected.getDisplayName();
        if (UiFont.BODY_STRONG.width(selectedName, 9.0F) > controlsW) {
            selectedName = ellipsize(UiFont.BODY_STRONG, selectedName, 9.0F, controlsW);
        }
        UiFont.BODY_STRONG.draw(selectedName, controlsX, panelY + 20.5F, 9.0F, primary);

        float cy = panelY + 35.5F;
        float gap = 4.0F;
        visW = (controlsW - gap) * 0.5F;
        bgW = visW;
        visX = controlsX;
        visY = cy;
        bgX = controlsX + visW + gap;
        bgY = cy;
        drawPropertyButton("prop:vis", visX, visY, visW, selected.isEnabled() ? "Visible" : "Hidden",
                selected.isEnabled());
        drawPropertyButton("prop:bg", bgX, bgY, bgW, "Background", selected.isBackgroundEnabled());
        cy += CONTROL_HEIGHT + 4.0F;

        float smallW = (controlsW - gap * 2.0F) / 3.0F;
        lockX = controlsX;
        lockY = cy;
        lockW = smallW;
        upX = controlsX + smallW + gap;
        upY = cy;
        upW = smallW;
        downX = controlsX + (smallW + gap) * 2.0F;
        downY = cy;
        downW = smallW;
        drawPropertyButton("prop:lock", lockX, lockY, lockW, selected.isLocked() ? "Locked" : "Lock",
                selected.isLocked());
        drawPropertyButton("prop:up", upX, upY, upW, "Up", false);
        drawPropertyButton("prop:down", downX, downY, downW, "Down", false);
        cy += CONTROL_HEIGHT + 6.0F;

        scaleX = controlsX;
        scaleW = controlsW;
        float scaleValue = (selected.getScale() - 0.5F) / 2.5F;
        scaleY = drawSliderBlock("Scale", String.format(java.util.Locale.ROOT, "%.2f", selected.getScale()),
                scaleX, cy, scaleW, clamp(scaleValue, 0.0F, 1.0F), -1.0F);
        cy += 21.0F;

        opacityX = controlsX;
        opacityW = controlsW;
        float opacityValue = (selected.getOpacity() - 0.1F) / 0.9F;
        opacityY = drawSliderBlock("Opacity", String.format(java.util.Locale.ROOT, "%d%%",
                        Math.round(selected.getOpacity() * 100.0F)), opacityX, cy, opacityW,
                clamp(opacityValue, 0.0F, 1.0F), -1.0F);
        cy += 21.0F;

        UiFont.BODY.draw("Accent", controlsX, cy, PANEL_TEXT, secondary);
        float swatchGap = 3.0F;
        paletteSize = 9.0F;
        paletteStartX = controlsX + controlsW - (ACCENT_SWATCHES.length * paletteSize
                + (ACCENT_SWATCHES.length - 1) * swatchGap);
        paletteY = cy;
        for (int index = 0; index < ACCENT_SWATCHES.length; index++) {
            float sx = paletteStartX + index * (paletteSize + swatchGap);
            RenderColor swatch = ACCENT_SWATCHES[index].multiplyAlpha(frameOpacity);
            renderer.drawRect(sx, cy, paletteSize, paletteSize, swatch);
            if (selected.getColor().toArgb() == ACCENT_SWATCHES[index].toArgb()) {
                renderer.drawOutline(sx - 1.5F, cy - 1.5F, paletteSize + 3.0F, paletteSize + 3.0F,
                        primary, HudStyle.stroke());
            }
        }
        cy += 14.0F;

        float[] hsv = ColorMath.rgbToHsv(selected.getColor());
        hueX = controlsX;
        hueW = controlsW;
        hueY = drawHueSlider(hsv[0], cy);
        cy += 21.0F;

        if (selected instanceof CrosshairHud) {
            CrosshairHud crosshair = (CrosshairHud) selected;
            float halfW = (controlsW - gap) * 0.5F;
            crossStyleX = controlsX;
            crossStyleY = cy;
            crossStyleW = halfW;
            crossOutlineX = controlsX + halfW + gap;
            crossOutlineY = cy;
            crossOutlineW = halfW;
            drawPropertyButton("cross:style", crossStyleX, crossStyleY, crossStyleW,
                    "Style " + shortStyle(crosshair.getStyle()), true);
            drawPropertyButton("cross:outline", crossOutlineX, crossOutlineY, crossOutlineW, "Outline",
                    crosshair.hasOutline());
            cy += CONTROL_HEIGHT + 5.0F;

            crossGapX = controlsX; crossGapW = controlsW;
            crossGapY = drawSliderBlock("Gap", String.format(java.util.Locale.ROOT, "%.2f px", crosshair.getGap()),
                    crossGapX, cy, crossGapW, clamp(crosshair.getGap() / CrosshairHud.MAX_GAP, 0.0F, 1.0F), -1.0F);
            cy += 21.0F;
            crossLengthX = controlsX; crossLengthW = controlsW;
            crossLengthY = drawSliderBlock("Length", String.format(java.util.Locale.ROOT, "%.2f px", crosshair.getLength()),
                    crossLengthX, cy, crossLengthW, clamp((crosshair.getLength() - 1.0F) / (CrosshairHud.MAX_LENGTH - 1.0F), 0.0F, 1.0F), -1.0F);
            cy += 21.0F;
            crossThicknessX = controlsX; crossThicknessW = controlsW;
            crossThicknessY = drawSliderBlock("Thickness", String.format(java.util.Locale.ROOT, "%.2f px", crosshair.getThickness()),
                    crossThicknessX, cy, crossThicknessW, clamp((crosshair.getThickness() - 0.5F) / (CrosshairHud.MAX_THICKNESS - 0.5F), 0.0F, 1.0F), -1.0F);
            cy += 21.0F;
            crossDotX = controlsX; crossDotW = controlsW;
            crossDotY = drawSliderBlock("Dot Size", String.format(java.util.Locale.ROOT, "%.2f px", crosshair.getDotSize()),
                    crossDotX, cy, crossDotW, clamp((crosshair.getDotSize() - 1.0F) / (CrosshairHud.MAX_DOT - 1.0F), 0.0F, 1.0F), -1.0F);
            cy += 23.0F;
        } else if (selected instanceof TargetHud) {
            TargetHud target = (TargetHud) selected;
            targetButtonsX = controlsX;
            targetButtonsY = cy;
            targetButtonW = (controlsW - gap) * 0.5F;
            boolean[] states = {target.isShowName(), target.isShowHealth(), target.isShowDistance(),
                    target.isShowArmor(), target.isShowPlayerHead(), target.isHealthAnimation()};
            for (int index = 0; index < TARGET_LABELS.length; index++) {
                int column = index % 2;
                int row = index / 2;
                drawPropertyButton("target:" + index, targetButtonsX + column * (targetButtonW + gap),
                        targetButtonsY + row * (CONTROL_HEIGHT + 4.0F), targetButtonW, TARGET_LABELS[index], states[index]);
            }
            cy += 3.0F * (CONTROL_HEIGHT + 4.0F) + 3.0F;
        }

        if (panelHeight >= 178.0F) {
            String position = String.format(java.util.Locale.ROOT, "Position  X %.3f   Y %.3f",
                    selected.getPositionX(), selected.getPositionY());
            UiFont.BODY.draw(position, controlsX, cy, 6.8F, muted);
            cy += 11.0F;
        }

        resetCompX = controlsX;
        resetCompY = cy;
        resetCompW = controlsW;
        drawPropertyButton("prop:reset", resetCompX, resetCompY, resetCompW, "Reset component", false);
    }

    private float drawSliderBlock(String label, String value, float x, float y, float width,
                                  float fraction, float unused) {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor secondary = fadeLocal(HudStyle.TEXT_SECONDARY);
        RenderColor muted = fadeLocal(HudStyle.TEXT_MUTED);
        RenderColor accent = fadeLocal(HudStyle.ACCENT);
        UiFont.BODY.draw(label, x, y, PANEL_TEXT, secondary);
        UiFont.BODY.draw(value, x + width - UiFont.BODY.width(value, 7.2F), y, 7.2F, muted);
        float trackY = y + 10.5F;
        float trackH = 1.5F;
        renderer.drawRect(x, trackY + 1.0F, width, trackH, fadeLocal(HudStyle.DIVIDER));
        float fillWidth = width * clamp(fraction, 0.0F, 1.0F);
        if (fraction > 0.001F) {
            renderer.drawRect(x, trackY, fillWidth, 3.0F, accent);
        }
        float knobX = x + width * clamp(fraction, 0.0F, 1.0F);
        renderer.drawRect(knobX - 1.5F, trackY - 2.0F, 3.0F, 8.0F, fadeLocal(HudStyle.TEXT_PRIMARY));
        return trackY;
    }

    private float drawHueSlider(float hueDegrees, float y) {
        RenderManager renderer = RenderManager.getInstance();
        RenderColor secondary = fadeLocal(HudStyle.TEXT_SECONDARY);
        RenderColor muted = fadeLocal(HudStyle.TEXT_MUTED);
        float fraction = clamp(hueDegrees / 360.0F, 0.0F, 1.0F);
        UiFont.BODY.draw("Hue", hueX, y, PANEL_TEXT, secondary);
        String degree = Math.round(hueDegrees) + " deg";
        UiFont.BODY.draw(degree, hueX + hueW - UiFont.BODY.width(degree, 7.2F), y, 7.2F, muted);
        float trackY = y + 10.5F;
        float trackH = 3.0F;
        int segments = 12;
        float segmentWidth = hueW / segments;
        for (int index = 0; index < segments; index++) {
            RenderColor from = ColorMath.hsvToColor(index * 360.0F / segments, 0.58F, 0.86F, 255)
                    .multiplyAlpha(frameOpacity);
            RenderColor to = ColorMath.hsvToColor((index + 1) * 360.0F / segments, 0.58F, 0.86F, 255)
                    .multiplyAlpha(frameOpacity);
            float sx = hueX + index * segmentWidth;
            renderer.drawHorizontalGradient(sx, trackY, segmentWidth + 0.4F, trackH, from, to);
        }
        renderer.drawLine(hueX, trackY + trackH + 0.5F, hueX + hueW, trackY + trackH + 0.5F,
                fadeLocal(HudStyle.DIVIDER), HudStyle.stroke());
        float knobX = hueX + hueW * fraction;
        renderer.drawRect(knobX - 1.5F, trackY - 2.0F, 3.0F, 8.0F, fadeLocal(HudStyle.TEXT_PRIMARY));
        return trackY;
    }

    private void drawPropertyButton(String key, float x, float y, float width, String label, boolean active) {
        RenderManager renderer = RenderManager.getInstance();
        boolean enabled = selected != null;
        boolean hovered = enabled && pointInRect(pointerX, pointerY, x, y, width, CONTROL_HEIGHT);
        float hover = animations.transitionFloat(ANIM_PREFIX + key, hovered ? 1.0F : 0.0F,
                0.12F, Easing.EASE_OUT_CUBIC, hovered ? 1.0F : 0.0F).getValue();
        RenderColor fill;
        RenderColor text;
        RenderColor frame = HudStyle.DIVIDER.multiplyAlpha(frameOpacity);
        if (!enabled) {
            fill = RenderColor.rgba(27, 29, 33, 110).multiplyAlpha(frameOpacity);
            text = fadeLocal(HudStyle.TEXT_MUTED);
        } else if (active) {
            fill = HudStyle.ACCENT.withAlpha(Math.round((0.16F + hover * 0.06F) * 255.0F)).multiplyAlpha(frameOpacity);
            frame = fadeLocal(HudStyle.ACCENT);
            text = fadeLocal(HudStyle.TEXT_PRIMARY);
        } else {
            fill = RenderColor.rgba(27, 29, 33, 160).multiplyAlpha((0.75F + hover * 0.25F) * frameOpacity);
            frame = RenderColor.lerp(HudStyle.DIVIDER, HudStyle.TEXT_SECONDARY, hover * 0.5F).multiplyAlpha(frameOpacity);
            text = fadeLocal(RenderColor.lerp(HudStyle.TEXT_SECONDARY, HudStyle.TEXT_PRIMARY, hover));
        }
        renderer.drawRect(x, y, width, CONTROL_HEIGHT, fill);
        renderer.drawOutline(x, y, width, CONTROL_HEIGHT, frame, HudStyle.stroke());
        if (enabled && active) {
            renderer.drawRect(x, y, 1.6F, CONTROL_HEIGHT, fadeLocal(HudStyle.ACCENT));
        }
        String shown = ellipsize(UiFont.BODY_STRONG, label, 7.1F, width - 4.0F);
        float tw = UiFont.BODY_STRONG.width(shown, 7.1F);
        float th = UiFont.BODY_STRONG.getLineHeight(7.1F);
        UiFont.BODY_STRONG.draw(shown, x + (width - tw) * 0.5F, y + (CONTROL_HEIGHT - th) * 0.5F + 0.1F, 7.1F, text);
    }

    private static String shortStyle(CrosshairHud.CrosshairStyle style) {
        switch (style) {
            case CROSS:
                return "Cross";
            case DOT:
                return "Dot";
            case CROSS_DOT:
            default:
                return "CrossDot";
        }
    }

    private static String ellipsize(UiFont font, String text, float size, float maxWidth) {
        if (text == null || font.width(text, size) <= maxWidth) {
            return text == null ? "" : text;
        }
        String result = text;
        while (result.length() > 1 && font.width(result + "..", size) > maxWidth) {
            result = result.substring(0, result.length() - 1);
        }
        return result + "..";
    }

    private static boolean pointInRect(float px, float py, float x, float y, float width, float height) {
        return px >= x && px < x + width && py >= y && py < y + height;
    }

    private boolean isOverPanel(float mx, float my) {
        return pointInRect(mx, my, panelX, panelY, panelWidth, panelHeight);
    }

    private void handlePanelClick(float mx, float my) {
        if (selected == null) {
            return;
        }
        if (pointInRect(mx, my, visX, visY, visW, CONTROL_HEIGHT)) {
            selected.toggle();
            dragging = null;
        } else if (pointInRect(mx, my, bgX, bgY, bgW, CONTROL_HEIGHT)) {
            selected.toggleBackground();
            dragging = null;
        } else if (pointInRect(mx, my, lockX, lockY, lockW, CONTROL_HEIGHT)) {
            selected.setLocked(!selected.isLocked());
            dragging = null;
        } else if (pointInRect(mx, my, upX, upY, upW, CONTROL_HEIGHT)) {
            hudManager.moveComponentOrder(selected, 1);
            dragging = null;
        } else if (pointInRect(mx, my, downX, downY, downW, CONTROL_HEIGHT)) {
            hudManager.moveComponentOrder(selected, -1);
            dragging = null;
        } else if (pointInRect(mx, my, paletteStartX, paletteY, paletteSize * ACCENT_SWATCHES.length + 3.0F * 4.0F,
                paletteSize)) {
            int index = (int) ((mx - paletteStartX) / (paletteSize + 3.0F));
            if (index >= 0 && index < ACCENT_SWATCHES.length) {
                selected.setColor(ACCENT_SWATCHES[index]);
            }
        } else if (mx >= scaleX && mx <= scaleX + scaleW && my >= scaleY - 5.0F && my <= scaleY + 7.0F) {
            propertyDrag = PropertyDrag.SCALE;
            updatePropertyDrag(mx);
        } else if (mx >= opacityX && mx <= opacityX + opacityW && my >= opacityY - 5.0F && my <= opacityY + 7.0F) {
            propertyDrag = PropertyDrag.OPACITY;
            updatePropertyDrag(mx);
        } else if (mx >= hueX && mx <= hueX + hueW && my >= hueY - 5.0F && my <= hueY + 7.0F) {
            propertyDrag = PropertyDrag.HUE;
            updatePropertyDrag(mx);
        } else if (selected instanceof CrosshairHud) {
            CrosshairHud crosshair = (CrosshairHud) selected;
            if (pointInRect(mx, my, crossStyleX, crossStyleY, crossStyleW, CONTROL_HEIGHT)) {
                CrosshairHud.CrosshairStyle current = crosshair.getStyle();
                crosshair.setStyle(current == CrosshairHud.CrosshairStyle.CROSS ? CrosshairHud.CrosshairStyle.DOT
                        : current == CrosshairHud.CrosshairStyle.DOT ? CrosshairHud.CrosshairStyle.CROSS_DOT
                        : CrosshairHud.CrosshairStyle.CROSS);
                dragging = null;
            } else if (pointInRect(mx, my, crossOutlineX, crossOutlineY, crossOutlineW, CONTROL_HEIGHT)) {
                crosshair.setOutline(!crosshair.hasOutline());
                dragging = null;
            } else if (overSlider(mx, my, crossGapX, crossGapY, crossGapW)) {
                propertyDrag = PropertyDrag.CROSS_GAP;
                updatePropertyDrag(mx);
            } else if (overSlider(mx, my, crossLengthX, crossLengthY, crossLengthW)) {
                propertyDrag = PropertyDrag.CROSS_LENGTH;
                updatePropertyDrag(mx);
            } else if (overSlider(mx, my, crossThicknessX, crossThicknessY, crossThicknessW)) {
                propertyDrag = PropertyDrag.CROSS_THICKNESS;
                updatePropertyDrag(mx);
            } else if (overSlider(mx, my, crossDotX, crossDotY, crossDotW)) {
                propertyDrag = PropertyDrag.CROSS_DOT;
                updatePropertyDrag(mx);
            } else if (pointInRect(mx, my, resetCompX, resetCompY, resetCompW, CONTROL_HEIGHT)) {
                handleResetComponent();
            }
        } else if (selected instanceof TargetHud && pointInRect(mx, my, targetButtonsX, targetButtonsY,
                targetButtonW * 2.0F + 4.0F, 3.0F * (CONTROL_HEIGHT + 4.0F))) {
            TargetHud target = (TargetHud) selected;
            int column = mx >= targetButtonsX + targetButtonW + 4.0F ? 1 : 0;
            int row = (int) Math.floor((my - targetButtonsY) / (CONTROL_HEIGHT + 4.0F));
            int index = row * 2 + column;
            if (row >= 0 && row < 3 && index >= 0 && index < TARGET_LABELS.length
                    && pointInRect(mx, my, targetButtonsX + column * (targetButtonW + 4.0F),
                    targetButtonsY + row * (CONTROL_HEIGHT + 4.0F), targetButtonW, CONTROL_HEIGHT)) {
                switch (index) {
                    case 0: target.setShowName(!target.isShowName()); break;
                    case 1: target.setShowHealth(!target.isShowHealth()); break;
                    case 2: target.setShowDistance(!target.isShowDistance()); break;
                    case 3: target.setShowArmor(!target.isShowArmor()); break;
                    case 4: target.setShowPlayerHead(!target.isShowPlayerHead()); break;
                    case 5: target.setHealthAnimation(!target.isHealthAnimation()); break;
                    default: break;
                }
                dragging = null;
            }
        } else if (pointInRect(mx, my, resetCompX, resetCompY, resetCompW, CONTROL_HEIGHT)) {
            handleResetComponent();
        }
    }

    private static boolean overSlider(float mx, float my, float x, float y, float width) {
        return mx >= x && mx <= x + width && my >= y - 5.0F && my <= y + 7.0F;
    }

    private void handleResetComponent() {
        String name = selected.getDisplayName();
        selected.resetComponentDefaults();
        dragging = null;
        NotificationManager.success("HUD", name + " reset to defaults");
    }

    private void updatePropertyDrag(float mx) {
        if (selected == null || propertyDrag == PropertyDrag.NONE) {
            return;
        }
        if (propertyDrag == PropertyDrag.SCALE) {
            float fraction = clamp((mx - scaleX) / Math.max(1.0F, scaleW), 0.0F, 1.0F);
            float value = 0.5F + fraction * 2.5F;
            selected.setScale(Math.round(value * 20.0F) / 20.0F);
        } else if (propertyDrag == PropertyDrag.OPACITY) {
            float fraction = clamp((mx - opacityX) / Math.max(1.0F, opacityW), 0.0F, 1.0F);
            float value = 0.1F + fraction * 0.9F;
            selected.setOpacity(Math.round(value * 20.0F) / 20.0F);
        } else if (propertyDrag == PropertyDrag.HUE) {
            float fraction = clamp((mx - hueX) / Math.max(1.0F, hueW), 0.0F, 1.0F);
            int alpha = selected.getColor().getAlpha();
            selected.setColor(ColorMath.hsvToColor(fraction * 360.0F, 0.58F, 0.86F, alpha));
        } else if (selected instanceof CrosshairHud) {
            CrosshairHud crosshair = (CrosshairHud) selected;
            if (propertyDrag == PropertyDrag.CROSS_GAP) {
                float fraction = clamp((mx - crossGapX) / Math.max(1.0F, crossGapW), 0.0F, 1.0F);
                crosshair.setGap(Math.round(fraction * CrosshairHud.MAX_GAP * 20.0F) / 20.0F);
            } else if (propertyDrag == PropertyDrag.CROSS_LENGTH) {
                float fraction = clamp((mx - crossLengthX) / Math.max(1.0F, crossLengthW), 0.0F, 1.0F);
                crosshair.setLength(Math.round((1.0F + fraction * (CrosshairHud.MAX_LENGTH - 1.0F)) * 20.0F) / 20.0F);
            } else if (propertyDrag == PropertyDrag.CROSS_THICKNESS) {
                float fraction = clamp((mx - crossThicknessX) / Math.max(1.0F, crossThicknessW), 0.0F, 1.0F);
                crosshair.setThickness(Math.round((0.5F + fraction * (CrosshairHud.MAX_THICKNESS - 0.5F)) * 20.0F) / 20.0F);
            } else if (propertyDrag == PropertyDrag.CROSS_DOT) {
                float fraction = clamp((mx - crossDotX) / Math.max(1.0F, crossDotW), 0.0F, 1.0F);
                crosshair.setDotSize(Math.round((1.0F + fraction * (CrosshairHud.MAX_DOT - 1.0F)) * 20.0F) / 20.0F);
            }
        }
    }

    private void drawToolbar() {
        RenderManager renderer = RenderManager.getInstance();
        boolean showHint = width >= 660;
        String title = showHint ? "HUD EDITOR" : "HUD";
        String hint = "Drag to move  |  Right-click to show or hide";
        resetButtonEnabled = true;
        visibilityButtonEnabled = selected != null;
        String visibilityLabel = selected != null && !selected.isEnabled() ? "Show" : "Hide";
        String resetLabel = "Reset";
        String doneLabel = "Done";
        float titleW = UiFont.BODY_STRONG.width(title, TITLE_SIZE);
        float hintW = showHint ? UiFont.BODY.width(hint, HINT_SIZE) : 0.0F;
        resetButtonWidth = (float) Math.ceil(UiFont.BODY_STRONG.width(resetLabel, BUTTON_TEXT_SIZE)) + 16.0F;
        visibilityButtonWidth = Math.max(34.0F,
                (float) Math.ceil(UiFont.BODY_STRONG.width("Show", BUTTON_TEXT_SIZE)) + 16.0F);
        doneButtonWidth = (float) Math.ceil(UiFont.BODY_STRONG.width(doneLabel, BUTTON_TEXT_SIZE)) + 16.0F;
        float innerGap = 4.0F;
        float sectionGap = 9.0F;
        float padding = 9.0F;
        float buttonsW = resetButtonWidth + visibilityButtonWidth + doneButtonWidth + innerGap * 2.0F;
        float totalW = padding * 2.0F + titleW + sectionGap + buttonsW + (showHint ? hintW + sectionGap * 2.0F : 0.0F);
        float barX = Math.round((width - totalW) * 0.5F);
        float barY = Math.round(height - TOOLBAR_BOTTOM_GAP - TOOLBAR_HEIGHT + editorSlide);
        float barW = totalW;
        float barH = TOOLBAR_HEIGHT;

        renderer.drawRect(barX, barY, barW, barH, RenderColor.rgba(16, 17, 20, 238).multiplyAlpha(frameOpacity));
        renderer.drawOutline(barX, barY, barW, barH, HudStyle.DIVIDER.multiplyAlpha(frameOpacity), HudStyle.stroke());
        float titleY = barY + (barH - UiFont.BODY_STRONG.getLineHeight(TITLE_SIZE)) * 0.5F;
        float cursorX = barX + padding;
        UiFont.BODY_STRONG.draw(title, cursorX, titleY, TITLE_SIZE, fadeLocal(HudStyle.ACCENT));
        cursorX += titleW + sectionGap;
        if (showHint) {
            float hintY = barY + (barH - UiFont.BODY.getLineHeight(HINT_SIZE)) * 0.5F + 0.2F;
            UiFont.BODY.draw(hint, cursorX, hintY, HINT_SIZE, fadeLocal(HudStyle.TEXT_SECONDARY));
            cursorX += hintW + sectionGap;
        }
        buttonY = barY + (barH - BUTTON_HEIGHT) * 0.5F;
        resetButtonX = cursorX;
        cursorX += resetButtonWidth + innerGap;
        visibilityButtonX = cursorX;
        cursorX += visibilityButtonWidth + innerGap;
        doneButtonX = cursorX;
        drawToolbarButton(renderer, "reset", resetButtonX, resetButtonWidth, resetLabel, true, false);
        drawToolbarButton(renderer, "visibility", visibilityButtonX, visibilityButtonWidth, visibilityLabel,
                visibilityButtonEnabled, false);
        drawToolbarButton(renderer, "done", doneButtonX, doneButtonWidth, doneLabel, true, true);
    }

    private void drawToolbarButton(RenderManager renderer, String key, float x, float width, String label,
                                   boolean enabled, boolean primary) {
        boolean hovered = enabled && isOverButton(x, width, pointerX, pointerY);
        float hover = animations.transitionFloat(ANIM_PREFIX + "button:" + key,
                hovered ? 1.0F : 0.0F, 0.12F, Easing.EASE_OUT_CUBIC, hovered ? 1.0F : 0.0F).getValue();
        RenderColor fill;
        RenderColor text;
        RenderColor frame = HudStyle.DIVIDER.multiplyAlpha(frameOpacity);
        if (!enabled) {
            fill = RenderColor.rgba(27, 29, 33, 110).multiplyAlpha(frameOpacity);
            text = fadeLocal(HudStyle.TEXT_MUTED);
        } else if (primary) {
            fill = HudStyle.ACCENT.withAlpha(Math.round((0.18F + hover * 0.08F) * 255.0F)).multiplyAlpha(frameOpacity);
            frame = fadeLocal(HudStyle.ACCENT);
            text = fadeLocal(HudStyle.TEXT_PRIMARY);
        } else {
            fill = RenderColor.rgba(27, 29, 33, 170).multiplyAlpha((0.8F + hover * 0.2F) * frameOpacity);
            frame = RenderColor.lerp(HudStyle.DIVIDER, HudStyle.TEXT_SECONDARY, hover * 0.5F).multiplyAlpha(frameOpacity);
            text = fadeLocal(RenderColor.lerp(HudStyle.TEXT_SECONDARY, HudStyle.TEXT_PRIMARY, hover));
        }
        renderer.drawRect(x, buttonY, width, BUTTON_HEIGHT, fill);
        renderer.drawOutline(x, buttonY, width, BUTTON_HEIGHT, frame, HudStyle.stroke());
        float textW = UiFont.BODY_STRONG.width(label, BUTTON_TEXT_SIZE);
        float textH = UiFont.BODY_STRONG.getLineHeight(BUTTON_TEXT_SIZE);
        UiFont.BODY_STRONG.draw(label, x + (width - textW) * 0.5F, buttonY + (BUTTON_HEIGHT - textH) * 0.5F + 0.1F,
                BUTTON_TEXT_SIZE, text);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        pointerX = mouseX;
        pointerY = mouseY;
        if (closing) {
            return;
        }
        if (isOverPanel(mouseX, mouseY)) {
            if (mouseButton == 0) {
                handlePanelClick(mouseX, mouseY);
            }
            return;
        }
        if (mouseButton == 0 && isOverToolbar(mouseX, mouseY)) {
            propertyDrag = PropertyDrag.NONE;
            if (resetButtonEnabled && isOverButton(resetButtonX, resetButtonWidth, mouseX, mouseY)) {
                dragging = null;
                hudManager.resetDefaultLayout();
                NotificationManager.success("HUD", "Layout reset to defaults");
            } else if (visibilityButtonEnabled
                    && isOverButton(visibilityButtonX, visibilityButtonWidth, mouseX, mouseY)) {
                selected.toggle();
                dragging = null;
            } else if (isOverButton(doneButtonX, doneButtonWidth, mouseX, mouseY)) {
                closeEditor();
            }
            return;
        }
        HUDManager.LayoutBox hit = findBox(mouseX, mouseY);
        if (mouseButton == 1) {
            if (hit != null) {
                selected = hit.getComponent();
                selected.toggle();
                dragging = null;
            }
            return;
        }
        if (mouseButton != 0) {
            return;
        }
        if (hit == null) {
            selected = null;
            dragging = null;
            snapGuide = null;
            propertyDrag = PropertyDrag.NONE;
            return;
        }
        selected = hit.getComponent();
        propertyDrag = PropertyDrag.NONE;
        snapGuide = null;
        if (selected.isDraggable() && !selected.isLocked()) {
            dragging = selected;
            dragOffsetX = mouseX - hit.getX();
            dragOffsetY = mouseY - hit.getY();
        } else {
            dragging = null;
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        pointerX = mouseX;
        pointerY = mouseY;
        if (closing || clickedMouseButton != 0) {
            return;
        }
        if (propertyDrag != PropertyDrag.NONE) {
            updatePropertyDrag(mouseX);
            return;
        }
        if (dragging == null) {
            return;
        }
        int canvasWidth = Math.max(1, Math.round(panelX - 4.0F));
        for (int index = 0; index < boxes.size(); index++) {
            HUDManager.LayoutBox box = boxes.get(index);
            if (box.getComponent() == dragging) {
                float desiredX = mouseX - dragOffsetX;
                float desiredY = mouseY - dragOffsetY;
                List<float[]> others = new ArrayList<float[]>();
                for (int otherIndex = 0; otherIndex < boxes.size(); otherIndex++) {
                    HUDManager.LayoutBox other = boxes.get(otherIndex);
                    if (other != box) {
                        others.add(new float[]{other.getX(), other.getY(), other.getWidth(), other.getHeight()});
                    }
                }
                snapGuide = HudAlignment.snap(desiredX, desiredY, box.getWidth(), box.getHeight(),
                        others, canvasWidth, height, 4.0F);
                dragging.setPositionFromPixels(snapGuide.getX(), snapGuide.getY(), canvasWidth, height,
                        box.getWidth(), box.getHeight());
                break;
            }
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (state == 0) {
            dragging = null;
            snapGuide = null;
            propertyDrag = PropertyDrag.NONE;
        }
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (closing) {
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE || keyCode == TOGGLE_KEY) {
            closeEditor();
        }
    }

    private void closeEditor() {
        if (closing) {
            return;
        }
        closing = true;
        closeCompleted = false;
        closeDispatched = false;
        dragging = null;
        propertyDrag = PropertyDrag.NONE;
        float currentOpacity = Math.max(0.0F, animations.getOpacity(ANIM_PREFIX + "open:opacity", frameOpacity));
        float currentSlide = animations.getPositionY(ANIM_PREFIX + "open:slide", editorSlide);
        animations.animateOpacity(ANIM_PREFIX + "close:opacity", currentOpacity, 0.0F,
                CLOSE_SECONDS, Easing.EASE_IN_QUAD, new Runnable() {
                    @Override
                    public void run() {
                        closeCompleted = true;
                    }
                });
        animations.animatePosition(ANIM_PREFIX + "close:slide", 0.0F, currentSlide, 0.0F,
                currentSlide + CLOSE_SLIDE_DISTANCE, CLOSE_SECONDS, Easing.EASE_IN_QUAD);
    }

    private void dispatchClose() {
        if (!closeDispatched) {
            closeDispatched = true;
            if (mc != null) {
                mc.displayGuiScreen(null);
            }
        }
    }

    private HUDManager.LayoutBox findBox(float mx, float my) {
        for (int index = boxes.size() - 1; index >= 0; index--) {
            HUDManager.LayoutBox box = boxes.get(index);
            if (box.contains(mx, my)) {
                return box;
            }
        }
        return null;
    }

    private boolean isOverToolbar(float mx, float my) {
        if (buttonY <= 0.0F) {
            return false;
        }
        return my >= buttonY - 5.0F && my <= buttonY + BUTTON_HEIGHT + 5.0F
                && mx >= resetButtonX - 6.0F && mx <= doneButtonX + doneButtonWidth + 6.0F;
    }

    private boolean isOverButton(float x, float width, float mx, float my) {
        return mx >= x && mx < x + width && my >= buttonY && my < buttonY + BUTTON_HEIGHT;
    }

    private RenderColor fadeLocal(RenderColor color) {
        return color.multiplyAlpha(clamp(frameOpacity, 0.0F, 1.0F));
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}

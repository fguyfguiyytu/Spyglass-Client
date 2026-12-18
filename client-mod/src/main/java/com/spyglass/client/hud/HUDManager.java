package com.spyglass.client.hud;

import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Registry, layout engine and render coordinator for HUD components.
 *
 * <p>Each enabled component is measured in unscaled GUI pixels, fitted and
 * scaled against Minecraft's current {@link HUDContext}, positioned with its
 * normalised coordinates, and rendered under a single
 * {@link RenderUtils.RenderBatch}. The batch captures GL state once per frame
 * and restores it after every component has drawn.</p>
 */
public final class HUDManager {
    private static final Logger LOGGER = LogManager.getLogger("spyglassclient-hud");

    private final List<HUDComponent> components = new ArrayList<HUDComponent>();
    private final Map<String, HUDComponent> componentsById = new LinkedHashMap<String, HUDComponent>();
    private final List<HUDComponent> snapshotScratch = new ArrayList<HUDComponent>();
    private final List<Placement> placementScratch = new ArrayList<Placement>();
    private final List<Placement> placementPool = new ArrayList<Placement>();
    private final ClickTracker clickTracker;

    private long lastFrameNanos;
    private int lastScreenWidth;
    private int lastScreenHeight;
    private int lastRightInset;
    private volatile boolean editModeActive;

    public HUDManager() {
        this(new ClickTracker());
    }

    public HUDManager(ClickTracker clickTracker) {
        this.clickTracker = Objects.requireNonNull(clickTracker, "Click tracker must not be null");
    }

    /**
     * Registers a component under its id. Ids are unique ignoring case and
     * surrounding whitespace; registration order is preserved.
     */
    public void register(HUDComponent component) {
        Objects.requireNonNull(component, "HUD component must not be null");
        String key = normalizeId(component.getId());
        HUDComponent existing = componentsById.get(key);
        if (existing != null) {
            throw new IllegalArgumentException(
                    "A HUD component with id '" + existing.getId() + "' is already registered");
        }
        componentsById.put(key, component);
        components.add(component);
    }

    public void registerAll(HUDComponent... components) {
        Objects.requireNonNull(components, "Components must not be null");
        for (HUDComponent component : components) {
            register(component);
        }
    }

    public boolean unregister(HUDComponent component) {
        if (component == null) {
            return false;
        }
        String key = normalizeId(component.getId());
        if (componentsById.get(key) != component) {
            return false;
        }
        component.setEnabled(false);
        componentsById.remove(key);
        components.remove(component);
        return true;
    }

    /**
     * Finds a component by id, ignoring case and surrounding whitespace.
     *
     * @return the component, or {@code null} when no component has that id
     */
    public HUDComponent getComponentById(String id) {
        if (id == null) {
            return null;
        }
        String key = normalizeId(id);
        return key.isEmpty() ? null : componentsById.get(key);
    }

    /**
     * Returns an unmodifiable snapshot of all components in registration order.
     */
    public List<HUDComponent> getComponents() {
        return Collections.unmodifiableList(new ArrayList<HUDComponent>(components));
    }

    public List<HUDComponent> getEnabledComponents() {
        List<HUDComponent> enabled = new ArrayList<HUDComponent>();
        for (HUDComponent component : components) {
            if (component.isEnabled()) {
                enabled.add(component);
            }
        }
        return Collections.unmodifiableList(enabled);
    }

    public int getComponentCount() {
        return components.size();
    }

    public ClickTracker getClickTracker() {
        return clickTracker;
    }

    public boolean isEditModeActive() {
        return editModeActive;
    }

    public void setEditModeActive(boolean editModeActive) {
        this.editModeActive = editModeActive;
    }

    /**
     * Restores every registered component to its default position, scale,
     * opacity, background visibility, accent colour and enabled state.
     */
    public void resetDefaultLayout() {
        for (int index = 0; index < components.size(); index++) {
            HUDComponent component = components.get(index);
            component.resetComponentDefaults();
            component.enable();
        }
    }

    /**
     * Returns components sorted by ascending layer, keeping registration order
     * for equal layers. Used by the renderer and the editor hit-testing.
     */
    public List<HUDComponent> getOrderedComponents() {
        List<HUDComponent> ordered = new ArrayList<HUDComponent>(components);
        Collections.sort(ordered, new java.util.Comparator<HUDComponent>() {
            @Override
            public int compare(HUDComponent first, HUDComponent second) {
                int byLayer = Integer.compare(first.getLayer(), second.getLayer());
                if (byLayer != 0) {
                    return byLayer;
                }
                return Integer.compare(components.indexOf(first), components.indexOf(second));
            }
        });
        return Collections.unmodifiableList(ordered);
    }

    /**
     * Moves a component one step forward (higher layer) or backward in draw
     * order and normalises all layers to a contiguous range.
     */
    public boolean moveComponentOrder(HUDComponent component, int direction) {
        if (component == null || (direction != 1 && direction != -1)) {
            return false;
        }
        List<HUDComponent> ordered = new ArrayList<HUDComponent>(getOrderedComponents());
        int index = ordered.indexOf(component);
        int target = index + direction;
        if (index < 0 || target < 0 || target >= ordered.size()) {
            return false;
        }
        Collections.swap(ordered, index, target);
        for (int position = 0; position < ordered.size(); position++) {
            ordered.get(position).setLayer(position);
        }
        return true;
    }

    /**
     * Records a physical mouse press forwarded by the Forge input adapter.
     */
    public void recordMouseClick(int button) {
        clickTracker.recordClick(button);
    }

    /**
     * Captures the current GUI metrics and renders the HUD. Must be called on
     * the client render thread during a Forge overlay rendering callback.
     */
    public void render(int screenWidth, int screenHeight, int guiScaleFactor, FontRenderer fontRenderer) {
        float delta = nextFrameDelta();
        render(new HUDContext(screenWidth, screenHeight, guiScaleFactor, fontRenderer, clickTracker, false, delta));
    }

    /**
     * Renders all visible components for one frame.
     */
    public void render(HUDContext context) {
        renderInternal(context, null, null, 0);
    }

    /**
     * Renders all components (including dimmed previews of disabled or empty
     * widgets) for HUD Edit Mode and populates {@code outBoxes} with their
     * resolved screen-space bounds.
     */
    public void renderForEditor(HUDContext context, HUDComponent draggedComponent, List<LayoutBox> outBoxes) {
        renderForEditor(context, draggedComponent, outBoxes, 0);
    }

    /**
     * Editor preview variant that reserves a right-hand properties panel by
     * laying widgets out inside the remaining canvas width.
     */
    public void renderForEditor(HUDContext context, HUDComponent draggedComponent,
                                List<LayoutBox> outBoxes, int rightInset) {
        Objects.requireNonNull(outBoxes, "Output box list must not be null");
        outBoxes.clear();
        renderInternal(context, draggedComponent, outBoxes, Math.max(0, Math.min(context.getScreenWidth() - 1, rightInset)));
    }

    private void renderInternal(HUDContext context, HUDComponent draggedComponent, List<LayoutBox> outBoxes,
                                int rightInset) {
        Objects.requireNonNull(context, "HUD context must not be null");
        boolean editMode = context.isEditMode();
        boolean viewportChanged = context.getScreenWidth() != lastScreenWidth
                || context.getScreenHeight() != lastScreenHeight
                || rightInset != lastRightInset;
        lastScreenWidth = context.getScreenWidth();
        lastScreenHeight = context.getScreenHeight();
        lastRightInset = rightInset;
        int viewportWidth = Math.max(1, context.getScreenWidth() - rightInset);
        float delta = context.getDeltaSeconds();

        snapshotScratch.clear();
        snapshotScratch.addAll(editMode ? getOrderedComponents() : components);
        placementScratch.clear();
        int placementCount = 0;

        for (int index = 0; index < snapshotScratch.size(); index++) {
            HUDComponent component = snapshotScratch.get(index);
            float fade = component.updateVisibility(delta, editMode);
            if (!editMode && (fade <= 0.005F || component.getOpacity() <= 0.0F)) {
                continue;
            }
            int width = component.getWidth(context);
            int height = component.getHeight(context);
            if (width <= 0 || height <= 0) {
                continue;
            }
            float scale = component.getEffectiveScale(
                    viewportWidth, context.getScreenHeight(), width, height);
            if (scale <= 0.0F) {
                continue;
            }
            float renderedWidth = width * scale;
            float renderedHeight = height * scale;
            float targetX = component.resolvePixelX(viewportWidth, renderedWidth);
            float targetY = component.resolvePixelY(context.getScreenHeight(), renderedHeight);
            boolean snap = viewportChanged || component == draggedComponent;
            float x = component.resolveSmoothedX(targetX, delta, snap);
            float y = component.resolveSmoothedY(targetY, delta, snap);
            Placement placement;
            if (placementCount < placementPool.size()) {
                placement = placementPool.get(placementCount);
                placement.set(component, x, y, renderedWidth, renderedHeight, scale);
            } else {
                placement = new Placement(component, x, y, renderedWidth, renderedHeight, scale);
                placementPool.add(placement);
            }
            placementCount++;
            placementScratch.add(placement);
            if (outBoxes != null) {
                outBoxes.add(new LayoutBox(component, x, y, renderedWidth, renderedHeight, scale));
            }
        }
        if (placementScratch.isEmpty()) {
            return;
        }

        try (RenderUtils.RenderBatch ignored = RenderUtils.beginBatch()) {
            for (int index = 0; index < placementScratch.size(); index++) {
                Placement placement = placementScratch.get(index);
                if (!isStillRegistered(placement.component)) {
                    continue;
                }
                if (!editMode && placement.component.effectiveOpacity() <= 0.005F) {
                    continue;
                }
                GlStateManager.pushMatrix();
                try {
                    GlStateManager.translate(placement.x, placement.y, 0.0F);
                    GlStateManager.scale(placement.scale, placement.scale, 1.0F);
                    placement.component.render(context);
                } catch (RuntimeException error) {
                    LOGGER.error("HUD component '{}' failed to render and was disabled.",
                            placement.component.getId(), error);
                    placement.component.setEnabled(false);
                } finally {
                    GlStateManager.popMatrix();
                }
            }
        }
    }

    public float nextFrameDelta() {
        long now = System.nanoTime();
        float delta;
        if (lastFrameNanos == 0L) {
            delta = 1.0F / 60.0F;
        } else {
            delta = (now - lastFrameNanos) / 1_000_000_000.0F;
            if (delta < 0.0001F) {
                delta = 0.0001F;
            } else if (delta > 0.1F) {
                delta = 0.1F;
            }
        }
        lastFrameNanos = now;
        return delta;
    }

    private boolean isStillRegistered(HUDComponent component) {
        return componentsById.get(normalizeId(component.getId())) == component;
    }

    private static String normalizeId(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Resolved screen-space bounding box for one component in scaled GUI pixels.
     */
    public static final class LayoutBox {
        private final HUDComponent component;
        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final float scale;

        public LayoutBox(HUDComponent component, float x, float y, float width, float height, float scale) {
            this.component = component;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
        }

        public HUDComponent getComponent() {
            return component;
        }

        public float getX() {
            return x;
        }

        public float getY() {
            return y;
        }

        public float getWidth() {
            return width;
        }

        public float getHeight() {
            return height;
        }

        public float getScale() {
            return scale;
        }

        public boolean contains(float pointX, float pointY) {
            return pointX >= x && pointX <= x + width && pointY >= y && pointY <= y + height;
        }
    }

    private static final class Placement {
        private HUDComponent component;
        private float x;
        private float y;
        private float width;
        private float height;
        private float scale;

        private Placement(HUDComponent component, float x, float y, float width, float height, float scale) {
            set(component, x, y, width, height, scale);
        }

        private void set(HUDComponent component, float x, float y, float width, float height, float scale) {
            this.component = component;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.scale = scale;
        }
    }
}

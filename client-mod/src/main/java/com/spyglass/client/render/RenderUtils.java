package com.spyglass.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.item.ItemStack;
import org.lwjgl.opengl.GL11;

import java.util.Objects;

/**
 * Low-level 2D rendering helpers for Minecraft 1.8.9's legacy OpenGL pipeline.
 *
 * <p>Geometry is submitted through Minecraft's {@link Tessellator} and
 * {@link WorldRenderer} using {@link DefaultVertexFormats#POSITION_COLOR};
 * text goes through the 1.8.9 {@link FontRenderer}. Every public operation
 * captures and restores GL state through {@link RenderStateGuard}, so callers
 * can invoke them individually without leaving blend, texture, depth, lighting,
 * fog, cull, colour, shade-model or matrix changes behind.</p>
 *
 * <p>Coordinates follow Minecraft's current GUI/model-view projection (normally
 * scaled GUI pixels in overlay/render events). These methods never replace
 * Minecraft's projection or establish a new frame. They must be called on the
 * client render thread with an active OpenGL context.</p>
 */
public final class RenderUtils {
    public static final int DEFAULT_ROUNDING_SEGMENTS = 8;

    private static final int GEOMETRY_BUFFER_SIZE = 4096;
    private static final float PANEL_BORDER_WIDTH = 1.0F;
    private static final float PANEL_GLOW_EXTENT = 2.0F;

    /**
     * Dedicated buffer so Spyglass geometry never depends on, or corrupts, the
     * singleton Tessellator state used by vanilla rendering.
     */
    private static final Tessellator TESSELLATOR = new Tessellator(GEOMETRY_BUFFER_SIZE);

    private static final ThreadLocal<RenderStateGuard> ACTIVE_BATCH = new ThreadLocal<RenderStateGuard>();

    private RenderUtils() {
    }

    /**
     * Opens a scoped batch for drawing many HUD primitives under one captured
     * GL state snapshot. Public drawing methods called on the owning thread
     * while the batch is active reuse its guard; the batch must be closed on
     * that same thread, preferably with try-with-resources. Nested batches on
     * one thread are rejected.
     */
    public static RenderBatch beginBatch() {
        if (ACTIVE_BATCH.get() != null) {
            throw new IllegalStateException("A render batch is already active on this thread");
        }
        RenderStateGuard guard = RenderStateGuard.begin();
        ACTIVE_BATCH.set(guard);
        return new RenderBatch(guard);
    }

    private static RenderStateGuard acquireGuard() {
        RenderStateGuard active = ACTIVE_BATCH.get();
        return active != null ? active : RenderStateGuard.begin();
    }

    private static void releaseGuard(RenderStateGuard guard) {
        if (ACTIVE_BATCH.get() != guard) {
            guard.close();
        }
    }

    /**
     * Draws a solid axis-aligned rectangle in the current coordinate system.
     * Non-positive dimensions are a no-op; negative or non-finite dimensions
     * are rejected.
     */
    public static void fillRect(float x, float y, float width, float height, RenderColor color) {
        Objects.requireNonNull(color, "Colour must not be null");
        validateRectangle(x, y, width, height);
        if (width == 0.0F || height == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawFillRect(x, y, width, height, color);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a region of an RGBA/alpha texture with per-vertex tinting. Used by
     * the ClickGUI's rasterized modern-font atlas. The caller owns the texture
     * and keeps it alive; GL texture/environment state is restored by the guard.
     */
    public static void drawTexture(int textureId, float x, float y, float width, float height,
                                   float u0, float v0, float u1, float v1, RenderColor tint) {
        Objects.requireNonNull(tint, "Tint colour must not be null");
        if (textureId <= 0) {
            throw new IllegalArgumentException("Texture id must be positive");
        }
        validateRectangle(x, y, width, height);
        requireFinite(u0, "u0");
        requireFinite(v0, "v0");
        requireFinite(u1, "u1");
        requireFinite(v1, "v1");
        if (width == 0.0F || height == 0.0F || tint.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareTexturedGeometry(textureId);
            WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            vertexTexture(renderer, x, y, u0, v0, tint);
            vertexTexture(renderer, x, y + height, u0, v1, tint);
            vertexTexture(renderer, x + width, y + height, u1, v1, tint);
            vertexTexture(renderer, x + width, y, u1, v0, tint);
            flushGeometry();
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Submits a run of textured quads (for example an entire glyph run) in one
     * tessellator draw. Each vertex is four floats: x, y, u, v. Vertices per
     * quad must be ordered top-left, bottom-left, bottom-right, top-right.
     */
    public static void drawTextureBatch(int textureId, float[] vertices, int vertexCount, RenderColor tint) {
        Objects.requireNonNull(tint, "Tint colour must not be null");
        Objects.requireNonNull(vertices, "Vertices must not be null");
        if (textureId <= 0) {
            throw new IllegalArgumentException("Texture id must be positive");
        }
        if (vertexCount < 4 || vertexCount % 4 != 0 || vertices.length < vertexCount * 4) {
            throw new IllegalArgumentException("Texture batch expects whole quads of four x/y/u/v vertices");
        }
        if (tint.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareTexturedGeometry(textureId);
            WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (int index = 0; index < vertexCount * 4; index += 4) {
                vertexTexture(renderer, vertices[index], vertices[index + 1],
                        vertices[index + 2], vertices[index + 3], tint);
            }
            flushGeometry();
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws the 8x8 face region of a Minecraft 1.8.9 player skin texture using
     * the legacy textured-quad pipeline. State is restored by the guard.
     */
    public static void drawPlayerHead(ResourceLocation skinTexture, float x, float y, float size) {
        Objects.requireNonNull(skinTexture, "Skin texture must not be null");
        validateRectangle(x, y, size, size);
        if (size <= 0.0F) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.getTextureManager() == null) {
            return;
        }
        ITextureObject texture = minecraft.getTextureManager().getTexture(skinTexture);
        if (texture == null || texture.getGlTextureId() <= 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            minecraft.getTextureManager().bindTexture(skinTexture);
            guard.prepareTexturedGeometry(texture.getGlTextureId());
            WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            float u0 = 8.0F / 64.0F;
            float v0 = 8.0F / 64.0F;
            float u1 = 16.0F / 64.0F;
            float v1 = 16.0F / 64.0F;
            RenderColor tint = RenderColor.WHITE;
            vertexTexture(renderer, x, y, u0, v0, tint);
            vertexTexture(renderer, x, y + size, u0, v1, tint);
            vertexTexture(renderer, x + size, y + size, u1, v1, tint);
            vertexTexture(renderer, x + size, y, u1, v0, tint);
            flushGeometry();
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Enables a framebuffer scissor clip for the given scaled GUI rectangle.
     * Must be used inside a {@link #beginBatch()} scope; the batch restores the
     * original scissor box and enable state when it closes.
     */
    public static void setScissorRect(float x, float y, float width, float height,
                                      int guiScaleFactor, int framebufferWidth, int framebufferHeight) {
        if (ACTIVE_BATCH.get() == null) {
            throw new IllegalStateException("Scissor clipping requires an active RenderBatch");
        }
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(width, "width");
        requireFinite(height, "height");
        if (guiScaleFactor <= 0 || framebufferWidth <= 0 || framebufferHeight <= 0) {
            throw new IllegalArgumentException("GUI scale and framebuffer dimensions must be positive");
        }
        int left = Math.max(0, Math.min(framebufferWidth, (int) Math.floor(x * guiScaleFactor)));
        int top = Math.max(0, Math.min(framebufferHeight, (int) Math.floor(y * guiScaleFactor)));
        int right = Math.max(left, Math.min(framebufferWidth, (int) Math.ceil((x + width) * guiScaleFactor)));
        int bottom = Math.max(top, Math.min(framebufferHeight, (int) Math.ceil((y + height) * guiScaleFactor)));
        int scissorWidth = right - left;
        int scissorHeight = bottom - top;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(left, framebufferHeight - bottom, scissorWidth, scissorHeight);
    }

    /**
     * Disables the scissor clip opened inside the current batch. The original
     * application state is restored when that batch closes.
     */
    public static void clearScissorRect() {
        if (ACTIVE_BATCH.get() == null) {
            throw new IllegalStateException("Scissor clipping requires an active RenderBatch");
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    /**
     * Draws a straight line with square ends. The line is rendered as a
     * two-triangle quad so thickness is supported without legacy line-width
     * state leaks. GL state is guarded and restored like all other helpers.
     */
    public static void drawLine(float x1, float y1, float x2, float y2, RenderColor color, float thickness) {
        Objects.requireNonNull(color, "Colour must not be null");
        requireFinite(x1, "x1");
        requireFinite(y1, "y1");
        requireFinite(x2, "x2");
        requireFinite(y2, "y2");
        requireFinite(thickness, "thickness");
        if (thickness < 0.0F) {
            throw new IllegalArgumentException("Line thickness must not be negative");
        }
        if (thickness == 0.0F || color.getAlpha() == 0) {
            return;
        }
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.00001F) {
            return;
        }
        float half = thickness * 0.5F;
        float nx = -dy / length * half;
        float ny = dx / length * half;
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            vertex(renderer, x1 + nx, y1 + ny, color);
            vertex(renderer, x1 - nx, y1 - ny, color);
            vertex(renderer, x2 - nx, y2 - ny, color);
            vertex(renderer, x2 + nx, y2 + ny, color);
            flushGeometry();
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a sharp rectangular 1px outline.
     */
    public static void drawOutline(float x, float y, float width, float height, RenderColor color) {
        drawOutline(x, y, width, height, color, 1.0F);
    }

    /**
     * Draws a sharp rectangular outline using four axis-aligned line quads.
     */
    public static void drawOutline(float x, float y, float width, float height, RenderColor color, float thickness) {
        Objects.requireNonNull(color, "Colour must not be null");
        validateRectangle(x, y, width, height);
        requireFinite(thickness, "thickness");
        if (thickness < 0.0F) {
            throw new IllegalArgumentException("Outline thickness must not be negative");
        }
        if (width == 0.0F || height == 0.0F || thickness == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            float t = Math.min(thickness, Math.min(width, height) * 0.5F);
            rawFillRect(x, y, width, t, color);
            rawFillRect(x, y + height - t, width, t, color);
            rawFillRect(x, y + t, t, Math.max(0.0F, height - t * 2.0F), color);
            rawFillRect(x + width - t, y + t, t, Math.max(0.0F, height - t * 2.0F), color);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws four L-shaped corner brackets (Corner Brackets token) at the
     * corners of the supplied rectangle. Arm length is clamped to fit.
     */
    public static void drawCornerFrame(float x, float y, float width, float height, float size, RenderColor color) {
        drawCornerFrame(x, y, width, height, size, color, 2.0F);
    }

    public static void drawCornerFrame(float x, float y, float width, float height, float size, RenderColor color, float thickness) {
        Objects.requireNonNull(color, "Colour must not be null");
        validateRectangle(x, y, width, height);
        requireFinite(size, "size");
        requireFinite(thickness, "thickness");
        if (size < 0.0F || thickness < 0.0F) {
            throw new IllegalArgumentException("Corner size and thickness must not be negative");
        }
        if (width == 0.0F || height == 0.0F || size == 0.0F || thickness == 0.0F || color.getAlpha() == 0) {
            return;
        }
        float arm = Math.min(size, Math.min(width, height) * 0.5F);
        if (arm <= 0.0F) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            float t = Math.min(thickness, arm);
            rawFillRect(x, y, arm, t, color);
            rawFillRect(x, y, t, arm, color);
            rawFillRect(x + width - arm, y, arm, t, color);
            rawFillRect(x + width - t, y, t, arm, color);
            rawFillRect(x, y + height - t, arm, t, color);
            rawFillRect(x, y + height - arm, t, arm, color);
            rawFillRect(x + width - arm, y + height - t, arm, t, color);
            rawFillRect(x + width - t, y + height - arm, t, arm, color);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a horizontal one-pixel divider line.
     */
    public static void drawDivider(float x, float y, float length, RenderColor color) {
        Objects.requireNonNull(color, "Colour must not be null");
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(length, "length");
        if (length < 0.0F) {
            throw new IllegalArgumentException("Divider length must not be negative");
        }
        if (length == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawFillRect(x, y, length, 1.0F, color);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a vertical one-pixel divider line.
     */
    public static void drawVerticalDivider(float x, float y, float length, RenderColor color) {
        Objects.requireNonNull(color, "Colour must not be null");
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(length, "length");
        if (length < 0.0F) {
            throw new IllegalArgumentException("Divider length must not be negative");
        }
        if (length == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawFillRect(x, y, 1.0F, length, color);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a vertical linear gradient from {@code top} to {@code bottom}.
     * Per-vertex RGBA colours are interpolated by the GPU.
     */
    public static void drawVerticalGradient(float x, float y, float width, float height,
                                            RenderColor top, RenderColor bottom) {
        Objects.requireNonNull(top, "Top colour must not be null");
        Objects.requireNonNull(bottom, "Bottom colour must not be null");
        validateRectangle(x, y, width, height);
        if (width == 0.0F || height == 0.0F || (top.getAlpha() == 0 && bottom.getAlpha() == 0)) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawVerticalGradient(x, y, width, height, top, bottom);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a horizontal linear gradient from {@code left} to {@code right}.
     */
    public static void drawHorizontalGradient(float x, float y, float width, float height,
                                              RenderColor left, RenderColor right) {
        Objects.requireNonNull(left, "Left colour must not be null");
        Objects.requireNonNull(right, "Right colour must not be null");
        validateRectangle(x, y, width, height);
        if (width == 0.0F || height == 0.0F || (left.getAlpha() == 0 && right.getAlpha() == 0)) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawHorizontalGradient(x, y, width, height, left, right);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a solid rounded rectangle using a triangle fan with circular arcs.
     * Radius is clamped to half of the shorter side. This overload uses
     * {@value #DEFAULT_ROUNDING_SEGMENTS} segments per corner.
     */
    public static void fillRoundedRect(float x, float y, float width, float height,
                                       float radius, RenderColor color) {
        fillRoundedRect(x, y, width, height, radius, color, DEFAULT_ROUNDING_SEGMENTS);
    }

    /**
     * Draws a solid rounded rectangle with an explicit arc resolution.
     *
     * @param segmentsPerCorner number of arc segments per corner, from 1 to 64
     */
    public static void fillRoundedRect(float x, float y, float width, float height,
                                       float radius, RenderColor color, int segmentsPerCorner) {
        Objects.requireNonNull(color, "Colour must not be null");
        validateRectangle(x, y, width, height);
        validateRounded(radius, segmentsPerCorner);
        if (width == 0.0F || height == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawRoundedRect(x, y, width, height, radius, color, segmentsPerCorner);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws a rounded outline of the given thickness using a triangle strip
     * between the outer and inset contours. Radius is clamped to the shorter
     * side. This overload uses {@value #DEFAULT_ROUNDING_SEGMENTS} segments per corner.
     */
    public static void drawRoundedOutline(float x, float y, float width, float height,
                                          float radius, float thickness, RenderColor color) {
        drawRoundedOutline(x, y, width, height, radius, thickness, color, DEFAULT_ROUNDING_SEGMENTS);
    }

    /**
     * Draws a rounded outline with explicit arc resolution.
     * Thickness is clamped to half of the shorter side.
     */
    public static void drawRoundedOutline(float x, float y, float width, float height,
                                          float radius, float thickness, RenderColor color,
                                          int segmentsPerCorner) {
        Objects.requireNonNull(color, "Colour must not be null");
        validateRectangle(x, y, width, height);
        validateRounded(radius, segmentsPerCorner);
        requireFinite(thickness, "thickness");
        if (thickness < 0.0F) {
            throw new IllegalArgumentException("Outline thickness must not be negative");
        }
        if (width == 0.0F || height == 0.0F || thickness == 0.0F || color.getAlpha() == 0) {
            return;
        }
        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            rawRoundedOutline(x, y, width, height, radius, thickness, color, segmentsPerCorner);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws text with Minecraft's font renderer. Supports {@code §} formatting
     * codes and straight-alpha RGBA colours. Fully transparent text is skipped.
     */
    public static int drawString(String text, float x, float y, RenderColor color) {
        return drawString(text, x, y, color, false);
    }

    /**
     * Draws text with Minecraft's one-pixel drop shadow.
     */
    public static int drawStringWithShadow(String text, float x, float y, RenderColor color) {
        return drawString(text, x, y, color, true);
    }

    /**
     * Draws text with optional shadow.
     *
     * @return the ending x coordinate reported by {@link FontRenderer}
     */
    public static int drawString(String text, float x, float y, RenderColor color, boolean shadow) {
        Objects.requireNonNull(text, "Text must not be null");
        Objects.requireNonNull(color, "Colour must not be null");
        requireFinite(x, "x");
        requireFinite(y, "y");
        if (text.isEmpty() || color.getAlpha() == 0) {
            return (int) x;
        }

        int argb = color.toArgb();
        if (color.getAlpha() < 4) {
            // Minecraft 1.8.9 treats an alpha byte of 1-3 as "no alpha supplied"
            // and forces full opacity. Keep those very faint colours translucent.
            argb = (argb & 0x00FFFFFF) | 0x04000000;
        }

        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareText();
            return getFontRenderer().drawString(text, x, y, argb, shadow);
        } finally {
            releaseGuard(guard);
        }
    }

    /**
     * Draws text horizontally centred around {@code centerX}.
     */
    public static int drawCenteredString(String text, float centerX, float y,
                                         RenderColor color, boolean shadow) {
        Objects.requireNonNull(text, "Text must not be null");
        Objects.requireNonNull(color, "Colour must not be null");
        requireFinite(centerX, "centerX");
        requireFinite(y, "y");
        if (color.getAlpha() == 0) {
            return (int) centerX;
        }
        int width = getStringWidth(text);
        return drawString(text, centerX - width / 2.0F, y, color, shadow);
    }

    public static int drawCenteredString(String text, float centerX, float y, RenderColor color) {
        return drawCenteredString(text, centerX, y, color, false);
    }

    /**
     * Returns the scaled pixel width of {@code text} using the active font.
     */
    public static int getStringWidth(String text) {
        Objects.requireNonNull(text, "Text must not be null");
        return getFontRenderer().getStringWidth(text);
    }

    /**
     * Returns the current height of one font line in scaled GUI pixels.
     */
    public static int getFontHeight() {
        return getFontRenderer().FONT_HEIGHT;
    }

    /**
     * Renders a Minecraft 1.8.9 item icon at the given scaled GUI coordinates
     * and size (vanilla icons are 16x16), preserving surrounding OpenGL state.
     */
    public static void drawItemIcon(ItemStack stack, float x, float y, float size) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(size, "size");
        if (size <= 0.0F) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.getRenderItem() == null) {
            return;
        }
        RenderItem renderItem = minecraft.getRenderItem();
        RenderStateGuard guard = acquireGuard();
        GlStateManager.pushMatrix();
        try {
            guard.prepareItemIcon();
            float scale = size / 16.0F;
            GlStateManager.translate(x, y, 0.0F);
            GlStateManager.scale(scale, scale, 1.0F);
            renderItem.renderItemAndEffectIntoGUI(stack, 0, 0);
        } finally {
            guard.finishItemIcon();
            GlStateManager.popMatrix();
            releaseGuard(guard);
        }
    }

    private static FontRenderer getFontRenderer() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.fontRendererObj == null) {
            throw new IllegalStateException("Minecraft font renderer is not available yet");
        }
        return minecraft.fontRendererObj;
    }

    /**
     * Package-private layered panel implementation used by {@link RenderManager}.
     * The halo extends {@value #PANEL_GLOW_EXTENT} pixels beyond the bounds.
     */
    static void drawStyledPanel(float x, float y, float width, float height, float radius,
                                RenderColor fill, RenderColor border, RenderColor glow) {
        Objects.requireNonNull(fill, "Panel fill must not be null");
        Objects.requireNonNull(border, "Panel border must not be null");
        Objects.requireNonNull(glow, "Panel glow must not be null");
        validateRectangle(x, y, width, height);
        validateRounded(radius, DEFAULT_ROUNDING_SEGMENTS);
        if (width == 0.0F || height == 0.0F
                || (fill.getAlpha() == 0 && border.getAlpha() == 0 && glow.getAlpha() == 0)) {
            return;
        }

        RenderStateGuard guard = acquireGuard();
        try {
            guard.prepareColoredGeometry();
            float clampedRadius = Math.min(radius, Math.min(width, height) / 2.0F);
            if (glow.getAlpha() != 0) {
                rawRoundedRect(
                        x - PANEL_GLOW_EXTENT,
                        y - PANEL_GLOW_EXTENT,
                        width + PANEL_GLOW_EXTENT * 2.0F,
                        height + PANEL_GLOW_EXTENT * 2.0F,
                        clampedRadius + PANEL_GLOW_EXTENT,
                        glow,
                        DEFAULT_ROUNDING_SEGMENTS
                );
            }

            if (fill.getAlpha() != 0) {
                rawRoundedRect(x, y, width, height, clampedRadius, fill, DEFAULT_ROUNDING_SEGMENTS);
            }
            if (border.getAlpha() != 0) {
                rawRoundedOutline(
                        x, y, width, height, clampedRadius,
                        PANEL_BORDER_WIDTH, border, DEFAULT_ROUNDING_SEGMENTS);
            }
        } finally {
            releaseGuard(guard);
        }
    }

    private static void rawFillRect(float x, float y, float width, float height, RenderColor color) {
        WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        vertex(renderer, x, y, color);
        vertex(renderer, x, y + height, color);
        vertex(renderer, x + width, y + height, color);
        vertex(renderer, x + width, y, color);
        flushGeometry();
    }

    private static void rawVerticalGradient(float x, float y, float width, float height,
                                            RenderColor top, RenderColor bottom) {
        WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        vertex(renderer, x, y, top);
        vertex(renderer, x, y + height, bottom);
        vertex(renderer, x + width, y + height, bottom);
        vertex(renderer, x + width, y, top);
        flushGeometry();
    }

    private static void rawHorizontalGradient(float x, float y, float width, float height,
                                              RenderColor left, RenderColor right) {
        WorldRenderer renderer = beginGeometry(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        vertex(renderer, x, y, left);
        vertex(renderer, x, y + height, left);
        vertex(renderer, x + width, y + height, right);
        vertex(renderer, x + width, y, right);
        flushGeometry();
    }

    private static void rawRoundedRect(float x, float y, float width, float height, float radius,
                                       RenderColor color, int segmentsPerCorner) {
        float clampedRadius = Math.min(radius, Math.min(width, height) / 2.0F);
        if (clampedRadius <= 0.0F) {
            rawFillRect(x, y, width, height, color);
            return;
        }

        float[] vertices = RenderGeometry.roundedRectFan(
                x, y, width, height, clampedRadius, segmentsPerCorner);
        WorldRenderer renderer = beginGeometry(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
        for (int index = 0; index < vertices.length; index += 2) {
            vertex(renderer, vertices[index], vertices[index + 1], color);
        }
        flushGeometry();
    }

    private static void rawRoundedOutline(float x, float y, float width, float height,
                                          float radius, float thickness, RenderColor color,
                                          int segmentsPerCorner) {
        if (thickness <= 0.0F) {
            return;
        }
        float[] vertices = RenderGeometry.roundedRectOutline(
                x, y, width, height, radius, thickness, segmentsPerCorner);
        WorldRenderer renderer = beginGeometry(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        for (int index = 0; index < vertices.length; index += 2) {
            vertex(renderer, vertices[index], vertices[index + 1], color);
        }
        flushGeometry();
    }

    private static WorldRenderer beginGeometry(int mode, VertexFormat format) {
        WorldRenderer renderer = TESSELLATOR.getWorldRenderer();
        renderer.begin(mode, format);
        return renderer;
    }

    private static void vertex(WorldRenderer renderer, float x, float y, RenderColor color) {
        renderer.pos(x, y, 0.0D)
                .color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha())
                .endVertex();
    }

    private static void vertexTexture(WorldRenderer renderer, float x, float y, float u, float v, RenderColor color) {
        renderer.pos(x, y, 0.0D)
                .tex(u, v)
                .color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha())
                .endVertex();
    }

    private static void flushGeometry() {
        // WorldVertexBufferUploader enables/disables client arrays around its
        // draw call. Scope and restore those client states independently of the
        // fixed-function state handled by RenderStateGuard.
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        try {
            TESSELLATOR.draw();
        } finally {
            GL11.glPopClientAttrib();
        }
    }

    private static void validateRectangle(float x, float y, float width, float height) {
        requireFinite(x, "x");
        requireFinite(y, "y");
        requireFinite(width, "width");
        requireFinite(height, "height");
        if (width < 0.0F || height < 0.0F) {
            throw new IllegalArgumentException("Width and height must not be negative");
        }
    }

    private static void validateRounded(float radius, int segmentsPerCorner) {
        requireFinite(radius, "radius");
        if (radius < 0.0F) {
            throw new IllegalArgumentException("Corner radius must not be negative");
        }
        if (segmentsPerCorner < 1 || segmentsPerCorner > 64) {
            throw new IllegalArgumentException("segmentsPerCorner must be between 1 and 64");
        }
    }

    private static void requireFinite(float value, String name) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            throw new IllegalArgumentException(name + " must be finite");
        }
    }

    /**
     * Handle for a scoped GL state guard opened by {@link #beginBatch()}.
     */
    public static final class RenderBatch implements AutoCloseable {
        private final RenderStateGuard guard;
        private boolean closed;

        private RenderBatch(RenderStateGuard guard) {
            this.guard = guard;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            if (ACTIVE_BATCH.get() != guard) {
                throw new IllegalStateException("Render batch must be closed on the thread that opened it");
            }
            closed = true;
            ACTIVE_BATCH.remove();
            guard.close();
        }
    }
}

package com.spyglass.client.render.font;

import com.spyglass.client.render.RenderColor;
import com.spyglass.client.render.RenderUtils;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Objects;

/**
 * Modern anti-aliased TrueType text for Spyglass UI surfaces.
 *
 * <p>Minecraft 1.8.9's built-in FontRenderer is a bitmap font; the ClickGUI
 * intentionally uses bundled OFL fonts instead. Glyphs are rasterised once by
 * Java2D at a high supersampled size and uploaded as an alpha texture, then
 * drawn through the legacy Tessellator with linear filtering. This produces
 * smooth modern letterforms at every GUI scale without using any modern
 * Minecraft rendering API or image-styled controls.</p>
 *
 * <p>Instances are enum constants and lazily load their atlas on the client
 * render thread with a valid OpenGL context.</p>
 */
public enum UiFont {
    /** Inter Regular for body copy and control labels. */
    BODY("Inter-Regular.ttf", 11.5F),
    /** Inter SemiBold for compact emphasis and values. */
    BODY_STRONG("Inter-SemiBold.ttf", 11.5F),
    /** Rajdhani Medium for futuristic section headings. */
    DISPLAY_MEDIUM("Rajdhani-Medium.ttf", 16.0F),
    /** Rajdhani SemiBold for the brand and large numerals. */
    DISPLAY_BOLD("Rajdhani-SemiBold.ttf", 24.0F);

    private static final float RASTER_SIZE = 48.0F;
    private static final int ATLAS_WIDTH = 1024;
    private static final int ATLAS_HEIGHT = 512;
    private static final int PADDING = 3;
    private static final int FIRST_GLYPH = 32;
    private static final int LAST_GLYPH = 126;
    private static final String RESOURCE_ROOT = "/assets/spyglassclient/fonts/";

    private final String resourceName;
    private final float defaultSize;
    private volatile Metrics metrics;
    private volatile int textureId;
    private final ThreadLocal<float[]> scratchVertices = new ThreadLocal<float[]>();

    UiFont(String resourceName, float defaultSize) {
        this.resourceName = resourceName;
        this.defaultSize = defaultSize;
    }

    public float getDefaultSize() {
        return defaultSize;
    }

    /**
     * Width in scaled GUI pixels using the font's default logical size.
     */
    public float width(String text) {
        return width(text, defaultSize);
    }

    public float width(String text, float logicalSize) {
        Objects.requireNonNull(text, "Text must not be null");
        validateSize(logicalSize);
        Metrics loaded = ensureMetrics();
        float scale = logicalSize / RASTER_SIZE;
        float total = 0.0F;
        for (int index = 0; index < text.length(); index++) {
            Glyph glyph = loaded.glyphs[normalise(text.charAt(index))];
            total += glyph.advance * scale;
        }
        return total;
    }

    public float getLineHeight(float logicalSize) {
        validateSize(logicalSize);
        Metrics loaded = ensureMetrics();
        return (loaded.ascent + loaded.descent) * logicalSize / RASTER_SIZE;
    }

    public float getLineHeight() {
        return getLineHeight(defaultSize);
    }

    public float getAscent(float logicalSize) {
        validateSize(logicalSize);
        return ensureMetrics().ascent * logicalSize / RASTER_SIZE;
    }

    /**
     * Draws text at {@code (x, y)} where y is the top of the line box.
     *
     * @return the advance width of the drawn text in scaled GUI pixels
     */
    public float draw(String text, float x, float y, RenderColor color) {
        return draw(text, x, y, defaultSize, color);
    }

    public float draw(String text, float x, float y, float logicalSize, RenderColor color) {
        Objects.requireNonNull(text, "Text must not be null");
        Objects.requireNonNull(color, "Text colour must not be null");
        if (Float.isNaN(x) || Float.isInfinite(x) || Float.isNaN(y) || Float.isInfinite(y)) {
            throw new IllegalArgumentException("Text coordinates must be finite");
        }
        validateSize(logicalSize);
        if (text.isEmpty() || color.getAlpha() == 0) {
            return width(text, logicalSize);
        }

        Metrics loaded = ensureMetrics();
        int glTexture = ensureTexture(loaded);
        float scale = logicalSize / RASTER_SIZE;
        int glyphCount = text.length();
        int required = glyphCount * 16;
        float[] vertices = scratchVertices.get();
        if (vertices == null || vertices.length < required) {
            vertices = new float[Math.max(required, 512)];
            scratchVertices.set(vertices);
        }
        int target = 0;
        float pen = x;
        for (int index = 0; index < glyphCount; index++) {
            Glyph glyph = loaded.glyphs[normalise(text.charAt(index))];
            float left = pen - PADDING * scale;
            float top = y - PADDING * scale;
            float right = left + glyph.cellWidth * scale;
            float bottom = top + loaded.cellHeight * scale;
            float u0 = glyph.atlasX / (float) ATLAS_WIDTH;
            float v0 = glyph.atlasY / (float) ATLAS_HEIGHT;
            float u1 = (glyph.atlasX + glyph.cellWidth) / (float) ATLAS_WIDTH;
            float v1 = (glyph.atlasY + loaded.cellHeight) / (float) ATLAS_HEIGHT;

            vertices[target++] = left;
            vertices[target++] = top;
            vertices[target++] = u0;
            vertices[target++] = v0;
            vertices[target++] = left;
            vertices[target++] = bottom;
            vertices[target++] = u0;
            vertices[target++] = v1;
            vertices[target++] = right;
            vertices[target++] = bottom;
            vertices[target++] = u1;
            vertices[target++] = v1;
            vertices[target++] = right;
            vertices[target++] = top;
            vertices[target++] = u1;
            vertices[target++] = v0;
            pen += glyph.advance * scale;
        }
        RenderUtils.drawTextureBatch(glTexture, vertices, glyphCount * 4, color);
        return pen - x;
    }

    public float draw(String text, float x, float y, float logicalSize, RenderColor color, float opacity) {
        if (Float.isNaN(opacity) || opacity < 0.0F || opacity > 1.0F || Float.isInfinite(opacity)) {
            throw new IllegalArgumentException("Opacity must be finite and in [0, 1]");
        }
        return draw(text, x, y, logicalSize, color.multiplyAlpha(opacity));
    }

    public float drawWithShadow(String text, float x, float y, float logicalSize, RenderColor color) {
        RenderColor shadow = RenderColor.rgba(1, 3, 10, Math.round(color.getAlpha() * 0.72F));
        draw(text, x + 1.0F, y + 1.25F, logicalSize, shadow);
        return draw(text, x, y, logicalSize, color);
    }

    /**
     * Draws text with a subtle, low-offset drop shadow for readability over bright scenes.
     */
    public float drawWithSubtleShadow(String text, float x, float y, float logicalSize, RenderColor color) {
        RenderColor shadow = RenderColor.rgba(0, 0, 0, Math.round(color.getAlpha() * 0.42F));
        draw(text, x + 0.5F, y + 0.75F, logicalSize, shadow);
        return draw(text, x, y, logicalSize, color);
    }

    /**
     * Trims text to fit within {@code maxWidth} using a two-dot suffix when truncated.
     */
    public String fitWidth(String text, float maxWidth, float logicalSize) {
        Objects.requireNonNull(text, "Text must not be null");
        if (maxWidth <= 0.0F || text.isEmpty()) {
            return "";
        }
        if (width(text, logicalSize) <= maxWidth) {
            return text;
        }
        String ellipsis = "..";
        float ellipsisWidth = width(ellipsis, logicalSize);
        if (ellipsisWidth >= maxWidth) {
            return ellipsis;
        }
        Metrics loaded = ensureMetrics();
        float scale = logicalSize / RASTER_SIZE;
        float budget = maxWidth - ellipsisWidth;
        float used = 0.0F;
        int end = 0;
        for (int index = 0; index < text.length(); index++) {
            float advance = loaded.glyphs[normalise(text.charAt(index))].advance * scale;
            if (used + advance > budget) {
                break;
            }
            used += advance;
            end = index + 1;
        }
        return text.substring(0, end) + ellipsis;
    }

    private Metrics ensureMetrics() {
        Metrics loaded = metrics;
        if (loaded != null) {
            return loaded;
        }
        synchronized (this) {
            loaded = metrics;
            if (loaded == null) {
                loaded = buildMetrics();
                metrics = loaded;
            }
            return loaded;
        }
    }

    private int ensureTexture(Metrics loaded) {
        int id = textureId;
        if (id > 0) {
            return id;
        }
        synchronized (this) {
            id = textureId;
            if (id <= 0) {
                id = uploadTexture(loaded);
                textureId = id;
                loaded.alphaPixels = null;
            }
            return id;
        }
    }

    private Metrics buildMetrics() {
        java.awt.Font base = loadFont();
        java.awt.Font rasterFont = base.deriveFont(java.awt.Font.PLAIN, RASTER_SIZE);
        BufferedImage atlasImage = new BufferedImage(ATLAS_WIDTH, ATLAS_HEIGHT, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = atlasImage.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setFont(rasterFont);
            graphics.setColor(Color.WHITE);
            FontRenderContext context = graphics.getFontRenderContext();
            FontMetrics metrics = graphics.getFontMetrics();
            int ascent = metrics.getAscent();
            int descent = Math.max(1, metrics.getDescent());
            int cellHeight = ascent + descent + PADDING * 2;
            Glyph[] glyphs = new Glyph[LAST_GLYPH + 1];
            int cursorX = 0;
            int cursorY = 0;
            int rowHeight = 0;
            for (int character = FIRST_GLYPH; character <= LAST_GLYPH; character++) {
                GlyphVector vector = rasterFont.createGlyphVector(context, String.valueOf((char) character));
                float advance = (float) vector.getGlyphPosition(1).getX();
                int cellWidth = (int) Math.ceil(advance) + PADDING * 2;
                if (cursorX > 0 && cursorX + cellWidth >= ATLAS_WIDTH) {
                    cursorX = 0;
                    cursorY += rowHeight + 1;
                    rowHeight = 0;
                }
                if (cursorX + cellWidth > ATLAS_WIDTH || cursorY + cellHeight > ATLAS_HEIGHT) {
                    throw new IllegalStateException("Modern font atlas is too small for " + resourceName);
                }
                graphics.drawGlyphVector(vector, cursorX + PADDING, cursorY + PADDING + ascent);
                glyphs[character] = new Glyph(cursorX, cursorY, cellWidth, advance);
                cursorX += cellWidth + 1;
                rowHeight = Math.max(rowHeight, cellHeight);
            }

            int[] pixels = ((DataBufferInt) atlasImage.getRaster().getDataBuffer()).getData();
            byte[] alphaPixels = new byte[ATLAS_WIDTH * ATLAS_HEIGHT];
            for (int i = 0; i < pixels.length; i++) {
                alphaPixels[i] = (byte) (pixels[i] >>> 24);
            }
            return new Metrics(glyphs, ascent, descent, cellHeight, alphaPixels);
        } finally {
            graphics.dispose();
        }
    }

    private int uploadTexture(Metrics loaded) {
        byte[] alphaPixels = loaded.alphaPixels;
        if (alphaPixels == null) {
            throw new IllegalStateException("Font pixel data was already released for " + resourceName);
        }
        ByteBuffer alpha = BufferUtils.createByteBuffer(ATLAS_WIDTH * ATLAS_HEIGHT);
        alpha.put(alphaPixels);
        alpha.flip();
        int allocated = GlStateManager.generateTexture();
        if (allocated <= 0) {
            throw new IllegalStateException("Could not allocate a GL texture for " + resourceName);
        }
        GlStateManager.bindTexture(allocated);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_ALPHA, ATLAS_WIDTH, ATLAS_HEIGHT, 0,
                GL11.GL_ALPHA, GL11.GL_UNSIGNED_BYTE, alpha);
        return allocated;
    }

    private java.awt.Font loadFont() {
        InputStream stream = UiFont.class.getResourceAsStream(RESOURCE_ROOT + resourceName);
        if (stream == null) {
            throw new IllegalStateException("Missing bundled font resource: " + RESOURCE_ROOT + resourceName);
        }
        try {
            try {
                return java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, stream);
            } finally {
                stream.close();
            }
        } catch (IOException error) {
            throw new IllegalStateException("Failed to read bundled font " + resourceName, error);
        } catch (java.awt.FontFormatException error) {
            throw new IllegalStateException("Invalid TrueType font " + resourceName, error);
        }
    }

    private static int normalise(char character) {
        return character >= FIRST_GLYPH && character <= LAST_GLYPH ? character : '?';
    }

    private static void validateSize(float logicalSize) {
        if (Float.isNaN(logicalSize) || Float.isInfinite(logicalSize) || logicalSize <= 0.0F) {
            throw new IllegalArgumentException("Font size must be finite and positive");
        }
    }

    private static final class Glyph {
        private final int atlasX;
        private final int atlasY;
        private final int cellWidth;
        private final float advance;

        private Glyph(int atlasX, int atlasY, int cellWidth, float advance) {
            this.atlasX = atlasX;
            this.atlasY = atlasY;
            this.cellWidth = cellWidth;
            this.advance = advance;
        }
    }

    private static final class Metrics {
        private final Glyph[] glyphs;
        private final int ascent;
        private final int descent;
        private final int cellHeight;
        private byte[] alphaPixels;

        private Metrics(Glyph[] glyphs, int ascent, int descent, int cellHeight, byte[] alphaPixels) {
            this.glyphs = glyphs;
            this.ascent = ascent;
            this.descent = descent;
            this.cellHeight = cellHeight;
            this.alphaPixels = alphaPixels;
        }
    }
}

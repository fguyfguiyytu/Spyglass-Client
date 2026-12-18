package com.spyglass.client.render;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Scoped OpenGL state protection for Minecraft 1.8.9's fixed-function renderer.
 *
 * <p>Every mutation goes through {@link GlStateManager} so Minecraft's cached
 * state stays synchronised with the driver. Raw LWJGL queries capture the
 * previous state before rendering begins; {@link #close()} restores it through
 * the same state manager. Matrix stacks are always popped, even on failure.</p>
 *
 * <p>This class intentionally uses only the legacy OpenGL API available in
 * Minecraft 1.8.9 / LWJGL 2 (no core-profile or modern render abstractions).</p>
 */
final class RenderStateGuard implements AutoCloseable {
    private final boolean blendEnabled;
    private final boolean alphaTestEnabled;
    private final int alphaTestFunction;
    private final float alphaTestReference;
    private final int blendSourceRgb;
    private final int blendDestinationRgb;
    private final int blendSourceAlpha;
    private final int blendDestinationAlpha;
    private final boolean textureEnabled;
    private final int activeTexture;
    private final int boundTexture;
    private final boolean lightingEnabled;
    private final boolean fogEnabled;
    private final boolean cullEnabled;
    private final boolean depthEnabled;
    private final boolean depthMask;
    private final int shadeModel;
    private final boolean colorLogicEnabled;
    private final int colorLogicOperation;
    private final boolean scissorEnabled;
    private final int scissorX;
    private final int scissorY;
    private final int scissorWidth;
    private final int scissorHeight;
    private final int textureEnvironmentMode;
    private final float currentRed;
    private final float currentGreen;
    private final float currentBlue;
    private final float currentAlpha;

    private boolean closed;

    private RenderStateGuard() {
        blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        alphaTestEnabled = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        alphaTestFunction = GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC);
        alphaTestReference = GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF);
        blendSourceRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        blendDestinationRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        blendSourceAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        blendDestinationAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        textureEnabled = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        lightingEnabled = GL11.glIsEnabled(GL11.GL_LIGHTING);
        fogEnabled = GL11.glIsEnabled(GL11.GL_FOG);
        cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        shadeModel = GL11.glGetInteger(GL11.GL_SHADE_MODEL);
        colorLogicEnabled = GL11.glIsEnabled(GL11.GL_COLOR_LOGIC_OP);
        // GL_COLOR_LOGIC_OP is the enable capability; the selected operator is
        // queried with GL_LOGIC_OP_MODE.
        colorLogicOperation = GL11.glGetInteger(GL11.GL_LOGIC_OP_MODE);
        scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        IntBuffer scissorBox = BufferUtils.createIntBuffer(16);
        GL11.glGetInteger(GL11.GL_SCISSOR_BOX, scissorBox);
        scissorX = scissorBox.get(0);
        scissorY = scissorBox.get(1);
        scissorWidth = scissorBox.get(2);
        scissorHeight = scissorBox.get(3);
        textureEnvironmentMode = GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE);

        // LWJGL validates glGet* buffers against the largest possible return
        // size for the parameter (16 floats for GL_CURRENT_COLOR), not the four
        // components actually written here.
        FloatBuffer color = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, color);
        currentRed = color.get(0);
        currentGreen = color.get(1);
        currentBlue = color.get(2);
        currentAlpha = color.get(3);

        GlStateManager.pushMatrix();
        try {
            prepareColoredGeometry();
        } catch (RuntimeException error) {
            GlStateManager.popMatrix();
            throw error;
        } catch (Error error) {
            GlStateManager.popMatrix();
            throw error;
        }
    }

    static RenderStateGuard begin() {
        return new RenderStateGuard();
    }

    /**
     * Enables alpha-blended texture sampling for Minecraft's FontRenderer.
     * The font renderer binds its own glyph texture and resets it afterwards;
     * this guard restores the previously bound texture on close.
     */
    void prepareText() {
        prepareColoredGeometry();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * Prepares alpha-blended textured geometry for a custom UI texture atlas.
     */
    void prepareTexturedGeometry(int textureId) {
        prepareColoredGeometry();
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(textureId);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
    }

    /**
     * Prepares GUI item lighting and depth state for vanilla {@code RenderItem}
     * icons while preserving the guard's ability to restore clean 2D geometry
     * afterwards.
     */
    void prepareItemIcon() {
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GL11.GL_SRC_ALPHA,
                GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE,
                GL11.GL_ONE_MINUS_SRC_ALPHA
        );
        GlStateManager.enableRescaleNormal();
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        RenderHelper.enableGUIStandardItemLighting();
    }

    void finishItemIcon() {
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        prepareColoredGeometry();
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            restoreTextureState();
            GlStateManager.depthMask(depthMask);
            if (depthEnabled) {
                GlStateManager.enableDepth();
            }
            if (cullEnabled) {
                GlStateManager.enableCull();
            }
            if (fogEnabled) {
                GlStateManager.enableFog();
            }
            if (lightingEnabled) {
                GlStateManager.enableLighting();
            }

            if (colorLogicEnabled) {
                GlStateManager.colorLogicOp(colorLogicOperation);
                GlStateManager.enableColorLogic();
            } else {
                GlStateManager.disableColorLogic();
            }

            GlStateManager.alphaFunc(alphaTestFunction, alphaTestReference);
            if (alphaTestEnabled) {
                GlStateManager.enableAlpha();
            } else {
                GlStateManager.disableAlpha();
            }

            GlStateManager.shadeModel(shadeModel);
            GlStateManager.tryBlendFuncSeparate(
                    blendSourceRgb, blendDestinationRgb, blendSourceAlpha, blendDestinationAlpha);
            if (blendEnabled) {
                GlStateManager.enableBlend();
            } else {
                GlStateManager.disableBlend();
            }
            GlStateManager.color(currentRed, currentGreen, currentBlue, currentAlpha);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, textureEnvironmentMode);
            GL11.glScissor(scissorX, scissorY, scissorWidth, scissorHeight);
            if (scissorEnabled) {
                GL11.glEnable(GL11.GL_SCISSOR_TEST);
            } else {
                GL11.glDisable(GL11.GL_SCISSOR_TEST);
            }
        } finally {
            GlStateManager.popMatrix();
        }
    }

    void prepareColoredGeometry() {
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(
                GL11.GL_SRC_ALPHA,
                GL11.GL_ONE_MINUS_SRC_ALPHA,
                GL11.GL_ONE,
                GL11.GL_ONE_MINUS_SRC_ALPHA
        );
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.disableColorLogic();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void restoreTextureState() {
        if (GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) != activeTexture) {
            GlStateManager.setActiveTexture(activeTexture);
        }
        GlStateManager.bindTexture(boundTexture);
        if (textureEnabled) {
            GlStateManager.enableTexture2D();
        } else {
            GlStateManager.disableTexture2D();
        }
    }

}

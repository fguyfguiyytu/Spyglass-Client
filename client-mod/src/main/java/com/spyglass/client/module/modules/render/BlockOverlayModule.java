package com.spyglass.client.module.modules.render;

import com.spyglass.client.hud.HudStyle;
import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.ColorSetting;
import com.spyglass.client.module.setting.NumberSetting;
import com.spyglass.client.render.RenderColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.BlockPos;
import net.minecraft.util.MovingObjectPosition;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.lwjgl.opengl.GL11;

/**
 * Replaces the default block selection outline with a configurable tinted
 * overlay and line outline. Supports soft fill, customizable opacity, outline
 * width and optional through-wall visibility. Server blocks are never changed.
 */
public final class BlockOverlayModule extends Module {
    private final ColorSetting color = addSetting(new ColorSetting(
            "Color", "Tint used for the targeted block overlay.", HudStyle.ACCENT));
    private final NumberSetting fillOpacity = addSetting(new NumberSetting(
            "Fill Opacity", "Opacity of the translucent block face fill in percent.", 24.0D, 0.0D, 100.0D, 1.0D));
    private final NumberSetting lineWidth = addSetting(new NumberSetting(
            "Line Width", "Outline thickness in OpenGL units.", 2.0D, 0.5D, 6.0D, 0.5D));
    private final BooleanSetting outline = addSetting(new BooleanSetting(
            "Outline", "Draw a crisp outline around the targeted block.", true));
    private final BooleanSetting throughWalls = addSetting(new BooleanSetting(
            "Through Walls", "Show the overlay even when the targeted block is behind other blocks.", true));

    private boolean registered;

    public BlockOverlayModule() {
        super("Block Overlay", "Highlights the block you are looking at with a customizable tinted overlay.",
                ModuleCategory.RENDER, new Keybind());
    }

    public ColorSetting getColor() {
        return color;
    }

    public NumberSetting getFillOpacity() {
        return fillOpacity;
    }

    public NumberSetting getLineWidth() {
        return lineWidth;
    }

    public BooleanSetting getOutline() {
        return outline;
    }

    public BooleanSetting getThroughWalls() {
        return throughWalls;
    }

    /**
     * Computes camera-relative bounds for a unit block expanded by grow.
     * Returns {minX, minY, minZ, maxX, maxY, maxZ}.
     */
    public static double[] overlayBounds(int blockX, int blockY, int blockZ,
                                         double cameraX, double cameraY, double cameraZ, double grow) {
        double x = blockX - cameraX;
        double y = blockY - cameraY;
        double z = blockZ - cameraZ;
        return new double[]{
                x - grow, y - grow, z - grow,
                x + 1.0D + grow, y + 1.0D + grow, z + 1.0D + grow
        };
    }

    @Override
    protected void onEnable() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(this);
            registered = true;
        }
    }

    @Override
    protected void onDisable() {
        if (registered) {
            MinecraftForge.EVENT_BUS.unregister(this);
            registered = false;
        }
    }

    @SubscribeEvent
    public void onDrawBlockHighlight(DrawBlockHighlightEvent event) {
        if (event.target == null || event.target.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
                || event.subID != 0 || event.target.getBlockPos() == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || event.player != minecraft.thePlayer
                || minecraft.gameSettings == null || minecraft.gameSettings.hideGUI) {
            return;
        }
        event.setCanceled(true);
        BlockPos pos = event.target.getBlockPos();
        double partial = event.partialTicks;
        double cameraX = event.player.lastTickPosX + (event.player.posX - event.player.lastTickPosX) * partial;
        double cameraY = event.player.lastTickPosY + (event.player.posY - event.player.lastTickPosY) * partial;
        double cameraZ = event.player.lastTickPosZ + (event.player.posZ - event.player.lastTickPosZ) * partial;
        double[] b = overlayBounds(pos.getX(), pos.getY(), pos.getZ(), cameraX, cameraY, cameraZ, 0.0025D);
        RenderColor tint = color.getValue();
        float fillAlpha = tint.getAlphaFloat() * (fillOpacity.getValue().floatValue() / 100.0F);
        boolean hadDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean hadTexture = GL11.glIsEnabled(GL11.GL_TEXTURE_2D);
        boolean hadLighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
        boolean hadBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        float previousLine = GL11.glGetFloat(GL11.GL_LINE_WIDTH);
        GlStateManager.pushMatrix();
        try {
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.depthMask(false);
            if (throughWalls.getValue().booleanValue()) {
                GlStateManager.disableDepth();
            } else {
                GlStateManager.enableDepth();
            }
            if (fillAlpha > 0.001F) {
                drawFilledBox(b, tint.getRedFloat(), tint.getGreenFloat(), tint.getBlueFloat(), fillAlpha);
            }
            if (outline.getValue().booleanValue()) {
                GL11.glLineWidth(lineWidth.getValue().floatValue());
                float lineAlpha = Math.max(0.55F, tint.getAlphaFloat());
                drawOutlineBox(b, tint.getRedFloat(), tint.getGreenFloat(), tint.getBlueFloat(), lineAlpha);
            }
        } finally {
            GL11.glLineWidth(previousLine);
            GlStateManager.depthMask(true);
            if (hadDepth) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
            if (hadTexture) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            if (hadLighting) GlStateManager.enableLighting(); else GlStateManager.disableLighting();
            if (!hadBlend) GlStateManager.disableBlend();
            GlStateManager.popMatrix();
        }
    }

    private static void drawFilledBox(double[] b, float red, float green, float blue, float alpha) {
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glColor4f(red, green, blue, alpha);
        // Bottom and top
        vertex(red, green, blue, alpha, b[0], b[1], b[2]); vertex(red, green, blue, alpha, b[3], b[1], b[2]);
        vertex(red, green, blue, alpha, b[3], b[1], b[5]); vertex(red, green, blue, alpha, b[0], b[1], b[5]);
        vertex(red, green, blue, alpha, b[0], b[4], b[2]); vertex(red, green, blue, alpha, b[0], b[4], b[5]);
        vertex(red, green, blue, alpha, b[3], b[4], b[5]); vertex(red, green, blue, alpha, b[3], b[4], b[2]);
        // Sides
        vertex(red, green, blue, alpha, b[0], b[1], b[2]); vertex(red, green, blue, alpha, b[0], b[4], b[2]);
        vertex(red, green, blue, alpha, b[3], b[4], b[2]); vertex(red, green, blue, alpha, b[3], b[1], b[2]);
        vertex(red, green, blue, alpha, b[0], b[1], b[5]); vertex(red, green, blue, alpha, b[3], b[1], b[5]);
        vertex(red, green, blue, alpha, b[3], b[4], b[5]); vertex(red, green, blue, alpha, b[0], b[4], b[5]);
        vertex(red, green, blue, alpha, b[0], b[1], b[2]); vertex(red, green, blue, alpha, b[0], b[1], b[5]);
        vertex(red, green, blue, alpha, b[0], b[4], b[5]); vertex(red, green, blue, alpha, b[0], b[4], b[2]);
        vertex(red, green, blue, alpha, b[3], b[1], b[2]); vertex(red, green, blue, alpha, b[3], b[4], b[2]);
        vertex(red, green, blue, alpha, b[3], b[4], b[5]); vertex(red, green, blue, alpha, b[3], b[1], b[5]);
        GL11.glEnd();
    }

    private static void drawOutlineBox(double[] b, float red, float green, float blue, float alpha) {
        GL11.glBegin(GL11.GL_LINES);
        GL11.glColor4f(red, green, blue, alpha);
        // Bottom rectangle
        line(red, green, blue, alpha, b[0], b[1], b[2], b[3], b[1], b[2]);
        line(red, green, blue, alpha, b[3], b[1], b[2], b[3], b[1], b[5]);
        line(red, green, blue, alpha, b[3], b[1], b[5], b[0], b[1], b[5]);
        line(red, green, blue, alpha, b[0], b[1], b[5], b[0], b[1], b[2]);
        // Top rectangle
        line(red, green, blue, alpha, b[0], b[4], b[2], b[3], b[4], b[2]);
        line(red, green, blue, alpha, b[3], b[4], b[2], b[3], b[4], b[5]);
        line(red, green, blue, alpha, b[3], b[4], b[5], b[0], b[4], b[5]);
        line(red, green, blue, alpha, b[0], b[4], b[5], b[0], b[4], b[2]);
        // Verticals
        line(red, green, blue, alpha, b[0], b[1], b[2], b[0], b[4], b[2]);
        line(red, green, blue, alpha, b[3], b[1], b[2], b[3], b[4], b[2]);
        line(red, green, blue, alpha, b[3], b[1], b[5], b[3], b[4], b[5]);
        line(red, green, blue, alpha, b[0], b[1], b[5], b[0], b[4], b[5]);
        GL11.glEnd();
    }

    private static void vertex(float red, float green, float blue, float alpha, double x, double y, double z) {
        GL11.glColor4f(red, green, blue, alpha);
        GL11.glVertex3d(x, y, z);
    }

    private static void line(float red, float green, float blue, float alpha,
                            double x1, double y1, double z1, double x2, double y2, double z2) {
        vertex(red, green, blue, alpha, x1, y1, z1);
        vertex(red, green, blue, alpha, x2, y2, z2);
    }
}

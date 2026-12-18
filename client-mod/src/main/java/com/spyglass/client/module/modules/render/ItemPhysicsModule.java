package com.spyglass.client.module.modules.render;

import com.spyglass.client.module.Keybind;
import com.spyglass.client.module.Module;
import com.spyglass.client.module.ModuleCategory;
import com.spyglass.client.module.setting.BooleanSetting;
import com.spyglass.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.util.ResourceLocation;

/**
 * Client-side dropped-item presentation: lays rendered item entities flat,
 * smoothly spins them and adds a small hover bob. Only the renderer mapping is
 * replaced while enabled and the previous renderer is restored on disable;
 * entity motion and server state are never modified.
 */
public final class ItemPhysicsModule extends Module {
    private final BooleanSetting flat = addSetting(new BooleanSetting(
            "Flat", "Lay rendered dropped items flat like physical objects on the ground.", true));
    private final NumberSetting spinSpeed = addSetting(new NumberSetting(
            "Spin Speed", "Dropped item rotation speed in degrees per tick.", 2.5D, 0.0D, 18.0D, 0.25D));
    private final NumberSetting bobHeight = addSetting(new NumberSetting(
            "Bob Height", "Vertical hover amplitude in blocks.", 0.06D, 0.0D, 0.25D, 0.01D));
    private final NumberSetting scale = addSetting(new NumberSetting(
            "Scale", "Scale applied to dropped item rendering.", 1.0D, 0.5D, 2.0D, 0.05D));

    private Render<EntityItem> previousRenderer;
    private RenderManager replacedManager;

    public ItemPhysicsModule() {
        super("Item Physics", "Smoothly spins and floats dropped items with an optional flat physical presentation.",
                ModuleCategory.RENDER, new Keybind());
    }

    public BooleanSetting getFlat() {
        return flat;
    }

    public NumberSetting getSpinSpeed() {
        return spinSpeed;
    }

    public NumberSetting getBobHeight() {
        return bobHeight;
    }

    public NumberSetting getScale() {
        return scale;
    }

    public static float orbitAngle(double ageTicks, double degreesPerTick) {
        return (float) ((ageTicks * degreesPerTick) % 360.0D);
    }

    public static double bobOffset(double ageTicks, double amplitude) {
        return Math.sin(ageTicks * 0.16D) * amplitude;
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void onEnable() {
        Minecraft minecraft = Minecraft.getMinecraft();
        RenderManager manager = minecraft == null ? null : minecraft.getRenderManager();
        if (manager == null || manager.entityRenderMap == null) {
            return;
        }
        Render<EntityItem> current = (Render<EntityItem>) (Render<?>) manager.entityRenderMap.get(EntityItem.class);
        if (current == null || current instanceof PhysicsItemRenderer) {
            return;
        }
        previousRenderer = current;
        replacedManager = manager;
        manager.entityRenderMap.put(EntityItem.class, new PhysicsItemRenderer(manager, current, this));
    }

    @Override
    protected void onDisable() {
        if (replacedManager != null && previousRenderer != null
                && replacedManager.entityRenderMap != null
                && replacedManager.entityRenderMap.get(EntityItem.class) instanceof PhysicsItemRenderer) {
            replacedManager.entityRenderMap.put(EntityItem.class, previousRenderer);
        }
        previousRenderer = null;
        replacedManager = null;
    }

    private static final class PhysicsItemRenderer extends Render<EntityItem> {
        private final Render<EntityItem> delegate;
        private final ItemPhysicsModule module;

        private PhysicsItemRenderer(RenderManager renderManager, Render<EntityItem> delegate, ItemPhysicsModule module) {
            super(renderManager);
            this.delegate = delegate;
            this.module = module;
        }

        @Override
        public void doRender(EntityItem entity, double x, double y, double z, float entityYaw, float partialTicks) {
            if (entity == null || entity.getEntityItem() == null) {
                return;
            }
            double age = entity.ticksExisted + partialTicks;
            float spin = orbitAngle(age, module.spinSpeed.getValue().doubleValue());
            double bob = bobOffset(age, module.bobHeight.getValue().doubleValue());
            float itemScale = module.scale.getValue().floatValue();
            GlStateManager.pushMatrix();
            try {
                GlStateManager.translate(x, y + bob, z);
                GlStateManager.rotate(spin, 0.0F, 1.0F, 0.0F);
                if (module.flat.getValue().booleanValue()) {
                    GlStateManager.rotate(90.0F, 1.0F, 0.0F, 0.0F);
                }
                GlStateManager.scale(itemScale, itemScale, itemScale);
                delegate.doRender(entity, 0.0D, 0.0D, 0.0D, entityYaw, partialTicks);
            } finally {
                GlStateManager.popMatrix();
            }
        }

        @Override
        protected ResourceLocation getEntityTexture(EntityItem entity) {
            return new ResourceLocation("textures/entity/experience_orb.png");
        }
    }
}

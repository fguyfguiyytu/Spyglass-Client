package com.spyglass.client.hud;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

/**
 * Immutable per-tick target data shared with the HUD renderer. The renderer
 * never queries entities or inventories; it only reads this cached snapshot.
 */
public final class TargetSnapshot {
    private final int entityId;
    private final String name;
    private final float health;
    private final float maxHealth;
    private final float absorption;
    private final double distance;
    private final boolean hurt;
    private final ResourceLocation skin;
    private final ItemStack[] armor;

    public TargetSnapshot(int entityId, String name, float health, float maxHealth, float absorption,
                          double distance, boolean hurt, ResourceLocation skin, ItemStack[] armor) {
        this.entityId = entityId;
        this.name = name == null ? "" : name;
        this.health = Math.max(0.0F, health);
        this.maxHealth = Math.max(1.0F, maxHealth);
        this.absorption = Math.max(0.0F, absorption);
        this.distance = distance;
        this.hurt = hurt;
        this.skin = skin;
        this.armor = copyArmor(armor);
    }

    private static ItemStack[] copyArmor(ItemStack[] source) {
        ItemStack[] result = new ItemStack[4];
        if (source == null) {
            return result;
        }
        // Slots 3..0 map visually to helmet, chestplate, leggings, boots.
        for (int slot = 0; slot < result.length && slot < source.length; slot++) {
            result[slot] = source[source.length - 1 - slot];
        }
        return result;
    }

    public int getEntityId() {
        return entityId;
    }

    public String getName() {
        return name;
    }

    public float getHealth() {
        return health;
    }

    public float getMaxHealth() {
        return maxHealth;
    }

    public float getAbsorption() {
        return absorption;
    }

    public double getDistance() {
        return distance;
    }

    public boolean isHurt() {
        return hurt;
    }

    public ResourceLocation getSkin() {
        return skin;
    }

    public ItemStack[] getArmor() {
        return armor.clone();
    }

    public ItemStack getArmorSlot(int index) {
        return index < 0 || index >= armor.length ? null : armor[index];
    }

    public boolean hasArmor() {
        for (int index = 0; index < armor.length; index++) {
            ItemStack stack = armor[index];
            if (stack != null && stack.stackSize > 0 && stack.getItem() != null) {
                return true;
            }
        }
        return false;
    }

    public float getHealthFraction() {
        return Math.max(0.0F, Math.min(1.0F, health / maxHealth));
    }
}

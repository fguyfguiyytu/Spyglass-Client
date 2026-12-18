package com.spyglass.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Forge client adapter that caches a single valid player target once per client
 * tick so Target HUD never repeats entity queries during rendering.
 *
 * <p>Only information visible to the local client is used: the crosshair hit
 * result, a recently attacked player, health, distance, hurt time, skin and
 * armor stacks. The tracker never performs attacks or changes combat state.</p>
 */
public final class TargetTracker {
    private static final TargetTracker INSTANCE = new TargetTracker();

    private EntityPlayer tracked;
    private EntityPlayer lastAttacked;
    private long lastAttackNanos;
    private WorldClient trackedWorld;
    private volatile TargetSnapshot snapshot;

    private TargetTracker() {
    }

    public static TargetTracker getInstance() {
        return INSTANCE;
    }

    public TargetSnapshot getSnapshot() {
        return snapshot;
    }

    public void clear() {
        tracked = null;
        lastAttacked = null;
        lastAttackNanos = 0L;
        trackedWorld = null;
        snapshot = null;
    }

    @SubscribeEvent
    public void onAttack(AttackEntityEvent event) {
        if (event == null || event.entityPlayer == null || !(event.target instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer target = (EntityPlayer) event.target;
        if (target == event.entityPlayer) {
            return;
        }
        lastAttacked = target;
        lastAttackNanos = System.nanoTime();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        clear();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.thePlayer == null || minecraft.theWorld == null) {
            clear();
            return;
        }
        EntityPlayerSP viewer = minecraft.thePlayer;
        WorldClient world = minecraft.theWorld;
        if (trackedWorld != world) {
            trackedWorld = world;
            tracked = null;
            lastAttacked = null;
            lastAttackNanos = 0L;
            snapshot = null;
        }
        update(minecraft, viewer, world);
    }

    private void update(Minecraft minecraft, EntityPlayerSP viewer, WorldClient world) {
        EntityPlayer crosshair = null;
        MovingObjectPosition hit = minecraft.objectMouseOver;
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.ENTITY
                && hit.entityHit instanceof EntityPlayer) {
            crosshair = (EntityPlayer) hit.entityHit;
        }
        long now = System.nanoTime();
        TargetProbe crosshairProbe = probe(crosshair, viewer, world);
        TargetProbe attackedProbe = probe(lastAttacked, viewer, world);
        TargetProbe selected = TargetSelector.select(crosshairProbe, attackedProbe, now, lastAttackNanos);
        if (selected == null) {
            tracked = null;
            snapshot = null;
            return;
        }
        EntityPlayer candidate = crosshairProbe != null && crosshairProbe.isUsable()
                && crosshairProbe.getEntityId() == selected.getEntityId()
                ? crosshair : lastAttacked;
        if (candidate == null || candidate.isDead) {
            tracked = null;
            snapshot = null;
            return;
        }
        tracked = candidate;
        if (attackedProbe != null && !attackedProbe.isUsable()) {
            lastAttacked = null;
        }
        ResourceLocation skin = null;
        try {
            if (candidate instanceof net.minecraft.client.entity.AbstractClientPlayer) {
                skin = ((net.minecraft.client.entity.AbstractClientPlayer) candidate).getLocationSkin();
            }
        } catch (RuntimeException ignored) {
            skin = null;
        }
        ItemStack[] armor = candidate.inventory == null ? null : candidate.inventory.armorInventory;
        snapshot = new TargetSnapshot(
                candidate.getEntityId(),
                candidate.getName(),
                candidate.getHealth(),
                candidate.getMaxHealth(),
                candidate.getAbsorptionAmount(),
                viewer.getDistanceToEntity(candidate),
                candidate.hurtTime > 0,
                skin,
                armor
        );
    }

    private static TargetProbe probe(EntityPlayer candidate, EntityPlayerSP viewer, WorldClient world) {
        if (candidate == null || candidate == viewer || candidate.isDead || !candidate.isEntityAlive()) {
            return null;
        }
        if (candidate.worldObj != world) {
            return null;
        }
        double distance = viewer.getDistanceToEntity(candidate);
        return TargetProbe.from(candidate.getEntityId(), candidate.getName(), true, distance);
    }
}

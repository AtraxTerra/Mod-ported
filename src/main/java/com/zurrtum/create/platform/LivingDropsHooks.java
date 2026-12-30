package com.zurrtum.create.platform;

import com.zurrtum.create.AllDamageTypes;
import com.zurrtum.create.content.kinetics.deployer.DeployerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * Port-only: what dies between crushing wheels falls straight through, what a deployer kills goes into the deployer.
 *
 * <p>Upstream marks the dying entity in {@code dropAllDeathLoot} and wraps {@code addFreshEntity} where it drops its items.
 * NeoForge keeps those items aside until this event and never makes that call, so the loot of deployers lay on the ground
 * and the one of crushing wheels flew sideways. Create for NeoForge does both here too.
 */
public final class LivingDropsHooks {
    private LivingDropsHooks() {
    }

    public static void onLivingDrops(LivingDropsEvent event) {
        DamageSource source = event.getSource();
        if (source.is(AllDamageTypes.CRUSH)) {
            for (ItemEntity item : event.getDrops()) {
                item.setDeltaMovement(Vec3.ZERO);
            }
        } else if (source.getEntity() instanceof DeployerPlayer player) {
            Inventory inventory = player.cast().getInventory();
            for (ItemEntity item : event.getDrops()) {
                inventory.placeItemBackInInventory(item.getItem());
            }
            event.setCanceled(true);
        }
    }
}

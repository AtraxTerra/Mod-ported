package com.zurrtum.create.content.processing.burner;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.AllSoundEvents;
import com.zurrtum.create.content.processing.burner.BlazeBurnerBlockEntity.FuelType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/** A blaze burner eats the eggs thrown at it, and a splash bottle of water puts a lit one out. Missing from Create Fly. */
public final class BlazeBurnerHandler {
    private static final int EGG_BURN_TIME = 80;

    private BlazeBurnerHandler() {
    }

    public static void onThrowableImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult().getType() != HitResult.Type.BLOCK || !(event.getRayTraceResult() instanceof BlockHitResult hit)) {
            return;
        }
        Projectile projectile = event.getProjectile();
        if (projectile instanceof ThrownEgg) {
            eatEgg(event, projectile, hit);
        } else if (projectile instanceof AbstractThrownPotion potion && !potion.level().isClientSide()) {
            PotionContents contents = potion.getItem().get(DataComponents.POTION_CONTENTS);
            if (contents != null && contents.is(Potions.WATER) && !contents.hasEffects()) {
                Direction face = hit.getDirection();
                BlockPos pos = hit.getBlockPos().relative(face);
                extinguish(potion.level(), pos);
                extinguish(potion.level(), pos.relative(face.getOpposite()));
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    extinguish(potion.level(), pos.relative(side));
                }
            }
        }
    }

    private static void eatEgg(ProjectileImpactEvent event, Projectile egg, BlockHitResult hit) {
        Level level = egg.level();
        if (!(level.getBlockEntity(hit.getBlockPos()) instanceof BlazeBurnerBlockEntity burner)) {
            return;
        }
        event.setCanceled(true);
        egg.setDeltaMovement(Vec3.ZERO);
        egg.discard();
        if (level.isClientSide()) {
            return;
        }
        if (!burner.isCreative() && burner.activeFuel != FuelType.SPECIAL) {
            burner.activeFuel = FuelType.NORMAL;
            burner.remainingBurnTime = Mth.clamp(
                burner.remainingBurnTime + EGG_BURN_TIME,
                0,
                BlazeBurnerBlockEntity.MAX_HEAT_CAPACITY
            );
            burner.updateBlockState();
            burner.notifyUpdate();
        }
        AllSoundEvents.BLAZE_MUNCH.playOnServer(level, burner.getBlockPos());
    }

    private static void extinguish(Level level, BlockPos pos) {
        if (level.getBlockState(pos).is(AllBlocks.LIT_BLAZE_BURNER)) {
            level.playSound(
                null,
                pos,
                SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS,
                0.5F,
                2.6F + (level.getRandom().nextFloat() - level.getRandom().nextFloat()) * 0.8F
            );
            level.setBlockAndUpdate(pos, AllBlocks.BLAZE_BURNER.defaultBlockState());
        }
    }
}

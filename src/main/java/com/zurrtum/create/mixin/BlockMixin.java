package com.zurrtum.create.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.zurrtum.create.content.kinetics.deployer.DeployerHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** What a block gives when a deployer uses it (berries, combs, seeds) goes into the deployer. Missing from Create Fly. */
@Mixin(Block.class)
public class BlockMixin {
    @WrapWithCondition(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private static boolean create$handlePopResource(Level instance, Entity entity) {
        List<ItemEntity> list = DeployerHandler.CAPTURED_BLOCK_DROPS_VIEW.get(entity.blockPosition());
        if (list != null) {
            list.add((ItemEntity) entity);
            return false;
        }
        return true;
    }
}

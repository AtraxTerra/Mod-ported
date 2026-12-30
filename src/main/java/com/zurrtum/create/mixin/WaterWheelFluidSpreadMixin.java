package com.zurrtum.create.mixin;

import com.zurrtum.create.AllBlocks;
import com.zurrtum.create.content.kinetics.base.IRotate;
import com.zurrtum.create.content.kinetics.waterwheel.WaterWheelStructuralBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** What falls on a water wheel runs along it, not over its sides. Missing from Create Fly. */
@Mixin(FlowingFluid.class)
public class WaterWheelFluidSpreadMixin {
    @Inject(method = "canMaybePassThrough(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)Z", at = @At("HEAD"), cancellable = true)
    private void create$stayOnWaterWheel(
        BlockGetter level,
        BlockPos sourcePos,
        BlockState sourceState,
        Direction direction,
        BlockPos testPos,
        BlockState testState,
        FluidState testFluidState,
        CallbackInfoReturnable<Boolean> cir
    ) {
        if (direction.getAxis() == Direction.Axis.Y) {
            return;
        }
        BlockPos belowPos = sourcePos.below();
        BlockState belowState = level.getBlockState(belowPos);
        if (belowState.is(AllBlocks.WATER_WHEEL_STRUCTURAL)) {
            if (AllBlocks.WATER_WHEEL_STRUCTURAL.stillValid(level, belowPos, belowState, false)) {
                belowState = level.getBlockState(WaterWheelStructuralBlock.getMaster(level, belowPos, belowState));
            }
        } else if (!belowState.is(AllBlocks.WATER_WHEEL)) {
            return;
        }
        if (belowState.getBlock() instanceof IRotate wheel && wheel.getRotationAxis(belowState) == direction.getAxis()) {
            cir.setReturnValue(false);
        }
    }
}

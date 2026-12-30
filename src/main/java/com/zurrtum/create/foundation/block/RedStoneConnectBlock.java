package com.zurrtum.create.foundation.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.IBlockExtension;
import org.jspecify.annotations.Nullable;

public interface RedStoneConnectBlock extends IBlockExtension {
    boolean canConnectRedstone(BlockState state, @Nullable Direction side);

    /** Port: the wire asks this one. NeoForge no longer calls the vanilla method RedStoneWireBlockMixin answers for. */
    @Override
    default boolean canConnectRedstone(
        BlockState state,
        BlockGetter level,
        BlockPos pos,
        @Nullable Direction direction
    ) {
        return canConnectRedstone(state, direction);
    }
}

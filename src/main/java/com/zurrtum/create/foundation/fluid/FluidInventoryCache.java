package com.zurrtum.create.foundation.fluid;

import com.zurrtum.create.AllTransfer;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.infrastructure.fluids.FluidInventoryProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** The tank beside a pipe. See {@link com.zurrtum.create.foundation.item.InventoryCache}. */
public class FluidInventoryCache implements Supplier<@Nullable FluidInventory> {
    public final ServerLevel world;
    public final Direction direction;
    public final BlockPos pos;
    private @Nullable Supplier<@Nullable FluidInventory> foreign;

    public FluidInventoryCache(ServerLevel world, BlockPos pos, Direction direction) {
        this.world = world;
        this.direction = direction;
        this.pos = pos;
    }

    @Override
    @Nullable
    public FluidInventory get() {
        BlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof FluidInventoryProvider<?> provider) {
            return provider.getFluidInventory(state, world, pos, null, direction);
        }
        if (foreign == null) {
            foreign = AllTransfer.getCacheFluidInventory(world, pos, direction);
        }
        return foreign == null ? null : foreign.get();
    }
}

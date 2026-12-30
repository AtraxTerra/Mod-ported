package com.zurrtum.create.foundation.item;

import com.zurrtum.create.AllTransfer;
import com.zurrtum.create.infrastructure.items.ItemInventoryProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * The inventory beside a machine.
 *
 * <p>Create's own blocks and vanilla containers are asked every time. Upstream kept what they answered until the block
 * entity changed, and remembered one asker for each position, so a second machine on the same block was never told: it went
 * on filling a chest which had been broken, or the half of a double chest which was gone. A belt under construction, which
 * has no inventory yet, was remembered as having none. Only the blocks of other mods go through a cache, NeoForge's.
 */
public class InventoryCache implements Supplier<@Nullable Container> {
    private final @Nullable BiPredicate<BlockEntity, Direction> filter;
    public final ServerLevel world;
    public final Direction direction;
    public final BlockPos pos;
    private @Nullable Supplier<@Nullable Container> foreign;

    public InventoryCache(
        ServerLevel world,
        BlockPos pos,
        Direction direction,
        @Nullable BiPredicate<BlockEntity, Direction> filter
    ) {
        this.world = world;
        this.direction = direction;
        this.pos = pos;
        this.filter = filter;
    }

    @Override
    @Nullable
    public Container get() {
        BlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        BlockEntity blockEntity = state.hasBlockEntity() ? world.getBlockEntity(pos) : null;
        if (blockEntity != null && filter != null && !filter.test(blockEntity, direction)) {
            return null;
        }
        if (block instanceof ItemInventoryProvider<?> provider) {
            return provider.getInventory(state, world, pos, blockEntity, direction);
        }
        if (block instanceof WorldlyContainerHolder provider) {
            return provider.getContainer(state, world, pos);
        }
        if (blockEntity instanceof Container container) {
            if (blockEntity instanceof ChestBlockEntity && block instanceof ChestBlock chestBlock) {
                return ChestBlock.getContainer(chestBlock, state, world, pos, true);
            }
            return container;
        }
        if (foreign == null) {
            foreign = AllTransfer.getCacheInventory(world, pos, direction, filter);
        }
        return foreign == null ? null : foreign.get();
    }
}

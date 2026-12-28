package com.zurrtum.create.infrastructure.transfer;

import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.infrastructure.fluids.FluidInventoryProvider;
import com.zurrtum.create.infrastructure.items.ItemInventoryProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/**
 * What a block gives to Create through {@link ItemInventoryProvider} or {@link FluidInventoryProvider}, given to every other
 * mod as a capability.
 *
 * <p>Create asks the block before it asks for a capability, so an addon which only implements these interfaces works with the
 * pipes and the funnels of Create and is invisible to everything else: the engines, barrels and tanks of Diesel Generators
 * were. Runs last, and leaves alone the blocks which registered a capability of their own.
 */
public final class ProvidedCapabilities {
    private ProvidedCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof ItemInventoryProvider<?> items && !event.isBlockRegistered(Capabilities.Item.BLOCK, block)) {
                event.registerBlock(
                    Capabilities.Item.BLOCK,
                    (level, pos, state, be, side) -> {
                        BlockPos at = pos.immutable();
                        return Provided.of(level, at, block, () -> items(items, level, at, side));
                    },
                    block
                );
            }
            if (block instanceof FluidInventoryProvider<?> fluids && !event.isBlockRegistered(Capabilities.Fluid.BLOCK, block)) {
                event.registerBlock(
                    Capabilities.Fluid.BLOCK,
                    (level, pos, state, be, side) -> {
                        BlockPos at = pos.immutable();
                        return Provided.of(level, at, block, () -> fluids(fluids, level, at, side));
                    },
                    block
                );
            }
        }
    }

    private static @Nullable ResourceHandler<ItemResource> items(
        ItemInventoryProvider<?> provider,
        Level level,
        BlockPos pos,
        @Nullable Direction side
    ) {
        Container inventory = provider.getInventory(null, level, pos, null, side);
        if (inventory instanceof WorldlyContainer sided && side != null) {
            return new WorldlyContainerWrapper(sided, side);
        }
        return inventory == null ? null : VanillaContainerWrapper.of(inventory);
    }

    private static @Nullable ResourceHandler<FluidResource> fluids(
        FluidInventoryProvider<?> provider,
        Level level,
        BlockPos pos,
        @Nullable Direction side
    ) {
        FluidInventory inventory = provider.getFluidInventory(null, level, pos, null, side);
        return inventory == null ? null : FluidInventoryStorage.of(inventory, side);
    }

    /**
     * Asks the block at every use. A tank of many blocks gives another inventory once it has grown, and nothing tells those
     * who keep the capability of one of its blocks.
     */
    private record Provided<R extends Resource>(Supplier<@Nullable ResourceHandler<R>> now) implements ResourceHandler<R> {
        static <R extends Resource> @Nullable ResourceHandler<R> of(
            Level level,
            BlockPos pos,
            Block block,
            Supplier<@Nullable ResourceHandler<R>> asked
        ) {
            return asked.get() == null ? null :
                new Provided<>(() -> level.isLoaded(pos) && level.getBlockState(pos).is(block) ? asked.get() : null);
        }

        @Override
        public int size() {
            ResourceHandler<R> handler = now.get();
            return handler == null ? 0 : handler.size();
        }

        /** The handler, if it still has this index: it may have changed since {@link #size()} was asked. */
        private @Nullable ResourceHandler<R> at(int index) {
            ResourceHandler<R> handler = now.get();
            return handler != null && index < handler.size() ? handler : null;
        }

        @Override
        public R getResource(int index) {
            return now.get().getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            ResourceHandler<R> handler = at(index);
            return handler == null ? 0 : handler.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, R resource) {
            ResourceHandler<R> handler = at(index);
            return handler == null ? 0 : handler.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, R resource) {
            ResourceHandler<R> handler = at(index);
            return handler != null && handler.isValid(index, resource);
        }

        @Override
        public int insert(int index, R resource, int amount, TransactionContext transaction) {
            ResourceHandler<R> handler = at(index);
            return handler == null ? 0 : handler.insert(index, resource, amount, transaction);
        }

        @Override
        public int extract(int index, R resource, int amount, TransactionContext transaction) {
            ResourceHandler<R> handler = at(index);
            return handler == null ? 0 : handler.extract(index, resource, amount, transaction);
        }
    }
}

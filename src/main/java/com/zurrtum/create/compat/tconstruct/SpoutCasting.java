package com.zurrtum.create.compat.tconstruct;

import com.zurrtum.create.api.behaviour.spouting.BlockSpoutingBehaviour;
import com.zurrtum.create.content.fluids.spout.SpoutBlockEntity;
import com.zurrtum.create.foundation.fluid.FluidHelper;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import com.zurrtum.create.infrastructure.fluids.FluidInventory;
import com.zurrtum.create.infrastructure.fluids.FluidStack;
import com.zurrtum.create.platform.FluidUnits;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.jspecify.annotations.Nullable;

/** Spouts pour into the casting tables and basins of Tinkers' Construct. Of Create for NeoForge, missing from Create Fly. */
public enum SpoutCasting implements BlockSpoutingBehaviour {
    INSTANCE;

    public static final String TCONSTRUCT = "tconstruct";

    /** Asked for each block entity type a spout meets: Tinkers' Construct registers its own after Create. */
    @Nullable
    public static BlockSpoutingBehaviour provider(BlockEntityType<?> type) {
        Identifier id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
        if (id == null || !id.getNamespace().equals(TCONSTRUCT)) {
            return null;
        }
        return id.getPath().equals("table") || id.getPath().equals("basin") ? INSTANCE : null;
    }

    @Override
    public int fillBlock(Level level, BlockPos pos, SpoutBlockEntity spout, FluidStack availableFluid, boolean simulate) {
        if (!AllConfigs.server().recipes.allowCastingBySpout.get()) {
            return 0;
        }
        FluidInventory inventory = FluidHelper.getFluidInventory(level, pos, Direction.UP);
        if (inventory == null || inventory.size() != 1) {
            return 0;
        }
        FluidStack contained = inventory.getStack(0);
        if (!contained.isEmpty() && !FluidStack.areFluidsAndComponentsEqual(contained, availableFluid)) {
            return 0;
        }

        // Do not fill if it would only partially fill the table (unless over a bucket)
        int amount = availableFluid.getAmount();
        if (amount < FluidUnits.DROPLETS_PER_BUCKET && inventory.countSpace(
            availableFluid,
            amount + FluidUnits.DROPLETS_PER_MILLIBUCKET
        ) > amount) {
            return 0;
        }
        return simulate ? inventory.countSpace(availableFluid, amount) : inventory.insert(availableFluid, amount);
    }
}

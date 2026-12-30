package com.zurrtum.create.content.fluids;

import com.zurrtum.create.infrastructure.fluids.FlowableFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BottleItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Create's fluids, tagged as water, do not fill bottles with water. Of Create for NeoForge, missing from Create Fly. */
public class FluidBottleItemHook extends Item {
    private FluidBottleItemHook(Properties properties) {
        super(properties);
    }

    public static void preventWaterBottlesFromCreatesFluids(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getItemStack().getItem() instanceof BottleItem)) {
            return;
        }
        Level level = event.getLevel();
        Player player = event.getEntity();
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        if (!level.mayInteract(player, pos)) {
            return;
        }
        FluidState fluid = level.getFluidState(pos);
        if (fluid.is(FluidTags.WATER) && fluid.getType() instanceof FlowableFluid) {
            event.setCancellationResult(InteractionResult.PASS);
            event.setCanceled(true);
        }
    }
}

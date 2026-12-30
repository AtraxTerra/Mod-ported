package com.zurrtum.create.content.logistics.itemHatch;

import com.zurrtum.create.AllBlocks;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Sneaking puts the item in hand through the hatch: Minecraft would use the item instead. Missing from Create Fly. */
public final class ItemHatchHandler {
    private ItemHatchHandler() {
    }

    public static void useOnItemHatchIgnoresSneak(PlayerInteractEvent.RightClickBlock event) {
        if (event.getUseItem() == TriState.DEFAULT && event.getLevel().getBlockState(event.getPos()).is(AllBlocks.ITEM_HATCH)) {
            event.setUseBlock(TriState.TRUE);
        }
    }
}

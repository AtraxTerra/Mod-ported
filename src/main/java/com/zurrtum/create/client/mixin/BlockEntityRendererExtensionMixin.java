package com.zurrtum.create.client.mixin;

import com.zurrtum.create.foundation.blockEntity.CachedRenderBBBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.extensions.IBlockEntityRendererExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * NeoForge asks the renderer for the space a block entity takes on screen, one block unless told otherwise, and leaves out what
 * is not in view: a tall tank looked empty and the items of a belt vanished as soon as their first block left the screen.
 * The block entities know their box, as in the official mod (SafeBlockEntityRenderer there).
 */
@Mixin(IBlockEntityRendererExtension.class)
public interface BlockEntityRendererExtensionMixin {
    @Inject(method = "getRenderBoundingBox", at = @At("HEAD"), cancellable = true)
    private void create$ownBox(BlockEntity blockEntity, CallbackInfoReturnable<AABB> cir) {
        if (blockEntity instanceof CachedRenderBBBlockEntity cached) {
            cir.setReturnValue(cached.getRenderBoundingBox());
        }
    }
}

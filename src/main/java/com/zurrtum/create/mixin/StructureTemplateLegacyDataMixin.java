package com.zurrtum.create.mixin;

import com.zurrtum.create.platform.LegacyBlockEntityData;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Port-only: a schematic made with the original Create, as those people share are, keeps the settings and the contents of
 * its machines. A structure does not go through {@code BlockEntity.loadStatic}. See {@link LegacyBlockEntityData}.
 */
@Mixin(StructureTemplate.class)
public class StructureTemplateLegacyDataMixin {
    @Inject(method = "load(Lnet/minecraft/core/HolderGetter;Lnet/minecraft/nbt/CompoundTag;)V", at = @At("HEAD"))
    private void create$upgradeLegacyData(HolderGetter<Block> blockLookup, CompoundTag tag, CallbackInfo ci) {
        int version = NbtUtils.getDataVersion(tag, SharedConstants.getCurrentVersion().dataVersion().version());
        for (Tag block : tag.getListOrEmpty("blocks")) {
            if (block instanceof CompoundTag entry && entry.get("nbt") instanceof CompoundTag nbt) {
                LegacyBlockEntityData.upgrade(nbt, version);
            }
        }
    }
}

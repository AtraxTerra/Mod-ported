package com.zurrtum.create.mixin;

import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.component.DataComponents;
import com.zurrtum.create.AllAdvancements;
import com.zurrtum.create.AllItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SmithingMenu.class)
public class SmithingMenuMixin {
    /** A backtank made of an enchanted chestplate keeps only what a backtank can have. Missing from Create Fly. */
    @Inject(method = "createResult()V", at = @At("TAIL"))
    private void create$onlySupportedEnchantments(CallbackInfo ci) {
        SmithingMenu menu = (SmithingMenu) (Object) this;
        ItemStack result = menu.getSlot(menu.getResultSlot()).getItem();
        if (result.is(AllItems.COPPER_BACKTANK) || result.is(AllItems.NETHERITE_BACKTANK)) {
            ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(result.getTagEnchantments());
            enchantments.removeIf(enchantment -> !result.supportsEnchantment(enchantment));
            result.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
        }
    }

    @Inject(method = "onTake(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/ResultContainer;awardUsedRecipes(Lnet/minecraft/world/entity/player/Player;Ljava/util/List;)V"))
    private void onTakeOutput(Player player, ItemStack carried, CallbackInfo ci) {
        if ((carried.is(AllItems.CARDBOARD_HELMET) || carried.is(AllItems.CARDBOARD_CHESTPLATE) || carried.is(AllItems.CARDBOARD_LEGGINGS) || carried.is(
            AllItems.CARDBOARD_BOOTS)) && player instanceof ServerPlayer serverPlayer) {
            AllAdvancements.CARDBOARD_ARMOR_TRIM.trigger(serverPlayer);
        }
    }
}

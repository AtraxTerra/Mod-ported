package com.zurrtum.create.mixin;

import com.zurrtum.create.AllDamageTypes;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Port-only: crushing wheels loot as a weapon with Looting II, as in Create for NeoForge. */
@Mixin(EnchantedCountIncreaseFunction.class)
public abstract class EnchantedCountIncreaseFunctionMixin {
    @Shadow
    @Final
    private NumberProvider count;

    @Shadow
    @Final
    private int limit;

    @Shadow
    protected abstract boolean hasLimit();

    @Inject(method = "run(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/storage/loot/LootContext;)Lnet/minecraft/world/item/ItemStack;", at = @At("TAIL"))
    private void crushingWheelsLoot(ItemStack stack, LootContext context, CallbackInfoReturnable<ItemStack> cir) {
        DamageSource source = context.getOptionalParameter(LootContextParams.DAMAGE_SOURCE);
        if (source != null && source.is(AllDamageTypes.CRUSH)) {
            stack.grow(Math.round(2 * count.getFloat(context)));
            if (hasLimit()) {
                stack.limitSize(limit);
            }
        }
    }
}

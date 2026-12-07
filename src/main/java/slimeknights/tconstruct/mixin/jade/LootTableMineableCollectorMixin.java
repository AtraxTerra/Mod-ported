package slimeknights.tconstruct.mixin.jade;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Skips Jade's shearable-block collection while the lookup it is given has no loot tables yet.
 *
 * <p>Jade changed the method between versions: 26.1 has {@code onTagsUpdated(Provider, boolean client)},
 * 26.2 has {@code onTagsUpdated(Provider)} and only calls it on the server. One injector per signature,
 * each with an explicit descriptor and {@code require = 0}: the one matching the installed Jade applies,
 * the other matches nothing. With the old single injector, Jade 26.2.10 failed the whole mixin with an
 * {@code InvalidInjectionException} at every start.
 */
@Mixin(targets = "snownee.jade.addon.harvest.LootTableMineableCollector", remap = false)
public class LootTableMineableCollectorMixin {
  /** Jade 26.2 and later. */
  @Inject(method = "onTagsUpdated(Lnet/minecraft/core/HolderLookup$Provider;)V", at = @At("HEAD"), cancellable = true, require = 0)
  private static void tconstruct$skipUntilLootTablesExist(HolderLookup.Provider lookupProvider, CallbackInfo ci) {
    if (lookupProvider.lookup(Registries.LOOT_TABLE).isEmpty()) {
      ci.cancel();
    }
  }

  /** Jade 26.1 and earlier, which also pass whether the update is client side. */
  @Inject(method = "onTagsUpdated(Lnet/minecraft/core/HolderLookup$Provider;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
  private static void tconstruct$skipUntilLootTablesExistWithSide(HolderLookup.Provider lookupProvider, boolean client, CallbackInfo ci) {
    if (lookupProvider.lookup(Registries.LOOT_TABLE).isEmpty()) {
      ci.cancel();
    }
  }
}

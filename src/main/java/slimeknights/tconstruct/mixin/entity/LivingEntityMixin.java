package slimeknights.tconstruct.mixin.entity;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.tools.TinkerToolActions;

/**
 * Lets tools with the shield disable action (axes) disable shields. Minecraft 26 reads the time from the item's weapon
 * component, which cannot depend on the tool's materials and modifiers; 5 seconds is what vanilla axes have.
 */
@Mixin(LivingEntity.class)
public class LivingEntityMixin {
  @Inject(method = "getSecondsToDisableBlocking", at = @At("HEAD"), cancellable = true)
  private void tconstruct$toolsDisableShields(CallbackInfoReturnable<Float> cir) {
    LivingEntity self = (LivingEntity)(Object)this;
    ItemStack weapon = self.getWeaponItem();
    if (weapon.getItem() instanceof IModifiable && weapon == self.getActiveItem() && weapon.canPerformAction(TinkerToolActions.SHIELD_DISABLE)) {
      cir.setReturnValue(5.0f);
    }
  }
}

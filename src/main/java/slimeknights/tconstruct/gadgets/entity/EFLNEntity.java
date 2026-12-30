package slimeknights.tconstruct.gadgets.entity;

import net.minecraft.world.item.Item;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion.BlockInteraction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import slimeknights.tconstruct.gadgets.TinkerGadgets;

/** @deprecated use {@link slimeknights.tconstruct.tools.entity.ThrownShuriken} */
@Deprecated
public class EFLNEntity extends ThrowableItemProjectile {
  public EFLNEntity(EntityType<? extends EFLNEntity> type, Level level) {
    super(type, level);
  }

  public EFLNEntity(Level level, LivingEntity thrower) {
    super(TinkerGadgets.eflnEntity.get(), thrower, level, new ItemStack(TinkerGadgets.efln.get()));
  }

  public EFLNEntity(Level level, double x, double y, double z) {
    super(TinkerGadgets.eflnEntity.get(), x, y, z, level, new ItemStack(TinkerGadgets.efln.get()));
  }

  @Override
  protected Item getDefaultItem() {
    return TinkerGadgets.efln.get();
  }

  @Override
  public void setItem(ItemStack stack) {
    // thrown from the last of a stack, it has nothing left to show
    if (!stack.isEmpty()) {
      super.setItem(stack);
    }
  }

  @Override
  protected void onHit(HitResult result) {
    if (!level().isClientSide()) {
      new EFLNExplosion(level(), position(), 4f, this, 8f, null, 1, false, BlockInteraction.DESTROY).handleServer();
      this.discard();
    }
  }
}

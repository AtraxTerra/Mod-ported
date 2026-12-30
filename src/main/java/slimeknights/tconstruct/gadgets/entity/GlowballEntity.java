package slimeknights.tconstruct.gadgets.entity;

import net.minecraft.world.item.Item;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import slimeknights.tconstruct.gadgets.TinkerGadgets;
import slimeknights.tconstruct.shared.TinkerCommons;

/** @deprecated use {@link slimeknights.tconstruct.tools.entity.ThrownShuriken} */
@Deprecated
public class GlowballEntity extends ThrowableItemProjectile {
  public GlowballEntity(EntityType<? extends GlowballEntity> type, Level level) {
    super(type, level);
  }

  public GlowballEntity(Level level, LivingEntity thrower) {
    super(TinkerGadgets.glowBallEntity.get(), thrower, level, new ItemStack(TinkerGadgets.glowBall.get()));
  }

  public GlowballEntity(Level level, double x, double y, double z) {
    super(TinkerGadgets.glowBallEntity.get(), x, y, z, level, new ItemStack(TinkerGadgets.glowBall.get()));
  }

  @Override
  protected Item getDefaultItem() {
    return TinkerGadgets.glowBall.get();
  }

  @Override
  public void setItem(ItemStack stack) {
    // thrown from the last of a stack, it has nothing left to show
    if (!stack.isEmpty()) {
      super.setItem(stack);
    }
  }

  @SuppressWarnings("ConstantConditions")
  @Override
  protected void onHit(HitResult result) {
    if (!level().isClientSide()) {
      BlockPos position = null;
      Direction direction = Direction.DOWN;

      if (result.getType() == HitResult.Type.ENTITY) {
        position = ((EntityHitResult) result).getEntity().blockPosition();
      }

      if (result.getType() == HitResult.Type.BLOCK) {
        BlockHitResult blockHit = (BlockHitResult) result;
        position = blockHit.getBlockPos().relative(blockHit.getDirection());
        direction = blockHit.getDirection().getOpposite();
      }

      if (position != null) {
        TinkerCommons.glowBlock.get().addGlow(level(), position, direction);
      }
    }

    if (!level().isClientSide()) {
      level().broadcastEntityEvent(this, (byte) 3);
      this.discard();
    }
  }
}

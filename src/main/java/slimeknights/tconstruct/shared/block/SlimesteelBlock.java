package slimeknights.tconstruct.shared.block;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;

public class SlimesteelBlock extends Block {
  public SlimesteelBlock(Properties properties) {
    super(properties);
  }

  public boolean isSlimeBlock(BlockState state) {
    return true;
  }

  public boolean canStickTo(BlockState state, BlockState other) {
    return other.isSlimeBlock();
  }

  @Override
  public void fallOn(Level worldIn, BlockState state, BlockPos pos, Entity entityIn, double fallDistance) {
    if (entityIn.isSuppressingBounce()) {
      super.fallOn(worldIn, state, pos, entityIn, fallDistance);
    } else {
      entityIn.causeFallDamage((float) fallDistance, 0.0F, worldIn.damageSources().fall());
    }
  }

  /** Living entities bounce back at three quarters of their speed, dropped items a little less; sneaking stops the bounce. */
  @Override
  public float getBounceRestitution(Level level, BlockPos pos, BlockState state, Entity entity) {
    if (entity.isSuppressingBounce() || !(entity instanceof LivingEntity) && !(entity instanceof ItemEntity)) {
      return super.getBounceRestitution(level, pos, state, entity);
    }
    return entity instanceof LivingEntity ? 0.75f : 0.6f;
  }

  @Override
  protected boolean isPathfindable(BlockState state, PathComputationType type) {
    return false;
  }
}

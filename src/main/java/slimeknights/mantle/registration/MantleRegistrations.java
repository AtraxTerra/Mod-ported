package slimeknights.mantle.registration;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;

/**
 * Various objects registered under Mantle.
 */
public class MantleRegistrations {
  private MantleRegistrations() {}

  // Minecraft 26.2 moved the vanilla block entity types to BlockEntityTypes
  public static final BlockEntityType<?> SIGN = BlockEntityTypes.SIGN;

  public static final BlockEntityType<?> HANGING_SIGN = BlockEntityTypes.HANGING_SIGN;
}

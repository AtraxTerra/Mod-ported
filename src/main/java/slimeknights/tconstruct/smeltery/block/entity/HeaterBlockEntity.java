package slimeknights.tconstruct.smeltery.block.entity;

import slimeknights.mantle.block.InventoryBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.items.IItemHandler;
import slimeknights.mantle.block.entity.NameableBlockEntity;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.block.entity.inventory.HeaterItemHandler;
import slimeknights.tconstruct.smeltery.menu.SingleItemContainerMenu;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/** Tile entity for the heater block below the melter */
public class HeaterBlockEntity extends NameableBlockEntity {
  private static final String TAG_ITEM = "item";
  private static final Component TITLE = TConstruct.makeTranslation("gui", "heater");

  private final HeaterItemHandler itemHandler = new HeaterItemHandler(this);


  protected HeaterBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
    super(type, pos, state, TITLE);
  }

  public HeaterBlockEntity(BlockPos pos, BlockState state) {
    this(TinkerSmeltery.heater.get(), pos, state);
  }

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(int id, Inventory inventory, Player playerEntity) {
    return new SingleItemContainerMenu(id, inventory, this);
  }

  /* Capability */

  public IItemHandler getItemCapability() {
    return itemHandler;
  }


  /* NBT */
  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    itemHandler.setStack(input.read(TAG_ITEM, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
  }

  @Override
  public void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    if (!itemHandler.getStack().isEmpty()) {
      output.store(TAG_ITEM, ItemStack.OPTIONAL_CODEC, itemHandler.getStack());
    }
  }

  /** Drops what the block holds. The game removes this block entity before the block's affectNeighborsAfterRemoval. */
  @Override
  public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
    super.preRemoveSideEffects(pos, oldState);
    if (level != null) {
      InventoryBlock.dropInventoryItems(level, pos, itemHandler);
    }
  }
}

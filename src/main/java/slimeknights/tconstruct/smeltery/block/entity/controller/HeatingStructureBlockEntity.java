package slimeknights.tconstruct.smeltery.block.entity.controller;

import slimeknights.mantle.block.InventoryBlock;
import lombok.Getter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.model.data.ModelData;

import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import slimeknights.mantle.block.entity.IRetexturedBlockEntity;
import slimeknights.mantle.block.entity.NameableBlockEntity;
import slimeknights.mantle.util.BlockEntityHelper;
import slimeknights.mantle.util.RetexturedHelper;
import slimeknights.tconstruct.common.multiblock.IMasterLogic;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.common.multiblock.IServantLogic;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.common.network.TinkerNetwork;
import slimeknights.mantle.Mantle;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.library.client.model.ModelProperties;

import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.controller.ControllerBlock;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.controller.SmelteryControllerBlock;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.module.EntityMeltingModule;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.module.MeltingModuleInventory;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.module.MultitankFuelModule;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.multiblock.HeatingStructureMultiblock;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.multiblock.HeatingStructureMultiblock.StructureData;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.multiblock.MultiblockResult;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.tank.IDisplayFluidListener;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.tank.ISmelteryTankHandler;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.block.entity.tank.SmelteryTank;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.menu.HeatingStructureContainerMenu;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.network.StructureErrorPositionPacket;
import slimeknights.tconstruct.library.utils.BlockPosNbt;
import slimeknights.tconstruct.smeltery.network.StructureUpdatePacket;
import slimeknights.tconstruct.library.utils.BlockPosNbt;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import static slimeknights.mantle.util.RetexturedHelper.TAG_TEXTURE;

public abstract class HeatingStructureBlockEntity extends NameableBlockEntity implements IMasterLogic, ISmelteryTankHandler, IRetexturedBlockEntity {
  private static final String TAG_STRUCTURE = "multiblock";
  private static final String TAG_TANK = "tank";
  private static final String TAG_INVENTORY = "inventory";
  private static final String TAG_ERROR_POS = "lastError";
  private static final String TAG_FUEL = "fuel_data";

  /** Ticker instance for the serverside */
  public static final BlockEntityTicker<HeatingStructureBlockEntity> SERVER_TICKER = (level, pos, state, self) -> self.serverTick(level, pos, state);
  /** Ticker instance for the clientside */
  public static final BlockEntityTicker<HeatingStructureBlockEntity> CLIENT_TICKER = (level, pos, state, self) -> self.clientTick(level, pos, state);

  /** Sub module to detect the multiblock for this structure */
  private final HeatingStructureMultiblock<?> multiblock = createMultiblock();

  /** Position of the block causing the structure to not form */
  @Nullable @Getter
  private BlockPos errorPos;
  /** Number of ticks the error will remain visible for */
  private int errorVisibleFor = 0;
  /** Temporary hack until forge fixes {@link #onLoad()}, do a first tick listener here as drains don't tick */
  private boolean addedFluidListeners = false;

  /* Saved data, written to Tag */
  /** Current structure contents */
  @Nullable @Getter
  protected StructureData structure;
  /** Tank instance for this smeltery */
  @Getter
  protected final SmelteryTank<HeatingStructureBlockEntity> tank = new SmelteryTank<>(this);

  /** Inventory handling melting items */
  @Getter
  protected final MeltingModuleInventory meltingInventory = createMeltingInventory();

  /** Fuel module */
  @Getter
  protected final MultitankFuelModule fuelModule = new MultitankFuelModule(this, () -> structure != null ? structure.getTanks() : Collections.emptyList());
  /** Current fuel consumption rate */
  protected int fuelRate = 1;


  /** Module handling entity interaction */
  protected final EntityMeltingModule entityModule = new EntityMeltingModule(this, tank, this::canMeltEntities, this::insertIntoInventory, () -> structure == null ? null : structure.getBounds());


  /* Instance data, this data is not written to Tag */
  /** Timer to allow delaying actions based on number of ticks alive */
  protected int tick = 0;
  /** Updates every second. Once it reaches 10, checks above the smeltery for a layer to see if we can expand up */
  private int expandCounter = 0;
  /** If true, structure will check for an update next tick */
  private boolean structureUpdateQueued = false;
  /** If true, fluids have changed since the last update and should be synced to the client, synced at most once every 4 ticks */
  private boolean fluidUpdateQueued = false;
  /** Cache of the bounds for the case of no structure */
  private AABB defaultBounds;
  @Nonnull
  @Getter
  private Block texture = Blocks.AIR;

  /* Client display */
  private final List<WeakReference<IDisplayFluidListener>> fluidDisplayListeners = new ArrayList<>();

  /* Misc helpers */
  /** Function to drop an item */
  protected final Consumer<ItemStack> dropItem = this::dropItem;
  /** Fluid being displayed in the block model */
  private FluidStack displayFluid = FluidStack.EMPTY;

  protected HeatingStructureBlockEntity(BlockEntityType<? extends HeatingStructureBlockEntity> type, BlockPos pos, BlockState state, Component name) {
    super(type, pos, state, name);
  }

  /* Abstract methods */

  /** Creates the multiblock for this tile */
  protected abstract HeatingStructureMultiblock<?> createMultiblock();

  /** Creates the melting inventory for this structure  */
  protected abstract MeltingModuleInventory createMeltingInventory();

  /** Called while active to heat the contained items */
  protected abstract void heat();

  /** Called while inactive or we lack a fuel tank to cool contained items */
  protected void cool() {
    // every 4 ticks, consume fuel and cool items, so an invalid structure doesn't keep smelting
    switch (tick % 4) {
      // skipping first tick: no finding fuel if invalid
      // second tick: cool items if we lack fuel
      case 1 -> {
        // will be nice though: no cooling if we have fuel; leave them hot until that drains
        // we won't seek out new fuel though so eventually they will start cooling
        if (!fuelModule.hasFuel()) {
          meltingInventory.coolItems();
        }
      }
      // skipping third tick: no alloys to alloy
      // fourth tick: consume fuel
      case 3 -> {
        if (fuelModule.hasFuel() && fuelRate > 0) {
          fuelModule.decreaseFuel(fuelRate);
        }
      }
    }
  }

  /* Logic */

  /** Updates the error position and syncs to the client if relevant */
  private void updateErrorPos() {
    BlockPos oldErrorPos = this.errorPos;
    this.errorPos = multiblock.getLastResult().getPos();
    if (!Objects.equals(oldErrorPos, errorPos)) {
      TinkerNetwork.getInstance().sendToClientsAround(new StructureErrorPositionPacket(worldPosition, errorPos), level, worldPosition);
    }
  }

  /** Updates all drain listeners */
  private void updateFluidListeners(StructureData newStructure) {
    if (level != null) {
      // we never actually sync to client that the structure was removed, only added or changed
      // as a result, we have no idea which positions we already have listeners for and which positions are new
      // easiest approach is to just clear the list and rescan the whole structure; saves having to validate old listeners and ensure no duplicates
      fluidDisplayListeners.clear();
      newStructure.forEachContained(sPos -> {
        if (level.hasChunkAt(sPos) && level.getBlockEntity(sPos) instanceof IDisplayFluidListener listener) {
          fluidDisplayListeners.add(new WeakReference<>(listener));
        }
      });

      // if we have listeners and a fluid, send a first update
      if (!fluidDisplayListeners.isEmpty()) {
        FluidStack fluid = tank.getFluidInTank(0);
        if (!fluid.isEmpty()) {
          updateListeners(fluid.copy());
        }
      }
    }
  }

  /** Handles the client tick */
  protected void clientTick(Level level, BlockPos pos, BlockState state) {
    if (errorVisibleFor > 0) {
      errorVisibleFor--;
    }
    // forge's onLoad method is called before reading from NBT client side
    // so a first tick handler is our only choice for reading this
    if (!addedFluidListeners) {
      addedFluidListeners = true;
      if (structure != null) {
        updateFluidListeners(structure);
      }
    }
  }

  /** Handles the server tick */
  protected void serverTick(Level level, BlockPos pos, BlockState state) {
    if (level.isClientSide()) {
      if (errorVisibleFor > 0) {
        errorVisibleFor--;
      }
      return;
    }
    // invalid state, just a safety check in case its air somehow
    if (!state.hasProperty(ControllerBlock.IN_STRUCTURE)) {
      return;
    }

    // run structure update if requested
    if (structureUpdateQueued) {
      checkStructure();
      structureUpdateQueued = false;
    }

    // if we have a structure, run smeltery logic
    if (structure != null && state.getValue(SmelteryControllerBlock.IN_STRUCTURE)) {
      // every 15 seconds, check above the smeltery to try to expand
      if (tick == 0) {
        expandCounter++;
        if (expandCounter >= 10 && structure.getInnerY() < multiblock.getMaxHeight()) {
          expandCounter = 0;
          // instead of rechecking the whole structure, just recheck the layer above and queue an update if its usable
          if (multiblock.canExpand(structure, level)) {
            updateStructure();
          } else {
            updateErrorPos();
          }
        }
      } else if (tick % 4 == 0) {
        // check the next inside position to see if its a valid inner block every other tick
        if (!multiblock.isInnerBlock(level, structure.getNextInsideCheck())) {
          updateStructure();
        }
      }

      // main heating logic
      heat();

      // fluid update sync every four ticks, whether it has tanks or not
      if (tick % 4 == 3) {
        if (fluidUpdateQueued) {
          fluidUpdateQueued = false;
          tank.syncFluids();
          syncTankToViewers();
        }
      }
    } else {
      // every second, try to reform structure
      if (tick == 0) {
        updateStructure();
      }
      cool();
    }

    // update tick timer
    tick = (tick + 1) % 20;
  }

  /**
   * Drops an item into the level
   * @param stack  Item to drop
   */
  protected void dropItem(ItemStack stack) {
    assert level != null;
    if (!level.isClientSide() && !stack.isEmpty()) {
      double x = (double)(level.getRandom().nextFloat() * 0.5F) + 0.25D;
      double y = (double)(level.getRandom().nextFloat() * 0.5F) + 0.25D;
      double z = (double)(level.getRandom().nextFloat() * 0.5F) + 0.25D;
      BlockPos pos = this.worldPosition.relative(getBlockState().getValue(ControllerBlock.FACING));
      ItemEntity itementity = new ItemEntity(level, (double)pos.getX() + x, (double)pos.getY() + y, (double)pos.getZ() + z, stack);
      itementity.setDefaultPickUpDelay();
      level.addFreshEntity(itementity);
    }
  }


  /* Load */

  @Override
  public void onLoad() {
    super.onLoad();
    // just to clear out invalid references to the old master/no master, nothing should actually change behavior
    if (level != null && !level.isClientSide() && structure != null) {
      structure.forEachContained(pos -> {
        if (level.getBlockEntity(pos) instanceof IServantLogic servant) {
          servant.onMasterLoad(this);
        }
      });
    }
  }

  @Override
  public <T extends BlockEntity & IServantLogic> void onServantLoad(T servant) {
    // if it's a tank, ensure the fluid tank listener is tracking it
    if (structure != null && structure.getTanks().contains(servant.getBlockPos())) {
      fuelModule.ensureTankPresent(servant);
    }
  }

  /* Capability */

  public IItemHandler getItemCapability() {
    return meltingInventory;
  }

  @Override
  public IFluidHandler getFluidCapability() {
    return structure == null ? net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler.INSTANCE : tank;
  }

  /* Structure */

  /**
   * Marks the smeltery for a structure check
   */
  public void updateStructure() {
    structureUpdateQueued = true;
    if (true) {
    }
  }

  /** Refreshes the multiblock immediately before opening the menu. */
  public boolean refreshStructureNow() {
    checkStructure();
    structureUpdateQueued = false;
    return structure != null;
  }

  /**
   * Sets the structure and updates results of the new size, good method to override
   * @param structure  New structure
   */
  protected void setStructure(@Nullable StructureData structure) {
    this.structure = structure;
    fuelModule.clearFluidListeners();
  }

  /**
   * Attempts to locate a valid smeltery structure
   */
  protected void checkStructure() {
    if (level == null || level.isClientSide()) {
      return;
    }
    boolean wasFormed = getBlockState().getValue(ControllerBlock.IN_STRUCTURE);
    StructureData oldStructure = structure;
    StructureData newStructure = multiblock.detectMultiblock(level, worldPosition, getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING));

    // update block state
    boolean formed = newStructure != null;
    if (true) {
    }
    if (formed != wasFormed) {
      BlockState newState = getBlockState().setValue(ControllerBlock.IN_STRUCTURE, formed);
      // ensure unformed smelteries are marked as inactive
      if (!formed) {
        newState = newState.setValue(ControllerBlock.ACTIVE, false);
      }
      level.setBlockAndUpdate(worldPosition, newState);
    }

    // structure info updates
    if (formed) {
      // sync size to the client
      TinkerNetwork.getInstance().sendToClientsAround(
        new StructureUpdatePacket(worldPosition, newStructure.getMinPos(), newStructure.getMaxPos(), newStructure.getTanks()), level, worldPosition);


      // set master positions
      newStructure.assignMaster(this, oldStructure);
      setStructure(newStructure);
    } else {

      // clear positions
      if (oldStructure != null) {
        oldStructure.clearMaster(this);
      }
      setStructure(null);
    }

    // update the error position, we do on both success and failure for the sake of expanding positions
    updateErrorPos();

    // clear expand counter either way
    expandCounter = 0;
  }

  /**
   * Called when the controller is broken to invalidate the master in all servants
   */
  public void invalidateStructure() {
    if (structure != null) {
      structure.clearMaster(this);
      structure = null;
      errorPos = null;
    }
    if (level != null && !level.isClientSide()) {
      BlockState state = getBlockState();
      if (state.hasProperty(ControllerBlock.IN_STRUCTURE) && state.getValue(ControllerBlock.IN_STRUCTURE)) {
        level.setBlockAndUpdate(worldPosition, state.setValue(ControllerBlock.IN_STRUCTURE, false).setValue(ControllerBlock.ACTIVE, false));
      }
    }
  }

  @Override
  public void notifyChange(BlockPos pos, BlockState state) {
    // structure invalid? can ignore this, will automatically check later
    if (structure == null || level == null || level.isClientSide()) {
      return;
    }

    if (multiblock.shouldUpdate(level, structure, pos, state)) {
      structureUpdateQueued = false;
      checkStructure();
    }
  }

  /** Gets the last result from this multiblock */
  public MultiblockResult getStructureResult() {
    return multiblock.getLastResult();
  }

  /* Tank */

  @Override
  public void updateFluidsFromPacket(List<FluidStack> fluids) {
    tank.setFluids(fluids);
  }

  private void syncTankToViewers() {
    if (level instanceof ServerLevel server) {
      ClientboundBlockEntityDataPacket packet = ClientboundBlockEntityDataPacket.create(this);
      for (ServerPlayer viewer : server.players()) {
        if (viewer.containerMenu instanceof HeatingStructureContainerMenu menu && menu.getTile() == this) {
          viewer.connection.send(packet);
        }
      }
    }
  }

  /** Updates all fluid display listeners */
  private void updateListeners(FluidStack fluid) {
    Iterator<WeakReference<IDisplayFluidListener>> iterator = fluidDisplayListeners.iterator();
    while (iterator.hasNext()) {
      IDisplayFluidListener listener = iterator.next().get();
      if (listener == null) {
        iterator.remove();
      } else {
        listener.notifyDisplayFluidUpdated(fluid);
      }
    }
  }

  @Nonnull
  @Override
  public ModelData getModelData() {
    return RetexturedHelper.getModelDataBuilder(getTexture()).with(ModelProperties.FLUID_STACK, displayFluid).build();
  }

  /**
   * Updates the fluid displayed in the block, only used client side
   * @param fluid  Fluid
   */
  private void updateDisplayFluid(FluidStack fluid) {
    if (level != null && level.isClientSide()) {
      // update ourself
      this.displayFluid = fluid.copy();
      this.requestModelDataUpdate();
      BlockState state = getBlockState();
      level.sendBlockUpdated(worldPosition, state, state, 48);
      updateListeners(displayFluid);
    }
  }

  @Override
  public void notifyFluidsChanged(FluidChange type, FluidStack fluid) {
    if (type == FluidChange.ORDER_CHANGED) {
      updateDisplayFluid(fluid);
    }
    // mark that fluids need an update on the client
    fluidUpdateQueued = true;
    this.setChangedFast();
  }

  public AABB getRenderBoundingBox() {
    if (structure != null) {
      return structure.getBounds();
    } else if (defaultBounds == null) {
      defaultBounds = new AABB(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), worldPosition.getX() + 1, worldPosition.getY() + 1, worldPosition.getZ() + 1);
    }
    return defaultBounds;
  }

  /* Heating helpers */

  /**
   * Checks if we can melt entities
   * @return  True if we can melt entities
   */
  private boolean canMeltEntities() {
    if (fuelModule.hasFuel()) {
      return true;
    }
    return fuelModule.findFuel(false) > 0;
  }

  /**
   * Inserts an item into the inventory
   * @param stack  Stack to insert
   */
  private ItemStack insertIntoInventory(ItemStack stack) {
    return ItemHandlerHelper.insertItem(meltingInventory, stack, false);
  }


  /* UI and sync */

  @Nullable
  @Override
  public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) {
    if (player instanceof ServerPlayer serverPlayer) {
      serverPlayer.connection.send(ClientboundBlockEntityDataPacket.create(this));
    }
    return new HeatingStructureContainerMenu(id, inv, this);
  }

  /**
   * Sets the structure info on the client side
   * @param minPos  Min structure position
   * @param maxPos  Max structure position
   */
  /** Writes formed structure data into the menu-open payload so the client creates the same slots as the server. */
  public void writeMenuSync(FriendlyByteBuf buffer) {
    StructureData structure = this.structure;
    buffer.writeBoolean(structure != null);
    if (structure != null) {
      buffer.writeBlockPos(structure.getMinPos());
      buffer.writeBlockPos(structure.getMaxPos());
      List<BlockPos> tanks = structure.getTanks();
      buffer.writeVarInt(tanks.size());
      for (BlockPos tank : tanks) {
        buffer.writeBlockPos(tank);
      }
    }
  }

  /** Reads structure data from the menu-open payload before menu slots are created. */
  public void readMenuSync(FriendlyByteBuf buffer) {
    if (buffer.readBoolean()) {
      BlockPos minPos = buffer.readBlockPos();
      BlockPos maxPos = buffer.readBlockPos();
      int count = buffer.readVarInt();
      List<BlockPos> tanks = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
        tanks.add(buffer.readBlockPos());
      }
      setStructureSize(minPos, maxPos, tanks);
    }
  }
  public void setStructureSize(BlockPos minPos, BlockPos maxPos, List<BlockPos> tanks) {
    setStructure(multiblock.createClient(minPos, maxPos, tanks));
    fuelModule.clearFluidListeners();
    // not really possible to have no structure here as we don't sync the lack of structure to the client, but better safe
    if (structure == null) {
      fluidDisplayListeners.clear();
    } else {
      updateFluidListeners(structure);
    }
  }

  /** Updates the error position from the server */
  public void setErrorPos(@Nullable BlockPos errorPos) {
    this.errorPos = errorPos;
    if (errorPos != null && this.level != null) {
      // 10 seconds after its set
      this.errorVisibleFor = 200;
    }
  }

  /** If true, the error position should be visible */
  public boolean isHighlightError() {
    return errorVisibleFor > 0;
  }

  /** If true, the given item triggers debug blocks */
  protected abstract boolean isDebugItem(ItemStack stack);

  /** If true, debug blocks should show in the TESR to the given player */
  public boolean showDebugBlockBorder(Player player) {
    return isDebugItem(player.getMainHandItem())
           || isDebugItem(player.getOffhandItem())
           || isDebugItem(player.getItemBySlot(EquipmentSlot.HEAD));
  }


  /* Retexturing */

  @Override
  public String getTextureName() {
    return RetexturedHelper.getTextureName(texture);
  }

  @Override
  public void updateTexture(String name) {
    Block oldTexture = texture;
    texture = RetexturedHelper.getBlock(name);
    if (oldTexture != texture) {
      setChangedFast();
      RetexturedHelper.onTextureUpdated(this);
    }
  }



  /* Tag */

  @Override
  protected boolean shouldSyncOnUpdate() {
    return true;
  }

  private void read(CompoundTag nbt) {
    if (nbt.contains(TAG_TANK)) {
      nbt.getCompound(TAG_TANK).ifPresent(tank::read);
      FluidStack first = tank.getFluidInTank(0);
      if (!first.isEmpty()) {
        updateDisplayFluid(first);
      }
    }
    if (nbt.contains(TAG_INVENTORY)) {
      nbt.getCompound(TAG_INVENTORY).ifPresent(meltingInventory::readFromTag);
    }
    if (nbt.contains(TAG_STRUCTURE)) {
      nbt.getCompound(TAG_STRUCTURE).ifPresent(tag -> setStructure(multiblock.readFromTag(tag, this.worldPosition)));
      if (structure != null) {
      }
    }
    // only exists to be sent server to client in update packets
    if (nbt.contains(TAG_ERROR_POS)) {
      nbt.getCompound(TAG_ERROR_POS).ifPresent(tag -> this.errorPos = BlockPosNbt.read(tag).offset(this.worldPosition));
    }
    fuelModule.readFromTag(nbt);
    if (nbt.contains(TAG_TEXTURE)) {
      texture = RetexturedHelper.getBlock(nbt.getString(TAG_TEXTURE).orElse(""));
      RetexturedHelper.onTextureUpdated(this);
    }
  }

  public void load(CompoundTag nbt) {
    read(nbt);
  }

  @Override
  protected void loadAdditional(ValueInput input) {
    super.loadAdditional(input);
    CompoundTag nbt = new CompoundTag();
    boolean[] readTank = {false};
    input.child(TAG_TANK).ifPresent(child -> {
      tank.read(child);
      readTank[0] = true;
    });
    if (!readTank[0]) {
      input.read(TAG_TANK, CompoundTag.CODEC).ifPresent(tank::read);
    }
    input.read(TAG_INVENTORY, CompoundTag.CODEC).ifPresent(tag -> nbt.put(TAG_INVENTORY, tag));
    input.read(TAG_STRUCTURE, CompoundTag.CODEC).ifPresent(tag -> nbt.put(TAG_STRUCTURE, tag));
    input.read(TAG_FUEL, CompoundTag.CODEC).ifPresent(fuelModule::readFromTag);
    read(nbt);
    FluidStack first = tank.getFluidInTank(0);
    if (!first.isEmpty()) {
      updateDisplayFluid(first);
    }
  }

  @Override
  public void saveAdditional(ValueOutput output) {
    super.saveAdditional(output);
    if (structure != null) {
      output.store(TAG_STRUCTURE, CompoundTag.CODEC, structure.writeToTag(this.worldPosition));
    }
    output.store(TAG_FUEL, CompoundTag.CODEC, fuelModule.writeToTag(new CompoundTag()));
    tank.write(output.child(TAG_TANK));
    output.store(TAG_INVENTORY, CompoundTag.CODEC, meltingInventory.writeToTag());
  }

  @Override
  public void saveSynced(CompoundTag compound) {
    // Tag that writes to disk and syncs to client
    super.saveSynced(compound);
    compound.put(TAG_TANK, tank.write(new CompoundTag()));
    compound.put(TAG_INVENTORY, meltingInventory.writeToTag());
    if (texture != Blocks.AIR) {
      compound.putString(TAG_TEXTURE, getTextureName());
    }
  }

  @Override
  public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
    // Tag that just syncs to client
    CompoundTag nbt = super.getUpdateTag(registries);
    if (structure != null) {
      nbt.put(TAG_STRUCTURE, structure.writeClientTag(this.worldPosition));
    }
    // sync error position, not actually saved in Tag
    if (errorPos != null) {
      nbt.put(TAG_ERROR_POS, BlockPosNbt.write(errorPos.subtract(this.worldPosition)));
    }
    return nbt;
  }


  /* Helpers */


  /** Handles the unchecked cast for a block entity ticker */
  @Nullable
  public static <HAVE extends HeatingStructureBlockEntity, RET extends BlockEntity> BlockEntityTicker<RET> getTicker(Level level, BlockEntityType<RET> expected, BlockEntityType<HAVE> have) {
    return BlockEntityHelper.castTicker(expected, have, level.isClientSide() ? CLIENT_TICKER : SERVER_TICKER);
  }

  /** Drops what the block holds. The game removes this block entity before the block's affectNeighborsAfterRemoval. */
  @Override
  public void preRemoveSideEffects(BlockPos pos, BlockState oldState) {
    super.preRemoveSideEffects(pos, oldState);
    if (level != null) {
      InventoryBlock.dropInventoryItems(level, pos, meltingInventory);
    }
    // the blocks of the structure forget this controller; invalidateStructure would put the controller back
    if (structure != null) {
      structure.clearMaster(this);
      structure = null;
    }
  }
}

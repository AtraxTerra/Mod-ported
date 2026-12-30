package com.zurrtum.create.content.equipment.toolbox;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.zurrtum.create.AllDataComponents;
import com.zurrtum.create.AllItems;
import com.zurrtum.create.catnip.codecs.stream.CatnipStreamCodecBuilders;
import com.zurrtum.create.foundation.codec.CreateCodecs;
import com.zurrtum.create.foundation.item.ItemSlots;
import com.zurrtum.create.infrastructure.items.ItemInventory;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

public class ToolboxInventory implements ItemInventory {
    public static final int STACKS_PER_COMPARTMENT = 4;
    public static final int SIZE = 8 * STACKS_PER_COMPARTMENT;
    public static final Codec<ToolboxInventory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        ItemSlots.maxSizeCodec(
            8 * STACKS_PER_COMPARTMENT).fieldOf("items").forGetter(ItemSlots::fromHandler),
        ItemStack.OPTIONAL_CODEC.listOf().fieldOf("filters").forGetter(toolbox -> toolbox.filters)
    ).apply(instance, ToolboxInventory::deserialize));

    public static final StreamCodec<RegistryFriendlyByteBuf, ToolboxInventory> STREAM_CODEC = StreamCodec.composite(
        ItemSlots.STREAM_CODEC,
        ItemSlots::fromHandler,
        CatnipStreamCodecBuilders.list(ItemStack.OPTIONAL_STREAM_CODEC),
        toolbox -> toolbox.filters,
        ToolboxInventory::deserialize
    );

    public NonNullList<ItemStack> filters;
    NonNullList<ItemStack> stacks;
    @Nullable
    private final ToolboxBlockEntity blockEntity;
    private boolean limitedMode;

    public ToolboxInventory(@Nullable ToolboxBlockEntity be) {
        filters = NonNullList.withSize(8, ItemStack.EMPTY);
        stacks = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        blockEntity = be;
        limitedMode = false;
    }

    public void inLimitedMode(Consumer<ToolboxInventory> action) {
        limitedMode = true;
        action.accept(this);
        limitedMode = false;
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (slot >= SIZE) {
            return ItemStack.EMPTY;
        }
        return stacks.get(slot);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (!stack.getItem().canFitInsideContainerItems()) {
            return false;
        }
        if (slot >= SIZE) {
            return false;
        }
        ItemStack filter = filters.get(slot / STACKS_PER_COMPARTMENT);
        boolean empty = filter.isEmpty();
        if (limitedMode && empty) {
            return false;
        }
        return empty || canItemsShareCompartment(filter, stack);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot >= SIZE) {
            return;
        }
        stacks.set(slot, stack);
        if (!stack.isEmpty()) {
            int compartment = slot / STACKS_PER_COMPARTMENT;
            if (filters.get(compartment).isEmpty()) {
                filters.set(compartment, stack.copyWithCount(1));
            }
        }
    }

    public int distributeToCompartment(ItemStack stack, int compartment, boolean simulate) {
        if (stack.isEmpty() || !stack.getItem().canFitInsideContainerItems()) {
            return 0;
        }
        ItemStack filter = filters.get(compartment);
        if (filter.isEmpty() || !canItemsShareCompartment(filter, stack)) {
            return 0;
        }
        int maxAmount = stack.getCount();
        int stackSize = stack.getMaxStackSize();
        if (simulate) {
            int count = 0;
            for (int i = compartment * STACKS_PER_COMPARTMENT, end = i + STACKS_PER_COMPARTMENT; i < end; i++) {
                ItemStack target = getItem(i);
                if (target.isEmpty()) {
                    return maxAmount;
                }
                count += stackSize - target.getCount();
                if (count >= maxAmount) {
                    return maxAmount;
                }
            }
            return count;
        }
        int remaining = maxAmount;
        for (int i = compartment * STACKS_PER_COMPARTMENT, end = i + STACKS_PER_COMPARTMENT; i < end; i++) {
            ItemStack target = getItem(i);
            if (target.isEmpty()) {
                setItem(i, directCopy(stack, remaining));
                setChanged();
                return maxAmount;
            }
            int count = target.getCount();
            if (count != stackSize) {
                int insert = Math.min(remaining, stackSize - count);
                target.setCount(count + insert);
                if (remaining == insert) {
                    setChanged();
                    return maxAmount;
                }
                remaining -= insert;
            }
        }
        if (remaining == maxAmount) {
            return 0;
        }
        setChanged();
        return maxAmount - remaining;
    }

    public ItemStack takeFromCompartment(int maxAmount, int compartment, boolean simulate) {
        if (maxAmount == 0) {
            return ItemStack.EMPTY;
        }
        int index = compartment * STACKS_PER_COMPARTMENT;
        if (simulate) {
            ItemStack found = ItemStack.EMPTY;
            int count = 0;
            for (int i = index + STACKS_PER_COMPARTMENT - 1; i >= index && count < maxAmount; i--) {
                ItemStack stack = stacks.get(i);
                if (stack.isEmpty()) {
                    continue;
                }
                if (found.isEmpty()) {
                    found = stack;
                }
                count += stack.getCount();
            }
            return found.isEmpty() ? ItemStack.EMPTY : directCopy(found, Math.min(count, maxAmount));
        }
        ItemStack stack = takeFromCompartment(maxAmount, index, index + STACKS_PER_COMPARTMENT - 1);
        if (stack == ItemStack.EMPTY) {
            return stack;
        }
        setChanged();
        return stack;
    }

    protected ItemStack takeFromCompartment(int maxAmount, int start, int end) {
        ItemStack taken = ItemStack.EMPTY;
        int remaining = maxAmount;
        for (int i = end; i >= start && remaining > 0; i--) {
            ItemStack stack = stacks.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            int count = Math.min(stack.getCount(), remaining);
            if (taken.isEmpty()) {
                taken = directCopy(stack, count);
            } else {
                taken.grow(count);
            }
            remaining -= count;
            if (count == stack.getCount()) {
                setItem(i, ItemStack.EMPTY);
            } else {
                stack.shrink(count);
            }
        }
        return taken;
    }

    @Override
    public void setChanged() {
        if (blockEntity != null) {
            blockEntity.notifyUpdate();
        }
    }

    public static ItemStack cleanItemNBT(ItemStack stack) {
        if (stack.is(AllItems.BELT_CONNECTOR)) {
            stack.remove(AllDataComponents.BELT_FIRST_SHAFT);
        }
        return stack;
    }

    public static boolean canItemsShareCompartment(ItemStack stack1, ItemStack stack2) {
        if (!stack1.isStackable() && !stack2.isStackable() && stack1.isDamageableItem() && stack2.isDamageableItem()) {
            return stack1.getItem() == stack2.getItem();
        }
        if (stack1.is(AllItems.BELT_CONNECTOR) && stack2.is(AllItems.BELT_CONNECTOR)) {
            return true;
        }
        return ItemStack.isSameItemSameComponents(stack1, stack2);
    }

    public void write(ValueOutput view) {
        view.store("Items", ItemSlots.CODEC, ItemSlots.fromHandler(this));
        view.store("Compartments", CreateCodecs.ITEM_LIST_CODEC, filters);
    }

    public void read(ValueInput view) {
        view.read("Items", ItemSlots.CODEC).ifPresentOrElse(
            slots -> {
                boolean[] fill = new boolean[SIZE];
                slots.forEach((slot, stack) -> {
                    stacks.set(slot, stack);
                    fill[slot] = true;
                });
                for (int i = 0; i < SIZE; i++) {
                    if (!fill[i]) {
                        stacks.set(i, ItemStack.EMPTY);
                    }
                }
            }, stacks::clear
        );
        view.read("Compartments", CreateCodecs.ITEM_LIST_CODEC).ifPresentOrElse(
            list -> {
                for (int i = 0, size = Math.min(list.size(), SIZE); i < size; i++) {
                    filters.set(i, list.get(i));
                }
            }, filters::clear
        );
    }

    private static ToolboxInventory deserialize(ItemSlots slots, List<ItemStack> filters) {
        ToolboxInventory inventory = new ToolboxInventory(null);
        slots.forEach(inventory.stacks::set);
        for (int i = 0, size = Math.min(filters.size(), SIZE); i < size; i++) {
            inventory.filters.set(i, filters.get(i));
        }
        return inventory;
    }

    @Override
    public final boolean equals(Object o) {
        if (!(o instanceof ToolboxInventory that)) {
            return false;
        }

        return limitedMode == that.limitedMode && ItemStack.listMatches(filters, that.filters) && Objects.equals(
            blockEntity,
            that.blockEntity
        );
    }

    @Override
    public int hashCode() {
        int result = ItemStack.hashStackList(filters);
        result = 31 * result + Objects.hashCode(blockEntity);
        result = 31 * result + Boolean.hashCode(limitedMode);
        return result;
    }
}

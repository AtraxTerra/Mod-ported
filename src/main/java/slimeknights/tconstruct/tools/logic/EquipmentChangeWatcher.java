package slimeknights.tconstruct.tools.logic;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.library.events.ToolEquipmentChangeEvent;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierHooks;
import slimeknights.tconstruct.library.tools.context.EquipmentChangeContext;
import slimeknights.tconstruct.library.tools.helper.ModifierUtil;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.entity.EntityTypes;

/**
 * Capability to make it easy for modifiers to store common data on the player, primarily used for armor
 */
public class EquipmentChangeWatcher {
  private EquipmentChangeWatcher() {}

  /** Capability ID */
  private static final Identifier ID = TConstruct.getResource("equipment_watcher");
  /** Capability type */
  public static final EntityCapability<PlayerLastEquipment, Void> CAPABILITY = EntityCapability.createVoid(ID, PlayerLastEquipment.class);

  /** Registers this capability */
  public static void register() {
    TConstruct.MOD_EVENT_BUS.addListener(EventPriority.NORMAL, false, RegisterCapabilitiesEvent.class, EquipmentChangeWatcher::registerCapabilities);

    // equipment change is used on both sides
    NeoForge.EVENT_BUS.addListener(EquipmentChangeWatcher::onEquipmentChange);
    NeoForge.EVENT_BUS.addListener(EquipmentChangeWatcher::onPlayerLoggedIn);

    // only need to use the cap and the player tick on the client
    NeoForge.EVENT_BUS.addListener(EquipmentChangeWatcher::onPlayerTick);
  }


  /* Events */

  /** Registers the capability */
  private static void registerCapabilities(RegisterCapabilitiesEvent event) {
    event.registerEntity(CAPABILITY, EntityTypes.PLAYER, (entity, ctx) -> new PlayerLastEquipment((Player) entity));
  }

  /** Serverside modifier hooks */
  private static void onEquipmentChange(LivingEquipmentChangeEvent event) {
    runModifierHooks((LivingEntity) event.getEntity(), event.getSlot(), event.getFrom(), event.getTo());
  }

  /** Login does not fire equipment-change events, so armor traits never get applied until a slot actually changes. */
  private static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
    Player player = event.getEntity();
    for (EquipmentSlot slot : EquipmentSlot.values()) {
      ItemStack stack = player.getItemBySlot(slot);
      if (!stack.isEmpty()) {
        runModifierHooks(player, slot, ItemStack.EMPTY, stack);
      }
    }
  }

  /** Client side modifier hooks */
  private static void onPlayerTick(PlayerTickEvent.Post event) {
    if (event.getEntity().level().isClientSide()) {
      PlayerLastEquipment data = event.getEntity().getCapability(CAPABILITY);
      if (data != null) {
        data.update();
      }
    }
  }


  /* Helpers */

  /** Shared modifier hook logic */
  private static void runModifierHooks(LivingEntity entity, EquipmentSlot changedSlot, ItemStack original, ItemStack replacement) {
    EquipmentChangeContext context = new EquipmentChangeContext(entity, changedSlot, original, replacement);

    // first, fire event to notify an item was removed
    IToolStackView tool = context.getOriginalTool();
    if (tool != null && ModifierUtil.validArmorSlot(tool, changedSlot)) {
      for (ModifierEntry entry : tool.getModifierList()) {
        entry.getHook(ModifierHooks.EQUIPMENT_CHANGE).onUnequip(tool, entry, context);
      }
    }

    // next, fire event to notify an item was added
    tool = context.getReplacementTool();
    if (tool != null && ModifierUtil.validArmorSlot(tool, changedSlot)) {
      for (ModifierEntry entry : tool.getModifierList()) {
        entry.getHook(ModifierHooks.EQUIPMENT_CHANGE).onEquip(tool, entry, context);
      }
    }

    // finally, fire events on all other slots to say something changed
    for (EquipmentSlot otherSlot : EquipmentSlot.values()) {
      if (otherSlot != changedSlot) {
        tool = context.getValidTool(otherSlot);
        if (tool != null) {
          for (ModifierEntry entry : tool.getModifierList()) {
            entry.getHook(ModifierHooks.EQUIPMENT_CHANGE).onEquipmentChange(tool, entry, context, otherSlot);
          }
        }
      }
    }
    // fire event for modifiers that want to watch equipment when not equipped
    NeoForge.EVENT_BUS.post(new ToolEquipmentChangeEvent(context));
  }

  /* Required methods */

  /** Data class that runs actual update logic */
  protected static class PlayerLastEquipment {
    private final Player player;
    private final Map<EquipmentSlot,ItemStack> lastItems = new EnumMap<>(EquipmentSlot.class);

    private PlayerLastEquipment(Player player) {
      this.player = player;
      for (EquipmentSlot slot : EquipmentSlot.values()) {
        lastItems.put(slot, ItemStack.EMPTY);
      }
    }

    /** Called on player tick to update the stacks and run the event */
    public void update() {
      // run twice a second, should be plenty fast enough
      for (EquipmentSlot slot : EquipmentSlot.values()) {
        ItemStack newStack = player.getItemBySlot(slot);
        ItemStack oldStack = lastItems.get(slot);
        if (!ItemStack.matches(oldStack, newStack)) {
          lastItems.put(slot, newStack.copy());
          runModifierHooks(player, slot, oldStack, newStack);
        }
      }
    }
  }
}
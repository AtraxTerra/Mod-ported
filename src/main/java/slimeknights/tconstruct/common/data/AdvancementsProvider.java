package slimeknights.tconstruct.common.data;

import static slimeknights.tconstruct.library.fluid.FluidActions.EXECUTE;

import com.google.common.collect.Sets;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.predicates.ContextAwarePredicate;
import net.minecraft.advancements.predicates.DataComponentMatchers;
import net.minecraft.advancements.predicates.entity.EntityPredicate;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.advancements.predicates.ItemPredicate;
import net.minecraft.advancements.predicates.NbtPredicate;
import net.minecraft.core.component.predicates.CustomDataPredicate;
import net.minecraft.core.component.predicates.DataComponentPredicates;
import net.minecraft.advancements.triggers.ItemUsedOnLocationTrigger;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.advancements.predicates.LocationPredicate;
import net.minecraft.advancements.triggers.PlayerInteractTrigger;
import net.minecraft.advancements.triggers.PlayerTrigger;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.PackOutput;
import net.minecraft.data.PackOutput.Target;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.fluids.FluidInstance;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import slimeknights.mantle.data.GenericDataProvider;
import slimeknights.mantle.registration.object.ItemObject;
import slimeknights.mantle.util.JsonHelper;
import slimeknights.tconstruct.TConstruct;
import slimeknights.tconstruct.common.TinkerTags;
import slimeknights.tconstruct.common.data.advancement.AdvancementIds;
import slimeknights.tconstruct.common.json.ConfigEnabledCondition;
import slimeknights.tconstruct.common.registration.CastItemObject;
import slimeknights.tconstruct.fluids.TinkerFluids;
import slimeknights.tconstruct.gadgets.TinkerGadgets;
import slimeknights.tconstruct.library.json.predicate.tool.HasMaterialPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.HasModifierPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.StatInRangePredicate;
import slimeknights.tconstruct.library.json.predicate.tool.StatInSetPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.ToolContextPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.ToolStackItemPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.ToolStackPredicate;
import slimeknights.tconstruct.library.json.predicate.tool.VolatileDataPredicate;
import slimeknights.tconstruct.library.materials.definition.MaterialId;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.util.LazyModifier;
import slimeknights.tconstruct.library.tools.item.armor.ModifiableArmorItem;
import slimeknights.tconstruct.library.tools.nbt.MaterialIdNBT;
import slimeknights.tconstruct.library.tools.stat.ToolStats;
import slimeknights.tconstruct.library.utils.NBTTags;
import slimeknights.tconstruct.shared.TinkerCommons;
import slimeknights.tconstruct.shared.TinkerMaterials;
import slimeknights.tconstruct.shared.block.SlimeType;
import slimeknights.tconstruct.shared.inventory.BlockContainerOpenedTrigger;
import slimeknights.tconstruct.shared.inventory.ToolInventoryChangeTrigger;
import slimeknights.tconstruct.smeltery.TinkerSmeltery;
import slimeknights.tconstruct.smeltery.block.SearedLanternBlock;
import slimeknights.tconstruct.smeltery.block.component.SearedTankBlock;
import slimeknights.tconstruct.smeltery.block.component.SearedTankBlock.TankType;
import slimeknights.tconstruct.smeltery.item.TankItem;
import slimeknights.tconstruct.tables.TinkerTables;
import slimeknights.tconstruct.tools.TinkerModifiers;
import slimeknights.tconstruct.tools.TinkerToolParts;
import slimeknights.tconstruct.tools.TinkerTools;
import slimeknights.tconstruct.tools.data.ModifierIds;
import slimeknights.tconstruct.tools.data.material.MaterialIds;
import slimeknights.tconstruct.world.TinkerStructures;
import slimeknights.tconstruct.world.TinkerWorld;
import slimeknights.tconstruct.world.block.FoliageType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Optional;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.world.entity.EntityTypes;

@SuppressWarnings("removal")
public class AdvancementsProvider extends GenericDataProvider {

  protected Consumer<AdvancementHolder> advancementConsumer;
  protected Consumer<ConditionalAdvancementHolder> conditionalAdvancementConsumer;

  private record ConditionalAdvancementHolder(AdvancementHolder holder, ICondition condition) {}

  public AdvancementsProvider(PackOutput output) {
    super(output, Target.DATA_PACK, "advancement");
  }

  @Override
  public String getName() {
    return "Continuum Construct Advancements";
  }

  @SuppressWarnings("deprecation")
  protected void generate() {
    // tinkering path
    AdvancementHolder materialsAndYou = builder(TinkerCommons.materialsAndYou, resource("tools/materials_and_you"), resource("gui/advancement_background"), AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.materialsAndYou)));
    AdvancementHolder partBuilder = builder(TinkerTables.partBuilder, resource("tools/part_builder"), materialsAndYou, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_block", hasItem(TinkerTables.partBuilder)));
    builder(TinkerToolParts.pickHead.get(), resource("tools/make_part"), partBuilder, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_part", hasTag(TinkerTags.Items.TOOL_PARTS)));
    AdvancementHolder tinkerStation = builder(TinkerTables.tinkerStation, resource("tools/tinker_station"), partBuilder, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_block", hasItem(TinkerTables.tinkerStation)));
    AdvancementHolder tinkerTool = builder(TinkerTools.pickaxe.get(), resource("tools/tinker_tool"), tinkerStation, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_tool", hasTag(TinkerTags.Items.MULTIPART_TOOL)));
    AdvancementHolder harvestLevel = builder(Items.NETHERITE_INGOT, resource("tools/netherite_tier"), tinkerTool, AdvancementType.GOAL, builder ->
      builder.addCriterion("harvest_level", hasTool(ToolStackItemPredicate.ofTool(new StatInSetPredicate<>(ToolStats.HARVEST_TIER, ToolMaterial.NETHERITE)))));
    builder(Items.TARGET, resource("tools/perfect_aim"), tinkerTool, AdvancementType.GOAL, builder ->
      builder.addCriterion("accuracy", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.BOWS),
        StatInRangePredicate.match(ToolStats.ACCURACY, 1)
      )))));
    // note that attack damage gets +1 from player attributes, so 20 is actually 21 damage with the tool
    builder(Items.ZOMBIE_HEAD, resource("tools/one_shot"), tinkerTool, AdvancementType.GOAL, builder ->
      builder.addCriterion("damage", hasTool(ToolStackItemPredicate.ofTool(StatInRangePredicate.min(ToolStats.ATTACK_DAMAGE, 20)))));
    builder(TinkerMaterials.manyullyn.getIngot(), resource("tools/material_master"), harvestLevel, AdvancementType.CHALLENGE, builder -> {
      Consumer<MaterialId> with = id -> builder.addCriterion(id.getPath(), hasTool(ToolStackItemPredicate.ofContext(new HasMaterialPredicate(id))));
      // tier 1
      with.accept(MaterialIds.wood);
      with.accept(MaterialIds.flint);
      with.accept(MaterialIds.rock);
      with.accept(MaterialIds.bone);
      with.accept(MaterialIds.necroticBone);
      with.accept(MaterialIds.leather);
      with.accept(MaterialIds.string);
      with.accept(MaterialIds.vine);
      with.accept(MaterialIds.bamboo);
      with.accept(MaterialIds.chorus);
      // tier 2
      with.accept(MaterialIds.iron);
      with.accept(MaterialIds.searedStone);
      with.accept(MaterialIds.scorchedStone);
      with.accept(MaterialIds.copper);
      with.accept(MaterialIds.slimewood);
      with.accept(MaterialIds.slimeskin);
      with.accept(MaterialIds.skyslimeVine);
      with.accept(MaterialIds.weepingVine);
      with.accept(MaterialIds.twistingVine);
      with.accept(MaterialIds.whitestone);
      // tier 3
      with.accept(MaterialIds.roseGold);
      with.accept(MaterialIds.slimesteel);
      with.accept(MaterialIds.nahuatl);
      with.accept(MaterialIds.amethystBronze);
      with.accept(MaterialIds.pigIron);
      with.accept(MaterialIds.cobalt);
      with.accept(MaterialIds.darkthread);
      with.accept(MaterialIds.ichorskin);
      // tier 4
      with.accept(MaterialIds.manyullyn);
      with.accept(MaterialIds.hepatizon);
      with.accept(MaterialIds.cinderslime);
      with.accept(MaterialIds.queensSlime);
      with.accept(MaterialIds.blazingBone);
      with.accept(MaterialIds.blazewood);
      with.accept(MaterialIds.jeweledHide);
      with.accept(MaterialIds.knightmetal);
      with.accept(MaterialIds.knightslime);
      with.accept(MaterialIds.enderslimeVine);
    });
    builder(TinkerTools.travelersGear.get(ArmorType.HELMET), resource("tools/travelers_gear"), tinkerStation, AdvancementType.TASK, builder ->
      TinkerTools.travelersGear.forEach((type, armor) -> builder.addCriterion("crafted_" + type.getName(), hasItem(armor))));
    builder(TinkerTools.pickaxe.get(), resource("tools/tool_smith"), tinkerTool, AdvancementType.CHALLENGE, builder -> {
      Consumer<Item> with = item -> builder.addCriterion(BuiltInRegistries.ITEM.getKey(item).getPath(), hasItem(item));
      with.accept(TinkerTools.pickaxe.get());
      with.accept(TinkerTools.mattock.get());
      with.accept(TinkerTools.pickadze.get());
      with.accept(TinkerTools.handAxe.get());
      with.accept(TinkerTools.kama.get());
      with.accept(TinkerTools.dagger.get());
      with.accept(TinkerTools.sword.get());
    });
    AdvancementHolder modified = builder(Items.REDSTONE, resource("tools/modified"), tinkerTool, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_tool", hasTool(ToolStackItemPredicate.ofContext(ToolContextPredicate.HAS_UPGRADES))));
    builder(Items.WRITABLE_BOOK, resource("tools/upgrade_slots"), modified, AdvancementType.CHALLENGE, builder ->
      builder.addCriterion("has_modified", hasTool(ToolStackItemPredicate.ofContext(ToolContextPredicate.and(
        HasModifierPredicate.hasUpgrade(ModifierIds.writable, 1),
        HasModifierPredicate.hasUpgrade(ModifierIds.recapitated, 1),
        HasModifierPredicate.hasUpgrade(ModifierIds.harmonious, 1),
        HasModifierPredicate.hasUpgrade(ModifierIds.forecast, 1),
        HasModifierPredicate.hasUpgrade(ModifierIds.gilded, 1)))))
    );

    // smeltery path
    AdvancementHolder punySmelting = builder(TinkerCommons.punySmelting, resource("smeltery/puny_smelting"), materialsAndYou, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.punySmelting)));
    AdvancementHolder melter = builder(TinkerSmeltery.searedMelter, resource("smeltery/melter"), punySmelting, AdvancementType.TASK, builder -> {
      Consumer<Block> with = block -> builder.addCriterion(BuiltInRegistries.BLOCK.getKey(block).getPath(), ItemUsedOnLocationTrigger.TriggerInstance.placedBlock(block));
      with.accept(TinkerSmeltery.searedMelter.get());
      with.accept(TinkerSmeltery.searedTable.get());
      with.accept(TinkerSmeltery.searedBasin.get());
      with.accept(TinkerSmeltery.searedFaucet.get());
      with.accept(TinkerSmeltery.searedHeater.get());
      TinkerSmeltery.searedTank.forEach(with);
      // first 4 are required, and then any of the last 5
      builder.requirements(new CountRequirementsStrategy(1, 1, 1, 1, 1 + TankType.values().length));
    });
    builder(TinkerSmeltery.toolHandleCast.getSand(), resource("smeltery/sand_casting"), melter, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_cast", hasTag(TinkerTags.Items.BLANK_SINGLE_USE_CASTS)));
    AdvancementHolder goldCasting = builder(TinkerSmeltery.pickHeadCast, resource("smeltery/gold_casting"), melter, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_cast", hasTag(TinkerTags.Items.GOLD_CASTS)));
    builder(TinkerSmeltery.hammerHeadCast, resource("smeltery/cast_collector"), goldCasting, AdvancementType.GOAL, builder -> {
      Consumer<CastItemObject> with = cast -> builder.addCriterion(cast.getName().getPath(), hasItem(cast.get()));
      with.accept(TinkerSmeltery.ingotCast);
      with.accept(TinkerSmeltery.nuggetCast);
      with.accept(TinkerSmeltery.gemCast);
      with.accept(TinkerSmeltery.rodCast);
      with.accept(TinkerSmeltery.repairKitCast);
      // parts
      with.accept(TinkerSmeltery.pickHeadCast);
      with.accept(TinkerSmeltery.smallAxeHeadCast);
      with.accept(TinkerSmeltery.smallBladeCast);
      with.accept(TinkerSmeltery.adzeHeadCast);
      with.accept(TinkerSmeltery.hammerHeadCast);
      with.accept(TinkerSmeltery.broadBladeCast);
      with.accept(TinkerSmeltery.broadAxeHeadCast);
      with.accept(TinkerSmeltery.largePlateCast);
      with.accept(TinkerSmeltery.toolBindingCast);
      with.accept(TinkerSmeltery.toughBindingCast);
      with.accept(TinkerSmeltery.toolHandleCast);
      with.accept(TinkerSmeltery.toughHandleCast);
      with.accept(TinkerSmeltery.bowLimbCast);
      with.accept(TinkerSmeltery.bowGripCast);
      with.accept(TinkerSmeltery.helmetPlatingCast);
      with.accept(TinkerSmeltery.chestplatePlatingCast);
      with.accept(TinkerSmeltery.leggingsPlatingCast);
      with.accept(TinkerSmeltery.bootsPlatingCast);
      with.accept(TinkerSmeltery.mailleCast);
    });
    AdvancementHolder mightySmelting = builder(TinkerCommons.mightySmelting, resource("smeltery/mighty_smelting"), melter, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.mightySmelting)));
    AdvancementHolder smeltery = builder(TinkerSmeltery.smelteryController, resource("smeltery/structure"), mightySmelting, AdvancementType.TASK, builder ->
      builder.addCriterion("open_smeltery", hasItem(TinkerSmeltery.smelteryController)));
    AdvancementHolder anvil = builder(TinkerTables.tinkersAnvil, resource("smeltery/tinkers_anvil"), smeltery, AdvancementType.GOAL, builder -> {
      builder.addCriterion("crafted_overworld", hasItem(TinkerTables.tinkersAnvil));
      builder.addCriterion("crafted_nether", hasItem(TinkerTables.scorchedAnvil));
      builder.requirements(AdvancementRequirements.Strategy.OR);
    });
    builder(TinkerTools.veinHammer.get(), resource("smeltery/tool_forge"), anvil, AdvancementType.CHALLENGE, builder -> {
      Consumer<ItemObject<?>> with = item -> builder.addCriterion(item.getId().getPath(), hasItem(item));
      with.accept(TinkerTools.sledgeHammer);
      with.accept(TinkerTools.veinHammer);
      with.accept(TinkerTools.excavator);
      with.accept(TinkerTools.broadAxe);
      with.accept(TinkerTools.scythe);
      with.accept(TinkerTools.cleaver);
      with.accept(TinkerTools.longbow);
      with.accept(TinkerTools.javelin);
    });
    builder(TinkerModifiers.silkyCloth, resource("smeltery/abilities"), anvil, AdvancementType.CHALLENGE, builder -> {
      Consumer<ModifierId> with = modifier -> builder.addCriterion(modifier.getPath(), hasTool(ToolStackItemPredicate.ofContext(HasModifierPredicate.hasUpgrade(modifier, 1))));
      Consumer<LazyModifier> withL = modifier -> with.accept(modifier.getId());

      // sorted like the modifier tag provider tags
      // general
      with.accept(ModifierIds.expanded);
      with.accept(ModifierIds.gilded);
      with.accept(ModifierIds.luck);
      with.accept(ModifierIds.unbreakable);
      withL.accept(TinkerModifiers.melting);

      // melee
      with.accept(ModifierIds.blocking);
      withL.accept(TinkerModifiers.parrying);
      withL.accept(TinkerModifiers.dualWielding);
      with.accept(ModifierIds.spilling);

      // harvest
      with.accept(ModifierIds.autosmelt);
      withL.accept(TinkerModifiers.exchanging);
      with.accept(ModifierIds.silky);

      // ranged
      with.accept(ModifierIds.bulkQuiver);
      with.accept(ModifierIds.trickQuiver);
      with.accept(ModifierIds.crystalshot);
      with.accept(ModifierIds.multishot);
      with.accept(ModifierIds.ballista);
      with.accept(ModifierIds.slimeball);
      with.accept(ModifierIds.sliver);
      // fishing
      with.accept(ModifierIds.grapple);
      // throwing
      with.accept(ModifierIds.throwing);
      with.accept(ModifierIds.returning);
      with.accept(ModifierIds.channeling);

      // interaction
      with.accept(ModifierIds.bucketing);
      with.accept(ModifierIds.firestarter);
      with.accept(ModifierIds.glowing);
      with.accept(ModifierIds.pathing);
      with.accept(ModifierIds.stripping);
      with.accept(ModifierIds.tilling);
      with.accept(ModifierIds.brushing);
      // fluid
      with.accept(ModifierIds.spitting);
      with.accept(ModifierIds.splashing);
      with.accept(ModifierIds.slurping);
      // staff
      with.accept(ModifierIds.bonking);
      with.accept(ModifierIds.flinging);
      with.accept(ModifierIds.springing);
      with.accept(ModifierIds.warping);
      with.accept(ModifierIds.drillAttack);

      // armor
      with.accept(ModifierIds.protection);
      withL.accept(TinkerModifiers.bursting);
      withL.accept(TinkerModifiers.wetting);
      // helmet
      with.accept(ModifierIds.aquaAffinity);
      // chestplate
      withL.accept(TinkerModifiers.ambidextrous);
      with.accept(ModifierIds.reach);
      with.accept(ModifierIds.strength);
      with.accept(ModifierIds.wings);
      // leggings
      with.accept(ModifierIds.pockets);
      with.accept(ModifierIds.toolBelt);
      with.accept(ModifierIds.soulBelt);
      with.accept(ModifierIds.craftingTable);
      // boots
      with.accept(ModifierIds.bouncy);
      with.accept(ModifierIds.doubleJump);
      with.accept(ModifierIds.flamewake);
      with.accept(ModifierIds.frostWalker);
      with.accept(ModifierIds.snowdrift);
      // shield
      with.accept(ModifierIds.boundless);
      with.accept(ModifierIds.reflecting);
    });

    // foundry path
    AdvancementHolder fantasticFoundry = builder(TinkerCommons.fantasticFoundry, resource("foundry/fantastic_foundry"), materialsAndYou, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.fantasticFoundry)));
    builder(TinkerCommons.encyclopedia, resource("foundry/encyclopedia"), fantasticFoundry, AdvancementType.GOAL, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.encyclopedia)));
    AdvancementHolder alloyer = builder(TinkerSmeltery.scorchedAlloyer, resource("foundry/alloyer"), fantasticFoundry, AdvancementType.TASK, builder -> {
      Consumer<Block> with = block -> builder.addCriterion(BuiltInRegistries.BLOCK.getKey(block).getPath(), ItemUsedOnLocationTrigger.TriggerInstance.placedBlock(block));
      with.accept(TinkerSmeltery.scorchedAlloyer.get());
      with.accept(TinkerSmeltery.scorchedFaucet.get());
      with.accept(TinkerSmeltery.scorchedTable.get());
      with.accept(TinkerSmeltery.scorchedBasin.get());
      for (TankType type : TankType.values()) {
        with.accept(TinkerSmeltery.scorchedTank.get(type));
      }
      builder.requirements(new CountRequirementsStrategy(1, 1, 1, 1, 2, 2));
    });
    AdvancementHolder foundry = builder(TinkerSmeltery.foundryController, resource("foundry/structure"), alloyer, AdvancementType.TASK, builder ->
      builder.addCriterion("open_foundry", hasItem(TinkerSmeltery.foundryController)));
    AdvancementHolder blazingBlood = builder(TinkerSmeltery.scorchedTank.get(TankType.FUEL_GAUGE),
            resource("foundry/blaze"), foundry, AdvancementType.GOAL, builder -> {
      Consumer<SearedTankBlock> with = block -> {
        builder.addCriterion(BuiltInRegistries.BLOCK.getKey(block).getPath(),
                              InventoryChangeTrigger.TriggerInstance.hasItems(
                                filledTankPredicate(block, TinkerFluids.blazingBlood.get(), block.getCapacity(), MinMaxBounds.Ints.ANY)));
        builder.requirements(AdvancementRequirements.Strategy.OR);
      };
      TinkerSmeltery.searedTank.forEach(with);
      TinkerSmeltery.scorchedTank.forEach(with);
    });
    builder(TinkerTools.plateArmor.get(ArmorType.CHESTPLATE), resource("foundry/plate_armor"), blazingBlood, AdvancementType.GOAL, builder ->
      TinkerTools.plateArmor.forEach((type, armor) -> builder.addCriterion("crafted_" + type.getName(), hasItem(armor))));
    builder(TinkerSmeltery.scorchedLantern,
            resource("foundry/manyullyn_lanterns"), foundry, AdvancementType.CHALLENGE, builder -> {
      Consumer<SearedLanternBlock> with = block -> {
        builder.addCriterion(BuiltInRegistries.BLOCK.getKey(block).getPath(),
                              InventoryChangeTrigger.TriggerInstance.hasItems(
                                filledTankPredicate(block, TinkerFluids.moltenManyullyn.get(), block.getCapacity(), MinMaxBounds.Ints.atLeast(64))));
        builder.requirements(AdvancementRequirements.Strategy.OR);
      };
      with.accept(TinkerSmeltery.searedLantern.get());
      with.accept(TinkerSmeltery.scorchedLantern.get());
    });

    // exploration path
    AdvancementHolder tinkersGadgetry = builder(TinkerCommons.tinkersGadgetry, resource("world/tinkers_gadgetry"), materialsAndYou, AdvancementType.TASK, builder ->
      builder.addCriterion("crafted_book", hasItem(TinkerCommons.tinkersGadgetry)));
    builder(TinkerWorld.slimeSapling.get(FoliageType.EARTH), resource("world/earth_island"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("found_island", hasItem(TinkerWorld.slimeSapling.get(FoliageType.EARTH))));
    AdvancementHolder skyslimeIsland = builder(TinkerWorld.slimeSapling.get(FoliageType.SKY), resource("world/sky_island"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("found_island", hasItem(TinkerWorld.slimeSapling.get(FoliageType.SKY))));
    builder(TinkerWorld.slimeSapling.get(FoliageType.BLOOD), resource("world/blood_island"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("found_island", hasItem(TinkerWorld.slimeSapling.get(FoliageType.BLOOD))));
    builder(TinkerWorld.slimeSapling.get(FoliageType.ENDER), resource("world/ender_island"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("found_island", hasItem(TinkerWorld.slimeSapling.get(FoliageType.ENDER))));
    builder(Items.CLAY_BALL, resource("world/clay_island"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("found_island", hasItem(Items.CLAY_BALL)));
    builder(TinkerCommons.slimeball.get(SlimeType.ICHOR), resource("world/slime_collector"), tinkersGadgetry, AdvancementType.TASK, builder -> {
      for (SlimeType type : SlimeType.values()) {
        builder.addCriterion(type.getSerializedName(), hasTag(type.getSlimeballTag()));
      }
      builder.addCriterion("magma_cream", hasItem(Items.MAGMA_CREAM));
    });
    builder(TinkerGadgets.piggyBackpack, resource("world/piggybackpack"), tinkersGadgetry, AdvancementType.GOAL, builder ->
      builder.addCriterion("used_pack", PlayerInteractTrigger.TriggerInstance.itemUsedOnEntity(
        ItemPredicate.Builder.item().of(BuiltInRegistries.ITEM, TinkerGadgets.piggyBackpack.asItem()),
        Optional.of(EntityPredicate.wrap(EntityPredicate.Builder.entity().of(BuiltInRegistries.ENTITY_TYPE, EntityTypes.PIG).build())))));
    AdvancementHolder slimesuit = builder(TinkerTools.slimesuit.get(ArmorType.CHESTPLATE), resource("world/slimesuit"), skyslimeIsland, AdvancementType.GOAL, builder ->
      TinkerTools.slimesuit.forEach((type, armor) -> builder.addCriterion("crafted_" + type.getName(), hasItem(armor))));
    builder(TinkerTools.slimesuit.get(ArmorType.HELMET),
            resource("world/slimeskull"), slimesuit, AdvancementType.CHALLENGE, builder -> {
      Item helmet = TinkerTools.slimesuit.get(ArmorType.HELMET);
      Consumer<MaterialId> with = mat -> builder.addCriterion(mat.getPath(), hasTool(ToolStackItemPredicate.ofContext(
        ToolContextPredicate.and(ToolContextPredicate.set(helmet), new HasMaterialPredicate(mat, 0)))));
      with.accept(MaterialIds.gunpowder);
      with.accept(MaterialIds.blaze);
      // zombie
      with.accept(MaterialIds.leather);
      with.accept(MaterialIds.iron);
      with.accept(MaterialIds.copper);
      // spider
      with.accept(MaterialIds.string);
      with.accept(MaterialIds.darkthread);
      // skeleton
      with.accept(MaterialIds.bone);
      with.accept(MaterialIds.ice);
      with.accept(MaterialIds.necroticBone);
      // piglin
      with.accept(MaterialIds.gold);
      with.accept(MaterialIds.roseGold);
      with.accept(MaterialIds.pigIron);
      // end
      with.accept(MaterialIds.enderPearl);
      with.accept(MaterialIds.dragonScale);
      // crafted
      with.accept(MaterialIds.venombone);
      with.accept(MaterialIds.blazingBone);
      with.accept(MaterialIds.knightmetal);
    });
    builder(TinkerTools.battlesign.get(), resource("world/ancient_tools"), tinkersGadgetry, AdvancementType.CHALLENGE, builder -> {
      Consumer<ItemObject<?>> with = item -> builder.addCriterion(item.getId().getPath(), hasItem(item));
      with.accept(TinkerTools.meltingPan);
      with.accept(TinkerTools.warPick);
      with.accept(TinkerTools.battlesign);
      with.accept(TinkerTools.swasher);
    });

    // internal advancements
    hiddenBuilder(resource("internal/starting_book"), ConfigEnabledCondition.SPAWN_WITH_BOOK, builder -> {
      builder.addCriterion("tick", PlayerTrigger.TriggerInstance.tick());
      builder.rewards(AdvancementRewards.Builder.loot(ResourceKey.create(Registries.LOOT_TABLE, TConstruct.getResource("gameplay/starting_book"))));
    });

    // grant vanilla advancements from tinkers tools
    grantAdvancement(resource("internal/crafting_station"), AdvancementIds.STORY_ROOT, builder ->
      builder.addCriterion("crafting_station", hasItem(TinkerTables.craftingStation)));
    grantAdvancement(resource("internal/stone_pickaxe"), AdvancementIds.STONE_PICK, builder ->
      builder.addCriterion("stone_pick", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.HARVEST),
        new StatInSetPredicate<>(ToolStats.HARVEST_TIER, ToolMaterial.STONE)
      )))));
    grantAdvancement(resource("internal/iron_pickaxe"), AdvancementIds.IRON_PICK, builder ->
      builder.addCriterion("iron_pick", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.HARVEST),
        new StatInSetPredicate<>(ToolStats.HARVEST_TIER, ToolMaterial.IRON)
      )))));
    grantAdvancement(resource("internal/netherite_hoe"), AdvancementIds.NETHERITE_HOE, builder ->
      builder.addCriterion("netherite_hoe", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.INTERACTABLE_RIGHT),
        new VolatileDataPredicate(AdvancementIds.NETHERITE)
      )))));
    grantAdvancement(resource("internal/walk_on_powder_snow"), AdvancementIds.WALK_ON_POWDER_SNOW, builder ->
      builder.addCriterion("has_boots", hasTool(ToolStackItemPredicate.ofTool(new VolatileDataPredicate(ModifiableArmorItem.SNOW_BOOTS)))));
    grantAdvancement(resource("internal/iron_armor"), AdvancementIds.OBTAIN_ARMOR, builder ->
      builder.addCriterion("has_armor", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.WORN_ARMOR),
        new VolatileDataPredicate(AdvancementIds.IRON_ARMOR)
      )))));
    grantAdvancement(resource("internal/diamond_armor"), AdvancementIds.SHINY_GEAR, builder ->
      builder.addCriterion("has_armor", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.WORN_ARMOR),
        new VolatileDataPredicate(AdvancementIds.DIAMOND_ARMOR)
      )))));
    grantAdvancement(resource("internal/netherite_armor"), AdvancementIds.NETHERITE_ARMOR, builder -> {
      builder.addCriterion("helmet", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.HELMETS),
        new VolatileDataPredicate(AdvancementIds.NETHERITE)))));
      builder.addCriterion("chestplate", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.CHESTPLATES),
        new VolatileDataPredicate(AdvancementIds.NETHERITE)))));
      builder.addCriterion("leggings", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.LEGGINGS),
        new VolatileDataPredicate(AdvancementIds.NETHERITE)))));
      builder.addCriterion("boots", hasTool(ToolStackItemPredicate.ofTool(ToolStackPredicate.and(
        ToolStackPredicate.tag(TinkerTags.Items.BOOTS),
        new VolatileDataPredicate(AdvancementIds.NETHERITE)))));
    });
  }

  private static FluidTank getTankWith(Fluid fluid, int capacity) {
    FluidTank tank = new FluidTank(capacity);
    tank.fill(new FluidStack(Holder.direct(fluid, DataComponentMap.EMPTY), capacity), EXECUTE);
    return tank;
  }

  private static ItemStackTemplate displayTemplate(ItemLike item) {
    return new ItemStackTemplate(item.asItem());
  }

  private static Criterion<InventoryChangeTrigger.TriggerInstance> hasTag(TagKey<Item> tag) {
    return InventoryChangeTrigger.TriggerInstance.hasItems(new ItemPredicate(Optional.of(HolderSet.emptyNamed(BuiltInRegistries.ITEM, tag)), MinMaxBounds.Ints.ANY, DataComponentMatchers.ANY));
  }

  private static Criterion<InventoryChangeTrigger.TriggerInstance> hasItem(ItemLike item) {
    return InventoryChangeTrigger.TriggerInstance.hasItems(ItemPredicate.Builder.item().of(BuiltInRegistries.ITEM, item).build());
  }

  /**
   * Matches a tank or lantern item that holds at least {@code amount} of {@code fluid}.
   * Uses a partial custom-data predicate, like 1.20 {@code hasNbt}, because an exact
   * {@link DataComponents#CUSTOM_DATA} match fails as soon as {@link FluidStack} writes extra keys.
   */
  private static ItemPredicate filledTankPredicate(ItemLike item, Fluid fluid, int amount, MinMaxBounds.Ints count) {
    return ItemPredicate.Builder.item()
      .of(BuiltInRegistries.ITEM, item)
      .withCount(count)
      .withComponents(DataComponentMatchers.Builder.components()
        .partial(DataComponentPredicates.CUSTOM_DATA, CustomDataPredicate.customData(new NbtPredicate(filledTankData(fluid, amount))))
        .build())
      .build();
  }

  /**
   * Builds the custom data a tank item holding the given fluid carries.
   * Written by hand rather than through {@link FluidStack}, whose constructors read components off the fluid holder
   * and those are not bound during datagen. The field names still come from the codec, as spelling them out is how
   * these criteria ended up written in the pre 1.21 fluid format and never fired.
   */
  private static CompoundTag filledTankData(Fluid fluid, int amount) {
    CompoundTag tankTag = new CompoundTag();
    tankTag.putString(FluidInstance.FIELD_ID, BuiltInRegistries.FLUID.getKey(fluid).toString());
    tankTag.putInt(FluidInstance.FIELD_AMOUNT, amount);
    CompoundTag nbt = new CompoundTag();
    nbt.put(NBTTags.TANK, tankTag);
    return nbt;
  }

  private static Criterion<ToolInventoryChangeTrigger.Instance> hasTool(ToolStackItemPredicate predicate) {
    return ToolInventoryChangeTrigger.Instance.hasTool(predicate);
  }

  @Override
  public CompletableFuture<?> run(CachedOutput cache) {
    Set<Identifier> set = Sets.newHashSet();
    List<AdvancementHolder> advancements = new ArrayList<>();
    List<ConditionalAdvancementHolder> conditionalAdvancements = new ArrayList<>();
    this.advancementConsumer = holder -> {
      if (!set.add(holder.id())) {
        throw new IllegalStateException("Duplicate advancement " + holder.id());
      } else {
        advancements.add(holder);
      }
    };
    this.conditionalAdvancementConsumer = holder -> {
      if (!set.add(holder.holder().id())) {
        throw new IllegalStateException("Duplicate advancement " + holder.holder().id());
      } else {
        conditionalAdvancements.add(holder);
      }
    };
    generate();
    List<CompletableFuture<?>> futures = new ArrayList<>();
    for (AdvancementHolder holder : advancements) {
      futures.add(saveJson(cache, holder.id(), serializeAdvancement(holder)));
    }
    for (ConditionalAdvancementHolder holder : conditionalAdvancements) {
      JsonObject json = serializeAdvancement(holder.holder()).getAsJsonObject();
      ICondition.writeConditions(JsonHelper.REGISTRY_OPS, json, List.of(holder.condition()));
      futures.add(saveJson(cache, holder.holder().id(), json));
    }
    return allOf(futures);
  }

  private static JsonElement serializeAdvancement(AdvancementHolder holder) {
    return Advancement.CODEC.encodeStart(JsonHelper.REGISTRY_OPS, holder.value()).getOrThrow(error -> new IllegalStateException("Failed to encode advancement " + holder.id() + ": " + error));
  }


  /* Helpers */

  protected Identifier resource(String name) {
    return TConstruct.getResource(name);
  }

  protected AdvancementHolder builder(ItemLike display, Identifier name, @Nullable AdvancementHolder parent, AdvancementType frame, Consumer<Advancement.Builder> consumer) {
    return builder(display, name, (Identifier)null, frame, builder -> {
      if (parent != null) {
        builder.parent(parent);
      }
      consumer.accept(builder);
    });
  }

  protected AdvancementHolder builder(ItemLike display, Identifier name, @Nullable Identifier background, AdvancementType frame, Consumer<Advancement.Builder> consumer) {
    Advancement.Builder builder = Advancement.Builder
      .advancement().display(display,
                             Component.translatable(makeTranslationKey(name) + ".title"),
                             Component.translatable(makeTranslationKey(name) + ".description"),
                             background, frame, true, frame != AdvancementType.TASK, false);
    consumer.accept(builder);
    return builder.save(advancementConsumer, name.toString());
  }

  private static String makeTranslationKey(Identifier advancement) {
    return "advancements." + advancement.getNamespace() + "." + advancement.getPath().replace('/', '.');
  }


  private AdvancementHolder builder(ItemStackTemplate display, Identifier name, @Nullable AdvancementHolder parent, AdvancementType frame, Consumer<Advancement.Builder> consumer) {
    return builder(display, name, (Identifier)null, frame, builder -> {
      if (parent != null) {
        builder.parent(parent);
      }
      consumer.accept(builder);
    });
  }
  private AdvancementHolder builder(ItemStack display, Identifier name, @Nullable AdvancementHolder parent, AdvancementType frame, Consumer<Advancement.Builder> consumer) {
    return builder(ItemStackTemplate.fromNonEmptyStack(display), name, (Identifier)null, frame, builder -> {
      if (parent != null) {
        builder.parent(parent);
      }
      consumer.accept(builder);
    });
  }

  private AdvancementHolder builder(ItemStackTemplate display, Identifier name, @Nullable Identifier background, AdvancementType frame, Consumer<Advancement.Builder> consumer) {
    Advancement.Builder builder = Advancement.Builder
      .advancement().display(display,
                             Component.translatable(makeTranslationKey(name) + ".title"),
                             Component.translatable(makeTranslationKey(name) + ".description"),
                             background, frame, true, frame != AdvancementType.TASK, false);
    consumer.accept(builder);
    return builder.save(advancementConsumer, name.toString());
  }

  @SuppressWarnings("SameParameterValue")
  protected void hiddenBuilder(Identifier name, ICondition condition, Consumer<Advancement.Builder> consumer) {
    Advancement.Builder builder = Advancement.Builder.advancement();
    consumer.accept(builder);
    conditionalAdvancementConsumer.accept(new ConditionalAdvancementHolder(builder.build(name), condition));
  }

  /** Internal advancement that runs a function when granted. */
  protected void runFunction(Identifier name, Identifier function, java.util.function.Consumer<Advancement.Builder> consumer) {
    Advancement.Builder builder = Advancement.Builder.advancement();
    builder.rewards(AdvancementRewards.Builder.function(function));
    consumer.accept(builder);
    builder.save(advancementConsumer, name.toString());
  }

  /** Internal advancement granting a vanilla advancement. */
  protected void grantAdvancement(Identifier name, Identifier advancement, java.util.function.Consumer<Advancement.Builder> consumer) {
    runFunction(name, AdvancementIds.function(advancement), consumer);
  }
}

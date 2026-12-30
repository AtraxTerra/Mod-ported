package com.zurrtum.create;

import com.zurrtum.create.content.fluids.FluidBottleItemHook;
import com.zurrtum.create.platform.LivingDropsHooks;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.zurrtum.create.api.registry.CreateRegistries;
import com.zurrtum.create.api.registry.CreateRegistryKeys;
import com.zurrtum.create.api.stress.BlockStressValues;
import com.zurrtum.create.compat.CompatMod;
import com.zurrtum.create.content.decoration.encasing.EncasingRegistry;
import com.zurrtum.create.content.equipment.armor.AllArmorMaterials;
import com.zurrtum.create.content.equipment.armor.AllEquipmentAssetKeys;
import com.zurrtum.create.content.equipment.potatoCannon.AllPotatoProjectileBlockHitActions;
import com.zurrtum.create.content.equipment.potatoCannon.AllPotatoProjectileEntityHitActions;
import com.zurrtum.create.content.equipment.potatoCannon.AllPotatoProjectileRenderModes;
import com.zurrtum.create.content.equipment.tool.AllToolMaterials;
import com.zurrtum.create.content.fluids.AllFlowCollision;
import com.zurrtum.create.content.fluids.tank.BoilerHeaters;
import com.zurrtum.create.content.kinetics.TorquePropagator;
import com.zurrtum.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.zurrtum.create.content.kinetics.mechanicalArm.AllArmInteractionPointTypes;
import com.zurrtum.create.content.logistics.packagePort.AllPackagePortTargetTypes;
import com.zurrtum.create.content.logistics.packagerLink.GlobalLogisticsManager;
import com.zurrtum.create.content.redstone.link.RedstoneLinkNetworkHandler;
import com.zurrtum.create.content.schematics.ServerSchematicLoader;
import com.zurrtum.create.content.trains.GlobalRailwayManager;
import com.zurrtum.create.content.trains.bogey.AllBogeySizes;
import com.zurrtum.create.content.trains.track.AllPortalTracks;
import com.zurrtum.create.foundation.CreateNBTProcessors;
import com.zurrtum.create.infrastructure.transfer.ProvidedCapabilities;
import com.zurrtum.create.content.logistics.itemHatch.ItemHatchHandler;
import com.zurrtum.create.content.processing.burner.BlazeBurnerHandler;
import com.zurrtum.create.infrastructure.config.AllConfigs;
import com.zurrtum.create.infrastructure.worldgen.AllConfiguredFeatures;
import com.zurrtum.create.infrastructure.worldgen.AllFeatures;
import com.zurrtum.create.infrastructure.worldgen.AllPlacedFeatures;
import com.zurrtum.create.infrastructure.worldgen.AllPlacementModifiers;
import com.zurrtum.create.platform.BreathingHooks;
import com.zurrtum.create.platform.RecipeSync;
import com.zurrtum.create.platform.Platform;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

@Mod(Create.MOD_ID)
public class Create {
    public static final String MOD_ID = "create";
    public static final String NAME = "Create";
    public static final Logger LOGGER = LogUtils.getLogger();
    /**
     * The mod's version, resolved on first use.
     *
     * <p>Upstream computes this in a static initialiser, which works on Fabric because
     * {@code FabricLoader.getInstance()} is available at class-load time. NeoForge's
     * {@code ModList} is not: it is still null while FML is creating this very class, so an eager
     * field here threw ExceptionInInitializerError and killed the server 40ms after the classloader
     * was built -- with no message, because the logger had not flushed yet.
     *
     * <p>Anything in this mod that asks the loader a question must therefore do it lazily. See
     * {@link com.zurrtum.create.platform.Platform}.
     */
    private static @Nullable String version;

    public static String getVersion() {
        if (version == null) {
            version = Platform.getModVersion(MOD_ID);
        }
        return version;
    }
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static boolean Lazy;

    public static @Nullable MinecraftServer SERVER;
    public static TorquePropagator TORQUE_PROPAGATOR;
    public static GlobalRailwayManager RAILWAYS;
    public static RedstoneLinkNetworkHandler REDSTONE_LINK_NETWORK_HANDLER;
    public static GlobalLogisticsManager LOGISTICS;
    public static ServerSchematicLoader SCHEMATIC_RECEIVER;

    /**
     * Mod entry point. Replaces the Fabric {@code ModInitializer} entrypoint declared in
     * {@code fabric.mod.json}; NeoForge instantiates this class itself and hands it the mod event bus.
     *
     * <p>{@code register()} is deliberately NOT called here. Create's content is registered from
     * {@code BuiltInRegistriesMixin} at {@code BuiltInRegistries.freeze()}, which is earlier than any
     * loader event and is what makes the registration loader-independent. Calling it here as well
     * would register everything twice.
     *
     * <p>{@code Lazy} stays {@code false} on NeoForge: upstream it means "Fabric API is present, so
     * defer registration", and there is no Fabric API here.
     */
    public Create(IEventBus modEventBus) {
        AllConfigs.register();
        modEventBus.addListener(AllTransfer::registerCapabilities);
        modEventBus.addListener(EventPriority.LOWEST, ProvidedCapabilities::register);
        // A NeoForge fluid type for each of Create's fluids and its addons' (see FlowableFluidTypes).
        modEventBus.addListener(com.zurrtum.create.platform.FlowableFluidTypes::register);
        // Diving helmet breathing; replaces two LivingEntity.baseTick wraps NeoForge patches away.
        NeoForge.EVENT_BUS.addListener(BreathingHooks::onLivingBreathe);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, LivingDropsHooks::onLivingDrops);
        // Create's recipe types to clients, for JEI; upstream does it through Fabric API.
        NeoForge.EVENT_BUS.addListener(RecipeSync::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(BlazeBurnerHandler::onThrowableImpact);
        NeoForge.EVENT_BUS.addListener(FluidBottleItemHook::preventWaterBottlesFromCreatesFluids);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ItemHatchHandler::useOnItemHatchIgnoresSneak);
    }

    public static void register() {
        TORQUE_PROPAGATOR = new TorquePropagator();
        RAILWAYS = new GlobalRailwayManager();
        REDSTONE_LINK_NETWORK_HANDLER = new RedstoneLinkNetworkHandler();
        LOGISTICS = new GlobalLogisticsManager();
        SCHEMATIC_RECEIVER = new ServerSchematicLoader();
        CreateRegistryKeys.register();
        CreateRegistries.register();
        AllPackageStyles.register();
        AllToolMaterials.register();
        AllArmorMaterials.register();
        EncasingRegistry.register();
        BlockStressValues.register();
        AllItemIds.register();
        AllItems.init();
        AllFlowCollision.register();
        AllFluidTags.register();
        AllBlockItemTags.register();
        AllBlockTags.register();
        AllItemTags.register();
        AllMountedItemStorageTypeTags.register();
        AllContraptionTypeTags.register();
        AllEntityTags.register();
        AllSoundEvents.register();
        AllParticleTypes.register();
        AllDataComponents.register();
        AllDamageTypes.register();
        AllPackets.register();
        AllCreativeModeTabs.register();
        AllContraptionTypes.register();
        AllEntityTypes.register();
        AllBlockEntityTypes.register();
        AllAdvancements.register();
        AllRecipeTypes.register();
        AllRecipeSerializers.register();
        AllRecipeSets.register();
        AllFluidItemInventory.register();
        AllTransfer.register();
        AllOpenPipeEffectHandlers.register();
        AllArmInteractionPointTypes.register();
        AllFanProcessingTypes.register();
        BoilerHeaters.register();
        AllSynchedDatas.register();
        AllMountedStorageTypes.register();
        AllMovementBehaviours.register();
        AllContraptionMovementSettings.register();
        AllInteractionBehaviours.register();
        AllEquipmentAssetKeys.register();
        AllTrackMaterials.register();
        AllDisplayTargets.register();
        AllDisplaySources.register();
        AllMapDecorationTypes.register();
        AllBogeySizes.register();
        AllBogeyStyles.register();
        AllPortalTracks.register();
        AllSchedules.register();
        AllMenuTypes.register();
        AllAssemblyRecipeNames.register();
        AllPotatoProjectileRenderModes.register();
        AllPotatoProjectileBlockHitActions.register();
        AllPotatoProjectileEntityHitActions.register();
        AllItemAttributeTypes.register();
        AllPackagePortTargetTypes.register();
        AllUnpackingHandlers.register();
        AllFuelTimes.register();
        AllStructureProcessorTypes.register();
        CreateNBTProcessors.register();
        AllFeatures.register();
        AllConfiguredFeatures.register();
        AllPlacedFeatures.register();
        AllPlacementModifiers.register();
        AllMountedDispenseItemBehaviors.register();
        AllBlockSpoutingBehaviours.register();
        AllDataComponentPredicates.register();
        CompatMod.register();
    }
}
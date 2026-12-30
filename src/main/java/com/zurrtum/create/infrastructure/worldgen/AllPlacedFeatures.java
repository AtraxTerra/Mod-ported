package com.zurrtum.create.infrastructure.worldgen;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;


import static com.zurrtum.create.Create.MOD_ID;

/**
 * Port note: the biomes get these from NeoForge's biome modifiers ({@code data/create/neoforge/biome_modifier}), as in Create
 * for NeoForge. Upstream adds them itself, only to the biomes the overworld and the nether knew of when the server was made:
 * those of Biomes O' Plenty and of other dimensions had no zinc.
 */
public class AllPlacedFeatures {
    public static final ResourceKey<PlacedFeature> ZINC_ORE = register("zinc_ore");
    public static final ResourceKey<PlacedFeature> STRIATED_ORES_OVERWORLD = register("striated_ores_overworld");
    public static final ResourceKey<PlacedFeature> STRIATED_ORES_NETHER = register("striated_ores_nether");

    public static ResourceKey<PlacedFeature> register(String id) {
        return ResourceKey.create(Registries.PLACED_FEATURE, Identifier.fromNamespaceAndPath(MOD_ID, id));
    }

    public static void register() {
    }
}

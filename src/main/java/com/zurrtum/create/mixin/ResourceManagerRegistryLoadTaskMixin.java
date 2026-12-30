package com.zurrtum.create.mixin;

import org.spongepowered.asm.mixin.Unique;
import net.minecraft.server.packs.repository.KnownPack;
import java.util.Optional;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.Lifecycle;
import com.zurrtum.create.Create;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.RegistryLoadTask;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceManagerRegistryLoadTask;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.HashMap;
import java.util.Map;

/**
 * NeoForge reads the elements of a mod's registry in {@code data/<pack>/<mod>/<registry>}, where the game itself, and so Fabric,
 * reads them in {@code data/<pack>/<registry>}. Addons made for Create Fly on Fabric have theirs there: both are read.
 */
@Mixin(ResourceManagerRegistryLoadTask.class)
public abstract class ResourceManagerRegistryLoadTaskMixin<T> extends RegistryLoadTask<T> {
    protected ResourceManagerRegistryLoadTaskMixin(
        RegistryDataLoader.RegistryData<T> data,
        Lifecycle lifecycle,
        Map<ResourceKey<?>, Exception> loadingErrors
    ) {
        super(data, lifecycle, loadingErrors);
    }

    @WrapOperation(method = "lambda$load$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/FileToIdConverter;listMatchingResources(Lnet/minecraft/server/packs/resources/ResourceManager;)Ljava/util/Map;"), require = 0)
    private Map<Identifier, Resource> create$readFabricFolder(
        FileToIdConverter lister,
        ResourceManager resourceManager,
        Operation<Map<Identifier, Resource>> original
    ) {
        Map<Identifier, Resource> resources = original.call(lister, resourceManager);
        Identifier registry = registryKey().identifier();
        if (!registry.getNamespace().equals(Create.MOD_ID)) {
            return resources;
        }
        FileToIdConverter fabricLister = FileToIdConverter.json(registry.getPath());
        Map<Identifier, Resource> all = new HashMap<>(resources);
        fabricLister.listMatchingResources(resourceManager).forEach((file, resource) -> all.putIfAbsent(
            lister.idToFile(fabricLister.fileToId(file)),
            create$sentToClients(resource)
        ));
        return all;
    }

    /**
     * A client which has the same mod is told to read the element from its own copy, where the game looks in the other folder: it
     * would not find it, and could not join. Of no known pack, the element is sent whole.
     */
    @Unique
    private static Resource create$sentToClients(Resource resource) {
        return new Resource(resource.source(), resource::open, resource::metadata) {
            @Override
            public Optional<KnownPack> knownPackInfo() {
                return Optional.empty();
            }
        };
    }
}

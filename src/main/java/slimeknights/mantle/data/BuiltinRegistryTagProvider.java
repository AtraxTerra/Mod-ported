package slimeknights.mantle.data;

import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.Registry;
import net.minecraft.data.PackOutput;
import net.minecraft.data.tags.TagAppender;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.concurrent.CompletableFuture;

/**
 * Tag provider for any registry from {@link net.minecraft.core.registries.BuiltInRegistries} that lacks a standard tag provider.
 * Minecraft 26.2 removed IntrinsicHolderTagsProvider: tag appenders only take keys now, so {@link #values(TagKey)} gives
 * back an appender that also takes the registry's objects themselves.
 */
public abstract class BuiltinRegistryTagProvider<T> extends TagsProvider<T> {
  private final Registry<T> registry;

  public BuiltinRegistryTagProvider(PackOutput packOutput, Registry<T> registry, CompletableFuture<Provider> lookupProvider, String modId) {
    super(packOutput, registry.key(), lookupProvider, modId);
    this.registry = registry;
  }

  /** Same as {@link #tag(TagKey)}, but adding the registry's objects rather than their keys */
  protected ValueAppender<T> values(TagKey<T> tag) {
    return new ValueAppender<>(tag(tag), registry);
  }

  /** Tag appender taking registry objects, turned into their keys */
  public static final class ValueAppender<T> {
    private final TagAppender<T> keys;
    private final Registry<T> registry;

    private ValueAppender(TagAppender<T> keys, Registry<T> registry) {
      this.keys = keys;
      this.registry = registry;
    }

    @SafeVarargs
    public final ValueAppender<T> add(T... values) {
      for (T value : values) {
        keys.add(registry.getResourceKey(value).orElseThrow());
      }
      return this;
    }

    public ValueAppender<T> addOptional(ResourceKey<T> key) {
      keys.addOptional(key);
      return this;
    }

    public ValueAppender<T> addTag(TagKey<T> tag) {
      keys.addTag(tag);
      return this;
    }

    public ValueAppender<T> addOptionalTag(TagKey<T> tag) {
      keys.addOptionalTag(tag);
      return this;
    }
  }
}

package slimeknights.mantle.recipe.condition;

import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ICondition.IContext;
import org.jetbrains.annotations.Nullable;
import slimeknights.mantle.Mantle;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Map;

/**
 * Tag contents for a load condition, as the data being loaded defines them.
 * <p>
 * NeoForge's condition context answers with the tag bound to the registry when there is one, and only falls back
 * to the tags of the reload in progress otherwise. A static registry binds every tag set that exists when it
 * freezes, empty: a tag that some mod looked up during mod loading is therefore bound and empty at the first data
 * load of a server, and every condition on it fails until a {@code /reload}. NTM NEXT looks up the common ingot tags
 * of its metals that way (titanium, desh, starmetal, combine steel, schrabidium...), so Tinkers' compat materials and
 * their recipes were missing on every server start. The tags of the reload in progress are what the condition is
 * about: they are read first.
 */
public final class ConditionTags {
  /** {@code ConditionContext.pendingContents}: the tags being loaded, by tag key */
  @Nullable
  private static final Field PENDING = findPending();

  private ConditionTags() {}

  @Nullable
  private static Field findPending() {
    try {
      Field field = Class.forName("net.neoforged.neoforge.common.conditions.ConditionContext").getDeclaredField("pendingContents");
      field.setAccessible(true);
      return field;
    } catch (ReflectiveOperationException | RuntimeException e) {
      Mantle.logger.warn("Tag conditions will use the registry tags only: {}", e.toString());
      return null;
    }
  }

  /** Gets the tag contents of the reload in progress if the context has them, else what the context answers */
  @SuppressWarnings("unchecked")
  public static <T> Collection<Holder<T>> get(IContext context, TagKey<T> tag) {
    if (PENDING != null && PENDING.getDeclaringClass().isInstance(context)) {
      try {
        Object pending = ((Map<?, ?>) PENDING.get(context)).get(tag);
        if (pending instanceof Collection<?> collection) {
          return (Collection<Holder<T>>) collection;
        }
      } catch (IllegalAccessException | RuntimeException e) {
        // fall back on the context
      }
    }
    return context.getTag(tag);
  }
}

package com.zurrtum.create.mixin;

import net.minecraft.world.item.CreativeModeTabs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Port-only: what is left of upstream's {@code CreativeModeTabsMixin} on NeoForge, which has pages of its own.
 *
 * <p>Create's tabs are registered from {@code BuiltInRegistriesMixin}, before Minecraft checks that no two
 * tabs have the same row and column. They have none, as {@code CreativeTabsScreenPage} places the tabs, and
 * the check would stop the game at startup.
 */
@Mixin(CreativeModeTabs.class)
public class CreativeModeTabsValidateMixin {
    @Inject(method = "validate", at = @At("HEAD"), cancellable = true)
    private static void skipPositionCheck(CallbackInfo ci) {
        ci.cancel();
    }
}

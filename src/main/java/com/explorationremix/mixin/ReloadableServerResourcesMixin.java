package com.explorationremix.mixin;

import com.explorationremix.world.surface.SubBiomeTags;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.ReloadableServerResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Holds the registries whose tags the server is binding, so that {@code MappedRegistryMixin} can join each sub-biome to
 * its parent's biome tags (biome overhaul, 0.39.8; {@link SubBiomeTags}).
 */
@Mixin(ReloadableServerResources.class)
public abstract class ReloadableServerResourcesMixin {
    @Inject(method = "updateRegistryTags(Lnet/minecraft/core/RegistryAccess;)V", at = @At("HEAD"))
    private void er$bindingTags(RegistryAccess access, CallbackInfo ci) {
        SubBiomeTags.beginBinding(access);
    }

    @Inject(method = "updateRegistryTags(Lnet/minecraft/core/RegistryAccess;)V", at = @At("RETURN"))
    private void er$tagsBound(RegistryAccess access, CallbackInfo ci) {
        SubBiomeTags.endBinding();
    }
}

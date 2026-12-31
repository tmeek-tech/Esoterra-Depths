package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.SlabScan;
import net.minecraftforge.fml.loading.LoadingModList;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Applies the mixins into other mods (explorationremix.compat.mixins.json) only when that mod is installed. */
public final class CompatMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".OculusBlockIdsMixin")) {
            return installed("oculus");
        }
        if (mixinClassName.contains(".Dh")) {
            if (!installed("distanthorizons")) return false;
            // the ground of its first rough far land is found by one class up to 3.4, and by another from 3.5 on, which also
            // has ways of its own to load a piece only once for many changes and to look again for what is missing
            boolean old = new DefaultArtifactVersion(version("distanthorizons")).compareTo(new DefaultArtifactVersion("3.5")) < 0;
            if (mixinClassName.endsWith(".DhRoughLandMixin") || mixinClassName.endsWith(".DhReloadsMixin") || mixinClassName.endsWith(".DhHolesMixin")) return old;
            return !mixinClassName.endsWith(".DhRoughHeightMixin") || !old;
        }
        if (mixinClassName.endsWith(".CitadelPartMixin")) {
            return installed("citadel");
        }
        if (mixinClassName.endsWith(".LithostitchedJigsawMixin")) {
            return installed("lithostitched");
        }
        if (mixinClassName.endsWith(".SlabScanMixin")) {
            return installed("terrain_slabs") && version("terrain_slabs").equals(SlabScan.VERSION);
        }
        return true;
    }

    private static boolean installed(String modId) {
        return LoadingModList.get() != null && LoadingModList.get().getModFileById(modId) != null;
    }

    private static String version(String modId) {
        return LoadingModList.get().getModFileById(modId).versionString();
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}

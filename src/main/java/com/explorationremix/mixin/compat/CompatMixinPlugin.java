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
    /** For Distant Horizons before 3.5 only. */
    private static final Set<String> OLD_DH = Set.of("DhRoughLandMixin", "DhReloadsMixin", "DhHolesMixin");
    /** All or none of these (world.compat.WideFirst), so only for 3.3, which they were tried on. */
    private static final Set<String> WIDE_FIRST = Set.of("DhFrameWaitMixin", "DhHandDownMixin", "DhKeepLandMixin", "DhLoadsMixin", "DhPauseMixin",
            "DhRoughForNowMixin", "DhShowsWiderMixin", "DhThreadsMixin", "DhWideFirstMixin", "DhWideQueueMixin");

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
            DefaultArtifactVersion dh = new DefaultArtifactVersion(version("distanthorizons"));
            boolean old = dh.compareTo(new DefaultArtifactVersion("3.5")) < 0;
            String name = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
            if (WIDE_FIRST.contains(name)) return dh.compareTo(new DefaultArtifactVersion("3.4")) < 0;
            return OLD_DH.contains(name) ? old : !name.equals("DhRoughHeightMixin") || !old;
        }
        if (mixinClassName.endsWith(".AlexsPondMixin")) {
            return installed("alexsmobs");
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

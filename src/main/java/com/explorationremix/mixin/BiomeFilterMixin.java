package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.gen.SurfaceOracle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.SnowAndFreezeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The Upper Caves' plant caves and entrances take the place of the surface biome carried underground, in their caves
 * and in the rock round them; the surface biome's own ores (a mountain's emeralds, the badlands' gold) still go into
 * that rock, as they would without them. Only ore features (WWOO's sand disks, snow and mycelium spreads share the
 * ore step) and only in the deepened overworld: the surface's plants and trees stay out of the caves.
 *
 * <p>Not the surface's blobs of plain rock and soil (granite, diorite, andesite, tuff, dirt, gravel) in or within a
 * blob's reach of the Ivory Root Caverns (0.33.6): their walls are layered limestone and calcite, and a blob of granite
 * cut across the layers as a red patch.
 *
 * <p>And vanilla's snow and ice pass (freeze_top_layer, 0.38.8): it has no height of its own, so the game places it
 * once a chunk at the chunk's foot and checks the biome there. Every vanilla overworld biome lists it, the caves'
 * too, so without the deep world it runs in every chunk; in the deepened overworld the foot is the deep floor, whose
 * biomes do not list it, and so the snowy biomes were made bare and their lakes, rivers and seas unfrozen (from the
 * first deep world to 0.38.7). It lays snow and ice only where the surface is cold, column by column, so it is
 * checked against the land's biome there instead.
 */
@Mixin(BiomeFilter.class)
public abstract class BiomeFilterMixin {
    @Inject(method = "shouldPlace", at = @At("RETURN"), cancellable = true)
    private void er$surfaceOres(PlacementContext ctx, RandomSource random, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!DeepWorld.installed() || ctx.getMinGenY() != DeepWorld.floorY()) return;
        if (pos.getY() < DeepWorld.packFloor()) {
            if (!cir.getReturnValueZ() && er$landFreezes(ctx, pos)) cir.setReturnValue(true);
            return;
        }
        if (cir.getReturnValueZ()) {
            // a blob of rock from the rock round an Ivory Root Cavern would reach into its walls
            PlacedFeature g = ctx.topFeature().orElse(null);
            if (g != null && g.feature().value().config() instanceof OreConfiguration oc && er$rockBlob(oc) && er$nearIvory(ctx, pos))
                cir.setReturnValue(false);
            return;
        }
        SurfaceOracle oracle = DeepWorld.oracle();
        PlacedFeature f = ctx.topFeature().orElse(null);
        if (oracle == null || f == null || !(f.feature().value().config() instanceof OreConfiguration)) return;
        Holder<Biome> here = ctx.getLevel().getBiome(pos);
        if (!DeepBiomes.upperCave(here)) return;
        if (er$ivory(here) && er$rockBlob((OreConfiguration) f.feature().value().config())) return;
        List<HolderSet<PlacedFeature>> steps = ctx.generator().getBiomeGenerationSettings(oracle.biome(pos.getX(), pos.getZ())).features();
        int ores = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
        if (steps.size() <= ores) return;
        for (Holder<PlacedFeature> h : steps.get(ores)) {
            if (h.value() == f) {
                DeepBiomes.SURFACE_ORES.incrementAndGet();
                cir.setReturnValue(true);
                return;
            }
        }
    }

    /**
     * True for vanilla's snow and ice pass (or any placed through its feature) at a chunk's foot on the deep floor,
     * when the land's biome over that column lists it: the oracle's surface biome, or without one the biome at the top
     * of the world, high over every cave.
     */
    private static boolean er$landFreezes(PlacementContext ctx, BlockPos pos) {
        PlacedFeature f = ctx.topFeature().orElse(null);
        if (f == null || !(f.feature().value().feature() instanceof SnowAndFreezeFeature)) return false;
        SurfaceOracle oracle = DeepWorld.oracle();
        Holder<Biome> land = oracle != null ? oracle.biome(pos.getX(), pos.getZ())
                : ctx.getLevel().getBiome(pos.atY(ctx.getLevel().getMaxBuildHeight() - 1));
        return ctx.generator().getBiomeGenerationSettings(land).hasFeature(f);
    }

    /** How far from an ore's start its blob may reach (vanilla's blobs of 64 blocks reach about this far). */
    private static final int ER$BLOB_REACH = 7;
    private static final net.minecraft.resources.ResourceKey<Biome> ER$IVORY = er$key("ivory_root_cavern"), ER$LUSH_IVORY = er$key("lush_root_cavern");

    private static net.minecraft.resources.ResourceKey<Biome> er$key(String id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                new net.minecraft.resources.ResourceLocation("esoterra_depths", id));
    }

    /** True for the Ivory Root Cavern, the lush one under a jungle too (0.44.2). */
    private static boolean er$ivory(Holder<Biome> b) { return b.is(ER$IVORY) || b.is(ER$LUSH_IVORY); }

    /** True where an Ivory Root Cavern's cells lie within a blob's reach of a block (the block and six round it). */
    private static boolean er$nearIvory(PlacementContext ctx, BlockPos pos) {
        int r = ER$BLOB_REACH;
        return er$ivory(ctx.getLevel().getBiome(pos)) || er$ivory(ctx.getLevel().getBiome(pos.offset(r, 0, 0)))
                || er$ivory(ctx.getLevel().getBiome(pos.offset(-r, 0, 0))) || er$ivory(ctx.getLevel().getBiome(pos.offset(0, 0, r)))
                || er$ivory(ctx.getLevel().getBiome(pos.offset(0, 0, -r))) || er$ivory(ctx.getLevel().getBiome(pos.offset(0, r, 0)))
                || er$ivory(ctx.getLevel().getBiome(pos.offset(0, -r, 0)));
    }

    /** True for an ore feature that places only plain rock or soil (every target a base stone, dirt or gravel). */
    private static boolean er$rockBlob(OreConfiguration c) {
        if (c.targetStates.isEmpty()) return false;
        for (OreConfiguration.TargetBlockState t : c.targetStates) {
            BlockState s = t.state;
            if (!s.is(BlockTags.BASE_STONE_OVERWORLD) && !s.is(Blocks.DIRT) && !s.is(Blocks.GRAVEL)) return false;
        }
        return true;
    }
}

package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.common.Tags;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * No gold in the lower Basalt Galleries (0.25.9; Taran, 2026-11-30: "Can you get rid of gold / gold quartz generating in
 * the lower Basalt Galleries?"). The palette lays none there since 0.25.9 (no gold quartz in the halls' walls, and the
 * Wasteland's look in the join's rows comes without its gold), but Esoterra: Core's own ore bodies draw by height alone:
 * its {@code esoterra_core:ore_bodies} goes into every overworld biome at underground_ores with no biome filter, so it runs in
 * every chunk, and its deep gold quartz veins, centred as low as y -635 and up to 28 rows tall, reach past the Wasteland's
 * floor into the Galleries' top (the rig, seed 8675309, a 256 x 256 box: 0.25.7 held 3,055 gold ores down the whole layer;
 * the palette's change alone left 719, all of them one vein's foot in the top 11 rows, y -651 to -641; with this pass none,
 * and the Wasteland's rows over them kept all their gold).
 *
 * <p>Once per chunk, last of all, every gold ore ({@code #forge:ores/gold}: Esoterra: Core's gold quartz in each of its
 * rocks, vanilla's gold ores) and every gilded blackstone in the Galleries' rows of the chunk goes back to the rock it was
 * drawn in, read from its id ({@link Hosts#rock}: basalt_gold_quartz_ore was drawn in basalt), or basalt when the id names
 * no block. That mod sets each chunk's share of a body from that chunk's own pass (it clips a body to the chunk's columns),
 * so this pass, at top_layer_modification in the same chunk, comes after all of it. Sections with no gold in their
 * palette are passed over, so the pass costs next to nothing. The Wasteland's rows keep their gold.
 */
public final class GalleriesNoGoldFeature extends Feature<NoneFeatureConfiguration> {
    private static final Map<Block, BlockState> ROCK = new ConcurrentHashMap<>();

    public GalleriesNoGoldFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos own = FluidFallFeature.decorating(level, ctx.origin());
        ChunkAccess ch = level.getChunk(own.x, own.z);
        int lo = Math.max(level.getMinBuildHeight(), t.shape.bottom(Terrain.GALLERIES)), hi = t.shape.top(Terrain.GALLERIES);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int sy = lo >> 4; sy <= hi >> 4; sy++) {
            int si = ch.getSectionIndexFromSectionY(sy);
            if (si < 0 || si >= ch.getSectionsCount()) continue;
            LevelChunkSection sec = ch.getSection(si);
            if (sec.hasOnlyAir() || !sec.maybeHas(GalleriesNoGoldFeature::gold)) continue;
            for (int y = Math.max(lo, sy << 4); y <= Math.min(hi, (sy << 4) + 15); y++)
                for (int dx = 0; dx < 16; dx++)
                    for (int dz = 0; dz < 16; dz++) {
                        BlockState s = sec.getBlockState(dx, y & 15, dz);
                        if (!gold(s)) continue;
                        level.setBlock(pos.set(own.getMinBlockX() + dx, y, own.getMinBlockZ() + dz), rock(s.getBlock(), Blocks.BASALT), 2);
                        any = true;
                    }
        }
        return any;
    }

    /** A gold ore of any mod (by the forge tag) or gilded blackstone. */
    static boolean gold(BlockState s) {
        return s.is(Tags.Blocks.ORES_GOLD) || s.is(Blocks.GILDED_BLACKSTONE);
    }

    /**
     * The rock a gold ore was drawn in: the block its id names ({@link Hosts#rock}), looked up once per ore, or
     * {@code fallback} when the id names no block. Shared with the Upper Caves' pass ({@link UpperNoGoldQuartzFeature}).
     */
    static BlockState rock(Block ore, Block fallback) {
        BlockState named = ROCK.computeIfAbsent(ore, o -> {
            if (o == Blocks.GILDED_BLACKSTONE) return Blocks.BLACKSTONE.defaultBlockState();
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(o);
            if (id != null) {
                String rock = Hosts.rock(id.getPath());
                // vanilla's rocks, then Create's (limestone, scoria, scorchia), then the ore's own mod's
                for (String ns : new String[]{"minecraft", "create", id.getNamespace()}) {
                    Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(ns, rock));
                    if (b != null && b != Blocks.AIR) return b.defaultBlockState();
                }
            }
            return Blocks.AIR.defaultBlockState();   // no rock by that name: the caller's fallback
        });
        return named.isAir() ? fallback.defaultBlockState() : named;
    }

    /** The rock names in ore ids, kept apart from the feature so a test can read them without the game. */
    static final class Hosts {
        private Hosts() {}

        /**
         * The rock an ore's id names: {@code basalt_gold_quartz_ore} basalt, {@code light_gray_terracotta_gold_quartz_ore}
         * light_gray_terracotta, {@code deepslate_gold_ore} deepslate, {@code gold_ore} and {@code gold_quartz_ore}
         * stone, {@code nether_gold_ore} netherrack.
         */
        static String rock(String orePath) {
            String rock = orePath.replaceFirst("_?gold(_quartz)?_ore$", "");
            if (rock.isEmpty()) return "stone";
            return rock.equals("nether") ? "netherrack" : rock;
        }
    }
}

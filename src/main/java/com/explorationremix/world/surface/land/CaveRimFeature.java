package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:cave_rims} (0.45.8, Taran: "tune cave entrances to each biome so that caves fit naturally into the
 * landscape"): the ground round the ways into the caves, as each land would have it. One run a chunk, right after the
 * land's own ground and before anything grows on it, over the chunk's columns within {@link #REACH} blocks of an opening's
 * edge ({@link UpperShapes#rimOut}):
 * <ul>
 *     <li><b>Outcrops</b>: the rock under the soil breaks through in stretches of the rim, standing highest at the edge and
 *     sloping back under the turf, as the broken end of a bed of rock does. It is the column's own rock, whatever the land
 *     lies on, unless the land names one; moss, snow or the like lies on some of it ({@code cap}).</li>
 *     <li><b>Bare soil</b> in ragged patches along the edge and down the slumped slopes, where feet and rain wear the turf
 *     away ({@code thick} blocks deep: snow lies deep, so no earth shows in the faces of its steps).</li>
 *     <li>A wall of <b>bared earth</b> shows what lies in it: the turf's roots, coarser earth in patches, and the rock
 *     standing up into it in tongues, over a share of the wall right up to the turf ({@code faces}, 0.48.1).</li>
 *     <li>What the rain washes down an open way has left a <b>bed</b> of gravel along its middle, which leads the eye in
 *     under the roof (0.48.1).</li>
 *     <li>The floor of an open way turns <b>damp</b> toward its roof ({@link UpperShapes#wayShade}), so the land's grass
 *     runs out into the caves' moss.</li>
 *     <li>A few <b>fallen rocks</b> on the slopes and the ways' floors.</li>
 * </ul>
 * First of all it takes away what ground the openings left hanging in the air ({@link LooseGround}), whatever the land.
 * How much of each is the land's {@link Style}; the first whose biomes hold the column counts, and a land in none is left as
 * it is. All of it reads the shapes and seeded noise, so a rim is the same whichever of its chunks is made first.
 */
public final class CaveRimFeature extends Feature<CaveRimFeature.Config> {
    /** How far out from an opening's edge its rim is dressed. */
    static final int REACH = 7;
    /** No rim lies this far under the land: that is the cave's floor, not the land's. */
    private static final int DEEPEST = 10;
    /** Fallen rocks: at most one in each cell this wide. */
    private static final int CELL = 6;

    /** The ground round the openings in some lands. */
    public record Style(HolderSet<Biome> biomes, float outcrops, float rise, Optional<BlockStateProvider> rock, Optional<BlockStateProvider> cap,
                        float capped, Optional<BlockStateProvider> soil, float bare, int thick, Optional<BlockStateProvider> damp,
                        Optional<BoulderFeature.Config> boulder, float boulders, float faces, Optional<BlockStateProvider> bed) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                Codec.floatRange(0, 1).fieldOf("outcrops").forGetter(Style::outcrops),
                Codec.floatRange(0, 2).optionalFieldOf("rise", 1F).forGetter(Style::rise),
                BlockStateProvider.CODEC.optionalFieldOf("rock").forGetter(Style::rock),
                BlockStateProvider.CODEC.optionalFieldOf("cap").forGetter(Style::cap),
                Codec.floatRange(0, 1).optionalFieldOf("capped", 0F).forGetter(Style::capped),
                BlockStateProvider.CODEC.optionalFieldOf("soil").forGetter(Style::soil),
                Codec.floatRange(0, 1).optionalFieldOf("bare", 0F).forGetter(Style::bare),
                Codec.intRange(1, 6).optionalFieldOf("thick", 1).forGetter(Style::thick),
                BlockStateProvider.CODEC.optionalFieldOf("damp").forGetter(Style::damp),
                BoulderFeature.Config.CODEC.optionalFieldOf("boulder").forGetter(Style::boulder),
                Codec.floatRange(0, 1).optionalFieldOf("boulders", 0F).forGetter(Style::boulders),
                Codec.floatRange(0, 1).optionalFieldOf("faces", 0F).forGetter(Style::faces),
                BlockStateProvider.CODEC.optionalFieldOf("bed").forGetter(Style::bed)
        ).apply(i, Style::new));
    }

    public record Config(List<Style> lands) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands)
        ).apply(i, Config::new));

        /** The style of a biome's rims, or null where they are left alone. */
        Style of(Holder<Biome> b) {
            for (Style s : lands) if (s.biomes().contains(b)) return s;
            return null;
        }
    }

    public CaveRimFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        UpperShapes sh = CaveMouths.shapes(level);
        if (sh == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        double[] outs = new double[256];
        boolean near = false;
        for (int i = 0; i < 256; i++) near |= (outs[i] = sh.rimOut(x0 + (i >> 4), z0 + (i & 15))) <= REACH;
        if (!near) return false;
        RandomSource r = ctx.random();
        Perlin beds = LandBlocks.noise(level.getSeed(), 68), wear = LandBlocks.noise(level.getSeed(), 69);
        boolean any = loosened(level, outs, x0, z0);
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                double out = outs[dx * 16 + dz];
                if (out > REACH) continue;
                BlockPos top = LandBlocks.ground(level, x, z);
                double drop = sh.landLevel(x, z) - top.getY();
                if (drop > DEEPEST || drop < -4) continue;
                BlockState s = level.getBlockState(top);
                if (!wears(s)) continue;
                Style style = ctx.config().of(level.getBiome(top.above()));
                if (style == null) continue;
                double brow = sh.browNear(x, z);
                any |= washed(level, r, style, wear, sh, top, s) || outcrop(level, r, style, beds, sh, top, out, drop, brow)
                        || worn(level, r, style, wear, top, s, out, drop) || damp(level, r, style, wear, sh, top, s);
                any |= bared(level, style, beds, wear, top, brow);
                if (brow > 0) any |= vaulted(level, style, beds, top, brow);
            }
        }
        any |= fallen(ctx, sh, x0, z0);
        return any;
    }

    /** Takes away the pieces of ground the openings left hanging in the air ({@link LooseGround}). */
    private static boolean loosened(WorldGenLevel level, double[] outs, int x0, int z0) {
        LooseGround ground = new LooseGround(p -> {
            BlockState s = level.getBlockState(p);
            return !LandBlocks.open(s) && s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES);
        }, x0 - 16, z0 - 16, x0 + 31, z0 + 31);
        boolean any = false;
        for (int i = 0; i < 256; i++) {
            if (outs[i] > REACH) continue;
            BlockPos top = LandBlocks.ground(level, x0 + (i >> 4), z0 + (i & 15));
            if (!wears(level.getBlockState(top))) continue;
            LongList piece = ground.at(top);
            for (int k = 0; k < piece.size(); k++) level.setBlock(BlockPos.of(piece.getLong(k)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int k = 0; k < piece.size(); k++) LandBlocks.checkPlants(level, BlockPos.of(piece.getLong(k)));
            any |= !piece.isEmpty();
        }
        return any;
    }

    /** Ground a rim may change: soil, sand, gravel and the rock itself, never water, wood or what someone built. */
    private static boolean wears(BlockState s) { return LandBlocks.earth(s) || loose(s) || rock(s); }

    /** What lies over a land's rock: soil, sand and gravel, snow, mud and clay. */
    static boolean loose(BlockState s) {
        return s.is(BlockTags.DIRT) || s.getBlock() instanceof FallingBlock || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.PACKED_MUD);
    }

    /** A land's own rock, as an outcrop may show it: no ores, and nothing that is only a cave's dressing. */
    static boolean rock(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF) || s.is(LAND_ROCK);
    }

    /** More rock a land may lie on (Create's stones). */
    static final TagKey<Block> LAND_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "land_rock"));

    /**
     * Rock breaking through at the rim: the soil of the column turns to the rock under it, and the bed stands up to three
     * blocks over the turf (one beside a lane), highest at the edge. The beds are some eight blocks across, their edges ragged.
     * Round the brow a way goes in under ({@code brow}, 1 right at it) nearly all of the rim is rock, so the way ends in a cave
     * and not in a hole in a bank.
     */
    private static boolean outcrop(WorldGenLevel level, RandomSource r, Style style, Perlin beds, UpperShapes sh, BlockPos top, double out, double drop, double brow) {
        if (style.outcrops() <= 0) return false;
        int x = top.getX(), z = top.getZ();
        // nothing much on an open way's floor, less and less out into the land, sooner beside a lane's low banks
        boolean lane = sh.laned(x, z);
        double bed = UpperShapes.K2 * beds.noise2(x / 8.5, z / 8.5) - (0.62 - 0.95 * style.outcrops())
                - (out > 1 ? (lane ? 0.14 : 0.085) * (out - 1) : 0) - (out < -0.5 ? 0.2 * (-0.5 - out) : 0);
        double ragged = UpperShapes.K2 * beds.noise2(x / 3.1 + 40, z / 3.1 - 40), frame = out > -0.5 && drop < 2 ? brow : 0;
        if (bed + 0.8 * frame + 0.35 * ragged <= 0) return false;
        BlockState own = null;
        int soil = 0;
        BlockPos.MutableBlockPos p = top.mutable();
        for (; soil <= 10; soil++, p.move(0, -1, 0)) {
            BlockState b = level.getBlockState(p);
            if (loose(b)) continue;
            if (rock(b)) own = b;
            break;
        }
        boolean lip = own == null && soil > 0 && soil <= 10 && open(level, top.below(soil - 1));
        if (lip) own = beside(level, top.below(soil));
        if (own == null && style.rock().isEmpty()) return false;
        // no rock where nothing but a roof of soil lies over a hollow
        if (soil > 10) return false;
        for (int k = 0; k < soil; k++) {
            BlockPos q = top.below(k);
            level.setBlock(q, style.rock().isPresent() ? style.rock().get().getState(r, q) : own, Block.UPDATE_CLIENTS);
        }
        // the bed's top lies in broad steps, only its edge is ragged; and a slope's rocks stand a block proud at most, so they
        // never dam the way down. Beside a lane they lie as low: its banks are too narrow for more, a rock there would stand like a post
        int rise = Math.min(lip ? 0 : drop > 2 || lane ? 1 : 3, (int) Math.floor((bed + 0.25 * frame + 0.08 * ragged) * 5.5 * style.rise() + 0.25 * r.nextFloat()));
        if (rise > 1 && spur(sh, x, z)) rise = 1;
        BlockPos up = top;
        for (int k = 0; k < rise && LandBlocks.open(level.getBlockState(up.above())); k++) {
            up = up.above();
            level.setBlock(up, style.rock().isPresent() ? style.rock().get().getState(r, up) : own, Block.UPDATE_CLIENTS);
        }
        if (style.cap().isPresent() && beds.noise2(x / 4.3 - 70, z / 4.3 + 70) * UpperShapes.K2 * 0.5 + 0.5 < style.capped())
            level.setBlock(up, style.cap().get().getState(r, up), Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, up);
        return true;
    }

    /** Whether a column stands on a spur, the opening on most sides of it: rock piled up there would stand like a lone post. */
    private static boolean spur(UpperShapes sh, int x, int z) {
        int open = 0;
        for (int dx = -2; dx <= 2; dx += 2)
            for (int dz = -2; dz <= 2; dz += 2)
                if ((dx != 0 || dz != 0) && sh.wayIn(x + dx, z + dz) != UpperShapes.NO_WAY_IN) open++;
        return open > 4;
    }

    /** The bed the rain has washed along the middle of an open way: two or three blocks wide, wandering, broken here and there. */
    private static boolean washed(WorldGenLevel level, RandomSource r, Style style, Perlin wear, UpperShapes sh, BlockPos top, BlockState s) {
        if (style.bed().isEmpty() || !loose(s)) return false;
        int x = top.getX(), z = top.getZ();
        double across = sh.wayAcross(x, z);
        if (across != across) return false;
        double ragged = UpperShapes.K2 * wear.noise2(x / 2.6 - 40, z / 2.6 + 40), wide = 0.3 + 0.2 * UpperShapes.K2 * wear.noise2(x / 9.0 + 80, z / 9.0 - 80);
        if (across > wide + 0.1 * ragged) return false;
        BlockState to = style.bed().get().getState(r, top);
        if (to.getBlock() instanceof FallingBlock && level.getBlockState(top.below()).isAir()) return false;
        level.setBlock(top, to, Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** Bare soil in ragged patches, most of all on the slopes and at the very edge. */
    private static boolean worn(WorldGenLevel level, RandomSource r, Style style, Perlin wear, BlockPos top, BlockState s, double out, double drop) {
        if (style.soil().isEmpty() || style.bare() <= 0 || !loose(s)) return false;
        double v = 0.5 + 0.5 * UpperShapes.K2 * (wear.noise2(top.getX() / 5.5, top.getZ() / 5.5) + 0.2 * wear.noise2(top.getX() / 2.3 + 9, top.getZ() / 2.3));
        double share = style.bare() * (drop > 0.5 ? 1.25 : 1) * Math.max(0, 1 - Math.max(0, out - (drop > 0.5 ? 4 : 0)) / 4.5);
        if (v >= share) return false;
        for (int k = 0; k < style.thick(); k++) {
            BlockPos q = top.below(k);
            if (k > 0 && !loose(level.getBlockState(q))) break;
            level.setBlock(q, style.soil().get().getState(r, q), Block.UPDATE_CLIENTS);
        }
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /**
     * The earth under a column's top where a wall of it lies bare: roots hang down from the turf in tongues up to three
     * blocks deep, the rock stands up into it as far, and coarser earth lies between in patches, so no wall is one brown
     * sheet with a straight line of rock under it. In stretches some ten blocks long, over a share {@code faces} of the
     * walls and most of those round a way's brow, the soil has come down altogether and the rock shows up to the turf (0.48.1).
     */
    private static boolean bared(WorldGenLevel level, Style style, Perlin beds, Perlin wear, BlockPos top, double brow) {
        if (!open(level, top.below())) return false;
        int soil = 1;
        BlockState own = null;
        BlockPos.MutableBlockPos p = top.mutable();
        for (; soil <= 12; soil++) {
            BlockState b = level.getBlockState(p.move(0, -1, 0));
            if (loose(b)) continue;
            own = rock(b) ? b : beside(level, p);
            break;
        }
        int x = top.getX(), z = top.getZ();
        double roots = 0.9 + 3 * UpperShapes.K2 * wear.noise2(x / 2.7 + 30, z / 2.7 - 30);
        double tongue = own == null ? 0 : 1 + 3 * UpperShapes.K2 * beds.noise2(x / 2.9 - 15, z / 2.9 + 15), most = 3;
        // (as many of the walls lie under each value of it, 0 to 1)
        double face = 1 / (1 + Math.exp(-5.3 * UpperShapes.K2 * beds.noise2(x / 10.0 + 25, z / 10.0 - 25))) - 0.6 * brow;
        if (own != null && face < style.faces()) {
            // its upper edge falls away toward the end of the stretch
            tongue = (soil - 1.2 + 0.6 * tongue) * Math.min(1, (style.faces() - face) / 0.15 + 0.35);
            most = soil;
        }
        boolean any = false;
        for (int k = 1; k < soil; k++) {
            BlockPos q = top.below(k);
            BlockState here = level.getBlockState(q);
            if (!here.is(Blocks.DIRT) && !here.is(Blocks.ROOTED_DIRT) && !here.is(Blocks.COARSE_DIRT) || !open(level, q)) continue;
            BlockState shown = soil - k <= Math.min(most, tongue) ? own : !here.is(Blocks.DIRT) ? null : k <= Math.min(3, roots) ? Blocks.ROOTED_DIRT.defaultBlockState()
                    : UpperShapes.K3 * wear.noise3(x / 3.4, q.getY() / 2.3, z / 3.4) > 0.3 ? Blocks.COARSE_DIRT.defaultBlockState() : null;
            if (shown == null) continue;
            level.setBlock(q, shown, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /**
     * The roof just inside a lane's brow: where only soil lies over the way, its underside turns to the rock beside it, all of it at
     * the brow and less and less farther in, so the way goes in under stone and not under a bank of earth.
     */
    private static boolean vaulted(WorldGenLevel level, Style style, Perlin beds, BlockPos top, double brow) {
        if (style.outcrops() <= 0) return false;
        BlockPos.MutableBlockPos p = top.mutable();
        int soil = 1;
        while (soil <= DEEPEST && loose(level.getBlockState(p.move(0, -1, 0)))) soil++;
        if (soil < 2 || soil > DEEPEST || !LandBlocks.open(level.getBlockState(p))) return false;
        BlockState own = beside(level, p);
        if (own == null) return false;
        double thick = 3.2 * brow + 3 * UpperShapes.K2 * beds.noise2(p.getX() / 4.7 + 55, p.getZ() / 4.7 + 55);
        boolean any = false;
        // (never the turf itself)
        for (int k = 0; k < Math.min(3, soil - 1) && k + 0.5 < thick; k++) {
            level.setBlock(p.move(0, 1, 0), own, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /** The rock nearest beside a spot under a lip of soil, which hangs out over a hollow and has none under it; or null. */
    private static BlockState beside(WorldGenLevel level, BlockPos q) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int r = 1; r <= 4; r++)
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = 0; dy >= -2; dy--) {
                    BlockState s = level.getBlockState(p.set(q.getX() + r * d.getStepX(), q.getY() + dy, q.getZ() + r * d.getStepZ()));
                    if (rock(s)) return s;
                }
        return null;
    }

    /** Whether one side of a block lies open to the air. */
    private static boolean open(WorldGenLevel level, BlockPos q) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(q.relative(d)).isAir()) return true;
        return false;
    }

    /** An open way's floor, the damper the nearer its roof. */
    private static boolean damp(WorldGenLevel level, RandomSource r, Style style, Perlin wear, UpperShapes sh, BlockPos top, BlockState s) {
        if (style.damp().isEmpty() || !loose(s)) return false;
        double shade = sh.wayShade(top.getX(), top.getZ());
        if (shade <= 0) return false;
        double v = 0.5 + 0.5 * UpperShapes.K2 * (wear.noise2(top.getX() / 4.5 + 60, top.getZ() / 4.5) + 0.2 * wear.noise2(top.getX() / 1.9, top.getZ() / 1.9 + 60));
        if (v >= 0.15 + 0.85 * shade) return false;
        level.setBlock(top, style.damp().get().getState(r, top), Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** The rocks that have come down off the rims: one at most in each cell, on the slopes, the ways' floors and close by the edge. */
    private static boolean fallen(FeaturePlaceContext<Config> ctx, UpperShapes sh, int x0, int z0) {
        WorldGenLevel level = ctx.level();
        boolean any = false;
        for (int cx = Math.floorDiv(x0, CELL); cx * CELL < x0 + 16; cx++) {
            for (int cz = Math.floorDiv(z0, CELL); cz * CELL < z0 + 16; cz++) {
                long k = Hashing.mix(level.getSeed(), 0xCA7E, cx, cz);
                int x = cx * CELL + (int) (CELL * Hashing.unit(k)), z = cz * CELL + (int) (CELL * Hashing.unit(Hashing.mix(k, 1, 0, 0)));
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                double out = sh.rimOut(x, z);
                if (out > 4) continue;
                BlockPos top = LandBlocks.ground(level, x, z);
                double drop = sh.landLevel(x, z) - top.getY();
                if (drop > DEEPEST || drop < -4) continue;
                Style style = ctx.config().of(level.getBiome(top.above()));
                if (style == null || style.boulder().isEmpty() || Hashing.unit(Hashing.mix(k, 2, 0, 0)) >= style.boulders() || !seated(level, top)) continue;
                any |= BoulderFeature.lay(level, RandomSource.create(k), style.boulder().get(), top.above());
            }
        }
        return any;
    }

    /** Whether a rock would lie there with the ground under all of it, not half out over a shaft. */
    private static boolean seated(WorldGenLevel level, BlockPos top) {
        for (int dx = -2; dx <= 2; dx += 2)
            for (int dz = -2; dz <= 2; dz += 2)
                if (LandBlocks.ground(level, top.getX() + dx, top.getZ() + dz).getY() < top.getY() - 3) return false;
        return true;
    }
}

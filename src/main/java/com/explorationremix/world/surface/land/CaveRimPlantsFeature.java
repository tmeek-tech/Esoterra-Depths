package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.CliffCaves;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:cave_rim_plants} (0.45.8, Taran: "tune cave entrances to each biome so that caves fit naturally into
 * the landscape"; until then {@code sinkhole_rim}, 0.18.6, which hung grass, roots and ivy in the plains' sinkholes only):
 * what grows round the ways into the caves, by land. The ground round an opening lies in the surface's biome, out of
 * reach of the caves' own plants, so this runs there, once a chunk over the chunk's own columns, after the land's plants:
 * <ul>
 *     <li>what <b>hangs</b> from the lips of soil and rock (grass, roots, moss, vines, icicles), in clumps along the edge;</li>
 *     <li>what <b>clings</b> to the walls under them (ivy, moss, vines, hoarfrost), in sheets ({@link #patch}), thinning out downward;</li>
 *     <li>what <b>stands</b> on the floor of an open way (ferns, moss, petals), thicker toward its roof, so the land's own
 *     plants run out into the caves'.</li>
 * </ul>
 * A sinkhole still has its own say on how thickly it is hung ({@link UpperShapes#TRAIT_RIM}) and whether ivy spills over
 * its walls at all ({@link UpperShapes#TRAIT_IVY}). The caves in the mountains' cliffs (0.45.9) are dressed the same way from
 * their brow in, as far as the light reaches: grass and moss where it is warm, icicles in clumps under the ice where it is
 * cold ({@link #cliff}).
 */
public final class CaveRimPlantsFeature extends Feature<CaveRimPlantsFeature.Config> {
    /** How far under the ground the rim's plants reach. */
    static final int DEPTH = 10;
    /** How far in under the brow of a cave in a cliff they reach. */
    private static final double LIGHT = 12;
    /** Where icicles do not melt by day. */
    private static final TagKey<Biome> ICY = TagKey.create(Registries.BIOME, new ResourceLocation("immersive_weathering", "icy"));

    /** One kind that hangs from a lip: its tip, what it is made of over the tip, how long it grows, and whether it needs soil. */
    public record Hang(BlockState tip, Optional<BlockState> body, IntProvider length, int weight, boolean soil) {
        public static final Codec<Hang> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockState.CODEC.fieldOf("tip").forGetter(Hang::tip),
                BlockState.CODEC.optionalFieldOf("body").forGetter(Hang::body),
                IntProvider.codec(1, 12).fieldOf("length").forGetter(Hang::length),
                Codec.intRange(1, 100).optionalFieldOf("weight", 1).forGetter(Hang::weight),
                Codec.BOOL.optionalFieldOf("soil", false).forGetter(Hang::soil)
        ).apply(i, Hang::new));
    }

    /** What grows round the openings in some lands. */
    public record Style(HolderSet<Biome> biomes, List<Hang> hangs, float hang, Optional<BlockState> cling, float clings,
                        Optional<BlockStateProvider> floor, float planted) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                Hang.CODEC.listOf().optionalFieldOf("hangs", List.of()).forGetter(Style::hangs),
                Codec.floatRange(0, 1).optionalFieldOf("hang", 0F).forGetter(Style::hang),
                BlockState.CODEC.optionalFieldOf("cling").forGetter(Style::cling),
                Codec.floatRange(0, 1).optionalFieldOf("clings", 0F).forGetter(Style::clings),
                BlockStateProvider.CODEC.optionalFieldOf("floor").forGetter(Style::floor),
                Codec.floatRange(0, 1).optionalFieldOf("planted", 0F).forGetter(Style::planted)
        ).apply(i, Style::new));

        /** One of the kinds that hang there, by weight; only those that hang from rock too unless {@code soil}. */
        Hang pick(RandomSource r, boolean soil) {
            int all = 0;
            for (Hang h : hangs) if (soil || !h.soil()) all += h.weight();
            if (all == 0) return null;
            int k = r.nextInt(all);
            for (Hang h : hangs) if ((soil || !h.soil()) && (k -= h.weight()) < 0) return h;
            return null;
        }
    }

    public record Config(List<Style> lands) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands)
        ).apply(i, Config::new));

        Style of(Holder<Biome> b) {
            for (Style s : lands) if (s.biomes().contains(b)) return s;
            return null;
        }
    }

    public CaveRimPlantsFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        UpperShapes sh = CaveMouths.shapes(level);
        if (sh == null) return false;
        RandomSource r = ctx.random();
        Perlin clumps = LandBlocks.noise(level.getSeed(), 70);
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), side = new BlockPos.MutableBlockPos();
        boolean any = false, cliffs = sh.cliffsIn(x0, z0);
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz;
                CliffCaves.At at = cliffs ? sh.cliffAt(x, z) : null;
                double rimmed = sh.rimOut(x, z);
                if (hollowed(at) || rimmed < 1) any |= pockets(level, x, z, pos, side);
                for (; at != null; at = at.next()) any |= cliff(level, r, ctx.config(), sh, at, clumps, pos.set(x, 0, z), side);
                // the opening, the slope down to it, and just under the brow of a way that goes in under its roof
                if (rimmed > 3) continue;
                int land = (int) Math.floor(sh.landLevel(x, z)) + 1;
                Style style = ctx.config().of(level.getBiome(pos.set(x, land, z)));
                if (style == null) continue;
                double rim = sh.pitTrait(x, z, UpperShapes.TRAIT_RIM), ivy = sh.pitTrait(x, z, UpperShapes.TRAIT_IVY);
                double thick = 0.5 + 0.5 * UpperShapes.K2 * clumps.noise2(x / 7.0, z / 7.0);
                double hang = style.hang() * (rim >= 0 ? 0.5 + rim : 1) * Math.min(1.6, Math.max(0, 2.6 * thick - 0.3));
                double cling = rim >= 0 && ivy >= 0.5 ? 0 : 0.85 * style.clings();
                boolean open = false;
                for (int y = land + 1; y >= land - DEPTH; y--) {
                    pos.set(x, y, z);
                    BlockState here = level.getBlockState(pos);
                    if (!here.isAir()) {
                        // the floor of the way: the first ground under open air
                        if (open && rim < 0 && y < land) any |= stand(level, r, style, pos.immutable(), here, thick, 0.45 + 0.55 * sh.wayShade(x, z));
                        open = false;
                        continue;
                    }
                    open = true;
                    if (!inside(sh, x, y, z, land)) continue;
                    double fade = 1 - (land - y) / (double) (DEPTH + 4);
                    BlockState over = level.getBlockState(side.setWithOffset(pos, Direction.UP));
                    if (natural(over) && over.isFaceSturdy(level, side, Direction.DOWN) && r.nextDouble() < hang * fade) {
                        any |= hangFrom(level, r, style, pos, over, DEPTH);
                        continue;
                    }
                    if (style.cling().isPresent() && patch(r, clumps, x, y, z) < cling * fade) any |= cling(level, r, style.cling().get(), pos, side);
                }
            }
        }
        return any;
    }

    private static boolean hollowed(CliffCaves.At at) {
        for (; at != null; at = at.next()) if (at.hollowed()) return true;
        return false;
    }

    /**
     * Pockets of earth and gravel that lie open in the rock of an opening's side: rock takes their place (0.48.9). The game lays them
     * among its ores, after the land's ground is dressed, and one alone in a bare wall looks like a block somebody put there.
     */
    private static boolean pockets(WorldGenLevel level, int x, int z, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos side) {
        int y = LandBlocks.ground(level, x, z).getY(), low = y;
        for (Direction d : Direction.Plane.HORIZONTAL) low = Math.min(low, LandBlocks.ground(level, x + d.getStepX(), z + d.getStepZ()).getY());
        if (y - low < 3) return false;
        // (the turf at its top keeps its own soil)
        while (y > low && CaveRimFeature.loose(level.getBlockState(pos.set(x, y, z)))) y--;
        boolean any = false;
        for (; y > low; y--) {
            BlockState s = level.getBlockState(pos.set(x, y, z));
            if (!s.is(Blocks.DIRT) && !s.is(Blocks.GRAVEL) && !s.is(Blocks.CLAY)) continue;
            boolean open = false;
            for (Direction d : Direction.Plane.HORIZONTAL) open |= LandBlocks.open(level.getBlockState(side.setWithOffset(pos, d)));
            if (!open) continue;
            level.setBlock(pos, CliffCaveFeature.rock(level, pos), Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /** What grows and hangs in a cave in a cliff, over one column of it. */
    private static boolean cliff(WorldGenLevel level, RandomSource r, Config config, UpperShapes sh, CliffCaves.At at, Perlin clumps, BlockPos.MutableBlockPos pos,
                                 BlockPos.MutableBlockPos side) {
        int x = pos.getX(), z = pos.getZ();
        SurfaceOracle land = DeepWorld.oracle();
        if (land == null || at.in() < -6 || Math.abs(at.side()) > at.wide() + 6) return false;
        Style style = config.of(land.biome(x, z));
        if (style == null) style = config.of(land.biome(at.mouthX(), at.mouthZ()));
        if (style == null) return false;
        double thick = 0.5 + 0.5 * UpperShapes.K2 * clumps.noise2(x / 4.6, z / 4.6), fade = 1 - Math.max(0, at.in() - at.brow()) / LIGHT;
        // thickest at the mouth's sides, thin and short over its middle: from afar the dark of the cave shows, not a curtain
        double middle = UpperShapes.smooth((Math.abs(at.side()) / at.wide() - 0.25) / 0.55);
        int longest = Math.max(1, (int) Math.round(at.high() * (0.16 + 0.3 * middle)));
        double hang = style.hang() * (0.4 + 0.6 * middle) * Math.min(1.6, Math.max(0, 2.6 * thick - 0.4)), cling = 0.8 * style.clings();
        boolean any = false, open = false;
        for (int y = at.top(); y >= at.bottom(); y--) {
            BlockState here = level.getBlockState(pos.set(x, y, z));
            if (!here.isAir()) {
                if (open && fade > 0 && at.in() > 0) any |= stand(level, r, style, pos.immutable(), here, thick, fade);
                open = false;
                continue;
            }
            open = true;
            if (sh.cliffs().own(at, x, y, z) > 1.5) continue;
            BlockState over = level.getBlockState(side.setWithOffset(pos, Direction.UP));
            boolean ice = over.is(Blocks.PACKED_ICE) || over.is(Blocks.BLUE_ICE);
            if (at.cold()) {
                // icicles under the ice as far in as it goes, and along the brow
                if ((ice || natural(over) && at.in() < at.brow() + 2) && r.nextDouble() < hang && level.getBiome(pos).is(ICY)) any |= hangFrom(level, r, style, pos, over, longest);
                else if (fade > 0 && style.cling().isPresent() && patch(r, clumps, x, y, z) < cling * fade) any |= cling(level, r, style.cling().get(), pos, side);
                continue;
            }
            if (fade <= 0) continue;
            if (natural(over) && over.isFaceSturdy(level, side, Direction.DOWN) && r.nextDouble() < hang * fade) any |= hangFrom(level, r, style, pos, over, longest);
            else if (style.cling().isPresent() && patch(r, clumps, x, y, z) < cling * fade) any |= cling(level, r, style.cling().get(), pos, side);
        }
        return any;
    }

    /**
     * 0..1, each value over as much of the walls as any other, alike over a few blocks: what clings to them covers the spots under
     * its share of it, so it hangs in sheets with ragged edges and leaves the rock between them bare (0.48.9; a chance for each
     * block made a chequer of it).
     */
    private static double patch(RandomSource r, Perlin clumps, int x, int y, int z) {
        double n = UpperShapes.K3 * clumps.noise3(x / 4.2 + 90, y / 5.5, z / 4.2 - 90) + 0.3 * UpperShapes.K3 * clumps.noise3(x / 1.9, y / 2.4, z / 1.9);
        return 1 / (1 + Math.exp(-5.3 * n)) + 0.1 * (r.nextDouble() - 0.5);
    }

    /** True for a block under the land's level that an opening holds, or that lies just under its brow. */
    private static boolean inside(UpperShapes sh, int x, int y, int z, int land) { return y <= land && sh.carved(x, y, z); }

    /** Ground the plants hang from and cling to: soil and rock, nothing built or grown. */
    private static boolean natural(BlockState s) {
        return LandBlocks.earth(s) || s.is(BlockTags.TERRACOTTA) || s.is(CaveRimFeature.LAND_ROCK) || s.is(Blocks.SANDSTONE);
    }

    /** One plant down from a lip, as long as it grows, the air under it allows and {@code longest} says. */
    private static boolean hangFrom(WorldGenLevel level, RandomSource r, Style style, BlockPos.MutableBlockPos pos, BlockState over, int longest) {
        Hang h = style.pick(r, over.is(BlockTags.DIRT));
        if (h == null) return false;
        int want = Math.min(longest, h.length().sample(r)), n = 0;
        BlockPos.MutableBlockPos p = pos.mutable();
        // (a block of air is left under it, so nothing hangs onto the floor)
        while (n < want && level.getBlockState(p).isAir() && (n == 0 || level.getBlockState(p.below()).isAir())) {
            n++;
            p.move(Direction.DOWN);
        }
        if (n == 0) return false;
        BlockState tip = h.tip(), body = h.body().orElse(tip);
        boolean pointed = tip.hasProperty(PointedDripstoneBlock.TIP_DIRECTION) && tip.hasProperty(PointedDripstoneBlock.THICKNESS);
        p.set(pos);
        for (int i = 0; i < n; i++) {
            BlockState s = i == n - 1 ? tip : body;
            if (pointed) s = tip.setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN).setValue(PointedDripstoneBlock.THICKNESS, thickness(i, n));
            if (i == 0 && !s.canSurvive(level, p)) return false;
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
            p.move(Direction.DOWN);
        }
        return true;
    }

    /** Vanilla's shape for block {@code k} (0 at the rock) of an icicle {@code n} long. */
    private static DripstoneThickness thickness(int k, int n) {
        int fromTip = n - 1 - k;
        return fromTip == 0 ? DripstoneThickness.TIP : fromTip == 1 ? DripstoneThickness.FRUSTUM : k == 0 ? DripstoneThickness.BASE : DripstoneThickness.MIDDLE;
    }

    /** A sheet over every wall of soil or rock beside an open block; a vine trails on down from it a few blocks. */
    private static boolean cling(WorldGenLevel level, RandomSource r, BlockState sheet, BlockPos pos, BlockPos.MutableBlockPos side) {
        BlockState place = sheet;
        boolean any = false;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState s = level.getBlockState(side.setWithOffset(pos, d));
            if (!natural(s) || !s.isFaceSturdy(level, side, d.getOpposite())) continue;
            place = place.setValue(face(d), true);
            any = true;
        }
        if (!any || !place.canSurvive(level, pos)) return false;
        level.setBlock(pos, place, Block.UPDATE_CLIENTS);
        if (sheet.is(Blocks.VINE)) {
            BlockPos.MutableBlockPos p = pos.mutable();
            for (int k = r.nextInt(4); k > 0; k--) {
                p.move(Direction.DOWN);
                if (!level.getBlockState(p).isAir() || !level.getBlockState(p.below()).isAir()) break;
                level.setBlock(p, place, Block.UPDATE_CLIENTS);
            }
        }
        return true;
    }

    private static BooleanProperty face(Direction d) {
        return switch (d) {
            case NORTH -> BlockStateProperties.NORTH;
            case EAST -> BlockStateProperties.EAST;
            case SOUTH -> BlockStateProperties.SOUTH;
            default -> BlockStateProperties.WEST;
        };
    }

    /** A plant on the floor of an open way, in clumps, more of them toward its roof ({@code share}: how much of the land's it has there). */
    private static boolean stand(WorldGenLevel level, RandomSource r, Style style, BlockPos ground, BlockState s, double thick, double share) {
        if (style.floor().isEmpty() || !s.isFaceSturdy(level, ground, Direction.UP)) return false;
        if (r.nextDouble() >= style.planted() * share * Math.min(1.8, Math.max(0, 3 * thick - 0.5))) return false;
        BlockPos p = ground.above();
        BlockState plant = style.floor().get().getState(r, p);
        if (!level.getBlockState(p).isAir() || !plant.canSurvive(level, p)) return false;
        if (plant.getBlock() instanceof DoublePlantBlock) {
            if (!level.getBlockState(p.above()).isAir()) return false;
            DoublePlantBlock.placeAt(level, plant, p, Block.UPDATE_CLIENTS);
        } else level.setBlock(p, plant, Block.UPDATE_CLIENTS);
        return true;
    }
}

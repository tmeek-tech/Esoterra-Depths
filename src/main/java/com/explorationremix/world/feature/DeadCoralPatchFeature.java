package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Shape;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * Patches of dead coral on the floors of the Ash Hollows, the Wasteland's refuge (0.29.8; Taran, 2026-11-30: "Can you
 * remove calcite and dripstone from the Wasteland's refuges and add some dead corral in patches?"): the bones of an old
 * reef on the bare tuff and smooth basalt, grey like the rock round them, so the refuge stays bare and safe-looking. Each
 * patch is planned by {@link CoralPatch}: a bed of coral blocks in the floor, two or three kinds in clumps, a few lumps a
 * block high, coral creeping up the walls it meets, and sprigs and fans standing on it and hanging from its sides.
 *
 * <p>The placement picks a column and a row in the layer; the patch takes one of that column's floors at random (rock
 * with two open blocks over it, above the lava table), so a try finds a floor wherever the column has one. Its lumps keep
 * off the walking channels and stand only where the walks round them stay as they were ({@link WalkWindow}); everything
 * else turns rock to coral or puts a sprig or fan (which nobody bumps into) in an open block, so the patch closes no way.
 * Vanilla's coral plants are waterlogged by default; these are set dry.
 *
 * <p>The Ash Hollows' own placement lays nothing outside them. A second placement, in the Wasteland ({@code outside}),
 * lets the coral thin out into the tunnels past each hollow's edge (Taran's card, 2026-11-30: "Thin out into the
 * tunnels"): over the Ash Hollows' climate ({@link com.explorationremix.world.terrain.WastelandField#ashClimate}), from
 * the edge out to {@code fade_to}, its patches come less often (by the square of how near the edge they lie) and smaller
 * (from 85 % of the radius at the edge to 35 % at the far end), with at most one lump and less creep, and none reaches
 * past the fade's end.
 */
public final class DeadCoralPatchFeature extends Feature<DeadCoralPatchFeature.Config> {
    public record Config(float radius, IntProvider kinds, IntProvider lumps, float sprigChance, float fanShare, float wallFanChance,
                         int creep, boolean outside, float fadeTo) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(1.5F, 6F).optionalFieldOf("radius", 4.5F).forGetter(Config::radius),
                IntProvider.codec(1, CoralPatch.KINDS).optionalFieldOf("kinds", UniformInt.of(2, 3)).forGetter(Config::kinds),
                IntProvider.codec(0, 6).optionalFieldOf("lumps", UniformInt.of(1, 3)).forGetter(Config::lumps),
                Codec.floatRange(0, 1).optionalFieldOf("sprig_chance", 0.4F).forGetter(Config::sprigChance),
                Codec.floatRange(0, 1).optionalFieldOf("fan_share", 0.45F).forGetter(Config::fanShare),
                Codec.floatRange(0, 1).optionalFieldOf("wall_fan_chance", 0.35F).forGetter(Config::wallFanChance),
                Codec.intRange(0, 4).optionalFieldOf("creep", 3).forGetter(Config::creep),
                Codec.BOOL.optionalFieldOf("outside", false).forGetter(Config::outside),
                Codec.floatRange(-4F, 0.4F).optionalFieldOf("fade_to", -0.15F).forGetter(Config::fadeTo)
        ).apply(i, Config::new));
    }

    /** The five dead corals, in {@link CoralPatch}'s order (tube, brain, bubble, fire, horn): blocks, sprigs, fans, wall fans. */
    private static Block[] blocks, sprigs, fans, wallFans;
    /** The sides as {@link CoralPatch#SX} and {@link CoralPatch#SZ} number them. */
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    /** The Ash Hollows' climate on their edge (WastelandField.biome: theirs from halfway). */
    static final double EDGE = 0.5;
    /** How far past a walking channel's 2-block middle strip a lump keeps off (as a lava pool's floor does). */
    static final double CHANNEL_MARGIN = TerracePoolsFeature.CHANNEL_MARGIN;

    public DeadCoralPatchFeature(Codec<Config> codec) { super(codec); }

    private static void corals() {
        if (blocks != null) return;
        blocks = new Block[]{Blocks.DEAD_TUBE_CORAL_BLOCK, Blocks.DEAD_BRAIN_CORAL_BLOCK, Blocks.DEAD_BUBBLE_CORAL_BLOCK,
                Blocks.DEAD_FIRE_CORAL_BLOCK, Blocks.DEAD_HORN_CORAL_BLOCK};
        sprigs = new Block[]{Blocks.DEAD_TUBE_CORAL, Blocks.DEAD_BRAIN_CORAL, Blocks.DEAD_BUBBLE_CORAL, Blocks.DEAD_FIRE_CORAL,
                Blocks.DEAD_HORN_CORAL};
        fans = new Block[]{Blocks.DEAD_TUBE_CORAL_FAN, Blocks.DEAD_BRAIN_CORAL_FAN, Blocks.DEAD_BUBBLE_CORAL_FAN,
                Blocks.DEAD_FIRE_CORAL_FAN, Blocks.DEAD_HORN_CORAL_FAN};
        wallFans = new Block[]{Blocks.DEAD_TUBE_CORAL_WALL_FAN, Blocks.DEAD_BRAIN_CORAL_WALL_FAN, Blocks.DEAD_BUBBLE_CORAL_WALL_FAN,
                Blocks.DEAD_FIRE_CORAL_WALL_FAN, Blocks.DEAD_HORN_CORAL_WALL_FAN};
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || t.wasteland == null) return false;
        corals();
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        BlockPos o = ctx.origin();
        Shape s = t.shape;
        int li = s.layerAt(o.getY());
        if (li != Terrain.WASTELAND) return false;
        // past the hollows' edge, fewer patches the further out (by the square of how near the edge they lie)
        double near = 1;
        if (c.outside()) {
            double climate = t.wasteland.ashClimate(o.getX(), o.getZ());
            if (climate >= EDGE) return false;   // the hollows' own placement lays these
            near = (climate - c.fadeTo()) / (EDGE - c.fadeTo());
            if (near <= 0 || random.nextDouble() >= near * near) return false;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        CoralPatch.Ground g = (x, y, z) -> ground(level, p, x, y, z);
        // one of the column's floors over the lava table, at random
        int lo = s.waterY(li) + 1, hi = s.top(li) - 3, found = 0, fy = Integer.MIN_VALUE;
        for (int y = hi; y >= lo; y--) {
            if (CoralPatch.floor(g, o.getX(), y, o.getZ()) && random.nextInt(++found) == 0) fy = y;
        }
        if (found == 0) return false;
        final int row = fy;
        CoralPatch.Area area = c.outside() ? (x, z) -> t.wasteland.ashClimate(x, z) >= c.fadeTo()
                : (x, z) -> t.wasteland.biome(x, row, z) == DeepBiome.ASH_HOLLOWS;
        CoralPatch.Channel channel = (x, y, z) -> Walkway.nearChannel(x, z, y, y, CHANNEL_MARGIN);
        CoralPatch.Walks walks = blocks -> {
            WalkWindow.Change change = new WalkWindow.Change();
            for (int[] b : blocks) change.add(b[0], b[1], b[2], Detour.SOLID);
            return WalkWindow.keeps(WalkWindow.of(level), change);
        };
        int kinds = c.kinds().sample(random), lumps = c.lumps().sample(random);
        CoralPatch.Settings settings = c.outside()
                ? new CoralPatch.Settings(c.radius() * (0.35 + 0.5 * near), kinds, Math.min(lumps, random.nextDouble() < near ? 1 : 0),
                        c.sprigChance(), c.fanShare(), c.wallFanChance(), Math.max(1, (int) Math.round(c.creep() * near)))
                : new CoralPatch.Settings(c.radius(), kinds, lumps, c.sprigChance(), c.fanShare(), c.wallFanChance(), c.creep());
        CoralPatch.Plan plan = CoralPatch.plan(g, area, channel, walks, random.nextLong(), o.getX(), fy, o.getZ(), settings);
        if (plan == null) return false;
        for (int i = 0; i < plan.size(); i++) {
            p.set(plan.x(i), plan.y(i), plan.z(i));
            int k = plan.kind(i);
            BlockState state = switch (plan.what(i)) {
                case CoralPatch.SPRIG -> dry(sprigs[k]);
                case CoralPatch.FAN -> dry(fans[k]);
                case CoralPatch.WALL_FAN -> dry(wallFans[k]).setValue(BlockStateProperties.HORIZONTAL_FACING, SIDES[plan.side(i)]);
                default -> blocks[k].defaultBlockState();
            };
            if (plan.what(i) >= CoralPatch.SPRIG && !state.canSurvive(level, p)) continue;
            level.setBlock(p, state, 2);
        }
        return true;
    }

    /** Which of the dead corals this lays a block is: 0 none, 1 a coral block, 2 a sprig, fan or wall fan (CoralCommands). */
    static int coral(BlockState s) {
        corals();
        Block b = s.getBlock();
        for (int k = 0; k < CoralPatch.KINDS; k++) {
            if (b == blocks[k]) return 1;
            if (b == sprigs[k] || b == fans[k] || b == wallFans[k]) return 2;
        }
        return 0;
    }

    /** A coral plant or fan out of water (vanilla's are waterlogged by default). */
    private static BlockState dry(Block b) {
        BlockState s = b.defaultBlockState();
        return s.hasProperty(BlockStateProperties.WATERLOGGED) ? s.setValue(BlockStateProperties.WATERLOGGED, false) : s;
    }

    /** A block as a patch sees it: rock it may turn to coral (natural stone, or coral already laid), or not. */
    private static int ground(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int y, int z) {
        BlockState s = level.getBlockState(p.set(x, y, z));
        if (s.isAir()) return CoralPatch.OPEN;
        if (!s.getFluidState().isEmpty()) return CoralPatch.FLUID;
        if (rock(s) && s.getDestroySpeed(level, p) >= 0) return CoralPatch.ROCK;
        return s.isSolid() ? CoralPatch.SOLID : CoralPatch.OTHER;
    }

    private static boolean rock(BlockState s) {
        if (s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BASALT) || s.is(Blocks.BLACKSTONE)) return true;
        for (Block b : blocks) if (s.is(b)) return true;
        return false;
    }
}

package com.explorationremix.world.surface.tree;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Optional;

/**
 * One kind of tree for {@code esoterra_depths:tree} (the biome overhaul's tree builder, 0.39.8): a trunk that may lean,
 * bend and fork into leaders, branches round it, a crown of leaves on the tops and the branch tips, and roots at its
 * foot, all of vanilla's woods (Taran's card: no new woods). Written by tools/surface.py.
 *
 * @param trunk      the trunk's logs (its axis is set where the block has one)
 * @param leaves     the leaves (their distance is set where the block has one, so none decay)
 * @param branch     the branches' and roots' logs, the trunk's when left out
 * @param bark       all-sided wood for exposed log ends on living trees, optional
 * @param height     the trunk's height in blocks
 * @param width      1, 2 (2x2), 3 (a plus shape, squared off at the foot), or 4 and 5 (rounded squares, 0.42.0: the
 *                   baobabs' bottle trunks); the top third of a trunk up to 3 wide is a block narrower
 * @param lean       how far the top drifts sideways, as a share of the height
 * @param bend       0 for a straight lean from the foot, 1 for a trunk that rises straight and bends near the top
 * @param twist      how far the trunk winds to either side of its own line, in blocks (0.43.3; 0 for none)
 * @param fork       the trunk splitting into two or three leaders, now and then
 * @param branches   the branches
 * @param crown      the leaves
 * @param roots      roots running out over the ground from the foot
 * @param ground     what the tree may stand on
 * @param maxLogs    the most logs a tree may have: Falling Trees fells a tree whole only up to its own limit (256 in the
 *                   pack), so trees stay under it; branches that would pass it are left off, the lowest kept first
 * @param decorators vanilla's tree decorators (bee nests, cocoa, vines, podzol), run on the finished tree
 */
public record TreeConfig(BlockStateProvider trunk, BlockStateProvider leaves, Optional<BlockStateProvider> branch,
                         Optional<BlockStateProvider> bark, IntProvider height,
                         int width, FloatProvider lean, float bend, float twist, Optional<Fork> fork, Optional<Branches> branches, Crown crown,
                         Optional<Roots> roots, TagKey<Block> ground, int maxLogs, List<TreeDecorator> decorators) implements FeatureConfiguration {

    /**
     * @param chance  how often the trunk forks
     * @param at      where, as a share of its height
     * @param leaders into how many leaders
     * @param spread  how far each leader leans out, as a share of its own height
     */
    public record Fork(float chance, FloatProvider at, IntProvider leaders, float spread) {
        public static final Codec<Fork> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 1).fieldOf("chance").forGetter(Fork::chance),
                FloatProvider.codec(0.2F, 0.9F).fieldOf("at").forGetter(Fork::at),
                IntProvider.codec(2, 3).fieldOf("leaders").forGetter(Fork::leaders),
                Codec.floatRange(0, 1).optionalFieldOf("spread", 0.3F).forGetter(Fork::spread)
        ).apply(i, Fork::new));
    }

    /**
     * @param count  how many
     * @param from   where the lowest leaves the trunk, as a share of its height (the rest spread up to the top)
     * @param length how long the longest are, in blocks
     * @param rise   how steeply they climb: blocks up per block out (below 0 they hang)
     * @param droop  how far their tips sag, as a share of their length
     * @param twigs  whether the longer ones fork once more near their ends
     * @param twist  how far they wind round their own line, in blocks (0.43.3; 0 for straight ones). A winding limb also
     *               sweeps to one side as it goes, and the longest fork twice
     */
    public record Branches(IntProvider count, float from, IntProvider length, float rise, float droop, boolean twigs, float twist) {
        public static final Codec<Branches> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(0, 24).fieldOf("count").forGetter(Branches::count),
                Codec.floatRange(0, 1).fieldOf("from").forGetter(Branches::from),
                IntProvider.codec(1, 12).fieldOf("length").forGetter(Branches::length),
                Codec.floatRange(-1.5F, 3).optionalFieldOf("rise", 0.5F).forGetter(Branches::rise),
                Codec.floatRange(0, 1).optionalFieldOf("droop", 0F).forGetter(Branches::droop),
                Codec.BOOL.optionalFieldOf("twigs", true).forGetter(Branches::twigs),
                Codec.floatRange(0, 3).optionalFieldOf("twist", 0F).forGetter(Branches::twist)
        ).apply(i, Branches::new));
    }

    /**
     * @param shape     its shape
     * @param radius    how far it reaches from a top (from the trunk, for a cone or a column)
     * @param height    how tall a cluster is (how far down the trunk a cone or a column reaches)
     * @param gaps      how many of the leaves on its outside are left out, so it is never a smooth ball
     * @param tipRadius the clusters' radius on the branch tips, one less than {@code radius} when 0
     * @param tiers     a cone's tiers (0 for a smooth cone)
     */
    public record Crown(TreeForm.Shape shape, IntProvider radius, IntProvider height, float gaps, int tipRadius, int tiers) {
        public static final Codec<Crown> CODEC = RecordCodecBuilder.create(i -> i.group(
                TreeForm.Shape.CODEC.fieldOf("shape").forGetter(Crown::shape),
                IntProvider.codec(1, 8).fieldOf("radius").forGetter(Crown::radius),
                IntProvider.codec(1, 32).fieldOf("height").forGetter(Crown::height),
                Codec.floatRange(0, 0.8F).optionalFieldOf("gaps", 0.25F).forGetter(Crown::gaps),
                Codec.intRange(0, 6).optionalFieldOf("tip_radius", 0).forGetter(Crown::tipRadius),
                Codec.intRange(0, 8).optionalFieldOf("tiers", 0).forGetter(Crown::tiers)
        ).apply(i, Crown::new));
    }

    /**
     * @param count  how many
     * @param length how far each runs out, in blocks (the first one or two over the ground, then into it)
     * @param flare  whether a wide trunk's foot flares out into buttresses
     * @param flutes how high the ridges round a swollen foot climb the trunk, in blocks (0.43.3, a swamp cypress's)
     * @param knees  how many knees stand up out of the water and mud round the tree, apart from it (0.43.3)
     * @param knee   what the knees are made of, the tree's bark when left out
     * @param buttress how high each root stands against the trunk as a thin fin of wood, in blocks, falling away to the
     *               ground at its end (0.44.0, the jungle's giants); low roots when left out
     * @param grip   whether a trunk two or three blocks wide holds on uneven ground too, as the broader ones do (0.44.0):
     *               each of its columns reaches down to its own ground
     * @param ends   what the outer halves of its arching roots are made of where it stands raised on them (0.45.9), the
     *               branches' logs when left out
     */
    public record Roots(IntProvider count, IntProvider length, boolean flare, Optional<IntProvider> flutes, Optional<IntProvider> knees,
                        Optional<BlockStateProvider> knee, Optional<IntProvider> buttress, boolean grip, Optional<BlockStateProvider> ends) {
        public static final Codec<Roots> CODEC = RecordCodecBuilder.create(i -> i.group(
                IntProvider.codec(0, 12).fieldOf("count").forGetter(Roots::count),
                IntProvider.codec(1, 8).fieldOf("length").forGetter(Roots::length),
                Codec.BOOL.optionalFieldOf("flare", true).forGetter(Roots::flare),
                IntProvider.codec(0, 8).optionalFieldOf("flutes").forGetter(Roots::flutes),
                IntProvider.codec(0, 12).optionalFieldOf("knees").forGetter(Roots::knees),
                BlockStateProvider.CODEC.optionalFieldOf("knee").forGetter(Roots::knee),
                IntProvider.codec(1, 16).optionalFieldOf("buttress").forGetter(Roots::buttress),
                Codec.BOOL.optionalFieldOf("grip", false).forGetter(Roots::grip),
                BlockStateProvider.CODEC.optionalFieldOf("ends").forGetter(Roots::ends)
        ).apply(i, Roots::new));
    }

    public static final Codec<TreeConfig> CODEC = RecordCodecBuilder.<TreeConfig>create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("trunk").forGetter(TreeConfig::trunk),
            BlockStateProvider.CODEC.fieldOf("leaves").forGetter(TreeConfig::leaves),
            BlockStateProvider.CODEC.optionalFieldOf("branch").forGetter(TreeConfig::branch),
            BlockStateProvider.CODEC.optionalFieldOf("bark").forGetter(TreeConfig::bark),
            IntProvider.codec(3, 48).fieldOf("height").forGetter(TreeConfig::height),
            Codec.intRange(1, 5).optionalFieldOf("width", 1).forGetter(TreeConfig::width),
            FloatProvider.codec(0, 1).optionalFieldOf("lean", ConstantFloat.of(0)).forGetter(TreeConfig::lean),
            Codec.floatRange(0, 1).optionalFieldOf("bend", 0F).forGetter(TreeConfig::bend),
            Codec.floatRange(0, 3).optionalFieldOf("twist", 0F).forGetter(TreeConfig::twist),
            Fork.CODEC.optionalFieldOf("fork").forGetter(TreeConfig::fork),
            Branches.CODEC.optionalFieldOf("branches").forGetter(TreeConfig::branches),
            Crown.CODEC.fieldOf("crown").forGetter(TreeConfig::crown),
            Roots.CODEC.optionalFieldOf("roots").forGetter(TreeConfig::roots),
            TagKey.codec(Registries.BLOCK).optionalFieldOf("ground", BlockTags.DIRT).forGetter(TreeConfig::ground),
            Codec.intRange(8, 4096).optionalFieldOf("max_logs", 256).forGetter(TreeConfig::maxLogs),
            TreeDecorator.CODEC.listOf().optionalFieldOf("decorators", List.of()).forGetter(TreeConfig::decorators)
    ).apply(i, TreeConfig::new)).flatXmap(TreeConfig::check, TreeConfig::check);

    private static DataResult<TreeConfig> check(TreeConfig c) {
        if (c.height.getMaxValue() + c.crown.height.getMaxValue() > 72)
            return DataResult.error(() -> "a tree taller than 72 blocks with its crown would not fit most places");
        return DataResult.success(c);
    }

    /** The branches' and roots' logs. */
    public BlockStateProvider branchLogs() { return branch.orElse(trunk); }

    /** Its shape as the plan reads it, each number drawn from its provider for every tree. */
    public TreeForm form() {
        return new TreeForm(height::sample, width, lean::sample, bend, twist,
                fork.map(f -> new TreeForm.Fork(f.chance(), f.at()::sample, f.leaders()::sample, f.spread())).orElse(null),
                branches.map(b -> new TreeForm.Branches(b.count()::sample, b.from(), b.length()::sample, b.rise(), b.droop(), b.twigs(),
                        b.twist())).orElse(null),
                new TreeForm.Crown(crown.shape(), crown.radius()::sample, crown.height()::sample, crown.gaps(), crown.tipRadius(), crown.tiers()),
                roots.map(x -> new TreeForm.Roots(x.count()::sample, x.length()::sample, x.flare(), draw(x.flutes()), draw(x.knees()),
                        draw(x.buttress()), x.grip())).orElse(null),
                maxLogs);
    }

    @Nullable
    private static TreeForm.Draw draw(Optional<IntProvider> p) {
        return p.<TreeForm.Draw>map(v -> v::sample).orElse(null);
    }
}

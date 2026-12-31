package com.explorationremix.world.compat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.feature.Footing;
import com.explorationremix.world.nether.NetherGravel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.fml.loading.LoadingModList;

import javax.annotation.Nullable;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps Terrain Slabs' slabs true to the ground they lie on in Taran's pack (Taran, 2026-11-16).
 *
 * <p>Terrain Slabs lays its slabs over every chunk at underground_structures, from the surface down to the world's
 * floor: a bottom slab in the open block at the foot of each one-block step of a floor, and a top slab in place of the
 * lowest block of each step of a ceiling, each made of the block it rests on or hangs from. Four things go wrong in the
 * pack:
 * <ul>
 *     <li>Features that run after it change that block and leave the slab in the old rock, a light stone step round a
 *     dark floor (WWOO's basalt flows did so to whole mountains). Terrain Slabs puts this right only for ores and disks.
 *     Here, whenever any later feature or structure sets the block a laid slab rests on (or hangs from) to a block that
 *     has a slab, the slab becomes that slab, keeping its half and its water.</li>
 *     <li>Vanilla's snowfall covers slabs (Terrain Slabs lowers the snow half a block onto them), but a feature that lays
 *     snow in patches of its own lays it only on full blocks, so each step's edge is a bare line of grass or stone
 *     through the snow. Here a laid bottom slab with a snow layer beside it, at its height or one block up, takes a snow
 *     layer too (lowered onto it, and a grass slab under it turns snowy), whichever of the two was laid first. That snow
 *     spreads no further, so bare ground stays bare.</li>
 *     <li>It takes powder snow for open air (powder snow has no collision box), so on snowy slopes, groves and peaks
 *     it lays rock slabs inside the powder snow the surface put down, and the snow over them is left floating half a
 *     block up. Here it lays no slab in place of powder snow, which keeps the snow whole.</li>
 *     <li>It takes any fluid for open air too, and a slab can hold only water, so a slab laid in any other fluid puts
 *     out the fluid in that block. Every Deep Gardens oil pool is Esoterra: Core's crude oil sunk one block into the floor
 *     (GardensBlocks), so the pool's edge is a one-block step, and it laid a dry half slab of the pool's floor in every
 *     block of oil along the shore: each pool had a dry ledge round its rim, half a block below the oil beside it.
 *     Worse, its own fluid rule lets any fluid that flows into a laid slab break it, and a source of the thick oil
 *     flows in at the strength that breaks one, so the first block changed beside a pool washed those ledges out into
 *     low flowing oil. Here it lays no slab in place of a fluid other than water (water makes it a waterlogged slab, as
 *     before), so the pools stay full to the rim and no laid slab touches the oil.</li>
 * </ul>
 *
 * <p>Nether gravel (0.34.6) has a slab of its own since 0.36.1, Terrain Slabs' own falling slab made of it
 * ({@link #fallingSlab}), which {@link #mapSlab} hands Terrain Slabs as the slab of nether gravel: it lays it on nether
 * gravel's steps and turns the slabs beside an ore of it into it, as it does for gravel. Gravel a feature writes where it
 * becomes nether gravel turns the slabs beside it into that slab, and {@code NetherGravel} turns any gravel slab left on
 * the red gravel into it too ({@link #offGravel}). Without that slab (a Terrain Slabs whose falling slab this cannot
 * find) all stays as 0.34.6 had it: the slabs beside such gravel stay as they were, and a gravel slab left on it becomes
 * netherrack's.
 *
 * <p>All four hang off {@code WorldGenRegion.setBlock} ({@code WorldGenRegionMixin}), the way every feature and
 * structure writes a block. Nothing changes without Terrain Slabs, with {@code compat.terrainSlabs} off in
 * {@code esoterra_depths-world.toml}, or for slabs a player placed. Safe on any thread.
 */
public final class TerrainSlabsCompat {
    private TerrainSlabsCompat() {}

    /** Terrain Slabs' map from a block to its slab, {@code ModSlabsMap.getSlabForBlock(Block)}; null without the mod. */
    @Nullable
    private static final MethodHandle SLAB_FOR;
    /**
     * Its slabs of soil that lie on another soil and hang from a ceiling as that soil (a grass slab lies on dirt and
     * hangs as a dirt slab): {@code IDuelSlab}, whose {@code getDuelBlock()} is the block it lies on and whose
     * {@code getDuel().getBlock()} is the slab it hangs as.
     */
    @Nullable
    private static final Class<?> DUEL;
    @Nullable
    private static final MethodHandle DUEL_BLOCK, DUEL_COPY, COPY_BLOCK;
    /** Whether it lowers a block onto the slab under it as the block is written, {@code IOffsetState.canGenerateOntop}. */
    @Nullable
    private static final MethodHandle CAN_ONTOP;
    /**
     * Its falling slab (its gravel and sand slabs), {@code new GravityAffectedSlab(Block origin, Properties)} typed
     * {@code (Block, Properties) -> Block}; null without the mod or if not found.
     */
    @Nullable
    private static final MethodHandle FALLING_SLAB;
    /** {@code ModSlabsMap.addMapping(Block, SlabBlock)}: gives a block a slab to lay, unless it has one. */
    @Nullable
    private static final MethodHandle ADD_MAPPING;
    /** Its slabs' interface, {@code ISlabCopy}: every slab it lays is one. */
    @Nullable
    private static final Class<?> SLAB_COPY;

    static {
        MethodHandle slabFor = null, duelBlock = null, duelCopy = null, copyBlock = null, canOntop = null, fallingSlab = null, addMapping = null;
        Class<?> duel = null, slabCopy = null;
        if (LoadingModList.get() != null && LoadingModList.get().getModFileById("terrain_slabs") != null) {
            ClassLoader cl = TerrainSlabsCompat.class.getClassLoader();
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            try {
                Class<?> map = Class.forName("net.countered.terrainslabs.block.ModSlabsMap", false, cl);
                slabFor = lookup.findStatic(map, "getSlabForBlock", MethodType.methodType(Block.class, Block.class));
                try {
                    Class<?> d = Class.forName("net.countered.terrainslabs.block.interfaces.IDuelSlab", false, cl);
                    Class<?> copy = Class.forName("net.countered.terrainslabs.block.interfaces.ISlabCopy", false, cl);
                    duelBlock = lookup.findVirtual(d, "getDuelBlock", MethodType.methodType(Block.class));
                    duelCopy = lookup.findVirtual(d, "getDuel", MethodType.methodType(copy));
                    copyBlock = lookup.findVirtual(copy, "getBlock", MethodType.methodType(Block.class));
                    duel = d;
                } catch (ReflectiveOperationException | LinkageError e) {
                    // Without the duel slabs a soil slab follows the soil under it as any other slab; everything else works.
                    duelBlock = duelCopy = copyBlock = null;
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                ExplorationRemix.LOGGER.warn("Terrain Slabs is installed but its slab map was not found (a newer version?); its slabs stay as it lays them", e);
                slabFor = null;
            }
            try {
                Class<?> offset = Class.forName("net.countered.terrainslabs.block.interfaces.IOffsetState", false, cl);
                canOntop = lookup.findStatic(offset, "canGenerateOntop",
                        MethodType.methodType(boolean.class, BlockGetter.class, BlockPos.class, BlockState.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                ExplorationRemix.LOGGER.warn("Terrain Slabs is installed but its offset check was not found (a newer version?); snow beside its slabs stays off them", e);
            }
            try {
                Class<?> map = Class.forName("net.countered.terrainslabs.block.ModSlabsMap", false, cl);
                Class<?> falling = Class.forName("net.countered.terrainslabs.block.customslabs.specialslabs.GravityAffectedSlab", false, cl);
                Class<?> copy = Class.forName("net.countered.terrainslabs.block.interfaces.ISlabCopy", false, cl);
                if (!SlabBlock.class.isAssignableFrom(falling) || !copy.isAssignableFrom(falling)) throw new ClassCastException(falling + " is not a slab of its own");
                addMapping = lookup.findStatic(map, "addMapping", MethodType.methodType(boolean.class, Block.class, SlabBlock.class));
                fallingSlab = lookup.findConstructor(falling, MethodType.methodType(void.class, Block.class, BlockBehaviour.Properties.class))
                        .asType(MethodType.methodType(Block.class, Block.class, BlockBehaviour.Properties.class));
                slabCopy = copy;
            } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
                ExplorationRemix.LOGGER.warn("Terrain Slabs is installed but its falling slab was not found (a newer version?); it lays no nether gravel slabs", e);
                fallingSlab = addMapping = null;
                slabCopy = null;
            }
        }
        FALLING_SLAB = fallingSlab;
        ADD_MAPPING = addMapping;
        SLAB_COPY = slabCopy;
        SLAB_FOR = slabFor;
        DUEL = duel;
        DUEL_BLOCK = duelBlock;
        DUEL_COPY = duelCopy;
        COPY_BLOCK = copyBlock;
        CAN_ONTOP = canOntop;
    }

    /** Set when a server loads its level, from the config. */
    private static volatile boolean on;
    /** This thread is changing a slab itself (the change comes back through the same hooks). */
    private static final ThreadLocal<boolean[]> BUSY = ThreadLocal.withInitial(() -> new boolean[1]);
    /** Each slab block's "generated" property (Terrain Slabs marks the slabs it lays), or {@link #NONE}. */
    private static final Map<Block, Object> GENERATED = new ConcurrentHashMap<>();
    private static final Object NONE = new Object();

    /** Called as a server loads its level, before any chunk is generated. */
    public static void onLoadLevel() {
        boolean want = ERConfig.INSTANCE.terrainSlabs.get();
        on = want && SLAB_FOR != null;
        if (on) ExplorationRemix.LOGGER.info("Terrain Slabs compat on: laid slabs follow the ground later features change, take the snow laid beside them, and none are laid in powder snow or in oil");
        else if (SLAB_FOR != null) ExplorationRemix.LOGGER.info("Terrain Slabs compat off by config");
    }

    public static boolean on() {
        return on;
    }

    /** Whether Terrain Slabs is installed (and its slab map found), whatever the config says. */
    public static boolean present() {
        return SLAB_FOR != null;
    }

    /**
     * 0.36.1: Terrain Slabs' falling slab made of the given block, with the given properties (the nether gravel slab, as
     * its gravel slab is made of gravel); null without Terrain Slabs or where its falling slab is not found. Called as the
     * blocks are registered. Once made it is kept, whatever it turns out to be: it hands itself to Terrain Slabs' slab map
     * as it is made, so the block must be the one registered.
     */
    @Nullable
    public static Block fallingSlab(Block origin, BlockBehaviour.Properties properties) {
        if (FALLING_SLAB == null) return null;
        Block slab;
        try {
            slab = (Block) FALLING_SLAB.invokeExact(origin, properties);
        } catch (Throwable t) {
            ExplorationRemix.LOGGER.warn("Terrain Slabs' falling slab could not be made (a newer version?); the nether gravel slab is the mod's own", t);
            return null;
        }
        if (generatedProperty(slab) == NONE) {
            ExplorationRemix.LOGGER.warn("Terrain Slabs' falling slab has no generated mark (a newer version?): laid nether gravel slabs drop as slabs");
        }
        return slab;
    }

    /**
     * 0.36.1: gives Terrain Slabs the slab to lay on a block's steps (and to turn the slabs beside an ore of it into), if
     * the slab is one of its own kind ({@link #fallingSlab}) and the block has none yet. Called once the game has set up.
     */
    public static void mapSlab(Block block, Block slab) {
        if (ADD_MAPPING == null || SLAB_COPY == null || !SLAB_COPY.isInstance(slab)) return;
        try {
            // (its falling slab hands itself to the map as it is made, so the slab is there already)
            boolean added = (boolean) ADD_MAPPING.invokeExact(block, (SlabBlock) slab);
            Block mapped = slabFor(block);
            if (added || mapped == slab) ExplorationRemix.LOGGER.info("Terrain Slabs lays {} on {}'s steps", slab, block);
            else ExplorationRemix.LOGGER.warn("Terrain Slabs already lays another slab on {}'s steps: {}", block, mapped);
        } catch (Throwable t) {
            ExplorationRemix.LOGGER.warn("Terrain Slabs' slab map refused {} (a newer version?)", slab, t);
        }
    }

    /**
     * Nether gravel (0.34.6): a slab Terrain Slabs laid of gravel, on or under gravel that has just become nether gravel,
     * becomes the nether gravel slab (0.36.1; without it, the netherrack slab it lays round it), keeping its half, its
     * water and its mark, so no grey slab is left on the red gravel. Null for any other block, and without Terrain Slabs.
     */
    @Nullable
    public static BlockState offGravel(BlockState s) {
        if (SLAB_FOR == null || !(s.getBlock() instanceof SlabBlock) || s.getBlock() != slabFor(Blocks.GRAVEL) || !laid(s)) return null;
        Block to = slabFor(ERBlocks.NETHER_GRAVEL.get());
        if (to == null) to = slabFor(Blocks.NETHERRACK);
        return to == null ? null : to.withPropertiesOf(s);
    }

    /**
     * The "generated" mark Terrain Slabs puts on the slabs it lays, if this block is a slab it lays (its slab of some
     * block); null for any other block, and without Terrain Slabs.
     */
    @Nullable
    public static BooleanProperty laidMark(Block slab) {
        Object p = GENERATED.computeIfAbsent(slab, TerrainSlabsCompat::generatedProperty);
        return p == NONE || SLAB_COPY == null || !SLAB_COPY.isInstance(slab) ? null : (BooleanProperty) p;
    }

    /**
     * Before a block is written during world generation: false refuses the write. Refused: a slab Terrain Slabs lays in
     * place of powder snow, or of a fluid other than water (the Deep Gardens' crude oil).
     */
    public static boolean allow(WorldGenRegion region, BlockPos pos, BlockState state) {
        if (!on || !(state.getBlock() instanceof SlabBlock) || !laid(state) || BUSY.get()[0]) return true;
        if (!region.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) return true;
        return holds(region.getBlockState(pos));
    }

    /**
     * Whether Terrain Slabs may lay a slab in place of this block: not in powder snow, and not in a fluid a slab cannot
     * hold (every fluid but water, which it turns into a waterlogged slab).
     */
    static boolean holds(BlockState here) {
        if (here.is(Blocks.POWDER_SNOW)) return false;
        FluidState fluid = here.getFluidState();
        return fluid.isEmpty() || fluid.is(FluidTags.WATER);
    }

    /**
     * After a block was written during world generation: a slab Terrain Slabs laid on top of it (a bottom slab) or
     * under it (a top slab) becomes that block's slab, if it has one; a snow layer also covers the laid bottom slabs
     * beside it; a bottom slab Terrain Slabs has just laid takes the snow already lying beside it; and what grew on a
     * ceiling's block it has just made a top slab hangs from that slab or goes.
     *
     * @param writeRadius how many chunks from its centre the region may write to
     */
    public static void written(WorldGenRegion region, BlockPos pos, BlockState state, int writeRadius) {
        if (!on) return;
        boolean[] busy = BUSY.get();
        if (busy[0]) return;
        Block block = state.getBlock();
        if (block instanceof SlabBlock) {
            Direction on = laidOn(state);
            if (on == null) return;
            busy[0] = true;
            try {
                if (on == Direction.DOWN) snowFromBeside(region, pos, state);
                else hangingUnder(region, pos);
            } finally {
                busy[0] = false;
            }
            return;
        }
        boolean snow = state.is(Blocks.SNOW);
        // gravel the Nether's passes will make nether gravel: the slabs beside it follow nether gravel, which has a slab
        // of its own since 0.36.1 (without it, slabFor is null and they stay as they were)
        if (block == Blocks.GRAVEL && NetherGravel.becomes(region, pos)) block = ERBlocks.NETHER_GRAVEL.get();
        Block slab = slabFor(block);
        if (slab == null && !snow) return;
        busy[0] = true;
        try {
            if (slab != null) {
                follow(region, pos.above(), block, slab, SlabType.BOTTOM);
                follow(region, pos.below(), block, hanging(slab), SlabType.TOP);
            }
            if (snow) snowBeside(region, pos, state.getValue(SnowLayerBlock.LAYERS), writeRadius);
        } finally {
            busy[0] = false;
        }
    }

    /**
     * 0.43.2 (Taran: "Fix the floating plants and blue lichen."): Terrain Slabs has just put a top slab in place of the
     * lowest block of a ceiling's step, and what a chunk next door had already grown on that block hangs half a block
     * under it (features reach a few blocks over their chunk's edge, and each chunk's slabs are laid as it is made). The
     * lichen that lay on the block goes ({@link Footing}); a vine is set again from its top down, and Terrain Slabs raises
     * each block of it to meet the slab, as it does for those that grow after its slabs.
     */
    private static void hangingUnder(WorldGenRegion region, BlockPos slab) {
        Footing.settle(region, slab);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos().setWithOffset(slab, Direction.DOWN);
        for (; !region.isOutsideBuildHeight(at); at.move(Direction.DOWN)) {
            BlockState s = region.getBlockState(at);
            if (!(s.getBlock() instanceof GrowingPlantBlock)) return;
            region.setBlock(at, s, 2);
        }
    }

    /** Turns the laid slab of the given half at a position into the slab of the block now next to it. */
    private static void follow(WorldGenRegion region, BlockPos at, Block ground, @Nullable Block slab, SlabType half) {
        if (slab == null || region.isOutsideBuildHeight(at)) return;
        BlockState s = region.getBlockState(at);
        Block b = s.getBlock();
        if (b == slab || !(b instanceof SlabBlock) || s.getValue(SlabBlock.TYPE) != half || !laid(s)) return;
        // A grass slab lies on the dirt Terrain Slabs turned the grass under it into: that dirt is its own ground.
        if (half == SlabType.BOTTOM && duelBlock(b) == ground) return;
        region.setBlock(at, slab.withPropertiesOf(s), 2);
    }

    /**
     * A snow layer of the given depth was laid at a position: each laid bottom slab beside it, at its height (the slab
     * lies on the same ground as the snow) or one block lower (the slab is the step down from it), takes a layer too.
     */
    private static void snowBeside(WorldGenRegion region, BlockPos pos, int layers, int writeRadius) {
        if (CAN_ONTOP == null) return;
        ChunkPos center = region.getCenter();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(d);
            if (Math.abs(SectionPos.blockToSectionCoord(side.getX()) - center.x) > writeRadius
                    || Math.abs(SectionPos.blockToSectionCoord(side.getZ()) - center.z) > writeRadius) continue;
            for (int down = 0; down <= 1; down++) {
                BlockPos at = side.below(down);
                if (region.isOutsideBuildHeight(at)) continue;
                BlockState s = region.getBlockState(at);
                if (s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM && laid(s)) {
                    cover(region, at, s, down == 0 ? Math.max(1, layers - 4) : layers);
                }
            }
        }
    }

    /**
     * Terrain Slabs has just laid a bottom slab: if a snow layer already lies beside it, at its height or one block up
     * (a chunk next door can be decorated first, and its snow patches reach into this one before the slabs are laid),
     * the slab takes a layer too.
     */
    private static void snowFromBeside(WorldGenRegion region, BlockPos pos, BlockState slab) {
        if (CAN_ONTOP == null) return;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = pos.relative(d);
            if (!region.hasChunk(SectionPos.blockToSectionCoord(side.getX()), SectionPos.blockToSectionCoord(side.getZ()))) continue;
            for (int up = 0; up <= 1; up++) {
                BlockState s = region.getBlockState(side.above(up));
                if (s.is(Blocks.SNOW)) {
                    int layers = s.getValue(SnowLayerBlock.LAYERS);
                    cover(region, pos, slab, up == 0 ? Math.max(1, layers - 4) : layers);
                    return;
                }
            }
        }
    }

    /**
     * Lays a snow layer of the given depth on a laid bottom slab with open air over it, where Terrain Slabs lowers it
     * onto the slab (so none is left floating); a grass slab under it turns snowy. On the same ground as the snow beside
     * it the slab's snow is half a block thinner, so both tops meet. Snow laid here spreads no further.
     */
    private static void cover(WorldGenRegion region, BlockPos at, BlockState slab, int layers) {
        if (slab.hasProperty(BlockStateProperties.WATERLOGGED) && slab.getValue(BlockStateProperties.WATERLOGGED)) return;
        BlockPos over = at.above();
        if (region.isOutsideBuildHeight(over) || !region.getBlockState(over).isAir()) return;
        BlockState snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
        if (!canOntop(region, over, snow)) return;
        region.setBlock(over, snow, 2);
        if (slab.hasProperty(BlockStateProperties.SNOWY) && !slab.getValue(BlockStateProperties.SNOWY)) {
            region.setBlock(at, slab.setValue(BlockStateProperties.SNOWY, true), 2);
        }
    }

    /** Whether Terrain Slabs lowers this block onto the slab under the position as it is written. */
    private static boolean canOntop(BlockGetter level, BlockPos pos, BlockState state) {
        if (CAN_ONTOP == null) return false;
        try {
            return (boolean) CAN_ONTOP.invokeExact(level, pos, state);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * A dry bottom slab Terrain Slabs laid, which water washes out: Terrain Slabs lets water from a source beside it, or
     * from over it, break the slab and take its place. Water held in by one stays only while nothing makes it flow, so
     * the frozen caves freeze it ({@code FrozenWaterFeature}). False without Terrain Slabs.
     */
    public static boolean washable(BlockState s) {
        return s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                && !(s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED)) && laid(s);
    }

    /**
     * Where the block lies that a slab Terrain Slabs laid was laid on: under a bottom slab ({@link Direction#DOWN}), over a
     * top slab ({@link Direction#UP}). Null for any other block, for a slab a player placed, and without Terrain Slabs.
     */
    @Nullable
    public static Direction laidOn(BlockState s) {
        if (!(s.getBlock() instanceof SlabBlock) || !laid(s)) return null;
        return switch (s.getValue(SlabBlock.TYPE)) {
            case BOTTOM -> Direction.DOWN;
            case TOP -> Direction.UP;
            case DOUBLE -> null;
        };
    }

    /**
     * As {@link #laidOn}, for every slab of Terrain Slabs' own kinds, those it turned beside an ore and left without its mark
     * too: for what reads a cave's shape as it was before the slabs, while the world is made (nothing else lays one then).
     */
    @Nullable
    public static Direction stepOf(BlockState s) {
        if (!(s.getBlock() instanceof SlabBlock) || !(SLAB_COPY == null ? laid(s) : SLAB_COPY.isInstance(s.getBlock()))) return null;
        return switch (s.getValue(SlabBlock.TYPE)) {
            case BOTTOM -> Direction.DOWN;
            case TOP -> Direction.UP;
            case DOUBLE -> null;
        };
    }

    /** A slab Terrain Slabs laid while generating the world (its own "generated" mark). */
    static boolean laid(BlockState s) {
        Object p = GENERATED.computeIfAbsent(s.getBlock(), TerrainSlabsCompat::generatedProperty);
        return p != NONE && s.getValue((BooleanProperty) p);
    }

    private static Object generatedProperty(Block b) {
        if (!(b instanceof SlabBlock)) return NONE;
        for (Property<?> p : b.getStateDefinition().getProperties()) {
            if (p instanceof BooleanProperty bp && "generated".equals(p.getName())) return bp;
        }
        return NONE;
    }

    /** Terrain Slabs' slab for a block, or null. */
    @Nullable
    public static Block slabFor(Block block) {
        if (SLAB_FOR == null) return null;
        try {
            return (Block) SLAB_FOR.invokeExact(block);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The slab Terrain Slabs hangs from a ceiling of the block whose slab this is (a soil slab hangs as its copy). */
    @Nullable
    private static Block hanging(Block slab) {
        if (DUEL == null || DUEL_COPY == null || COPY_BLOCK == null || !DUEL.isInstance(slab)) return slab;
        try {
            return (Block) COPY_BLOCK.invoke(DUEL_COPY.invoke(slab));
        } catch (Throwable t) {
            return null;
        }
    }

    /** The block a soil slab lies on (dirt for a grass slab), or null for any other slab. */
    @Nullable
    private static Block duelBlock(Block slab) {
        if (DUEL == null || DUEL_BLOCK == null || !DUEL.isInstance(slab)) return null;
        try {
            return (Block) DUEL_BLOCK.invoke(slab);
        } catch (Throwable t) {
            return null;
        }
    }
}

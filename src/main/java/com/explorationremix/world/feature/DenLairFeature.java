package com.explorationremix.world.feature;

import com.explorationremix.block.BoneScrapsBlock;
import com.explorationremix.block.DenLitterBlock;
import com.explorationremix.block.HeapBlock;
import com.explorationremix.creature.MossbackDen;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The Mossback lairs at the den gates, the ways down from the Upper Caves to the Blue Reaches: on each gate's upper
 * landing a den ({@link MossbackDen}) on the floor ring round the passage's mouth, with its family of Mossbacks set
 * down on and round it (0.17.0, {@link MossbackDen#settleFamily}), and bones and scraps strewn over the floors within
 * 30 blocks of it (the landing, the ramp up and any of the pack's caves in reach).
 * <p>
 * Since 0.28.6 the den has a look of its own round it (Taran: "Can you improve the look of Mossback dens?", the card
 * picks in {@link DenLair}): the nest of moss bedding with a scoop for each lizard, its rim of heaped moss and the bone
 * heap beside it; the den's moss over the rock round it, floors, walls and ceilings, with its spore stalks glowing faint
 * green round the nest; claw marks on the rock near it and skins the lizards shed. A frost family's den (the ground
 * above it cold, {@link MossbackDen#coldAbove}) is all of frost moss, its glow light blue. The bone blocks that were set
 * into the landing floor are gone.
 * <p>
 * Runs in every chunk after the ways are opened (open_way), as band 1 is the Deep Blue Rift under every column, and
 * after every plant (top_layer_modification): the dressing goes into open air, and the nest clears small plants from
 * its floor. Where everything goes is planned by {@link DenLair} from the seed and the gate, so every chunk agrees on
 * it, and each chunk writes only inside itself: the den from the one chunk that holds its spots, everything else from
 * the chunk holding its column. The den goes down first and its family last, so the den finds the floor as it was and
 * the family the dressing round it.
 */
public final class DenLairFeature extends Feature<NoneFeatureConfiguration> {
    public DenLairFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ(), maxX = minX + 15, maxZ = minZ + 15;
        Plans plans = t.plans;
        int cellX = plans.cellOf(minX + 8), cellZ = plans.cellOf(minZ + 8);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int dcx = -1; dcx <= 1; dcx++)
            for (int dcz = -1; dcz <= 1; dcz++)
                for (Plans.Gate g : plans.denGates(cellX + dcx, cellZ + dcz)) {
                    if (!DenLair.mayReach(g, minX, minZ, maxX, maxZ)) continue;
                    DenLair lair = DenLair.of(t.seed, g, plans.ramp(g));
                    if (lair.spots.isEmpty()) continue;
                    int[] first = lair.spots.get(0);
                    boolean frost = MossbackDen.coldAbove(first[0], first[1]);
                    BlockPos den = null;
                    if (lair.denIn(cp.x, cp.z)) {
                        int[] at = lair.den((x, y, z) -> fits(level, x, y, z), (x, y, z) -> fitsAlone(level, x, y, z));
                        if (at != null) {
                            den = new BlockPos(at[0], at[1], at[2]);
                            level.setBlock(den, ERBlocks.MOSSBACK_DEN.get().defaultBlockState().setValue(MossbackDen.FROST, frost), 2);
                            any = true;
                        }
                    }
                    for (DenLair.Point s : lair.scraps)
                        if (inside(s.x(), s.z(), minX, minZ, maxX, maxZ)) any |= strew(level, lair, s, frost, pos);
                    any |= dress(level, lair, frost, den, minX, minZ, maxX, maxZ, pos);
                    // its family with it, so they are home before anyone comes (0.17.0), on the dressed floor
                    if (den != null) MossbackDen.settleFamily(level, den, ctx.random());
                }
        return any;
    }

    private static boolean inside(int x, int z, int minX, int minZ, int maxX, int maxZ) {
        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    /**
     * A scrap on the lowest floor of its column, from {@link DenLair#SCAN_BELOW} under the den's height up to no more
     * than {@link DenLair#REACH} from the lair's centre (and at most {@link DenLair#SCAN_ABOVE} up): open air over a
     * block with a sturdy top. The lowest, so a ledge high over the landing never takes the scrap from the landing's
     * own floor. Only into air, so it never takes a plant's place, and never in the passage's mouth.
     */
    private static boolean strew(WorldGenLevel level, DenLair lair, DenLair.Point s, boolean frost, BlockPos.MutableBlockPos pos) {
        double dx = s.x() + 0.5 - lair.centreX, dz = s.z() + 0.5 - lair.centreZ;
        double up = Math.sqrt(Math.max(0.0, DenLair.REACH * DenLair.REACH - dx * dx - dz * dz));
        int top = Math.min(level.getMaxBuildHeight() - 1, lair.floorY + Math.min(DenLair.SCAN_ABOVE, (int) Math.floor(up)));
        int bottom = Math.max(level.getMinBuildHeight() + 1, lair.floorY - DenLair.SCAN_BELOW);
        for (int y = bottom; y <= top; y++) {
            pos.set(s.x(), y, s.z());
            BlockState here = level.getBlockState(pos);
            if (!here.getCollisionShape(level, pos).isEmpty()) continue;
            pos.setY(y - 1);
            BlockState below = level.getBlockState(pos);
            if (!below.isFaceSturdy(level, pos, Direction.UP) || !below.getFluidState().isEmpty()) continue;
            // the lowest floor up the column: strewn here or not at all
            if (!here.isAir() || !here.getFluidState().isEmpty() || lair.mouth(s.x(), y, s.z())) return false;
            BlockState scrap = ERBlocks.BONE_SCRAPS.get().defaultBlockState()
                    .setValue(BoneScrapsBlock.LOOK, BoneScrapsBlock.forFamily(s.look(), frost)).setValue(BoneScrapsBlock.FACING, Direction.from2DDataValue(s.turn()));
            level.setBlock(pos.set(s.x(), y, s.z()), scrap, 2);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the look
    /**
     * The den's look in this chunk's columns within {@link DenLair#MOSS_R} of its centre, in three passes: the den's
     * moss over the rock where it meets the air; then the landing floor's nest, rim, bone heap and skins; then the moss
     * carpets and spore stalks on every open floor, and the claw marks on the walls. Rock is only ever the overworld's
     * plain stones (never the bands' stone, an ore or the pack's other stones), and everything else goes into open air,
     * but for the nest, which clears small plants from its own floor. {@code den} is the den when this chunk has just
     * laid it (else null), whose two by two the nest keeps clear for its lizard.
     */
    private static boolean dress(WorldGenLevel level, DenLair lair, boolean frost, BlockPos den, int minX, int minZ, int maxX, int maxZ,
                                 BlockPos.MutableBlockPos pos) {
        int r = (int) Math.ceil(DenLair.MOSS_R) + 1;
        int cx = (int) Math.floor(lair.centreX), cz = (int) Math.floor(lair.centreZ);
        int x0 = Math.max(minX, cx - r), x1 = Math.min(maxX, cx + r), z0 = Math.max(minZ, cz - r), z1 = Math.min(maxZ, cz + r);
        if (x0 > x1 || z0 > z1) return false;
        int yLo = Math.max(level.getMinBuildHeight() + 1, lair.floorY - DenLair.MOSS_BELOW - 1);
        int yHi = Math.min(level.getMaxBuildHeight() - 2, lair.floorY + DenLair.MOSS_ABOVE + 1);
        BlockState moss = frost ? ERBlocks.FROST_MOSS.get().defaultBlockState() : Blocks.MOSS_BLOCK.defaultBlockState();
        BlockState carpet = frost ? ERBlocks.FROST_MOSS_CARPET.get().defaultBlockState() : Blocks.MOSS_CARPET.defaultBlockState();
        BlockState stalks = (frost ? ERBlocks.FROST_SPORE_STALKS : ERBlocks.SPORE_STALKS).get().defaultBlockState();
        Block heapMoss = (frost ? ERBlocks.FROST_MOSS_HEAP : ERBlocks.MOSS_HEAP).get();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        boolean any = false;

        // 1. the den's moss over the rock where it meets the air: floors, walls and ceilings
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = yLo; y <= yHi; y++) {
                    if (!lair.mossy(x, y, z)) continue;
                    BlockState s = level.getBlockState(pos.set(x, y, z));
                    if (!s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.FEATURES_CANNOT_REPLACE) || !bare(level, pos, q)) continue;
                    level.setBlock(pos, moss, 2);
                    any = true;
                }

        // 2. the landing floor's nest: its bedding, its rim, the bone heap beside it, and the shed skins
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int heap = lair.heap(x, z), rim = lair.rim(x, z), bed = lair.bedding(x, z);
                if (den != null && x - den.getX() >= 0 && x - den.getX() <= 1 && z - den.getZ() >= 0 && z - den.getZ() <= 1) {
                    // a den that had to go to a spot off the nest's middle keeps its lizard's two by two: a scoop of its own
                    heap = 0;
                    rim = 0;
                    bed = 2;
                }
                DenLair.Point skin = lair.skin(x, z);
                if (heap == 0 && rim == 0 && bed < 0 && skin == null) continue;
                int y = landing(level, lair, x, z, pos, q);
                if (y == Integer.MIN_VALUE || lair.mouth(x, y, z)) continue;
                Direction turn = Direction.from2DDataValue(lair.turn(x, z));
                BlockState put;
                if (heap > 0) put = ERBlocks.BONE_PILE.get().defaultBlockState().setValue(HeapBlock.LAYERS, heap);
                else if (rim > 0) put = heapMoss.defaultBlockState().setValue(HeapBlock.LAYERS, rim);
                else if (skin != null) put = ERBlocks.SHED_SKIN.get().defaultBlockState().setValue(DenLitterBlock.Skin.LOOK, skin.look())
                        .setValue(DenLitterBlock.FACING, Direction.from2DDataValue(skin.turn()));
                else put = ERBlocks.MOSSBACK_NEST.get().defaultBlockState()
                        .setValue(DenLitterBlock.Nest.LOOK, bed + (frost ? DenLitterBlock.Nest.FROST : 0)).setValue(DenLitterBlock.FACING, turn);
                level.setBlock(pos.set(x, y, z), put, 2);
                any = true;
            }

        // 3. the moss's carpets and spore stalks on every open floor round the nest, and the claw marks on the rock
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = yLo + 1; y <= yHi; y++) {
                    BlockState here = level.getBlockState(pos.set(x, y, z));
                    if (!here.isAir()) continue;
                    if (lair.marks(x, y, z) && scratch(level, lair, x, y, z, pos, q)) {
                        any = true;
                        continue;
                    }
                    q.set(x, y - 1, z);
                    BlockState below = level.getBlockState(q);
                    if (!below.isFaceSturdy(level, q, Direction.UP) || !below.getFluidState().isEmpty() || lair.mouth(x, y, z)) continue;
                    if (lair.stalk(x, y, z)) {
                        level.setBlock(pos, stalks, 2);
                        any = true;
                    } else if (lair.carpet(x, y, z) && (!below.is(moss.getBlock()) || lair.draw(x, y, z, 9) < 0.3)) {
                        // over the bare floor (the bands' stone, the pack's stones), and now and then over the moss itself
                        level.setBlock(pos, carpet, 2);
                        any = true;
                    }
                }
        return any;
    }

    /** Whether the block at {@code p} meets open air on any side (read across the chunk's edge, never written). */
    private static boolean bare(WorldGenLevel level, BlockPos p, BlockPos.MutableBlockPos q) {
        for (Direction d : Direction.values())
            if (level.getBlockState(q.setWithOffset(p, d)).isAir()) return true;
        return false;
    }

    /**
     * The landing floor of column (x, z) for the nest: the lowest block from {@link DenLair#DEN_DOWN} under the den's
     * height to {@link DenLair#DEN_UP} over it that is open (air, or a small plant the nest clears) over a sturdy floor
     * that is no liquid. {@link Integer#MIN_VALUE} when there is none.
     */
    private static int landing(WorldGenLevel level, DenLair lair, int x, int z, BlockPos.MutableBlockPos pos, BlockPos.MutableBlockPos q) {
        for (int y = lair.floorY - DenLair.DEN_DOWN; y <= lair.floorY + DenLair.DEN_UP; y++) {
            q.set(x, y - 1, z);
            BlockState below = level.getBlockState(q);
            if (!below.isFaceSturdy(level, q, Direction.UP) || !below.getFluidState().isEmpty()) continue;
            if (clearable(level, pos.set(x, y, z))) return y;
        }
        return Integer.MIN_VALUE;
    }

    /**
     * Whether the nest may lie in block {@code p}: air, or a plant of one block that it clears (never half of a tall
     * plant, nor one with more of itself above), with no liquid.
     */
    private static boolean clearable(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir()) return true;
        if (!s.getFluidState().isEmpty() || s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) || s.hasBlockEntity()) return false;
        if (!(s.canBeReplaced() || s.getBlock() instanceof BushBlock)) return false;
        return !level.getBlockState(p.above()).is(s.getBlock());
    }

    /**
     * Claw marks in the open block (x, y, z), on the first wall beside it (in an order of its own) that is bare plain
     * stone or the bands' stone with a sturdy face towards it. False when it has no such wall.
     */
    private static boolean scratch(WorldGenLevel level, DenLair lair, int x, int y, int z, BlockPos.MutableBlockPos pos,
                                   BlockPos.MutableBlockPos q) {
        int start = (int) (lair.draw(x, y, z, 10) * 4);
        for (int i = 0; i < 4; i++) {
            Direction d = Direction.from2DDataValue((start + i) & 3);
            q.set(x + d.getStepX(), y, z + d.getStepZ());
            BlockState wall = level.getBlockState(q);
            if (!(wall.is(BlockTags.BASE_STONE_OVERWORLD) || wall.is(ERBlocks.BAND_STONE.get()))) continue;
            if (!wall.isFaceSturdy(level, q, d.getOpposite())) continue;
            level.setBlock(pos.set(x, y, z), ERBlocks.CLAW_MARKS.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(d), true), 2);
            return true;
        }
        return false;
    }

    /**
     * Open floor for a lizard (0.6.0's dens' test): solid ground under 2 x 2 cells, which hold at most a carpet or small
     * plant, and two blocks open above them. The den block goes at the low corner.
     */
    private static boolean fits(WorldGenLevel level, int x0, int y0, int z0) {
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++)
                if (!cellFits(level, q, x0 + dx, y0, z0 + dz, dx == 0 && dz == 0)) return false;
        return true;
    }

    /** The den block's own cell alone, for a landing with no 2 x 2 of open floor on its ring. */
    private static boolean fitsAlone(WorldGenLevel level, int x, int y, int z) {
        return cellFits(level, new BlockPos.MutableBlockPos(), x, y, z, true);
    }

    private static boolean cellFits(WorldGenLevel level, BlockPos.MutableBlockPos q, int x, int y, int z, boolean denCell) {
        q.set(x, y - 1, z);
        if (!level.getBlockState(q).isFaceSturdy(level, q, Direction.UP)) return false;
        q.set(x, y, z);
        BlockState s = level.getBlockState(q);
        // open, or the thin dressing a neighbouring chunk may already have laid round the den (its moss carpets)
        boolean thin = s.isAir() || s.canBeReplaced() || s.is(Blocks.MOSS_CARPET) || s.is(ERBlocks.FROST_MOSS_CARPET.get());
        if (!thin || !s.getFluidState().isEmpty()) return false;
        // nothing the lizard's box would catch on (thick snow), and no tall plant whose top would be left floating
        if (s.getCollisionShape(level, q).max(Direction.Axis.Y) > 0.1) return false;
        if (denCell && s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return false;
        for (int dy = 1; dy <= 2; dy++) {
            q.set(x, y + dy, z);
            BlockState above = level.getBlockState(q);
            if (!above.getCollisionShape(level, q).isEmpty() || !above.getFluidState().isEmpty()) return false;
        }
        return true;
    }
}

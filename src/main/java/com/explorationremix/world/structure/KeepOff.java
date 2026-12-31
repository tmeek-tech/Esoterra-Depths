package com.explorationremix.world.structure;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.RoughColumns;
import com.explorationremix.world.terrain.RimGap;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.ScatteredFeaturePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.IglooPieces;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinPieces;
import net.minecraft.world.level.levelgen.structure.structures.ShipwreckPieces;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.function.Function;

/**
 * Keeps what people built off the ways into the caves (0.45.9, Taran: "Can you build all three of those cave entrance ideas please?",
 * the third of them: village houses and ruins stop a few blocks short of an opening, {@link RimGap}). The game sets buildings down by the land's
 * height at a corner or two, so a house could hang over a sinkhole's rim and a street run into it.
 * <ul>
 *     <li><b>Villages</b>, outposts and whatever else is put together from pieces on the ground: the room their pieces may take has holes
 *     where openings lie ({@link #room}), so a house or street that would come too near is refused as one that runs into another
 *     house is, and another is tried in its place.</li>
 *     <li><b>Buildings that stand alone</b> (huts, temples, igloos, portals, mansions): one that would come too near is built a few
 *     chunks aside, or not at all where no ground is clear there either ({@link #settle}).</li>
 *     <li>The mod's own <b>ruins</b> and their roads look for themselves ({@link RuinProbe#opening}).</li>
 * </ul>
 * What lies under the ground goes on as it was: a mine or a stronghold that a sinkhole cuts into is a find.
 */
public final class KeepOff {
    private KeepOff() {}

    /** How far a village's first piece may step aside for clear ground. */
    private static final int STEP = 32;
    /** How many chunks a building that stands alone may be moved. */
    private static final int ASIDE = 3;

    /** Set on a thread while a dev scan works out what would stand there without all this ({@code /depths land buildings}). */
    public static final ThreadLocal<Boolean> IDLE = ThreadLocal.withInitial(() -> false);

    /** The shapes a generator's caves follow, or null where they are not the deep world's. */
    @Nullable
    private static UpperShapes shapes(ChunkGenerator g) {
        return !IDLE.get() && DeepWorld.installed() && g instanceof NoiseBasedChunkGenerator n && DeepWorld.isDeepGenerator(n) && DeepWorld.oracle() != null ? DeepWorld.shapes() : null;
    }

    /**
     * The room left to a village's pieces, {@code free}, less the ground at and round every opening in it. The village's {@code first} piece is set
     * down before the others look for room, so where that came too near an opening itself it steps aside.
     */
    public static VoxelShape room(ChunkGenerator g, RandomState noise, LevelHeightAccessor heights, PoolElementStructurePiece first, VoxelShape free) {
        UpperShapes sh = shapes(g);
        // (another mod may keep that room in a shape of its own kind, which can't be cut; and only what stands on the ground: a city deep down may
        // well lie under a sinkhole)
        if (sh == null || RoughColumns.noOpenings() || free.isEmpty() || !free.getClass().getName().startsWith("net.minecraft.") || !onGround(sh, first)) return free;
        AABB all = free.bounds();
        BoundingBox b = first.getBoundingBox();
        int[] to = clearGround(sh, b);
        if (to != null) {
            int x = (b.minX() + b.maxX()) / 2, z = (b.minZ() + b.maxZ()) / 2;
            int rise = g.getFirstFreeHeight(x + to[0], z + to[1], Heightmap.Types.WORLD_SURFACE_WG, heights, noise)
                    - g.getFirstFreeHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, heights, noise);
            first.move(to[0], rise, to[1]);
            free = Shapes.join(Shapes.create(all), Shapes.create(AABB.of(first.getBoundingBox())), BooleanOp.ONLY_FIRST);
        }
        for (int[] o : RimGap.openings(sh::openingOut, Mth.floor(all.minX), Mth.floor(all.minZ), Mth.ceil(all.maxX), Mth.ceil(all.maxZ)))
            free = Shapes.joinUnoptimized(free, Shapes.create(new AABB(o[0], all.minY - 1, o[1], o[2], all.maxY + 1, o[3])), BooleanOp.ONLY_FIRST);
        return free;
    }

    /** How far a box has to move to the nearest ground clear of openings, or null where it lies on such ground or there is none in reach. */
    @Nullable
    private static int[] clearGround(UpperShapes sh, BoundingBox b) {
        if (RimGap.clear(sh::openingOut, b.minX(), b.minZ(), b.maxX(), b.maxZ())) return null;
        for (int out = 4; out <= STEP; out += 4) {
            for (int k = 0; k < 16; k++) {
                int dx = Math.round(out * Mth.cos(k * Mth.PI / 8)), dz = Math.round(out * Mth.sin(k * Mth.PI / 8));
                if (RimGap.clear(sh::openingOut, b.minX() + dx, b.minZ() + dz, b.maxX() + dx, b.maxZ() + dz)) return new int[]{dx, dz};
            }
        }
        return null;
    }

    /** Whether a piece of a building stands on the ground. */
    public static boolean onGround(UpperShapes sh, StructurePiece piece) {
        BoundingBox b = piece.getBoundingBox();
        return heightLater(piece) || b.maxY() >= sh.landLevel(b.getCenter().getX(), b.getCenter().getZ()) - 2;
    }

    /**
     * Whether a piece learns its height only once it is built, as temples, huts, igloos and what lies on the sea's floor do. It stands on the ground,
     * but until then its box lies wherever the game first put it, and after that at its own height: a rule that went by it would hold for the
     * chunks made before and not for the ones made after.
     */
    public static boolean heightLater(StructurePiece piece) {
        return piece instanceof ScatteredFeaturePiece || piece instanceof IglooPieces.IglooPiece || piece instanceof ShipwreckPieces.ShipwreckPiece
                || piece instanceof OceanRuinPieces.OceanRuinPiece;
    }

    /** Whether a piece of a building stands on the ground and comes too near an opening. */
    private static boolean crowds(UpperShapes sh, StructurePiece piece) {
        BoundingBox b = piece.getBoundingBox();
        return onGround(sh, piece) && !RimGap.clear(sh::openingOut, b.minX(), b.minZ(), b.maxX(), b.maxZ());
    }

    /**
     * What is built where the game would build {@code start}. A building that stands on the ground by itself and came too near an
     * opening is built as it would be up to {@link #ASIDE} chunks aside, or not at all where no ground is clear there either. A
     * village still too near one was put together by some mod in a way that never asked for its {@link #room}: it goes without
     * those of its pieces. Whatever else such a mod puts together (a tower, a dungeon's gate) is left whole.
     *
     * @param from what the building is worked out from, for the chunk it starts in
     */
    public static StructureStart settle(Structure structure, StructureStart start, Function<ChunkPos, Structure.GenerationContext> from) {
        // (the game counts strongholds among the surface's buildings)
        if (!start.isValid() || structure.step() != GenerationStep.Decoration.SURFACE_STRUCTURES || structure instanceof RuinPocketStructure
                || structure instanceof StrongholdStructure) return start;
        ChunkPos at = start.getChunkPos();
        Structure.GenerationContext here = from.apply(at);
        UpperShapes sh = shapes(here.chunkGenerator());
        if (sh == null || RoughColumns.noOpenings() || start.getPieces().stream().noneMatch(p -> crowds(sh, p))) return start;
        if (start.getPieces().get(0) instanceof PoolElementStructurePiece first) {
            if (!here.registryAccess().registryOrThrow(Registries.STRUCTURE).wrapAsHolder(structure).is(StructureTags.VILLAGE)) return start;
            return new StructureStart(structure, at, start.getReferences(), new PiecesContainer(start.getPieces().stream().filter(p -> p == first || !crowds(sh, p)).toList()));
        }
        for (int out = 1; out <= ASIDE; out++) {
            for (int k = 0; k < 8; k++) {
                ChunkPos to = new ChunkPos(at.x + out * Math.round(Mth.cos(k * Mth.PI / 4)), at.z + out * Math.round(Mth.sin(k * Mth.PI / 4)));
                Optional<Structure.GenerationStub> stub = structure.findValidGenerationPoint(from.apply(to));
                if (stub.isEmpty()) continue;
                StructureStart moved = new StructureStart(structure, at, start.getReferences(), stub.get().getPiecesBuilder().build());
                if (!moved.isValid() || moved.getPieces().stream().anyMatch(p -> crowds(sh, p))) continue;
                // the game looks for a chunk's buildings among those that start within 8 chunks of it
                BoundingBox b = moved.getBoundingBox();
                if (b.minX() >= at.getMinBlockX() - 128 && b.maxX() <= at.getMaxBlockX() + 128 && b.minZ() >= at.getMinBlockZ() - 128 && b.maxZ() <= at.getMaxBlockZ() + 128)
                    return moved;
            }
        }
        return StructureStart.INVALID_START;
    }
}

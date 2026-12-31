package com.explorationremix.world.structure;

import com.explorationremix.config.ERConfig;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.density.GroundBeard;
import com.explorationremix.world.gen.RoughColumns;
import com.explorationremix.world.terrain.BuildingGround;
import com.explorationremix.world.terrain.UpperShapes;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Villages, outposts and whatever else is put together from pieces on the ground stand in the land, not on mounds of their own (0.49.4,
 * {@link BuildingGround}). Three things of the game's are done otherwise for them, in the deepened overworld only:
 * <ul>
 *     <li><b>The ground.</b> The game leaves them out where it heaps rock up under its structures, and a chunk's noise gets the ground round
 *     them from a table instead ({@link GroundBeard}). The land's own ground, plants and biome come with it, as they follow the noise.</li>
 *     <li><b>Their heights</b>, once a start's pieces are chosen ({@link #settle}): a house whose door lies in a cleft or on a crag goes up or
 *     down with its plot, and the lamps, trees and haystacks along the streets stand on the ground as it will be.</li>
 *     <li><b>How far they are felt</b>: a chunk is told of the buildings whose slopes reach it, not only of those within 12 blocks
 *     ({@link #reach}).</li>
 * </ul>
 */
public final class BuildingLand {
    private BuildingLand() {}

    /** A structure's start, which keeps the ground worked out for it. */
    public interface Holder {
        @Nullable
        BuildingGround er$ground();

        void er$ground(BuildingGround ground);
    }

    /** For a start whose ground is the game's to shape. */
    private static final BuildingGround NOT_OURS = new BuildingGround(0, List.of(), (x, z) -> 0, 0);
    /** How far round its pieces the game looks for the chunks a structure shapes the ground of. */
    private static final int GAMES_REACH = Beardifier.BEARD_KERNEL_RADIUS;
    /** The farthest a chunk may lie from one that starts a structure to be told of it, in blocks. */
    private static final int SEEN = 128;

    /** The shapes that know the land a generator makes, null where the land is not ours to move. */
    @Nullable
    private static UpperShapes shapes(ChunkGenerator g) {
        if (!DeepWorld.installed() || !DeepWorld.isDeepGenerator(g) || !ERConfig.INSTANCE.surfaceBuildingSlopes.get()) return null;
        UpperShapes sh = DeepWorld.shapes();
        return sh != null && sh.merging() ? sh : null;
    }

    /** Whether a structure is of the kind that stands on the ground and has the game shape it. */
    private static boolean kind(Structure s) {
        return s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES
                && (s.terrainAdaptation() == TerrainAdjustment.BEARD_THIN || s.terrainAdaptation() == TerrainAdjustment.BEARD_BOX);
    }

    private static BuildingGround.Land land(UpperShapes sh) { return RoughColumns.noOpenings() ? RoughColumns::ground : sh::groundTop; }

    /** What a start is put together from, or null where that is not all pieces of the game's own kind. */
    @Nullable
    private static List<BuildingGround.Piece> pieces(StructureStart start) {
        List<BuildingGround.Piece> all = new ArrayList<>();
        for (StructurePiece piece : start.getPieces()) {
            if (!(piece instanceof PoolElementStructurePiece p)) return null;
            BoundingBox b = p.getBoundingBox();
            // the first place a piece is joined at is where it was put on to the one before it; the first piece of all was put on to none
            JigsawJunction to = all.isEmpty() || p.getJunctions().isEmpty() ? null : p.getJunctions().get(0);
            all.add(new BuildingGround.Piece(b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ(), b.minY() + p.getGroundLevelDelta(),
                    p.getElement().getProjection() == StructureTemplatePool.Projection.RIGID, to != null && to.getDestProjection() == StructureTemplatePool.Projection.RIGID,
                    to == null ? 0 : to.getSourceX(), to == null ? 0 : to.getSourceZ()));
        }
        return all;
    }

    /** The ground round what a start builds, null where that is the game's to shape. Worked out once for each. */
    @Nullable
    private static BuildingGround ground(StructureStart start, UpperShapes sh) {
        if (!start.isValid() || !kind(start.getStructure())) return null;
        Holder h = (Holder) (Object) start;
        BuildingGround g = h.er$ground();
        if (g == null) {
            List<BuildingGround.Piece> pieces = KeepOff.onGround(sh, start.getPieces().get(0)) ? pieces(start) : null;
            h.er$ground(g = pieces == null ? NOT_OURS : ground(start, sh, BuildingGround.built(pieces, land(sh), sh.overhead.seaLevel())));
        }
        return g == NOT_OURS ? null : g;
    }

    private static BuildingGround ground(StructureStart start, UpperShapes sh, List<BuildingGround.Built> built) {
        List<BuildingGround.Pad> pads = built.stream().flatMap(b -> b.pads().stream()).toList();
        if (pads.isEmpty()) return NOT_OURS;
        // no slope runs on to where a chunk no longer knows of it
        ChunkPos at = start.getChunkPos();
        int far = 0;
        for (BuildingGround.Pad p : pads)
            far = Math.max(far, Math.max(Math.max(at.getMinBlockX() - p.x0(), p.x1() - at.getMaxBlockX()), Math.max(at.getMinBlockZ() - p.z0(), p.z1() - at.getMaxBlockZ())));
        return new BuildingGround(sh.seed, pads, land(sh), Math.max(BuildingGround.YARD, SEEN - 1 - BuildingGround.YARD - far));
    }

    /** How far the land is moved for each house of a building ({@link BuildingGround#moved}), nothing where its ground is the game's to shape. */
    public static List<double[]> moved(StructureStart start, ChunkGenerator generator) {
        UpperShapes sh = shapes(generator);
        BuildingGround g = sh == null ? null : ground(start, sh);
        return g == null ? List.of() : g.moved();
    }

    /**
     * How the land lies round what a start builds, for those who show the land without a chunk (world.gen.FarBuildings, 0.50.8). Null where its
     * ground is the game's to shape.
     */
    @Nullable
    public static Slopes slopes(StructureStart start, ChunkGenerator generator) {
        UpperShapes sh = shapes(generator);
        BuildingGround g = sh == null ? null : ground(start, sh);
        return g == null ? null : new Slopes(g, sh);
    }

    /** The land round a building, as it was moved for it. */
    public record Slopes(BuildingGround ground, UpperShapes shapes) {
        /** Where the land's first free block is right by a building, level with its foot; {@link Integer#MIN_VALUE} off its yard. */
        public int foot(int x, int z) {
            BuildingGround.Pad pad = ground.on(x, z);
            return pad == null ? Integer.MIN_VALUE : pad.foot();
        }

        /** Whether the land may be moved at a column. */
        public boolean near(int x, int z) { return ground.near(x, z); }

        /** How far up the land's end is moved at a column, down where that is negative. */
        public double moved(int x, int z) {
            double own = land(shapes).top(x, z);
            return own != own ? 0 : top(List.of(ground), shapes, x, z) - own;
        }
    }

    /** What is built where the game would build {@code start}: the same, each part of it at the height that suits its plot. */
    public static StructureStart settle(StructureStart start, ChunkGenerator generator) {
        if (!start.isValid() || !kind(start.getStructure()) || KeepOff.IDLE.get()) return start;
        UpperShapes sh = shapes(generator);
        List<BuildingGround.Piece> pieces = sh == null || !KeepOff.onGround(sh, start.getPieces().get(0)) ? null : pieces(start);
        if (pieces == null) return start;
        List<BuildingGround.Built> built = new ArrayList<>(BuildingGround.built(pieces, land(sh), sh.overhead.seaLevel()));
        // a house on the face of a cliff is left out, but not what all the others were put on to
        List<StructurePiece> left = new ArrayList<>(start.getPieces());
        built.removeIf(b -> {
            if (b.pieces().contains(0) || !b.sheer(land(sh), sh.overhead.seaLevel())) return false;
            for (int k : b.pieces()) left.remove(start.getPieces().get(k));
            return true;
        });
        int[] up = BuildingGround.heights(built, land(sh), sh.overhead.seaLevel());
        for (int i = 0; i < up.length; i++) raise(start, built.get(i), up[i]);
        // worked out from where the pieces are now, as it is again when the start is read back from the disk
        StructureStart to = with(start, left);
        BuildingGround g = ground(to, sh);
        if (g == null) return to;
        for (BuildingGround.Built b : built) {
            // what is small stands on the ground as it comes
            BuildingGround.Piece p = pieces.get(b.pieces().get(0));
            if (!b.pads().isEmpty() || p.held()) continue;
            double y = top(List.of(g), sh, (p.x0() + p.x1()) / 2, (p.z0() + p.z1()) / 2);
            if (y == y) raise(start, b, Math.max(BuildingGround.free(y), sh.overhead.seaLevel()) - p.foot());
        }
        // (a start remembers its box)
        to = with(start, left);
        ((Holder) (Object) to).er$ground(g);
        return to;
    }

    private static void raise(StructureStart start, BuildingGround.Built built, int up) {
        if (up != 0) for (int k : built.pieces()) start.getPieces().get(k).move(0, up, 0);
    }

    private static StructureStart with(StructureStart start, List<StructurePiece> pieces) {
        return new StructureStart(start.getStructure(), start.getChunkPos(), start.getReferences(), new PiecesContainer(pieces));
    }

    /** From how near an opening into the caves on the land is left as it is, and from how far out it may be moved in full. */
    private static final double RIM = 1, CLEAR = 6;

    /** Where the ground ends at a column with these buildings on the land. No ground is heaped up over an opening. */
    private static double top(List<BuildingGround> all, UpperShapes sh, int x, int z) {
        return BuildingGround.top(all, land(sh), (px, pz) -> RoughColumns.noOpenings() ? 1 : UpperShapes.smooth((sh.openingOut(px, pz) - RIM) / (CLEAR - RIM)), sh.overhead.seaLevel(), x, z);
    }

    /** How deep the rock lies at least under ground that was cut into and under a building, whatever cave ran there; and how far into the land's own that heaped up goes. */
    private static final int FLOOR = 5, INTO = 3;

    /**
     * What the structures do to a chunk's ground: as the game has it, but for the buildings that stand in the land, whose ground comes from a
     * table. Null where no such building is near.
     */
    @Nullable
    public static Beardifier beard(ChunkGenerator generator, StructureManager structures, ChunkPos at) {
        UpperShapes sh = shapes(generator);
        if (sh == null) return null;
        List<BuildingGround> all = new ArrayList<>();
        for (StructureStart s : structures.startsForStructure(at, BuildingLand::kind)) {
            BuildingGround g = ground(s, sh);
            if (g != null) all.add(g);
        }
        if (all.isEmpty()) return null;
        int x0 = at.getMinBlockX(), z0 = at.getMinBlockZ();
        GroundBeard beard = new GroundBeard(Beardifier.forStructuresInChunk(new Others(structures, sh), at), x0, z0);
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            BuildingGround.Pad pad = null;
            for (BuildingGround g : all) if (pad == null) pad = g.on(x, z);
            double own = sh.groundTop(x, z);
            if (pad == null && own != own) continue;
            int land = own == own ? BuildingGround.free(own) : pad.foot(), top = pad != null ? pad.foot() : BuildingGround.free(top(all, sh, x, z));
            if (pad == null && top == land) continue;
            // under a roof everything goes that the building needs room for, beside it only what the slope cuts off
            beard.set(x, z, land, top, top > land ? Math.min(land - INTO, top - FLOOR) : top - FLOOR, pad != null ? Math.max(land, pad.roof() + 1) : land, sh.overhead.seaLevel());
        }
        return beard;
    }

    /** The structures whose ground is left to the game. */
    private static final class Others extends StructureManager {
        private final StructureManager all;
        private final UpperShapes shapes;

        Others(StructureManager all, UpperShapes shapes) {
            super(null, null, null);
            this.all = all;
            this.shapes = shapes;
        }

        @Override
        public List<StructureStart> startsForStructure(ChunkPos at, Predicate<Structure> which) {
            return all.startsForStructure(at, which).stream().filter(s -> ground(s, shapes) == null).toList();
        }
    }

    /** Tells a chunk of the buildings near enough that their slopes may reach it: the game only names those within 12 blocks. */
    public static void reach(WorldGenLevel level, StructureManager structures, ChunkAccess chunk, ChunkGenerator generator) {
        if (shapes(generator) == null) return;
        ChunkPos at = chunk.getPos();
        int x0 = at.getMinBlockX(), z0 = at.getMinBlockZ(), more = BuildingGround.FAR - GAMES_REACH;
        for (int x = at.x - SEEN / 16; x <= at.x + SEEN / 16; x++) for (int z = at.z - SEEN / 16; z <= at.z + SEEN / 16; z++) {
            for (StructureStart s : level.getChunk(x, z).getAllStarts().values()) {
                if (!s.isValid() || !kind(s.getStructure())) continue;
                BoundingBox b = s.getBoundingBox();
                if (!b.intersects(x0, z0, x0 + 15, z0 + 15) && b.intersects(x0 - more, z0 - more, x0 + 15 + more, z0 + 15 + more))
                    structures.addReferenceForStructure(SectionPos.bottomOf(chunk), s.getStructure(), ChunkPos.asLong(x, z), chunk);
            }
        }
    }

    /**
     * Whether something is built on the ground anywhere from (x0, z0) to (x1, z1), a street counted too: the land's boulders and the like are laid
     * before the houses come, and stood in their streets and before their doors.
     */
    public static boolean taken(WorldGenLevel level, int x0, int z0, int x1, int z1) {
        UpperShapes sh = DeepWorld.installed() ? DeepWorld.shapes() : null;
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
            // (a chunk next door may know of a start that lies too far off for the one being made to look at)
            ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.STRUCTURE_REFERENCES, false);
            if (chunk == null) continue;
            for (Map.Entry<Structure, LongSet> e : chunk.getAllReferences().entrySet()) {
                if (e.getKey().step() != GenerationStep.Decoration.SURFACE_STRUCTURES) continue;
                for (long from : e.getValue()) {
                    ChunkAccess start = level.getChunk(ChunkPos.getX(from), ChunkPos.getZ(from), ChunkStatus.STRUCTURE_STARTS, false);
                    StructureStart s = start == null ? null : start.getStartForStructure(e.getKey());
                    if (s == null || !s.isValid()) continue;
                    for (StructurePiece p : s.getPieces())
                        if (p.getBoundingBox().intersects(x0, z0, x1, z1) && (sh == null || KeepOff.onGround(sh, p))) return true;
                }
            }
        }
        return false;
    }
}

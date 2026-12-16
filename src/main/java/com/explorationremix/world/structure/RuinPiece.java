package com.explorationremix.world.structure;

import com.explorationremix.registry.ERStructures;
import com.explorationremix.world.terrain.RuinShapes;
import com.explorationremix.world.terrain.SurfaceRuins;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;


/**
 * One ruin of a surface ruins' pocket, one path between two, or one piece of a road between towns ({@link SurfaceRuins.Site}). It keeps only what planned it
 * (its kind, seed, turn, flags, look, footprint and base); its blocks are drawn again from those
 * ({@link RuinShapes#design}) and laid by {@link RuinWriter}, a chunk at a time.
 */
public final class RuinPiece extends StructurePiece {
    private final SurfaceRuins.Site site;

    public RuinPiece(SurfaceRuins.Site site) {
        super(ERStructures.RUIN.get(), 0, box(site));
        this.site = site;
    }

    public RuinPiece(CompoundTag tag) {
        super(ERStructures.RUIN.get(), tag);
        this.site = RuinSave.read(tag);
    }

    public SurfaceRuins.Site site() { return site; }

    /** Its footprint, from the lowest block it may set to the highest: its buried room and the ground under it to its tallest wall. */
    static BoundingBox box(SurfaceRuins.Site s) {
        int lo, hi;
        if (s.kind.way()) {
            lo = s.groundMin - 4;
            hi = s.groundMax + 4;
        } else {
            RuinShapes.Design d = s.design();
            lo = Math.min(s.base + d.lo, s.groundMin + RuinShapes.DLO) - 2;
            hi = Math.max(s.base + d.hi, s.groundMax + RuinShapes.DHI) + 2;
        }
        return new BoundingBox(s.x0, lo, s.z0, s.x1(), hi, s.z1());
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext ctx, CompoundTag tag) { RuinSave.save(site, tag); }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox chunkBox,
                            ChunkPos chunk, BlockPos pivot) {
        RuinWriter.write(level, chunkBox, site);
    }
}

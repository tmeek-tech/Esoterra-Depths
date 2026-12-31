package com.explorationremix.world.surface.land;

import com.explorationremix.world.structure.BuiltLand;
import com.explorationremix.world.structure.KeepOff;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The structures round a chunk, which the lands that shape their ground leave standing on ground of their own (0.42.0 in
 * {@link DryGroundFeature}, shared with the wet lands in 0.44.0). A structure's place is known before any chunk near it is
 * made, so every chunk keeps clear of it alike. So with a town that another mod builds, if it told us of it (0.50.7, {@link BuiltLand}).
 */
record Shelter(List<BoundingBox> built, @Nullable BuiltLand.Town town) {
    /** From how far off something built is felt, and up to where the ground is wholly its own. */
    static final int FAR = 28, CLEAR = 5;

    static Shelter round(WorldGenLevel level, int x0, int z0) {
        return new Shelter(DryGroundFeature.structures(level, x0, z0), BuiltLand.near(level, x0 - FAR - 2, z0 - FAR - 2, x0 + FAR + 17, z0 + FAR + 17));
    }

    /**
     * What a piece of a structure takes up: its box, and all over and under it where it learns its height only once it is built. A temple on high ground
     * lay at 64 until then, too deep to keep a dune off: the chunks made before it had theirs in full and the ones after it none, with a wall of
     * sand 8 blocks high between them, right through the temple (0.49.5).
     */
    static BoundingBox room(StructurePiece piece) {
        BoundingBox b = piece.getBoundingBox();
        return KeepOff.heightLater(piece) ? new BoundingBox(b.minX(), Integer.MIN_VALUE, b.minZ(), b.maxX(), Integer.MAX_VALUE, b.maxZ()) : b;
    }

    /** Whether a town stands here, or so near that it is felt. What only lies on the land goes on through it. */
    boolean town(int x, int z) { return town != null && town.outside(x, z) < FAR; }

    /** 0 beside a structure that reaches the ground here, 1 from 28 blocks off it. */
    double at(int x, int y, int z) {
        double s = town == null ? 1 : DuneField.smooth((town.outside(x, z) - CLEAR) / (FAR - CLEAR));
        for (BoundingBox b : built) {
            if (b.maxY() < y - 10) continue;
            double dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX())), dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
            double d = Math.hypot(dx, dz);
            if (d < FAR) s = Math.min(s, DuneField.smooth((d - CLEAR) / (FAR - CLEAR)));
        }
        return s;
    }
}

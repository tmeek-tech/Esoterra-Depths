package com.explorationremix.world.structure;

import com.explorationremix.world.terrain.SurfaceRuins;
import net.minecraft.nbt.CompoundTag;

import java.util.Locale;

/** A surface ruin's piece saved: only what planned it ({@link RuinPiece}). Apart from the piece, so the tests need no game. */
final class RuinSave {
    private RuinSave() {}

    static void save(SurfaceRuins.Site site, CompoundTag tag) {
        tag.putString("Kind", site.kind.id());
        tag.putLong("Seed", site.seed);
        tag.putByte("Turn", (byte) site.turn);
        tag.putBoolean("Tall", site.tall);
        tag.putInt("Flags", site.flags);
        tag.putInt("Look", site.look);
        tag.putIntArray("At", new int[]{site.x0, site.z0, site.w, site.d, site.base, site.groundMin, site.groundMax});
        if (site.kind == SurfaceRuins.Kind.PATH) tag.putIntArray("Path", new int[]{site.ax, site.az, site.bx, site.bz, site.width});
    }

    static SurfaceRuins.Site read(CompoundTag tag) {
        SurfaceRuins.Kind kind;
        try {
            kind = SurfaceRuins.Kind.valueOf(tag.getString("Kind").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            kind = SurfaceRuins.Kind.RUBBLE;
        }
        SurfaceRuins.Site s = new SurfaceRuins.Site(kind, tag.getLong("Seed"), tag.getByte("Turn"), tag.getBoolean("Tall"));
        s.flags = tag.getInt("Flags");
        s.look = tag.getInt("Look");
        int[] at = tag.getIntArray("At");
        if (at.length >= 7) {
            s.x0 = at[0];
            s.z0 = at[1];
            s.w = at[2];
            s.d = at[3];
            s.base = at[4];
            s.groundMin = at[5];
            s.groundMax = at[6];
        }
        int[] p = tag.getIntArray("Path");
        if (p.length >= 5) {
            s.ax = p[0];
            s.az = p[1];
            s.bx = p[2];
            s.bz = p[3];
            s.width = p[4];
        }
        return s;
    }
}

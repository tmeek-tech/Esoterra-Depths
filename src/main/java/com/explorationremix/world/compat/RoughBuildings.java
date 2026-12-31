package com.explorationremix.world.compat;

import com.explorationremix.world.gen.BuiltColumn;
import com.explorationremix.world.gen.BuiltColumn.Slab;
import com.explorationremix.world.gen.FarBuildings;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBiomeWrapper;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.interfaces.world.IDhApiLevelWrapper;
import com.seibel.distanthorizons.api.objects.data.DhApiTerrainDataPoint;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import it.unimi.dsi.fastutil.bytes.ByteList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Villages, ruins and all else that {@link FarBuildings} knows of, put on rough far land that is there already (0.50.9): of a piece, the columns on which something
 * stands and those whose ground was moved for it are laid anew ({@link BuiltColumn}), all others stay as they are.
 *
 * <p>To plan the buildings of a view is as much work as all its land, so new land comes without them, and each piece of it is asked for once more
 * when no more is missing ({@link WideFirst}). Rough land that was saved without them gets them in the same way. Distant Horizons keeps for each column how far its
 * making has come. Between bare ground, as rough land is, and finished it knows two steps that none of its own columns has, and they count for it as
 * rough land does: one tells the columns laid here, and the other, on any one column, that all of the piece has been looked at. That one is put on a column
 * of each {@link #SQUARE square}, so that it stays known when chunks take the place of a part of the piece.
 *
 * <p>This names Distant Horizons' own classes (3.3) and is only touched by the mixins for it.
 */
public final class RoughBuildings {
    static final EDhApiWorldGenerationStep BUILT = EDhApiWorldGenerationStep.CARVERS, LOOKED = EDhApiWorldGenerationStep.LIQUID_CARVERS;
    private static final int SIDE = FullDataSourceV2.WIDTH;
    /** The crown of a tree that a house takes the place of goes too, so many blocks round its trunk. */
    private static final int CROWN = 3;
    /** Of every square of so many columns each way one is marked. */
    private static final int SQUARE = 16;

    /** What the steps of its columns tell of a piece: part of it has no land yet; there is rough land in it that was not looked at for buildings; or none of that. */
    enum Told { NOT_ALL_THERE, ROUGH, LOOKED_AT }

    static Told told(ByteList steps) {
        boolean rough = false, looked = false;
        for (int i = 0; i < steps.size(); i++) {
            byte s = steps.getByte(i);
            if (s <= EDhApiWorldGenerationStep.EMPTY.value) return Told.NOT_ALL_THERE;
            rough |= s == EDhApiWorldGenerationStep.SURFACE.value;
            looked |= s == LOOKED.value;
        }
        return rough && !looked ? Told.ROUGH : Told.LOOKED_AT;
    }

    /** What changed of a piece for whoever looks at it: nothing, something, or something at its edge, which the pieces next to it are drawn by. */
    public enum Seen { NOTHING, INSIDE, EDGES }

    private final IDhApiLevelWrapper level;
    /** The land that is there, and where the new columns go. */
    private final FullDataSourceV2 there, into;
    private final FarBuildings buildings;
    private final int x0, z0, step, bottom, sea;
    private final Map<BlockState, IDhApiBlockStateWrapper> blocks = new HashMap<>();
    private Seen seen = Seen.NOTHING;

    private RoughBuildings(FarBuildings buildings, IDhApiLevelWrapper level, FullDataSourceV2 there, FullDataSourceV2 into) {
        this.buildings = buildings;
        this.level = level;
        this.there = there;
        this.into = into;
        long pos = into.getPos();
        x0 = DhSectionPos.getMinCornerBlockX(pos);
        z0 = DhSectionPos.getMinCornerBlockZ(pos);
        step = step(pos);
        ServerLevel own = (ServerLevel) level.getWrappedMcObject();
        bottom = own.getMinBuildHeight();
        sea = buildings.seaLevel() - bottom;
    }

    /** How many blocks wide the columns of a piece are. */
    static int step(long piece) { return 1 << DhSectionPos.getDetailLevel(piece) - DhSectionPos.SECTION_MINIMUM_DETAIL_LEVEL; }

    /** Puts what is built on a piece of rough land {@code into} another piece for the same place, or into that itself. */
    public static Seen raise(FarBuildings buildings, IDhApiLevelWrapper level, FullDataSourceV2 there, FullDataSourceV2 into) { return new RoughBuildings(buildings, level, there, into).raise(); }

    /** The rough land of a piece that Distant Horizons has gets its buildings: those of its columns that change go {@code into} a piece that is to be put over it. */
    public static void raise(FarBuildings buildings, IDhServerLevel level, FullDataSourceV2 into) {
        // each width of the land has its own
        into.applyToParent = into.applyToChildren = null;
        try (FullDataSourceV2 there = level.getFullDataProvider().get(into.getPos())) {
            if (there != null) WideFirst.changes(into.getPos(), raise(buildings, level.getServerLevelWrapper(), there, into));
        }
    }

    /** Columns are told by their place over x first. */
    private static int index(int column) { return FullDataSourceV2.relativePosToIndex(column % SIDE, column / SIDE); }

    private Seen raise() {
        boolean[] rough = new boolean[SIDE * SIDE], felled = new boolean[SIDE * SIDE], laid = new boolean[SIDE * SIDE];
        boolean any = false;
        for (int q = 0; q < SIDE * SIDE; q++) any |= rough[q] = there.columnGenerationSteps.getByte(index(q)) == EDhApiWorldGenerationStep.SURFACE.value;
        if (!any) return seen;
        FarBuildings.Standing built = buildings.over(x0, z0, step, SIDE);
        if (built != null) {
            for (int q = 0; q < SIDE * SIDE; q++) if (rough[q] && built.on(q) && new BuiltColumn(slabs(q)).hasTrunk()) fell(q, felled);
            for (int q = 0; q < SIDE * SIDE; q++) laid[q] = rough[q] && (felled[q] || built.reaches(q)) && build(built, q, felled[q]);
        }
        for (int z = 0; z < SIDE; z += SQUARE) for (int x = 0; x < SIDE; x += SQUARE) mark(x, z, rough, laid);
        return seen;
    }

    /** Tells on one rough column of a square that it was looked at, on one laid anew if there is any, as the others have to be copied for it. */
    private void mark(int fromX, int fromZ, boolean[] rough, boolean[] laid) {
        int marked = -1;
        for (int z = fromZ; z < fromZ + SQUARE; z++) for (int x = fromX; x < fromX + SQUARE; x++) {
            int q = x + SIDE * z;
            if (rough[q] && (marked < 0 || laid[q] && !laid[marked])) marked = q;
        }
        if (marked < 0) return;
        if (!laid[marked] && into != there) into.setApiDataPointColumn(marked % SIDE, marked / SIDE, LOOKED, there.getApiDataPointColumn(marked % SIDE, marked / SIDE));
        into.columnGenerationSteps.set(index(marked), LOOKED.value);
    }

    private static void fell(int column, boolean[] felled) {
        int x = column % SIDE, z = column / SIDE;
        for (int j = Math.max(0, z - CROWN); j <= Math.min(SIDE - 1, z + CROWN); j++) for (int i = Math.max(0, x - CROWN); i <= Math.min(SIDE - 1, x + CROWN); i++) felled[i + SIDE * j] = true;
    }

    /** Lays a column anew if anything about it changes. */
    private boolean build(FarBuildings.Standing built, int q, boolean felled) {
        BuiltColumn column = new BuiltColumn(slabs(q));
        int was = column.ground(), is = built.ground(q, was + bottom) - bottom;
        boolean on = built.on(q), bare = on || felled && column.hasLeaves() && !column.hasTrunk();
        if (was == 0 || !bare && is == was) return false;
        int x = q % SIDE, z = q / SIDE;
        BlockState land = was < sea == is < sea ? null : buildings.soil(x0 + x * step, is + bottom, z0 + z * step);
        IDhApiBiomeWrapper biome = there.getApiDataPointColumn(x, z).get(0).biomeWrapper;
        List<DhApiTerrainDataPoint> now = new ArrayList<>();
        for (Slab s : column.with(is, sea, land, built.top(q), built.runs(q), bottom, !bare))
            now.add(DhApiTerrainDataPoint.create((byte) 0, s.block() == null ? 0 : s.block().getLightEmission(), s.light(), s.from(), s.to(), wrapped(s.block()), biome));
        into.setApiDataPointColumn(x, z, BUILT, now);
        if (x == 0 || z == 0 || x == SIDE - 1 || z == SIDE - 1) seen = Seen.EDGES;
        else if (seen == Seen.NOTHING) seen = Seen.INSIDE;
        return true;
    }

    /** A column as it is there, from the world's bottom up. */
    private List<Slab> slabs(int q) {
        List<Slab> up = new ArrayList<>();
        for (DhApiTerrainDataPoint p : there.getApiDataPointColumn(q % SIDE, q / SIDE))
            up.add(new Slab(p.bottomYBlockPos, p.topYBlockPos, p.blockStateWrapper.isAir() ? null : (BlockState) p.blockStateWrapper.getWrappedMcObject(), p.skyLightLevel));
        up.sort(Comparator.comparingInt(Slab::from));
        return up;
    }

    private IDhApiBlockStateWrapper wrapped(@Nullable BlockState block) {
        return block == null ? DhApi.Delayed.wrapperFactory.getAirBlockStateWrapper()
                : blocks.computeIfAbsent(block, b -> DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{b}, level));
    }
}

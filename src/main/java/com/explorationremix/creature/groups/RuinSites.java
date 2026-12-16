package com.explorationremix.creature.groups;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERStructures;
import com.explorationremix.world.structure.RuinPiece;
import com.explorationremix.world.terrain.SurfaceRuins;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The ruin sites round a player, where the undead come out at night (0.39.1, {@link MobGroupRules}): the towns of the
 * surface ruins and their roads, and the vanilla ruins of the structure tag {@code esoterra_depths:ruin_sites} (trail
 * and ocean ruins, ruined portals, desert and jungle temples; not strongholds or mineshafts, Taran's word). Not the
 * villages, though Esoterra: Core makes every one a ruin (Taran, 16 Dec 2026: "I actually think village ruins
 * shouldn't be considered part of ruin sites"): those keep only Core's own few zombie villagers.
 *
 * <p>A site is made of areas: each of its pieces' boxes grown by a margin, {@link #TOWN_MARGIN} round a town's ruins,
 * {@link #VANILLA_MARGIN} round a vanilla ruin's pieces (the vanilla ruins card's "about 24 blocks round"),
 * {@link #ROAD_MARGIN} round a road's pieces and its remains. A spot for a
 * group is picked in one of the areas the ring round the player reaches, by their size, a road's
 * {@link MobGroupRules#ROAD_SHARE} as likely as as much town. Once out, a group roams where it likes.
 *
 * <p>Only what is loaded is looked at: the structure references of the chunks round the player and the starts they
 * name, in chunks loaded in full, never a chunk loaded or a structure planned to answer. A player's sites are kept a
 * few seconds, until they move to another chunk.
 */
final class RuinSites {
    private RuinSites() {}

    /** The vanilla structures that count as ruin sites (data, tools/surface_ruins.py). */
    static final TagKey<Structure> RUIN_SITES = TagKey.create(Registries.STRUCTURE, new ResourceLocation(ExplorationRemix.MOD_ID, "ruin_sites"));
    /** Margins round each piece of a site that count as the site. */
    static final int TOWN_MARGIN = 12, VANILLA_MARGIN = 24, ROAD_MARGIN = 3;
    /** A site reaches this far under and over its pieces. */
    static final int BELOW = 12, ABOVE = 24;
    /** Chunks looked at round a player: the ring of spots reaches {@link MobGroupRules#RUINS_FAR}, and a site's margin past it. */
    static final int RANGE = 8;
    /** How long a player's sites are kept (ticks), unless they move to another chunk. */
    static final int KEEP = 200;
    /** Spots tried in the areas at one look. */
    static final int TRIES = 6;

    /** What a site is. */
    enum Sort {
        TOWN("a town of the surface ruins"), ROAD("a road between towns"), VANILLA("a vanilla ruin");

        final String says;

        Sort(String says) { this.says = says; }
    }

    /** One area of a site: a piece's box grown by its margin, the structure, and how often it is picked. */
    record Area(Sort sort, String structure, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, double weight) {
        boolean holds(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }

        boolean holds(int x, int y, int z) { return holds(x, z) && y >= minY && y <= maxY; }

        /** The distance across from a point to the area (0 inside it). */
        double from(double x, double z) {
            double dx = Math.max(Math.max(minX - x, 0), x - (maxX + 1)), dz = Math.max(Math.max(minZ - z, 0), z - (maxZ + 1));
            return Math.hypot(dx, dz);
        }

        /** The furthest across from a point to the area. */
        double furthest(double x, double z) {
            double dx = Math.max(Math.abs(minX - x), Math.abs(maxX + 1 - x)), dz = Math.max(Math.abs(minZ - z), Math.abs(maxZ + 1 - z));
            return Math.hypot(dx, dz);
        }
    }

    /** A column picked for a group: where, and the area it lies in. */
    record Spot(int x, int z, Area area) {}

    private record Kept(ServerLevel level, long chunk, long time, List<Area> areas) {}

    private static final Map<UUID, Kept> KEPT = new HashMap<>();
    /** What each structure is to the sites (null: none of them), worked out once a server. */
    private static final Map<Structure, Sort> SORTS = new IdentityHashMap<>();
    private static final Set<Structure> NONE = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    static void forget() {
        KEPT.clear();
        SORTS.clear();
        NONE.clear();
    }

    /** The areas of the sites round a player, kept a few seconds. */
    static List<Area> round(ServerLevel level, ServerPlayer p) {
        ChunkPos c = p.chunkPosition();
        long now = level.getGameTime();
        Kept k = KEPT.get(p.getUUID());
        if (k != null && k.level == level && k.chunk == c.toLong() && now - k.time < KEEP) return k.areas;
        List<Area> areas = look(level, c, RANGE);
        KEPT.put(p.getUUID(), new Kept(level, c.toLong(), now, areas));
        return areas;
    }

    /** The areas of the sites with a piece in the loaded chunks within {@code range} of a chunk. */
    static List<Area> look(ServerLevel level, ChunkPos at, int range) {
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        List<Area> out = new ArrayList<>();
        Set<StructureStart> seen = new HashSet<>();
        for (int dx = -range; dx <= range; dx++)
            for (int dz = -range; dz <= range; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(at.x + dx, at.z + dz);
                if (chunk == null) continue;
                for (Map.Entry<Structure, LongSet> e : chunk.getAllReferences().entrySet()) {
                    Sort sort = sortOf(registry, e.getKey());
                    if (sort == null) continue;
                    for (long ref : e.getValue()) {
                        LevelChunk home = level.getChunkSource().getChunkNow(ChunkPos.getX(ref), ChunkPos.getZ(ref));
                        if (home == null) continue;
                        StructureStart start = home.getStartForStructure(e.getKey());
                        if (start == null || !start.isValid() || !seen.add(start)) continue;
                        add(out, start, sort, registry.getKey(e.getKey()));
                    }
                }
            }
        return out;
    }

    /** What a structure is to the sites, or null. */
    @Nullable
    private static Sort sortOf(Registry<Structure> registry, Structure s) {
        if (NONE.contains(s)) return null;
        Sort known = SORTS.get(s);
        if (known != null) return known;
        Sort sort = null;
        if (s.type() == ERStructures.RUIN_POCKET.get()) sort = Sort.TOWN;
        else {
            var holder = registry.getResourceKey(s).flatMap(registry::getHolder).orElse(null);
            if (holder != null && holder.is(RUIN_SITES)) sort = Sort.VANILLA;
        }
        if (sort == null) NONE.add(s);
        else SORTS.put(s, sort);
        return sort;
    }

    /** A start's areas. */
    private static void add(List<Area> out, StructureStart start, Sort sort, @Nullable ResourceLocation id) {
        String name = id == null ? "?" : id.toString();
        if (sort == Sort.TOWN) {
            // the town's own ruins (its paths lie among them); its roads and the remains by them are areas of their own
            for (StructurePiece piece : start.getPieces()) {
                if (!(piece instanceof RuinPiece r) || r.site().kind == SurfaceRuins.Kind.PATH) continue;
                SurfaceRuins.Site s = r.site();
                if (s.kind == SurfaceRuins.Kind.ROAD || s.has(SurfaceRuins.WAYSIDE))
                    out.add(area(Sort.ROAD, name, piece.getBoundingBox(), ROAD_MARGIN, MobGroupRules.ROAD_SHARE));
                else out.add(area(Sort.TOWN, name, piece.getBoundingBox(), TOWN_MARGIN, 1.0));
            }
            return;
        }
        for (StructurePiece piece : start.getPieces()) out.add(area(sort, name, piece.getBoundingBox(), VANILLA_MARGIN, 1.0));
    }

    private static Area area(Sort sort, String name, BoundingBox b, int margin, double share) {
        int minX = b.minX() - margin, maxX = b.maxX() + margin, minZ = b.minZ() - margin, maxZ = b.maxZ() + margin;
        double weight = (maxX - minX + 1.0) * (maxZ - minZ + 1.0) * share;
        return new Area(sort, name, minX, b.minY() - BELOW, minZ, maxX, b.maxY() + ABOVE, maxZ, weight);
    }

    /**
     * A column for a group in a site round a player, on the ring {@link MobGroupRules#NEAR} to
     * {@link MobGroupRules#RUINS_FAR} round it; null where no site is in reach (or the tries missed the ring).
     */
    @Nullable
    static Spot spot(ServerLevel level, ServerPlayer p, RandomSource r) {
        List<Area> all = round(level, p);
        if (all.isEmpty()) return null;
        double px = p.getX(), pz = p.getZ();
        List<Area> reach = new ArrayList<>();
        double total = 0;
        for (Area a : all)
            if (a.from(px, pz) <= MobGroupRules.RUINS_FAR && a.furthest(px, pz) >= MobGroupRules.NEAR) {
                reach.add(a);
                total += a.weight();
            }
        if (reach.isEmpty() || total <= 0) return null;
        for (int t = 0; t < TRIES; t++) {
            double pick = r.nextDouble() * total;
            Area a = reach.get(reach.size() - 1);
            for (Area o : reach) if ((pick -= o.weight()) < 0) { a = o; break; }
            int x = a.minX() + r.nextInt(a.maxX() - a.minX() + 1), z = a.minZ() + r.nextInt(a.maxZ() - a.minZ() + 1);
            double d = Math.hypot(x + 0.5 - px, z + 0.5 - pz);
            if (d >= MobGroupRules.NEAR && d <= MobGroupRules.RUINS_FAR) return new Spot(x, z, a);
        }
        return null;
    }

    /** The area of a site a block lies in (a town's or a ruin's before a road's), or null: for the commands. */
    @Nullable
    static Area at(ServerLevel level, BlockPos pos) {
        Area best = null;
        for (Area a : look(level, new ChunkPos(pos), RANGE))
            if (a.holds(pos.getX(), pos.getY(), pos.getZ()) && (best == null || best.sort() == Sort.ROAD)) best = a;
        return best;
    }
}

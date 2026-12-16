package com.explorationremix.world.structure;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERStructures;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.RuinTowns;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A pocket of the surface ruins (0.38.7, {@link SurfaceRuins}), since 0.39.1 one town of a ruin site
 * ({@link RuinTowns}): planned where the site's layout puts a town's start ({@link RuinTownsPlacement}), round the
 * flattest dry land near the start chunk's middle, with its halves of the roads to the towns it is joined to that
 * stand. Each ruin is a piece of its own ({@link RuinPiece}), and so is each path between two and each piece of road.
 * Where a data pack spreads the structure some other way, each start is a lone pocket as 0.38.7 planned them. Nothing
 * is planned with {@code surface.ruins} off in {@code esoterra_depths-world.toml}.
 */
public final class RuinPocketStructure extends Structure {
    public static final Codec<RuinPocketStructure> CODEC = simpleCodec(RuinPocketStructure::new);
    /** The structure set the towns are placed by. */
    public static final ResourceLocation SET = new ResourceLocation(ExplorationRemix.MOD_ID, "ruin_pockets");

    public RuinPocketStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!enabled()) return Optional.empty();
        SurfaceRuins.Pocket p = plan(ctx);
        if (p == null) return Optional.empty();
        return Optional.of(new GenerationStub(new BlockPos(p.x(), p.y() + 1, p.z()), b -> {
            for (SurfaceRuins.Site s : p.sites()) b.addPiece(new RuinPiece(s));
        }));
    }

    /** The pocket a start in the context's chunk makes: its town of a site, or a lone pocket; null where none does. */
    @Nullable
    static SurfaceRuins.Pocket plan(GenerationContext ctx) {
        ChunkPos c = ctx.chunkPos();
        RuinProbe probe = new RuinProbe(ctx);
        RuinTownsPlacement towns = towns(ctx.registryAccess());
        if (towns == null) return SurfaceRuins.plan(seed(ctx.seed(), c), c.getMiddleBlockX(), c.getMiddleBlockZ(), probe, SurfaceRuins.Settings.DEFAULT);
        RuinTowns.Site site = towns.siteOf(ctx.seed(), c.x, c.z);
        if (site == null) return null;
        RuinTowns.Town town = site.town(c.x, c.z);
        List<SurfaceRuins.RoadEnd> ends = new ArrayList<>();
        for (RuinTowns.Road r : site.roads(town.index())) {
            RuinTowns.Town o = site.towns().get(r.other(town.index()));
            if (SurfaceRuins.stands(seed(ctx.seed(), new ChunkPos(o.chunkX(), o.chunkZ())), o.x(), o.z(), probe))
                ends.add(new SurfaceRuins.RoadEnd(o.x(), o.z(), r.seed()));
        }
        return SurfaceRuins.plan(seed(ctx.seed(), c), town.x(), town.z(), probe, town.main() ? SurfaceRuins.Settings.MAIN : SurfaceRuins.Settings.HAMLET,
                ends);
    }

    /** The towns' placement, where the structure set is placed by it. */
    @Nullable
    static RuinTownsPlacement towns(RegistryAccess access) {
        StructureSet set = access.registry(Registries.STRUCTURE_SET).map(r -> r.get(SET)).orElse(null);
        return set != null && set.placement() instanceof RuinTownsPlacement p ? p : null;
    }

    /** The pocket's seed: the world's and its start chunk's. */
    public static long seed(long worldSeed, ChunkPos c) { return Hashing.mix(worldSeed, 0x5255494e53L, c.x, c.z); }

    static boolean enabled() {
        try {
            return ERConfig.INSTANCE.surfaceRuins.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    @Override
    public StructureType<?> type() { return ERStructures.RUIN_POCKET.get(); }
}

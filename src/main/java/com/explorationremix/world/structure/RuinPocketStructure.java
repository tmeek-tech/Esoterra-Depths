package com.explorationremix.world.structure;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERStructures;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * A pocket of the surface ruins (0.38.7, {@link SurfaceRuins}): planned where its structure set puts a start (one pocket
 * in about every 48 chunks square), round the flattest dry land near the start chunk's middle. Each ruin is a piece of
 * its own ({@link RuinPiece}), and so is each path between two. Nothing is planned with {@code surface.ruins} off in
 * {@code esoterra_depths-world.toml}.
 */
public final class RuinPocketStructure extends Structure {
    public static final Codec<RuinPocketStructure> CODEC = simpleCodec(RuinPocketStructure::new);

    public RuinPocketStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!enabled()) return Optional.empty();
        ChunkPos c = ctx.chunkPos();
        SurfaceRuins.Pocket p = SurfaceRuins.plan(seed(ctx.seed(), c), c.getMiddleBlockX(), c.getMiddleBlockZ(), new RuinProbe(ctx),
                SurfaceRuins.Settings.DEFAULT);
        if (p == null) return Optional.empty();
        return Optional.of(new GenerationStub(new BlockPos(p.x(), p.y() + 1, p.z()), b -> {
            for (SurfaceRuins.Site s : p.sites()) b.addPiece(new RuinPiece(s));
        }));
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

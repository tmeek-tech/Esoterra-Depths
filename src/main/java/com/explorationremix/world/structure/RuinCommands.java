package com.explorationremix.world.structure;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.terrain.RuinTowns;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * /depths ruins: the surface ruins' town you stand in (0.38.7, towns of ruin sites since 0.39.1; operators only).
 * <ul>
 *     <li>{@code /depths ruins}: its ruins, paths and the remains by its roads, numbered, each with its kind, where it
 *     stands, what it holds and its look, and how much road it has; or, outside one, how to find the nearest
 *     ({@code /locate structure esoterra_depths:ruin_pocket} finds the nearest site's main town)</li>
 *     <li>{@code /depths ruins tp <n>}: stands you on the n-th piece's middle, for a look at it</li>
 *     <li>{@code /depths ruins site}: the ruin site of the cell you stand in: its towns, where each starts and whether
 *     it stands (level dry land for its heart), and its roads</li>
 *     <li>{@code /depths ruins plan}: plans the town starting in your chunk, or else the site's town nearest you,
 *     without building anything: its ruins and roads, or why none fits</li>
 * </ul>
 */
public final class RuinCommands {
    private RuinCommands() {}

    static final ResourceLocation ID = new ResourceLocation(ExplorationRemix.MOD_ID, "ruin_pocket");

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("ruins").executes(RuinCommands::here)
                .then(Commands.literal("tp").then(Commands.argument("n", IntegerArgumentType.integer(0, 99))
                        .executes(c -> tp(c, IntegerArgumentType.getInteger(c, "n")))))
                .then(Commands.literal("site").executes(RuinCommands::site))
                .then(Commands.literal("plan").executes(RuinCommands::plan));
    }

    @Nullable
    static Structure structure(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(ID);
    }

    /** The pocket whose box holds a block, or null. */
    @Nullable
    static StructureStart at(ServerLevel level, BlockPos pos) {
        Structure s = structure(level);
        if (s == null) return null;
        StructureStart start = level.structureManager().getStructureAt(pos, s);
        return start.isValid() ? start : null;
    }

    static List<SurfaceRuins.Site> sites(StructureStart start) {
        List<SurfaceRuins.Site> out = new ArrayList<>();
        for (StructurePiece p : start.getPieces()) if (p instanceof RuinPiece r) out.add(r.site());
        return out;
    }

    private static int here(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos pos = BlockPos.containing(c.getSource().getPosition());
        StructureStart start = at(level, pos);
        if (start == null) {
            c.getSource().sendFailure(Component.literal("No ruin pocket here: /locate structure " + ID + " finds the nearest."));
            return 0;
        }
        List<SurfaceRuins.Site> sites = sites(start);
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "Ruin town started in chunk %d %d: %d ruins, %d paths, %s",
                start.getChunkPos().x, start.getChunkPos().z, sites.stream().filter(s -> !s.kind.way() && !s.has(SurfaceRuins.WAYSIDE)).count(),
                sites.stream().filter(s -> s.kind == SurfaceRuins.Kind.PATH).count(), roads(sites)));
        for (int i = 0; i < sites.size(); i++) {
            SurfaceRuins.Site s = sites.get(i);
            if (s.kind == SurfaceRuins.Kind.ROAD) continue;
            b.append(String.format(Locale.ROOT, "\n%d. %s, %d blocks away", i, s.describe(),
                    Math.round(Math.hypot(s.cx() - pos.getX(), s.cz() - pos.getZ()))));
        }
        String text = b.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return sites.size();
    }

    private static int tp(CommandContext<CommandSourceStack> c, int n) {
        ServerPlayer player = c.getSource().getPlayer();
        ServerLevel level = c.getSource().getLevel();
        StructureStart start = player == null ? null : at(level, player.blockPosition());
        if (start == null) {
            c.getSource().sendFailure(Component.literal("Stand in a ruin pocket first (/locate structure " + ID + ")."));
            return 0;
        }
        List<SurfaceRuins.Site> sites = sites(start);
        if (n >= sites.size()) {
            c.getSource().sendFailure(Component.literal("The pocket has " + sites.size() + " pieces (0 to " + (sites.size() - 1) + ")."));
            return 0;
        }
        SurfaceRuins.Site s = sites.get(n);
        int x = s.kind.way() ? (s.ax + s.bx) / 2 : s.cx(), z = s.kind.way() ? (s.az + s.bz) / 2 : s.cz();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        player.teleportTo(level, x + 0.5, y, z + 0.5, player.getYRot(), player.getXRot());
        c.getSource().sendSuccess(() -> Component.literal("At " + s.describe()), false);
        return 1;
    }

    /** The roads of a town's pieces in words: how many pieces, how long, how many remains beside them. */
    static String roads(List<SurfaceRuins.Site> sites) {
        int pieces = 0, remains = 0;
        double length = 0;
        for (SurfaceRuins.Site s : sites) {
            if (s.kind == SurfaceRuins.Kind.ROAD) {
                pieces++;
                length += Math.hypot(s.bx - s.ax, s.bz - s.az);
            }
            if (s.has(SurfaceRuins.WAYSIDE)) remains++;
        }
        return pieces == 0 ? "no roads" : String.format(Locale.ROOT, "%d pieces of road (%.0f blocks), %d remains beside them", pieces, length, remains);
    }

    /** A structure context for a chunk, as the game makes one when it starts structures there. */
    static Structure.GenerationContext context(ServerLevel level, Structure s, ChunkPos chunk) {
        var source = level.getChunkSource();
        return new Structure.GenerationContext(level.registryAccess(), source.getGenerator(), source.getGenerator().getBiomeSource(),
                source.randomState(), level.getStructureManager(), level.getSeed(), chunk, level, s.biomes()::contains);
    }

    private static int site(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        Structure s = structure(level);
        RuinTownsPlacement towns = RuinPocketStructure.towns(level.registryAccess());
        if (s == null || towns == null) {
            c.getSource().sendFailure(Component.literal("The ruin towns' structure or placement is not loaded (a data pack may spread them as lone pockets)."));
            return 0;
        }
        BlockPos pos = BlockPos.containing(c.getSource().getPosition());
        ChunkPos here = new ChunkPos(pos);
        RuinTowns.Site site = towns.site(level.getSeed(), here.x, here.z);
        if (site.towns().isEmpty()) {
            c.getSource().sendFailure(Component.literal("This cell's site has no towns (every chunk for its main town lay by a village)."));
            return 0;
        }
        RuinProbe probe = new RuinProbe(context(level, s, here));
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "The ruin site of cell %d %d: %d towns, %d roads", site.cellX(), site.cellZ(),
                site.towns().size(), site.roads().size()));
        for (RuinTowns.Town t : site.towns()) {
            boolean stands = SurfaceRuins.stands(RuinPocketStructure.seed(level.getSeed(), new ChunkPos(t.chunkX(), t.chunkZ())), t.x(), t.z(), probe);
            b.append(String.format(Locale.ROOT, "\n%d. %s at %d %d (chunk %d %d), %d blocks away, %s", t.index(), t.main() ? "the main town" : "a hamlet",
                    t.x(), t.z(), t.chunkX(), t.chunkZ(), Math.round(Math.hypot(t.x() - pos.getX(), t.z() - pos.getZ())),
                    stands ? "stands" : "does not stand (no level dry land for its heart)"));
        }
        for (RuinTowns.Road r : site.roads()) {
            RuinTowns.Town a = site.towns().get(r.a()), o = site.towns().get(r.b());
            b.append(String.format(Locale.ROOT, "\nroad %d to %d, %d blocks between their middles", r.a(), r.b(),
                    Math.round(Math.hypot(a.x() - o.x(), a.z() - o.z()))));
        }
        String text = b.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return site.towns().size();
    }

    private static int plan(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        Structure s = structure(level);
        if (s == null) {
            c.getSource().sendFailure(Component.literal("The ruin pocket structure is not loaded."));
            return 0;
        }
        BlockPos pos = BlockPos.containing(c.getSource().getPosition());
        ChunkPos chunk = new ChunkPos(pos);
        RuinTownsPlacement towns = RuinPocketStructure.towns(level.registryAccess());
        if (towns != null && towns.siteOf(level.getSeed(), chunk.x, chunk.z) == null) {
            // not a town's chunk: the site's town nearest you
            RuinTowns.Site site = towns.site(level.getSeed(), chunk.x, chunk.z);
            RuinTowns.Town best = null;
            for (RuinTowns.Town t : site.towns())
                if (best == null || Math.hypot(t.x() - pos.getX(), t.z() - pos.getZ()) < Math.hypot(best.x() - pos.getX(), best.z() - pos.getZ())) best = t;
            if (best == null) {
                c.getSource().sendFailure(Component.literal("This cell's site has no towns."));
                return 0;
            }
            chunk = new ChunkPos(best.chunkX(), best.chunkZ());
        }
        long t0 = System.nanoTime();
        SurfaceRuins.Pocket p = RuinPocketStructure.plan(context(level, s, chunk));
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (p == null) {
            c.getSource().sendFailure(Component.literal("No town fits round chunk " + chunk.x + " " + chunk.z + " (planned in " + ms + " ms)."));
            return 0;
        }
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT,
                "A town round %d %d %d, chunk %d %d (planned in %d ms): %d traces, %d walls, %d shells, %d paths, %s",
                p.x(), p.y(), p.z(), chunk.x, chunk.z, ms, p.town().stream().filter(x -> x.kind.tier == SurfaceRuins.Tier.TRACE).count(),
                p.count(SurfaceRuins.Tier.WALL), p.count(SurfaceRuins.Tier.SHELL), p.of(SurfaceRuins.Kind.PATH).size(), roads(p.sites())));
        for (SurfaceRuins.Site site : p.sites()) if (site.kind != SurfaceRuins.Kind.ROAD) b.append("\n").append(site.describe());
        String text = b.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return p.sites().size();
    }
}

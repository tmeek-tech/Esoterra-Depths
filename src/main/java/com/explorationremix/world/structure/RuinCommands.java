package com.explorationremix.world.structure;

import com.explorationremix.ExplorationRemix;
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
 * /depths ruins: the surface ruins' pocket you stand in (0.38.7; operators only).
 * <ul>
 *     <li>{@code /depths ruins}: its ruins and paths, numbered, each with its kind, where it stands, what it holds and its
 *     look; or, outside one, how to find the nearest ({@code /locate structure esoterra_depths:ruin_pocket})</li>
 *     <li>{@code /depths ruins tp <n>}: stands you on the n-th ruin's middle, for a look at it</li>
 *     <li>{@code /depths ruins plan}: plans the pocket a start in your chunk would make, without building anything: its
 *     ruins, or why none fits</li>
 * </ul>
 */
public final class RuinCommands {
    private RuinCommands() {}

    static final ResourceLocation ID = new ResourceLocation(ExplorationRemix.MOD_ID, "ruin_pocket");

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("ruins").executes(RuinCommands::here)
                .then(Commands.literal("tp").then(Commands.argument("n", IntegerArgumentType.integer(0, 99))
                        .executes(c -> tp(c, IntegerArgumentType.getInteger(c, "n")))))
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
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "Ruin pocket started in chunk %d %d: %d ruins, %d paths",
                start.getChunkPos().x, start.getChunkPos().z, sites.stream().filter(s -> s.kind != SurfaceRuins.Kind.PATH).count(),
                sites.stream().filter(s -> s.kind == SurfaceRuins.Kind.PATH).count()));
        for (int i = 0; i < sites.size(); i++) {
            SurfaceRuins.Site s = sites.get(i);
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
        int x = s.kind == SurfaceRuins.Kind.PATH ? (s.ax + s.bx) / 2 : s.cx(), z = s.kind == SurfaceRuins.Kind.PATH ? (s.az + s.bz) / 2 : s.cz();
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        player.teleportTo(level, x + 0.5, y, z + 0.5, player.getYRot(), player.getXRot());
        c.getSource().sendSuccess(() -> Component.literal("At " + s.describe()), false);
        return 1;
    }

    private static int plan(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        Structure s = structure(level);
        if (s == null) {
            c.getSource().sendFailure(Component.literal("The ruin pocket structure is not loaded."));
            return 0;
        }
        ChunkPos chunk = new ChunkPos(BlockPos.containing(c.getSource().getPosition()));
        var source = level.getChunkSource();
        Structure.GenerationContext ctx = new Structure.GenerationContext(level.registryAccess(), source.getGenerator(),
                source.getGenerator().getBiomeSource(), source.randomState(), level.getStructureManager(), level.getSeed(), chunk, level,
                s.biomes()::contains);
        long t0 = System.nanoTime();
        SurfaceRuins.Pocket p = SurfaceRuins.plan(RuinPocketStructure.seed(level.getSeed(), chunk), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(),
                new RuinProbe(ctx), SurfaceRuins.Settings.DEFAULT);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        if (p == null) {
            c.getSource().sendFailure(Component.literal("No pocket fits round chunk " + chunk.x + " " + chunk.z + " (planned in " + ms + " ms)."));
            return 0;
        }
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT, "A pocket round %d %d %d (planned in %d ms): %d traces, %d walls, %d shells, %d paths",
                p.x(), p.y(), p.z(), ms, p.count(SurfaceRuins.Tier.TRACE), p.count(SurfaceRuins.Tier.WALL), p.count(SurfaceRuins.Tier.SHELL),
                p.count(SurfaceRuins.Tier.PATH)));
        for (SurfaceRuins.Site site : p.sites()) b.append("\n").append(site.describe());
        String text = b.toString();
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return p.sites().size();
    }
}

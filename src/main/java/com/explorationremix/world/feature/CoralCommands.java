package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Network;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * /depths view dead_coral [n] and /depths view dead_coral_tunnel [n] (0.29.9, to picture {@link DeadCoralPatchFeature}'s
 * patches): takes you to look down at the n-th patch of dead coral (the first if not given) in an Ash Hollow near
 * where the command runs (dead_coral), or at one in the tunnels past a hollow's edge (dead_coral_tunnel), from a spot 4
 * to 10 blocks off that sees most of it. It makes and searches the land round the Ash Hollows' places nearest that spot
 * (5 by 5 chunks round each, at most six of them), nearest first, until it has found that many patches; a patch's
 * place in the order never changes with n, so n 0, 1 and 2 from the same spot are three different patches.
 */
public final class CoralCommands {
    private CoralCommands() {}

    /** Chunks out from a place's chunk that are made and searched. */
    private static final int AROUND = 2;
    /** Places (areas of 5 by 5 chunks) searched at most. */
    private static final int MAX_AREAS = 6;
    /** Coral blocks this near one another (on every axis) are of one patch. */
    private static final int LINK = 2;
    /** The fewest coral blocks a patch is counted with (a stray block on its own is not one). */
    private static final int LEAST = 6;

    /** A patch as found: its coral blocks, and the plants (sprigs, fans) on and round it. */
    private static final class Patch {
        final List<BlockPos> blocks = new ArrayList<>();
        final int area;
        int plants;
        double cx, cy, cz, climate;

        Patch(int area) { this.area = area; }
    }

    public static int look(CommandContext<CommandSourceStack> c, ServerPlayer pl, int n, boolean outside) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || t.wasteland == null) {
            c.getSource().sendFailure(Component.literal("No deep world in this world (see the server log)."));
            return 0;
        }
        ServerLevel level = (ServerLevel) pl.level();
        Vec3 from = c.getSource().getPosition();
        List<Network.Place> places = t.places(DeepBiome.ASH_HOLLOWS, from.x, from.z);
        if (places.isEmpty()) {
            c.getSource().sendFailure(Component.literal("No Ash Hollows within 384 blocks."));
            return 0;
        }
        int lo = t.shape.bottom(Terrain.WASTELAND), hi = t.shape.top(Terrain.WASTELAND);
        Set<Long> searched = new HashSet<>();
        List<Patch> patches = new ArrayList<>();
        int areas = 0, inside = 0, past = 0;
        for (Network.Place p : places) {
            if (areas >= MAX_AREAS || (outside ? past : inside) > n) break;
            int pcx = Mth.floor(p.x) >> 4, pcz = Mth.floor(p.z) >> 4;
            if (searched.contains(ChunkPos.asLong(pcx, pcz))) continue;   // searched round a nearer place
            List<BlockPos> blocks = new ArrayList<>(), plants = new ArrayList<>();
            for (int dx = -AROUND; dx <= AROUND; dx++)
                for (int dz = -AROUND; dz <= AROUND; dz++) {
                    if (!searched.add(ChunkPos.asLong(pcx + dx, pcz + dz))) continue;
                    ChunkAccess ch = level.getChunk(pcx + dx, pcz + dz, ChunkStatus.FULL, true);
                    find(ch, lo, hi, blocks, plants);
                }
            List<Patch> found = patches(blocks, plants, areas, t);
            // nearest the command's spot first within an area, so a patch's place in the order never changes with n
            found.sort(Comparator.comparingDouble(q -> (q.cx - from.x) * (q.cx - from.x) + (q.cz - from.z) * (q.cz - from.z)));
            for (Patch q : found) {
                if (q.climate >= DeadCoralPatchFeature.EDGE) inside++;
                else past++;
            }
            patches.addAll(found);
            areas++;
        }
        String where = outside ? "past the Ash Hollows' edges" : "in the Ash Hollows";
        Patch pick = null;
        int k = 0;
        for (Patch q : patches) {
            if ((q.climate < DeadCoralPatchFeature.EDGE) != outside) continue;
            if (k++ == n) { pick = q; break; }
        }
        if (pick == null) {
            c.getSource().sendFailure(Component.literal(String.format(Locale.ROOT, "No dead coral patch %d %s: %d patches in the hollows and %d past them in %d chunks round %d places.",
                    n, where, inside, past, searched.size(), areas)));
            return 0;
        }
        double[] v = view(level, pl, pick);
        if (v == null) {
            c.getSource().sendFailure(Component.literal(String.format(Locale.ROOT, "No spot sees dead coral patch %d %s (at %.0f %.0f %.0f).", n, where,
                    pick.cx, pick.cy, pick.cz)));
            return 0;
        }
        pl.teleportTo(level, v[0], v[1] - pl.getEyeHeight(), v[2], (float) v[3], (float) v[4]);
        say(c, String.format(Locale.ROOT, "%s view at %.1f %.1f %.1f facing %.0f, pitch %.0f: a patch of %d coral blocks and %d sprigs and fans at %.0f %.0f %.0f "
                        + "(%.0f%% of its tops in sight, ash climate %.2f); %d patches in the hollows and %d past them in %d chunks round %d places",
                outside ? "dead_coral_tunnel" : "dead_coral", v[0], v[1], v[2], v[3], v[4], pick.blocks.size(), pick.plants, pick.cx, pick.cy, pick.cz,
                100 * v[5], pick.climate, inside, past, searched.size(), areas));
        return 1;
    }

    /** The dead coral in a chunk's Wasteland rows: blocks, and plants (sprigs, fans, wall fans). */
    private static void find(ChunkAccess ch, int lo, int hi, List<BlockPos> blocks, List<BlockPos> plants) {
        LevelChunkSection[] secs = ch.getSections();
        int bx = ch.getPos().getMinBlockX(), bz = ch.getPos().getMinBlockZ();
        for (int si = 0; si < secs.length; si++) {
            LevelChunkSection sec = secs[si];
            int y0 = ch.getSectionYFromSectionIndex(si) << 4;
            if (sec == null || sec.hasOnlyAir() || y0 + 15 < lo || y0 > hi || !sec.maybeHas(s -> DeadCoralPatchFeature.coral(s) > 0)) continue;
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) {
                        BlockState s = sec.getBlockState(x, y, z);
                        int what = DeadCoralPatchFeature.coral(s);
                        if (what == 0) continue;
                        (what == 1 ? blocks : plants).add(new BlockPos(bx + x, y0 + y, bz + z));
                    }
        }
    }

    /** The coral blocks gathered into patches (blocks within {@link #LINK} of one another), with the plants nearest each. */
    private static List<Patch> patches(List<BlockPos> blocks, List<BlockPos> plants, int area, Terrain t) {
        Set<Long> left = new HashSet<>();
        for (BlockPos b : blocks) left.add(b.asLong());
        List<Patch> out = new ArrayList<>();
        for (BlockPos b : blocks) {
            if (!left.remove(b.asLong())) continue;
            Patch p = new Patch(area);
            ArrayDeque<BlockPos> todo = new ArrayDeque<>();
            todo.add(b);
            while (!todo.isEmpty()) {
                BlockPos q = todo.poll();
                p.blocks.add(q);
                for (int dx = -LINK; dx <= LINK; dx++)
                    for (int dy = -LINK; dy <= LINK; dy++)
                        for (int dz = -LINK; dz <= LINK; dz++) {
                            long key = BlockPos.asLong(q.getX() + dx, q.getY() + dy, q.getZ() + dz);
                            if (left.remove(key)) todo.add(BlockPos.of(key));
                        }
            }
            if (p.blocks.size() < LEAST) continue;
            double sx = 0, sy = 0, sz = 0;
            for (BlockPos q : p.blocks) { sx += q.getX(); sy += q.getY(); sz += q.getZ(); }
            int m = p.blocks.size();
            p.cx = sx / m + 0.5;
            p.cy = sy / m + 1;
            p.cz = sz / m + 0.5;
            p.climate = t.wasteland.ashClimate(Mth.floor(p.cx), Mth.floor(p.cz));
            out.add(p);
        }
        for (BlockPos q : plants) {
            Patch best = null;
            double bd = 64;
            for (Patch p : out) {
                double d = (p.cx - q.getX() - 0.5) * (p.cx - q.getX() - 0.5) + (p.cy - q.getY()) * (p.cy - q.getY()) + (p.cz - q.getZ() - 0.5) * (p.cz - q.getZ() - 0.5);
                if (d < bd) { bd = d; best = p; }
            }
            if (best != null) best.plants++;
        }
        return out;
    }

    /**
     * The spot that sees most of the patch's tops, 4 to 10 blocks off it and looking down at it (about 30 degrees where
     * it can, from about 7 blocks): {eye x, eye y, eye z, yaw, pitch, share of the tops in sight}, or null.
     */
    private static double[] view(ServerLevel level, ServerPlayer pl, Patch p) {
        List<Vec3> tops = new ArrayList<>();
        for (BlockPos b : p.blocks) if (open(level, b.above())) tops.add(new Vec3(b.getX() + 0.5, b.getY() + 1.02, b.getZ() + 0.5));
        if (tops.isEmpty()) return null;
        if (tops.size() > 32) {
            List<Vec3> few = new ArrayList<>();
            double step = tops.size() / 32.0;
            for (int i = 0; i < 32; i++) few.add(tops.get((int) (i * step)));
            tops = few;
        }
        Vec3 mid = new Vec3(p.cx, p.cy, p.cz);
        int bx = Mth.floor(p.cx), by = Mth.floor(p.cy), bz = Mth.floor(p.cz);
        double[] best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dx = -10; dx <= 10; dx++)
            for (int dz = -10; dz <= 10; dz++) {
                double h = Math.hypot(dx, dz);
                if (h < 4 || h > 10) continue;
                for (int dy = 1; dy <= 6; dy++) {
                    at.set(bx + dx, by + dy, bz + dz);
                    if (!open(level, at) || !open(level, at.below())) continue;
                    Vec3 eye = Vec3.atCenterOf(at);
                    int seen = 0;
                    for (Vec3 q : tops) if (level.clip(new ClipContext(eye, q, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, pl)).getType() == HitResult.Type.MISS) seen++;
                    double share = seen / (double) tops.size();
                    if (share < 0.4) continue;
                    Vec3 to = mid.subtract(eye);
                    double flat = Math.sqrt(to.x * to.x + to.z * to.z);
                    double pitch = -Math.toDegrees(Math.atan2(to.y, flat));
                    double score = 12 * share - 0.6 * Math.abs(to.length() - 7) - 0.05 * Math.abs(pitch - 30);
                    if (score <= bestScore) continue;
                    bestScore = score;
                    best = new double[]{eye.x, eye.y, eye.z, Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0, pitch, share};
                }
            }
        return best;
    }

    /** Air, or a block nothing bumps into and with no fluid in it (a sprig or fan). */
    private static boolean open(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || s.getFluidState().isEmpty() && s.getCollisionShape(level, p).isEmpty();
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s).withStyle(ChatFormatting.GRAY), false);
    }
}

package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import net.minecraft.Util;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Flying high over land that is not made yet (0.50.5). The server waits for every chunk a moving player comes to: Forge
 * asks for it at each step an entity takes, and the game's own looks for walls, water and the end of a fall ask for its
 * blocks. In fast flight over new land that was one whole chunk after another, each for as long as it took to make, with
 * nothing else in the world moving meanwhile, and always where the player had been a while ago: the server fell seconds
 * behind them, and the land round where they really were was not begun.
 *
 * <p>High over the ground a chunk will have there is nothing in it for a player to touch. So while the server works
 * through a player's own step or tick, a chunk near them that is not made yet is not waited for: it reads as the open
 * air it will hold at their height (the stand-in the game itself has for a client that lacks a chunk), and so it does
 * for a spectator at any height, and just over the ground for a player who flies in creative mode. Nearer to the ground,
 * and for anybody else who asks, the server waits as it always did.
 * The chunk is made in its turn, nearest first.
 *
 * <p>And a player may fly faster than their computer makes land. The game goes on beginning the chunks next to them, has
 * left each behind before it is done, and makes them all the same. After a minute of that, those round the place where
 * the player stopped waited for more than another minute behind the ones along the way, closing the world as long, and
 * far land shared the computer with all of it. So once nothing near such a player has come for a while, no more chunks
 * are begun for them: what they see is far land in any case, and that has the computer to itself. They come again as
 * soon as the player slows down or nears land that was made before, and after some time for another try.
 */
public final class HighFlight {
    /** The server's chunks, told whose step or tick is being worked through (mixin.ServerChunkCacheMixin). */
    public interface Chunks {
        void er$passes(@Nullable ServerPlayer player);

        HighFlight er$flight();
    }

    /** How far over a chunk's highest ground a player must be: over its trees and buildings, and over the next steps of a fall. */
    static final int CLEAR = 32;
    /** The same for one who flies in creative mode: they do not fall, and a wall that comes round them does them no harm. */
    static final int LOW = 4;
    /** How many chunks from the player's a chunk may lie to be one of those they pass. */
    static final int NEAR = 2;
    private static final int KEPT = 64;

    /** The chunks a player is passing over right now. The server's thread alone comes here. */
    @Nullable private static Chunks passed;

    private final ServerLevel level;
    private final long[] at = new long[KEPT];
    private final int[] top = new int[KEPT];
    private final LevelChunk[] air = new LevelChunk[4];
    private int next;
    /** How each player gets on, as far as the land has to keep up with them. */
    private final Map<ServerPlayer, Outrun> ways = new WeakHashMap<>();

    public HighFlight(ServerLevel level) {
        this.level = level;
        Arrays.fill(at, ChunkPos.INVALID_CHUNK_POS);
    }

    /** From here on, until {@link #end}, the server works through this player's step or tick. */
    public static void begin(ServerPlayer player) {
        end();                                  // one that ended by an error
        if (!deep(player.serverLevel())) return;
        passed = (Chunks) player.serverLevel().getChunkSource();
        passed.er$passes(player);
    }

    /** Whether the server is at some player's step or tick now. */
    public static boolean passing() { return passed != null; }

    public static void end() {
        if (passed == null) return;
        passed.er$passes(null);
        passed = null;
    }

    private static boolean deep(ServerLevel level) {
        return DeepWorld.installed() && DeepWorld.isDeepGenerator(level.getChunkSource().getGenerator());
    }

    /** Once a tick for each player: begins land for them again or no more, if that has changed. */
    public static void watch(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!deep(level)) return;
        HighFlight flight = ((Chunks) level.getChunkSource()).er$flight();
        if (!flight.turns(player)) return;
        level.getChunkSource().move(player);
        ExplorationRemix.LOGGER.debug("{} at {}: land is {} for them", player.getScoreboardName(), player.chunkPosition(), flight.alone(player) ? "begun no more" : "begun again");
    }

    /** Whether no land is begun for a player now, who flies faster than it is made ({@link Outrun}). */
    public boolean alone(ServerPlayer player) {
        Outrun way = ways.get(player);
        return way != null && way.alone();
    }

    private boolean turns(ServerPlayer player) {
        long now = Util.getMillis();
        Outrun way = ways.computeIfAbsent(player, p -> new Outrun(now, p.getX(), p.getZ()));
        ChunkPos here = player.chunkPosition();
        if (way.alone()) ask(way, new ChunkPos(here.x + (int) Math.round(NEAR * way.wayX()), here.z + (int) Math.round(NEAR * way.wayZ())));
        return way.tick(now, player.getX(), player.getZ(), () -> !player.isPassenger() && over(player, here.x, here.z) && !anyNear(here));
    }

    private boolean anyNear(ChunkPos here) {
        for (int i = -NEAR; i <= NEAR; i++)
            for (int j = -NEAR; j <= NEAR; j++) if (level.getChunkSource().getChunkNow(here.x + i, here.z + j) != null) return true;
        return false;
    }

    /** Looks up in the world's files, beside the server, whether a chunk was made before. */
    private void ask(Outrun way, ChunkPos at) {
        if (way.asked == at.toLong()) return;
        way.asked = at.toLong();
        CollectFields status = new CollectFields(new FieldSelector(StringTag.TYPE, "Status"));
        level.getChunkSource().chunkScanner().scanChunk(at, status).thenRunAsync(() -> {
            if (status.getResult() instanceof CompoundTag chunk && ChunkStatus.byName(chunk.getString("Status")) == ChunkStatus.FULL) way.landAhead();
        }, level.getServer());
    }

    /** Whether a chunk near the player holds nothing they could touch: but air at their height, by the ground it will have, or whatever it holds for a spectator. */
    public boolean over(ServerPlayer player, int x, int z) {
        ChunkPos here = player.chunkPosition();
        return Math.abs(here.x - x) <= NEAR && Math.abs(here.z - z) <= NEAR && (player.isSpectator() || player.getY() >= top(x, z) + (player.isCreative() && player.getAbilities().flying ? LOW : CLEAR));
    }

    /** The highest ground of a chunk nobody has made, or the sea over it. */
    private int top(int x, int z) {
        long key = ChunkPos.asLong(x, z);
        int slot = (x & 7) << 3 | z & 7;
        if (at[slot] == key) return top[slot];
        SurfaceOracle oracle = DeepWorld.oracle();
        if (oracle == null) return level.getMaxBuildHeight();
        int high = oracle.seaLevel();
        for (int i = 0; i <= 16; i += 4)
            for (int j = 0; j <= 16; j += 4) high = Math.max(high, oracle.built((x << 4) + i, (z << 4) + j));
        at[slot] = key;
        return top[slot] = high;
    }

    /** The open air that stands in for a chunk. */
    public LevelChunk air(int x, int z) {
        for (LevelChunk c : air) if (c != null && c.getPos().x == x && c.getPos().z == z) return c;
        LevelChunk made = new EmptyLevelChunk(level, new ChunkPos(x, z), level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
        return air[next++ & 3] = made;
    }
}

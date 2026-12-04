package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Lake ice (0.28.1, Taran: "make the ice cracking noises only play when you're over a lake"), on each client. Until
 * then the ice ticked and sang as the frozen caves' biome sounds, anywhere in them, a dry tunnel too; now it is the lake
 * ice's own voice, heard only while the player is over a frozen lake ({@link LakeIce}): in the cold caves and the cold
 * sinkholes, and under the sky too, a frozen river or sea as well (Taran's card pick "Every frozen lake").
 * <ul>
 *     <li><b>Cracks</b> ({@code lake_ice.crack}): now and then the ice cracks somewhere in the lake a few blocks off,
 *     with a soft give of the sheet under it and a quick falling zing as the crack runs off. Walking or running on it
 *     brings the cracks twice as often, and dropping onto it from two blocks or more cracks it under the player, a
 *     deeper crack (card pick "More when you run or land"). The first comes a few seconds after stepping on, so a lake
 *     makes itself known.</li>
 *     <li><b>The song</b> ({@code lake_ice.song}): every minute or two the ice sings somewhere out across the lake, the
 *     long falling whistle of a wave running through the sheet and its echoes off the far shores (card pick "Only over
 *     frozen lakes").</li>
 * </ul>
 * 0.38.3 (Taran: "Can you make the noise in ice caves quieter and more ambient"): both softer (sounds.json: the cracks
 * 7 dB, about 8 with their spots a little farther off, as much as the cold caves' new hush is under the old draft; the
 * song 6 dB) and less often, so the ice talks in the background: standing, a crack every 12 to 30 seconds (7 to 21
 * before), and the song every 60 to 120 (35 to 80).
 * Both are mono and set just over the ice, so the game places them, and play on the blocks channel, where Sound Physics
 * gives them the place's own echo (a lake in a cave rings, one under the sky does not); the files are dry for that.
 * A player counts as over the lake standing on it or up to {@link #ABOVE} blocks above it (card pick "On the ice").
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class LakeIceSounds {
    private LakeIceSounds() {}

    /** How far over the lake's ice the player may be, in blocks of air or snow under their feet (card pick "On the ice"). */
    static final int ABOVE = 3;
    /** How far round the spot the lake is looked at, and how many blocks of lake ice there make it a lake. */
    static final int REACH = 4, LAKE = 10;
    /** How often the player's place is looked at, in ticks. */
    static final int LOOK = 5;
    /** The time to the next crack, in ticks at standing pace: 12 to 30 seconds; walking or running on the ice halves it. */
    static final int CRACK_MIN = 240, CRACK_SPAN = 360;
    /** The first crack after stepping onto a lake: 3 to 8 seconds. */
    static final int FIRST_MIN = 60, FIRST_SPAN = 100;
    /** The time to the next song: 60 to 120 seconds; the first 20 to 60 seconds after stepping on. */
    static final int SONG_MIN = 1200, SONG_SPAN = 1200, SONG_FIRST_MIN = 400, SONG_FIRST_SPAN = 800;
    /** A drop onto the ice of this many blocks or more cracks it under the player. */
    static final float DROP = 2.0F;
    /** How long after a crack under the player another may come, in ticks. */
    static final int DROP_AGAIN = 30;
    /** Where a crack is set, in blocks from the player across the ice, and where the song is. */
    static final double CRACK_NEAR = 2, CRACK_FAR = 8, SONG_NEAR = 8, SONG_FAR = 22;

    private static final View VIEW = new View();
    /** The top of the lake's ice under the player, or {@link LakeIce#NONE}. */
    private static int iceY = LakeIce.NONE;
    private static int lookIn, songIn, dropWait;
    private static float crackIn;
    private static boolean wasOnGround = true;
    private static float lastFall;

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        LocalPlayer player = mc.player;
        if (level == null || player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        RandomSource random = level.random;
        VIEW.level = level;
        // a drop onto the ice: the player stands again this tick after falling far enough (the game clears the fall as
        // they land, so it is the fall they had a tick ago)
        boolean ground = player.onGround();
        boolean dropped = ground && !wasOnGround && lastFall >= DROP && !player.isSpectator();
        wasOnGround = ground;
        lastFall = player.fallDistance;
        if (dropWait > 0) dropWait--;
        if (dropped || --lookIn <= 0) {
            lookIn = LOOK;
            look(player, random);
        }
        if (iceY == LakeIce.NONE) return;
        if (dropped && dropWait == 0) {
            dropWait = DROP_AGAIN;
            crack(level, player.getBlockX(), player.getBlockZ(), 1.0F, 0.72F + 0.12F * random.nextFloat());
            crackIn = Math.max(crackIn, 40);
        }
        // walking or running on the ice wears the time down faster; riding or in the air it runs as standing
        double speed = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
        crackIn -= LakeIce.pace(speed, ground && !player.isPassenger() && !player.isSpectator());
        if (crackIn <= 0) {
            crackIn = CRACK_MIN + random.nextInt(CRACK_SPAN);
            BlockPos at = spot(player, random, CRACK_NEAR, CRACK_FAR);
            crack(level, at.getX(), at.getZ(), 0.8F + 0.2F * random.nextFloat(), 0.85F + 0.3F * random.nextFloat());
        }
        if (--songIn <= 0) {
            songIn = SONG_MIN + random.nextInt(SONG_SPAN);
            BlockPos at = spot(player, random, SONG_NEAR, SONG_FAR);
            play(level, at.getX(), at.getZ(), ERSounds.LAKE_ICE_SONG.get(), 1.0F, 0.9F + 0.2F * random.nextFloat());
        }
    }

    /** Whether the player is over a lake, and at what height its ice is; the timers start afresh on stepping onto one. */
    private static void look(LocalPlayer player, RandomSource random) {
        int x = player.getBlockX(), z = player.getBlockZ();
        int y = player.isAlive() && !player.isInWater() ? LakeIce.iceUnder(VIEW, x, Mth.floor(player.getY() + 1.0E-3), z, ABOVE) : LakeIce.NONE;
        if (y != LakeIce.NONE && !LakeIce.lake(VIEW, x, y, z, REACH, LAKE)) y = LakeIce.NONE;
        if (y != LakeIce.NONE && iceY == LakeIce.NONE) {
            crackIn = FIRST_MIN + random.nextInt(FIRST_SPAN);
            songIn = SONG_FIRST_MIN + random.nextInt(SONG_FIRST_SPAN);
        }
        iceY = y;
    }

    /**
     * A spot of the lake's ice round the player, {@code near} to {@code far} blocks off across it: the farthest of a
     * dozen tries (a song carries from far out); under the player if none of them found lake ice (a small lake).
     */
    private static BlockPos spot(LocalPlayer player, RandomSource random, double near, double far) {
        BlockPos best = null;
        double bestD = -1;
        for (int k = 0; k < 12; k++) {
            double a = random.nextDouble() * Math.PI * 2, r = near + random.nextDouble() * (far - near);
            int x = Mth.floor(player.getX() + Math.cos(a) * r), z = Mth.floor(player.getZ() + Math.sin(a) * r);
            // the lake's top is level, but a river's ice may sit a block higher or lower a little way off
            for (int dy : new int[] {0, -1, 1}) {
                if (!LakeIce.lakeIce(VIEW, x, iceY + dy, z)) continue;
                if (r > bestD) {
                    bestD = r;
                    best = new BlockPos(x, iceY + dy, z);
                }
                break;
            }
            // a crack wants only a spot, the nearest will do; the song looks for the farthest
            if (best != null && far <= CRACK_FAR) break;
        }
        return best != null ? best : new BlockPos(player.getBlockX(), iceY, player.getBlockZ());
    }

    private static void crack(ClientLevel level, int x, int z, float volume, float pitch) {
        play(level, x, z, ERSounds.LAKE_ICE_CRACK.get(), volume, pitch);
    }

    /** Plays a sound just over the ice at x z (in the air, so Sound Physics does not hear it through the ice). */
    private static void play(ClientLevel level, int x, int z, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(x + 0.5, iceY + 1.05, z + 0.5, sound, SoundSource.BLOCKS, volume, pitch, false);
    }

    private static void reset() {
        iceY = LakeIce.NONE;
        lookIn = 0;
        dropWait = 0;
        wasOnGround = true;
        lastFall = 0;
        VIEW.level = null;
    }

    /** The client's world as {@link LakeIce} sees it. */
    private static final class View implements LakeIce.Blocks {
        BlockGetter level;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        @Override
        public LakeIce.Kind kind(int x, int y, int z) {
            BlockState s = level.getBlockState(pos.set(x, y, z));
            FluidState fluid = s.getFluidState();
            // ice, packed, blue and frosted ice, and any other ice block (Immersive Weathering's thin ice is one)
            if (s.is(BlockTags.ICE) || s.getBlock() instanceof IceBlock) return fluid.is(FluidTags.WATER) ? LakeIce.Kind.WET_ICE : LakeIce.Kind.ICE;
            if (fluid.is(FluidTags.WATER)) return LakeIce.Kind.WATER;
            if (s.isAir() || s.is(Blocks.SNOW) || (fluid.isEmpty() && s.getCollisionShape(level, pos).isEmpty())) return LakeIce.Kind.PASS;
            return LakeIce.Kind.SOLID;
        }
    }
}

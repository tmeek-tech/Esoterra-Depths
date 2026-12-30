package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The Upper Caves' crickets (0.20.9, Taran: "Change bird noises in the Upper Caves to calm, atmospheric cricket
 * noises"), on each client. The biomes cannot play them, since most of the layer is the pack's own caves, which take the
 * biome of the land above:
 * <ul>
 *     <li><b>The chorus</b> ({@code ambient.upper.crickets}): a stereo bed, a soft far chorus of tree crickets echoing
 *     round the cave (Taran chose it alone, with no nearer chirpers in the loop), played round the listener in an upper
 *     cave. In the mod's own warm upper caves (Root Vaults, Silver Fern Rift, Ivory Root Cavern, sinkholes, oasis
 *     hollows) anywhere, where the birds were (Taran's pick, the default since 0.21.1); with
 *     {@code cricketCaves = EVERY_UPPER_CAVE} also in
 *     the pack's caves above the first band once the player is well underground (no sky light at the eyes, the surface 6
 *     to 14 blocks or more above them). Never in the cold (crickets fall silent there: the frozen caves have their own
 *     draft and ice), nor, since 0.38.8, in a sinkhole or other entrance under cold ground (snowy plains have
 *     sinkholes in snow with their pools frozen over, in the same biome as the warm ones, and Taran heard crickets in
 *     them: "Fix some cold caves playing cricket sounds"), in the deep dark, under water or below the first band.
 *     It fades in over two seconds as the player
 *     steps into a cricket cave, as the biomes' loops do, and is softer in tight tunnels than in big caves: one ray a tick
 *     round the player measures how open the cave is.</li>
 *     <li><b>Leaving</b> (0.37.0, Taran: "Make cricket noises quieter before they cut out completely when you leave lush
 *     caves"): before, the chorus stopped over two seconds at the cave's edge and the crickets close by within a fifth
 *     of a second. Now the crickets carry from where the player last heard them at their loudest ({@link Trail}),
 *     softer with every block walked away ({@link #carry}): about 10 dB down 10 blocks out, gone about 20 blocks out,
 *     so they fade over a few seconds' walk, and a step back in brings them up again. Into a cold cave they carry
 *     less far (0.38.8, {@link #COLD_CARRY}: gone to the ear about 8 blocks in), so the ice caves next to a cricket cave
 *     are still. Under water, on dying or in another dimension they still go at once, though evenly to the ear
 *     ({@link #follow}).</li>
 *     <li><b>Crickets close by</b> ({@code ambient.upper.cricket}, mono, so the game places it): while the chorus plays,
 *     a single cricket (two in a big cave) sings from a spot on the rock of the cricket cave 7 to 20 blocks off that the
 *     player can see, a short bout of slow chirps, a long rest, another bout, so it stays an accent on the chorus Taran
 *     chose for being soft. Each goes quiet when the player comes within 6.5 blocks, as crickets do, and
 *     sings again once they have been 10 blocks off for three seconds. It sings on from its spot after the player leaves
 *     the cave, softer as they walk off, and is let go past 28 blocks or once the chorus has faded. Out of sight behind
 *     rock it is softer. 0.28.1 to 0.30.4 left these out, taken for the bird noises Taran
 *     asked to be rid of; they came back in 0.30.5 (Taran: "It wasn't the cricket noises. The upper caves still have
 *     bird chirps."). The chirps were the caves' water drips, a ringing tone before 0.31.2 (a soft plop since 0.31.9).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class UpperCaveSounds {
    private UpperCaveSounds() {}

    /**
     * The mod's own upper caves where crickets sing, by their ids: all but the frozen ones, the glowworms' dark halls
     * (0.46.3) and the caves close under swamps and along rivers (0.49.3), where only the water is heard.
     */
    private static final Set<String> WARM = Set.of("rootvaults", "silver_fern_rift", "ivory_root_cavern", "sinkhole", "oasis_hollow",
            "lush_fern_rift", "lush_root_cavern", "painted_caves");
    /**
     * Those of them that take the look of the land over them, the entrances (0.38.8): under cold ground they lie in snow,
     * their pools frozen over, and are cold caves, though only the Root Vaults have a frozen biome of their own (a
     * sinkhole under snowy plains is a sinkhole). Cold ground as the server finds it for them ({@link #coldLand}).
     */
    private static final Set<String> UNDER_THE_LAND = Set.of("rootvaults", "sinkhole", "oasis_hollow");
    /** The mod's frozen caves, by their ids. */
    private static final Set<String> FROZEN = Set.of("frozen_rootvaults", "frost_fern_grotto");
    /** The chorus's fade in, a share of full volume per tick: two seconds end to end, like the biomes' loops. */
    static final float FADE_IN = 1 / 40F;
    /**
     * The fastest the chorus fades out, the share of its volume left after a tick, and a last little step off each tick
     * so it ends: about 15 dB a second, even to the ear, so cut short (a dive, a teleport) it is gone in about two
     * seconds without the drop at the end of a straight fade.
     */
    static final float FALL = 0.917F, FALL_STEP = 0.002F;
    /** How far the crickets carry from where the player last heard them at their loudest, in blocks: none from here on. */
    static final double CARRY = 30;
    /**
     * How far they carry into a cold cave (0.38.8), in blocks: about 10 dB down 4 blocks in and gone to the ear about 8
     * in, where elsewhere that takes 10 and 20 ({@link #carry}).
     */
    static final double COLD_CARRY = 12;
    /** How far a ray looks for rock, in blocks. */
    private static final double REACH = 24;
    private static final double HUSH = 6.5, SING_AGAIN = 10, LET_GO = 28, NEAREST = 7, FARTHEST = 20;
    /** About how long a cricket's bout runs, its echo too (the four files run 7.4 to 8.1 seconds), in ticks. */
    private static final int BOUT = 155;

    @Nullable private static Chorus chorus;
    /** The chorus's volume, 0 to 1, as it fades toward the target. */
    private static float level;
    /** For the shot driver's "! crickets" ({@link #devLog}): the last tick's crickets here and whether it was a cold cave. */
    private static float devHere;
    private static boolean devCold;
    /** How open the cave round the player is: a running mean of the rays' lengths over REACH. */
    private static float open = 0.4F;
    private static final List<Singer> SINGERS = new ArrayList<>();
    private static int nextSearch = 40;
    /** Ticks until the chorus may be started again, should the sound engine have dropped it. */
    private static int retry;
    /** Where the crickets were last at their loudest, in this level (a new level starts it again). */
    private static final Trail TRAIL = new Trail();
    @Nullable private static ClientLevel trailLevel;
    /** The crickets close by: their volume, 0 to 1, fading out with the chorus when it is cut. */
    private static float voices;

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        // leaving the world stops every sound
        reset();
    }

    private static void reset() {
        chorus = null;
        level = 0;
        voices = 0;
        SINGERS.clear();
        TRAIL.clear();
        trailLevel = null;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel world = mc.level;
        LocalPlayer player = mc.player;
        if (world == null || player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        if (world != trailLevel) {
            // another dimension, or a world joined: nothing carries over from the last
            TRAIL.clear();
            trailLevel = world;
        }
        RandomSource random = world.random;
        Vec3 eye = player.getEyePosition();
        ERClientConfig.Crickets mode = ERClientConfig.INSTANCE.crickets.get();
        // with the ambient or master volume at nothing, play nothing at all: the sound engine drops a sound playing at
        // no volume but keeps ticking it, so starting new ones would only pile them up
        boolean audible = mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0 && mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0;
        // how loud the crickets are where the player stands, and what carries to them from where they were loudest
        float here = here(world, mode, player.position(), BlockPos.containing(eye));
        boolean cold = here <= 0 && coldCave(world, mode, player.position(), BlockPos.containing(eye));
        float carried = TRAIL.tick(eye.x, eye.y, eye.z, here, cold ? COLD_CARRY : CARRY);
        devHere = here;
        devCold = cold;
        boolean silenced = !audible || silenced(player, mode);
        float target = silenced ? 0 : carried;
        level = audible ? follow(level, target) : 0;
        if (target > 0 || level > 0) measureOpenness(world, player, eye, random);
        SoundManager sounds = mc.getSoundManager();
        if (retry > 0) retry--;
        if (level > 0.001F) {
            // the sound engine may have dropped it (a new level, a reload of the sounds): start it again, at most every
            // two seconds
            if ((chorus == null || chorus.isStopped() || !sounds.isActive(chorus)) && retry == 0) {
                if (chorus != null) chorus.end();
                chorus = new Chorus();
                sounds.play(chorus);
                retry = 40;
            }
            if (chorus != null) chorus.set(level * roomGain(open));
        } else if (chorus != null) {
            chorus.end();
            chorus = null;
        }
        singers(world, player, eye, random, sounds, mode, silenced, here >= 0.5F);
    }

    /**
     * How loud the crickets are at a spot, 0 to 1, from where it is alone: full in a cricket cave, nothing outside one.
     * The biome is looked up at {@code biomeAt} (the player's feet), as the game's own ambient sounds find it, so the
     * chorus and the biomes' loops cross at the same place; the light and the ground overhead at {@code at}.
     */
    private static float here(ClientLevel world, ERClientConfig.Crickets mode, Vec3 biomeAt, BlockPos at) {
        if (mode == ERClientConfig.Crickets.OFF || world.dimension() != Level.OVERWORLD) return 0;
        if (at.getY() < DeepWorld.packFloor()) return 0;
        Holder<Biome> biome = world.getBiomeManager().getNoiseBiomeAtPosition(biomeAt.x, biomeAt.y, biomeAt.z);
        ResourceKey<Biome> key = biome.unwrapKey().orElse(null);
        if (key != null && key.location().getNamespace().equals(ExplorationRemix.MOD_ID)) {
            String id = key.location().getPath();
            if (!WARM.contains(id)) return 0;
            return UNDER_THE_LAND.contains(id) && coldLand(world, biomeAt.x, biomeAt.z) ? 0 : 1;
        }
        if (mode != ERClientConfig.Crickets.EVERY_UPPER_CAVE) return 0;
        if (biome.is(Biomes.DEEP_DARK) || !biome.value().warmEnoughToRain(at)) return 0;
        return underground(world.getBrightness(LightLayer.SKY, at), world.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - at.getY());
    }

    /**
     * Whether a spot is in a cold cave, where crickets carry less far ({@link #COLD_CARRY}): one of the mod's frozen caves,
     * an entrance under cold ground ({@link #coldLand}), or with crickets in every upper cave one of the pack's caves
     * under it (too cold to rain), in the overworld above the old floor.
     */
    private static boolean coldCave(ClientLevel world, ERClientConfig.Crickets mode, Vec3 biomeAt, BlockPos at) {
        if (mode == ERClientConfig.Crickets.OFF || world.dimension() != Level.OVERWORLD || at.getY() < DeepWorld.packFloor()) return false;
        Holder<Biome> biome = world.getBiomeManager().getNoiseBiomeAtPosition(biomeAt.x, biomeAt.y, biomeAt.z);
        ResourceKey<Biome> key = biome.unwrapKey().orElse(null);
        if (key != null && key.location().getNamespace().equals(ExplorationRemix.MOD_ID)) {
            String id = key.location().getPath();
            return FROZEN.contains(id) || UNDER_THE_LAND.contains(id) && coldLand(world, biomeAt.x, biomeAt.z);
        }
        return mode == ERClientConfig.Crickets.EVERY_UPPER_CAVE && !biome.is(Biomes.DEEP_DARK) && !biome.value().warmEnoughToRain(at);
    }

    /**
     * Whether the land over a column is cold, as the server finds it for the caves it makes under it (SurfaceOracle,
     * whose caves under cold ground are snowed in): a biome snow falls on wherever it lies, or one cold enough to snow on
     * the ground here. The land's biome is the column's at the top of the world, high over every cave (there the game
     * gives a column its surface biome), as the entrances' own biomes reach up to under the ground and a sinkhole's
     * open pit holds its biome far below the land round it.
     */
    static boolean coldLand(ClientLevel world, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        Holder<Biome> land = world.getNoiseBiome(QuartPos.fromBlock(bx), QuartPos.fromBlock(world.getMaxBuildHeight() - 1), QuartPos.fromBlock(bz));
        if (SurfaceOracle.snowy(land)) return true;
        return land.value().coldEnoughToSnow(new BlockPos(bx, world.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz), bz));
    }

    /** Dev (the shot driver's "! crickets"): the biome at the player's feet, the land over them, and the crickets there. */
    public static void devLog(Minecraft mc) {
        ClientLevel world = mc.level;
        LocalPlayer player = mc.player;
        if (world == null || player == null) return;
        Vec3 at = player.position();
        String biome = world.getBiomeManager().getNoiseBiomeAtPosition(at.x, at.y, at.z).unwrapKey().map(k -> k.location().toString()).orElse("?");
        String land = world.getNoiseBiome(QuartPos.fromBlock(Mth.floor(at.x)), QuartPos.fromBlock(world.getMaxBuildHeight() - 1),
                QuartPos.fromBlock(Mth.floor(at.z))).unwrapKey().map(k -> k.location().toString()).orElse("?");
        ExplorationRemix.LOGGER.info(String.format(java.util.Locale.ROOT,
                "[shots] crickets: at %.1f %.1f %.1f in %s under %s (cold land %s): here %.2f, cold cave %s, playing %.3f",
                at.x, at.y, at.z, biome, land, coldLand(world, at.x, at.z), devHere, devCold, level));
    }

    /** Whether the crickets go quiet wherever the player is: switched off, the player dead, or their head under water. */
    private static boolean silenced(LocalPlayer player, ERClientConfig.Crickets mode) {
        return mode == ERClientConfig.Crickets.OFF || !player.isAlive()
                || player.isEyeInFluid(FluidTags.WATER) || player.isEyeInFluid(FluidTags.LAVA);
    }

    /**
     * How much of the crickets' volume carries {@code d} blocks from where the player last heard them at their loudest:
     * all of it there, then softer with every block, more steeply the farther off (about 5 dB down 5 blocks out, 11 at 10,
     * 18 at 15, 29 at 20), and none from {@link #CARRY} on. Walking out of a cave that is a fade over four or five seconds.
     */
    static float carry(double d) { return carry(d, CARRY); }

    /** As {@link #carry(double)}, gone from {@code reach} blocks on (less far into a cold cave, {@link #COLD_CARRY}). */
    static float carry(double d, double reach) {
        if (!(d < reach)) return 0;
        float x = (float) Math.max(0, 1 - d / reach);
        return x * x * x;
    }

    /**
     * The chorus's volume a tick on, from {@code level} toward {@code target}: up by {@link #FADE_IN} a tick at most,
     * down by {@link #FALL} at most. A player walking out of a cave lowers the target more slowly than that, so the
     * chorus keeps to it; a dive or a teleport cuts it, and the chorus falls away evenly over about two seconds.
     */
    static float follow(float level, float target) {
        if (target >= level) return Math.min(target, level + FADE_IN);
        return Math.max(target, level * FALL - FALL_STEP);
    }

    /**
     * Where the crickets were last at their loudest round the player, and how loud they were there: from that spot they
     * carry ({@link #carry}), so a player leaving a cricket cave hears them fade as they walk off rather than stop at its
     * edge, and a step back in brings them up again. Wherever they are as loud as what carries there, or louder, the
     * spot moves to the player, so inside a cave it keeps up with them.
     */
    static final class Trail {
        private boolean set;
        private double x, y, z;
        private float loudest;

        /** How loud the crickets are at the player's spot, 0 to 1, given how loud they are there alone ({@code here}). */
        float tick(double px, double py, double pz, float here) { return tick(px, py, pz, here, CARRY); }

        /** As {@link #tick(double, double, double, float)}, the crickets carrying {@code reach} blocks to the player's spot. */
        float tick(double px, double py, double pz, float here, double reach) {
            float carried = 0;
            if (set) {
                double dx = px - x, dy = py - y, dz = pz - z;
                carried = loudest * carry(Math.sqrt(dx * dx + dy * dy + dz * dz), reach);
            }
            if (here > 0 && here >= carried) {
                set = true;
                x = px;
                y = py;
                z = pz;
                loudest = here;
                return here;
            }
            if (carried <= 0) set = false;
            return carried;
        }

        void clear() { set = false; }
    }

    /**
     * How far underground a spot in one of the pack's caves is, for the chorus, 0 to 1: from the sky light at the eyes
     * (sky light, not daylight, so the same by night: none from 2 down, full from 7 up) and how many blocks of ground lie
     * over them (none from 14 up, all from 6 down), so it fades in past a cave's mouth and never plays on the surface or
     * under a tree.
     */
    static float underground(int skyLight, int depth) {
        return smooth((7 - skyLight) / 5F) * smooth((depth - 6) / 8F);
    }

    /** The chorus's volume for how open the cave is: about half in a tight tunnel, full in a big cave. */
    static float roomGain(float open) {
        return 0.55F + 0.45F * smooth((open - 0.12F) / 0.38F);
    }

    /** One ray a tick in a random direction: how far the rock is, averaged over about a second. */
    private static void measureOpenness(ClientLevel world, LocalPlayer player, Vec3 eye, RandomSource random) {
        Vec3 dir = randomDirection(random);
        BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(dir.scale(REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double d = hit.getType() == HitResult.Type.MISS ? REACH : hit.getLocation().distanceTo(eye);
        open += ((float) (d / REACH) - open) * 0.05F;
    }

    // ================================================================================================ crickets close by

    /**
     * The crickets close by. They sing on while the chorus plays at all, after the player has left their cave too, each
     * from its spot on the rock, so the game makes it softer as the player walks off; they fade out with the chorus when
     * it is cut (under water, on dying) and once it has faded away. New ones are found only in a cricket cave
     * ({@code inCave}) once its chorus is up.
     */
    private static void singers(ClientLevel world, LocalPlayer player, Vec3 eye, RandomSource random, SoundManager sounds,
                                ERClientConfig.Crickets mode, boolean silenced, boolean inCave) {
        boolean sing = !silenced && level > 0.001F && ERClientConfig.INSTANCE.nearCrickets.get();
        voices = Mth.clamp(voices + (sing ? FADE_IN : -2 * FADE_IN), 0, 1);
        for (int i = SINGERS.size() - 1; i >= 0; i--) {
            Singer s = SINGERS.get(i);
            double d = s.pos.distanceTo(eye);
            if (voices <= 0 || d > LET_GO) {
                s.quiet();
                SINGERS.remove(i);
                continue;
            }
            s.tick(world, player, eye, d, random, sounds, sing);
        }
        if (!sing || !inCave || level < 0.5F) {
            nextSearch = 40;
            return;
        }
        // two only in a big cave: two in every cave, with short rests, chirped in about half the seconds of a recording
        // of the game, too busy for the soft chorus
        int most = open > 0.45F ? 2 : 1;
        if (SINGERS.size() < most && --nextSearch <= 0) {
            nextSearch = 20 + random.nextInt(40);
            for (int k = 0; k < 3; k++) {
                Vec3 spot = findSpot(world, player, eye, random, mode);
                if (spot != null) {
                    SINGERS.add(new Singer(spot, 0.92F + 0.16F * random.nextFloat(), 20 + random.nextInt(80)));
                    break;
                }
            }
        }
    }

    /**
     * A spot on the rock in sight of the player for a cricket: where a random ray first meets a block 7 to 20 blocks off,
     * just off its face, in dry air, in the dark (not at a cave's mouth), in the cricket cave (not the tunnel past its
     * edge, where it would sing on behind a player leaving by it), and not by another cricket. Null if this ray found
     * none.
     */
    @Nullable
    private static Vec3 findSpot(ClientLevel world, LocalPlayer player, Vec3 eye, RandomSource random, ERClientConfig.Crickets mode) {
        Vec3 dir = randomDirection(random);
        BlockHitResult hit = world.clip(new ClipContext(eye, eye.add(dir.scale(FARTHEST)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        double d = hit.getLocation().distanceTo(eye);
        if (d < NEAREST) return null;
        BlockPos air = hit.getBlockPos().relative(hit.getDirection());
        if (!world.getFluidState(hit.getBlockPos()).isEmpty() || !world.getFluidState(air).isEmpty()) return null;
        if (world.getBrightness(LightLayer.SKY, air) > 4) return null;
        Vec3 spot = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.3));
        if (here(world, mode, spot, air) < 0.5F) return null;
        for (Singer s : SINGERS) if (s.pos.distanceToSqr(spot) < 36) return null;
        return spot;
    }

    private static Vec3 randomDirection(RandomSource random) {
        double y = random.nextDouble() * 2 - 1, a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - y * y);
        return new Vec3(r * Math.cos(a), y, r * Math.sin(a));
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    /**
     * Whether a cricket near the player may sing, tick by tick, from how far off the player is: it goes quiet the moment
     * the player comes within {@link #HUSH} blocks and sings again only once they have kept more than {@link #SING_AGAIN}
     * blocks off for three seconds. In between it stays quiet, so a player at the edge never sets it chirping and
     * stopping.
     */
    static final class Hush {
        /** What a tick changed. */
        enum Change { NONE, FELL_QUIET, MAY_SING }

        /** Ticks the player must keep away before the cricket sings again. */
        static final int AWAY_TICKS = 60;
        private boolean quiet;
        private int away;

        Change tick(double d) {
            if (d < HUSH) {
                away = 0;
                if (quiet) return Change.NONE;
                quiet = true;
                return Change.FELL_QUIET;
            }
            if (!quiet) return Change.NONE;
            away = d > SING_AGAIN ? away + 1 : 0;
            if (away <= AWAY_TICKS) return Change.NONE;
            quiet = false;
            away = 0;
            return Change.MAY_SING;
        }

        boolean quiet() { return quiet; }
    }

    /** One cricket on the rock near the player: sings in bouts, goes quiet as the player comes close. */
    private static final class Singer {
        final Vec3 pos;
        final float pitch;
        final Hush hush = new Hush();
        @Nullable Voice voice;
        int rest, sightCheck;
        float muffle = 1;

        Singer(Vec3 pos, float pitch, int rest) {
            this.pos = pos;
            this.pitch = pitch;
            this.rest = rest;
        }

        /** A tick of this cricket; it starts a new bout only while {@code mayStart}. */
        void tick(ClientLevel world, LocalPlayer player, Vec3 eye, double d, RandomSource random, SoundManager sounds, boolean mayStart) {
            switch (hush.tick(d)) {
                case FELL_QUIET -> quiet();
                // a moment's wait before it starts again, as if it were making sure
                case MAY_SING -> rest = 40 + random.nextInt(80);
                case NONE -> {}
            }
            // behind rock it is muffled (blocks' and ambient sounds pass through rock in the game unless a mod muffles them)
            if (--sightCheck <= 0) {
                sightCheck = 20;
                BlockHitResult hit = world.clip(new ClipContext(eye, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
                muffle = hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(pos) > 1.0 ? 0.35F : 1;
            }
            if (voice != null) {
                voice.muffle = muffle;
                if (voice.isStopped() || !sounds.isActive(voice)) {
                    // a bout ended: rest a while before the next, four to sixteen seconds, so it never drowns the chorus;
                    // with two in a big cave each rests twice that and a bout more, so each sings half as often as a
                    // lone one and the cave hears bouts about as often as from one (twice the rest alone would leave
                    // each singing more than half as often, a bout running about as long as a rest)
                    voice = null;
                    int n = Math.max(1, SINGERS.size());
                    rest = (80 + random.nextInt(240)) * n + BOUT * (n - 1);
                }
            } else if (mayStart && !hush.quiet() && --rest <= 0) {
                voice = new Voice(pos, pitch, muffle);
                sounds.play(voice);
            }
        }

        /** Stops singing at once, as a cricket does, with a moment's fade so it never clicks. */
        void quiet() {
            if (voice != null) voice.fadeOut();
            voice = null;
        }
    }

    /** The chorus round the listener: a looping stereo bed whose volume this class sets each tick. */
    private static final class Chorus extends AbstractTickableSoundInstance {
        Chorus() {
            super(ERSounds.UPPER_CRICKETS.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        void set(float v) { volume = v; }

        void end() { stop(); }

        @Override
        public void tick() {}

        @Override
        public boolean canStartSilent() { return true; }
    }

    /** A bout of a nearby cricket, at its spot on the rock. */
    private static final class Voice extends AbstractTickableSoundInstance {
        float muffle;
        private float gain;
        private boolean fading;

        Voice(Vec3 at, float pitch, float muffle) {
            super(ERSounds.UPPER_CRICKET.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            x = at.x;
            y = at.y;
            z = at.z;
            this.pitch = pitch;
            this.muffle = muffle;
            gain = muffle;
            volume = gain * voices;
            looping = false;
            delay = 0;
            relative = false;
            attenuation = Attenuation.LINEAR;
        }

        void fadeOut() { fading = true; }

        @Override
        public void tick() {
            if (fading) {
                gain -= 0.25F;
                if (gain <= 0) {
                    volume = 0;
                    stop();
                    return;
                }
            } else {
                gain += Mth.clamp(muffle - gain, -0.08F, 0.08F);
            }
            // not the chorus's volume, which falls as the player walks off: the game already makes a cricket on the
            // rock softer with distance
            volume = gain * voices;
        }

        @Override
        public boolean canStartSilent() { return true; }
    }
}

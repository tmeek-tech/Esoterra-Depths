package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.DeepWorld;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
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
import java.util.Set;

/**
 * The Upper Caves' crickets (0.20.9, Taran: "Change bird noises in the Upper Caves to calm, atmospheric cricket
 * noises"), on each client. The biomes cannot play them, since most of the layer is the pack's own caves, which take the
 * biome of the land above. 0.28.1 (Taran: "remove ... the bird noises in the upper caves"): the single crickets that sang
 * now and then from the rock near the player (0.20.9 to 0.28.0), slow pure chirps that read as a bird calling, are gone;
 * the chorus stays:
 * <ul>
 *     <li><b>The chorus</b> ({@code ambient.upper.crickets}): a stereo bed, a soft far chorus of tree crickets echoing
 *     round the cave (Taran chose it alone, with no nearer chirpers in the loop), played round the listener in an upper
 *     cave. In the mod's own warm upper caves (Root Vaults, Silver Fern Rift, Ivory Root Cavern, sinkholes, oasis
 *     hollows) anywhere, where the birds were (Taran's pick, the default since 0.21.1); with
 *     {@code cricketCaves = EVERY_UPPER_CAVE} also in
 *     the pack's caves above the first band once the player is well underground (no sky light at the eyes, the surface 6
 *     to 14 blocks or more above them). Never in the cold (crickets fall silent there: the frozen caves have their own
 *     draft and ice), in the deep dark, under water or below the first band. It fades in and out over two seconds, as the
 *     biomes' loops do, and is softer in tight tunnels than in big caves: one ray a tick round the player measures how
 *     open the cave is.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class UpperCaveSounds {
    private UpperCaveSounds() {}

    /** The mod's own upper caves where crickets sing, by their ids: all but the frozen ones. */
    private static final Set<String> WARM = Set.of("rootvaults", "silver_fern_rift", "ivory_root_cavern", "sinkhole", "oasis_hollow");
    /** The chorus's fade, a share of full volume per tick: two seconds end to end, like the biomes' loops. */
    private static final float FADE = 1 / 40F;
    /** How far a ray looks for rock, in blocks. */
    private static final double REACH = 24;

    @Nullable private static Chorus chorus;
    /** The chorus's volume, 0 to 1, as it fades toward the target. */
    private static float level;
    /** How open the cave round the player is: a running mean of the rays' lengths over REACH. */
    private static float open = 0.4F;
    /** Ticks until the chorus may be started again, should the sound engine have dropped it. */
    private static int retry;

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        // leaving the world stops every sound
        chorus = null;
        level = 0;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel world = mc.level;
        LocalPlayer player = mc.player;
        if (world == null || player == null) {
            chorus = null;
            level = 0;
            return;
        }
        if (mc.isPaused()) return;
        RandomSource random = world.random;
        Vec3 eye = player.getEyePosition();
        // with the ambient or master volume at nothing, play nothing at all: the sound engine drops a sound playing at
        // no volume but keeps ticking it, so starting new ones would only pile them up
        boolean audible = mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0 && mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0;
        float target = audible ? target(world, player, eye) : 0;
        level = audible ? level + Mth.clamp(target - level, -FADE, FADE) : 0;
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
    }

    /** How loud the chorus should be where the player stands, 0 to 1. */
    private static float target(ClientLevel world, LocalPlayer player, Vec3 eye) {
        ERClientConfig.Crickets mode = ERClientConfig.INSTANCE.crickets.get();
        if (mode == ERClientConfig.Crickets.OFF || world.dimension() != Level.OVERWORLD || !player.isAlive()) return 0;
        if (player.isEyeInFluid(FluidTags.WATER) || player.isEyeInFluid(FluidTags.LAVA)) return 0;
        BlockPos at = BlockPos.containing(eye);
        if (at.getY() < DeepWorld.packFloor()) return 0;
        // the biome as the game's own ambient sounds find it, so the chorus and the biomes' loops cross at the same place
        Holder<Biome> biome = world.getBiomeManager().getNoiseBiomeAtPosition(player.getX(), player.getY(), player.getZ());
        ResourceKey<Biome> key = biome.unwrapKey().orElse(null);
        if (key != null && key.location().getNamespace().equals(ExplorationRemix.MOD_ID)) return WARM.contains(key.location().getPath()) ? 1 : 0;
        if (mode != ERClientConfig.Crickets.EVERY_UPPER_CAVE) return 0;
        if (biome.is(Biomes.DEEP_DARK) || !biome.value().warmEnoughToRain(at)) return 0;
        return underground(world.getBrightness(LightLayer.SKY, at), world.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - at.getY());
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

    private static Vec3 randomDirection(RandomSource random) {
        double y = random.nextDouble() * 2 - 1, a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - y * y);
        return new Vec3(r * Math.cos(a), y, r * Math.sin(a));
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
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
}

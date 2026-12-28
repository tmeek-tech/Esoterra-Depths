package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Fireflies over the Mistfens (0.44.1): from dusk to dawn, on dry nights, small lights of a soft light blue wander low
 * over the reeds and the dark pools, each glowing up and going dark again in its own slow time. Client setting
 * {@code lands.fenFireflies}, and fewer with the game's own Particles option turned down. The caves' blue fireflies are
 * swarms with a mind of their own ({@code creature.FireflySwarm}); these are only seen. Since 0.46.2 a few of them fly over
 * the swamps' other lands too.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class FenFireflies {
    private static final ResourceKey<Biome> MISTFENS = land("mistfens"), REED_MARSH = land("reed_marsh"), CYPRESS_SWAMP = land("cypress_swamp");

    private static ResourceKey<Biome> land(String name) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, name));
    }

    /** How far from the camera they are, and how high over the ground or the water they fly at most. */
    static final int REACH = 44;
    static final float HIGH = 4.5F;
    /** The chance each tick of one more, where all the land round is fen: about this many times 400 fly at once. */
    static final float RATE = 0.5F;
    /** Past this far off they look no smaller: a light in the dark stays a point of light. */
    static final float POINT = 11;

    private FenFireflies() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ERClientConfig.INSTANCE.fenFireflies.get()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        RandomSource r = level.random;
        if (r.nextFloat() >= RATE * night(level) * SmokeBudget.nearShare()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double a = r.nextDouble() * Math.PI * 2, d = 3 + (REACH - 3) * Math.sqrt(r.nextDouble());
        int x = Mth.floor(eye.x + d * Math.cos(a)), z = Mth.floor(eye.z + d * Math.sin(a));
        // (the client is never sent the height maps that leave out the leaves, so the ground is looked for)
        BlockPos over = Math.abs(eye.y - level.getSeaLevel()) > REACH ? null : SwampMist.surface(level, x, z, level.getSeaLevel());
        if (over == null || r.nextFloat() >= share(level.getBiome(over))) return;
        level.addAlwaysVisibleParticle(ERParticles.FEN_FIREFLY.get(), true, x + r.nextDouble(),
                over.getY() + 0.4 + (HIGH - 1) * r.nextDouble() * r.nextDouble(), z + r.nextDouble(), 0, over.getY(), 0);
    }

    /** The share of the fens' own fireflies another land of the swamps has: fewer in the open ones, few in the cypresses' dark. */
    private static float share(Holder<Biome> land) {
        if (land.is(MISTFENS)) return 1;
        if (land.is(REED_MARSH)) return 0.6F;
        return land.is(Biomes.SWAMP) ? 0.5F : land.is(CYPRESS_SWAMP) || land.is(Biomes.MANGROVE_SWAMP) ? 0.25F : 0;
    }

    /** How many of them are out: all through the dark, fewer in the dusk and before dawn, none by day or in rain. */
    static float night(ClientLevel level) {
        float sun = Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI);
        return Mth.clamp((0.12F - sun) / 0.3F, 0, 1) * (1 - level.getRainLevel(1));
    }

    static final class Firefly extends TextureSheetParticle {
        private final double ground;
        private final float beat, phase, turn;
        private double bearing = random.nextDouble() * Math.PI * 2;

        Firefly(ClientLevel level, double x, double y, double z, double ground, SpriteSet sprites) {
            super(level, x, y, z);
            hasPhysics = false;
            gravity = 0;
            lifetime = 280 + random.nextInt(260);
            this.ground = ground;
            beat = 70 + 60 * random.nextFloat();
            phase = random.nextFloat();
            turn = 0.05F + 0.06F * random.nextFloat();
            quadSize = 0.17F + 0.07F * random.nextFloat();
            alpha = 0;
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (age++ >= lifetime) {
                remove();
                return;
            }
            bearing += turn * (random.nextDouble() - 0.5) * 4;
            double speed = 0.018 + 0.014 * Math.sin(age / 31.0 + 6 * phase);
            double rise = 0.012 * Math.sin(age / 23.0 + 9 * phase) + 0.002 * (ground + 1.6 - y);
            setPos(x + speed * Math.cos(bearing), Math.max(ground + 0.25, y + rise), z + speed * Math.sin(bearing));
            // a slow swell of light, dark for about a third of its time
            float t = Mth.frac(age / beat + phase), swell = Mth.clamp(1.35F * Mth.sin(t * Mth.PI) - 0.35F, 0, 1);
            alpha = swell * swell * (3 - 2 * swell) * Math.min(1, Math.min(age, lifetime - age) / 30F);
        }

        @Override
        public float getQuadSize(float partial) {
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            return quadSize * (float) Math.max(1, Math.sqrt(eye.distanceToSqr(x, y, z)) / POINT);
        }

        @Override
        public int getLightColor(float partial) { return 0xF000F0; }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }
    }

    /** Its speed's middle number is the height of the ground under it; 0, as from a command, is a block below it. */
    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new Firefly(level, x, y, z, dy == 0 ? y - 1 : dy, sprites);
        }
    }
}

package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERParticles;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/**
 * Mist lying over the cypress swamps' still water (0.43.3): long low banks, knee to head high, that form over the water
 * and the low ground beside it, drift a few blocks and thin away. Some by day under the trees, twice as much by night and
 * in rain. Particles rather than fog, so the far land and its horizon stay as they are. Client setting
 * {@code lands.swampMist}, and thinned by the game's own Particles option.
 *
 * <p>0.44.0: clouds drifting among the Cloud Forest's trees, larger and fainter and at any height from the ground to the
 * crowns, and a little mist over the Fern Gullies' streams.
 *
 * <p>0.44.1: the Mistfens lie under it all day: the same low banks, and over them veils, wide and faint and taller than a
 * walker, out to {@value #FAR} blocks, so that the fen pales away with the distance.
 *
 * <p>0.44.2: the clouds are round and face the screen. As long sheets turned only about the upright they ran to a point
 * across the view, like the streaks of a thing in motion.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class SwampMist {
    private static final ResourceKey<Biome> CYPRESS_SWAMP = land("cypress_swamp"), CLOUD_FOREST = land("cloud_forest"),
            FERN_GULLIES = land("fern_gullies"), MISTFENS = land("mistfens");

    private static ResourceKey<Biome> land(String name) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, name));
    }

    /** Banks form this near the camera, in blocks, and are gone from sight a little farther out. */
    static final int REACH = 38;
    /** Places looked at each tick for a bank to form. */
    static final int TRIES = 2;
    /** The share of the places on dry ground that hold one, and how far over the sea the mist still lies. */
    static final float ASHORE = 0.4F;
    static final int RISE = 4;
    /** How far over and under the eye the ground of the hills is looked for, and how high over it a cloud may hang. */
    static final int UP = 16, DOWN = 34, HANG = 11;
    /** How far out the fens' veils form, and one tick in how many a place is looked for. */
    static final int FAR = 88, VEIL = 5;
    /** The three looks a particle comes in, told apart by the first number of its speed. */
    static final int LOW = 0, CLOUD = 1, VEILED = 2;

    private SwampMist() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !ERClientConfig.INSTANCE.swampMist.get()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int sea = level.getSeaLevel();
        RandomSource r = level.random;
        float share = SmokeBudget.nearShare(), thick = thickness(level);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < TRIES; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = REACH * Math.sqrt(r.nextDouble());
            int x = Mth.floor(eye.x + d * Math.cos(a)), z = Mth.floor(eye.z + d * Math.sin(a));
            Holder<Biome> land = level.getBiome(p.set(x, Math.max(sea, Mth.floor(eye.y)), z));
            boolean fen = land.is(MISTFENS);
            if (fen || land.is(CYPRESS_SWAMP)) {
                if (Math.abs(eye.y - sea) > 2 * REACH || r.nextFloat() >= share * (fen ? Math.max(thick, 0.7F) : thick)) continue;
                BlockPos over = surface(level, x, z, sea);
                if (over == null || !water(level, over) && r.nextFloat() >= ASHORE || !level.getBiome(over).is(fen ? MISTFENS : CYPRESS_SWAMP)) continue;
                level.addAlwaysVisibleParticle(ERParticles.SWAMP_MIST.get(), true, x + r.nextDouble(), over.getY(), z + r.nextDouble(), LOW, 0, 0);
            } else if (land.is(CLOUD_FOREST) || land.is(FERN_GULLIES)) {
                boolean cloud = land.is(CLOUD_FOREST);
                if (r.nextFloat() >= share * (cloud ? 0.25F + 0.25F * thick : thick)) continue;
                BlockPos over = floor(level, x, z, Mth.floor(eye.y));
                if (over == null || !cloud && !water(level, over)) continue;
                double high = cloud ? HANG * r.nextDouble() * r.nextDouble() : 0;
                level.addAlwaysVisibleParticle(ERParticles.SWAMP_MIST.get(), true, x + r.nextDouble(), over.getY() + high, z + r.nextDouble(), cloud ? CLOUD : LOW, 0, 0);
            }
        }
        if (r.nextInt(VEIL) == 0 && Math.abs(eye.y - sea) < FAR && r.nextFloat() < share * Math.max(thick, 0.7F)) {
            double a = r.nextDouble() * Math.PI * 2, d = FAR * Math.sqrt(r.nextDouble());
            int x = Mth.floor(eye.x + d * Math.cos(a)), z = Mth.floor(eye.z + d * Math.sin(a));
            BlockPos over = level.getBiome(p.set(x, sea, z)).is(MISTFENS) ? surface(level, x, z, sea) : null;
            if (over != null) level.addAlwaysVisibleParticle(ERParticles.SWAMP_MIST.get(), true, x + r.nextDouble(), over.getY(), z + r.nextDouble(), VEILED, 0, 0);
        }
    }

    private static boolean water(ClientLevel level, BlockPos over) { return level.getFluidState(over.below()).is(FluidTags.WATER); }

    /** The open block over the ground of a hill's column, looked for under the crowns round the eye's height; null in a cave. */
    private static BlockPos floor(ClientLevel level, int x, int z, int eye) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = eye + UP; y >= eye - DOWN; y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.getFluidState().isEmpty() && (!s.blocksMotion() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS))) continue;
            BlockPos over = p.above().immutable();
            return y == eye + UP || level.getBrightness(LightLayer.SKY, over) < 4 ? null : over;
        }
        return null;
    }

    /** How much mist there is, half at noon under a clear sky to all of it at night or in rain. */
    static float thickness(ClientLevel level) {
        float sun = Mth.cos(level.getTimeOfDay(1) * Mth.TWO_PI);
        return Math.max(Mth.clamp(0.75F - 0.6F * sun, 0.5F, 1), 0.5F + 0.5F * level.getRainLevel(1));
    }

    /** The open block over the water or the low ground of a column, or null where it stands too high for mist or is built over. */
    static BlockPos surface(ClientLevel level, int x, int z, int sea) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = sea + RISE; y >= sea - 1; y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.getFluidState().isEmpty() && !s.blocksMotion()) continue;
            return y == sea + RISE ? null : p.above().immutable();
        }
        return null;
    }

    /** One bank of mist, turned to face the camera about the upright only, so it lies level from wherever it is seen; or one round cloud. */
    public static final class Bank extends TextureSheetParticle {
        /** Ticks to form and to thin away. */
        private static final float FORM = 90, THIN = 140;
        private final float half, tall, most, phase, reach;
        private final double low;
        private final boolean cloud;

        /** @param look {@link #CLOUD} as tall as it is wide to each side, the larger the fainter; {@link #VEILED} longer, taller and fainter than a bank on the water */
        Bank(ClientLevel level, double x, double y, double z, int look, SpriteSet sprites) {
            super(level, x, y, z);
            hasPhysics = false;
            gravity = 0;
            lifetime = 420 + random.nextInt(420);
            cloud = look == CLOUD;
            boolean veil = look == VEILED;
            half = veil ? 8 + 6 * random.nextFloat() : cloud ? 3 + 5 * random.nextFloat() : 2.6F + 2.2F * random.nextFloat();
            tall = half * (veil ? 0.32F + 0.18F * random.nextFloat() : cloud ? 0.9F + 0.2F * random.nextFloat() : 0.34F + 0.16F * random.nextFloat());
            most = veil ? 0.14F + 0.12F * random.nextFloat() : cloud ? 0.44F - 0.03F * half + 0.06F * random.nextFloat() : 0.26F + 0.2F * random.nextFloat();
            reach = veil ? FAR : REACH;
            phase = random.nextFloat() * Mth.TWO_PI;
            low = y - 0.08 - 0.1 * random.nextFloat();
            // One slow wind for the whole swamp, turning over the hours, and each bank a little its own way.
            double bearing = level.getGameTime() / 6000.0 + 0.9 * (random.nextDouble() - 0.5), speed = 0.004 + 0.007 * random.nextDouble();
            xd = speed * Math.cos(bearing);
            yd = 0;
            zd = speed * Math.sin(bearing);
            float g = 0.86F + 0.1F * random.nextFloat();
            // the fens' is a shade bluer
            if (veil) setColor(g * 0.93F, g * 0.98F, g * 1.02F);
            else setColor(g * 0.96F, g, g * 0.97F);
            alpha = 0;
            // the particle's sprites: four banks, then four clouds
            setSprite(sprites.get(random.nextInt(4) + (look == LOW ? 0 : 4), 7));
            setSize(2 * half, tall);
            setPos(x, low, z);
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
            setPos(x + xd, low + 0.07 * Math.sin(age / 60.0 + phase), z + zd);
            alpha = most * Math.min(1, Math.min(age / FORM, (lifetime - age) / THIN));
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partial) {
            Vec3 eye = camera.getPosition();
            float dx = (float) (Mth.lerp(partial, xo, x) - eye.x), dy = (float) (Mth.lerp(partial, yo, y) - eye.y),
                    dz = (float) (Mth.lerp(partial, zo, z) - eye.z);
            float d = Mth.sqrt(dx * dx + dz * dz);
            // Never a sheet across the eyes, and none that starts or ends at the edge of the reach.
            float a = alpha * Mth.clamp((reach + 6 - d) / 12, 0, 1);
            int light = getLightColor(partial);
            if (cloud) {
                Vector3f left = camera.getLeftVector(), up = camera.getUpVector(), look = camera.getLookVector();
                // by how far it is ahead and not how far away: a wide one right beside the eyes would fill the screen
                a *= Mth.clamp((dx * look.x() + (dy + tall / 2) * look.y() + dz * look.z() - 2) / 6, 0, 1);
                if (a < 0.02F) return;
                float lx = left.x() * half, ly = left.y() * half, lz = left.z() * half, ux = up.x() * tall, uy = up.y() * tall, uz = up.z() * tall;
                corner(buffer, dx - lx, dy - ly, dz - lz, getU1(), getV1(), a, light);
                corner(buffer, dx - lx + ux, dy - ly + uy, dz - lz + uz, getU1(), getV0(), a, light);
                corner(buffer, dx + lx + ux, dy + ly + uy, dz + lz + uz, getU0(), getV0(), a, light);
                corner(buffer, dx + lx, dy + ly, dz + lz, getU0(), getV1(), a, light);
                return;
            }
            a *= Mth.clamp((d - 2.5F) / (reach == FAR ? 12 : 5), 0, 1);
            if (a < 0.02F) return;
            float sx = -dz / d * half, sz = dx / d * half;
            corner(buffer, dx - sx, dy, dz - sz, getU1(), getV1(), a, light);
            corner(buffer, dx - sx, dy + tall, dz - sz, getU1(), getV0(), a, light);
            corner(buffer, dx + sx, dy + tall, dz + sz, getU0(), getV0(), a, light);
            corner(buffer, dx + sx, dy, dz + sz, getU0(), getV1(), a, light);
        }

        private void corner(VertexConsumer buffer, float px, float py, float pz, float u, float v, float a, int light) {
            buffer.vertex(px, py, pz).uv(u, v).color(rCol, gCol, bCol, a).uv2(light).endVertex();
        }

        @Override
        public ParticleRenderType getRenderType() { return SHEET; }
    }

    /** Blended, seen from both sides and never written to depth, so banks lie through one another without an edge. */
    private static final ParticleRenderType SHEET = new ParticleRenderType() {
        @Override
        public void begin(BufferBuilder b, TextureManager textures) {
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(Tesselator t) {
            t.end();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }

        @Override
        public String toString() { return "ESOTERRA_DEPTHS_SWAMP_MIST"; }
    };

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new Bank(level, x, y, z, (int) Math.round(dx), sprites);
        }
    }
}

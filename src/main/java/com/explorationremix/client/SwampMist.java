package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.rune.aura.AuraDraw;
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
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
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
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.io.IOException;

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
 *
 * <p>0.46.1 (Taran: "fix the mist that looks like lines"): so did the low banks and the veils from any height, each showing
 * its edge, all of them together arcs of streaks round the point under the eye. Now each bank lies flat on the water as
 * well, a soft round patch as wide as it is long, and the upright sheet gives way to that patch the steeper it is looked
 * down on. And over the Fern Gullies' streams only, no longer out over the open sea they run into.
 *
 * <p>0.46.2: over the open swamp, the reed marshes and the mangroves too, thinner ({@link #swamp}). And drawn with a shader of
 * its own ({@link #register}), so that a patch thins away to nothing: the game's own leaves out whatever is fainter than a
 * tenth, which gave each patch an edge, plain to see on the swamps' dark water.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class SwampMist {
    private static final ResourceKey<Biome> CYPRESS_SWAMP = land("cypress_swamp"), CLOUD_FOREST = land("cloud_forest"),
            FERN_GULLIES = land("fern_gullies"), MISTFENS = land("mistfens"), REED_MARSH = land("reed_marsh");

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
    /** A gully's water counts as a stream's where it has a bank within so many blocks on two sides facing each other. */
    static final int STREAM = 7;

    /** The mist's own shader, and whether this frame's mist is drawn with it. */
    private static ShaderInstance shader;
    private static boolean soft;

    private SwampMist() {}

    /** RegisterShadersEvent (mod bus, from ClientSetup): the mist's shader, again at each resource reload. */
    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(ExplorationRemix.MOD_ID, "swamp_mist"), DefaultVertexFormat.PARTICLE), s -> shader = s);
        } catch (IOException | RuntimeException e) {
            shader = null;
            ExplorationRemix.LOGGER.warn("The mist's shader did not load: it is drawn as the game's particles are", e);
        }
    }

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
            float swamp = swamp(land, thick);
            if (swamp > 0) {
                if (Math.abs(eye.y - sea) > 2 * REACH || r.nextFloat() >= share * swamp) continue;
                BlockPos over = surface(level, x, z, sea);
                if (over == null || !water(level, over) && r.nextFloat() >= ASHORE || swamp(level.getBiome(over), thick) == 0) continue;
                level.addAlwaysVisibleParticle(ERParticles.SWAMP_MIST.get(), true, x + r.nextDouble(), over.getY(), z + r.nextDouble(), LOW, 0, 0);
            } else if (land.is(CLOUD_FOREST) || land.is(FERN_GULLIES)) {
                boolean cloud = land.is(CLOUD_FOREST);
                if (r.nextFloat() >= share * (cloud ? 0.25F + 0.25F * thick : thick)) continue;
                BlockPos over = floor(level, x, z, Mth.floor(eye.y));
                if (over == null || !cloud && !(water(level, over) && banked(level, over))) continue;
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

    /**
     * How much mist a land of the swamps lies under, 0 for any other land. All of them since 0.46.2, as they are one swamp: the
     * most in the fens, whatever the hour, and the least where the trees stand open.
     */
    private static float swamp(Holder<Biome> land, float thick) {
        if (land.is(MISTFENS)) return Math.max(thick, 0.7F);
        if (land.is(CYPRESS_SWAMP)) return thick;
        if (land.is(REED_MARSH)) return 0.8F * thick;
        return land.is(Biomes.SWAMP) ? 0.65F * thick : land.is(Biomes.MANGROVE_SWAMP) ? 0.5F * thick : 0;
    }

    private static boolean water(ClientLevel level, BlockPos over) { return level.getFluidState(over.below()).is(FluidTags.WATER); }

    /** Whether the water under this block lies between two banks, as a stream's does and the open sea's does not. */
    private static boolean banked(ClientLevel level, BlockPos over) {
        for (int k = 0; k < 4; k++) if (bank(level, over, AXES[k][0], AXES[k][1]) && bank(level, over, -AXES[k][0], -AXES[k][1])) return true;
        return false;
    }

    private static final int[][] AXES = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private static boolean bank(ClientLevel level, BlockPos over, int dx, int dz) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 1; k <= STREAM; k++) {
            BlockState s = level.getBlockState(p.setWithOffset(over, k * dx, -1, k * dz));
            if (s.getFluidState().isEmpty() && s.blocksMotion()) return true;
        }
        return false;
    }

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

    /**
     * One bank of mist: an upright sheet turned to face the camera about the upright only, so it lies level from wherever it
     * is seen, and a patch flat on the water that takes its place from above; or one round cloud.
     */
    public static final class Bank extends TextureSheetParticle {
        /** Ticks to form and to thin away. */
        private static final float FORM = 90, THIN = 140;
        private static final int SPRITES = 12;
        private static final float LEAST = 1.8F;
        /** Between which steepnesses (the sine of the angle looked down at it) the upright sheet fades out, and the patch in. */
        private static final float UPRIGHT = 0.16F, GONE = 0.46F, FLAT = 0.08F, FULL = 0.42F;
        /** How much fainter a bank is drawn where all of it shows: the game's shader leaves out over half of it, a third of its mist. */
        private static final float WHOLE = 0.8F;
        private final float half, tall, most, phase, reach;
        private final double low;
        private final boolean cloud;
        /** The patch: its sprite, the way it is turned, how much narrower than long it is, and how high over the water it lies. */
        private final TextureAtlasSprite patch;
        private final float turnX, turnZ, narrow;
        private float over;
        /** How far the bank reaches to each side: no farther than to the nearest wall, where the rock would cut it off along an edge. */
        private float wide, wideOld, room;

        /** @param look {@link #CLOUD} as tall as it is wide to each side, the larger the fainter; {@link #VEILED} longer, taller and fainter than a bank on the water */
        Bank(ClientLevel level, double x, double y, double z, int look, SpriteSet sprites) {
            super(level, x, y, z);
            hasPhysics = false;
            gravity = 0;
            lifetime = 420 + random.nextInt(420);
            cloud = look == CLOUD;
            boolean veil = look == VEILED;
            half = veil ? 8 + 6 * random.nextFloat() : cloud ? 3 + 5 * random.nextFloat() : 2.6F + 2.2F * random.nextFloat();
            tall = half * (veil ? 0.32F + 0.18F * random.nextFloat() : cloud ? 0.9F + 0.2F * random.nextFloat() : 0.4F + 0.2F * random.nextFloat());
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
            // the particle's sprites: four banks, four clouds, four patches
            setSprite(sprites.get(random.nextInt(4) + (look == LOW ? 0 : 4), SPRITES - 1));
            patch = sprites.get(random.nextInt(4) + 8, SPRITES - 1);
            float turn = random.nextFloat() * Mth.TWO_PI;
            turnX = Mth.cos(turn);
            turnZ = Mth.sin(turn);
            narrow = 0.7F + 0.3F * random.nextFloat();
            over = veil ? 0.6F + 1.4F * random.nextFloat() : 0.25F + 0.45F * random.nextFloat();
            setSize(2 * half, tall);
            setPos(x, low, z);
            // over a stream it lies just above its low banks, which would cut through it
            if (look == LOW && room() < half) over += 1;
            wide = wideOld = room = look == LOW ? room() : half;
        }

        /** The room round the bank at the height it lies, from {@value #LEAST} up to its own reach; trunks stand in it and do not bound it. */
        private float room() {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (float far = LEAST; far < half; far += 1) {
                for (int k = 0; k < 8; k++) {
                    double a = k * Math.PI / 4;
                    BlockState s = level.getBlockState(p.set(Mth.floor(x + far * Math.cos(a)), Mth.floor(low + over), Mth.floor(z + far * Math.sin(a))));
                    if (s.blocksMotion() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES)) return far;
                }
            }
            return half;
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
            wideOld = wide;
            if (reach == REACH && !cloud) {
                if (age % 10 == 0) room = room();
                wide += Mth.clamp(room - wide, -0.05F, 0.05F);
            }
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partial) {
            Vec3 eye = camera.getPosition();
            float dx = (float) (Mth.lerp(partial, xo, x) - eye.x), dy = (float) (Mth.lerp(partial, yo, y) - eye.y),
                    dz = (float) (Mth.lerp(partial, zo, z) - eye.z);
            float d = Mth.sqrt(dx * dx + dz * dz);
            // Never a sheet across the eyes, and none that starts or ends at the edge of the reach.
            float a = alpha * (soft ? WHOLE : 1) * Mth.clamp((reach + 6 - d) / 12, 0, 1);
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
            float near = reach == FAR ? 12 : 5, up = Math.abs(dy + over), far = Mth.sqrt(d * d + up * up), steep = up / Math.max(far, 0.01F);
            float side = Mth.lerp(partial, wideOld, wide);
            // the patch, from above (or from under it), as long as the eye is not in it
            float flat = a * smooth((steep - FLAT) / (FULL - FLAT)) * Mth.clamp((far - 1.5F) / near, 0, 1);
            if (flat >= 0.01F) {
                float ax = turnX * side, az = turnZ * side, bx = -turnZ * side * narrow, bz = turnX * side * narrow, py = dy + over;
                float u0 = patch.getU0(), u1 = patch.getU1(), v0 = patch.getV0(), v1 = patch.getV1();
                corner(buffer, dx - ax - bx, py, dz - az - bz, u0, v0, flat, light);
                corner(buffer, dx - ax + bx, py, dz - az + bz, u0, v1, flat, light);
                corner(buffer, dx + ax + bx, py, dz + az + bz, u1, v1, flat, light);
                corner(buffer, dx + ax - bx, py, dz + az - bz, u1, v0, flat, light);
            }
            a *= Mth.clamp((d - 2.5F) / near, 0, 1) * (1 - smooth((steep - UPRIGHT) / (GONE - UPRIGHT)));
            if (a < 0.01F) return;
            float sx = -dz / d * side, sz = dx / d * side;
            corner(buffer, dx - sx, dy, dz - sz, getU1(), getV1(), a, light);
            corner(buffer, dx - sx, dy + tall, dz - sz, getU1(), getV0(), a, light);
            corner(buffer, dx + sx, dy + tall, dz + sz, getU0(), getV0(), a, light);
            corner(buffer, dx + sx, dy, dz + sz, getU0(), getV1(), a, light);
        }

        private static float smooth(float v) {
            v = Mth.clamp(v, 0, 1);
            return v * v * (3 - 2 * v);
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
            // A shader pack draws the particles itself, and leaves out what is drawn with any shader but the game's.
            ShaderInstance own = shader;
            soft = own != null && !AuraDraw.Shaders.inUse();
            if (soft) RenderSystem.setShader(() -> own);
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

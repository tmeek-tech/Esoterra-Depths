package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERParticles;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.registry.ERTags;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.lang.ref.WeakReference;
import java.util.Set;

/**
 * Water dripping from the ceilings of the caves close under the wet lands (0.49.3, Taran: "make it so that caves near the
 * surface in swamps and rivers have their own look and dripping water"): in the Foxfire Hollows, in the caves along the
 * rivers, whichever their climate's are (0.51.3), but for the frozen ones, and in the tunnels Tectonic's rivers run
 * through. Each place drips by its own clock ({@link DripSpots}): a drop gathers there, stretches, falls, and makes rings
 * on still water or breaks on rock, and is heard where it lands, softly, in vanilla's own dripstone drips. Nothing is
 * heard that is not seen to fall near by: the drips Taran had taken out of the upper caves (0.38.3) were in the biomes'
 * air and came from nowhere.
 *
 * <p>The ceilings round the camera are looked over a few columns a tick, and the places that drip are kept until they are left
 * behind. Client settings {@code caves.drips} and {@code caves.dripVolume}, and thinned by the game's own Particles option.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class CaveDrips {
    private static final ResourceKey<Biome> HOLLOWS = key("foxfire_hollows"), RIVERWORN = key("riverworn_caves");
    /** The caves that drip where a river runs over them: those that {@code WetCaves} gives pools, but for the frozen ones. */
    private static final Set<ResourceKey<Biome>> BY_RIVERS = Set.of(key("rootvaults"), key("painted_caves"), Biomes.LUSH_CAVES, Biomes.DRIPSTONE_CAVES);
    /** How far from a river's water its caves drip, and how deep under it. */
    private static final int BANK = 20, DEEP = 50;

    private static ResourceKey<Biome> key(String id) { return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, id)); }

    /** How far off the ceilings are looked over, across, up and down, and how many columns of them each tick. */
    static final int REACH = 26, UP = 20, DOWN = 14, COLUMNS = 64;
    private static final int SIDE = 2 * REACH + 1, STRIDE = 1153;
    /** The least a drop falls, and the farthest it is followed down. */
    private static final int FALL = 2, FAR = 48;
    /** The share of a river tunnel's ceiling that drips, of the wet caves': its vaults are wide. */
    private static final double TUNNEL = 0.6;
    /** The farthest a landing is heard, and the least ticks between two. */
    private static final double HEARD = 18;
    private static final int QUIET = 5;
    /** The most places kept, the nearest by the order they are found in. */
    private static final int MOST = 600;

    private static final class Spot {
        final double x, y, z, land;
        final boolean water;
        final int period;
        long next;

        Spot(double x, double y, double z, double land, boolean water, int period, long next) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.land = land;
            this.water = water;
            this.period = period;
            this.next = next;
        }
    }

    private static final Long2ObjectOpenHashMap<Spot> SPOTS = new Long2ObjectOpenHashMap<>();
    private static WeakReference<ClientLevel> seen = new WeakReference<>(null);
    /** Where rivers run round the camera, every {@value #STEP} blocks over a square of them, and its corner. */
    private static final int STEP = 8, NODES = 2 * ((REACH + BANK) / STEP + 1) + 1;
    private static final boolean[] RIVERS = new boolean[NODES * NODES];
    private static int riverX, riverZ;
    private static boolean anyRiver;
    private static int turn;
    private static long nearAt, heardAt;
    private static double was;
    private static boolean near;

    private CaveDrips() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) return;
        double amount = ERClientConfig.INSTANCE.drips.get();
        if (seen.get() != level || was != amount) {
            seen = new WeakReference<>(level);
            was = amount;
            SPOTS.clear();
            nearAt = heardAt = 0;
            near = false;
        }
        if (amount <= 0) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int ex = Mth.floor(eye.x), ey = Mth.floor(eye.y), ez = Mth.floor(eye.z);
        long time = level.getGameTime();
        if (time - nearAt >= 20 || time < nearAt) {
            nearAt = time;
            rivers(level, ex, ey, ez);
            near = wetNear(level, ex, ey, ez);
        }
        if (near) for (int i = 0; i < COLUMNS; i++) {
            turn = (turn + STRIDE) % (SIDE * SIDE);
            look(level, ex + turn % SIDE - REACH, ez + turn / SIDE - REACH, ey, amount, time);
        }
        if (SPOTS.isEmpty()) return;
        float share = SmokeBudget.nearShare();
        for (ObjectIterator<Spot> it = SPOTS.values().iterator(); it.hasNext(); ) {
            Spot s = it.next();
            if (Math.abs(s.x - eye.x) > REACH + 4 || Math.abs(s.z - eye.z) > REACH + 4 || s.y > ey + UP + 6 || s.y < ey - DOWN - 6) {
                it.remove();
                continue;
            }
            if (time < s.next) {
                if (s.next - time > 2L * s.period) s.next = time; // the clock was set back
                continue;
            }
            RandomSource r = level.random;
            s.next = time + (long) (s.period * (0.85 + 0.3 * r.nextDouble()));
            if (r.nextFloat() >= share) continue;
            // the rock over it may have been dug since, or a floor laid under it: the next look over its column finds out
            level.addParticle(ERParticles.CAVE_DRIP.get(), s.x, s.y, s.z, s.y - s.land, s.water ? 1 : 0, DripSpots.gathers(s.period, r.nextDouble()));
        }
    }

    /** Looks for the rivers round a place by the biomes at the sea's level; none where the camera is far over or under their caves. */
    private static void rivers(ClientLevel level, int x, int y, int z) {
        int sea = level.getSeaLevel();
        anyRiver = false;
        riverX = (x >> 3) - NODES / 2;
        riverZ = (z >> 3) - NODES / 2;
        boolean out = y - DOWN > sea || y + UP < sea - DEEP;
        for (int i = 0; i < RIVERS.length; i++)
            anyRiver |= RIVERS[i] = !out && level.getNoiseBiome((riverX + i % NODES) * STEP >> 2, sea >> 2, (riverZ + i / NODES) * STEP >> 2).is(BiomeTags.IS_RIVER);
    }

    /** Whether a place lies under a river or its banks. */
    private static boolean byRiver(ClientLevel level, int x, int y, int z) {
        int sea = level.getSeaLevel();
        if (!anyRiver || y > sea || y < sea - DEEP) return false;
        for (int i = 0; i < RIVERS.length; i++) {
            if (!RIVERS[i]) continue;
            int dx = (riverX + i % NODES) * STEP - x, dz = (riverZ + i / NODES) * STEP - z;
            if (dx * dx + dz * dz <= BANK * BANK) return true;
        }
        return false;
    }

    /** Whether anything within reach can be a wet cave: a swamp's or a river's, or water as deep as the rivers' under rock. */
    private static boolean wetNear(ClientLevel level, int x, int y, int z) {
        if (anyRiver) return true;
        for (int dy = -DOWN; dy <= UP; dy += 4) for (int dz = -REACH; dz <= REACH; dz += 8) for (int dx = -REACH; dx <= REACH; dx += 8)
            if (wet(level.getNoiseBiome(x + dx >> 2, y + dy >> 2, z + dz >> 2))) return true;
        int sea = level.getSeaLevel();
        return y > sea - 24 && y < sea + 40 && level.getBrightness(LightLayer.SKY, new BlockPos(x, y, z)) < 12;
    }

    private static boolean wet(Holder<Biome> b) { return b.is(HOLLOWS) || b.is(RIVERWORN); }

    /** Whether the caves at a place are wet ones. */
    private static boolean wet(ClientLevel level, BlockPos p) {
        Holder<Biome> b = level.getBiome(p);
        return wet(b) || b.unwrapKey().filter(BY_RIVERS::contains).isPresent() && byRiver(level, p.getX(), p.getY(), p.getZ()) && level.getBrightness(LightLayer.SKY, p) == 0;
    }

    /** Looks over one column for the places in it that drip, and forgets those that do no more. */
    private static void look(ClientLevel level, int x, int z, int eye, double amount, long time) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState over = level.getBlockState(p.set(x, eye + UP + 1, z));
        for (int y = eye + UP; y >= eye - DOWN; y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            BlockState ceiling = over;
            over = s;
            if (!DripSpots.may(x, y, z, amount)) continue;
            long key = BlockPos.asLong(x, y, z);
            Spot spot = !s.isAir() || ceiling.isAir() ? null : spot(level, x, y, z, ceiling, amount, time);
            if (spot == null) SPOTS.remove(key);
            else {
                Spot was = SPOTS.get(key);
                if (was != null && was.land == spot.land && was.y == spot.y) continue;
                if (was == null && SPOTS.size() >= MOST) continue;
                SPOTS.put(key, spot);
            }
        }
    }

    /** The place under a ceiling as it drips, or null where it does not. */
    private static Spot spot(ClientLevel level, int x, int y, int z, BlockState ceiling, double amount, long time) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y + 1, z);
        boolean tip = ceiling.is(ERBlocks.HANGING_MOSS.get()) || ceiling.is(Blocks.HANGING_ROOTS);
        if (!tip && !(ceiling.is(ERTags.CAVE_ROCK) || ceiling.is(BlockTags.LOGS)) || !tip && !ceiling.isFaceSturdy(level, p, Direction.DOWN)) return null;
        int from = tip ? DripSpots.TIP : low(level, x, y + 1, z) ? DripSpots.LOW : DripSpots.LEVEL;
        if (!DripSpots.drips(x, y, z, from, amount)) return null;
        // where it lands
        double land = Double.NaN;
        boolean water = false;
        int at = y;
        for (int k = 1; k <= FAR; k++) {
            BlockState s = level.getBlockState(p.set(x, y - k, z));
            if (s.isAir()) continue;
            if (!s.getFluidState().isEmpty()) {
                if (!s.getFluidState().is(FluidTags.WATER)) return null;
                land = y - k + s.getFluidState().getHeight(level, p);
                water = s.getFluidState().isSource();
                at = y - k;
                break;
            }
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            land = y - k + shape.max(Direction.Axis.Y);
            at = y - k;
            break;
        }
        if (Double.isNaN(land) || y + 1 - land < FALL) return null;
        if (!wet(level, p.set(x, y, z)) && !(water && tunnel(level, x, y, z, at, ceiling) && DripSpots.drips(x, y, z, from, amount * TUNNEL))) return null;
        int period = DripSpots.period(x, y, z);
        double px = tip ? x + 0.5 : x + DripSpots.at(x, y, z, 0), pz = tip ? z + 0.5 : z + DripSpots.at(x, y, z, 1), top = tip ? y + 1.3 : y + 1;
        return new Spot(px, top, pz, land, water, period, time + DripSpots.phase(x, y, z));
    }

    /** Whether a block of the ceiling hangs lower than two or more of those beside it. */
    private static boolean low(ClientLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int open = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(p.set(x + d.getStepX(), y, z + d.getStepZ())).isAir()) open++;
        return open >= 2;
    }

    /**
     * Whether a ceiling is over one of Tectonic's underground rivers, as far as a client can tell: the pack's own rock over
     * still water that stands at the sea's level, where no daylight comes, and no sea is overhead.
     */
    private static boolean tunnel(ClientLevel level, int x, int y, int z, int water, BlockState ceiling) {
        if (water != level.getSeaLevel() - 1 || !ceiling.is(BlockTags.BASE_STONE_OVERWORLD) && !ceiling.is(Blocks.CALCITE) && !ceiling.is(Blocks.DRIPSTONE_BLOCK)
                && !ceiling.is(Blocks.MOSS_BLOCK)) return false;
        BlockPos p = new BlockPos(x, y, z);
        if (level.getBrightness(LightLayer.SKY, p) > 0) return false;
        Holder<Biome> b = level.getBiome(p);
        return !b.is(BiomeTags.IS_OCEAN) && !b.is(BiomeTags.IS_BEACH);
    }

    /** A drop has landed near enough to hear. */
    private static void heard(ClientLevel level, double x, double y, double z, boolean water, RandomSource r) {
        double loud = ERClientConfig.INSTANCE.dripVolume.get();
        long time = level.getGameTime();
        if (loud <= 0 || time - heardAt < QUIET && time >= heardAt) return;
        double d = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(new Vec3(x, y, z));
        // most at one's feet, few of those farther off: a hall full of drops must not patter like rain
        if (d > HEARD || r.nextDouble() > 0.06 + 0.94 * Math.pow(1 - d / HEARD, 4)) return;
        heardAt = time;
        level.playLocalSound(x, y, z, (water ? ERSounds.DRIP_WATER : ERSounds.DRIP_ROCK).get(), SoundSource.AMBIENT,
                (float) (loud * (0.55 + 0.45 * r.nextDouble())), 0.86F + 0.14F * r.nextFloat(), false);
    }

    // ============================================================================================== what is drawn

    /** Water drawn as particles: in the colour of the land's water but far paler, and never quite dark, as wet things catch what light there is. */
    private abstract static class Water extends TextureSheetParticle {
        /** The least block light it is drawn with. */
        private static final int LIGHT_FLOOR = 7;

        Water(ClientLevel level, double x, double y, double z, float pale) {
            super(level, x, y, z);
            hasPhysics = false;
            gravity = 0;
            xd = yd = zd = 0;
            int c = ClientSetup.paler(BiomeColors.getAverageWaterColor(level, BlockPos.containing(x, y - 0.1, z)), pale);
            setColor((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F);
        }

        @Override
        public int getLightColor(float partial) {
            int own = super.getLightColor(partial);
            return LightTexture.pack(Math.max(LightTexture.block(own), LIGHT_FLOOR), LightTexture.sky(own));
        }

        @Override
        public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT; }

        /** An upright quad facing the camera, {@code wide} and {@code tall}, its top at a point. */
        void upright(VertexConsumer buffer, Camera camera, float x, float top, float z, float wide, float tall, float partial) {
            Vector3f left = camera.getLeftVector();
            float n = Mth.sqrt(left.x() * left.x() + left.z() * left.z()), lx = left.x() / n * wide / 2, lz = left.z() / n * wide / 2;
            int light = getLightColor(partial);
            buffer.vertex(x - lx, top - tall, z - lz).uv(getU1(), getV1()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(x - lx, top, z - lz).uv(getU1(), getV0()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(x + lx, top, z + lz).uv(getU0(), getV0()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(x + lx, top - tall, z + lz).uv(getU0(), getV1()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
        }
    }

    /** A drop: it gathers under the ceiling, stretches, falls, and gives way to what it makes where it lands. */
    public static final class Drop extends Water {
        /** How fast it falls, in blocks a tick for every tick, a little faster than a real one, and how much of it the air takes. */
        private static final double PULL = 0.032, AIR = 0.992;
        private static final float WIDE = 0.13F;
        private final SpriteSet sprites;
        private final double from, land;
        private final boolean water;
        private final int gathers;

        Drop(ClientLevel level, double x, double y, double z, double fall, boolean water, int gathers, SpriteSet sprites) {
            super(level, x, y, z, 0.72F);
            this.sprites = sprites;
            this.from = y;
            this.land = y - fall;
            this.water = water;
            this.gathers = Math.max(4, gathers);
            lifetime = 400;
            alpha = 0.92F;
            setSprite(sprites.get(0, 2));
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
            if (age < gathers) {
                setSprite(sprites.get(age < gathers * 0.4F ? 0 : 1, 2));
                return;
            }
            if (age == gathers) setSprite(sprites.get(2, 2));
            yd = (yd + PULL) * AIR;
            y -= yd;
            setPos(x, y, z);
            if (y > land) return;
            remove();
            int beads = water ? 2 : 3 + random.nextInt(2);
            for (int i = 0; i < beads; i++) level.addParticle(ERParticles.DRIP_BEAD.get(), x, land + 0.03, z, 0, land, 0);
            if (water) level.addParticle(ERParticles.DRIP_RING.get(), x, land, z, 0, 0, 0);
            heard(level, x, land, z, water, random);
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partial) {
            Vec3 eye = camera.getPosition();
            float px = (float) (x - eye.x), pz = (float) (z - eye.z), py = (float) (Mth.lerp(partial, yo, y) - eye.y);
            if (age < gathers) {
                float t = Math.min(1, (age + partial) / gathers), wide = WIDE * (0.45F + 0.55F * t);
                upright(buffer, camera, px, (float) (from - eye.y) + 0.01F, pz, wide, wide * (0.8F + 0.6F * t * t), partial);
                return;
            }
            // drawn out by its fall, as far as a drop still looks one
            float speed = (float) Mth.lerp(partial, Math.max(0, yd - PULL), yd);
            upright(buffer, camera, px, py + 0.1F, pz, WIDE * (1 - 0.3F * Math.min(1, speed * 2)), WIDE * 1.25F + Math.min(0.3F, 0.5F * speed), partial);
        }

        public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double fall, double water, double gathers) {
                return new Drop(level, x, y, z, fall, water > 0.5, (int) gathers, sprites);
            }
        }
    }

    /** The rings a drop makes on still water: a block wide, lying on it, in the water's own pixels. */
    public static final class Ring extends Water {
        private static final int FRAMES = 6, EACH = 3;
        private static final float STRONG = 0.9F;
        private final SpriteSet sprites;

        Ring(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
            super(level, Math.round(x * 16) / 16.0, y + 0.012 + 0.006 * level.random.nextFloat(), Math.round(z * 16) / 16.0, 0.7F);
            this.sprites = sprites;
            lifetime = FRAMES * EACH;
            alpha = STRONG;
            setSize(1, 0.05F); // as wide as it is drawn, or it would go before it leaves the view
            setSprite(sprites.get(0, FRAMES - 1));
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            if (++age >= lifetime) {
                remove();
                return;
            }
            setSprite(sprites.get(age / EACH, FRAMES - 1));
            alpha = STRONG * (1 - 0.7F * age / lifetime); // the wider, the flatter
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partial) {
            Vec3 eye = camera.getPosition();
            float px = (float) (x - eye.x), pz = (float) (z - eye.z), py = (float) (y - eye.y);
            // farther off the water's surface and the ring on it come to the same depth: it lies a little higher there
            py += 0.0008F * Mth.sqrt(px * px + pz * pz);
            if (py > 0) return;
            int light = getLightColor(partial);
            buffer.vertex(px - 0.5F, py, pz - 0.5F).uv(getU0(), getV0()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(px - 0.5F, py, pz + 0.5F).uv(getU0(), getV1()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(px + 0.5F, py, pz + 0.5F).uv(getU1(), getV1()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
            buffer.vertex(px + 0.5F, py, pz - 0.5F).uv(getU1(), getV0()).color(rCol, gCol, bCol, alpha).uv2(light).endVertex();
        }

        public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
                return new Ring(level, x, y, z, sprites);
            }
        }
    }

    /** One of the beads a drop breaks into: it hops up and out, and is gone when it comes down again. */
    public static final class Bead extends Water {
        private final double land;

        Bead(ClientLevel level, double x, double y, double z, double land, SpriteSet sprites) {
            super(level, x, y, z, 0.75F);
            this.land = land;
            double a = random.nextDouble() * Math.PI * 2, out = 0.012 + 0.03 * random.nextDouble();
            xd = out * Math.cos(a);
            zd = out * Math.sin(a);
            yd = 0.07 + 0.07 * random.nextDouble();
            lifetime = 14;
            alpha = 0.9F;
            quadSize = 0.05F + 0.025F * random.nextFloat();
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            xo = x;
            yo = y;
            zo = z;
            yd -= Drop.PULL * 0.8;
            setPos(x + xd, y + yd, z + zd);
            if (++age >= lifetime || y < land) remove();
        }

        public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
            @Override
            public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double land, double dz) {
                return new Bead(level, x, y, z, land, sprites);
            }
        }
    }
}

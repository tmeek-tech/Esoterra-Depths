package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.rune.fx.GlowRender;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.mixin.client.SoundVolumeAccessor;
import com.explorationremix.registry.ERSculkPlants;
import com.explorationremix.world.gen.SectionReader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The light a sound sends through the Deep Dark's plants (0.51.1, {@link ERSculkPlants}). Whatever makes a noise in the
 * world, a footstep, a broken block, a creature's voice, a drop of water, starts a ring there that runs out through the
 * sculk's plants, and each lights up as it passes and fades behind it. The louder the noise, the brighter the ring and the
 * farther it goes; a sneaking player makes none. So the ground answers a walk with a shimmer round the feet, and what
 * walks unseen on the far side of a hall is seen by its rings.
 *
 * <p>Nothing in the world changes: over each lit plant its own model is drawn once more, with the picture of what lights
 * up in it ({@code <texture>_lit}, tools/sculk_plants.py) added to what is there. Which plants stand in a section of the
 * world is looked up as a ring first comes to it and kept for a second ({@link Patch}).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SculkRipples {
    /** How many blocks a ring runs in a tick; the lilies fold as it reaches them (block.HushLilyBlockEntity). */
    public static final float SPEED = com.explorationremix.block.HushLilyBlock.SPEED;
    /** How many ticks before the ring a plant begins to light, and in how many it fades to a third after it. */
    private static final float BEFORE = 2.0F, AFTER = 5.0F, GONE = AFTER * 4;
    /** A ring goes this far at least and at most, and this much farther by the root of the sound's loudness. */
    private static final float LEAST = 4.5F, MOST = 32.0F, FURTHER = 9.5F;
    /** How bright a ring is at least, and what the root of the sound's loudness adds: a step 0.68, a voice 1. */
    private static final float FAINT = 0.45F, LOUDER = 0.60F;
    /** Rings at a time: the oldest gives way. */
    private static final int RINGS = 24;
    /** Farther from the eye than this nothing is lit, in blocks. */
    private static final double SEEN = 64.0;
    /** How long what stands in a section is taken to be as it was, in ticks. */
    private static final int KEPT = 20;
    /** A baked quad's vertex, in ints: its place (0 to 2), colour, texture place (4, 5), light and normal. */
    private static final int STRIDE = DefaultVertexFormat.BLOCK.getIntegerSize();
    /** A quad of a look: the way it faces, then the place and the texture place of each corner. */
    private static final int QUAD = 3 + 4 * 5;

    private record Ring(double x, double y, double z, float from, float reach, float strength) {
        /** How much of its light lies on a place at a time. */
        float at(double px, double py, double pz, float now) {
            double dx = px - x, dy = py - y, dz = pz - z, d2 = dx * dx + dy * dy + dz * dz;
            if (d2 >= reach * reach) return 0;
            float d = (float) Math.sqrt(d2), since = now - from - d / SPEED;
            if (since <= -BEFORE || since >= GONE) return 0;
            float k = since < 0 ? 1 + since / BEFORE : (float) Math.exp(-since / AFTER);
            return k * strength * (float) (1 - d2 / (reach * reach));
        }
    }

    /** The sculk's plants in a section of the world, as they stood when it was last looked through. */
    private static final class Patch {
        LevelChunkSection section;
        long until;
        int n;
        BlockPos[] at = new BlockPos[0];
        BlockState[] states;
        float[][] looks;
        float[] aside;      // how far off the middle of its block each stands, x and z
    }

    private static final List<Ring> RUNNING = new ArrayList<>();
    private static final Long2ObjectOpenHashMap<Patch> PATCHES = new Long2ObjectOpenHashMap<>();
    /** What is drawn over a model, by its list of quads (which the game keeps as long as its models). */
    private static final Map<List<BakedQuad>, float[]> LOOKS = new IdentityHashMap<>();
    private static BakedModel of;
    private static long ticks;

    private SculkRipples() {}

    // ------------------------------------------------------------------------------------------------ the sounds
    @SubscribeEvent
    public static void heard(PlaySoundEvent e) {
        SoundInstance s = e.getSound();
        if (s == null || s.isLooping() || s.isRelative() || s.getAttenuation() == SoundInstance.Attenuation.NONE || !ERClientConfig.INSTANCE.sculkRipples.get()) return;
        switch (s.getSource()) {
            case PLAYERS, HOSTILE, NEUTRAL, BLOCKS, RECORDS -> {
                float loud = s instanceof SoundVolumeAccessor v ? v.explorationremix$volume() : 1.0F;
                if (loud > 0.01F) ring(s.getX(), s.getY(), s.getZ(), loud);
            }
            default -> {}
        }
    }

    /** A noise as loud as {@code loud} (1: a creature's voice) at a place. */
    public static void ring(double x, double y, double z, float loud) {
        float root = Mth.sqrt(loud), reach = Math.min(MOST, LEAST + FURTHER * root);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.gameRenderer.getMainCamera().getPosition().distanceTo(new Vec3(x, y, z)) > SEEN + reach) return;
        if (RUNNING.size() >= RINGS) RUNNING.remove(0);
        RUNNING.add(new Ring(x, y, z, ticks + mc.getFrameTime(), reach, Math.min(1.0F, FAINT + LOUDER * root)));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            RUNNING.clear();
            PATCHES.clear();
            LOOKS.clear();
            of = null;
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        RUNNING.removeIf(r -> ticks - r.from() > r.reach() / SPEED + GONE);
        if (ticks % 100 == 0) PATCHES.values().removeIf(p -> p.until + 100 < ticks);
        // (a mod that wraps the game's models may make a new list each time one is asked for)
        if (LOOKS.size() > 1000) LOOKS.clear();
    }

    // ------------------------------------------------------------------------------------------------ the plants
    private static boolean plant(BlockState s) {
        Block b = s.getBlock();
        return b == ERSculkPlants.SCULK_FEELERS.get() || b == ERSculkPlants.TALL_SCULK_FEELERS.get() || b == ERSculkPlants.TALL_SCULK_FEELERS_PLANT.get()
                || b == ERSculkPlants.HUSH_LILY.get() || b == ERSculkPlants.RIBFERN.get() || b == ERSculkPlants.SCULK_SHROUD.get()
                || b == ERSculkPlants.SCULK_SHROUD_PLANT.get() || b == ERSculkPlants.SCULK_EARS.get();
    }

    /** What stands in a section now, looked through again if that was too long ago. */
    private static Patch patch(ClientLevel level, int sx, int sy, int sz) {
        Patch p = PATCHES.computeIfAbsent(SectionPos.asLong(sx, sy, sz), k -> new Patch());
        if (p.until > ticks && p.section != null) return p;
        // (not all of them in the same tick again)
        p.until = ticks + KEPT + (sx * 7 + sy * 3 + sz * 5 & 7);
        p.n = 0;
        LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        int i = level.getSectionIndexFromSectionY(sy);
        if (chunk == null || i < 0 || i >= chunk.getSectionsCount()) return p;
        LevelChunkSection section = chunk.getSection(i);
        p.section = section;
        if (section.hasOnlyAir() || !section.maybeHas(SculkRipples::plant)) return p;
        byte[] kinds = new byte[SectionReader.SIZE];
        if (SectionReader.get().read(section, s -> plant(s) ? 1 : 0, kinds) != SectionReader.MIXED) return p;
        int n = 0;
        for (byte k : kinds) n += k;
        p.at = new BlockPos[n];
        p.states = new BlockState[n];
        p.looks = new float[n][];
        p.aside = new float[2 * n];
        RandomSource rand = RandomSource.create();
        for (int q = 0; q < SectionReader.SIZE; q++) {
            if (kinds[q] == 0) continue;
            BlockState s = section.getBlockState(q & 15, q >> 8, q >> 4 & 15);
            BlockPos at = new BlockPos((sx << 4) + (q & 15), (sy << 4) + (q >> 8), (sz << 4) + (q >> 4 & 15));
            float[] look = look(s, at, rand);
            if (look.length == 0) continue;
            Vec3 off = s.getOffset(level, at);
            p.at[p.n] = at;
            p.states[p.n] = s;
            p.looks[p.n] = look;
            p.aside[2 * p.n] = (float) off.x;
            p.aside[2 * p.n + 1] = (float) off.z;
            p.n++;
        }
        return p;
    }

    /** The quads of the model that the game draws a block with, those that light up, with their lit texture's places. */
    private static float[] look(BlockState s, BlockPos at, RandomSource rand) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        rand.setSeed(s.getSeed(at));
        return LOOKS.computeIfAbsent(model.getQuads(s, null, rand, ModelData.EMPTY, null), SculkRipples::lit);
    }

    private static float[] lit(List<BakedQuad> quads) {
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        float[] out = new float[quads.size() * QUAD];
        int n = 0;
        for (BakedQuad q : quads) {
            TextureAtlasSprite plain = q.getSprite();
            ResourceLocation name = plain.contents().name();
            if (name.getPath().endsWith("_glow")) continue;     // drawn over the same place as the plain one
            TextureAtlasSprite lit = atlas.getSprite(name.withSuffix("_lit"));
            if (lit.contents().name().equals(MissingTextureAtlasSprite.getLocation())) continue;
            int[] v = q.getVertices();
            float[][] c = new float[4][5];
            for (int i = 0; i < 4; i++) {
                int o = i * STRIDE;
                for (int k = 0; k < 3; k++) c[i][k] = Float.intBitsToFloat(v[o + k]);
                c[i][3] = lit.getU(plain.getUOffset(Float.intBitsToFloat(v[o + 4])));
                c[i][4] = lit.getV(plain.getVOffset(Float.intBitsToFloat(v[o + 5])));
            }
            // the way it faces, from its corners (a leaning sheet's own direction is only the nearest of the six)
            Vector3f way = new Vector3f(c[1][0] - c[0][0], c[1][1] - c[0][1], c[1][2] - c[0][2])
                    .cross(c[2][0] - c[0][0], c[2][1] - c[0][1], c[2][2] - c[0][2]).normalize();
            int o = n * QUAD;
            out[o] = way.x;
            out[o + 1] = way.y;
            out[o + 2] = way.z;
            for (int i = 0; i < 4; i++) System.arraycopy(c[i], 0, out, o + 3 + 5 * i, 5);
            n++;
        }
        return n == quads.size() ? out : java.util.Arrays.copyOf(out, n * QUAD);
    }

    // ------------------------------------------------------------------------------------------------ drawing
    /** After the solid world and before anything see-through, as the rune stones' light is (client.rune.stone.RuneStoneClient). */
    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || RUNNING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        BakedModel now = mc.getBlockRenderer().getBlockModel(ERSculkPlants.SCULK_FEELERS.get().defaultBlockState());
        if (now != of) {        // the game has made its models anew
            of = now;
            LOOKS.clear();
            PATCHES.clear();
        }
        float time = ticks + event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vc = null;
        Matrix4f view = event.getPoseStack().last().pose();
        LongOpenHashSet done = new LongOpenHashSet();
        for (int i = 0; i < RUNNING.size(); i++) {
            Ring r = RUNNING.get(i);
            // the shell it lights now: as far as it has come, and back to where its light is gone
            float out = Math.min(r.reach(), (time - r.from() + BEFORE) * SPEED), in = (time - r.from() - GONE) * SPEED;
            for (int sx = SectionPos.blockToSectionCoord(r.x() - out); sx <= SectionPos.blockToSectionCoord(r.x() + out); sx++)
                for (int sz = SectionPos.blockToSectionCoord(r.z() - out); sz <= SectionPos.blockToSectionCoord(r.z() + out); sz++)
                    for (int sy = SectionPos.blockToSectionCoord(r.y() - out); sy <= SectionPos.blockToSectionCoord(r.y() + out); sy++) {
                        if (!crosses(r, sx << 4, sy << 4, sz << 4, in, out) || !done.add(SectionPos.asLong(sx, sy, sz))) continue;
                        Patch p = patch(level, sx, sy, sz);
                        if (p.n == 0 || !event.getFrustum().isVisible(new AABB((sx << 4) - 1, sy << 4, (sz << 4) - 1, (sx << 4) + 17, (sy << 4) + 16, (sz << 4) + 17))) continue;
                        if (vc == null) vc = buffers.getBuffer(GlowRender.STONE);
                        draw(p, vc, view, eye, time);
                    }
        }
        if (vc != null) buffers.endBatch(GlowRender.STONE);
    }

    /** Whether the shell between two distances round a ring's source crosses a section. */
    private static boolean crosses(Ring r, int x, int y, int z, float in, float out) {
        double near = 0, far = 0;
        double[] c = {r.x() - x, r.y() - y, r.z() - z};
        for (double v : c) {
            double off = v < 0 ? -v : v > 16 ? v - 16 : 0, over = Math.max(Math.abs(v), Math.abs(v - 16));
            near += off * off;
            far += over * over;
        }
        return near < out * out && (in <= 0 || far > in * in);
    }

    private static void draw(Patch p, VertexConsumer vc, Matrix4f view, Vec3 eye, float time) {
        Vector3f v = new Vector3f();
        for (int i = 0; i < p.n; i++) {
            BlockPos at = p.at[i];
            float light = 0;
            for (int k = 0; k < RUNNING.size(); k++) light = Math.max(light, RUNNING.get(k).at(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, time));
            if (light < 0.02F || p.section.getBlockState(at.getX() & 15, at.getY() & 15, at.getZ() & 15) != p.states[i]) continue;
            float x = (float) (at.getX() - eye.x) + p.aside[2 * i], y = (float) (at.getY() - eye.y), z = (float) (at.getZ() - eye.z) + p.aside[2 * i + 1];
            float[] look = p.looks[i];
            for (int o = 0; o < look.length; o += QUAD) {
                // those that face away are not seen
                if (look[o] * (x + look[o + 3]) + look[o + 1] * (y + look[o + 4]) + look[o + 2] * (z + look[o + 5]) >= 0) continue;
                for (int c = o + 3; c < o + QUAD; c += 5) {
                    view.transformPosition(x + look[c], y + look[c + 1], z + look[c + 2], v);
                    vc.vertex(v.x, v.y, v.z, light, light, light, 1.0F, look[c + 3], look[c + 4], OverlayTexture.NO_OVERLAY, LightTexture.FULL_BRIGHT, 0.0F, 1.0F, 0.0F);
                }
            }
        }
    }
}

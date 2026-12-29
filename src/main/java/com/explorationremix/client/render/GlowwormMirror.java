package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.GlowwormsBlock;
import com.explorationremix.client.CaveAtmosphere;
import com.explorationremix.client.rune.aura.AuraDraw;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERBlocks;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.model.IQuadTransformer;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The glowworms' lights mirrored on the lakes under them (0.46.3), and theirs and their threads' in the Deep Gardens' oil
 * (0.48.2; Taran: "Have the new glowworms and glowworm threads both reflect in the oil pools"). The game's liquids mirror
 * nothing, and a sky of small lights over black water looks like half a picture. So each light near the camera is drawn a
 * second time where a mirror would show it: on a pool's surface, where the straight line from the eye to the light's image
 * under the pool meets it. The images move over the pool as one walks along its shore; a pool between the eye and a light
 * shows it wherever that light hangs, as long as nothing solid stands between the two ({@link #clear}).
 *
 * <p><b>Water</b> is almost still: it draws each light out a little toward the eye as a soft drop, and they tremble, faint
 * looking straight down and bright at a low angle, as water mirrors.
 *
 * <p><b>Oil</b> is thick, black and smooth, a dark mirror: it shows the glowing parts of the blocks themselves, face by face
 * and pixel by pixel ({@link #faces}), bending slowly as something heavy rolls under the surface, and the film on it turns
 * them violet in drifting streaks.
 *
 * <p>The lights and the pools are looked for a few chunk sections a tick ({@link #SCAN}), so finding them costs nothing one
 * would notice, and the images are drawn after the liquids in one batch for each kind. A shader pack's water mirrors the
 * world by itself, so with one in use the lakes are left to it. Oil it takes for any other block, so the oil's images are
 * added to the finished picture, after the pack's last pass ({@link #afterWorld}), as the runes' light is (AuraDraw).
 * Client setting {@code caves.glowwormReflections}.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class GlowwormMirror {
    private GlowwormMirror() {}

    /** How far off they are looked for: chunks across, sections up and down; and how many sections a tick. */
    private static final int ACROSS = 4, UP = 3, SCAN = 14;
    /** The highest a light may hang over a pool, and how long its light's way over the pool to the eye may be. */
    private static final int DROP = 40;
    static final float FAR = 84;
    /** The top of a still liquid in its block, and how far over it the images lie. */
    private static final float SURFACE = 8 / 9F, LIFT = 0.006F;
    /**
     * How many ways from a light to an image of it are looked along in one frame, how many of these are kept for images that
     * are new, and how many ticks one look holds at most: until the image has moved on to another block of the pool.
     */
    private static final int LOOKS = 64, NEW = 32, HOLDS = 50;
    /** How many ticks at least go by until a light asks every pool near it again whether it shows it. */
    private static final int ASKS = 3;

    // on water: a glowworm's width and a thread's bead's, how bright the bead is against it, and the least angle one takes
    // up, so that it never thins to nothing between the pixels
    private static final float WIDTH = 0.1F, BEAD = 0.07F, BEADS_SHINE = 0.7F, LEAST = 0.0012F;
    private static final int[] COLOURS = {0x3E7CF0, 0x5C9EFF, 0x5C9EFF, 0x8CC0FF, 0x8CC0FF, 0xC4E0FF};
    /** Where a thread's beads sit across its block, one of each to a block. */
    private static final float[] STRANDS = {2.5F / 16, 6.5F / 16, 13.5F / 16};

    /** On oil: how far (as an angle) its slow swell moves an image. */
    private static final float SWAY = 0.0045F;

    /** One soft drop of light on water. */
    private record Drop(float x, float y, float z, float wide, float shine, int colour, float phase) {}

    /** The numbers of a face in {@link Light#faces}: four corners (x, y, z in the block, u, v), the way it faces, the light level it glows at. */
    private static final int FACE = 4 * 5 + 3 + 1;

    /** One block of lights, and its images. */
    private static final class Light {
        final int x, y, z;
        /** What it looks like on water, and on oil: the faces of its model that glow (shared by the blocks that look the same). */
        final Drop[] drops;
        final float[] faces;
        final List<Image> images = new ArrayList<>(0);
        /** When it asks the pools again. */
        long asks;

        Light(int x, int y, int z, Drop[] drops, float[] faces) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.drops = drops;
            this.faces = faces;
        }

        boolean on(Pool pool) {
            for (int k = 0; k < images.size(); k++) if (images.get(k).on == pool) return true;
            return false;
        }
    }

    /** A block of lights' image on one pool. */
    private static final class Image {
        final Pool on;
        /** The block it lay on at the last look, whether nothing solid stood between it and its light then, and until when that holds. */
        int x, z;
        boolean clear;
        long until = -1;
        /** When the pool showed it last, and how far it has come up, 0 to 1. */
        long shown;
        float seen;

        Image(Pool on) { this.on = on; }
    }

    /** The still liquid open to the air in one row of a chunk section: a bit a column, by z and x. */
    private record Row(int y, boolean oil, short[] at) {}

    /** What a chunk section holds, the rows its lights lie in, and the sum of its blocks that count, to tell a change by. */
    private record Part(Light[] lights, int low, int high, List<Row> rows, long sum) {}

    /** All the still liquid open to the air at one height. */
    private static final class Pool {
        private static final short[] NONE = new short[16];
        final int y;
        final float surface;
        final boolean oil;
        final Long2ObjectMap<short[]> chunks = new Long2ObjectOpenHashMap<>();
        private long last;
        private short[] rows;

        Pool(int y, boolean oil) {
            this.y = y;
            this.oil = oil;
            surface = y + SURFACE;
        }

        boolean has(int x, int z) {
            long k = ChunkPos.asLong(x >> 4, z >> 4);
            if (rows == null || k != last) {
                last = k;
                rows = chunks.getOrDefault(k, NONE);
            }
            return (rows[z & 15] >> (x & 15) & 1) != 0;
        }
    }

    private static final Long2ObjectMap<Part> PARTS = new Long2ObjectOpenHashMap<>();
    /** The pools, the highest first. */
    private static List<Pool> pools = List.of();
    private static boolean changed;
    private static ClientLevel of;
    private static int next;
    private static long drawn;
    /** Which section's images are looked at first in the next frame: the one where this frame's looks ran out. */
    private static int turn;
    private static Block oil;
    /** The glowing faces of each model met, by its list of faces, and a model to tell by that they were all loaded anew. */
    private static final Map<List<BakedQuad>, float[]> FACES = new IdentityHashMap<>();
    private static BakedModel known;
    private static final RandomSource RANDOM = RandomSource.create();

    private static boolean on() { return ERClientConfig.INSTANCE.glowwormReflections.get(); }

    private static void forget() {
        PARTS.clear();
        FACES.clear();
        pools = List.of();
        changed = false;
    }

    // ------------------------------------------------------------------------------------------------ finding them

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        BakedModel model = level == null ? null : mc.getBlockRenderer().getBlockModel(ERBlocks.GLOWWORMS.get().defaultBlockState());
        if (level != of || model != known) {
            forget();
            of = level;
            known = model;
        }
        if (level == null || mc.player == null || !on()) {
            if (!PARTS.isEmpty()) forget();
            return;
        }
        SectionPos eye = SectionPos.of(BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition()));
        int wide = 2 * ACROSS + 1, high = 2 * UP + 1, all = wide * wide * high;
        for (int i = 0; i < SCAN; i++) {
            if (next >= all) {
                next = 0;
                // what the camera has left behind
                changed |= PARTS.keySet().removeIf((long k) -> Math.abs(SectionPos.x(k) - eye.x()) > ACROSS + 1
                        || Math.abs(SectionPos.z(k) - eye.z()) > ACROSS + 1 || Math.abs(SectionPos.y(k) - eye.y()) > UP + 1);
            }
            int n = next++;
            look(level, eye.x() - ACROSS + n % wide, eye.y() - UP + n / (wide * wide), eye.z() - ACROSS + n / wide % wide);
        }
        if (changed) gather();
    }

    private static boolean lights(BlockState s) {
        return s.is(ERBlocks.GLOWWORMS.get()) || s.is(ERBlocks.GLOWWORM_THREADS.get()) || s.is(ERBlocks.GLOWWORM_THREADS_PLANT.get());
    }

    /** Whether a block is still water, or Esoterra: Core's crude oil. */
    private static boolean mirrors(BlockState s) {
        FluidState f = s.getFluidState();
        return f.isSource() && (f.is(FluidTags.WATER) || s.is(oil));
    }

    /** Notes the lights and the pools in a section of a chunk. */
    private static void look(ClientLevel level, int sx, int sy, int sz) {
        if (oil == null) {
            Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("esoterra_core", "crude_oil"));
            oil = b == null ? Blocks.AIR : b;
        }
        long key = SectionPos.asLong(sx, sy, sz);
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, false);
        int index = level.getSectionIndexFromSectionY(sy);
        LevelChunkSection section = chunk == null || index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);
        if (section == null || section.hasOnlyAir() || !section.maybeHas(s -> lights(s) || mirrors(s))) {
            changed |= PARTS.remove(key) != null;
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        List<Row> rows = new ArrayList<>();
        int[] found = new int[64];
        int n = 0;
        long sum = 1;
        for (int y = 0; y < 16; y++) {
            short[] water = null, oils = null;
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState s = section.getBlockState(x, y, z);
                if (s.isAir()) continue;
                int at = y << 8 | z << 4 | x;
                if (lights(s)) {
                    if (n == found.length) found = Arrays.copyOf(found, 2 * n);
                    found[n++] = at;
                    sum = sum * 31 + (at << 3 | (s.is(ERBlocks.GLOWWORMS.get()) ? s.getValue(GlowwormsBlock.WORMS) : s.is(ERBlocks.GLOWWORM_THREADS.get()) ? 0 : 4));
                } else if (mirrors(s) && (y < 15 ? section.getBlockState(x, y + 1, z) : level.getBlockState(p.set((sx << 4) + x, (sy << 4) + 16, (sz << 4) + z))).isAir()) {
                    boolean black = s.is(oil);
                    short[] to = black ? oils != null ? oils : (oils = new short[16]) : water != null ? water : (water = new short[16]);
                    to[z] |= 1 << x;
                    sum = sum * 31 + (at << 3 | (black ? 5 : 6));
                }
            }
            if (water != null) rows.add(new Row((sy << 4) + y, false, water));
            if (oils != null) rows.add(new Row((sy << 4) + y, true, oils));
        }
        // the same as last time: its lights keep what they know of their images
        Part before = PARTS.get(key);
        if (before != null && before.sum == sum) return;
        Light[] all = new Light[n];
        for (int i = 0; i < n; i++) {
            int x = found[i] & 15, z = found[i] >> 4 & 15, y = found[i] >> 8;
            BlockState s = section.getBlockState(x, y, z);
            p.set((sx << 4) + x, (sy << 4) + y, (sz << 4) + z);
            all[i] = new Light(p.getX(), p.getY(), p.getZ(), drops(s, p), faces(s, p));
        }
        PARTS.put(key, new Part(all, n == 0 ? 0 : all[0].y, n == 0 ? 0 : all[n - 1].y, rows, sum));
        changed = true;
    }

    /** The lights of a block of glowworms as water shows them, one for each handful, or of a length of thread, a bead on each strand. */
    private static Drop[] drops(BlockState s, BlockPos p) {
        boolean worms = s.is(ERBlocks.GLOWWORMS.get());
        Drop[] out = new Drop[worms ? s.getValue(GlowwormsBlock.WORMS) : STRANDS.length];
        for (int k = 0; k < out.length; k++) {
            long h = p.asLong() * 0x9E3779B97F4A7C15L + k * 0xBF58476D1CE4E5B9L;
            h ^= h >>> 29;
            float a = (h & 1023) / 1023F, b = (h >> 10 & 1023) / 1023F, phase = (h >> 30 & 1023) / 1023F * Mth.TWO_PI;
            int colour = COLOURS[(int) ((h >> 20 & 1023) * COLOURS.length >> 10)];
            out[k] = worms ? new Drop(p.getX() + 0.1F + 0.8F * a, p.getY() + 0.94F, p.getZ() + 0.1F + 0.8F * b, WIDTH, 1, colour, phase)
                    : new Drop(p.getX() + STRANDS[k], p.getY() + 0.05F + 0.9F * a, p.getZ() + (k == 1 ? 1 - STRANDS[k] : STRANDS[k]), BEAD, BEADS_SHINE, colour, phase);
        }
        return out;
    }

    /** The faces of the model a block shows here (the one its place picks) that are lit by themselves. */
    private static float[] faces(BlockState s, BlockPos p) {
        RANDOM.setSeed(s.getSeed(p));
        List<BakedQuad> all = Minecraft.getInstance().getBlockRenderer().getBlockModel(s).getQuads(s, null, RANDOM, ModelData.EMPTY, null);
        if (FACES.size() > 256) FACES.clear();   // a model that makes its list of faces anew each time
        return FACES.computeIfAbsent(all, GlowwormMirror::glowing);
    }

    private static float[] glowing(List<BakedQuad> quads) {
        float[] out = new float[quads.size() * FACE];
        int n = 0;
        for (BakedQuad q : quads) {
            int[] v = q.getVertices();
            int light = v[IQuadTransformer.UV2] >> 4 & 15;
            if (light < 8) continue;
            for (int c = 0; c < 4; c++) for (int k = 0; k < 5; k++)
                out[n + 5 * c + k] = Float.intBitsToFloat(v[c * IQuadTransformer.STRIDE + (k < 3 ? IQuadTransformer.POSITION + k : IQuadTransformer.UV0 + k - 3)]);
            Vector3f a = corner(out, n, 0), way = corner(out, n, 1).sub(a).cross(corner(out, n, 2).sub(a));
            out[n + 20] = way.x;
            out[n + 21] = way.y;
            out[n + 22] = way.z;
            out[n + 23] = light;
            n += FACE;
        }
        return Arrays.copyOf(out, n);
    }

    private static Vector3f corner(float[] a, int face, int c) { return new Vector3f(a[face + 5 * c], a[face + 5 * c + 1], a[face + 5 * c + 2]); }

    /** Joins the sections' rows of liquid into pools, by their heights. */
    private static void gather() {
        changed = false;
        Long2ObjectMap<Pool> by = new Long2ObjectOpenHashMap<>();
        for (Long2ObjectMap.Entry<Part> e : PARTS.long2ObjectEntrySet())
            for (Row r : e.getValue().rows) by.computeIfAbsent(2L * r.y + (r.oil ? 1 : 0), k -> new Pool(r.y, r.oil))
                    .chunks.put(ChunkPos.asLong(SectionPos.x(e.getLongKey()), SectionPos.z(e.getLongKey())), r.at);
        // a pool that was there before stays the same one to the images on it
        for (Pool p : pools) {
            Pool now = by.get(2L * p.y + (p.oil ? 1 : 0));
            p.chunks.clear();
            p.rows = null;
            if (now == null) continue;
            p.chunks.putAll(now.chunks);
            by.put(2L * p.y + (p.oil ? 1 : 0), p);
        }
        List<Pool> all = new ArrayList<>(by.values());
        all.sort(Comparator.comparingInt((Pool p) -> -p.y));
        pools = all;
    }

    // ------------------------------------------------------------------------------------------------ drawing them

    /** One frame's eye, what it draws, and what is left of its looks. */
    private static final class Frame {
        final ClientLevel level;
        final Vec3 eye;
        final Vector3f ahead;
        final Frustum view;
        /** Whether a shader pack draws the world, and its water with it. */
        final boolean pack;
        final float time, step;
        final long tick;
        /** Where the eye is, for the oil's swell and film: small enough to be exact. */
        final float ox, oz;
        /** The pools that the lights of the section being drawn can have their images on, the highest first. */
        final List<Pool> near = new ArrayList<>();
        /** What is left of the looks, whether it is the turn of the lights being drawn, and whether one of them went without. */
        int looks = LOOKS;
        boolean may, without;

        Frame(ClientLevel level, PoseStack pose, Camera camera, boolean pack, float partial, float step) {
            this.level = level;
            eye = camera.getPosition();
            ahead = camera.getLookVector();
            view = new Frustum(pose.last().pose(), RenderSystem.getProjectionMatrix());
            view.prepare(eye.x, eye.y, eye.z);
            this.pack = pack;
            this.step = step;
            tick = level.getGameTime();
            time = (tick % 24000 + partial) / 20F;
            ox = (float) (eye.x % 4096);
            oz = (float) (eye.z % 4096);
        }
    }

    private static final BufferBuilder WATER = new BufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 8 * 256),
            OIL = new BufferBuilder(DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize() * 8 * 1024);

    /** Without a shader pack: over the liquids, as soon as they are drawn. */
    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && !AuraDraw.Shaders.inUse())
            render(event.getPoseStack(), event.getCamera(), event.getPartialTick(), false);
    }

    /**
     * The world is drawn, and under a shader pack finished: its last pass is on the screen, with the depth it left
     * (mixin.client.GameRendererMixin). Now the oil's images are added to it.
     */
    public static void afterWorld(PoseStack pose, float partialTick) {
        if (AuraDraw.Shaders.inUse()) render(pose, Minecraft.getInstance().gameRenderer.getMainCamera(), partialTick, true);
    }

    private static void render(PoseStack pose, Camera camera, float partialTick, boolean pack) {
        ClientLevel level = Minecraft.getInstance().level;
        if (pools.isEmpty() || level == null || level != of || !on()) return;
        long now = Util.getMillis();
        Frame f = new Frame(level, pose, camera, pack, partialTick, Math.min(1, (now - drawn) / 250F));
        drawn = now;
        WATER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        OIL.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int from = turn, at = 0;
        turn = 0;
        for (Long2ObjectMap.Entry<Part> e : PARTS.long2ObjectEntrySet()) {
            Part part = e.getValue();
            f.may = at++ >= from && !f.without;
            double x = SectionPos.x(e.getLongKey()) * 16 - f.eye.x, z = SectionPos.z(e.getLongKey()) * 16 - f.eye.z;
            if (part.lights.length == 0 || Mth.square(x + 8) + Mth.square(z + 8) > Mth.square(FAR + 11.4)) continue;
            f.near.clear();
            for (Pool pool : pools) if (part.high > pool.y && part.low < pool.y + DROP && !hidden(f, part, pool, x, z)) f.near.add(pool);
            if (!f.near.isEmpty()) for (Light l : part.lights) mirror(f, l);
            if (f.may && f.without) turn = at - 1;
        }
        BufferBuilder.RenderedBuffer water = WATER.end(), oils = OIL.end();
        if (water.isEmpty() && oils.isEmpty()) {
            water.release();
            oils.release();
            return;
        }
        if (pack) {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            BufferUploader.invalidate();
        }
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.mulPoseMatrix(pose.last().pose());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        if (pack) {
            // a pack may shift each frame by a part of a pixel, which on a pool far off is a good way over its surface
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-2.0F, -10.0F);
        }
        try {
            // the blocks' own pixels, as crisp as on the blocks
            Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).setFilter(false, false);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
            draw(oils, GameRenderer::getPositionTexColorShader);
            draw(water, GameRenderer::getPositionColorShader);
        } finally {
            if (pack) {
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
            }
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            view.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void draw(BufferBuilder.RenderedBuffer b, Supplier<ShaderInstance> shader) {
        if (b.isEmpty()) {
            b.release();
            return;
        }
        RenderSystem.setShader(shader);
        BufferUploader.drawWithShader(b);
    }

    /** Whether no light of a section whose corner lies ({@code x}, {@code z}) from the eye can have its image on a pool in sight. */
    private static boolean hidden(Frame f, Part part, Pool pool, double x, double z) {
        double over = f.eye.y - pool.surface;
        if (over < 0.05 || over > FAR) return true;
        // the box round its images: a high light's lies nearer the eye than a low one's
        double t0 = mirrored(f.eye.y, part.high + 1, pool.surface), t1 = mirrored(f.eye.y, Math.max(part.low, pool.surface), pool.surface);
        return !f.view.isVisible(new AABB(f.eye.x + Math.min(x * t0, x * t1), pool.y, f.eye.z + Math.min(z * t0, z * t1),
                f.eye.x + Math.max((x + 16) * t0, (x + 16) * t1), pool.y + 1, f.eye.z + Math.max((z + 16) * t0, (z + 16) * t1)));
    }

    /**
     * Where a mirror at height {@code surface} shows a light to the eye: the share of the way over the ground from the eye
     * to the light. Both are to be over it.
     */
    static double mirrored(double eyeY, double lightY, double surface) { return (eyeY - surface) / (eyeY - surface + lightY - surface); }

    /** How much of a light a pool gives back, seen at an angle whose sine is {@code low}: most when it is low, and more on black oil than on water. */
    static float given(float low, boolean oil) {
        float most = (1 - low) * (1 - low);
        return oil ? 0.7F + 0.3F * most : 0.2F + 0.75F * most;
    }

    /** Whether nothing solid stands between a light and its image. */
    private static boolean clear(BlockGetter level, Vec3 image, Vec3 light) {
        return BlockGetter.traverseBlocks(image, light, level, (in, p) -> in.getBlockState(p).canOcclude() ? Boolean.FALSE : null, in -> Boolean.TRUE);
    }

    /** Whether a pool lies where it would show a block of lights to the eye, its middle or either end. */
    private static boolean shows(Frame f, Pool pool, Light l) {
        double low = l.y - pool.surface;
        if (low <= 0 || low > DROP) return false;
        double over = f.eye.y - pool.surface, dx = l.x + 0.5 - f.eye.x, dz = l.z + 0.5 - f.eye.z;
        for (int k = 0; k < 3; k++) {
            double t = over / (over + low + (k == 0 ? 0.5 : k == 1 ? 0 : 1)), x = dx * t, z = dz * t;
            if (x * f.ahead.x() - over * f.ahead.y() + z * f.ahead.z() > 0   // not behind the camera
                    && pool.has(Mth.floor(f.eye.x + x), Mth.floor(f.eye.z + z))) return true;
        }
        return false;
    }

    /**
     * Draws the images of a block of lights: one on every pool that lies where it shows it, as pools at two heights both
     * do, if the way from the light to it is free. (A light hangs over the pools of several storeys, and those under its own
     * show it only through a hole in the floor.) A look along that way holds for a while. Under a sky of lights there are
     * more to look along than one frame can: they take turns, and images that are new go first. The pools are asked only
     * every few ticks, as there may be thirty of them down the slopes of the vent field.
     */
    private static void mirror(Frame f, Light l) {
        List<Image> images = l.images;
        if (f.tick >= l.asks) {
            l.asks = f.tick + ASKS + (l.x * 5 + l.y + l.z * 3 & 3);
            for (int k = images.size() - 1; k >= 0; k--) if (f.tick - images.get(k).shown > HOLDS) images.remove(k);
            for (int k = 0; k < f.near.size(); k++) {
                Pool pool = f.near.get(k);
                if (!l.on(pool) && shows(f, pool, l)) images.add(new Image(pool));
            }
        }
        for (int k = 0; k < images.size(); k++) if (shows(f, images.get(k).on, l)) mirror(f, l, images.get(k));
    }

    private static void mirror(Frame f, Light l, Image i) {
        Pool pool = i.on;
        double dx = l.x + 0.5 - f.eye.x, dz = l.z + 0.5 - f.eye.z, t = mirrored(f.eye.y, l.y + 0.5, pool.surface);
        int x = Mth.floor(f.eye.x + dx * t), z = Mth.floor(f.eye.z + dz * t);
        i.shown = f.tick;
        if (f.tick > i.until || x != i.x || z != i.z) {
            if (i.until < 0 ? f.looks > 0 : f.may && f.looks > NEW) {
                f.looks--;
                i.clear = clear(f.level, new Vec3(f.eye.x + dx * t, pool.y + 1.02, f.eye.z + dz * t), new Vec3(l.x + 0.5, l.y + 0.5, l.z + 0.5));
                i.x = x;
                i.z = z;
                i.until = f.tick + HOLDS + (l.x * 7 + l.y * 3 + l.z & 15);
            } else if (f.may) f.without = true;
        }
        i.seen = Mth.clamp(i.seen + (i.clear ? f.step : -f.step), 0, 1);
        if (i.seen <= 0) return;
        if (pool.oil) {
            double over = f.eye.y - pool.surface, across = Math.sqrt(dx * dx + dz * dz), up = l.y + 0.5 - pool.surface, way = Math.sqrt(across * across + (over + up) * (over + up));
            if (way > FAR || across < 0.01) return;
            float low = (float) ((over + up) / way);
            faces(f, pool, l, (float) (dx / across), (float) (dz / across), low, given(low, true) * i.seen * Math.min(1, (FAR - (float) way) / 24));
        } else if (!f.pack) for (Drop d : l.drops) drop(f, pool, d, i.seen);
    }

    /**
     * A block's glowing faces on oil: each corner where the mirror shows it, moved a little by the swell. A thread's long
     * faces bend with it; the many small ones of a handful of glowworms lie so close together that they move as one.
     */
    private static void faces(Frame f, Pool pool, Light l, float fx, float fz, float low, float shine) {
        float over = (float) (f.eye.y - pool.surface), bx = (float) (l.x - f.eye.x), by = l.y - pool.surface, bz = (float) (l.z - f.eye.z);
        float stray = SWAY / Math.max(low, 0.12F), y = LIFT - over, swell = 0, film = 0;
        int alpha = Mth.clamp((int) (shine * 255), 0, 255);
        float[] a = l.faces;
        boolean small = a.length > 8 * FACE;
        if (small) {
            float t = over / (over + by + 0.5F), x = (bx + 0.5F) * t, z = (bz + 0.5F) * t;
            swell = swell(f, x, z, over, stray);
            film = film(f, x, z);
        }
        for (int q = 0; q < a.length; q += FACE) {
            // seen from the eye's own image under the pool: only the faces turned to it
            if (a[q + 20] * (bx + a[q]) + a[q + 21] * (by + a[q + 1] + over) + a[q + 22] * (bz + a[q + 2]) >= 0) continue;
            // in the colour the block itself has here, which the cave tints (a shader pack's light has no such tint)
            int lit = f.pack ? -1 : CaveAtmosphere.litBy((int) a[q + 23]), r = lit & 255, g = lit >> 8 & 255, b = lit >> 16 & 255;
            for (int c = q; c < q + 20; c += 5) {
                float t = over / (over + Math.max(by + a[c + 1], 0)), x = (bx + a[c]) * t, z = (bz + a[c + 2]) * t;
                if (!small) {
                    swell = swell(f, x, z, over, stray);
                    film = film(f, x, z);
                }
                OIL.vertex(x + fx * swell, y, z + fz * swell).uv(a[c + 3], a[c + 4]).color(r, (int) (g * film), b, alpha).endVertex();
            }
        }
    }

    /** How far the oil's slow swell moves an image that lies ({@code x}, {@code z}) from the eye, away from it. */
    private static float swell(Frame f, float x, float z, float over, float stray) {
        float wx = f.ox + x, wz = f.oz + z;
        return Mth.sqrt(x * x + over * over + z * z) * stray * (Mth.sin(0.9F * wx + 0.55F * wz + 0.5F * f.time) + 0.6F * Mth.sin(1.3F * wz - 0.7F * wx + 0.37F * f.time));
    }

    /** How much of a light's green the film on the oil leaves there: it lies in slow streaks. */
    private static float film(Frame f, float x, float z) {
        float wx = f.ox + x, wz = f.oz + z, s = Mth.sin(0.9F * wx + 0.35F * wz + 1.7F * Mth.sin(0.55F * wz + 0.07F * f.time));
        return 1 - 0.5F * s * s;
    }

    /** A light on water: a soft drop, drawn out toward the eye, that trembles. */
    private static void drop(Frame f, Pool pool, Drop l, float seen) {
        float over = (float) (f.eye.y - pool.surface), up = l.y - pool.surface, t = over / (over + up);
        float lx = (float) (l.x - f.eye.x), lz = (float) (l.z - f.eye.z), x = lx * t, z = lz * t, time = f.time;
        float across = Mth.sqrt(lx * lx + lz * lz), way = Mth.sqrt(across * across + (over + up) * (over + up));
        if (way > FAR || across < 0.01F) return;
        float fx = lx / across, fz = lz / across, near = way * t, low = over / near;
        // the image strays a little toward the eye and to the side
        float stray = near * 0.012F * (Mth.sin(time * 1.7F + l.phase) + 0.6F * Mth.sin(time * 2.9F + 2.3F * l.phase));
        float side = near * 0.002F * Mth.sin(time * 2.3F + 1.7F * l.phase);
        x += fx * stray - fz * side;
        z += fz * stray + fx * side;
        if (!pool.has(Mth.floor(f.eye.x + x), Mth.floor(f.eye.z + z))) return;
        float wide = Math.max(l.wide / 2 / way, LEAST) * near, lengthways = Math.min(1.2F, wide * 2.6F / Math.max(low, 0.06F));
        float shine = given(low, false) * l.shine * seen * (0.8F + 0.2F * Mth.sin(time * 3.1F + 3.1F * l.phase)) * Math.min(1, (FAR - way) / 24);
        int alpha = Mth.clamp((int) (shine * 255), 0, 255);
        float y = LIFT - over, rx = -fz * wide, rz = fx * wide, ax = fx * lengthways, az = fz * lengthways;
        // brightest in the middle, gone at both ends
        half(x, y, z, rx, rz, ax, az, l.colour, alpha);
        half(x, y, z, -rx, -rz, -ax, -az, l.colour, alpha);
    }

    private static void half(float x, float y, float z, float rx, float rz, float ax, float az, int c, int alpha) {
        int r = c >> 16 & 255, g = c >> 8 & 255, bl = c & 255;
        WATER.vertex(x - rx, y, z - rz).color(r, g, bl, alpha).endVertex();
        WATER.vertex(x + rx, y, z + rz).color(r, g, bl, alpha).endVertex();
        WATER.vertex(x + rx * 0.5F + ax, y, z + rz * 0.5F + az).color(r, g, bl, 0).endVertex();
        WATER.vertex(x - rx * 0.5F + ax, y, z - rz * 0.5F + az).color(r, g, bl, 0).endVertex();
    }
}

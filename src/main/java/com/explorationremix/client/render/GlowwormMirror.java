package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.GlowwormsBlock;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The glowworms' lights mirrored on the lakes under them (0.46.3). The game's water mirrors nothing, and a sky of small
 * lights over black water looks like half a picture. So each light near the camera is drawn a second time where a mirror
 * would show it: on the water's surface, where the straight line from the eye to the light's image under the lake meets
 * it. The images move over the water as one walks along the shore, drawn out a little toward the eye and trembling, as on
 * water that is almost still; faint looking straight down and bright at a low angle, as water mirrors.
 *
 * <p>The lights are looked for a few chunk sections a tick ({@link #SCAN}), so finding them costs nothing one would
 * notice, and drawn after the water in one batch. A shader pack mirrors the world itself, so with one in use nothing is
 * drawn. Client setting {@code caves.glowwormReflections}.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class GlowwormMirror {
    private GlowwormMirror() {}

    /** How far off the lights are looked for: chunks across, sections up and down; and how many sections a tick. */
    private static final int ACROSS = 4, UP = 3, SCAN = 14;
    /** The deepest drop from a light to its lake, and how long the light's way over the water to the eye may be. */
    private static final int DROP = 40;
    static final float FAR = 84;
    /** A light's width, and the least angle one takes up, so that it never thins to nothing between the pixels. */
    private static final float WIDTH = 0.1F, LEAST = 0.0012F;
    /** The top of still water in its block. */
    private static final float SURFACE = 8 / 9F;
    private static final int[] COLOURS = {0x3E7CF0, 0x5C9EFF, 0x5C9EFF, 0x8CC0FF, 0x8CC0FF, 0xC4E0FF};

    /** One light, the surface of the water under it, its colour and its place in the trembling. */
    private record Light(float x, float y, float z, float water, int colour, float phase) {}

    private static final Long2ObjectMap<Light[]> LIGHTS = new Long2ObjectOpenHashMap<>();
    private static ClientLevel of;
    private static int next;
    private static BufferBuilder builder;

    private static boolean on() { return ERClientConfig.INSTANCE.glowwormReflections.get() && !AuraDraw.Shaders.inUse(); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level != of) {
            LIGHTS.clear();
            of = level;
        }
        if (level == null || mc.player == null || !on()) {
            if (!LIGHTS.isEmpty()) LIGHTS.clear();
            return;
        }
        SectionPos eye = SectionPos.of(BlockPos.containing(mc.gameRenderer.getMainCamera().getPosition()));
        int wide = 2 * ACROSS + 1, high = 2 * UP + 1, all = wide * wide * high;
        for (int i = 0; i < SCAN; i++) {
            if (next >= all) {
                next = 0;
                // what the camera has left behind
                LIGHTS.keySet().removeIf((long k) -> Math.abs(SectionPos.x(k) - eye.x()) > ACROSS + 1
                        || Math.abs(SectionPos.z(k) - eye.z()) > ACROSS + 1 || Math.abs(SectionPos.y(k) - eye.y()) > UP + 1);
            }
            int n = next++;
            look(level, eye.x() - ACROSS + n % wide, eye.y() - UP + n / (wide * wide), eye.z() - ACROSS + n / wide % wide);
        }
    }

    /** Notes the lights in a section of a chunk that hang over water. */
    private static void look(ClientLevel level, int sx, int sy, int sz) {
        long key = SectionPos.asLong(sx, sy, sz);
        LevelChunk chunk = level.getChunkSource().getChunk(sx, sz, false);
        int index = level.getSectionIndexFromSectionY(sy);
        LevelChunkSection section = chunk == null || index < 0 || index >= chunk.getSectionsCount() ? null : chunk.getSection(index);
        if (section == null || section.hasOnlyAir() || !section.maybeHas(s -> s.is(ERBlocks.GLOWWORMS.get()))) {
            LIGHTS.remove(key);
            return;
        }
        List<Light> found = new ArrayList<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        float lake = Float.NaN;
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            BlockState s = section.getBlockState(x, y, z);
            if (!s.is(ERBlocks.GLOWWORMS.get())) continue;
            int bx = (sx << 4) + x, by = (sy << 4) + y, bz = (sz << 4) + z;
            float water = waterUnder(level, p, bx, by, bz);
            // over a shore: the lake beside it mirrors the light all the same
            if (Float.isNaN(water)) water = lake;
            else lake = water;
            if (Float.isNaN(water) || water > by) continue;
            for (int k = 0; k < s.getValue(GlowwormsBlock.WORMS); k++) {
                long h = BlockPos.asLong(bx, by, bz) * 0x9E3779B97F4A7C15L + k * 0xBF58476D1CE4E5B9L;
                h ^= h >>> 29;
                found.add(new Light(bx + 0.1F + 0.8F * (h & 1023) / 1023F, by + 0.94F, bz + 0.1F + 0.8F * (h >> 10 & 1023) / 1023F, water,
                        COLOURS[(int) ((h >> 20 & 1023) * COLOURS.length >> 10)], (h >> 30 & 1023) / 1023F * Mth.TWO_PI));
            }
        }
        LIGHTS.put(key, found.toArray(Light[]::new));
    }

    private static float waterUnder(ClientLevel level, BlockPos.MutableBlockPos p, int x, int y, int z) {
        for (int d = 1; d <= DROP; d++) {
            BlockState s = level.getBlockState(p.set(x, y - d, z));
            if (s.isAir()) continue;
            return s.getFluidState().is(FluidTags.WATER) ? y - d + SURFACE : Float.NaN;
        }
        return Float.NaN;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || LIGHTS.isEmpty() || !on()) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || level != of) return;
        Vec3 eye = event.getCamera().getPosition();
        Vector3f ahead = event.getCamera().getLookVector();
        float time = (level.getGameTime() % 24000 + event.getPartialTick()) / 20F;
        if (builder == null) builder = new BufferBuilder(DefaultVertexFormat.POSITION_COLOR.getVertexSize() * 8 * 1024);
        BufferBuilder b = builder;
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (Light[] lights : LIGHTS.values()) for (Light l : lights) any |= image(b, level, p, eye, ahead, l, time);
        BufferBuilder.RenderedBuffer done = b.end();
        if (!any) {
            done.release();
            return;
        }
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.mulPoseMatrix(event.getPoseStack().last().pose());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            BufferUploader.drawWithShader(done);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            view.popPose();
            RenderSystem.applyModelViewMatrix();
        }
    }

    /**
     * Where a mirror at height {@code water} shows a light to the eye: the share of the way over the ground from the eye
     * to the light. Both are to be over the water.
     */
    static double mirrored(double eyeY, double lightY, double water) { return (eyeY - water) / (eyeY - water + lightY - water); }

    /** How much of a light water gives back, seen at an angle whose sine is {@code low}: most when it is low. */
    static float given(float low) { return 0.2F + 0.75F * (1 - low) * (1 - low); }

    private static boolean image(BufferBuilder b, ClientLevel level, BlockPos.MutableBlockPos p, Vec3 eye, Vector3f ahead, Light l,
                                 float time) {
        float over = (float) (eye.y - l.water);
        if (over < 0.05F) return false;
        float lx = (float) (l.x - eye.x), lz = (float) (l.z - eye.z), across = Mth.sqrt(lx * lx + lz * lz);
        float way = Mth.sqrt(across * across + (over + l.y - l.water) * (over + l.y - l.water));
        if (way > FAR || across < 0.01F) return false;
        float t = (float) mirrored(eye.y, l.y, l.water), fx = lx / across, fz = lz / across, near = way * t;
        // the water trembles: the image strays a little toward the eye and to the side
        float stray = near * 0.012F * (Mth.sin(time * 1.7F + l.phase) + 0.6F * Mth.sin(time * 2.9F + 2.3F * l.phase));
        float side = near * 0.002F * Mth.sin(time * 2.3F + 1.7F * l.phase);
        float x = lx * t + fx * stray - fz * side, z = lz * t + fz * stray + fx * side;
        if (x * ahead.x() - over * ahead.y() + z * ahead.z() < 0) return false;   // behind the camera
        BlockState at = level.getBlockState(p.set(Mth.floor(eye.x + x), Mth.floor(l.water), Mth.floor(eye.z + z)));
        if (!at.getFluidState().is(FluidTags.WATER) || !level.getBlockState(p.move(0, 1, 0)).isAir()) return false;
        float low = over / near, wide = Math.max(WIDTH / 2 / way, LEAST) * near, lengthways = Math.min(1.2F, wide * 2.6F / Math.max(low, 0.06F));
        float shine = given(low) * (0.8F + 0.2F * Mth.sin(time * 3.1F + 3.1F * l.phase)) * Math.min(1, (FAR - way) / 24);
        int alpha = Mth.clamp((int) (shine * 255), 0, 255), c = l.colour;
        float y = -over + 0.006F, rx = -fz * wide, rz = fx * wide, ax = fx * lengthways, az = fz * lengthways;
        // brightest in the middle, gone at both ends
        half(b, x, y, z, rx, rz, ax, az, c, alpha);
        half(b, x, y, z, -rx, -rz, -ax, -az, c, alpha);
        return true;
    }

    private static void half(BufferBuilder b, float x, float y, float z, float rx, float rz, float ax, float az, int c, int alpha) {
        int r = c >> 16 & 255, g = c >> 8 & 255, bl = c & 255;
        b.vertex(x - rx, y, z - rz).color(r, g, bl, alpha).endVertex();
        b.vertex(x + rx, y, z + rz).color(r, g, bl, alpha).endVertex();
        b.vertex(x + rx * 0.5F + ax, y, z + rz * 0.5F + az).color(r, g, bl, 0).endVertex();
        b.vertex(x - rx * 0.5F + ax, y, z - rz * 0.5F + az).color(r, g, bl, 0).endVertex();
    }
}

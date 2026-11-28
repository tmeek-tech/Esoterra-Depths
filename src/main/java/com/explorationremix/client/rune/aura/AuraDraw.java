package com.explorationremix.client.rune.aura;

import com.explorationremix.client.rune.fx.GlowRender;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How the rune looks' layers are put on the screen (0.24.7): as light added onto what is behind them, in flat squares
 * (one a cell of a shell), each its own colour and strength. Without a shader pack, a layer seen in the world is added
 * among the world's own buffers ({@link GlowRender#BLADE}, drawn after the held items and the armor it lies over). In
 * first person, and under a shader pack, it is kept and added once the world is finished (after the pack's last pass,
 * which would otherwise paint its reflections over it), against the depth the world left, with the projection and view
 * the piece was drawn with: whatever covers the piece still covers its layer. In a screen (the inventory's picture of
 * the player) it goes straight into the screen's buffers.
 */
public final class AuraDraw {
    private AuraDraw() {}

    /** True while the game draws the world (the level and the hands); pieces drawn in screens are drawn at once. */
    private static boolean inLevel;

    /** Whether the world is being drawn now. */
    public static boolean inLevel() { return inLevel; }

    // ------------------------------------------------------------------------------------------------ a layer

    /** A layer to draw: four-cornered pieces where its piece was drawn, a colour at each corner (alpha: strength). */
    public static final class Lit {
        final Matrix4f proj, view;
        float[] xyz = new float[1024 * 3];
        float[] rgba = new float[1024 * 4];
        int verts;

        public Lit(Matrix4f proj, Matrix4f view) {
            this.proj = new Matrix4f(proj);
            this.view = new Matrix4f(view);
        }

        void vertex(float x, float y, float z, float r, float g, float b, float a) {
            if (verts * 3 == xyz.length) {
                xyz = Arrays.copyOf(xyz, xyz.length * 2);
                rgba = Arrays.copyOf(rgba, rgba.length * 2);
            }
            xyz[verts * 3] = x;
            xyz[verts * 3 + 1] = y;
            xyz[verts * 3 + 2] = z;
            rgba[verts * 4] = r;
            rgba[verts * 4 + 1] = g;
            rgba[verts * 4 + 2] = b;
            rgba[verts * 4 + 3] = a;
            verts++;
        }

        /** A square with its four corners in {@code c} (xyz each, from {@code o}), lit evenly. */
        public void square(float[] c, int o, float r, float g, float b, float a) {
            for (int q = 0; q < 4; q++) vertex(c[o + q * 3], c[o + q * 3 + 1], c[o + q * 3 + 2], r, g, b, a);
        }

        public boolean isEmpty() { return verts == 0; }

        void emit(VertexConsumer vc) {
            for (int v = 0; v < verts; v++) {
                vc.vertex(xyz[v * 3], xyz[v * 3 + 1], xyz[v * 3 + 2]).color(rgba[v * 4], rgba[v * 4 + 1], rgba[v * 4 + 2], rgba[v * 4 + 3]).endVertex();
            }
        }
    }

    /**
     * Where a layer goes: kept for the end of the world ({@code later}: first person, or a shader pack in use), into the
     * world's buffers, or (outside the world: a screen) straight into the buffers given.
     */
    public static void put(Lit lit, boolean later, MultiBufferSource buffers) {
        if (lit == null || lit.isEmpty()) return;
        if (inLevel && later) PENDING.add(lit);
        else lit.emit(buffers.getBuffer(GlowRender.BLADE));
    }

    // ------------------------------------------------------------------------------------------------ the eye

    /** The eye in the space a piece was drawn in (from the view it was drawn with): faces turned away from it are left out. */
    public static Vector3f eye(Matrix4f view) {
        return new Matrix4f(view).invert().transformPosition(new Vector3f());
    }

    // ------------------------------------------------------------------------------------------------ drawing after the world

    /** Layers to draw once the world is finished (first person always, in the world under a shader pack). */
    private static final List<Lit> PENDING = new ArrayList<>();
    private static final BufferBuilder BUILDER = new BufferBuilder(16384);

    /** GameRenderer.renderLevel begins. */
    public static void beginLevel() {
        inLevel = true;
        PENDING.clear();
        HeldAura.beginLevel();
    }

    /** The world is drawn (and, under a shader pack, finished: its last pass is on the screen; the hand is in it). */
    public static void afterWorld() { flush(); }

    /** GameRenderer.renderLevel ends (without a shader pack, the hand has just been drawn). */
    public static void endLevel() {
        flush();
        inLevel = false;
    }

    /**
     * The kept layers, added onto the screen against the depth left there, each with the projection and view its piece
     * was drawn with (a hand's own, under a shader pack squeezed in depth as it was), nudged towards the eye so they win
     * against the piece they lie on.
     */
    private static void flush() {
        if (PENDING.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        mc.getMainRenderTarget().bindWrite(true);
        Matrix4f proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-2.0F, -10.0F);
        BufferUploader.invalidate();
        try {
            for (Lit lit : PENDING) {
                RenderSystem.setProjectionMatrix(lit.proj, VertexSorting.DISTANCE_TO_ORIGIN);
                view.setIdentity();
                view.mulPoseMatrix(lit.view);
                RenderSystem.applyModelViewMatrix();
                BUILDER.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                lit.emit(BUILDER);
                BufferUploader.drawWithShader(BUILDER.end());
            }
        } finally {
            PENDING.clear();
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            view.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(proj, sorting);
        }
    }

    // ------------------------------------------------------------------------------------------------ shader packs

    /** Oculus (Iris), if it is there: whether a shader pack draws the world, and whether this is its shadow pass. */
    public static final class Shaders {
        private static boolean looked;
        private static Object api;
        private static Method inUse, shadow;

        private Shaders() {}

        public static boolean inUse() { return ask(inUse); }

        public static boolean shadowPass() { return ask(shadow); }

        private static boolean ask(Method m) {
            if (!looked) look();
            if (api == null || m == null) return false;
            try {
                return Boolean.TRUE.equals(m.invoke(api));
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        private static void look() {
            looked = true;
            try {
                Class<?> c = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                Object a = c.getMethod("getInstance").invoke(null);
                inUse = c.getMethod("isShaderPackInUse");
                shadow = c.getMethod("isRenderingShadowPass");
                api = a;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                api = null;
            }
        }
    }
}

package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

/**
 * The fireflies' light added softly against the water, without a shader pack, in Fast and Fancy (0.26.1; see
 * {@link FireflyDraw}). Added against the depth the water left, a firefly skimming a pond had the bottom of its glow
 * cut off flat at the waterline, where its square dips behind the surface. So the depth of the solid world is kept
 * just before the water is drawn ({@link #keepSolidDepth}), and the light is added against that instead, with the
 * depth the water left at hand to the shader (assets' shaders/core/firefly_light): rock, creatures and the like still
 * hide a firefly as they did, while behind the water's surface (or glass, ice, a particle) its light fades smoothly to
 * about the share that shows through the game's own water.
 *
 * <p>The solid world's depth is copied into a depth picture of our own, made just like the game's (a copy between
 * depths of two kinds is refused), and drawn to through a frame of our own that holds the game's picture with that
 * depth. If either cannot be made, or the shader did not load, the fireflies are added the plain way.
 */
public final class FireflyLight {
    private FireflyLight() {}

    private static ShaderInstance shader;
    /** Our frame (the game's picture with our depth), our depth, its size, and the game's depth it was made to copy. */
    private static int frame = -1, depth = -1, width, height, copied = -1;
    /** The solid world's depth is in ours this frame. */
    private static boolean kept;
    /** Our frame could not be made to copy the game's depth: the plain way from then on. */
    private static boolean broken;

    /** RegisterShadersEvent (mod bus, from ClientSetup): the fireflies' light shader, again at each resource reload. */
    public static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(ExplorationRemix.MOD_ID, "firefly_light"), DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
        } catch (IOException | RuntimeException e) {
            shader = null;
            ExplorationRemix.LOGGER.warn("The fireflies' light shader did not load: they are added the plain way", e);
        }
    }

    /** GameRenderer.renderLevel begins. */
    static void beginLevel() {
        kept = false;
    }

    /** Whether the fireflies can be added the soft way now: the shader is there and the solid world's depth was kept. */
    static boolean ready() {
        return kept && shader != null && !broken;
    }

    /**
     * The solid world is drawn and the water is next (RenderLevelStageEvent AFTER_BLOCK_ENTITIES, the game's picture
     * bound): its depth is copied into ours. Banners and shields are put down just after this, so a firefly behind one
     * shows through it faintly, as through glass.
     */
    static void keepSolidDepth() {
        kept = false;
        if (shader == null || broken) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (!main.useDepth) return;
        try {
            if (copied != main.getDepthTextureId() || width != main.width || height != main.height) {
                if (!make(main)) {
                    broken = true;
                    return;
                }
            }
            attach(main);
            copy(main);
            kept = true;
        } finally {
            main.bindWrite(false);
        }
    }

    /**
     * Adds the fireflies' light (a finished batch of NEW_ENTITY squares, as eyes are drawn) onto the game's picture
     * through our frame, against the solid world's depth, the water's depth sampled by the shader.
     */
    static void draw(BufferBuilder.RenderedBuffer buffer) {
        kept = false;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ShaderInstance s = shader;
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        RenderSystem.setShader(() -> s);
        RenderSystem.setShaderTexture(0, FireflySwarmRenderer.TEXTURE);
        s.setSampler("CoverDepth", main.getDepthTextureId());
        // as eyes: added onto the picture, tested against the depth and not written to it
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        try {
            BufferUploader.drawWithShader(buffer);
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            main.bindWrite(false);
        }
    }

    // ------------------------------------------------------------------------------------------------ our frame

    /**
     * Makes our depth as the game's own is (the same kind: a copy between two kinds is refused) and our frame round it,
     * then tries a first copy: false (and logged) if any of it fails.
     */
    private static boolean make(RenderTarget main) {
        release();
        width = main.width;
        height = main.height;
        copied = main.getDepthTextureId();
        GlStateManager._bindTexture(copied);
        int format = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
        boolean stencil = format == GL30.GL_DEPTH_STENCIL || format == GL30.GL_DEPTH24_STENCIL8 || format == GL30.GL_DEPTH32F_STENCIL8;
        depth = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(depth);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, 0);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        int type = !stencil ? GL11.GL_FLOAT
                : format == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL30.GL_UNSIGNED_INT_24_8;
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, format, width, height, 0,
                stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT, type, null);
        GlStateManager._bindTexture(0);
        frame = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT,
                GL11.GL_TEXTURE_2D, depth, 0);
        attach(main);
        int status = GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        // a first copy, its error ours alone (any older one is let go first)
        for (int i = 0; i < 16 && GlStateManager._getError() != GL11.GL_NO_ERROR; i++) {}
        copy(main);
        int error = GlStateManager._getError();
        if (status == GL30.GL_FRAMEBUFFER_COMPLETE && error == GL11.GL_NO_ERROR) return true;
        ExplorationRemix.LOGGER.warn("The fireflies' soft light is off (depth format {}, frame status {}, copy error {}): they are added the plain way",
                Integer.toHexString(format), Integer.toHexString(status), Integer.toHexString(error));
        release();
        return false;
    }

    /** Our frame holds the game's picture (bound): its colour is where the light goes. */
    private static void attach(RenderTarget main) {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, main.getColorTextureId(), 0);
    }

    /** The game's depth, now, into ours. */
    private static void copy(RenderTarget main) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, frame);
        GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
    }

    private static void release() {
        if (frame >= 0) GlStateManager._glDeleteFramebuffers(frame);
        if (depth >= 0) TextureUtil.releaseTextureId(depth);
        frame = depth = -1;
        copied = -1;
    }
}

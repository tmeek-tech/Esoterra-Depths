package com.explorationremix.client.rune.skyward;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.joml.Matrix4f;

/**
 * Skyward on your screen (0.34.8; Taran's card answer for how the hold reads: "A ring round the crosshair"): while the hold
 * gathers, a thin ring round the crosshair fills clockwise from the top, a bright point at its head, pulsing faster in
 * its last two seconds. When the hold lifts you, the ring flares and spreads out as it goes; when it breaks, its light
 * dims and falls away. As you come up on the surface, a flash and then a wash of light blue over the whole view, clearing
 * as the light settles. Drawn in first person only, as the crosshair is; the wash in any view.
 */
public final class SkywardHud {
    /** The ring's radius and thickness (GUI pixels). */
    private static final float RADIUS = 9.5F, THICK = 1.6F;
    /** How long the ring takes to go once the hold has ended, and how long the wash takes to clear (ticks). */
    private static final float RING_GONE = 12.0F, WASH = 34.0F;
    private static final int TRACK = 0x46B4D6FF, FILL = 0xE6E4F1FF, POINT = 0xFFFFFFFF, SHADOW = 0x50000000;

    private SkywardHud() {}

    /** The ring round the crosshair (drawn with it). */
    public static void ring(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        if (mc.options.hideGui || mc.screen != null || !mc.options.getCameraType().isFirstPerson()) return;
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator()) return;
        float cx = width / 2.0F, cy = height / 2.0F;
        Matrix4f m = g.pose().last().pose();
        if (SkywardClient.holding(p)) {
            float k = SkywardClient.progress(p, partial);
            float age = SkywardClient.age(p, partial);
            // comes in over a few ticks
            float in = Mth.clamp(age / 4.0F, 0.0F, 1.0F);
            // in the last two seconds it pulses, quicker toward the end
            float pulse = k > 0.66F ? 0.5F + 0.5F * Mth.sin(age * (0.5F + 0.9F * (k - 0.66F) / 0.34F)) : 0.0F;
            float r = RADIUS * (0.85F + 0.15F * in);
            arc(m, cx, cy, r - THICK * 0.5F - 0.8F, r + THICK * 0.5F + 0.8F, 0.0F, 1.0F, scaleAlpha(SHADOW, in));
            arc(m, cx, cy, r - THICK * 0.5F, r + THICK * 0.5F, 0.0F, 1.0F, scaleAlpha(TRACK, in));
            if (k > 0.0F) {
                int fill = mixArgb(FILL, POINT, 0.5F * pulse * k);
                arc(m, cx, cy, r - THICK * 0.5F, r + THICK * 0.5F, 0.0F, k, scaleAlpha(fill, in));
                // a soft glow under the filled part, stronger as it fills
                arc(m, cx, cy, r - THICK * 0.5F - 1.2F, r + THICK * 0.5F + 1.2F, 0.0F, k, scaleAlpha(0x30BFD9FF, in * (0.4F + 0.6F * k + 0.4F * pulse)));
                // the bright point at its head
                float a = k * Mth.TWO_PI - Mth.HALF_PI;
                dot(m, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, 1.3F + 0.5F * pulse, scaleAlpha(POINT, in));
            }
            return;
        }
        float since = SkywardClient.sinceEnded(partial);
        if (since < 0.0F || since >= RING_GONE) return;
        float k = SkywardClient.endedGathered();
        float t = since / RING_GONE;
        switch (SkywardClient.end()) {
            case ROSE -> {
                // the ring flares white and spreads out as it goes
                float r = RADIUS + 14.0F * easeOut(t);
                float a = (1.0F - t) * (1.0F - t);
                arc(m, cx, cy, r - THICK * (1.0F - 0.6F * t), r + THICK * (1.0F - 0.6F * t), 0.0F, 1.0F, scaleAlpha(POINT, a));
                arc(m, cx, cy, r - 3.0F, r + 3.0F, 0.0F, 1.0F, scaleAlpha(0x40BFD9FF, a));
            }
            case FIZZLE -> {
                // its light dims, grey, and falls away from the head back to the top
                float left = k * (1.0F - easeOut(t));
                float a = 1.0F - t;
                arc(m, cx, cy, RADIUS - THICK * 0.5F, RADIUS + THICK * 0.5F, 0.0F, 1.0F, scaleAlpha(TRACK, a * 0.6F));
                if (left > 0.0F) arc(m, cx, cy, RADIUS - THICK * 0.5F, RADIUS + THICK * 0.5F, 0.0F, left, scaleAlpha(0xC09AA2AC, a));
            }
            default -> {
                // not yet known how it ended: held still a moment as it was
                if (since < 3.0F) {
                    arc(m, cx, cy, RADIUS - THICK * 0.5F, RADIUS + THICK * 0.5F, 0.0F, 1.0F, TRACK);
                    if (k > 0.0F) arc(m, cx, cy, RADIUS - THICK * 0.5F, RADIUS + THICK * 0.5F, 0.0F, k, FILL);
                }
            }
        }
    }

    /** The flash and the wash of light blue as you come up on the surface (drawn over the whole view). */
    public static void wash(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        if (mc.player == null) return;
        float since = SkywardClient.sinceArrived(partial);
        if (since < 0.0F || since >= WASH) return;
        float t = since / WASH;
        // a flash, whiter at first, then the light blue clearing slowly at first and quicker as it goes
        float flash = since < 4.0F ? 1.0F - since / 4.0F : 0.0F;
        float a = 0.62F * (1.0F - t) * (1.0F - t) * (1.0F - 0.5F * t) + 0.3F * flash;
        int rgb = mixArgb(0xFFBFD9FF, 0xFFFFFFFF, 0.7F * flash) & 0xFFFFFF;
        RenderSystem.disableDepthTest();
        g.fill(0, 0, width, height, (Math.round(Mth.clamp(a, 0.0F, 1.0F) * 255.0F) << 24) | rgb);
        RenderSystem.enableDepthTest();
    }

    private static float easeOut(float t) {
        float u = 1.0F - Mth.clamp(t, 0.0F, 1.0F);
        return 1.0F - u * u * u;
    }

    private static int scaleAlpha(int argb, float k) {
        int a = Math.round(((argb >>> 24) & 255) * Mth.clamp(k, 0.0F, 1.0F));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static int mixArgb(int x, int y, float k) {
        k = Mth.clamp(k, 0.0F, 1.0F);
        int out = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            float a = (x >>> shift) & 255, b = (y >>> shift) & 255;
            out |= (Math.round(a + (b - a) * k) & 255) << shift;
        }
        return out;
    }

    /**
     * A band of the ring from {@code from} to {@code to} of the way round (clockwise from the top), between radii
     * {@code r0} and {@code r1}, in one colour.
     */
    private static void arc(Matrix4f m, float cx, float cy, float r0, float r1, float from, float to, int argb) {
        if (to <= from || ((argb >>> 24) & 255) == 0) return;
        float a = ((argb >>> 24) & 255) / 255.0F, r = ((argb >> 16) & 255) / 255.0F, gr = ((argb >> 8) & 255) / 255.0F, b = (argb & 255) / 255.0F;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int steps = Math.max(2, (int) Math.ceil((to - from) * 72));
        for (int i = 0; i <= steps; i++) {
            float ang = (from + (to - from) * i / steps) * Mth.TWO_PI - Mth.HALF_PI;
            float c = Mth.cos(ang), s = Mth.sin(ang);
            buf.vertex(m, cx + c * r1, cy + s * r1, 0.0F).color(r, gr, b, a).endVertex();
            buf.vertex(m, cx + c * r0, cy + s * r0, 0.0F).color(r, gr, b, a).endVertex();
        }
        BufferUploader.drawWithShader(buf.end());
        RenderSystem.disableBlend();
    }

    /** A small round point of light. */
    private static void dot(Matrix4f m, float x, float y, float radius, int argb) {
        arc(m, x, y, 0.0F, radius, 0.0F, 1.0F, argb);
        arc(m, x, y, radius, radius + 1.0F, 0.0F, 1.0F, scaleAlpha(argb, 0.35F));
    }
}

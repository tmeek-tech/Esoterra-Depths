package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.rune.aura.AuraDraw;
import com.explorationremix.creature.FireflySwarm;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * When the fireflies are drawn (0.26.1). Without a shader pack the game draws the creatures first, then the water and
 * the other see-through blocks over whatever is already behind them: the fireflies, light added onto the picture and
 * nothing written to the depth, were laid under the surface of any pond behind them and seemed to be beneath it. So
 * they are kept when the game draws them with the creatures ({@link #keep}) and drawn once the water is down, just after
 * the game's own particles:
 * <ul>
 *   <li>Fast and Fancy: added onto the picture against the depth of the solid world, kept just before the water was
 *       drawn ({@link FireflyLight}), so rock, creatures and the like hide a firefly as they did; behind the water's
 *       surface its light fades softly to the share that shows through water, so a firefly skimming a pond is not cut
 *       off flat at the waterline. If that cannot be done (its shader did not load, or that depth could not be
 *       copied), they are added against the depth the water left, which hides them under the surface as the game's
 *       particles are hidden. With the eye under water they are drawn with the creatures as before, so the surface over
 *       the eye still lies over the fireflies above it.</li>
 *   <li>Fabulous: the game is drawing its particles' own layer, which it lays over the water or under it, by depth,
 *       when the picture is put together. The fireflies are drawn into that layer and written to its depth, so each one
 *       lies in front of the water or behind it, wherever it is.</li>
 *   <li>Under a shader pack: never kept, drawn with the creatures as always (the pack lays its water right, and draws
 *       them glowing as eyes).</li>
 * </ul>
 * If the moment after the particles never comes (another mod drawing the world its own way), the kept fireflies are
 * drawn once the world is done ({@link #afterWorld}) rather than lost.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class FireflyDraw {
    private FireflyDraw() {}

    /** A swarm the game drew with the creatures this frame, at its own partial tick. */
    private record Kept(FireflySwarm swarm, float partialTick) {}

    private static final List<Kept> KEPT = new ArrayList<>();
    private static BufferBuilder builder;

    /**
     * Keeps a swarm to draw after the water, if it is to be drawn there: true if kept (the renderer then draws nothing
     * now), false to draw it at once with the creatures.
     */
    static boolean keep(FireflySwarm swarm, float partialTick) {
        if (!later()) return false;
        KEPT.add(new Kept(swarm, partialTick));
        return true;
    }

    /** Whether swarms drawn now are kept for later: in the world, with no shader pack, the eye in the air or Fabulous on. */
    private static boolean later() {
        if (!AuraDraw.inLevel() || AuraDraw.Shaders.inUse()) return false;
        Minecraft mc = Minecraft.getInstance();
        return fabulous(mc) || mc.gameRenderer.getMainCamera().getFluidInCamera() != FogType.WATER;
    }

    /** Fabulous graphics: the game draws its particles into a layer of their own. */
    private static boolean fabulous(Minecraft mc) {
        return mc.levelRenderer.getParticlesTarget() != null;
    }

    /** GameRenderer.renderLevel begins: nothing left from the frame before. */
    public static void beginLevel() {
        KEPT.clear();
        FireflyLight.beginLevel();
    }

    /** The solid world is drawn, the water next: in Fast and Fancy its depth is kept for the soft way (FireflyLight). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void solidDrawn(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || KEPT.isEmpty()) return;
        if (!fabulous(Minecraft.getInstance())) FireflyLight.keepSolidDepth();
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || KEPT.isEmpty()) return;
        // under Fabulous the particles' layer is the one being drawn to here
        Way way = fabulous(Minecraft.getInstance()) ? Way.LAYERED : FireflyLight.ready() ? Way.SOFT : Way.PLAIN;
        flush(event.getPoseStack(), event.getCamera(), way);
    }

    /**
     * The world is drawn: any swarm still kept (the moment after the particles never came) is added onto the finished
     * picture against the depth it left, the level's view still in {@code pose}.
     */
    public static void afterWorld(PoseStack pose) {
        if (KEPT.isEmpty()) return;
        flush(pose, Minecraft.getInstance().gameRenderer.getMainCamera(), Way.PLAIN);
    }

    /**
     * How the kept fireflies go onto the picture: added against the solid world's depth and fading behind the water
     * ({@link FireflyLight}), added against the depth there is now, or (Fabulous) into the particles' layer, written to
     * its depth, each firefly's alpha following its brightness (that layer is laid over what is behind it by its alpha,
     * not added).
     */
    private enum Way { SOFT, PLAIN, LAYERED }

    /** Draws the kept swarms in one batch, from the camera, farthest first by depth. */
    private static void flush(PoseStack pose, Camera camera, Way way) {
        BufferBuilder b = builder();
        boolean layered = way == Way.LAYERED;
        try {
            RenderType type = layered ? Layered.TYPE : RenderType.eyes(FireflySwarmRenderer.TEXTURE);
            b.begin(type.mode(), type.format());
            Vec3 eye = camera.getPosition();
            for (Kept k : KEPT) {
                FireflySwarmRenderer.draw(k.swarm(), k.partialTick(), pose, b, eye.x, eye.y, eye.z, camera.rotation(), eye, layered);
            }
            if (way == Way.SOFT) {
                // added, so in any order
                FireflyLight.draw(b.end());
            } else {
                // the pose is the camera's view, so each square's depth is its distance down the view: farthest first
                type.end(b, VertexSorting.ORTHOGRAPHIC_Z);
            }
        } finally {
            KEPT.clear();
            // a draw that failed part way leaves the builder open: close it, or the next frame could not begin
            if (b.building()) b.end().release();
        }
    }

    private static BufferBuilder builder() {
        if (builder == null) builder = new BufferBuilder(DefaultVertexFormat.NEW_ENTITY.getVertexSize() * 4 * 2 * 160);
        return builder;
    }

    /**
     * The fireflies' light for Fabulous's particles layer: as eyes are drawn (full-bright, added, fading into the fog),
     * written to the depth as well, so the picture's last pass knows how near each firefly is.
     */
    private static final class Layered extends RenderType {
        private Layered(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                        Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }

        static final RenderType TYPE = create("explorationremix_fireflies_layered", DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 256, false, true, CompositeState.builder()
                        .setShaderState(RENDERTYPE_EYES_SHADER)
                        .setTextureState(new TextureStateShard(FireflySwarmRenderer.TEXTURE, false, false))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setWriteMaskState(COLOR_DEPTH_WRITE)
                        .createCompositeState(false));
    }
}

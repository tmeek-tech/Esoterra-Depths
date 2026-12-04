package com.explorationremix.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static com.explorationremix.client.render.FireflySwarmRenderer.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A firefly's halo: as it always was up close, growing with the distance so a far swarm keeps more of its size. Its
 * squares, laid out from steps worked out once a swarm, lie where the pose's own turns put them before 0.38.1.
 */
class FireflySwarmRendererTest {

    @Test
    void theHaloKeepsItsSizeUpClose() {
        assertEquals(1.0F, haloGrowth(0.0));
        assertEquals(1.0F, haloGrowth(3.0));
        assertEquals(1.0F, haloGrowth(HALO_NEAR));
    }

    @Test
    void itGrowsToTwiceItsSizeAtTwentyBlocksAndNoMore() {
        assertEquals(2.0F, haloGrowth(HALO_FAR), 1.0E-6);
        assertEquals(2.0F, haloGrowth(60.0), 1.0E-6);
        assertEquals(1.5F, haloGrowth((HALO_NEAR + HALO_FAR) / 2.0), 1.0E-6);
        float last = 0.0F;
        for (double d = 0.0; d <= 40.0; d += 0.5) {
            float g = haloGrowth(d);
            assertTrue(g >= last, "never smaller further off");
            last = g;
        }
    }

    @Test
    void itHoldsItsApparentSizeBetterWithTheDistance() {
        // the halo's apparent size goes as its size over the distance: at 20 blocks it is at least half what it is at 6
        // (it would be under a third with no growth)
        double near = haloGrowth(HALO_NEAR) / HALO_NEAR, far = haloGrowth(HALO_FAR) / HALO_FAR;
        assertTrue(far >= 0.55 * near, "far " + far + " near " + near);
    }

    @Test
    void eachSquareLiesWhereThePosesOwnTurnsPutIt() {
        Random r = new Random(38);
        for (int trial = 0; trial < 300; trial++) {
            // a camera's view and a renderer's steps: turns, a move, now and then the flip a living thing's renderer makes
            PoseStack ps = new PoseStack();
            ps.mulPose(turn(r));
            ps.translate(r.nextDouble() * 20.0 - 10.0, r.nextDouble() * 20.0 - 10.0, r.nextDouble() * 20.0 - 10.0);
            if (r.nextBoolean()) ps.scale(-1.0F, -1.0F, 1.0F);
            ps.mulPose(turn(r));
            Quaternionf facing = turn(r);
            Vector3f across = new Vector3f(), up = new Vector3f(), normal = new Vector3f();
            FireflySwarmRenderer.facing(ps.last(), facing, across, up, normal);
            float x = r.nextFloat() * 16.0F - 8.0F, y = r.nextFloat() * 16.0F - 8.0F, z = r.nextFloat() * 16.0F - 8.0F;
            float size = 0.05F + r.nextFloat();
            Vector3f at = ps.last().pose().transformPosition(x, y, z, new Vector3f());
            // as each firefly was drawn before: the pose moved to it and turned to the camera, then half round
            ps.pushPose();
            ps.translate(x, y, z);
            ps.mulPose(facing);
            ps.mulPose(Axis.YP.rotationDegrees(180.0F));
            for (float[] c : new float[][]{{-size, -size}, {size, -size}, {size, size}, {-size, size}}) {
                Vector4f was = ps.last().pose().transform(new Vector4f(c[0], c[1], 0.0F, 1.0F));
                assertEquals(was.x, at.x + across.x * c[0] + up.x * c[1], 2.0E-4, "x, trial " + trial);
                assertEquals(was.y, at.y + across.y * c[0] + up.y * c[1], 2.0E-4, "y, trial " + trial);
                assertEquals(was.z, at.z + across.z * c[0] + up.z * c[1], 2.0E-4, "z, trial " + trial);
            }
            Vector3f wasNormal = ps.last().normal().transform(new Vector3f(0.0F, 1.0F, 0.0F));
            assertEquals(wasNormal.x, normal.x, 1.0E-5);
            assertEquals(wasNormal.y, normal.y, 1.0E-5);
            assertEquals(wasNormal.z, normal.z, 1.0E-5);
            ps.popPose();
        }
    }

    private static Quaternionf turn(Random r) {
        Vector3f axis = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() - 0.5F, r.nextFloat() - 0.5F);
        if (axis.lengthSquared() < 1.0E-4F) axis.set(0.0F, 1.0F, 0.0F);
        return new Quaternionf().rotationAxis(r.nextFloat() * (float) (2.0 * Math.PI), axis.normalize());
    }
}

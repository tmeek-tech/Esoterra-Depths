package com.explorationremix.client.render;

import com.explorationremix.creature.body.Limp;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3d;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import javax.annotation.Nullable;

/**
 * A Skein's body as it falls limp when it is killed (client.ragdoll, 0.32.8): its head and each of its plates a piece,
 * each joined to the next along its length, so the whole chain drops as one long limp thing, drapes over edges and comes
 * to rest along the rock; a giant's slumps in heavy loops as it goes. While it lives its renderer works out each piece's
 * frame as ever ({@link #frame}); the frames it died with are its pieces, and every frame after, its body hands back
 * where each piece lies now (the same frames, moved), to be drawn as ever.
 * <p>
 * A piece's frame is rigid: x to its right, y up off the rock, z back along the body; from the origin the frame is
 * drawn from, with the world's axes.
 */
final class SkeinChain implements Limp {
    private static final float[] NONE = new float[0];
    private static final int[] NO_CORNERS = new int[0];

    final int pieces;
    /** Each piece's frame this frame (as posed, or where its body has put it). */
    final Matrix4f[] frame;
    /** Each piece's light this frame, once its body has put it somewhere. */
    final int[] light;
    /** Per piece: its box in its own frame (blocks): half its width, its underside and top, its front and back. */
    private final double[] half, low, high, front, back, density;
    /** How far each joint bends up off the rock, down, to either side, and twists (radians). */
    private final double up, down, side, twist;
    /** Heavy loops (a giant): how far each joint is pulled round to its side at most, over how many joints a whole wave, how hard. */
    private double loop, wave, loopDrive;
    private int loopFrom;
    /** The loops' own shape for the one being taken apart (each its own). */
    private long seed;

    SkeinChain(int pieces, double up, double down, double side, double twist) {
        this.pieces = pieces;
        this.frame = new Matrix4f[pieces];
        this.light = new int[pieces];
        this.half = new double[pieces];
        this.low = new double[pieces];
        this.high = new double[pieces];
        this.front = new double[pieces];
        this.back = new double[pieces];
        this.density = new double[pieces];
        for (int i = 0; i < pieces; i++) frame[i] = new Matrix4f();
        this.up = Math.toRadians(up);
        this.down = Math.toRadians(down);
        this.side = Math.toRadians(side);
        this.twist = Math.toRadians(twist);
    }

    /** Piece {@code i}'s box (blocks, in its own frame) and how heavy it is (water 1). */
    SkeinChain box(int i, double halfWidth, double low, double high, double front, double back, double density) {
        this.half[i] = halfWidth;
        this.low[i] = low;
        this.high[i] = high;
        this.front[i] = front;
        this.back[i] = back;
        this.density[i] = density;
        return this;
    }

    /**
     * It slumps in loops as it dies: from tick {@code from} each joint is pulled round to its side, up to {@code most}
     * degrees, in waves of {@code wave} joints running down it, {@code drive} of the way a tick.
     */
    SkeinChain loops(double most, double wave, double drive, int from) {
        this.loop = Math.toRadians(most);
        this.wave = wave;
        this.loopDrive = drive;
        this.loopFrom = from;
        return this;
    }

    /** The one about to be taken apart: its loops its own (from its id). */
    void seed(long seed) {
        this.seed = seed;
    }

    // ------------------------------------------------------------------------------------------------ Limp

    @Override
    public int corners() { return 0; }

    @Override
    public float[] xs() { return NONE; }

    @Override
    public float[] ys() { return NONE; }

    @Override
    public float[] zs() { return NONE; }

    @Override
    public int[] groupOf() { return NO_CORNERS; }

    /** One group a piece (no corners in it: only its light). */
    @Override
    public int groups() { return pieces; }

    /** The frames it died with, each piece's, to move with it. */
    private static final class Kept {
        final Matrix4f[] frame;

        Kept(Matrix4f[] now) {
            frame = new Matrix4f[now.length];
            for (int i = 0; i < now.length; i++) frame[i] = new Matrix4f(now[i]);
        }
    }

    @Override
    public Object plan(Plan plan) {
        Vector3d x = new Vector3d(), y = new Vector3d(), c = new Vector3d(), a = new Vector3d(), b = new Vector3d();
        Vector3d along = new Vector3d(), toward = new Vector3d(), want = new Vector3d();
        int[] id = new int[pieces];
        for (int i = 0; i < pieces; i++) {
            Matrix4f f = frame[i];
            x.set(f.m00(), f.m01(), f.m02());
            y.set(f.m10(), f.m11(), f.m12());
            id[i] = plan.piece(density[i], x, y);
            at(f, 0.0, (low[i] + high[i]) / 2.0, (front[i] + back[i]) / 2.0, c);
            plan.box(id[i], c, half[i], (high[i] - low[i]) / 2.0, (back[i] - front[i]) / 2.0);
            plan.ride(id[i], i);
        }
        java.util.Random rnd = new java.util.Random(seed);
        double phase = rnd.nextDouble() * Math.PI * 2.0, turn = rnd.nextBoolean() ? 1.0 : -1.0;
        for (int i = 0; i + 1 < pieces; i++) {
            // halfway between this piece's back and the next one's front, at their middles' height
            at(frame[i], 0.0, (low[i] + high[i]) / 2.0, back[i], a);
            at(frame[i + 1], 0.0, (low[i + 1] + high[i + 1]) / 2.0, front[i + 1], b);
            c.set(a).add(b).mul(0.5);
            at(frame[i + 1], 0.0, (low[i + 1] + high[i + 1]) / 2.0, (front[i + 1] + back[i + 1]) / 2.0, b);
            along.set(b).sub(c);
            if (along.lengthSquared() < 1.0E-8) along.set(frame[i + 1].m20(), frame[i + 1].m21(), frame[i + 1].m22());
            along.normalize();
            toward.set(frame[i].m10(), frame[i].m11(), frame[i].m12());
            int j = plan.join(id[i], id[i + 1], c, along, toward, up, down, side, twist);
            if (loop > 0.0 && i > 0) {
                // a heavy loop: this joint pulled round to its side about the plate's up, in waves down its length (no two
                // alike: each a little more or less than the last)
                double bend = turn * loop * Math.sin(phase + 2.0 * Math.PI * i / wave) * (0.75 + 0.5 * rnd.nextDouble());
                bend = Math.max(-side * 0.9, Math.min(side * 0.9, bend));
                toward.normalize();
                new Matrix3d().rotation(bend, toward.x, toward.y, toward.z).transform(want.set(along));
                plan.want(j, want, loopDrive, loopFrom);
            }
        }
        int root = id[pieces / 2];
        Matrix4f r = frame[pieces / 2];
        plan.root(root, x.set(-r.m20(), -r.m21(), -r.m22()), y.set(r.m10(), r.m11(), r.m12()));
        plan.head(id[0]);
        return new Kept(frame);
    }

    @Override
    public void placed(int[] light, Object kept, Moved[] moved, Rock rock, double age) {
        if (!(kept instanceof Kept k) || moved.length != pieces) return;
        for (int i = 0; i < pieces; i++) {
            Moved m = moved[i];
            Matrix3d t = m.turn;
            // a point p of it is now at at + turn (p - from)
            frame[i].set((float) t.m00, (float) t.m01, (float) t.m02, 0.0F,
                            (float) t.m10, (float) t.m11, (float) t.m12, 0.0F,
                            (float) t.m20, (float) t.m21, (float) t.m22, 0.0F,
                            (float) (m.at.x - (t.m00 * m.from.x + t.m10 * m.from.y + t.m20 * m.from.z)),
                            (float) (m.at.y - (t.m01 * m.from.x + t.m11 * m.from.y + t.m21 * m.from.z)),
                            (float) (m.at.z - (t.m02 * m.from.x + t.m12 * m.from.y + t.m22 * m.from.z)), 1.0F)
                    .mul(k.frame[i]);
            this.light[i] = light[i];
        }
    }

    /** Where a point of a frame lies ({@code x y z} in it). */
    private static Vector3d at(Matrix4f f, double x, double y, double z, Vector3d out) {
        return out.set(f.m00() * x + f.m10() * y + f.m20() * z + f.m30(), f.m01() * x + f.m11() * y + f.m21() * z + f.m31(),
                f.m02() * x + f.m12() * y + f.m22() * z + f.m32());
    }

    // ------------------------------------------------------------------------------------------------ light

    private final BlockPos.MutableBlockPos lightPos = new BlockPos.MutableBlockPos();
    @Nullable private Level level;
    final Limp.Light lights = this::lightAt;

    /** The level whose light {@link #lights} reads (null when done). */
    void level(@Nullable Level level) {
        this.level = level;
    }

    /** The light at a point (the brightest open block beside it, should it lie in rock: a plate pressed into the ground). */
    private int lightAt(double x, double y, double z) {
        Level l = level;
        if (l == null) return LightTexture.FULL_BRIGHT;
        lightPos.set(Mth.floor(x), Mth.floor(y), Mth.floor(z));
        BlockState state = l.getBlockState(lightPos);
        if (!state.isSolidRender(l, lightPos)) return LevelRenderer.getLightColor(l, state, lightPos);
        int best = 0, bestSum = -1;
        int cx = lightPos.getX(), cy = lightPos.getY(), cz = lightPos.getZ();
        for (Direction d : Direction.values()) {
            lightPos.set(cx + d.getStepX(), cy + d.getStepY(), cz + d.getStepZ());
            BlockState s = l.getBlockState(lightPos);
            if (s.isSolidRender(l, lightPos)) continue;
            int lc = LevelRenderer.getLightColor(l, s, lightPos);
            int sum = LightTexture.block(lc) + LightTexture.sky(lc);
            if (sum > bestSum) {
                bestSum = sum;
                best = lc;
            }
        }
        return bestSum < 0 ? LevelRenderer.getLightColor(l, state, lightPos.set(cx, cy, cz)) : best;
    }
}

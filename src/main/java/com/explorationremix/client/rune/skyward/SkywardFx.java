package com.explorationremix.client.rune.skyward;

import com.explorationremix.client.rune.fx.GlowParticle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Skyward's light (0.35.9; Taran's card answer for its look: "Rising light"), all in the rune stones' light blue:
 * <ul>
 *   <li>while a hold gathers, motes rise round the holder from the ground at their feet, faster and more of them as it
 *   goes on, a ring of light breathing on the ground under them, and toward the end a thin column rising over them
 *   ({@link #gather});</li>
 *   <li>as they go up, a flash, a ring rushing out over the ground, and a column of light shooting up through the rock
 *   where they stood ({@link #leave});</li>
 *   <li>as they come up, a flash, a ring spreading over the ground (or the water) round them, and motes settling round
 *   them out of the air ({@link #arrive});</li>
 *   <li>when a hold breaks, the light gathered round the holder dims and falls away ({@link #fizzle}).</li>
 * </ul>
 */
final class SkywardFx {
    static final int MAIN = 0x8EC2FF, CORE = 0xE6F2FF, DIM = 0x4F7FC4, WHITE = 0xFFFFFF, PALE = 0xBFD9FF;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private SkywardFx() {}

    /** 1 with all particles, less when the game's particle setting is turned down. */
    static float amount() {
        ParticleStatus s = Minecraft.getInstance().options.particles().get();
        return s == ParticleStatus.ALL ? 1.0F : s == ParticleStatus.DECREASED ? 0.5F : 0.2F;
    }

    private static int count(RandomSource r, float n) {
        float k = n * amount();
        int whole = (int) k;
        return whole + (r.nextFloat() < k - whole ? 1 : 0);
    }

    static int mix(int a, int b, float t) {
        t = Mth.clamp(t, 0.0F, 1.0F);
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    private static Vec3 sphere(RandomSource r) {
        double z = r.nextDouble() * 2 - 1, a = r.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - z * z);
        return new Vec3(s * Math.cos(a), z, s * Math.sin(a));
    }

    /** A point on the ground round {@code feet}, {@code from} to {@code to} blocks out, at angle {@code a}. */
    private static Vec3 round(Vec3 feet, double a, double out, double up) {
        return feet.add(Math.cos(a) * out, up, Math.sin(a) * out);
    }

    // ------------------------------------------------------------------------------------------------ the hold

    /**
     * One tick of {@code p}'s hold, {@code k} of the way through ({@code age} ticks in): motes rising round them from the
     * ground, more and faster as it goes, whiter toward the end; a ring of light on the ground under them each second,
     * brighter each time; and in the last two seconds a thin column of light rising over them. {@code mine}: your own,
     * seen in first person (no motes in your face, the column kept off).
     */
    static void gather(ClientLevel l, Player p, float k, float age, boolean mine) {
        RandomSource r = l.random;
        Vec3 feet = p.position();
        double reach = p.getBbWidth() * 0.5 + 0.35;
        int n = count(r, 0.5F + 3.2F * k * k + 1.2F * k);
        // your own, in first person: a little further out and smaller, so none passes the eye as a blur
        double near = mine ? 0.3 : 0.0;
        float small = mine ? 0.6F : 1.0F;
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double out = reach + near + r.nextDouble() * (0.45 + 0.35 * (1.0F - k));
            Vec3 at = round(feet, a, out, 0.05 + r.nextDouble() * (mine ? 0.4 : 0.9));
            // rising, drawn in a little toward the body as they climb
            double rise = 0.035 + 0.13 * k * k + 0.03 * r.nextDouble();
            Vec3 v = new Vec3(-Math.cos(a) * 0.006, rise, -Math.sin(a) * 0.006);
            int c = mix(MAIN, WHITE, 0.15F + 0.6F * k * r.nextFloat());
            float size = (0.035F + 0.03F * r.nextFloat() + 0.02F * k) * small;
            if (r.nextFloat() < 0.25F + 0.4F * k) {
                GlowParticle.streak(at).vel(v).colour(c).fadeTo(DIM).size(size, size * 0.3F).life(18 + r.nextInt(14)).drag(0.99F).spawn();
            } else {
                GlowParticle.dot(at).vel(v).colour(c).fadeTo(DIM).size(size, 0.0F).life(20 + r.nextInt(16)).drag(0.985F).spawn();
            }
        }
        // a ring breathing on the ground under them, once a second, brighter each time
        int beat = 20;
        if ((int) age % beat == 0 && age > 0) {
            GlowParticle.ring(feet.add(0, 0.04, 0), UP).colour(mix(MAIN, WHITE, 0.4F * k)).fadeTo(DIM).size(0.35F, 1.4F + 0.5F * k)
                    .alpha(0.25F + 0.45F * k).life(16).spawn();
        }
        // the last two seconds: a thin column of light rising over them, the way they will go
        if (k > 0.66F && !mine) {
            float c = (k - 0.66F) / 0.34F;
            int m = count(r, 1.0F + 3.0F * c);
            for (int i = 0; i < m; i++) {
                Vec3 at = feet.add((r.nextDouble() - 0.5) * 0.3, p.getBbHeight() + 0.2 + r.nextDouble() * 1.5, (r.nextDouble() - 0.5) * 0.3);
                GlowParticle.streak(at).vel(new Vec3(0, 0.25 + 0.35 * c + 0.1 * r.nextDouble(), 0)).colour(mix(CORE, WHITE, c)).fadeTo(MAIN)
                        .size(0.05F + 0.03F * c, 0.02F).life(10 + r.nextInt(8)).drag(1.0F).spawn();
            }
        } else if (k > 0.66F) {
            // your own: a few motes rising past the edges of the view instead, so the column is felt
            float c = (k - 0.66F) / 0.34F;
            int m = count(r, 0.6F + 1.6F * c);
            for (int i = 0; i < m; i++) {
                double a = r.nextDouble() * Math.PI * 2;
                Vec3 at = round(feet, a, reach + 0.6 + r.nextDouble() * 0.6, p.getEyeHeight() - 0.6 + r.nextDouble() * 0.4);
                GlowParticle.streak(at).vel(new Vec3(0, 0.18 + 0.2 * c, 0)).colour(mix(CORE, WHITE, c)).fadeTo(MAIN).size(0.028F, 0.01F)
                        .life(10 + r.nextInt(6)).drag(1.0F).spawn();
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the rise

    /**
     * A holder goes up from {@code feet}, {@code rise} blocks to the surface: a white flash cooling to light blue, a ring
     * rushing out over the ground, a column of light shooting up from where they stood through the rock over them, and
     * motes left hanging, drifting up after it.
     */
    static void leave(ClientLevel l, Vec3 feet, float rise) {
        RandomSource r = l.random;
        Vec3 mid = feet.add(0, 1.0, 0);
        GlowParticle.flash(mid).colour(WHITE).fadeTo(PALE).size(0.8F, 2.6F).alpha(0.9F).life(6).spawn();
        GlowParticle.flash(mid).colour(MAIN).fadeTo(DIM).size(0.9F, 1.6F).alpha(0.5F).life(16).ease(1.5F).spawn();
        GlowParticle.ring(feet.add(0, 0.05, 0), UP).colour(CORE).fadeTo(DIM).size(0.4F, 3.6F).alpha(0.85F).life(14).spawn();
        GlowParticle.ring(feet.add(0, 0.07, 0), UP).colour(MAIN).fadeTo(DIM).size(0.8F, 5.0F).alpha(0.35F).life(20).spawn();
        // the column: streaks shooting up from the ground where they stood, as high as the way up (and no further than
        // the eye can follow)
        double top = Math.min(Math.max(rise, 4.0), 24.0);
        for (int i = 0; i < count(r, 46); i++) {
            Vec3 at = feet.add((r.nextDouble() - 0.5) * 0.7, r.nextDouble() * 2.2, (r.nextDouble() - 0.5) * 0.7);
            double speed = 0.9 + r.nextDouble() * 0.9;
            int life = (int) Math.max(4, Math.min(18, top / speed)) + r.nextInt(4);
            GlowParticle.streak(at).vel(new Vec3(0, speed, 0)).colour(mix(CORE, WHITE, r.nextFloat())).fadeTo(MAIN).size(0.07F + 0.04F * r.nextFloat(), 0.03F)
                    .life(life).drag(1.0F).spawn();
        }
        for (int i = 0; i < count(r, 18); i++) {
            Vec3 way = sphere(r);
            Vec3 at = mid.add(way.x * 0.5, way.y * 0.9, way.z * 0.5);
            GlowParticle.streak(at).vel(new Vec3(way.x * 0.12, 0.05 + Math.abs(way.y) * 0.1, way.z * 0.12)).colour(mix(MAIN, WHITE, 0.5F * r.nextFloat()))
                    .fadeTo(DIM).size(0.05F, 0.015F).life(8 + r.nextInt(6)).drag(0.88F).hot().spawn();
        }
        for (int i = 0; i < count(r, 16); i++) {
            Vec3 at = feet.add((r.nextDouble() - 0.5) * 1.2, r.nextDouble() * 2.0, (r.nextDouble() - 0.5) * 1.2);
            GlowParticle.dot(at).vel(new Vec3((r.nextDouble() - 0.5) * 0.01, 0.02 + r.nextDouble() * 0.04, (r.nextDouble() - 0.5) * 0.01))
                    .colour(mix(MAIN, WHITE, 0.4F * r.nextFloat())).fadeTo(DIM).size(0.05F, 0.0F).life(30 + r.nextInt(24)).drag(0.97F).spawn();
        }
    }

    /**
     * A holder comes up at {@code feet} ({@code afloat}: on water): a flash, a ring spreading over the ground round them,
     * a last rush of light up past them, and motes settling round them out of the air. {@code mine}: you, in first
     * person (the flash and the wash are your view's own, so no flash in your face).
     */
    static void arrive(ClientLevel l, Vec3 feet, boolean afloat, boolean mine) {
        RandomSource r = l.random;
        Vec3 mid = feet.add(0, 1.0, 0);
        if (!mine) {
            GlowParticle.flash(mid).colour(WHITE).fadeTo(PALE).size(0.7F, 2.2F).alpha(0.85F).life(6).spawn();
            GlowParticle.flash(mid).colour(MAIN).fadeTo(DIM).size(0.8F, 1.4F).alpha(0.45F).life(14).ease(1.5F).spawn();
        }
        Vec3 ground = feet.add(0, afloat ? 0.9 : 0.05, 0);
        GlowParticle.ring(ground, UP).colour(CORE).fadeTo(DIM).size(0.4F, 3.2F).alpha(0.8F).life(16).spawn();
        GlowParticle.ring(ground.add(0, 0.02, 0), UP).colour(MAIN).fadeTo(DIM).size(0.8F, 4.6F).alpha(0.3F).life(24).spawn();
        // the last of the rush, up past them
        for (int i = 0; i < count(r, mine ? 10 : 22); i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 at = round(feet, a, mine ? 1.1 + r.nextDouble() * 0.6 : r.nextDouble() * 0.6, r.nextDouble() * 1.4);
            GlowParticle.streak(at).vel(new Vec3(0, 0.45 + r.nextDouble() * 0.5, 0)).colour(mix(CORE, WHITE, r.nextFloat())).fadeTo(MAIN)
                    .size(mine ? 0.04F : 0.06F, mine ? 0.014F : 0.02F).life(6 + r.nextInt(6)).drag(0.92F).spawn();
        }
        // motes settling round them out of the air, slowly, drifting in and down
        for (int i = 0; i < count(r, 30); i++) {
            double a = r.nextDouble() * Math.PI * 2;
            double out = (mine ? 1.2 : 0.4) + r.nextDouble() * 1.6;
            Vec3 at = round(feet, a, out, 0.8 + r.nextDouble() * 2.6);
            Vec3 v = new Vec3(-Math.cos(a) * 0.004, -0.01 - r.nextDouble() * 0.015, -Math.sin(a) * 0.004);
            GlowParticle.dot(at).vel(v).colour(mix(MAIN, WHITE, 0.2F + 0.5F * r.nextFloat())).fadeTo(DIM).size((0.05F + 0.03F * r.nextFloat()) * (mine ? 0.7F : 1.0F), 0.0F)
                    .life(40 + r.nextInt(30)).drag(0.985F).star().spawn();
        }
    }

    /**
     * A hold breaks {@code gathered} of the way through: the light gathered round {@code feet} dims and falls away to
     * the ground, more of it the further it had got.
     */
    static void fizzle(ClientLevel l, Vec3 feet, float gathered, boolean mine) {
        RandomSource r = l.random;
        float k = Mth.clamp(gathered, 0.0F, 1.0F);
        for (int i = 0; i < count(r, 4 + 26 * k); i++) {
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 at = round(feet, a, (mine ? 1.05 : 0.35) + r.nextDouble() * 0.5, 0.3 + r.nextDouble() * (mine ? 1.0 : 1.7));
            Vec3 v = new Vec3(Math.cos(a) * 0.02 * r.nextDouble(), 0.01 + 0.03 * r.nextDouble(), Math.sin(a) * 0.02 * r.nextDouble());
            GlowParticle.dot(at).vel(v).colour(mix(MAIN, WHITE, 0.3F * k)).fadeTo(0x2A4566).size((0.04F + 0.02F * r.nextFloat()) * (mine ? 0.65F : 1.0F), 0.0F)
                    .life(16 + r.nextInt(14)).gravity(0.35F).drag(0.94F).spawn();
        }
        if (k > 0.3F) {
            GlowParticle.ring(feet.add(0, 0.04, 0), UP).colour(DIM).fadeTo(0x2A4566).size(1.2F + 0.4F * k, 0.4F).alpha(0.3F * k).life(12).spawn();
        }
    }
}

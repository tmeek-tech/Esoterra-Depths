package com.explorationremix.rune.cast;

import com.explorationremix.rune.RuneConfig;
import com.explorationremix.rune.RuneGear;
import com.explorationremix.rune.engine.CastMachine;
import com.explorationremix.rune.engine.CastState;
import com.explorationremix.rune.engine.Chain;
import com.explorationremix.rune.engine.Host;
import com.explorationremix.rune.engine.HostSpec;
import com.explorationremix.rune.engine.Plan;
import com.explorationremix.rune.engine.Reading;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * Cleave's chain on the server (0.27.0, held since 0.28.3; its rules are Chain's). The cast key going down casts the
 * first slash as any cast goes (CastService); while the key stays down the sword slashes on its own every
 * {@link Chain#EVERY} ticks, each slash paid from its energy and played out as a cast of its own, aimed wherever its
 * player looks then, until the energy can't pay another: that last slash is the finisher. The player moves freely
 * meanwhile. Letting go of the key, a swing of the sword or anything taken up in a hand (its guard raised, a shield,
 * food) stops it at once, with no finisher; so does the sword leaving the hand, a screen opening, dying or going to
 * another world. However a chain ends, the key held on starts no other: it must be pressed again.
 */
final class Chains {
    /** A chain under way: the sword (its hand and id), the world it began in, how strong it is, its slashes so far, the next's tick. */
    static final class Run {
        final InteractionHand hand;
        final int gearId;
        final ServerLevel level;
        /** 1, or more with Overflow's charge: it goes into the whole chain, the cast it was spent on. */
        final float strength;
        int slashes = 1;
        long nextAt;

        Run(InteractionHand hand, int gearId, ServerLevel level, float strength, long nextAt) {
            this.hand = hand;
            this.gearId = gearId;
            this.level = level;
            this.strength = strength;
            this.nextAt = nextAt;
        }
    }

    private Chains() {}

    /**
     * The chain's first slash went at {@code now}, leaving the sword {@code left} energy of the {@code cost} a slash
     * takes: unless that was its last, the rest follow on their own.
     */
    static void started(ServerPlayer p, Caster c, InteractionHand hand, int gearId, float strength, long now, float left, int cost) {
        if (Chain.last(0, left, cost)) end(c);
        else c.chain = new Run(hand, gearId, p.serverLevel(), strength, now + Chain.EVERY);
    }

    /** Stops the chain where it is, with no finisher; true if one was running. */
    static boolean stop(@Nullable Caster c) {
        if (c == null || c.chain == null) return false;
        end(c);
        return true;
    }

    /** The chain is over: the cast key held on starts no other (it must be pressed again). */
    private static void end(Caster c) {
        c.chain = null;
        c.castHeld = false;
    }

    /** Each of the player's ticks while a chain runs: its next slash when its time comes, or its end. */
    static void tick(ServerPlayer p, Caster c, long now) {
        Run run = c.chain;
        if (run == null) return;
        ItemStack gear = p.getItemInHand(run.hand);
        if (!p.isAlive() || p.isSpectator() || p.isUsingItem() || p.containerMenu != p.inventoryMenu || p.serverLevel() != run.level
                || RuneGear.host(gear) != Host.SWORD || RuneGear.gearId(gear) != run.gearId) {
            end(c);
            return;
        }
        if (now < run.nextAt) return;
        HostSpec spec = RuneGear.spec(gear);
        Reading r = RuneGear.reading(gear, p);
        // the runes were changed under it (a command): nothing to chain any more
        if (spec == null || r == null || r.active() == null || !r.active().chains() || r.cast() == null) {
            end(c);
            return;
        }
        CastState s = RuneGear.state(gear, spec, now);
        CastMachine.Outcome o = CastMachine.slash(s, r, now);
        if (!o.fired()) {
            end(c);
            return;
        }
        int k = run.slashes;
        boolean last = Chain.last(k, s.energy, o.cost());
        RuneGear.setState(gear, s);
        Plan plan = Plan.expand(r.cast(), RuneConfig.limits());
        CastContext ctx = new CastContext(p, spec.host(), spec.power(), run.gearId, o.cost(), run.strength, k, Chain.finale(k, last));
        Executor.cast(ctx, plan.roots, Origin.eyes(p));
        run.slashes = k + 1;
        run.nextAt = now + Chain.EVERY;
        if (last) end(c);
    }
}

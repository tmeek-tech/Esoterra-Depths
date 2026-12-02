package com.explorationremix.combat.foes;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.schedule.Activity;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The armed fight of piglins and piglin brutes (0.34.0, Taran 2026-12-02), whose minds are vanilla's brains rather than
 * goals. The brain still decides whom they fight and when (a player without gold, a hoglin to hunt, a wither skeleton,
 * one who angered them or theirs) and when they stop (gold to admire, a zombified piglin too near); while it has them
 * fighting with a sword or an axe in hand, this goal fights for it as {@link FoeFight} fights: cuts, chops, a thrust or a
 * heave, each told before it lands, a guard with a sword, turns taken round their quarry. Meanwhile the brain's own swing
 * (instant, untold) is held off, its attack cooldown kept set a tick ahead ({@link #holdSwing}, every tick a blade is in
 * hand, so it can't slip one in before this goal takes over), and its own walk to the quarry too: the walk it would set
 * is cleared each tick, and while this goal fights the brain's walking waits (BrainWalkHoldMixin). A piglin with a crossbow, or with nothing, fights as vanilla made it (a crossbow's bolts have the
 * pillagers' tell, see the mixin on the brain's crossbow).
 */
public final class FoeBrainGoal extends FoeFight {
    /** The piglins and brutes this goal is fighting for now (the server's): their brains' walks wait meanwhile. */
    private static final Set<Mob> FIGHTING = Collections.newSetFromMap(new WeakHashMap<>());

    private final AbstractPiglin piglin;

    FoeBrainGoal(AbstractPiglin piglin) {
        super(piglin, 1.0);
        this.piglin = piglin;
    }

    /** Whether its brain has it fighting now, with a blade it fights with. */
    private boolean fighting() {
        return piglin.getBrain().isActive(Activity.FIGHT) && FoeArms.style(piglin) != null;
    }

    @Override
    public boolean canUse() { return fighting() && super.canUse(); }

    @Override
    public boolean canContinueToUse() { return fighting() && super.canContinueToUse(); }

    @Override
    public void start() {
        super.start();
        FIGHTING.add(piglin);
        holdWalk();
        // a walk its brain had begun to its quarry is stopped now, before this goal's first step (stopped a tick later,
        // as its walk target goes, it would take that step's path with it)
        if (piglin.level() instanceof ServerLevel l) {
            Brain<?> brain = piglin.getBrain();
            for (BehaviorControl<?> b : brain.getRunningBehaviors()) {
                if (b instanceof MoveToTargetSink sink) sink.doStop(l, piglin, l.getGameTime());
            }
        }
    }

    @Override
    public void stop() {
        super.stop();
        FIGHTING.remove(piglin);
    }

    /** Whether this goal is fighting for {@code m} now, so its brain's walk waits (BrainWalkHoldMixin). */
    public static boolean holdsWalk(Mob m) { return !m.level().isClientSide && FIGHTING.contains(m); }

    @Override
    protected void fight(LivingEntity t) {
        holdWalk();
        bladeFight(t);
    }

    /** Its brain's walk to its quarry held off this tick (the goals tick before the brain): this goal moves it. */
    private void holdWalk() {
        piglin.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
    }

    /**
     * Each tick, before its mind's: a piglin or brute with a blade it fights with keeps its brain's own swing held off (its
     * attack cooldown set a tick ahead, so it lapses a tick after the blade goes or the overhaul is turned off).
     */
    static void holdSwing(AbstractPiglin p) {
        if (p.isNoAi() || FoeArms.style(p) == null) return;
        p.getBrain().setMemoryWithExpiry(MemoryModuleType.ATTACK_COOLING_DOWN, true, 2L);
    }
}

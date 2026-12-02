package com.explorationremix.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.swing.Weapons;
import com.explorationremix.creature.MossbackEntity;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Held in a Mossback's jaws (Taran 2026-12-02: "you can't block or do strong attacks while a Mossback has you in its
 * jaws"): until it lets go, nothing blocks (a sword can't go up in guard, so it neither blocks nor parries, and no shield
 * comes up) and no heavy attack can be made (a strong attack, a sword's jump attack, an axe's slam). Light swings still
 * land, and still loosen its grip. A guard or a shield already up as the jaws close comes down, a heavy attack winding
 * up is knocked loose (the player's game drops it; the server refuses one that lands all the same), a swing from a hop
 * never crits, and the jaws' own yank is never the player's momentum. Before the bite nothing changes: a shield still
 * turns the lunge aside, and a parry still stops it. Everything comes back the moment it lets go.
 *
 * <p>Both sides know the hold: the Mossback's state and its catch are synched, so the player's own game holds back what
 * the server would only refuse ({@code client.combat.JawsClient}, {@link com.explorationremix.combat.swing.SwingMachine#inJaws}).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class Jaws {
    /** A Mossback holding someone is within this of them (its jaws let go of a catch drawn more than 3.5 blocks off). */
    static final double REACH = 6.0;

    private Jaws() {}

    /** The Mossback holding {@code e} in its jaws now, or null. On either side. */
    @Nullable
    public static MossbackEntity holder(Entity e) {
        for (MossbackEntity m : e.level().getEntitiesOfClass(MossbackEntity.class, e.getBoundingBox().inflate(REACH))) {
            if (m.holds(e)) return m;
        }
        return null;
    }

    /** Whether a Mossback holds {@code e} in its jaws now. On either side. */
    public static boolean held(Entity e) { return holder(e) != null; }

    /** Whether {@code stack} blocks while in use: a shield (any mod's), or a sword held up in guard. */
    public static boolean blocks(ItemStack stack) {
        return !stack.isEmpty() && (stack.canPerformAction(ToolActions.SHIELD_BLOCK) || Weapons.guards(stack));
    }

    /** Whether {@code p} has a guard or a shield up (or on its way up) now. */
    public static boolean blocking(Player p) { return p.isUsingItem() && blocks(p.getUseItem()); }

    /**
     * Server: the jaws close on {@code p}, or hold them: a guard or a shield they have up comes down (their game hears of
     * it with their next update). True if one came down.
     */
    public static boolean lower(Player p) {
        if (!blocking(p)) return false;
        p.stopUsingItem();
        return true;
    }

    // ------------------------------------------------------------------------------------------------ what is refused

    /** No shield comes up in its jaws (a sword's guard is refused where it is raised: Guard.raise). */
    @SubscribeEvent
    public static void rightClick(PlayerInteractEvent.RightClickItem e) {
        // the player's own game refuses it first, and shows why (JawsClient)
        if (e.getLevel().isClientSide() || !e.getItemStack().canPerformAction(ToolActions.SHIELD_BLOCK) || !held(e.getEntity())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.PASS);
    }

    /**
     * Server: nothing that blocks starts being used in its jaws, however its use was started (another mod's shield,
     * another way in). Not on the player's own game, which would keep a use it was refused here as started.
     */
    @SubscribeEvent
    public static void useStart(LivingEntityUseItemEvent.Start e) {
        if (e.getEntity().level().isClientSide() || !(e.getEntity() instanceof Player p) || !blocks(e.getItem()) || !held(p)) return;
        e.setCanceled(true);
    }

    /** A swing from a hop in its jaws never crits: a crit hits about as hard as the strong attack it can't make. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void crit(CriticalHitEvent e) {
        if (e.getResult() != Event.Result.DENY && held(e.getEntity())) e.setResult(Event.Result.DENY);
    }
}

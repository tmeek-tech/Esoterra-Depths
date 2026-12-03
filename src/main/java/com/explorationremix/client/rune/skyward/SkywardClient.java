package com.explorationremix.client.rune.skyward;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.combat.JawsClient;
import com.explorationremix.rune.net.RuneNet;
import com.explorationremix.rune.tool.Skyward;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Skyward on each game (0.34.8): the press of use that asks the server for a hold, and how every hold in sight looks and
 * sounds while it gathers. The hold itself is the server's use of the tool ({@link Skyward}), which every game sees as
 * the holder using it; this game keeps its own clock of each one from the moment it sees it begin, so the light, the hum
 * and the ring round the crosshair rise over the same six seconds the server counts.
 *
 * <ul>
 *   <li>Use asks once a press: a hold broken by a hit, or one that has lifted its holder, does not start again until use
 *   is let go and pressed again.</li>
 *   <li>Each holder in sight: motes of light rising round them, faster and more of them as the hold goes on
 *   ({@link SkywardFx#gather}), the hum rising with them ({@link SkywardHum}), the tool raised to the sky
 *   ({@link SkywardPose}) and its look burning brighter (HeldAura).</li>
 *   <li>Your own: the ring round the crosshair filling ({@link SkywardHud}), and when you come up, a flash and a wash of
 *   light blue over the view as it clears.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SkywardClient {
    /** This press of use has asked for a hold (until use is let go). */
    private static boolean asked;
    /** The holds of the players in sight: when each began on this game's clock, and its hum. */
    private static final Map<Integer, Seen> HOLDS = new HashMap<>();
    /** This game's clock (ticks, paused ones not counted). */
    private static int ticks;
    /** Your own last hold: when it ended, how far it had got, and how it ended (see {@link End}). */
    private static float endedAt = -100.0F, endedAt2 = -100.0F;
    private static float endedGathered;
    private static End end = End.NONE;
    /** When you last came up on the surface (for the flash and the wash), and when you last went up. */
    private static float arrivedAt = -100.0F, leftAt = -100.0F;

    /** How your last hold ended, as the ring shows it: unknown yet, broken (its light falls away), or risen. */
    enum End { NONE, FIZZLE, ROSE }

    private static final class Seen {
        final float since;
        SkywardHum hum;

        Seen(float since) { this.since = since; }
    }

    private SkywardClient() {}

    /** This game's clock, {@code partial} of the way into the tick. */
    static float now(float partial) { return ticks + partial; }

    // ------------------------------------------------------------------------------------------------ the press

    /**
     * Minecraft.startUseItem, at its end (nothing took the click: no block or creature used, nothing placed, eaten or
     * raised, and no sword's guard): a Skyward tool in hand asks for a hold, once for this press.
     */
    public static void tryStart() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (asked || p == null || mc.gameMode == null || mc.screen != null || mc.gameMode.isDestroying() || p.isHandsBusy() || p.isUsingItem()
                || p.isSpectator() || !p.isAlive()) return;
        InteractionHand hand = Skyward.hand(p);
        if (hand == null || JawsClient.held()) return;
        asked = true;
        if (mc.getConnection() != null) RuneNet.CHANNEL.sendToServer(new RuneNet.SkywardStart(hand == InteractionHand.OFF_HAND ? 1 : 0));
    }

    // ------------------------------------------------------------------------------------------------ holds in sight

    /** Whether {@code e} is in a Skyward hold this game has seen begin. */
    public static boolean holding(Entity e) { return HOLDS.containsKey(e.getId()); }

    /** How far {@code e}'s hold has got, 0 to 1 ({@code partial} of the way into the tick); 0 when it is in none. */
    public static float progress(Entity e, float partial) {
        Seen s = HOLDS.get(e.getId());
        return s == null ? 0.0F : Mth.clamp((now(partial) - s.since) / Skyward.HOLD, 0.0F, 1.0F);
    }

    /** Ticks since {@code e}'s hold began ({@code partial} of the way into the tick); -1 when it is in none. */
    public static float age(Entity e, float partial) {
        Seen s = HOLDS.get(e.getId());
        return s == null ? -1.0F : Math.max(0.0F, now(partial) - s.since);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.keyUse.isDown()) asked = false;
        if (mc.level == null || mc.player == null) {
            reset();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        for (Player p : mc.level.players()) {
            boolean on = Skyward.holding(p) && p.isAlive();
            Seen s = HOLDS.get(p.getId());
            if (on && s == null) {
                s = new Seen(ticks);
                HOLDS.put(p.getId(), s);
                s.hum = new SkywardHum(p, p == mc.player);
                mc.getSoundManager().play(s.hum);
                if (p == mc.player) end = End.NONE;
            } else if (!on && s != null) {
                ended(p, s);
                HOLDS.remove(p.getId());
            }
            if (on) SkywardFx.gather(mc.level, p, progress(p, 0.0F), ticks - s.since, p == mc.player && mc.options.getCameraType().isFirstPerson());
        }
        for (Iterator<Map.Entry<Integer, Seen>> it = HOLDS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, Seen> h = it.next();
            Entity gone = mc.level.getEntity(h.getKey());
            if (gone == null || !gone.isAlive()) {
                if (h.getValue().hum != null) h.getValue().hum.end();
                it.remove();
            }
        }
    }

    private static void ended(Player p, Seen s) {
        if (s.hum != null) s.hum.end();
        Minecraft mc = Minecraft.getInstance();
        if (p != mc.player) return;
        endedAt = ticks;
        endedGathered = Mth.clamp((ticks - s.since) / Skyward.HOLD, 0.0F, 1.0F);
        // the server's word on how it ended may come a tick before this or a tick after
        if (ticks - leftAt <= 3.0F) end = End.ROSE;
        else if (end != End.FIZZLE || ticks - endedAt2 > 3.0F) end = End.NONE;
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) { reset(); }

    private static void reset() {
        for (Seen s : HOLDS.values()) if (s.hum != null) s.hum.end();
        HOLDS.clear();
        end = End.NONE;
        endedAt = endedAt2 = arrivedAt = leftAt = -100.0F;
    }

    // ------------------------------------------------------------------------------------------------ the server's word

    /** A holder went up from where they stood (RuneFxClient): {@code mine} when it was you. */
    public static void left(boolean mine) {
        if (!mine) return;
        leftAt = ticks;
        end = End.ROSE;
    }

    /** A holder came up on the surface: {@code mine} when it was you (the flash and the wash). */
    public static void arrived(boolean mine) {
        if (mine) arrivedAt = ticks;
    }

    /** A hold broke before it had gathered: {@code mine} when it was yours (the ring's light falls away). */
    public static void fizzled(boolean mine) {
        if (!mine) return;
        endedAt2 = ticks;
        if (end != End.ROSE || ticks - leftAt > 3.0F) end = End.FIZZLE;
    }

    // ------------------------------------------------------------------------------------------------ for the ring and the wash

    /** Ticks since your last hold ended ({@code partial} into the tick). */
    static float sinceEnded(float partial) { return now(partial) - endedAt; }

    /** How far your last hold had got when it ended. */
    static float endedGathered() { return endedGathered; }

    /** How your last hold ended, as far as this game knows yet. */
    static End end() { return end; }

    /** Ticks since you last came up on the surface ({@code partial} into the tick). */
    static float sinceArrived(float partial) { return now(partial) - arrivedAt; }
}

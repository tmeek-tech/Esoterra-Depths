package com.explorationremix.client.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.Jaws;
import com.explorationremix.mixin.client.ItemInHandRendererAccessor;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Held in a Mossback's jaws, on the player's own game (2026-12-02, {@code combat.Jaws}): it knows the hold as soon as
 * the Mossback's state reaches it, and holds back what the server would only refuse. No sword goes up in guard and no
 * shield comes up; a guard or a shield up as the jaws close comes down; the swing machine is told, so nothing turns
 * heavy (SwingClient). Each refusal shows why, once a press (the use button held on retries every few ticks): a sword
 * starts up and is wrenched back down (SwingRender, SwingAnim.strain), a shield dips, a muffled knock sounds
 * (guard.pinned), and the grey bar under the crosshair blinks, as it does for a press refused after a heavy attack
 * (SwingHud).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class JawsClient {
    /** A Mossback holds the player in its jaws (as of this tick's start). */
    private static boolean held;
    /** A guard or a shield was up at the end of the last tick. */
    private static boolean blockedBefore;
    /** This press of the use button has shown its refusal already. */
    private static boolean shownThisPress;
    /** When the sword last strained against the jaws (the swings' clock). */
    static float strainAt = -100.0F;
    /** A shield's hand to dip, and how far into its dip it is (ticks). */
    @Nullable private static InteractionHand dipHand;
    private static int dipTick;
    /** The shield's height (1 up) on each tick of its dip: down at once, then back up about as vanilla raises a hand. */
    private static final float[] DIP = {0.3F, 0.45F, 0.7F};

    private JawsClient() {}

    /** Whether a Mossback holds the player in its jaws now. */
    public static boolean held() { return held; }

    @SubscribeEvent
    public static void tickStart(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        boolean now = p != null && mc.level != null && p.isAlive() && !p.isSpectator() && Jaws.held(p);
        // its jaws close on a guard or a shield that was up: it is wrenched down
        if (now && !held && (blockedBefore || Jaws.blocking(p))) wrenched(p);
        held = now;
        // one the server hasn't lowered yet (it does, each tick of the hold) comes down here at once
        if (held && Jaws.blocking(p) && mc.gameMode != null) mc.gameMode.releaseUsingItem(p);
    }

    @SubscribeEvent
    public static void tickEnd(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!mc.options.keyUse.isDown()) shownThisPress = false;
        blockedBefore = p != null && Jaws.blocking(p);
        if (dipHand != null && !mc.isPaused()) {
            // after the game's own tick has raised the hand a step: held under the dip's height for this tick
            ItemInHandRendererAccessor hands = (ItemInHandRendererAccessor) mc.gameRenderer.itemInHandRenderer;
            float h = DIP[dipTick];
            if (dipHand == InteractionHand.MAIN_HAND) hands.explorationremix$setMainHandHeight(Math.min(hands.explorationremix$mainHandHeight(), h));
            else hands.explorationremix$setOffHandHeight(Math.min(hands.explorationremix$offHandHeight(), h));
            if (++dipTick >= DIP.length) dipHand = null;
        }
    }

    /** No shield comes up in its jaws: refused before the game uses it (the server refuses it too). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void rightClick(PlayerInteractEvent.RightClickItem e) {
        Minecraft mc = Minecraft.getInstance();
        if (!held || !e.getLevel().isClientSide() || e.getEntity() != mc.player || !e.getItemStack().canPerformAction(ToolActions.SHIELD_BLOCK)) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.PASS);
        if (!once()) return;
        dipHand = e.getHand();
        dipTick = 0;
        refused(mc.player);
    }

    /** The use button, with a sword in hand and nothing else taking it (GuardClient.tryRaise): no guard in its jaws. */
    static void refusedGuard(LocalPlayer p) {
        if (!once()) return;
        strainAt = SwingClient.now(Minecraft.getInstance().getFrameTime());
        refused(p);
    }

    /** Whether the sword is straining against the jaws at {@code now} (the swings' clock): SwingRender draws it. */
    static boolean straining(float now) {
        float t = now - strainAt;
        return t >= 0.0F && t < SwingAnim.strainLength();
    }

    /** The jaws closed on a guard or a shield that was up: it comes down (its own lowering shows it), with the knock. */
    private static void wrenched(LocalPlayer p) {
        // the button still held: its retries show nothing more until it is let go
        shownThisPress = Minecraft.getInstance().options.keyUse.isDown();
        refused(p);
    }

    /** True the first time a refusal is shown for this press of the use button. */
    private static boolean once() {
        if (shownThisPress) return false;
        shownThisPress = true;
        return true;
    }

    private static void refused(LocalPlayer p) {
        p.level().playLocalSound(p.getX(), p.getEyeY() - 0.3, p.getZ(), ERSounds.GUARD_PINNED.get(), SoundSource.PLAYERS, 0.8F,
                0.92F + p.getRandom().nextFloat() * 0.16F, false);
        SwingClient.markLocked();
    }

    /** Back to nothing (a new world). */
    static void reset() {
        held = blockedBefore = shownThisPress = false;
        strainAt = -100.0F;
        dipHand = null;
    }
}

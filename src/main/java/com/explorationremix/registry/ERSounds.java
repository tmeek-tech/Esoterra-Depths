package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The ambient sound events the biomes play, the lava cycle's warnings, and the quakes and eruptions (sounds.json,
 * written by tools/sounds.py, says which files).
 */
public final class ERSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ExplorationRemix.MOD_ID);

    private ERSounds() {}

    /** The Basalt Galleries' lava cycle (client.LavaWarnings): a rumble through the rock before the rise, the rise's surge. */
    public static final RegistryObject<SoundEvent> LAVA_RUMBLE = register("lava.rumble");
    public static final RegistryObject<SoundEvent> LAVA_SURGE = register("lava.surge");
    /**
     * The quakes (client.QuakeEffects, 0.9.0; tools/synth_quake_sounds.py makes them, dry and with nothing under 80 Hz, so
     * they never sound like the lava's deep warning): a big quake's crack and long grinding of stone, a tremor's short
     * crackle, the crack overhead of a ceiling block about to drop, the creak of a build under a player, and the thud of
     * rock landing or breaking on someone.
     */
    public static final RegistryObject<SoundEvent> QUAKE_RUMBLE = register("quake.rumble");
    public static final RegistryObject<SoundEvent> QUAKE_TREMOR = register("quake.tremor");
    public static final RegistryObject<SoundEvent> QUAKE_CRACK = register("quake.crack");
    public static final RegistryObject<SoundEvent> QUAKE_CREAK = register("quake.creak");
    public static final RegistryObject<SoundEvent> QUAKE_DEBRIS = register("quake.debris");
    /**
     * The eruptions (client.EruptionEffects and client.BombEffects, 0.9.0; tools/synth_quake_sounds.py makes them): a
     * vent rumbling as it warns, the deep boom of its burst and the roar of its fountain; a lava bomb's whistle in
     * flight, its far blast, and lava hissing where it or a ceiling block falls into the lava.
     */
    public static final RegistryObject<SoundEvent> ERUPTION_RUMBLE = register("eruption.rumble");
    public static final RegistryObject<SoundEvent> ERUPTION_BOOM = register("eruption.boom");
    public static final RegistryObject<SoundEvent> ERUPTION_ROAR = register("eruption.roar");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_WHISTLE = register("lava_bomb.whistle");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_BURST = register("lava_bomb.burst");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_FIZZ = register("lava_bomb.fizz");

    // Each layer's own ambience (0.20.9; tools/synth_layer_sounds.py makes the new files, tools/sounds.py says which).
    // The Upper Caves: crickets, played by the client (client.UpperCaveSounds) in the mod's upper caves, a stereo bed and a
    // cricket (two in a big cave) singing now and then on the rock near the player, which goes quiet as they come close;
    // the mod's upper caves' water drips (their biomes' additions).
    public static final RegistryObject<SoundEvent> UPPER_CRICKETS = register("ambient.upper.crickets");
    public static final RegistryObject<SoundEvent> UPPER_CRICKET = register("ambient.upper.cricket");
    public static final RegistryObject<SoundEvent> UPPER_ADDITIONS = register("ambient.upper.additions");
    // The frozen caves, cold and still: a thin draft, ice ticking and now and then singing
    public static final RegistryObject<SoundEvent> FROZEN_LOOP = register("ambient.frozen.loop");
    public static final RegistryObject<SoundEvent> FROZEN_ADDITIONS = register("ambient.frozen.additions");
    // The Deep Gardens' hush and a far vent's sigh; a live vent's simmer up close (block.VentCrownBlock)
    public static final RegistryObject<SoundEvent> GARDENS_LOOP = register("ambient.gardens.loop");
    public static final RegistryObject<SoundEvent> GARDENS_ADDITIONS = register("ambient.gardens.additions");
    public static final RegistryObject<SoundEvent> VENT_SIMMER = register("vent.simmer");
    public static final RegistryObject<SoundEvent> BLUE_LOOP = register("ambient.blue.loop");
    public static final RegistryObject<SoundEvent> BLUE_ADDITIONS = register("ambient.blue.additions");
    // The Galleries' low steady rumble and lava pops; the Wasteland hears the rumble fainter, with rolls far off
    public static final RegistryObject<SoundEvent> BASALT_LOOP = register("ambient.basalt.loop");
    public static final RegistryObject<SoundEvent> BASALT_ADDITIONS = register("ambient.basalt.additions");
    public static final RegistryObject<SoundEvent> WASTELAND_LOOP = register("ambient.wasteland.loop");
    public static final RegistryObject<SoundEvent> WASTELAND_ADDITIONS = register("ambient.wasteland.additions");
    // 0.5: the Ash Hollows, the Wasteland's refuge, hear the rock only from far off; 0.20.9: the Obsidian Tubes too
    public static final RegistryObject<SoundEvent> HOLLOWS_LOOP = register("ambient.hollows.loop");
    public static final RegistryObject<SoundEvent> HOLLOWS_ADDITIONS = register("ambient.hollows.additions");

    // The Mossback (creature.MossbackEntity): its call, heavy steps, the hiss when it sees you, the snap of its jaws,
    // the growl while it shakes its catch, hurt and death. The mod's own recordings (tools/synth_creature_sounds.py).
    public static final RegistryObject<SoundEvent> MOSSBACK_CALL = register("mossback.call");
    public static final RegistryObject<SoundEvent> MOSSBACK_STEP = register("mossback.step");
    public static final RegistryObject<SoundEvent> MOSSBACK_HISS = register("mossback.hiss");
    public static final RegistryObject<SoundEvent> MOSSBACK_BITE = register("mossback.bite");
    public static final RegistryObject<SoundEvent> MOSSBACK_SHAKE = register("mossback.shake");
    public static final RegistryObject<SoundEvent> MOSSBACK_HURT = register("mossback.hurt");
    public static final RegistryObject<SoundEvent> MOSSBACK_DEATH = register("mossback.death");

    // The Skein (creature.SkeinEntity): the dry patter of its many feet, the clicking chitter it makes lying still,
    // the rattling hiss of its plates as it rears, the crack of its mandibles, hurt and death. The mod's own recordings
    // (tools/synth_creature_sounds.py).
    public static final RegistryObject<SoundEvent> SKEIN_PATTER = register("skein.patter");
    public static final RegistryObject<SoundEvent> SKEIN_CHITTER = register("skein.chitter");
    public static final RegistryObject<SoundEvent> SKEIN_RATTLE = register("skein.rattle");
    public static final RegistryObject<SoundEvent> SKEIN_BITE = register("skein.bite");
    public static final RegistryObject<SoundEvent> SKEIN_HURT = register("skein.hurt");
    public static final RegistryObject<SoundEvent> SKEIN_DEATH = register("skein.death");

    // The blue fireflies (creature.FireflySwarm, 0.16.0): the soft flutter of many small wings as a landed swarm is
    // startled up off the rock. The mod's own recordings (tools/synth_creature_sounds.py).
    public static final RegistryObject<SoundEvent> FIREFLY_FLUTTER = register("firefly.flutter");

    // The Cave Bats (creature.BatColony, 0.25.3; tools/synth_creature_sounds.py bat makes them): the rush of a colony's
    // wings bursting off its roost, heard down the tunnels (40 blocks); the softer rush of the stream going by; and the
    // thin chittering of a colony hanging overhead, heard only close under it.
    public static final RegistryObject<SoundEvent> BAT_BURST = register("cave_bats.burst");
    public static final RegistryObject<SoundEvent> BAT_FLIGHT = register("cave_bats.flight");
    public static final RegistryObject<SoundEvent> BAT_CHITTER = register("cave_bats.chitter");

    // The timed swings (0.12.0, client.combat.SwingClient and combat.swing.Swordplay; tools/synth_swing_sounds.py makes
    // them): a light swing's quick whoosh, the chain's chop (heavier), a strong attack's thrust, the rising hum as a held
    // swing turns strong, and the quiet shimmer and note of a rune weapon ready to cast again (client.rune.aura.HeldAura).
    public static final RegistryObject<SoundEvent> SWING_LIGHT = register("swing.light");
    public static final RegistryObject<SoundEvent> SWING_HEAVY = register("swing.heavy");
    public static final RegistryObject<SoundEvent> SWING_THRUST = register("swing.thrust");
    public static final RegistryObject<SoundEvent> SWING_CHARGE = register("swing.charge");
    public static final RegistryObject<SoundEvent> RUNES_READY = register("runes.ready");
    // 0.22.7: a sword's heavy jump attack coming down, and a sword's guard (combat.guard): raised, a blow taken on it, a parry
    public static final RegistryObject<SoundEvent> SWING_SMASH = register("swing.smash");
    public static final RegistryObject<SoundEvent> GUARD_RAISE = register("guard.raise");
    public static final RegistryObject<SoundEvent> GUARD_BLOCK = register("guard.block");
    public static final RegistryObject<SoundEvent> GUARD_PARRY = register("guard.parry");
    // The hunters' wind-ups (0.12.0): half a second that swells into the strike, so the ear can time it
    public static final RegistryObject<SoundEvent> MOSSBACK_WINDUP = register("mossback.windup");
    public static final RegistryObject<SoundEvent> SKEIN_WINDUP = register("skein.windup");

    // The giant Skein of the Deep Blue Rift (0.18.8, creature.GiantSkeinEntity): the Skein's own sounds slowed and
    // deepened (tools/sounds.py), carrying across the rift: its slow heavy tread, its chitter at rest, the deep click
    // as it notices someone, the rattle of its rear (the strike's wind-up), its bite, hurt and death.
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_STEP = register("giant_skein.step");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_CHITTER = register("giant_skein.chitter");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_NOTICE = register("giant_skein.notice");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_WINDUP = register("giant_skein.windup");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_BITE = register("giant_skein.bite");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_HURT = register("giant_skein.hurt");
    public static final RegistryObject<SoundEvent> GIANT_SKEIN_DEATH = register("giant_skein.death");

    // The stilt mantis of the Deep Gardens (0.20.0, creature.StiltMantisEntity): light and dry, so a herd reads as
    // gentle: its stilt feet's taps, its chirr while it grazes, its wings' rattle in its startle display, hurt, death.
    public static final RegistryObject<SoundEvent> STILT_MANTIS_STEP = register("stilt_mantis.step");
    public static final RegistryObject<SoundEvent> STILT_MANTIS_CHIRR = register("stilt_mantis.chirr");
    public static final RegistryObject<SoundEvent> STILT_MANTIS_RATTLE = register("stilt_mantis.rattle");
    public static final RegistryObject<SoundEvent> STILT_MANTIS_HURT = register("stilt_mantis.hurt");
    public static final RegistryObject<SoundEvent> STILT_MANTIS_DEATH = register("stilt_mantis.death");

    // The chimney lurker of the Deep Gardens (0.21.0, creature.ChimneyLurkerEntity): dry and hard, chitin on rock: its
    // hooked feet's ticks, its slow clicks while it stirs or hunts, the rattle as its glow flashes on, the hiss of its
    // crouch, its fangs' snap, hurt and death.
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_STEP = register("chimney_lurker.step");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_CLICK = register("chimney_lurker.click");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_RATTLE = register("chimney_lurker.rattle");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_HISS = register("chimney_lurker.hiss");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_BITE = register("chimney_lurker.bite");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_HURT = register("chimney_lurker.hurt");
    public static final RegistryObject<SoundEvent> CHIMNEY_LURKER_DEATH = register("chimney_lurker.death");

    // The ember urchin of the Wasteland (0.23.7, creature.EmberUrchinEntity): embers, not chitin: its coals' crackle,
    // its needles' ticks on the rock, the hiss as it flares, its crust cracking hurt, and its embers going out.
    public static final RegistryObject<SoundEvent> EMBER_URCHIN_CRACKLE = register("ember_urchin.crackle");
    public static final RegistryObject<SoundEvent> EMBER_URCHIN_STEP = register("ember_urchin.step");
    public static final RegistryObject<SoundEvent> EMBER_URCHIN_HISS = register("ember_urchin.hiss");
    public static final RegistryObject<SoundEvent> EMBER_URCHIN_HURT = register("ember_urchin.hurt");
    public static final RegistryObject<SoundEvent> EMBER_URCHIN_DEATH = register("ember_urchin.death");

    // The Hollow Choir of the Deep Dark (the remake, 0.26.3, creature.choir.HollowChoirEntity): a six-legged beast of
    // bone and sculk with a crest of singing pipes on its back. Nothing of it is vanilla's bell or the Warden's. Its
    // coming (the swell, then the weight of it landing), its feet on the stone, a blade drawn and struck into the
    // floor, a slam, its jaw snapping, its tail cutting the air, the long breath drawn in through its pipes, a ring of
    // its song, its charge and a pillar smashed by it, a parry thrown back off its blade, its bone cracking open and
    // its fall, getting up again, a phase's turn, a blow on it while it cannot be touched, hurt, the hum of it, its
    // death, and its choir: three looped drones, each a step higher, that play while it fights. The far toll is an
    // idle arena's (ChoirAmbience) and the trophy bell's; the reliquary's lid and a key going home are block sounds.
    public static final RegistryObject<SoundEvent> CHOIR_WAKE = register("choir.wake");
    public static final RegistryObject<SoundEvent> CHOIR_TOLL_FAR = register("choir.toll_far");
    public static final RegistryObject<SoundEvent> CHOIR_LAND = register("choir.land");
    public static final RegistryObject<SoundEvent> CHOIR_STEP = register("choir.step");
    public static final RegistryObject<SoundEvent> CHOIR_BLADE = register("choir.blade");
    public static final RegistryObject<SoundEvent> CHOIR_SWING = register("choir.swing");
    public static final RegistryObject<SoundEvent> CHOIR_STRIKE = register("choir.strike");
    public static final RegistryObject<SoundEvent> CHOIR_SLAM = register("choir.slam");
    public static final RegistryObject<SoundEvent> CHOIR_BITE = register("choir.bite");
    public static final RegistryObject<SoundEvent> CHOIR_TAIL = register("choir.tail");
    public static final RegistryObject<SoundEvent> CHOIR_BREATH = register("choir.breath");
    public static final RegistryObject<SoundEvent> CHOIR_GATHER = register("choir.gather");
    public static final RegistryObject<SoundEvent> CHOIR_SONG = register("choir.song");
    public static final RegistryObject<SoundEvent> CHOIR_CHARGE = register("choir.charge");
    public static final RegistryObject<SoundEvent> CHOIR_SMASH = register("choir.smash");
    public static final RegistryObject<SoundEvent> CHOIR_PARRIED = register("choir.parried");
    public static final RegistryObject<SoundEvent> CHOIR_CRACK = register("choir.crack");
    public static final RegistryObject<SoundEvent> CHOIR_COLLAPSE = register("choir.collapse");
    public static final RegistryObject<SoundEvent> CHOIR_RISE = register("choir.rise");
    public static final RegistryObject<SoundEvent> CHOIR_PHASE = register("choir.phase");
    public static final RegistryObject<SoundEvent> CHOIR_KNOCK = register("choir.knock");
    public static final RegistryObject<SoundEvent> CHOIR_BLOOM = register("choir.bloom");
    public static final RegistryObject<SoundEvent> CHOIR_SPROUT = register("choir.sprout");
    public static final RegistryObject<SoundEvent> CHOIR_HURT = register("choir.hurt");
    public static final RegistryObject<SoundEvent> CHOIR_IDLE = register("choir.idle");
    public static final RegistryObject<SoundEvent> CHOIR_DEATH = register("choir.death");
    public static final RegistryObject<SoundEvent> CHOIR_DRONE_1 = register("choir.drone_1");
    public static final RegistryObject<SoundEvent> CHOIR_DRONE_2 = register("choir.drone_2");
    public static final RegistryObject<SoundEvent> CHOIR_DRONE_3 = register("choir.drone_3");
    public static final RegistryObject<SoundEvent> CHOIR_RELIQUARY = register("choir.reliquary");
    public static final RegistryObject<SoundEvent> CHOIR_KEY_SET = register("choir.key_set");

    // The rune stones (0.23.1, rune.stone.RuneStones): the hum while one is dug, rising with the pick's work (looped);
    // its breaking, a bright crack and a chime as the light bursts out; a freed rune reaching its player, a clear note
    // (a fourth higher for the second); another stone answering, a far chime from where it lies.
    public static final RegistryObject<SoundEvent> RUNE_STONE_HUM = register("rune_stone.hum");
    public static final RegistryObject<SoundEvent> RUNE_STONE_BREAK = register("rune_stone.break");
    public static final RegistryObject<SoundEvent> RUNE_STONE_CATCH = register("rune_stone.catch");
    public static final RegistryObject<SoundEvent> RUNE_STONE_FLARE = register("rune_stone.flare");

    // 0.23.8: vanilla's hostile mobs' tells (combat.foes): the rush of a blow drawn back, under each mob's own voice, and
    // a skeleton's bowstring creaking the last bit back before it lets go
    public static final RegistryObject<SoundEvent> FOE_WINDUP = register("foe.windup");
    public static final RegistryObject<SoundEvent> FOE_DRAW = register("foe.draw");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ExplorationRemix.MOD_ID, name)));
    }
}

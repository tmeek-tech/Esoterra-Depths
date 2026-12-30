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

    /**
     * The Basalt Galleries' lava cycle (client.LavaWarnings): a rumble through the rock before the rise, the rise's surge,
     * and since 0.29.6 the deep hum of the lava's own tremor over the quakes, which climbs in pitch toward the rise.
     */
    public static final RegistryObject<SoundEvent> LAVA_RUMBLE = register("lava.rumble");
    public static final RegistryObject<SoundEvent> LAVA_SURGE = register("lava.surge");
    public static final RegistryObject<SoundEvent> LAVA_TREMOR = register("lava.tremor");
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
     * vent rumbling as it warns, the deep boom of its burst and the roar of its fountain, and both heard from afar
     * (0.29.6: a muffled boom and a low far roar, for the players past the eruption's heardRange); a lava bomb's whistle
     * in flight, its far blast, and lava hissing where it or a ceiling block falls into the lava.
     */
    public static final RegistryObject<SoundEvent> ERUPTION_RUMBLE = register("eruption.rumble");
    public static final RegistryObject<SoundEvent> ERUPTION_BOOM = register("eruption.boom");
    public static final RegistryObject<SoundEvent> ERUPTION_ROAR = register("eruption.roar");
    public static final RegistryObject<SoundEvent> ERUPTION_FAR_BOOM = register("eruption.far_boom");
    public static final RegistryObject<SoundEvent> ERUPTION_FAR_ROAR = register("eruption.far_roar");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_WHISTLE = register("lava_bomb.whistle");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_BURST = register("lava_bomb.burst");
    public static final RegistryObject<SoundEvent> LAVA_BOMB_FIZZ = register("lava_bomb.fizz");

    /**
     * A drop landing on still water and on rock, in the caves close under swamps and along rivers (client.CaveDrips, 0.49.3):
     * each heard where it is seen to land, in vanilla's own dripstone drips.
     */
    public static final RegistryObject<SoundEvent> DRIP_WATER = register("cave_drip.water");
    public static final RegistryObject<SoundEvent> DRIP_ROCK = register("cave_drip.rock");

    // Each layer's own ambience (0.20.9; tools/synth_layer_sounds.py makes the new files, tools/sounds.py says which).
    // The Upper Caves: crickets, played by the client (client.UpperCaveSounds) in the mod's upper caves, a stereo bed and a
    // cricket (two in a big cave) singing now and then on the rock near the player, which goes quiet as they come close
    // (out from 0.28.1 to 0.30.4, taken for the bird noises). The upper caves' water drips (ambient.upper.additions,
    // their biomes' additions: the bird noises before 0.31.2, then splashes, then a soft plop) went in 0.38.3 (Taran: "get
    // rid of the drip sounds in the upper caves"); old worlds' mapping of it is ignored (ERRemaps).
    public static final RegistryObject<SoundEvent> UPPER_CRICKETS = register("ambient.upper.crickets");
    public static final RegistryObject<SoundEvent> UPPER_CRICKET = register("ambient.upper.cricket");
    // The frozen caves, cold and still: since 0.38.3 a soft, steady hush of cold air, until then a brighter, gustier
    // thin draft (their ice cracks and sings only over a lake since 0.28.1, below)
    public static final RegistryObject<SoundEvent> FROZEN_LOOP = register("ambient.frozen.loop");
    // The Deep Gardens' hush and a far vent's sigh (a live vent's hiss up close went in 0.28.1)
    public static final RegistryObject<SoundEvent> GARDENS_LOOP = register("ambient.gardens.loop");
    public static final RegistryObject<SoundEvent> GARDENS_ADDITIONS = register("ambient.gardens.additions");
    /**
     * Lake ice (0.28.1, client.LakeIceSounds): over any frozen lake, river or sea, the ice cracking round the player and
     * now and then singing far out across it.
     */
    public static final RegistryObject<SoundEvent> LAKE_ICE_CRACK = register("lake_ice.crack");
    public static final RegistryObject<SoundEvent> LAKE_ICE_SONG = register("lake_ice.song");
    public static final RegistryObject<SoundEvent> BLUE_LOOP = register("ambient.blue.loop");
    public static final RegistryObject<SoundEvent> BLUE_ADDITIONS = register("ambient.blue.additions");
    // 0.47.0: the Kunzite Halls' and Lepidolite Grottoes' humming crystals, one ringing now and then, and the Pitchblende
    // Hollows' reactor boiling its pool
    public static final RegistryObject<SoundEvent> CRYSTALS_LOOP = register("ambient.crystals.loop");
    public static final RegistryObject<SoundEvent> CRYSTALS_ADDITIONS = register("ambient.crystals.additions");
    public static final RegistryObject<SoundEvent> REACTOR_HUM = register("reactor.hum");
    // The Galleries' low steady rumble and lava pops; the Wasteland hears the rumble fainter, with rolls far off
    public static final RegistryObject<SoundEvent> BASALT_LOOP = register("ambient.basalt.loop");
    public static final RegistryObject<SoundEvent> BASALT_ADDITIONS = register("ambient.basalt.additions");
    public static final RegistryObject<SoundEvent> WASTELAND_LOOP = register("ambient.wasteland.loop");
    public static final RegistryObject<SoundEvent> WASTELAND_ADDITIONS = register("ambient.wasteland.additions");
    // 0.5: the Ash Hollows, the Wasteland's refuge, hear the rock only from far off; 0.20.9: the Obsidian Tubes too
    public static final RegistryObject<SoundEvent> HOLLOWS_LOOP = register("ambient.hollows.loop");
    public static final RegistryObject<SoundEvent> HOLLOWS_ADDITIONS = register("ambient.hollows.additions");

    /**
     * The lands on the surface (0.49.2, client.LandSounds; tools/synth_surface_sounds.py makes them): loops round the
     * listener, the wind in open grass, broad leaves, needles, over the heights and in the dry lands, the night's crickets
     * and frogs, the jungle's insects and the sea; and the small sounds set where they happen (client.LandCalls).
     */
    public static final RegistryObject<SoundEvent> LAND_BREEZE = register("ambient.land.breeze");
    public static final RegistryObject<SoundEvent> LAND_LEAVES = register("ambient.land.leaves");
    public static final RegistryObject<SoundEvent> LAND_PINES = register("ambient.land.pines");
    public static final RegistryObject<SoundEvent> LAND_HEIGHTS = register("ambient.land.heights");
    public static final RegistryObject<SoundEvent> LAND_DRY = register("ambient.land.dry");
    public static final RegistryObject<SoundEvent> LAND_CRICKETS = register("ambient.land.crickets");
    public static final RegistryObject<SoundEvent> LAND_JUNGLE = register("ambient.land.jungle");
    public static final RegistryObject<SoundEvent> LAND_FROGS = register("ambient.land.frogs");
    public static final RegistryObject<SoundEvent> LAND_SURF = register("ambient.land.surf");
    public static final RegistryObject<SoundEvent> LAND_WAVE = register("ambient.land.wave");
    public static final RegistryObject<SoundEvent> LAND_LAP = register("ambient.land.lap");
    public static final RegistryObject<SoundEvent> LAND_CREAK = register("ambient.land.creak");
    public static final RegistryObject<SoundEvent> LAND_CALL = register("ambient.land.call");
    public static final RegistryObject<SoundEvent> LAND_SNOW = register("ambient.land.snow");
    public static final RegistryObject<SoundEvent> LAND_CRICKET = register("ambient.land.cricket");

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
    // thin chittering of a colony hanging overhead, heard only close under it. The chittering was out from 0.30.5 to
    // 0.36.3 (vanilla's bat squeak instead), taken for the Upper Caves' bird chirps, which were the drips (0.31.2).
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
    // 2026-12-01: an axe's jump attack, a two-handed slam into the ground (combat.swing.AxeSlam)
    public static final RegistryObject<SoundEvent> SWING_SLAM = register("swing.slam");
    public static final RegistryObject<SoundEvent> GUARD_RAISE = register("guard.raise");
    public static final RegistryObject<SoundEvent> GUARD_BLOCK = register("guard.block");
    public static final RegistryObject<SoundEvent> GUARD_PARRY = register("guard.parry");
    // 2026-12-02: a guard or a shield a Mossback's jaws won't let up, or knock down as they close (client.combat.JawsClient)
    public static final RegistryObject<SoundEvent> GUARD_PINNED = register("guard.pinned");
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

    // The rune stones (0.23.1, rune.stone.RuneStones): the hum while one is dug, rising with the pick's work (looped);
    // its breaking, a bright crack and a chime as the light bursts out; a freed rune reaching its player, a clear note
    // (a fourth higher for the second); another stone answering, a far chime from where it lies.
    public static final RegistryObject<SoundEvent> RUNE_STONE_HUM = register("rune_stone.hum");
    public static final RegistryObject<SoundEvent> RUNE_STONE_BREAK = register("rune_stone.break");
    public static final RegistryObject<SoundEvent> RUNE_STONE_CATCH = register("rune_stone.catch");
    public static final RegistryObject<SoundEvent> RUNE_STONE_FLARE = register("rune_stone.flare");
    /** 0.34.2: a creature's runes bursting out of its body as it dies (rune.loot.FreedDrops). */
    public static final RegistryObject<SoundEvent> RUNE_RELEASE = register("rune_stone.release");

    /**
     * Skyward, the tool rune that lifts its holder to the surface (0.35.9, rune.tool.Skyward; tools/synth_skyward_sounds.py
     * makes them): the hum of the light gathering while use is held (looped, rising with the hold, played by each game for
     * the holders it sees), the rush up through the rock where they stood, their arrival on the surface, and the light
     * falling away when the hold breaks.
     */
    public static final RegistryObject<SoundEvent> SKYWARD_GATHER = register("skyward.gather");
    public static final RegistryObject<SoundEvent> SKYWARD_RISE = register("skyward.rise");
    public static final RegistryObject<SoundEvent> SKYWARD_ARRIVE = register("skyward.arrive");
    public static final RegistryObject<SoundEvent> SKYWARD_FIZZLE = register("skyward.fizzle");

    // 0.23.8: vanilla's hostile mobs' tells (combat.foes): the rush of a blow drawn back, under each mob's own voice, and
    // a skeleton's bowstring creaking the last bit back before it lets go
    public static final RegistryObject<SoundEvent> FOE_WINDUP = register("foe.windup");
    public static final RegistryObject<SoundEvent> FOE_DRAW = register("foe.draw");

    /**
     * The stone chest (0.30.0, block.StoneChestBlock; tools/synth_stone_chest_sounds.py makes them): its heavy lid
     * grinding back over the box as it opens, and grinding shut to a stone thud.
     */
    public static final RegistryObject<SoundEvent> STONE_CHEST_OPEN = register("block.stone_chest.open");
    public static final RegistryObject<SoundEvent> STONE_CHEST_CLOSE = register("block.stone_chest.close");

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(ExplorationRemix.MOD_ID, name)));
    }
}

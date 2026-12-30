"""Esoterra: Depths' sound events: assets/esoterra_depths/sounds.json. Called by gen_data.py.

The ambient loops are the mod's own recordings, made by synth_sounds.py and (0.20.9, each layer's own ambience)
synth_layer_sounds.py into assets/esoterra_depths/sounds/ambient/, and for the lands on the surface (0.49.2) by
synth_surface_sounds.py into sounds/land/.
One-shot additions mix those with vanilla sounds, which are only referenced, never copied.
The event ids must match ERSounds.java.
"""
import os

MOD = "esoterra_depths"


def own(name, volume=1.0, stream=False, weight=1, pitch=1.0, attenuation_distance=None):
    e = {"name": f"{MOD}:ambient/{name}", "volume": volume}
    if stream: e["stream"] = True
    if weight != 1: e["weight"] = weight
    if pitch != 1.0: e["pitch"] = pitch
    # how far a sound at volume 1 carries, in blocks (the game's default is 16; a louder play carries that many times as far)
    if attenuation_distance: e["attenuation_distance"] = attenuation_distance
    return e


def vanilla(name, volume=1.0, pitch=1.0, weight=1):
    e = {"name": f"minecraft:{name}", "volume": volume}
    if pitch != 1.0: e["pitch"] = pitch
    if weight != 1: e["weight"] = weight
    return e


EVENTS = {
    # Upper Caves (0.20.9, Taran: "Change bird noises in the Upper Caves to calm, atmospheric cricket noises"): no biome
    # plays a loop here any more. The client's UpperCaveSounds plays the crickets in the mod's own upper caves, where
    # the birds were (card pick "Only where the birds were", 0.21.1; the client config can add the pack's own caves): a
    # stereo bed, a soft far chorus of tree crickets (card pick "Far chorus only"), and a single cricket (two in a big
    # cave) singing now and then from the rock near you, which goes quiet as you come close (positional, mono; card pick
    # "Yes, it goes quiet"). That cricket was out from 0.28.1 to 0.30.4, taken for the bird noises Taran asked to be rid
    # of (Taran: "It wasn't the cricket noises"). Made by synth_layer_sounds.py, like everything new in 0.20.9. Since
    # 0.38.3 the mod's own upper caves play no water drips (Taran: "get rid of the drip sounds in the upper caves"): until
    # then their biomes' additions (ambient.upper.additions, "Water drips"), before 0.31.2 a ringing tone that rose as it
    # went, the bird chirps themselves (Taran: "It's a single chirp with a randomized pitch." "The subtitles say water
    # drips."), then splashes (synth_sounds.py drip_splash) and from 0.31.9 a soft plop (drip_plop).
    "ambient.upper.crickets": [own("crickets_loop", 0.75, stream=True)],
    "ambient.upper.cricket": [own(f"cricket{i}", 0.5, attenuation_distance=24) for i in range(1, 5)],
    # The frozen caves (the Frozen Root Vaults and the Frost Fern Grottos; Taran's card pick "Cold and still"): no
    # crickets in the cold. 0.28.1 (Taran: "make the ice cracking noises only play when you're over a lake"): the ice's
    # ticks and its far singing are no longer the biomes' additions, heard all through the cold caves; they are the lake
    # ice's own (lake_ice.*, below). 0.38.3 (Taran: "Can you make the noise in ice caves quieter and more ambient"): a
    # soft, steady hush of cold air (ice_hush), about 8 dB under the old thin draft (cold_draft at 0.8, bright, gusty
    # and with a whistle coming and going) and 14 dB under its gusts.
    "ambient.frozen.loop": [own("ice_hush", 0.32, stream=True)],
    # Deep Gardens (0.20.9, Taran: "The Deep Gardens should be quiet"; card pick "Hushed, vents breathe up close"): a
    # faint slow draft through the chimneys and a far vent sighing every half minute or so. 0.28.1 (Taran: "remove the
    # vent hissing noises in vents"): a live vent's crown no longer hisses and simmers up close; the far sighs stay (card
    # pick "Keep the far sighs"). The drips and hot springs' bubbling of the old wet design are gone.
    "ambient.gardens.loop": [own("gardens_hush", 1.0, stream=True)],
    "ambient.gardens.additions": [own(f"vent_sigh{i}", 0.7) for i in range(1, 4)],
    # Lake ice (0.28.1; the client's LakeIceSounds plays them over every frozen lake, river or sea, in the caves and under
    # the sky: Taran's card pick "Every frozen lake"): the ice cracking round the player as they cross it, set in the ice
    # a few blocks off (mono), and now and then the ice singing somewhere out across the lake (mono, set far out on the
    # ice, so it carries further). Both dry, with no cave in them, so a lake under the sky sounds as right as one in a
    # cave: they play on the blocks channel, where Sound Physics gives them the place's own echo. 0.38.3 (the ice caves
    # quieter and more ambient): the cracks 7 dB softer (0.9 to 0.4; about 8 with their spots a little farther off, as
    # much as the caves' new hush is under the old draft, so they stand out of it no more than before) and the song 6 dB
    # (1.0 to 0.5), both less often (LakeIceSounds); their reach is unchanged (under volume 1 it stays the attenuation).
    "lake_ice.crack": [own(f"lake_crack{i}", 0.4, attenuation_distance=20) for i in range(1, 5)],
    "lake_ice.song": [own(f"lake_song{i}", 0.5, attenuation_distance=48) for i in range(1, 4)],
    # Blue Reaches: a distant roar of falling water, and now and then a drip echoing off far walls: since 0.31.2 a splash
    # under the old echoes (Taran: "Actually can you redo the Blue Reaches drips?"), no longer the upper caves' ringing
    # tone, lower; about 10 dB softer than before.
    "ambient.blue.loop": [own("blue_roar", 0.7, stream=True)],
    "ambient.blue.additions": [own(f"echo_splash{i}", 0.8, pitch=0.7) for i in range(1, 5)],
    # Basalt Galleries (0.20.9, Taran: "the Basalt Galleries should have a low rumble"): a low, steady rumble you can
    # hear (the old basalt_rumble kept 99.9% of its level below 20 Hz, so the Galleries were silent) and lava pops. The
    # rolls of rumbling are gone from here: with the lava's warnings (LavaWarnings) the only rumbles that roll, a roll
    # always means the lava is coming. 0.9.0: no rattle of stone either (vanilla's basalt-deltas debris), since rock
    # really falls in the quakes.
    "ambient.basalt.loop": [own("deep_rumble", 0.45, stream=True)],
    "ambient.basalt.additions": [vanilla("liquid/lavapop", 0.7, 0.9)],
    # The Wasteland over them (no lava cycle there): the same rumble heard through the band, fainter, and now and then a
    # heavier roll far off or a lava pop, as before 0.20.9.
    "ambient.wasteland.loop": [own("deep_rumble", 0.28, stream=True)],
    "ambient.wasteland.additions": [vanilla("liquid/lavapop", 0.7, 0.9, 3)] + [own(f"rumble{i}", 0.8) for i in range(1, 3)],
    # The refuges, the Wasteland's Ash Hollows (0.5) and, since 0.20.9, the Galleries' Obsidian Tubes: the rock heard only
    # from far off, quieter still, and now and then a distant rumble or a lava pop.
    "ambient.hollows.loop": [own("deep_rumble", 0.2, stream=True)],
    "ambient.hollows.additions": [own(f"rumble{i}", 0.35, pitch=0.75) for i in range(1, 3)] + [vanilla("liquid/lavapop", 0.25, 0.8)],
    # 0.47.0, the Kunzite Halls and the Lepidolite Grottoes (synth_element_sounds.py): far, low glass tones swelling and
    # sinking, as loud as the other layers' beds, and now and then a great crystal ringing by itself down the hall, as
    # loud as the lakes' ice sings. The hollows sound like the Ash Hollows round them.
    "ambient.crystals.loop": [own("crystal_hall", 0.4, stream=True)],
    "ambient.crystals.additions": [own(f"crystal_song{i}", 0.2) for i in range(1, 5)],
}

SUBTITLES = {
    "ambient.upper.crickets": "Crickets chirp", "ambient.upper.cricket": "A cricket chirps",
    "ambient.frozen.loop": "Cold air stirs",
    "ambient.gardens.loop": "Air stirs", "ambient.gardens.additions": "A vent sighs far off",
    "lake_ice.crack": "Lake ice cracks", "lake_ice.song": "Lake ice sings",
    "ambient.blue.loop": "Water roars far below", "ambient.blue.additions": "A drip echoes",
    "ambient.basalt.loop": "The deep rock rumbles", "ambient.basalt.additions": "Lava pops",
    "ambient.wasteland.loop": "The rock rumbles below", "ambient.wasteland.additions": "A distant rumble",
    "ambient.hollows.loop": "The rock rumbles far off", "ambient.hollows.additions": "A distant rumble",
    "ambient.crystals.loop": "Crystals hum", "ambient.crystals.additions": "A crystal rings",
}


# 0.49.2, the lands on the surface (Taran: "Can you add subtle atmospheric sounds to overworld biomes?";
# synth_surface_sounds.py makes the files), played by each client (LandSounds.java and LandCalls.java), not by a biome:
# up to four loops at a time, each as loud as there is of what makes it round the player, and the small sounds set where
# they happen. The volumes here are how loud each is at its fullest, a gust or a chorus all round: at the ear about 45
# dB(A) under full scale (the sea and the heights 43), which is 3 dB softer than the crickets in a small upper cave and 9
# softer than in a big one. Between the gusts the wind is mostly 5 to 6 dB under that again, and 12 in a lull.
def land(name, volume=1.0, stream=False, attenuation_distance=None):
    e = {"name": f"{MOD}:land/{name}", "volume": volume}
    if stream: e["stream"] = True
    if attenuation_distance: e["attenuation_distance"] = attenuation_distance
    return e


LAND_EVENTS = {
    "ambient.land.breeze": [land("breeze", 0.23, stream=True)],
    "ambient.land.leaves": [land("leaves", 0.24, stream=True)],
    "ambient.land.pines": [land("pines", 0.26, stream=True)],
    "ambient.land.heights": [land("heights", 0.33, stream=True)],
    "ambient.land.dry": [land("dry", 0.24, stream=True)],
    "ambient.land.crickets": [land("crickets", 0.25, stream=True)],
    "ambient.land.jungle": [land("jungle", 0.3, stream=True)],
    "ambient.land.frogs": [land("frogs", 0.27, stream=True)],
    "ambient.land.surf": [land("surf", 0.33, stream=True)],
    "ambient.land.wave": [land(f"wave{i}", 0.35, attenuation_distance=32) for i in range(1, 6)],
    "ambient.land.lap": [land(f"lap{i}", 0.25, attenuation_distance=16) for i in range(1, 9)],
    "ambient.land.creak": [land(f"creak{i}", 0.28, attenuation_distance=40) for i in range(1, 6)],
    "ambient.land.call": [land(f"call{i}", 0.27, attenuation_distance=96) for i in range(1, 4)],
    "ambient.land.snow": [land(f"snow{i}", 0.27, attenuation_distance=24) for i in range(1, 5)],
    "ambient.land.cricket": [land(f"cricket{i}", 0.2, attenuation_distance=24) for i in range(1, 5)],
}
LAND_SUBTITLES = {
    "ambient.land.breeze": "A breeze blows", "ambient.land.leaves": "Leaves rustle", "ambient.land.pines": "Wind sighs in the firs",
    "ambient.land.heights": "Wind blows over the heights", "ambient.land.dry": "Dry air stirs",
    "ambient.land.crickets": "Crickets chirp far off", "ambient.land.jungle": "Insects hum in the trees",
    "ambient.land.frogs": "Frogs croak far off", "ambient.land.surf": "The sea washes ashore",
    "ambient.land.wave": "A wave breaks", "ambient.land.lap": "Water laps", "ambient.land.creak": "Old wood creaks",
    "ambient.land.call": "Something calls far off", "ambient.land.snow": "Snow slides off a branch",
    "ambient.land.cricket": "A cricket chirps",
}


# The Basalt Galleries' lava cycle, played by each client (LavaWarnings.java), not by a biome: the rumbles that warn of
# a rise (synth_lava_sounds.py makes them), the rise's continuous surge, and since 0.29.6 the deep hum of the lava's own
# tremor over the quakes (a seamless loop, not streamed so it never takes one of the game's 8 streamed sounds from the
# rise's surge and the eruptions' roars; the client raises its pitch toward the rise).
LAVA_EVENTS = {
    "lava.rumble": [own(f"lava_rumble{i}", 1.0) for i in range(1, 4)],
    "lava.surge": [own("lava_surge", 1.0, stream=True)],
    "lava.tremor": [own("lava_tremor", 1.0)],
}

LAVA_SUBTITLES = {"lava.rumble": "The deep rock rumbles", "lava.surge": "Lava surges up", "lava.tremor": "Lava hums below"}


# 0.47.0: the Pitchblende Hollows' reactor while it is awake (ReactorPitchblendeBlock plays them in its pool, one over
# another): a hum under water on the boil (synth_element_sounds.py, mono).
REACTOR_EVENTS = {"reactor.hum": [own(f"reactor_hum{i}", 0.35, attenuation_distance=28) for i in range(1, 4)]}

REACTOR_SUBTITLES = {"reactor.hum": "Ore hums and boils the water"}


# 0.9.0's quakes (client.QuakeEffects plays them): the mod's own, made by synth_quake_sounds.py, mono so the positioned
# ones have a place, dry and with nothing under 80 Hz so a quake never sounds like the lava's deep warning. The big
# quake's rumble and the tremor's crackle are played all round the listener; the crack overhead is played where the
# block is with no fading (it would be out of range 100 blocks up); the creak, the landing's thud (played at volume 2:
# 32 blocks) and the hiss of something falling into the lava are positioned.
# The eruptions (client.EruptionEffects and client.BombEffects), the mod's own too, made by the same script and mono: a
# vent's rumble as it warns (played at volume 6: 96 blocks), the deep boom of its burst and the roar of its fountain
# (both placed at the vent with no fading, their volume set by the distance, so they are heard across the Caldera with
# their direction; the roar a seamless loop, streamed), a lava bomb's whistle (a loop that follows it at volume 6: 96
# blocks) and its far blast (volume 8: 128 blocks). 0.29.6: an eruption past its range is heard from afar, a muffled boom
# and a low far roar (a seamless loop, not streamed: the game has only 8 streamed sounds at once, and up to three of
# these may roar at a time), played as ambient sounds at the vent with no fading.
QUAKE_EVENTS = {
    "quake.rumble": [own(f"quake_rumble{i}", 1.0) for i in range(1, 3)],
    "quake.tremor": [own(f"quake_tremor{i}", 1.0) for i in range(1, 4)],
    "quake.crack": [own(f"quake_crack{i}", 1.0) for i in range(1, 4)],
    "quake.creak": [own(f"quake_creak{i}", 1.0) for i in range(1, 4)],
    "quake.debris": [own(f"quake_land{i}", 1.0) for i in range(1, 4)],
    "eruption.rumble": [own("eruption_rumble", 1.0)],
    "eruption.boom": [own(f"eruption_boom{i}", 1.0) for i in range(1, 3)],
    "eruption.roar": [own("eruption_roar", 1.0, stream=True)],
    "eruption.far_boom": [own(f"eruption_far_boom{i}", 1.0) for i in range(1, 3)],
    "eruption.far_roar": [own("eruption_far_roar", 1.0)],
    "lava_bomb.whistle": [own("bomb_whistle", 1.0)],
    "lava_bomb.burst": [own(f"bomb_burst{i}", 1.0) for i in range(1, 3)],
    "lava_bomb.fizz": [own(f"bomb_fizz{i}", 1.0) for i in range(1, 3)],
}
QUAKE_SUBTITLES = {
    "quake.rumble": "The ground shakes", "quake.tremor": "The rock settles", "quake.crack": "Rock cracks overhead",
    "quake.creak": "The build creaks", "quake.debris": "Rock crashes down", "eruption.rumble": "A vent rumbles",
    "eruption.boom": "An eruption bursts", "eruption.roar": "Lava roars", "eruption.far_boom": "An eruption booms far off",
    "eruption.far_roar": "Lava roars far off", "lava_bomb.whistle": "A lava bomb whistles",
    "lava_bomb.burst": "A lava bomb bursts", "lava_bomb.fizz": "Lava hisses",
}


# The Mossback (tools/synth_creature_sounds.py makes the files): its call carries far, so you hear it coming.
def creature(name, count, volume=1.0, attenuation=None, who="mossback"):
    out = []
    for i in range(1, count + 1):
        e = {"name": f"{MOD}:creature/{who}/{name}{i}", "volume": volume}
        if attenuation: e["attenuation_distance"] = attenuation
        out.append(e)
    return out


CREATURE_EVENTS = {
    "mossback.call": creature("call", 3, 1.0, 28),
    "mossback.step": creature("step", 4, 0.9),
    "mossback.hiss": creature("hiss", 2, 1.0, 24),
    "mossback.bite": creature("bite", 2, 1.0),
    "mossback.shake": creature("shake", 3, 1.0),
    "mossback.hurt": creature("hurt", 3, 1.0),
    "mossback.death": creature("death", 1, 1.0, 24),
}
CREATURE_SUBTITLES = {
    "mossback.call": "Mossback clicks", "mossback.step": "Heavy footsteps", "mossback.hiss": "Mossback hisses",
    "mossback.bite": "Jaws snap", "mossback.shake": "Mossback growls", "mossback.hurt": "Mossback hurts",
    "mossback.death": "Mossback dies",
}

# The Skein: its rattle as it rears carries, so a near miss is heard before it is seen; its patter is quiet.
SKEIN_EVENTS = {
    "skein.patter": creature("patter", 4, 0.8, 16, who="skein"),
    "skein.chitter": creature("chitter", 3, 0.9, 18, who="skein"),
    "skein.rattle": creature("rattle", 2, 1.0, 24, who="skein"),
    "skein.bite": creature("bite", 2, 1.0, who="skein"),
    "skein.hurt": creature("hurt", 2, 1.0, who="skein"),
    "skein.death": creature("death", 1, 1.0, 24, who="skein"),
}
SKEIN_SUBTITLES = {
    "skein.patter": "Many feet patter", "skein.chitter": "Something chitters", "skein.rattle": "Skein rattles",
    "skein.bite": "Mandibles snap", "skein.hurt": "Skein hurts", "skein.death": "Skein dies",
}
CREATURE_EVENTS.update(SKEIN_EVENTS)
CREATURE_SUBTITLES.update(SKEIN_SUBTITLES)


# 0.12.0's timed swings (tools/synth_swing_sounds.py makes the files): each swing's whoosh, played by the swinger's own
# game the moment it lands and by the server for everyone else near; the hum as a held swing turns strong; the quiet
# shimmer and note of a rune sword's ready light, played only for its holder. The hunters' wind-ups swell for half a
# second into the strike.
def files(folder, name, count, volume=1.0, attenuation=None):
    out = []
    for i in range(1, count + 1):
        e = {"name": f"{MOD}:{folder}/{name}{i}", "volume": volume}
        if attenuation: e["attenuation_distance"] = attenuation
        out.append(e)
    return out


SWING_EVENTS = {
    "swing.light": files("swing", "light", 3),
    "swing.heavy": files("swing", "heavy", 2),
    "swing.thrust": files("swing", "thrust", 2),
    "swing.charge": files("swing", "charge", 2, 0.9),
    "runes.ready": files("runes", "ready", 2, 0.8, 12),
    # 0.22.7: a sword's jump attack coming down, and its guard: raised, a blow taken on it, a parry (heard far)
    "swing.smash": files("swing", "smash", 2),
    # 2026-12-01: an axe's jump attack, a two-handed slam into the ground
    "swing.slam": files("swing", "slam", 2),
    "guard.raise": files("guard", "raise", 2, 0.6, 10),
    "guard.block": files("guard", "block", 3),
    "guard.parry": files("guard", "parry", 2, 1.0, 32),
    # 2026-12-02: a guard (or a shield) the Mossback's jaws won't let up: a muffled knock, heard close by only
    "guard.pinned": files("guard", "pinned", 2, 0.7, 10),
    "mossback.windup": creature("windup", 2, 1.0, 24),
    "skein.windup": creature("windup", 2, 1.0, 20, who="skein"),
    # 0.23.8: vanilla hostiles' wind-ups (pitched to each one's length) and the creak before a skeleton's or pillager's shot
    "foe.windup": files("foe", "windup", 2, 0.9, 20),
    "foe.draw": files("foe", "draw", 2, 0.9, 24),
}
SWING_SUBTITLES = {
    "swing.light": "Blade swishes", "swing.heavy": "Blade chops", "swing.thrust": "Blade thrusts",
    "swing.charge": "Blade gathers", "runes.ready": "Runes ready", "mossback.windup": "Mossback winds up",
    "skein.windup": "Skein winds up", "swing.smash": "Blade smashes down", "swing.slam": "Axe slams the ground",
    "guard.raise": "Blade raised",
    "guard.block": "Blade blocks", "guard.parry": "Blade parries", "guard.pinned": "Guard pinned", "foe.windup": "Mob winds up",
    "foe.draw": "Bowstring creaks",
}
CREATURE_EVENTS.update(SWING_EVENTS)
CREATURE_SUBTITLES.update(SWING_SUBTITLES)

# 0.16.0's blue fireflies: the soft flutter of a landed swarm startled up off the rock (tools/synth_creature_sounds.py
# firefly). Quiet and close: heard across a cave room, not through the rock.
FIREFLY_EVENTS = {
    "firefly.flutter": creature("flutter", 3, 0.8, 14, who="firefly"),
}
FIREFLY_SUBTITLES = {
    "firefly.flutter": "Fireflies flutter up",
}
CREATURE_EVENTS.update(FIREFLY_EVENTS)
CREATURE_SUBTITLES.update(FIREFLY_SUBTITLES)

# 0.25.3's Cave Bats (tools/synth_creature_sounds.py bat): the rush of a colony's wings bursting off its roost, played
# loud enough to be sent 40 blocks (a sound's reach is sixteen blocks times the volume it is played at, BatColony
# BURST_REACH) and fading over all of it, so it carries down the tunnels ahead of the Mossback; the softer rush of the
# stream pouring past; and the thin chitter of a colony overhead, heard only close under it (12 blocks). From 0.30.5 to
# 0.36.3 the colony squeaked with vanilla's own bat sound instead: the chitter had been taken for the Upper Caves' bird
# chirps, which turned out to be the drips (0.31.2). Back in 0.36.4 (Taran: "Can you bring the cave bat chittering back
# please?").
BAT_EVENTS = {
    "cave_bats.burst": creature("burst", 3, 1.0, who="cave_bats"),
    "cave_bats.flight": creature("flight", 3, 1.0, who="cave_bats"),
    "cave_bats.chitter": creature("chitter", 4, 1.0, 12, who="cave_bats"),
}
BAT_SUBTITLES = {
    "cave_bats.burst": "Bats burst from the roost",
    "cave_bats.flight": "Bats stream past",
    "cave_bats.chitter": "Bats chitter",
}
CREATURE_EVENTS.update(BAT_EVENTS)
CREATURE_SUBTITLES.update(BAT_SUBTITLES)


# 0.18.8's giant Skein of the Deep Blue Rift: the Skein's own recordings played slower and deeper, and heard from
# across the rift (a rift is 60 to 80 blocks wide), so you hear it on the far wall before you find its lights.
def giant(name, count, volume=1.0, attenuation=None, pitch=0.55):
    out = []
    for e in creature(name, count, volume, attenuation, who="skein"):
        e["pitch"] = pitch
        out.append(e)
    return out


GIANT_EVENTS = {
    "giant_skein.step": giant("patter", 4, 0.9, 24, 0.5),
    "giant_skein.chitter": giant("chitter", 3, 1.0, 40, 0.5),
    "giant_skein.notice": giant("rattle", 2, 1.0, 48, 0.42),
    "giant_skein.windup": giant("windup", 2, 1.0, 48, 0.55),
    "giant_skein.bite": giant("bite", 2, 1.0, 28, 0.55),
    "giant_skein.hurt": giant("hurt", 2, 1.0, 32, 0.55),
    "giant_skein.death": giant("death", 1, 1.0, 64, 0.45),
}
GIANT_SUBTITLES = {
    "giant_skein.step": "Heavy legs scrape", "giant_skein.chitter": "Something huge clicks",
    "giant_skein.notice": "Giant Skein turns", "giant_skein.windup": "Giant Skein rears",
    "giant_skein.bite": "Huge mandibles snap", "giant_skein.hurt": "Giant Skein hurts", "giant_skein.death": "Giant Skein dies",
}
CREATURE_EVENTS.update(GIANT_EVENTS)
CREATURE_SUBTITLES.update(GIANT_SUBTITLES)

# 0.20.0's stilt mantis of the Deep Gardens (tools/synth_creature_sounds.py mantis): light and dry, nothing throaty, so
# a herd reads as gentle: the tap of its stilt feet, a soft glassy chirr while it grazes, the papery rattle of its
# wings flared in its startle display, a thin squeak hurt and a fading chirr as it dies. Quiet: heard across a grove.
MANTIS_EVENTS = {
    "stilt_mantis.step": creature("tap", 4, 0.55, 12, who="stilt_mantis"),
    "stilt_mantis.chirr": creature("chirr", 3, 0.7, 20, who="stilt_mantis"),
    "stilt_mantis.rattle": creature("rattle", 2, 0.9, 24, who="stilt_mantis"),
    "stilt_mantis.hurt": creature("hurt", 2, 0.8, 16, who="stilt_mantis"),
    "stilt_mantis.death": creature("death", 1, 0.9, 20, who="stilt_mantis"),
}
MANTIS_SUBTITLES = {
    "stilt_mantis.step": "Stilt feet tap", "stilt_mantis.chirr": "Stilt Mantis chirrs",
    "stilt_mantis.rattle": "Stilt Mantis rattles its wings", "stilt_mantis.hurt": "Stilt Mantis hurts",
    "stilt_mantis.death": "Stilt Mantis dies",
}
CREATURE_EVENTS.update(MANTIS_EVENTS)
CREATURE_SUBTITLES.update(MANTIS_SUBTITLES)


# The Deep Gardens' vent urchin (0.21.3; 0.21.0's chimney lurker, tools/synth_creature_sounds.py chimney_lurker): dry
# and hard, lower and heavier than the Skein. The rattle of its spines as its glow flashes on carries (heard before it
# comes over its rim); the clicks while it stirs or hunts carry a little; its spines' points on the rock are heard only
# close.
LURKER_EVENTS = {
    "chimney_lurker.step": creature("tap", 4, 0.5, 12, who="chimney_lurker"),
    "chimney_lurker.click": creature("click", 3, 0.75, 20, who="chimney_lurker"),
    "chimney_lurker.rattle": creature("rattle", 2, 1.0, 32, who="chimney_lurker"),
    "chimney_lurker.hiss": creature("hiss", 2, 0.9, 20, who="chimney_lurker"),
    "chimney_lurker.bite": creature("bite", 2, 1.0, 20, who="chimney_lurker"),
    "chimney_lurker.hurt": creature("hurt", 2, 0.9, 16, who="chimney_lurker"),
    "chimney_lurker.death": creature("death", 1, 1.0, 24, who="chimney_lurker"),
}
LURKER_SUBTITLES = {
    "chimney_lurker.step": "Spines tick on rock", "chimney_lurker.click": "Chimney Spider clicks",
    "chimney_lurker.rattle": "Chimney Spider's spines rattle", "chimney_lurker.hiss": "Chimney Spider hisses",
    "chimney_lurker.bite": "Teeth snap", "chimney_lurker.hurt": "Chimney Spider hurts",
    "chimney_lurker.death": "Chimney Spider dies",
}
CREATURE_EVENTS.update(LURKER_EVENTS)
CREATURE_SUBTITLES.update(LURKER_SUBTITLES)


# The Wasteland's ember urchin (0.23.7, tools/synth_creature_sounds.py ember_urchin): its embers' crackle carries a
# little down a tunnel (you hear one round a corner before you meet it); its hiss as it flares carries further; its
# needles' ticks on the rock are heard only close.
EMBER_EVENTS = {
    "ember_urchin.crackle": creature("crackle", 3, 0.6, 20, who="ember_urchin"),
    "ember_urchin.step": creature("tap", 4, 0.45, 12, who="ember_urchin"),
    "ember_urchin.hiss": creature("hiss", 2, 0.9, 24, who="ember_urchin"),
    "ember_urchin.hurt": creature("hurt", 2, 0.9, 16, who="ember_urchin"),
    "ember_urchin.death": creature("death", 1, 1.0, 24, who="ember_urchin"),
}
EMBER_SUBTITLES = {
    "ember_urchin.crackle": "Embers crackle", "ember_urchin.step": "Needles tick on rock",
    "ember_urchin.hiss": "Heliozoa hisses", "ember_urchin.hurt": "Heliozoa cracks",
    "ember_urchin.death": "Heliozoa goes out",
}
CREATURE_EVENTS.update(EMBER_EVENTS)
CREATURE_SUBTITLES.update(EMBER_SUBTITLES)

# The rune stones (0.23.1; tools/synth_rune_stone_sounds.py makes the files). A stone being dug hums: a loop the
# client plays louder and higher as the pick works, heard only close by. It breaks with a bright crack and a glassy
# chime; each rune it frees lands in the pack with a clear note (the second a fourth higher, by its pitch); and every
# stone answering a broken one chimes from where it lies, softly, as if from inside the rock, heard 32 blocks off.
# 0.34.2: a creature's runes burst out of its body as it dies (rune.loot.FreedDrops): the stone's chime without the
# stone, a breath drawn in and the glass ringing out with light falling through it, heard 24 blocks off.
def rune_stone(name, volume=1.0, attenuation=None, count=1):
    out = []
    for i in range(1, count + 1):
        e = {"name": f"{MOD}:rune_stone/{name}" + ("" if count == 1 else f"_{i}"), "volume": volume}
        if attenuation: e["attenuation_distance"] = attenuation
        out.append(e)
    return out


RUNE_STONE_EVENTS = {
    "rune_stone.hum": rune_stone("hum", 0.8, 12),
    "rune_stone.break": rune_stone("break", 1.0, 24, count=2),
    "rune_stone.catch": rune_stone("catch", 0.7, count=2),
    "rune_stone.flare": rune_stone("flare", 0.9, 32, count=3),
    "rune_stone.release": rune_stone("release", 0.9, 24, count=2),
}
RUNE_STONE_SUBTITLES = {
    "rune_stone.hum": "Rune stone hums", "rune_stone.break": "Rune stone shatters",
    "rune_stone.catch": "A rune comes to you", "rune_stone.flare": "A rune stone answers",
    "rune_stone.release": "A rune bursts free",
}
CREATURE_EVENTS.update(RUNE_STONE_EVENTS)
CREATURE_SUBTITLES.update(RUNE_STONE_SUBTITLES)

# Skyward (0.35.9; tools/synth_skyward_sounds.py makes the files), the tool rune whose hold lifts its holder to the
# surface. Its hum while the light gathers is a loop each game plays for each holder it sees (SkywardHum: louder and up
# an octave over the six seconds), heard 16 blocks off; the rise is heard where the holder stood, 32 blocks off, the
# arrival where they come up, and a broken hold close by.
def skyward(name, volume=1.0, attenuation=None, count=1):
    out = []
    for i in range(1, count + 1):
        e = {"name": f"{MOD}:skyward/{name}" + ("" if count == 1 else f"_{i}"), "volume": volume}
        if attenuation: e["attenuation_distance"] = attenuation
        out.append(e)
    return out


SKYWARD_EVENTS = {
    "skyward.gather": skyward("gather", 0.8, 16),
    "skyward.rise": skyward("rise", 1.0, 32, count=2),
    "skyward.arrive": skyward("arrive", 0.9, 24, count=2),
    "skyward.fizzle": skyward("fizzle", 0.8, 12, count=2),
}
SKYWARD_SUBTITLES = {
    "skyward.gather": "Skyward gathers light", "skyward.rise": "Someone rises skyward",
    "skyward.arrive": "Someone comes up from below", "skyward.fizzle": "Skyward's light fades",
}
CREATURE_EVENTS.update(SKYWARD_EVENTS)
CREATURE_SUBTITLES.update(SKYWARD_SUBTITLES)

# The stone chest (0.30.0; tools/synth_stone_chest_sounds.py makes the files): its heavy lid grinding open, and
# grinding shut with a thud. StoneChestBlock.playSound plays them in place of vanilla's chest sounds.
STONE_CHEST_EVENTS = {f"block.stone_chest.{s}": [{"name": f"{MOD}:stone_chest/{s}_{i}"} for i in (1, 2)] for s in ("open", "close")}
STONE_CHEST_SUBTITLES = {"block.stone_chest.open": "Stone chest grinds open", "block.stone_chest.close": "Stone chest grinds shut"}
CREATURE_EVENTS.update(STONE_CHEST_EVENTS)
CREATURE_SUBTITLES.update(STONE_CHEST_SUBTITLES)

# Water dripping in the caves close under swamps and along rivers (0.49.3; client.CaveDrips), each drop heard where it is
# seen to land and nowhere else: vanilla's own dripstone drips, played by reference, on water as loud as under vanilla's
# dripstone and softer on rock. (The upper caves' ambient drips that Taran had taken out, 0.38.3, came from nowhere, and
# rang like birds before 0.31.2.)
DRIP_EVENTS = {
    "cave_drip.water": [{"name": "minecraft:block.pointed_dripstone.drip_water", "type": "event", "volume": 0.8}],
    "cave_drip.rock": [{"name": "minecraft:block.pointed_dripstone.drip_water", "type": "event", "volume": 0.5, "pitch": 0.85}],
}
DRIP_SUBTITLES = {"cave_drip.water": "Water drips", "cave_drip.rock": "Water drips"}
CREATURE_EVENTS.update(DRIP_EVENTS)
CREATURE_SUBTITLES.update(DRIP_SUBTITLES)


def write_all(assets_dir, write):
    out = {}
    lang = {}
    subtitles = {**SUBTITLES, **LAND_SUBTITLES, **LAVA_SUBTITLES, **QUAKE_SUBTITLES, **REACTOR_SUBTITLES, **CREATURE_SUBTITLES}
    for ev, sounds in {**EVENTS, **LAND_EVENTS, **LAVA_EVENTS, **QUAKE_EVENTS, **REACTOR_EVENTS, **CREATURE_EVENTS}.items():
        sub = f"subtitles.{MOD}.{ev}"
        out[ev] = {"sounds": sounds, "subtitle": sub}
        lang[sub] = subtitles[ev]
    write(os.path.join(assets_dir, "sounds.json"), out)
    return lang

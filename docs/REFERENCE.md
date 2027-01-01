# Esoterra: Depths: the full reference

Every system of the mod in detail, with its numbers, its settings and the operators' commands. The mod page, in
players' words, is the [README](../README.md). Esoterra: Depths was called Exploration Remix (mod id
`explorationremix`) until 0.36.6; its mod id is now `esoterra_depths`.

## Requirements

| What | Version |
|---|---|
| Minecraft | 1.20.1 |
| Forge | 47.4.x (built against 47.4.28) |
| Java | 17 |
| Immersive Weathering | 1.20.1-2.0.5 or later, required: the cold caves grow its frosty ferns, frost and icicles, and its frost on the snowy surface gives way to the mod's hoarfrost |
| Create | optional: its stones (asurine, crimsite, ochrum, veridium, limestone, scoria, scorchia) build the layers; vanilla stones stand in without it |
| Distant Horizons (mod id `distanthorizons`) | optional, client only, 3.3.0 or later (its API 7.1.0): (0.38.9, working on 3.3.3 since 0.39.3) draws the deep layers far away as they are, caves open, under the cave fog (see **Distant Horizons** under the world below). Older versions are left to draw as they do |
| Alex's Mobs (mod id `alexsmobs`, with Citadel, `citadel`) | optional, client side for the ragdolls, made against 1.22.9 (Citadel 2.6): (0.39.0) its creatures fall as ragdolls when they die (see **Ragdolls** under how hostile mobs fight). Its creatures spawn where it puts them: its cave creatures in the caves above the layers (they keep to `minecraft:is_overworld` biomes, which the deep layers are not), and the deep layers keep to their own creatures. (0.39.0) Its skreechers are kept few in the Deep Dark (see **Alex's Mobs' skreechers** under hostile mobs in groups). (0.39.5) Its search for a pupfish pond as a world starts, water down a hundred and more far columns, reads the Deep Gardens as plain rock (they hold no water), and since 0.50.5 looks no deeper than it would take a pond, beside the server: the same pond, without holding the server up (see **Searches down a column** under the world below) |
| Esoterra: Core (mod id `esoterra_core`) | optional, and made to be played with it: (0.42.0 and later) its real ores in the layers' veins, each in the rock round it: gold quartz in Lantern Lake, the Ember Gardens and the Wasteland (none in the lower Galleries since 0.25.9, and none above the first band since 0.28.7, where its shallow gold veins are taken out), chalcopyrite in the Silver Fern Rift, hematite in the Ivory Root Cavern, and (0.44.0 and later) diamonds in kimberlite in the Deep Blue Rift. Vanilla's ores stand in without it |

**New worlds only.** The overworld is extended to y -784 when a world is created, and the layers generate only in
new ground. A world made before 0.36.6, when the mod was Exploration Remix, does not carry over: its blocks, items and
creatures had the old mod id.

## Installing

1. Put `esoterra-depths-1.20.1-<version>.jar` in the `mods` folder of the client and the server.
2. Create a new world. The server log says `Deep world installed: overworld now spans y -784 to 319`.
3. Settings are in `config/esoterra_depths-world.toml` (world shape, read when a server starts) and
   `config/esoterra_depths-client.toml` (fog, particles and the Upper Caves' crickets, per player).
4. If the server log ever shows `[Esoterra: Depths] The cave plan of layer ... threw`, the world kept generating: that
   cell's caves were planned again with their layout moved, or left as rock round their landings. Please report the
   line; it names the seed and the cell.

## The world below

| Layer | Y range | Refuge | Main biome | Hunting ground |
|---|---|---|---|---|
| Upper Caves | -64 and up | all safe: Root Vaults, sinkholes, oasis hollows, lush caves, Frost Fern Grotto, dripstone caves, Painted Caves, Glowworm Caverns, Foxfire Hollows, Silver Fern Rift, Ivory Root Cavern, and under jungles the Lush Fern Rift and the Lush Root Cavern | | |
| Band 1 | -65 to -80 | | | |
| Blue Reaches | -81 to -272 | Sapphire Geodes | Deep Blue Rift | deep dark |
| Band 2 | -273 to -288 | | | |
| Deep Gardens | -289 to -480 | Chimney Halls | Seep Beds; also the Blacklight Groves (0.48.3) and the Starlit Seeps (0.48.6) | Vent Domes |
| Band 3 | -481 to -496 | | | |
| Wasteland | -497 to -640 | Ash Hollows; also the Pitchblende Hollows in them (0.48.6) | Wasteland | the whole layer (nothing hunts yet) |
| Basalt Galleries | -641 to -784 | Obsidian Tubes | Basalt Galleries; also the Caldera, the Causeway and the Basalt Rifts | none: nothing lives there |

* **Bands** are 16 blocks of unbreakable band stone (none lies between the Wasteland and the Basalt Galleries: the
  Wasteland's caves open into the Galleries' ceiling). Band 1's top and bottom edges wander up to three blocks either
  way, so it shows as a dark layer with natural edges (0.27.4; from 0.14 to 0.27.3 it was diggable rock), and the
  Mossback dens' rifts down into the Blue Reaches are the only ways through it. Band 2 has one **gate** per 600 by 600 block cell: a twisting
  passage between two landing chambers. Band 3 has none since 0.30.2: the green deep vents' throats are the only ways
  through it (see the Deep Gardens below).
* Each layer is a **cave network**, planned per cell: chambers joined by tunnels, with loops, side branches and dead
  ends, on storeys about 46 blocks apart, carrying on into the neighbouring cells. At least two ways leave every
  landing (most have two or three), and you can walk from a layer's entry landing to its way down (in the last
  layer, to the bedrock landing) without climbing. Storeys are also joined by **climbs**: shafts climbed in short
  stages, with vines up one wall, so no fall is longer than 15 blocks. **Refuges** are bare, calm rooms with no
  plants; the **hunting ground** is the most overgrown part of a layer (nothing hunts yet); everything else is the
  layer's main biome.
* **Rift Trophy** (0.28.9): the giant Skein of the Deep Blue Rift (one to a rift, gone for good once killed) drops one
  of its long spines. Used on a wall with room above, the spine mounts there as a Rift Trophy: set in a piece of the
  giant's pale shell, it rises two blocks in a sabre's curve, its tip glowing pale blue (light 7). It falls if its wall
  goes, and breaking either half gives the spine back.
* **Plated armor** (0.29.0): any piece of armor, other mods' too, takes one **Mossback Hide** or one **Skein Plate** at
  a smithing table, with no template, and keeps its strength, enchantments and runes. The plating is drawn over the
  piece: Mossback Hide is torn, scaly hide over the back, shoulders, hood, thighs and ankles, with fern fronds on the
  back, shoulders, crown and thighs and markings that glow green, faint while you stand still and full while you move;
  Skein Plate is overlapping cobalt plates with light blue rims down the back, over the shoulders, the back of the head
  and the shins. A plated piece's icon shows its plating too, drawn for each kind of piece (0.29.8: Mossback Hide as
  mossy hide over a helmet's crown, a chestplate's shoulders, the waist and sides of leggings and the tops of boots;
  Skein Plate as plates with light blue rims in the same places, and across the chest and the shins), and its tooltip
  names it. With all four pieces plated from one creature, those creatures leave you be: Mossbacks (their den guards
  let you through) for Mossback Hide; Skeins, the giant Skein too, for Skein Plate. Mixed plating calms neither. One
  you strike fights back until it loses you: out of its sight for 10 seconds, or 48 blocks off. A grindstone takes the
  plating off, with nothing back and the enchantments kept. The Mossback Hide and the Skein Plate themselves were
  redrawn in 0.29.8: a whole pelt laid flat, and an oval cobalt scute with its light blue rim.
* **Coloured spines** (0.29.1): a Chimney Spider's spines keep its colour, the neon of its vent (magenta, violet,
  lime or light blue), in their rings and their tooltip. With Esoterra: Core, a spine used on an Argon Tube lights
  its whole joined line in that colour (from Esoterra: Core 0.69.3). Spines from before keep their old look and
  colour nothing.
* **Caves of the elements** (0.47.0): the Blue Reaches' Kunzite Halls and Lepidolite Grottoes, the Basalt
  Galleries' Chromite Reefs, Nickel Falls and Cobalt Gardens, and the Ash Hollows' Pitchblende Hollows (0.48.6) have a
  section of their own below.
* **Deep Gardens** (0.19): a dry vent field shaped by noise, 192 blocks deep, in three bands. The **Seep Beds** on
  top are low flats with flat, knee-deep pools of crude oil (with Esoterra: Core) sunk into the low ground, stepping down
  slopes behind dry rock edges, and seep glow along them (with Terrain Slabs, since 0.28.4, no slab is laid in the oil,
  so each pool stays full to its rim); the **Chimney Halls** below are
  dark halls under black dripstone, reaching the bottom in places; the **Vent Domes** at the bottom are cave-like
  domes round hollow blackstone vents, crowned and streaked with glowing vent beads, each vent's chamber sunk a few
  blocks into the cave floor as a bowl with beads running down its inside walls. About a third of the rock is black
  dripstone, with pointed black dripstone under its cones; neon glow mats, thinning out in a scattered edge, and glow
  caps light the floors. Since 0.48.3 each band has one look of its own, richer on the way down, and small Blacklight
  Groves lie in the upper two, away from the vents; since 0.48.6 dark Starlit Seeps lie in the lower two: see "The gardens'
  looks" below. About half the deep vents, the ones
  beaded with green, lead down (0.30.2): spread out, about one every 380 blocks, each one's throat winds down through
  band 3 into one of the Wasteland's top tunnels, and where its spiral meets none it runs on in a winding tunnel of its
  own until it does. They are the only ways down from the Deep Gardens, and walkable both ways, a block's step at a time.
  Their mouths in the Wasteland are left dark, so finding the way back up is part of the challenge. The other deep vents
  stand as plain live vents.
* **Wasteland** (0.5): the old Basalt Galleries' look in a tighter network made for close encounters. Winding tunnels
  about 5 wide and 6 to 8 tall bend every 14 blocks or so and run at most 36 blocks from door to door between caves 15
  to 30 across, small fork rooms where three ways meet, a few short galleries and a great hall with an arch, on four
  storeys 25 apart joined by staged climbs. There are no dead ends: every room has at least two ways out. Its refuge,
  the **Ash Hollows**, is patches of pale, bare tunnels, each round a reactor's pool (0.48.8). Their rock is tuff and smooth
  basalt (no calcite or dripstone since 0.29.9), with patches of dead coral on the floors like the bones of an old reef:
  beds of coral blocks four to nine across, two or three kinds in clumps, a few lumps a block high (never on a walking
  line), coral creeping a few blocks up the walls they meet, and dead coral sprigs and fans on and around them. Past
  each hollow's edge the coral thins out into the tunnels, in smaller and fewer patches. A Pitchblende Hollow lies in each
  (0.48.6 and 0.48.8, "Caves of the elements" below).
  **Heliozoa** (0.23.7; called Ember Urchins until 0.25.2) walk its tunnels, about one to every hundred blocks of
  them: each a black ball of cooled crust a block and a quarter across, glowing orange in its cracks, held up in the
  middle of the tunnel on thirty long springy spines braced on the walls, the floor and the roof, so that it fills the
  way from wall to wall. It creeps along at a quarter of a walk, a spine or two stepping at a time, crosses caves on
  its lower spines and wades lava, and casts a dim light round it, so its black spines show against the rock from down
  the tunnel. Its spines turn towards you and its embers flare hot as you come near; touching one pricks (about two
  hearts on Normal, none on Peaceful), sets you burning and shoves you back, and a sword blow pricks the one who
  struck it. Since 0.24.3 it chases: see it within sixteen blocks, or hurt it from anywhere near, and it flares with a
  hiss and after half a second scuttles after you at a player's walk, its needles rattling, round bends and up and
  down between storeys, pressing in to prick and shove you on whenever it catches you. Walking keeps it where it is
  behind you; a sprint, ducking out of its sight for five seconds, or getting 32 blocks off makes it give up and creep
  on its way again, and it will not follow you into the Ash Hollows. It never chases in Peaceful. Forty hearts behind
  armor make it a long fight, so the way past one is to slip by, go round by another tunnel, or run. It drops a few of
  its ember-tipped spines (Heliozoa Spines), which burn in a furnace as long as a blaze rod.
* **Basalt Galleries** (0.5; halls since 0.20.4): the biggest caves in the game, domed halls about 80 to 130 blocks
  across and up to about 90 tall, each its own cave behind ragged basalt walls that break here and there, and every
  hall opens into each of its neighbours through a doorway; their floors are a landscape of ledges and low ground round
  lava lakes. The **Caldera**, a crater of magma round a lava lake with the vents where eruptions will start, and the
  **Causeway**, a field of basalt columns over the lava with a path across their tops, are each one greater hall; the
  **Basalt Rifts** are rifts of basalt and smooth basalt banded with thin flows of scorchia over a lava river, with
  natural bridges; two **Obsidian Tubes** hubs per cell. The rock is basalt and smooth basalt, with a column of scorchia
  now and then, and no gold (since 0.25.9: no gold quartz in the walls, no gilded blackstone where the Wasteland's look
  reaches down into the Galleries' top rows, and a last pass in each chunk sets any gold ore in the layer's rows back to
  the rock it was drawn in, so Esoterra: Core's deep gold quartz veins stop at the Wasteland's floor). The Wasteland
  lets out into the halls about every 120 blocks: a crater in its lowest tunnels opens into a hall's vault, and a ramp
  winds down from it to the hall's floor (the walls give way round the holes and the ramps, so a ramp that meets one
  comes down through a gap in it). Walkable arches and bridges cross the halls, and flights of stairs lead from the
  bedrock landing up to the halls and from the entry landing down to them; there are no climbs.
  **High ground** (0.22.4): most of a hall's walkable ground lies 20 to 40 blocks over its floor, on tablelands with
  cliff edges, ledges along the walls and rock bridges between them, so you often walk high over the lava's lakes. The
  ramps from the Wasteland come down onto the tops; one that would end over a chasm runs on as a level bridge to solid
  ground.
  **Ruins** (0.22.4): about every 400 blocks a half-fallen cluster stands on the high ground (the lava's flood covers it too):
  a broken tower, a pillared hall, a stepped shrine or a great gate in the middle, and six or seven small ruins round it
  (wall pieces, column stubs and fallen columns, huts' footings, small arches, lava braziers, wells, stair stubs). They
  are built of dark deepslate: bricks, tiles, polished and chiseled deepslate, basalt pillars (the `stone` of the
  `basalt_galleries/ruins` feature can pick Create's blue asurine, calcite or stone instead). The middle and up to
  three huts round it each hold a chest of loot (a stone chest since 0.30.0), and two or three blocks of a cluster's walls are rune stones that give
  its runes when broken (0.23.1; until 0.24.5 the middle's chest held a rune as well). The terrain reset rebuilds a
  broken ruin, its chests empty.
  Nothing lives here: no plants and no mobs. Light comes from lava you can see: a few big lava falls, chains of shallow
  lava pools winding along the halls' low floors, magma, and the lava in the ruins' channels and braziers. (Until 0.22.4
  an unseen glow block, `esoterra_depths:glow`, lit the walls too; an old world's glow turns to air.)
  **Ember crust** (0.22.9) lights the rest: basalt, or smooth basalt, crazed with fine cracks, a few of them still
  glowing lava orange (0.24.1), the stone round it up close. Lit cracks run down the joints between the columns of the walls and the high ground's cliffs,
  small webs of cooling cracks lie across the tops about every ten blocks, and cracks run over the vaults, in the halls,
  the Caldera, the Causeway and the Basalt Rifts (never under the lava's old tide mark 40 blocks over its table, nor on
  the clusters hanging from the vaults). Each
  gives light 13; together they light about two thirds of the high ground, with dark stretches between. Mined with a
  pickaxe it drops itself, a light block that looks like basalt.
* **Blue Reaches** keep 0.2.0's sizes: the Deep Blue Rift, up to 160 blocks deep, with its ledge path, natural bridges
  and the Sapphire Geodes beside it (lined with sapphire whose budding patches grow clusters as amethyst's do); the
  deep dark's caverns on two tiers, with an ancient city in about one cell in seven. The network's rooms and tunnels
  join them.
  The long views stay open: nothing stands in the deep dark's caverns or in the rift only to cut them.
  The rift's glowing plants grow in gardens that follow the rock (0.43.2): glowbells round its ponds, along its streams
  and on its ledges' lips, pagoda fungi against the walls with blue glow mushrooms in front of them, blue lichen on the
  rock round them and beside falling water, and groups of blue glow vines from the edges of what hangs over them, with
  dark rock between one garden and the next. (Until then each plant was strewn over every ledge and floor alike.)
  Sapphire grows in clusters in the shallows and on the banks, at most 3 blocks from water, and in the Sapphire Geodes,
  and nowhere else. The gardens are planted once the walking ways are dug, and whatever still loses its block to a later
  pass goes with it, so no plant or lichen hangs in the air. Worlds keep the plants they were made with; new chunks get
  the gardens.
  The deep dark's own plants grow wherever sculk lies (0.51.1): see "Plants of the deep dark" below.
* **Stone chests** (0.30.0): every chest of an ancient city (its ice box's and the golden apple's in its heart too) and
  of the Galleries' ruins is a stone chest, carved from polished deepslate with a small arch on its front, holding the
  loot it always held. Its heavy lid slides back over the box as it opens, slower than a wooden lid (16 ticks to its
  10), its pace catching as stone drags on stone, and grinds home again with a thud; since it slides, a block over it
  never keeps it shut. Eight polished deepslate round a hollow make one and a pickaxe takes it back; two side by side
  join into a large stone chest with one long lid, as wooden ones do. Hoppers, comparators and the sneak that keeps
  two apart work as on a wooden chest.
  Other structures' chests are stone chests of their own stone (0.34.8): a bastion's are blackstone chests (polished
  blackstone bricks, a piglin's snout carved proud on the front), a Nether fortress's nether brick chests (chiseled
  nether bricks' square sunk in the front), an end city's purpur chests, its ship's too (purpur blocks, a pillar's top
  for a lid and an end rod's tip for its pull), a desert pyramid's sandstone chests (cut sandstone with chiseled
  sandstone's face), and an ocean ruin's the chest of its stone: sandstone in a warm ruin, and in a cold one a mossy
  stone brick chest, moss grown over its lid and down its box (0.35.4). A jungle temple's chests and a dungeon's are
  mossy stone brick chests too (0.36.3), and so are the surface ruins' few chests (sandstone chests in the deserts
  and badlands; 0.38.7, see [Ruins on the surface](#ruins-on-the-surface)). Each
  works as the stone chest does, its grind a little lower in the dark stones and higher in the light, and is as hard as
  its stone; eight polished blackstone, nether bricks, purpur blocks, cut sandstone or mossy stone bricks round a
  hollow make one. Piglins
  guard every stone chest as they guard wooden ones. Only the chests a structure itself places turn: a ruined portal's
  chest beside one stays wooden. `/depths chests` lists the chests round you and `/depths chests tp <kind>` stands you
  before one.
* Each layer has a flat water table (lava in the Wasteland, at y -630, and in the Basalt Galleries, at y -774), with
  lakes perched above it. The server log lists every layer's rows and table when it starts.
* **The Basalt Galleries' lava cycle:** every 20 minutes the lava floods the whole lower Galleries and falls again,
  on one clock for everyone on the server: 12.75 calm minutes, a 3-minute build-up, a 3-minute rise, a minute at full
  under heavy smoke and a 15-second fall back to its table. The build-up is the warning: big quakes that come closer
  and closer together, a minute apart at first and each gap two thirds of the last, growing from half strength to
  full, until the ground shakes nonstop ten seconds before the lava starts to climb. The ground goes on shaking through
  the whole rise, rolling at about half a big quake with a surge every 5 to 10 seconds, rock falling from the ceilings
  round the players and blocks they placed toppling at each surge. The lava rises in one go as a smooth plane, 127
  blocks from its table to a block under the lips of the ways up into the Wasteland (it gathers speed over its first
  18 seconds, climbs at about 0.8 blocks a second and slows into the brim over its last 18), so everything in the
  lower Galleries goes under, the high ground and the ruins too: when the quakes start coming closer together, make for
  a ramp up into the Wasteland (they come down into the halls about every 120 blocks, and the crater floors round them
  stay dry). There is no timer on screen. The lava is a plane, not blocks: it places and takes nothing, and whatever
  stands under its surface is in lava as in vanilla lava (set alight, slowed, items burning; the fire-proof are safe).
  The Caldera's vents stop erupting once the lava covers them. The shake can be turned off (`screenShake` in
  `esoterra_depths-client.toml`). While the lava stands full, the **terrain reset** puts everything changed in the
  Galleries since the last one (blocks broken or placed, lava let flow) back as it was generated, round the players in
  or near them (up to 48 blocks into the Wasteland; mined ores come back as plain rock; containers break and drop their
  contents once the lava is down); `/depths reset` tells where it is, `/depths reset now` runs it at once. In the calm,
  **quakes** come every 3 to 7 minutes, with light tremors between them, none in the minute before the build-up:
  blocks players placed fall unless natural rock is at most two blocks under them (so pillars and bridges come down,
  steps and low walls stay), and in a big quake basalt comes loose from the ceilings round the players there, grit and
  a crack first. **Eruptions** in the Caldera throw up a fountain of lava and lava bombs that blow craters in the rock,
  every few minutes and more often while the lava rises. What quakes and eruptions break goes back with the terrain
  reset; their sections of `esoterra_depths-world.toml` tune them (the cycle's phases are `calmTime`, `buildUpTime`,
  `riseTime`, `fullTime` and `fallTime` in minutes, under `lavaCycle`), and `/depths quake now` and `/depths erupt now`
  set one off (`/depths quake now rise` the nonstop quake of the rise).
* **Upper caves** are the pack's own (Tectonic's and Immersive Weathering's caves stay as they are), with entrances
  into them from the surface, most of them in the hills and mountains since 0.48.1 (see "Cave entrances gathered in the hills"
  below), and more plants. The deep dark and its ancient cities moved down into the Blue Reaches;
  where the pack put the deep dark above the first band, its ordinary caves are back.
  * **Root Vaults** under forests, jungles, taigas, swamps and cherry groves: clusters of 2 to 5 chambers of mixed
    sizes (small, medium, large) close together, roofed 4 to 6 blocks under the ground, where the trees above push
    their roots (in their own wood: oak, birch, spruce, jungle, dark oak, cherry or mangrove) through the ceilings.
    Three looks: root halls with a stream and terraced walls, teal grottos around a pool, and ravines open to the
    sky; halls and grottos can have a skylight. Each cluster has one or two mouths up to the surface, descents into
    the pack's caves (most into a plant cave), passages between its chambers and links to the next cluster; every
    chamber has at least two ways out. Under jungles and mangrove swamps the teal grottos and ravines are veridium,
    and where a descent opens into a lush cave the veridium runs on into it; elsewhere they are grey stone with pale
    limestone ledges, and the ravines limestone cliffs. Under snowy forests a whole cluster is **frozen**: round its
    mouths, ravines and skylights deep snow and drifts, ice over the water, packed ice in the walls, Immersive
    Weathering's icicles in clusters, hoarfrost in big patches and giant icicles; further in it thaws to blue frost
    moss and limestone, and only deep inside grow frosty ferns, frost asters, snowbells and frostberry vines.
    Their tunnels keep off the sea (0.32.3): over the last 70 or so blocks before an ocean or a beach they thin out,
    bending round in loops and coming back (none nearer than about 20 blocks), so none runs on bare under the sea
    floor any more and none ends blind at a coast; they still pass under rivers. `keepOffSeas` (under `upperCaves` in
    `esoterra_depths-world.toml`) turns it off.
  * **Sinkholes** under plains, meadows and savannas: a pit open to the sky over a pool, undercut below its rim, with
    a talus slope down one side; grass, flowers and trailing grass in the daylight, lily pads and sugar cane by the
    pool. Under snowy plains they are snowed in. Since 0.37.9 no two shafts are the same shape: a pit narrows toward
    its rim (a bell) or its foot (a funnel) or neither, its walls swell and hollow on the way down, their grooves wander
    and fade, and in most pits fallen rock lies heaped along the foot of the walls; the bare patches of the floor, in
    the pits and in the tunnels under plains that share their look, are the walls' own rock with gravel (cobblestone
    and mossy cobblestone before). The rock a pit keeps round itself is
    lumpy, so a cave that ends against it ends in rough rock, without the pit's grass and moss on its floor, and the
    shaft is cut clear through any ground over its mouth.
  * **Oasis hollows** under deserts (sandstone near the top, then ochrum in big blobs, as the jungles' Root Vaults have
    veridium, since 0.33.1) and badlands (red sandstone and terracotta): a domed hollow round a light blue pool under
    a skylight, with fan palms, oasis grass, glowing dune lilies and sand (or ochre dust) trickling from the ceiling.
  * **Painted Caves** under the dry lands and **Glowworm Caverns** in the dark rock over the old floor (0.46.3): see
    "The caves take after the land over them" below.
  * **Foxfire Hollows** close under the swamps, and close under the rivers the caves of their climate with pools and shores,
    both dripping (0.49.3, 0.51.3): see "The caves under swamps and rivers" below.
  * **Gold** (0.28.7): the only gold above the first band is **Native Gold**, vanilla's gold ore under that name (the
    deepslate one is Deepslate Native Gold), in the badlands: about one badlands chunk in three holds a cluster of 3
    to 6, in the stone (or its granite, diorite and andesite) from y 32 up to the ground, always starting in a wall,
    floor or roof that shows it (a cave, a river tunnel, a canyon side). It drops raw gold, as vanilla's does. With
    Esoterra: Core, its gold quartz veins are taken out from the first band's bottom up to the sky, the badlands'
    mesas too, so gold quartz is an ore of the deep layers. Ground made before 0.28.7 keeps the gold it had.
  * **Plant caves** are much more common: about half of the pack's ordinary caves grow plants, and nine in ten of
    those 25 to 65 blocks under the ground, so a way down crosses one almost anywhere, but none grows in Tectonic's
    underground rivers (0.34.9). Under cold ground they are the
    **Frost Fern Grotto**: blue frost moss, Immersive Weathering's frosty ferns, snowbells and frostberry vines, its
    frost over the rock and its icy caves' icicle clusters on the ceilings, with rime glowing on the walls.
  * On the snowy surface Immersive Weathering's frost gives way to the mod's hoarfrost, in bigger patches on cliffs,
    banks and overhangs.
  * **Frozen lakes and falls** (0.27.7): in the cold caves (the Frost Fern Grotto, the frozen Root Vaults and the
    sinkholes under snowy ground) every lake and pool has a sheet of clear ice over it that you can walk on, with the
    water left under it (white packed ice in patches along the shore); a torch melts a hole, as in vanilla. Every
    spring, waterfall and spill is frozen where its water would have run: down the wall, over the ledges of a cascade
    and out over the floor into the next pool, in waterfall ice, a clear ice streaked with the water's run that never
    melts and leaves no water when broken (silk touch gives ice). White rime bulges over a frozen fall, thicker toward
    its foot, icicles hang from its lip and the rime, and an ice cone builds up where it lands. A frozen fall never
    shuts a passage its water left open: in a narrow tunnel the ice stops above head height.
  * **Fewer dead ends:** where one of the pack's caves ends blindly, a short tunnel (6 to 24 blocks, never steeper
    than a walkable slope) joins it to another cave nearby, so most ways through the caves loop.
  * **Tectonic's underground rivers** (0.30.3) keep their water whole: under a river's water line the mod's caves (the
    Root Vaults, sinkholes, rifts and halls grown from noise) end about 4 blocks short of it, so no dry tube runs
    through the water and none of it turns to stone; over the water line they open into the river's air, so a tunnel
    can come out onto a river at the water's edge or high in its wall, and a thin floor over a river falls away into
    it. No pool, spring, root, icicle or biome of the mod's caves reaches into a river, and a tunnel joining a dead
    end can come out onto a river over its water. `keepOffRivers` (under `upperCaves` in `esoterra_depths-world.toml`)
    turns it off. Since 0.34.9 the rivers are no plant caves either: a river and a few blocks round it keep the biome
    of the ground over them, as Tectonic made them, and the pack's own lush caves there take it too
    (`plantCavesInRivers`, under `upperCaves`, lets the plant caves grow in them again, as from 0.30.3 to 0.34.8).
  * **No lava** above the old floor: lava springs, lava lakes and Tectonic's lava tunnels hold water instead.
  * **Mossback dens** lie on the old floor at y -64, each with a ramp up into the pack's caves and a ferny rift down
    through band 1 into the Blue Reaches. From behind each den a crack of the Silver Fern Rift's kind runs on to the
    nearest Silver Fern Rift (0.27.4, with the Upper Caves from noise), most 60 to 130 blocks long, its floor climbing
    in one-block steps to the rift's, so walking a rift can bring you to a den and the way down.
  * The Silver Fern Rift and the Ivory Root Cavern are set pieces 40 to 60 blocks across, carved into the pack's caves
    between y -64 and about y 0, never under an ocean or river. Strongholds and mineshafts stay above y -56 so the End
    stays reachable.
  * The Silver Fern Rift changes with depth: moss, ferns and glow berry vines up top, silver ferns through the middle,
    and bare blue rock by the floor, where glowbells and blue glow mushrooms grow in patches with dark rock between
    them (0.37.6; until then one or two at a time, with blue lichen on the walls), each patch about 5 to 7 blocks
    across, the two plants in clumps of each, and a few lone ones straying on the floor between the patches (0.37.8).
  * The Ivory Root Cavern's halls (0.33.6) stand 13 to 32 blocks high. Their terraces are cream limestone with white
    calcite along their edges and round the pools, as rimstone lies, and step down into lakes up to three blocks deep
    in their low parts, clear light blue under a cool grey haze; now and then a waterfall pours from a notch in the
    ceiling into a lake's deep middle. Slender stalactites taper to white points in groves, some over a stalagmite, and
    the walls are soft wavy layers of cream limestone with thin white partings and grey stone low down (the surface's
    granite, diorite and dirt blobs stay out of them, and the hall's own biome runs a cell past its edge, so no wall
    keeps the pack's lush cave rock, clay or vines). The floors have patches of moss on them; about half of each
    patch is bare Create limestone in rounded pieces a few blocks across (0.24.6), and moss carpets grow only on the
    moss.
  * **Under jungles and mangrove swamps** (0.44.2) both are overgrown: the **Lush Fern Rift** and the **Lush Root Cavern**
    keep their shapes, their glowbell patches, lakes and jellyfish caps, and take veridium into their walls, moss over
    their ledges and the jungle's greens on everything that grows. See "The caves under the jungles" below.
  * Jellyfish caps (0.31.0) grow out of the halls' walls and on pale stems over their ledges: ivory caps 3 to 7 blocks
    across, domed on top and thin at the rim, glowing white-gold underneath, with fine glowing strands (Jellyfish
    Strands: threads with droplets of light) 2 to 8 blocks long hanging from them, longest in the middle, never down to
    the floor, and a spore drifting down now and then. A cap lights the hall round it (light 13), one every 12 blocks of wall or so, and it bounces whatever lands on
    it, as a slime block does (sneak to land on it).
  * **Mossbacks** (0.6; faster and sharper-eyed since 0.26.8): big mossy lizards about three blocks long, too wide
    for a one-block crack, that walk the floors, walls and ceilings of the green caves and live in families at the den
    gates down to the Blue Reaches. A roaming one walks about 2.6 blocks a second and now and then settles still and dim
    among the plants to wait, crouched low (0.37.4): over about a second it sinks until its belly rests on the rock, its
    back a little over half as high as it stands, its trunk pressed flat and wide, its legs splayed with the elbows up,
    its head held level just off the rock and its frills folded flat; its feet then shuffle out one at a time, it
    breathes slow and deep, and every few seconds the tip of its tail twitches. It springs up out of the crouch at once
    to hiss or strike, and gets up more slowly to move on; it crouches the same way on a wall or a ceiling. It sees 24 blocks ahead and to its sides (it is blind only behind it) and notices you
    within 6 blocks whichever way it faces, never through rock; sneaking, you are seen only 12 blocks off and can creep
    up behind it, but sneaking won't shake one already after you. Spotting you it hisses, then for three seconds rushes
    you faster than you can sprint (6.4 blocks a second) and after that runs just under a sprint (5.4), gaining at every
    climb and turn; it rears for half a second before each lunge, clamps on and shakes you (about nine hearts over a
    full hold unarmoured, five in iron) until you hit it hard enough, and gives up about 20 seconds after losing you.
  * **Cave Bats** (0.25.3; vanilla's own bats since 0.25.6): colonies of 20 to 40 bats, each drawn as vanilla's bat
    (its blocky head with the two pale eyes, its big ears, its body and wings, cut from vanilla's own bat texture) and
    its size, hang packed together, head down with their wings wrapped round them and their faces looking out upside
    down, from high ceilings all through the Upper Caves, over at least five blocks of open air, never near a Mossback
    den, one or two to a big cave. They are the only bats in the world: since 0.30.7 vanilla's lone bats come out
    nowhere, in no layer or dimension (the Upper Caves lost them in 0.25.6, the deep layers kept them until then),
    nothing makes one (no structure, spawner or event, and since 0.32.0 no spawn egg or command either: `/summon
    minecraft:bat` says so, and the bat spawn egg is gone from the creative menu), and every one from before, named or
    not, is gone as its part of the world loads. A Mossback on the move startles a colony from 16
    blocks off across the floor, however high the roost (20 while it runs; one lying still goes unseen; 12 and 16
    before 0.26.8, when Mossbacks were slower), about six seconds before a roaming one gets there: the bats
    nearest it let go first and the rest follow in a wave, and the colony streams away from it in a long, weaving
    ribbon, 20 to 40 blocks from its roost (where rock stands behind the roost, out along the wall and down the nearest
    passage, never back past the lizard), with a rush of wings heard 40 blocks off; there it circles a few seconds and
    hangs up again from another ceiling, and once the Mossback has gone it flies home the way it came. A player only
    startles a colony up close (4 blocks, 2 sneaking, 6 sprinting), so a colony bursting off the rock further from you
    than that means something else is coming. Hanging, a colony chitters softly now and then when you are within 12
    blocks, in spectator mode too (0.36.4; from 0.30.5 it gave vanilla's bat squeak instead), a bat now and then stretches a wing
    or loops out under the roost and back, and a swing at one bursts it apart at once.
    In caves made before 0.25.3 colonies come now and then while you explore, always out of sight.
    Nights out (0.25.7): a colony whose roost lies within 64 blocks of cave from a way out to the sky lets go at dusk,
    one bat after another, and pours along that way as a long ribbon, out of the cave's mouth and up across the evening
    sky (clear of the hillside and the trees), where its bats spread out each its own way; by morning they gather in
    from across the sky, stream back in through the mouth and hang at home again, so a stream of bats at dusk or dawn
    shows you a way in. (The way is planned from ground that is already made: until 0.49.2 a colony at nightfall in new
    land held the whole world up while the ground round it was made, a minute and more on a slow computer.)
    Where no player is near to see it go or come, a colony is simply out, or home. A Mossback lying
    still in the plants by a stream's way may snap a bat out of it as it goes by (half the time it tries, once a pass):
    its jaws shoot open with a squeak and a snap, it shakes the bat and holds it up a moment, and the stream bursts away
    from it; a den's roamer then carries the bat home in its jaws, any other Mossback eats it there. A colony a bat
    short grows back by one a day to the size it was.
    Never stuck outside (0.34.4): out of its cave a colony only ever flies its night out. It hangs, and makes its home,
    only under a cave's ceiling deep in the hill (never an overhang, a tree or a roof out on the land); a fright keeps
    it in the cave; its flight over out in the open, it flies straight home (or is out for the night at its time), and
    lost out there it goes off across the sky and is home once nobody would see it come. Loaded in the air (the game
    left mid-flight) it is home at once, and it never flies on into the world past every player's simulation distance,
    where it froze in the sky with its bats milling. A colony an older build left with a home out in the open moves to
    a cave near by while nobody is near (none within 48 blocks: it leaves).
* **Looks:** new plants and crystals (white glow flowers, lantern fungi and roots, glowing jellyfish caps, silver ferns (placed on the side of a block they hang down it, as in the Silver Fern Rift), sapphire crystals and
  amber shards (vanilla's amethyst, recoloured as the game loads it),
  blue glow mushrooms and vines), glow berries thick in the upper caves, lava falls and magma in the Wasteland and the
  Basalt Galleries, each biome's own fog, water colour, particles and ambient sound, steam over hot pools,
  embers over lava, and pollen in daylight shafts. Tuned for vanilla lighting without shaders: every biome carries
  enough glowing things to see by. While the camera is under the old world floor (y -64) the clouds are moved far
  above it, so no clouds (a shader pack's included) show past the edge of the drawn world in the deep caves.
* **Distant Horizons** (0.38.9): left to itself, Distant Horizons draws the deep world badly. Its cave culling, on by
  default, fills every far cave below y 60 with rock; with it off, a far column's few slabs (4 to 6 at its default
  quality) are spread over the whole 1,104 blocks of height, so most of a layer's caves close up anyway. It turns
  vanilla's fog off, which takes the cave fog with it, and it draws 256 chunks of far land, all behind the fog. With it
  installed, in the overworld below y -64:
  - far columns are drawn only over the camera's zone of height, with cave culling off: the Blue Reaches with the
    bands above and below it, the Deep Gardens with theirs, and the Wasteland with the Basalt Galleries (no band
    between them). Crossing a band the camera keeps its zone until it is in the next layer, and the far land is
    redrawn a second after the zone changes. On the surface Distant Horizons draws as it always does;
  - while the camera is in cave fog vanilla's fog stays on, and Distant Horizons' fog takes it on past the edge of the
    drawn world, in the same colour and as thick at the edge as vanilla's is there; walking into a cave, the fog
    closes in from Distant Horizons' own fog distance;
  - wholly in fog, far land wholly past the fog's end (with 16 blocks to spare) is not drawn, and when the fog ends
    inside the drawn world none of it is. Then (0.39.5) the sky is not drawn either, so a gap past the fog shows the
    fog's colour, not the layer's sky (the Basalt Galleries' and the Deep Gardens' skies are lit, the Blue Reaches' is
    dark), and while none of the far land is drawn Distant Horizons' fade of the vanilla world's farthest blocks into
    it (its `vanillaFadeMode`) is skipped: it blended them into whatever it had last drawn, a patch of old sky or
    purple at the edge of the drawn world that followed the camera.
  `dhLayers` and `dhFog` (`[distantHorizons]` in `esoterra_depths-client.toml`) turn off each half. Its cave culling
  and its vanilla fog setting are set only through its API, never saved to its own settings, and handed back on the
  surface.

  0.39.3 made it work on the Distant Horizons players have. On 3.3.3 the 0.38.9 build could not turn cave culling off
  (its config entry's API setter takes two arguments there, one in 3.3.0, and the build called the old one), so every
  far cave stayed filled and the far land showed as flat slabs through the near caves. Cave culling is now switched
  through Distant Horizons' own API (`caveCullingEnabled()`, API 7.1 and later), with the config entry's setters of
  3.3.0, 3.3.3 and 3.4 as a fallback. And with cave culling off a far column still has more points than slabs, so
  Distant Horizons merged the smallest into their neighbours, the higher growing down over the lower: a lava pool on
  the Wasteland's floor painted the Basalt Galleries' ceiling under it as a bright red wall, and a moss floor coloured
  the cave walls under it. Now, while the camera is in a zone, each far column of it is fitted into the slabs before
  Distant Horizons sees it (`client.dh.ColumnSimplifier`): each stretch of rock between two caves is one slab of its
  main rock (the block that fills most of it, in any biome), a lake or lava pool on top keeps a slab of its own where
  there is one to spare (then the floors of the biggest caves, then the ceilings), and only when there are more
  caves than slabs are the smallest closed, so the big halls stay open. A column that fits is drawn as it is. While
  deep its vertical quality is raised to `dhCaveDetail` (`[distantHorizons]`, `HIGH` by default: 12 to 16 slabs near, 8 far;
  `VERY_HIGH`, `EXTREME`, or `YOURS` to keep Distant Horizons' own), never lowered from the player's own, and handed
  back on the surface.

  0.45.7 makes far land come sooner (Taran, 23 Dec 2026: "I don't care about seeing into the distance vertically, only
  horizontally"). Distant Horizons makes its far land from chunks of its own, and three quarters of the work of a deep
  world's chunk lies below the pack's floor, unseen from up here. So in your own worlds (not opened to LAN) new far
  chunks are made only in the layers they can be seen from: on the surface, and deep down where the cave fog hides all
  far land, from the pack's floor up; deep in a layer you can see that far in, down to that layer's floor
  (`client.dh.FarCaves`, `world.gen.FarRows`). Far land made without the layer you come down into is made again with it, nearest first, as far
  as the fog ends or 1,024 blocks. What you walk through is always whole, and so is the far land made of it.
  `dhOnlySeenLayers` (`[distantHorizons]`, on) turns this off; a server always makes far land whole. The rough ground
  Distant Horizons shows before it has chunks (a height and a biome a column) is found about thirty times as fast
  (`world.density.RockProbe`). `/depths farland` sets the rows by hand for a test, and `/depths samerough` checks the
  rough ground.

  0.49.6 makes new far land come sooner in play (Taran, 30 Dec 2026: "Distant horizons just seems to be taking a long time
  to load new terrain"). Distant Horizons works outward from you. Its finest pieces (64 by 64 blocks, within 384 blocks at
  its MEDIUM quality) it makes straight from 16 chunks each, the wider ones beyond them first as rough land, and in the end
  every piece again from chunks, nearest first.
  - Up to 3.3.3 it looks once for the pieces that are missing, and not again until it has asked for every one of them,
    waiting whenever its queue is full. Those that could not be drawn yet at that first look stayed square holes in the
    land, up to 512 blocks wide, for as long as that took (many minutes), and when you moved on, the land round the place
    you had left still came first. Now it stops where it would wait and looks again in its next tick, from where you are by
    then (`mixin.compat.DhHolesMixin`), as 3.4.1 does itself.
  - A far chunk costs about half of what it did, since Terrain Slabs no longer searches down to the deep world's floor
    (see **Quicker chunks** below).
  - The rough land came no sooner than the finished land it stands in for: Distant Horizons looks for the ground of each
    column with some forty looks at the pack's noise, and for each biome it has not met it makes 16 chunks to see which
    block tops most of it. In the deep world it is now told both (`world.gen.FarGround`): the ground as the pack made it,
    without the caves that open into it, so far hills have no single columns sunk to a cave's floor, and the block the
    surface rules lay on it. It also evens out single low columns under the sea by the heights round each, and never
    emptied the list of those between one column and the next (3.3.0 to 3.5.0), so over a sea it sorted thousands of
    heights for every column; that list is emptied now. The making alone, on the test rig with three threads for Distant
    Horizons, went from 3 to 40 to 62 pieces of 64 by 64 columns a second. `/depths samerough` holds the ground and blocks
    it is told against those of whole chunks: at four places the ground was within 2 blocks in 79 to 86 % of the columns
    (81 to 92 % by Distant Horizons' own search, for a chunk blends its noise between places 4 and 8 blocks apart), and
    the block the right one in 91 to 97 %.
  - Up to 3.4.1 it loads a piece again for every change of it or of one of the four round it, and passes each change on to
    all the wider pieces it lies in, drawn or not: some thirty loads for each new piece, which its threads do before they
    make any more, each load waiting for the next frame. Now a piece that changed again waits until a second has passed
    since it was last loaded, ten where it is not drawn (`mixin.compat.DhReloadsMixin`): some ten loads for each.

  All of it together, in a player's own game on the test rig (4 cores that also draw, no graphics card, three threads for
  Distant Horizons 3.3.3) in a new place, 1336 1888 on seed 8675309, with the game's own view at 3 chunks and Distant
  Horizons' pause for a slow server off: the whole view of 256 chunks was there 4 minutes and 50 seconds after joining.
  With 0.49.5 a tenth of it was there after 5 minutes, with holes close by. In another game, two
  minutes after a jump to a second new place 3,000 blocks off, 92 % of the nearest 384 blocks were there. With 0.49.5 it was
  7 %: of the 297 pieces it made in those two minutes, 272 lay round the place that had been left.

  0.49.7 takes straight grey strips out of the far land, like streets, and square trenches out of its dunes. They lay along the
  edges at which Distant Horizons joins its chunks, at 0, 46 and 62 blocks across each of its finest pieces, and had turned a
  fifth of the grass there to bare rock since 0.39.9. It makes the 16 chunks of such a piece in squares of 3 by 3 with nothing
  round them, and the lands' rules that look about a column (`steep_ground` two blocks, the cold lands six, the dunes seven)
  took the edge of what was made so far for a drop to the world's floor. Past that edge the ground now goes on as high as at
  it (`LandBlocks.ground`), so a new rule that looks about a column asks there too, never the heightmap itself. The game's own
  chunks always have their neighbours, so nothing changes in them. The test rig's `tools/perf/seams.py` finds such lines.

  0.49.8 fills the bare band, a chunk wide, round land that a player has been to. The game saves a ring of chunks there that it
  only made the bare ground of, and Distant Horizons (up to 3.5.0) takes every saved chunk with blocks in it for a finished
  one: no trees, plants, slabs or cliffs. Now it makes those itself, as if they were not saved (`HalfMade`,
  `DhHalfMadeMixin`), unless it is set to show saved chunks only.

  Distant Horizons 3.5.0 has its own ways round the holes and the loads, so those two parts stand aside there. It draws trees
  in the rough land, which takes longer to make for it (12 to 15 pieces a second). New far land came without errors on it;
  the deep layers' far caves, fog and fade have not been looked at with it yet.

  0.49.9 shows the whole view of new land within seconds and keeps it coming while you fly. Distant Horizons makes each place
  at the width it is seen at, the nearest first: at its MEDIUM quality some 440 pieces for a view of 256 chunks, the 144
  nearest of them of chunks. So the horizon came last, and in flight you had left the near ones behind before they were
  there. Above 20 blocks a second (`pauseIfMovingQuickly`), just under the 21.8 of a sprint through the air in creative or
  spectator mode, it makes none at all, nor in single player while the server's last 100 ticks took 25 ms or more on average
  or two of them 50 ms (`limitIfServerUnhealthy`), as in the first minute after you join or teleport into new land. Now, in
  the player's own deep world and with Distant Horizons 3.3 (`world.compat.WideFirst`):
  - A place that shows nothing yet is first made rough in a piece four times as wide as its own, 1024 blocks at most: some 80
    for the whole view. Its own pieces follow from near to far, all those under one wide piece before the next
    (`DhWideFirstMixin`, `DhWideQueueMixin`).
  - The wide piece is drawn until all the finer ones over it have land. Distant Horizons takes a piece that it has loaded with
    nothing in it for one that is there, so it left a hole, whatever lay under it (`DhShowsWiderMixin`).
  - A finer piece that is partly made does not wipe out the rest of its quarter of the wider one (`DhKeepLandMixin`).
  - Wide land is copied down into every finer piece under it (340 for one of 1024 blocks) only when no new land is missing in
    view. Only the making of the distance of chunks needs those copies, and they were a good part of all the work
    (`DhHandDownMixin`).
  - Where Distant Horizons would pause, rough land goes on; the pieces of 64 blocks are made of chunks when the pause is over
    (`DhPauseMixin`, `client.dh.FarPace`).
  - While there are places that show nothing, making land goes before taking over the game's own chunks and passing changes
    on (`DhThreadsMixin`); loading land that is there still goes before all.
  - Pieces that wait to be made and that the view no longer wants, as the player has moved on, are dropped, and asked for anew
    when it does. Distant Horizons never forgets a piece it has asked for (`DhWideFirstMixin`).

  Two savings help any far land. Distant Horizons (up to 3.5.0) looks for new beacons every two seconds and spent those two
  seconds asleep on one of its few threads (`DhNapMixin`). And of its loads, some 40 % were for pieces with finer ones drawn
  over them: such a piece now waits a minute until it is loaded again, or until it comes to be drawn (`DhReloadsMixin`).

  In a player's own world, far land is now made round where the player is, with any Distant Horizons up to 3.5.0. It went by the
  place where the game's server has them, and a server that is behind, as in new land, learns of each step late: after a minute
  of fast flight it had the player some 950 blocks back on the test rig, and for minutes after the landing the land that they
  had left was worked out finely before that round them (`DhPlayerPlaceMixin`). Two minutes after such a landing, with the
  pause for a slow server off, 81 % of the nearest 384 blocks were made of chunks; going by the server's place it was 30 %.

  `dhWideFirst` (`[distantHorizons]`, on) turns the order off; the drawing, the keeping of land and the two savings stay.

  On the same rig and in the same new place, now with settings as players have them (view distance 12, both of Distant
  Horizons' pauses on): the rig's server is behind there nearly all the time, and after two minutes 0.49.8 had a quarter of
  the nearest 384 blocks and 1 % of the land within 2048. Now, in three games, 46 to 84 % of the whole view showed after 10
  seconds and 98 to 100 % after 30, and in a sprint through the air of a minute the land reached the horizon all the way,
  where 0.49.8 made none.
  With the computer left to Distant Horizons (its pause for a slow server off, the game's own view at 3 chunks) the whole
  view is there after 30 seconds as well, and not after 4 minutes and 33. The nearest 384 blocks get their chunks about as
  soon as before: 90 % of them after two minutes (89 %), 96 % after three (92 %).

  Land read from saved chunks keeps its own biomes too. For Minecraft before 1.20.6, Distant Horizons (up to 3.5.0) passes
  over them and takes all such land for plains, so land that a player had been to had the plains' grass, leaves and water
  from afar (`DhSavedBiomesMixin`, `SavedBiomes`). What it has read before stays so until the player comes by again, or
  until `data/DistantHorizons.sqlite` of the closed world is deleted.

  0.50.0 gives the rough land each land's own ground. Distant Horizons lays one block on all of a biome, the one the surface
  rules lay on most of it (`FarGround`), but the bare rock and scree of the mountains, limestone pavement, sandstone plates,
  salt and the rock of steep ground are laid by features, which run after those rules. So a bare mountain was a green hill,
  and a sandstone cliff a dune, until its chunks were made. Now each feature that lays the top of whole lands also tells what
  it leaves on a column with no world round it, from the same code (`LaysGround`: `cold_ground`, `steep_ground`,
  `coast_ground`, `dry_ground`, `karst_pavement`, `calcite_terraces`), and the rough land asks those of the biome in turn
  (`FarGround.Tops`). A new feature of that kind has to tell it too, or its land shows from afar without it.
  - Those rules look at how steep the land is, and the rough land only knows its height every 2 to 32 blocks (`RoughPiece`).
    Straight lines between those are gentler than the land, so their slopes are raised by as much as makes the same share of
    it steep: 1.15 times the columns' distance to the power of 0.22, over the reach to the power of 0.12, measured on 4,800
    chunks in 75 kinds of land. A die for each column moves it a little up or down, so that an even hillside just at a limit
    is not all rock.
  - Wind-swept cold lands (`tundra_drifts`) show their snow in drifts and the ground between, where all of it was white.
  - `/depths sameground [chunks] [radius]` makes a square of finished chunks in each land round you and holds the rough
    ground against it by its colour on a map. In 38 lands (148,939 columns) the colour is the same on 80 % of them with columns
    4 blocks apart and on 76 % 16 apart, where each biome's one block had 70 %: stony scree 98 % where it was 1 %, gravel
    beaches 84 for 1, stony shores 88 for 11, andesite highlands 80 for 19, limestone pavement 77 for 49, the old pine and
    spruce woods 52 for 20 and 5, and at another place sandstone cliffs 96 for 3.
    Still other than up close: the loam and permafrost that Immersive Weathering lays under trees, the mats round hot springs
    and the moss of the fern gullies.

  And while the game's server is behind, the land near you goes on being made of chunks where the computer has cores idle
  (`FarLand.Pace.IDLE_CORES`). Distant Horizons takes the server for one that is behind as soon as two of its last hundred
  ticks took 50 ms, and those ticks run on one thread, so most of a computer may have nothing to do. Now, once no rough land is
  missing, as many pieces of 64 blocks are made at once as there are cores idle by the load of the last second, a quarter of
  them left free (`client.dh.FarPace.Room`). That load is the game's own processor time and a slow average of what else runs:
  what Java tells of the whole computer is the load since anyone last asked, and Quantified API, in the pack, asks too. While
  the game makes its own chunks every core is at work, and those still go first: with one thread that went on regardless, the
  test rig had 484 of its 625 own chunks after two minutes and not 563. In fast flight near land still waits, as such a piece
  would be left behind before it is done. On the test rig (four cores) with a server slowed to 31 ms a tick, 33 % of the
  nearest 384 blocks were made of chunks two minutes after arriving, where the 7 % stayed that the game had made itself.

  0.50.1 makes that first view sharp within seconds. The wide pieces are up to four times as coarse as their place is seen, and
  on a computer that is busy they stayed so for minutes: the nearest 144 pieces went first, each of 16 chunks, which takes as
  long as some fifty rough ones. Now:
  - All that is rough goes before all that is made of chunks, at any pace: the wide pieces, then every place at the width it
    is seen at, the pieces of 64 blocks too. Only then are those made of chunks, from near to far (`WideFirst.turn`,
    `DhWideQueueMixin`, `DhRoughForNowMixin`). One that the game's own chunks have filled meanwhile is not made again.
  - The land of a column goes by the height it is shown at (`FarGround.biome`). Each kind of land lies in its band of heights,
    so to tell one the ground under it is worked out, some twenty looks at the pack's noise, though in rough land three
    columns in four only stand on straight lines between the others. This was nine tenths of what a wide piece cost: one with
    columns 16 blocks apart now takes 79 ms and not 331, one 8 apart 55 and not 290, and 99.4 to 99.9 % of their columns get
    the same land as before (`/depths sameground` ends with these times). Close by, with columns 1 or 2 blocks apart, all is
    as it was.
  - A load that has nothing for the graphics card does not wait for the next frame (`DhEmptyPieceMixin`). Distant Horizons
    looks what is missing in a piece only once it has loaded it, and a load keeps one of its few threads until the graphics
    card has been given the land: so every new place began with some 570 loads of nothing at all, three to six a frame.
  - Rough land is not handed on into wider pieces that have land there already (`DhKeepLandMixin`). Each new piece was written
    into five or six wider ones, up to the widest, and those were loaded again.
  - While rough land is missing, all of Distant Horizons' threads but one may make it (`DhThreadsMixin`). It shares them out
    by how long each kind of work has run so far, so after the first view the other kinds had them all for most of a minute.

  On the test rig with settings as players have them, 0.50.0 had 17 % of the 350 places in view at their own width after two
  minutes. Now it is 89 % after 30 seconds and all of them after a minute, and as much land near the player is made of chunks as
  before.

  Far chunks next to land that a player has been to are made faster, too. A far chunk made in the upper rows alone took the
  features of every layer where it touches chunks of the game's own, which hold them all. They put nothing there, but some
  plan their layer round the chunk before they look: the herds of the Stilt Mantis had the vent field worked out under it, 16
  seconds for each of the first pieces on the rig, and in 26 of 36 looks at the threads that make far land they were at such
  features. Now it takes the features of the biomes in its own rows (`FarRows.biomesRound`). With the computer left to Distant
  Horizons, 36 % of the nearest 384 blocks were made of chunks after a minute (0.49.9: 33 %) and 81 % after two (90 %): all
  the rough land goes first now, and on a rig without a graphics card the finer view also takes longer to draw.

  0.50.2 puts that first land at the height it will have. Distant Horizons joins four columns of finished land into a wider
  one that is as high as the highest of them, so a column 16 blocks wide shows the highest of 256 blocks. A rough column was
  told by one block at its corner, and by the pack's noise at that very block, while a chunk is built on straight lines
  between the noise at places 4 and 8 blocks apart. So new land stood too low, the more so the wider its columns. It rose
  when its chunks were made, and until then finished land beside it ended in a step. Now (`world.compat.RoughPiece`):
  - The ground is told as its chunk will build it, from the noise at the corners of the cells (`SurfaceOracle.built`). That
    also looks twice as far up. The search had stopped 64 blocks over what the pack's depth says, so sharp summits were cut
    off flat, the one east of 1336 1888 up to 31 blocks too low. Along its ridge the rough land is 0.9 blocks off now (16
    before).
  - A column 2 blocks wide or more is as high as the highest of its four corners, and the land and the block on it are told
    there. The ground is looked for at every second corner of the wide ones as before, and one row further: the last two
    columns of each piece had been equally high, which showed as a step along its edge.
  - Single low places under the sea are not evened out any more, as finished land shows its trenches too.

  Held against finished chunks as Distant Horizons shows them (`/depths sameground`, which now does that and tells the
  heights too), in 36 lands: with columns 1 block wide the rough land is 0.5 blocks off (2.0 before), with 4 blocks 1.0 (2.8)
  and with 16 blocks 2.6 (6.9). Told from the heights of eight squares of 4,096 blocks, land with columns 32 and 64 blocks
  wide stood 9 and 16 blocks too low on average, and now 3 and 6. The ground's colour is right as often as before.
  In a played game 89 % of the finest land is within a block of its rough height once it is made of chunks (44 % before), and
  77 % of that with columns 4 to 16 blocks wide (21 to 27 %).

  A rough piece costs about half, too: one corner of the noise serves the columns round it, and the lands round a column,
  which tell how near the next one is, are asked for at the columns next to it, so that each is worked out once
  (`SurfaceOracle.biome`). One with columns 1 block apart takes 9 ms and not 24, one 8 apart 33 and not 55, one 16 apart 38
  and not 79. On the test rig with settings as players have them, 211 of the 350 places in view are sharp after 10 seconds
  (0.50.1: 153) and all of them after 30 (313).

  0.50.3 lets Distant Horizons' threads work while others wait for a frame. They are one number for all its kinds of work
  (`numberOfThreads`), and loads go before the rest. A load reads a piece of land, makes of it what the graphics card draws,
  and stands until the next frame has taken that. It counted as at work all the while, some three times for each new piece:
  on the test rig 46 of a load's 54 ms. So two of three threads stood waiting and one made land, however little a piece
  cost. Now:
  - A load that waits for a frame leaves its place to other work until the frame has come (`world.compat.LodThreads`,
    `DhFrameWaitMixin`, `DhThreadsMixin`). No more threads work at a time than the settings say.
  - Twelve pieces can be ready for a frame, and not one for each thread (`DhLoadsMixin`), so that a computer which draws few
    frames shows land as fast as it is made. A frame still takes as many as fit in half its time.
  - The places at work no longer tell whether one of the loads' own threads is free, so what they begin is counted. Distant
    Horizons hands its clouds and beacons to them past the shared queue, and those don't count. Should the count ever be
    off, it is put right after five seconds without a load.
  - A piece is loaded less often for the land next to it, which it has to know for its edges (`DhReloadsMixin`). While more
    land is on its way, one that is drawn waits five seconds from its last load and not one, so that a single load takes in
    all its neighbours, and one that shows nothing yet waits for land of its own. That spares a third of the loads.

  A rough piece costs a third less, and every other search for the ground with it, new chunks' too. Half of a piece's time in
  a played game was the search for the ground's height and a quarter its lands. Now:
  - The pack's terrain is worked out once at each look and not twice. Tectonic's formula names its terrain in two places, for
    the land and for the caves in it, and marks it to be kept for the block asked last (`cache_once`). A chunk does that, but
    the search for the ground passed over the mark, so the 3D noise of forty octaves in it was worked out for each
    (`SurfaceOracle.OnceABlock`). A look takes 4.2 µs and not 6.5, and gives the same number, at all 122,880 places compared.
  - The lands of a wide piece are told at the corners where its ground was looked at, as the climate that tells the height
    tells the land as well (`SurfaceOracle.built` keeps it). A corner between others of one land is of that land too, unless
    it stands 12 blocks higher or lower than one of them or the shore runs between them (`RoughPiece.lands`). It had been
    asked for with a climate of its own at every column. 97 to 100 % of the columns get the land that their own ground would
    tell, and the ground's colour is right as often as before (`/depths sameground`).

  On the test rig with settings as players have them, the whole view stood at its own width 28 to 35 seconds after the first
  land and half of it after 19 to 27, in six plays; 0.50.2 took 41 to 60 and 30 to 41, in three. The rig draws in software
  on the same four cores that make the land, so it shows as many frames meanwhile as before or up to a third fewer.

  0.50.4 puts the trees on the rough land. Distant Horizons 3.3 has none there, so a wood was a meadow until its chunks were
  made, for the far ones an hour later. Now the lands' own features grow them (`FarTrees`), on a stand-in for a world that
  holds nothing but the rough ground and the water on it (`TreeLand`). Only those that grow trees are run, chunk by chunk and
  with the dice they have there. A feature that asks for more of the world than that is left out with a line in the log and
  shows only in finished chunks: one that grows trees must go by the level it is given, its heights and blocks, and never ask
  for a chunk.
  - Where the rough columns are a block apart (the nearest 384 blocks) the trees themselves are grown, block by block, with
    16 blocks more of the land all round for those that reach in. So they are the ones that the chunks will have, at the
    same places as far as the ground is the same. Pink petals are strewn first, as they keep cherry trees from coming up, and
    a slab of Terrain Slabs lies at the foot of each step, as most trees do not stand on one.
  - In the wider pieces only the places are looked for, by the features' own rules, in the piece's chunks and the ring of
    chunks round it, or in one chunk of each column that is wider than a chunk. A tree that the same feature grew before
    stands there, on the ground at that place and not on its column's highest. Each feature grows eight for each kind of soil
    that its trees tell apart and each of three slopes, whatever the land, on the ground as it is at eight of the places
    that it finds, ever more rarely, so that a new view does not wait for them; where one found no room, none stands. Which
    soil that is, the column corner next to the place tells: a wide column's highest is bare rock on many a wooded hillside.
  - A feature's rules are followed place by place (`FarTrees.follow`), with the same dice as in the game, which packs each
    rule into a stream, though most places end at the first few.
  - A tree shows on every column that its crown reaches over, with the leaves that are that far from its trunk, as Distant
    Horizons shows leaves on a joined column where any block in it is under some: where 7 % of the blocks are under leaves,
    24 % of the columns 16 blocks wide are. Counting only those that are mostly covered would thin the woods out until their
    chunks are made. Columns 16 blocks wide and wider stay bare where only one block of a crown reaches in, as most of those
    do in finished land.
  - The rules that ask which land, height band or edge a place lies in (`NearLandFilter`, `HeightBandFilter`,
    `EdgeDepthFilter`) go by the plan of the level they are given (`LandPlan`), here the rough columns' own. Asking the
    world's plan about each tree would cost more than all else about them, so a new rule of that kind should do the same.
  - In cold lands snow lies on them.
  - `/depths sameground` holds them against finished chunks too. In 23 lands, with columns 1, 4 and 16 blocks wide, 32, 49 and
    64 % of the rough land lie under leaves, of the finished 29, 45 and 67 %; 87, 85 and 89 % of the columns are under leaves
    or open in both; and the trees' tops are 0.4, 2.1 and 2.1 blocks off.
  - `dhFarTrees` (`[distantHorizons]`, on) turns them off. A piece costs about twice as much with them: on the test rig the
    whole view stands at its own width 47 to 54 seconds after the first land, and 28 to 35 without.

  0.50.9 puts the villages on it, and the outposts, the ruin towns, the portals and all else that stands on the land. They had
  popped up once their chunks were made, some 400 blocks from the player. Where one stands and what it is put together from
  follows from the seed and the land alone, so the game's own code tells it without a chunk, this mod's rules for buildings
  included (`FarBuildings`): it picks the place, plans the pieces and builds them on a stand-in for a world that holds the
  ground round that one building (`SiteLand`). What is built is kept as the blocks over each column, and joined to columns 2
  to 16 blocks wide as Distant Horizons joins finished land.
  - To plan and build what stands in a view takes two fifths as long as all its land. So new land comes without it, as quickly
    as before, and when no more is missing each piece is asked for once more, the nearest first and all of them before any is
    made of chunks (`WideFirst.look`, `turn`). The land that is stored is read again, only the columns on which something
    stands or whose ground was moved for it are laid anew (`RoughBuildings`, `BuiltColumn`), and only a piece that looks
    otherwise than before is loaded again. Far land that a world has kept from an earlier version gets its buildings in the
    same way.
  - Distant Horizons stores for each column how far its making has come. Between rough and finished it knows two steps that
    none of its own columns ever has: here one tells the columns laid for a building, and the other, on any one column, that
    the whole piece has been looked at, so that a world is looked through only once. One column in each square of 16 by 16
    has it, as chunks take the place of a part of a piece, and a piece is stored for it even where no block has changed
    (`DhKeepLandMixin`), which Distant Horizons would not do. Both count as rough land, which chunks take the place of.
  - Where a wider or a finer piece shows its buildings already, as the player comes nearer or goes, a piece gets them with
    its land. Otherwise a village would vanish while someone flies up to it, and come back.
  - A plan asks for the ground's height at each house and street, and one that is a block off changes how the rest of the
    village is laid out. The game works a whole column of noise out for each, 0.1 seconds on the test rig with all its caves.
    `SurfaceOracle.top` tells the same height in 0.1 milliseconds: it reads the pack's noise at the corners of the cells
    round the ground and goes on straight lines between them, as a chunk does (at 397 of 400 columns the very same).
  - Buildings keep off the ways into the caves, and to find those takes longer than all else about a village. In columns a
    block wide, within 384 blocks of the player, that is done, as their chunks need it anyway, and so nothing jumps once
    those are made. Farther off a building is planned as if no caves opened there (`RoughColumns`), its ground is the rough
    land's own, and a ruin town has no roads, which came last in its plan and were most of the work: a tenth of the time in all.
  - The ground round a building is moved as it is in the game (`BuildingLand.Slopes`), paths and yards lie on it, and no
    trees grow where something stands.
  - Columns 32 blocks wide or wider show none, as a house is a speck in them. A structure of another mod that asks for more
    of the world than its ground is left out with a line in the log and shows only in finished chunks.
  - That stand-in is neither the world nor the region round a chunk, by which another mod's structure can tell that it is only
    looked at. The cities of Esoterra: Spires lay their outline then, as far as 114 blocks from the middle; the rest comes
    with their chunks. Some twenty of them lie in a view of 256 chunks, and each takes the test rig two seconds to plan.
  - Distant Horizons 3.5 has some buildings of its own on its rough land, in columns up to 4 blocks wide, so there this does
    nothing (`WideFirst.builds`).
  - `/depths samebuildings [radius] [most] [chunks]` holds them against the game's own, piece by piece, and with `chunks`
    block by block. Of 40 round 1336 1888 (seed 8675309) all stand where the game puts one. Those near by are the same in
    every piece in 37 cases and in all but one piece in two more (the last is an igloo, whose shaft the game sinks only when
    it builds it); of those far off 31 are the same to a block of height. Two outposts and a ruin town are the same in all
    but one of 2,819 blocks; round a ruined portal the netherrack is strewn otherwise.
  - `dhFarBuildings` (`[distantHorizons]`, on) turns them off.
* **Quicker chunks** (0.45.7): what a chunk costs, with every block as it was. `/depths samechunks [count] [here|whole]`
  makes chunks both ways and compares them (`here`: side by side round you, for a village and its slopes).
  - The world's terrain noise is sorted once, and each chunk sets up its own copy from that instead of walking the whole
    of it; what only depends on the column is worked out once a column (`world.density.RouterTemplate`, `ColumnMemo`).
  - Cells of 4 by 8 by 4 blocks that can only be open sky or only be rock are told from their corners and not worked out
    block by block (`world.density.CellSpans`). Below the pack's floor, where it also counts how dense the rock is, they
    are worked out as before.
  - The biomes round a chunk are asked for once, not for every block along its edges (`world.gen.ChunkBiomes`). Since 0.51.0
    a block whose eight nearest places are all of one biome is told so at once, without working out which is nearest.
  - The Deep Gardens' vents: a vent stands unless a stronger one stands too near. Where a cluster's vents can stand, how
    big they can be and which is the stronger follow from the seed alone, so only the clusters that could matter are
    fitted into their caves, an eighth of the columns read before (`GardensSites.standing`). The blocks' last touches (the
    dripstone's skin, the blackstone at the vents' feet, the plants) are worked out round the tile that is wanted, not
    over the whole window it is cut from.
  - This mod's noises read their gradients from a table instead of choosing them by branches a processor can't guess.
  - Terrain Slabs looks for the steps of floors and ceilings at every block of a chunk from the grass down to the world's
    floor, 200,000 places in a deep world, and asks the world about three blocks at each. That was a third to half of all
    the work of far land. Since 0.49.6 the columns are read straight from the chunk (`world.compat.SlabScan`) and Terrain
    Slabs is asked only about the places where a slab could go (since 0.51.0 only about real steps, and those are found a row
    of blocks at a time). It lays the same slabs. This stands in only for the version it was read from, 4.1.2-beta; any other
    keeps its own way.
* **Searches down a column** (0.39.5): a search from the top of a column for the first block of some kind, with
  nothing kept (`NoiseBasedChunkGenerator.iterateNoiseColumn` with no column), reads the Deep Gardens as plain
  deepslate and the vents' throats under them as the rock round them, when the block it looks for is none the noise
  can put there either way (`world.gen.ColumnQuery`: the Gardens' own blocks, air, lava, each deep rock and the
  generator's default block). It then finds the same block without the vent field's planning round the column, which
  in ground not visited yet costs seconds a column. Alex's Mobs' water search is one; a heightmap's probe, which stops
  at rock, is not, and reads the layer as it is (it seldom reaches it: probes read from the floor up first). Chunks
  and base columns are untouched. A search that takes nothing under some row can say so (`ColumnQuery.downTo`, 0.50.5):
  it reads only the pack's own rows and ends there, before any deep layer is planned. Alex's Mobs' takes no water under
  y 31, so its search is of that kind now, 0.16 seconds a column on the test rig where the look down to the floor took
  another 0.34. It is taken on a thread of its own (`world.compat.PupfishPond`), and until it is done the search turns
  to the same chunk again, so it ends at the same pond after the same number of chunks. Before, it held the server up
  for up to 3.4 seconds at a time in the first minute of a new world. `/depths columns [count]` checks both: that many
  far columns round you, searched as the pond's and the water search do and worked out whole, compared and timed.
* **A server that waits for no land** (0.50.5). The players' steps, the creatures and all else are worked through on one
  thread, the server's. Who asks there for a block of a chunk that is not made yet holds all of it up until the chunk is
  whole, in a deep world half a second and more. Two things did, besides that pond search:
  - **Flying over new land.** Forge asks for the chunk of every step an entity takes, and the game's own looks for water,
    walls and the end of a fall ask for blocks. In a minute's sprint flight (22 blocks a second) the test rig's server went
    from one such wait to the next: it finished no tick in that time, was 967 blocks behind the player at the end and still
    690 a minute later. Now a chunk near a player that is not made reads as open air while the server works through that
    player's own step or tick, or sends them somewhere (`/tp`), if they are 32 blocks or more over the highest ground it
    will have (`world.gen.HighFlight`, the ground from `SurfaceOracle.built`); 4 are enough in creative flight, where nobody
    falls, and a spectator, who can't touch anything, may be at any height. The server keeps up all the way, its slowest
    tick 0.1 seconds, and a `/tp` to new land is answered at once where the rig stood still for 30 seconds. Lower down it
    waits as the game does, so nobody ends up inside a hill.
  - **The mod's own creatures.** On the server `isLoaded`, `hasChunk` and `hasChunksAt` go by what the players' view lets
    in, and say yes long before a chunk is made. A look at its blocks or its biome then waits, once 39 seconds for a Skein's
    place. All that looks round the creatures asks `world.MadeLand` now, and new code should: on the server's thread only
    `getChunkNow` tells what is there.
* **The land next to you first** (0.50.5):
  - The game works on four places of a player's view at a time, each until the 25 chunks round it are whole, and takes the
    nearest of those it knows of. But as a player arrives somewhere it is told of their whole view in no order, and went for
    the first four it heard of, often at the view's edge. It is told of the nearest first now (`PlayerTicketsMixin`):
    where the test rig stops after a fast flight the first chunk comes after 20 to 29 seconds, and came after 50.
  - A player may fly faster than their computer makes chunks. The game begins those next to them all the same, leaves each
    behind before it is done, and makes them to the end: after a minute of that the test rig took 81 seconds to leave the
    world. So once nothing within 2 chunks of a player has come for 2 seconds, who flies high over the land at 8 blocks a
    second or more, no more are begun for them (`world.gen.Outrun`). They see far land there in any case, and it comes
    quicker. As soon as they slow down or near land that was made before the chunks come again, and once a minute it is
    tried anew. Leaving the world takes 8 to 11 seconds, as after no flight at all.
  - While the game still lacks chunks in the player's view, but for its outermost two rings, Distant Horizons makes chunks for
    far land only on cores that are idle (`client.dh.FarPace`), as it did while the server was behind. Now that the server
    keeps up, they would have taken the computer from those the player stands on.
* **Quicker chunks near you** (0.50.6): the Deep Gardens' shapes, two fifths of what new land cost, made lighter and ahead
  of their chunks, with every block as it was.
  - **Ahead of their chunks.** The layer is cut in tiles of 8 by 8 chunks. The first chunk to come to its blocks made the
    tile, while the others stood waiting for it, each with one of the game's few threads for new chunks: 39 % of all their
    time on the test rig. Now a tile is begun as soon as the first of its chunks is, some eight chunks before its blocks are
    due, if a player's view will fill the land in (`world.gen.GardensSoon`, `world.terrain.GardensAhead`): those that chunks
    wait for first, then the nearest, one at a time for every three cores. A chunk whose tile is not there yet steps aside,
    and its thread takes the next chunk.
  - **64 blocks at a time.** A tile is cut from a window of 208 by 208 columns and 192 rows, 8 million blocks. Which of them
    are solid is kept as one bit a block, three numbers a column (`GardensBits`), and what the steps want to know of them
    (floors, rubble's slopes, room over a floor, what floats, what the light meets, where the walls are) they ask for 64
    rows at once. In the dressing every block that turns solid or open goes through `GardensDress.lay` or `take`, which
    keep the bits right; plants come last and are open air to all of it.
  - **A noise for a whole row or column.** `GardensRowNoise` works a noise out for a row of columns, `GardensColumnNoise` up
    one column. Each keeps the plain noise's own order of sums, so that every number is the same to its last bit: a block
    that rounded the other way would be another land. How far a noise can go at most (`GardensRock.N3_MAX`) tells where
    it needn't be asked at all.
  - **The vents' plans.** Which vents stand, and where, is worked out at single columns, 46,000 of them for a new place's
    first tile. Four in five are asked for one storey, and all six were worked out; now it is only the one
    (`GardensField.Pass.col`). Of the distance fields under them only the middle is worked out that is kept.
    `GardensStoreys` makes a storey in many short steps for the game's compiler: it compiles a long method late and throws
    all of it away whenever one of its rare branches is first taken, and single columns came slower the longer a game ran.
  - A tile with its plans costs 1.7 seconds of work on the test rig, and cost 3.4 (104 tiles in ten places). A minute and a
    half after a `/tp` to a place nobody has seen 116 chunks round the player are finished there, and were 20; after two
    minutes 195, and were 91. Where a minute's fast flight ends 45 are finished half a minute after the stop, and were 14.
  - A change here is checked by `GardensRowsTest` (rows, columns and single storeys against the plain ones),
    `GardensBitsTest`, `GardensMathTest`, `GardensAheadTest` (which tile is made when, and whom it tells) and
    `NoiseLayersTest.blueAndGardensUnchanged` (the layer's blocks).
* **Lighter plants and ground cover** (0.51.0): the steps that dress a new chunk's rock and lay its plants, with every block as
  it was. On the test rig a new chunk takes a sixth less of the chunk threads' time, 571 ms and not 683 (243 chunks in three
  lands, two runs of each version, old and new right after each other): the ground cover 52 ms and not 126, all the features
  71 and not 103. Distant Horizons' own far chunks take about a seventh less processor time (143 ms and not 171 in one land,
  80 and not 92 in another), so 14 to 21 % more of them come in a second.
  - **A section at a time.** A chunk keeps its blocks in sections of 4,096, each a short list of the kinds of block in it and
    a number for every block. The game asks for blocks one by one, each time through the chunk, the section and the list, and
    a deep world's chunk has 280,000. `world.gen.SectionReader` asks what each kind in the list is and unpacks the numbers
    all at once. New code that looks over a whole chunk should read it that way.
  - **The ground cover.** The game goes down each column twice, to find how thick the rock is and to lay grass, sand and the
    caves' own stones on it, and four tenths of that work was the asking. `world.gen.GroundCover` is the same way through the
    chunk over rows of small numbers: the surface rules are asked about the same blocks in the same order, with the same
    answers to what they ask, and what they give is laid the same. The badlands' pillars and the frozen oceans' icebergs stay
    the game's own. It leaves the game its way where another mod takes part in `SurfaceSystem` (one line in the log) and for
    an old world's chunks that are being deepened.
  - **How deep in the rock a block lies** (`Palette.Depth`) is asked only for the few walls of the frozen caves that ice and
    snow could lie on. It looks at five columns and the pack's own caves beside them, and it was asked for every block of the
    Root Vaults' rock and then mostly not used.
  - **Plants on every floor.** Immersive Weathering's moss, frost and icicles try some 400 columns a chunk for their first
    floor, their second and so on. `ColumnFloors` keeps sixteen blocks of a column as one number, and from one search to the
    next it reads only those sections again whose blocks have changed since.
  - **Steps for slabs** are found by whole rows (`SlabScan`), and Terrain Slabs is asked about a quarter of the places it was
    asked about. **Dead ends** of caves are found with a third of the work (`DeadEnds`): a walk through a cave stops once it has
    found more room than a dead end has. The **fireflies** and the **glowing gardens** read sections too.
  - **Biomes.** The rules of the upper caves' rock asked twice for the biome of every block; most sections hold one alone,
    and are asked once (`ChunkBiomes.ofSections`). The Wasteland's own biome is kept by column for each thread.
  - **Distances.** The plan of the Blue Reaches' caverns worked out how far every cell of a cavern's edge lies from a point,
    a hundred thousand times over, to take the least. It compares the squares now and works out the distance of the nearest
    alone. (`Math.hypot` and a square root differ in the last bit one time in nine, and a plan can hang on it: where one
    stands, don't put the other.)
  - **One look for what a thread keeps.** The shapes of the caves are worked out by column and kept for each thread in a
    `ThreadLocal`. Java keeps all of those in one table to a thread, and with the game's and the other mods' a hundred lie in
    it, so that many were found only after a walk along it: a twentieth of all the work of new land. `PerThread` finds them in
    one look. What is asked for at every block should be kept in one.
  - **Checking a change here:** on a server started with `-Desoterra_depths.dev.checkCover=true`, `devtools.SameCover` lays the
    ground cover of every new chunk both ways and compares block by block; the log counts the chunks. (0.51.0: 2,500 chunks
    in ten lands, the Nether and the End among them, and 2,650 of Distant Horizons' far chunks, none different.)
    `SectionReaderTest`, `ColumnFloorsTest`, `SlabScanTest`, `DeadEndsTest`, `PerThreadTest`, `ChunkBiomesTest`, `NetDarkTest` and
    `PaletteLooksTest` hold the rest against the plain way.
    Two builds' worlds as a whole can be compared too, but only if their chunks came in the same order, as sculk, dripstone
    and joined tunnels go by what the chunks beside them hold. `tools/perf/fixedorder` of the test rig makes them come one
    after the other, the same in every run. (0.51.0 against 0.50.9: 297 chunks in nine places, a jungle, the frozen Root
    Vaults, the Nether and the End among them: of 73 million blocks not one is different.)
* **Sounds** (0.20.9): each layer has an ambience of its own. In the mod's own upper caves, where the birds were, a soft
  far chorus of crickets sings (0.21.1; the client config can let it sing in the pack's caves too, wherever you are well
  underground), and now and then a cricket sings from the rock near you, going quiet when you come within a few blocks
  and starting again once you have passed. Leaving one of those caves, the crickets fade as you walk off, about half as
  loud ten blocks out and gone about twenty blocks out, and the crickets near you sing on behind you (0.37.0; before,
  they stopped within two seconds of the cave's edge). No water drips there since 0.38.3 (they were a soft plop from 0.31.9, a splash in
  0.31.2, and until then a ringing tone that rose as it went, the bird chirps heard there). The frozen Root Vaults and the Frost Fern
  Grotto are cold and still: a soft, steady hush of cold air in the background (0.38.3; until then a thin draft, brighter and about
  8 dB louder, gusting and with a whistle coming and going in it). The Deep Gardens are hushed, a faint draft and a far-off vent sighing now and then. The Basalt Galleries have a
  low, steady rumble of the deep rock, smooth, so the lava's warning rumbles still stand out. `cricketCaves` and
  `nearCrickets` in `esoterra_depths-client.toml` say where the crickets sing. 0.28.1 took out the live vents' hiss up
  close and the frozen caves' ice ticks heard everywhere in them. It took out the near crickets too, taken for the bird
  chirps, and 0.30.5 the bat roosts' chitter (a hanging colony squeaked as vanilla bats do instead); the chirps were
  the drips, so the near crickets sing again and the roosts chitter again (0.36.4). The Blue Reaches' drips echoing off far walls are splashes
  too since 0.31.2.
* **The lands on the surface** (0.49.2) have soft sounds of their own: wind in the grass, the leaves and the firs, crickets and frogs at
  night, the sea at its shores. See "What the lands sound like".
* **Lake ice** (0.28.1): over any frozen lake, river or sea, in the cold caves or under the sky, the ice talks. Standing
  on it, or up to three blocks over it, you hear it crack now and then a few blocks off (every 12 to 30 seconds), twice
  as often while you walk or run on it, and under you, deeper, when you drop onto it; every minute or two it sings
  somewhere far out across the lake, a long falling whistle and its echoes off the far shores. Since 0.38.3 both are
  softer (the cracks by about 8 dB, the song by 6) and less often than before, so they stay in the background. A frozen puddle stays still: it takes ten blocks of ice
  over water round you to make a lake. The sounds are dry and play on the blocks channel, set just over the ice, so
  Sound Physics gives a cave lake its echo and leaves one under the sky open.

## The land's biomes (biome overhaul)

Since 0.39.8 Esoterra: Depths is building its own biome overhaul, to replace William Wythers' Overhauled Overworld
(WWOO) one family of biomes at a time (Taran, 17 Dec 2026: "Can you help me plan out Esoterra's own biome overhaul to
replace William Wythers' Overhauled Overworld?"). The last family, the coasts and the water, was finished in 0.45.1, and
since 0.45.2 nothing in Depths needs WWOO ([WWOO leaves](#wwoo-leaves-0452)). Phase 1 was the groundwork: the world looked
as it did, WWOO or not.

* **Sub-biomes:** the datapack registry `esoterra_depths:sub_biome` (files
  `data/<namespace>/esoterra_depths/sub_biome/<name>.json`) names a biome that takes part of a parent biome's land:
  `{"biome": ..., "parent": ..., "kind": "part", "weight": 0.2}`. A `part` takes patches of the parent's land about 300
  to 800 blocks across (`weight` is its share); an `edge` a strip `width` [min, max] blocks wide along the parent's
  border with the biomes in `edge_with`; a `hidden` landscape is a rare ragged round place `size` [min, max] across,
  about one to each `spacing` blocks. `bands` keeps any of them to height bands, `within` lets one grow on other lands
  as well, `not_tags` keeps it out of some of the parent's biome tags (a tag, or a folder ending in `/`) and `inherit`
  (`features`, `carvers`, `spawns`; all if not given) says which of the parent's lists it takes, before its own. A
  sub-biome joins every biome tag its parent is in, so every mod's lists (structures, spawns, ores) follow it, and the
  chunk's biomes, structures, `/locate biome` and Distant Horizons all see it. Sub-biomes need the deep world and the
  setting `surface.subBiomes` (on by default in new chunks). Phase 2 adds 14 temperate entries and Phase 3
  adds 47 cold and mountain entries. A `band` rule selects an entire height band before hidden sites,
  edges, cave fields and ordinary patches are considered. Since 0.46.0 there are `zone`s as well, lands of their own that only
  the [layout](#which-land-lies-where-0460) places; `ground_of` names another biome whose ground one gets (a red cliff is a
  stony shore made of the badlands' clay), and `warmest` keeps a band out of warmer climates.
* **Height bands:** lowland, foothills, montane, alpine and snow, by the ground's height over the sea: edges at 40, 80,
  130 and 175 blocks in a temperate climate, 40 blocks lower or higher per unit of the climate's temperature parameter
  (about 20 lower in the snowy lands), each edge wandering 14 blocks up and down over about a hundred. Measured on
  Tectonic's land (`HeightBands.EDGES` says how). Sub-biomes (`bands`) and placed features (the placement
  `esoterra_depths:height_band` with `bands`) use them.
* **Shared biome tags:** `#esoterra_depths:family/<temperate|cold|mountains|dry|wet|coasts>` hold every vanilla surface
  biome in the family whose phase remakes it, and `#esoterra_depths:rock/<rock>` (granite, diorite, andesite,
  deepslate, blackstone, basalt, terracotta, stone) the lands with that rock near the ground, which the Upper Caves'
  walls take (`upper/host/<rock>` before 0.39.8); Esoterra: Core's tin and pegmatite follow `rock/granite`. Both are
  written by `tools/surface.py`.
* **No stone blobs or lava lakes:** vanilla's granite, diorite, andesite and dirt blobs, its lava lakes and its lava
  springs are set as WWOO set them (blobs and lakes off, lava springs 8 a chunk) from Depths' own files.
* **Trees:** the feature `esoterra_depths:tree` grows a tree from a trunk (leaning, bending, 1 to 3 wide), an optional
  fork, branches, a crown (round, cone, column, flat or weeping) and roots, with vanilla's tree decorators. Seven sample
  kinds, placed nowhere yet: `/place feature esoterra_depths:tree/<kind>` with `great_oak`, `leaning_birch`, `fir`,
  `windbent_pine`, `old_dark_oak`, `weeping_oak` or `poplar`.

### Phase 2: the temperate lands (0.39.9)

Plains, sunflower plains, forests, flower forests, birch forests (old growth too) and dark forests
(`#esoterra_depths:family/temperate`) are Esoterra's own now, WWOO or not. With the setting `surface.lands` (on):

* **WWOO stripped:** the biome modifier `esoterra_depths:strip_features` (file `temperate_strip.json`) takes every
  feature of the namespace `wythers` out of the family (its trees, bushes, flower patches, farms, roads, rock swaps,
  dripstone and the dark forest's underground trees) and vanilla's own trees, grass and flowers that the new lands
  replace. Ores, springs, geodes, mushrooms, sugar cane and pumpkins stay.
* **Looks:** `esoterra_depths:biome_looks` (files `temperate_looks*.json`) sets fresh cool greens for grass and leaves,
  vanilla's sky and fog, clear blue water (WWOO gave flower forests cyan water and dark forests murky green water and a
  grey sky) and, with `vanilla_sounds`, vanilla's quiet in place of WWOO's grey basalt-delta loop in dark forests.
* **Plants:** `esoterra_depths:land_features` (file `temperate_lands.json`) gives every land and sub-biome its own
  features in one list, each step in one master order (so the game's feature order never loops: a later phase adds its
  lands to the same kind of single file). New features: `leaf_litter` (Immersive Weathering's leaf piles under the
  crowns), `fallen_log`, `dead_wood` (snags and stumps, mossy, with bracket fungus), `boulder`, `root_knoll` (a low
  mound under an old oak with roots arching out of it), `karst_pavement`, `calcite_terraces` and `steep_ground` (bare
  stone and scree on steep slopes: diorite in the diorite lands, and in the granite lands grey stone with granite in
  patches some 20 blocks across, about a third of it); placements `near_water` (rivers, lakes) and `cave_field` (where
  the caves under it are). Diorite near the ground in its lands as WWOO had it, granite at half WWOO's count; no stone
  swaps anywhere else.
* **Trees** (`esoterra_depths:tree/<kind>`): oak, tall and great oaks (3 wide), old oaks with bracket fungus, with or
  without wisteria climbing them, birch and tall birch, dark and tall dark oaks, wisteria trees (purple, one in four
  white), small firs on the hills, and bushes. Tree decorators `bracket_fungus`, `hanging_blossoms` and
  `climbing_wisteria`.
* **New blocks:** wisteria leaves (purple and white, petals drifting down), wisteria blossoms (hang from wisteria
  leaves, climbable, like vines), bracket fungus (pale cream shelves on old trunks), pale glowcaps (soft light
  blue glow at night only, on the Deepwood's floor), clover (low patches like pink petals, white flower heads).
* **Birch leaves coloured by place:** `assets/esoterra_depths/leaf_tints.json` gives birch leaves a colour by biome
  (silver-green in Silverwood, pale in Pale Heath) and gold stands in Birch Glades (about one stand in five, ragged
  round patches about 30 blocks across).
* **Sub-biomes** (14): Oak Parkland (plains with great oaks), Boulder Downs (granite boulders), Pale Heath (diorite,
  azalea shrubs, white flowers), Old Oakwood (old oaks, fallen logs, snags, deep leaf litter), Fernwood Dells (ferns,
  moss, tall oaks), Birch Glades (open birch woods with clover and gold stands), Deepwood (tall dark oaks, glowcaps,
  huge brown mushrooms), Forest Edge, Birch Forest Edge and Dark Forest Edge (16 to 48 blocks where the woods meet open
  land or lighter woods: trees thin into bushes and tall grass), and three hidden landscapes: Silverwood (tall pale
  birches), Calcite Terraces (stepped calcite pools in meadows and flower forests) and Karst Fields (limestone pavement
  in plains and savannas).
* **Loam only under the crowns** (0.45.6): Immersive Weathering lays its dark loam over about half of every dark forest.
  Under the closed crowns that reads as forest soil, and it stays. On the Dark Forest Edge, which lies open, it was bare
  brown ground over more than half of the land, so `dark_edge_strip.json` takes it out there.
* **Tells over the caves** use `kind: "tell"` with `tell: {"field": "mouths"|"pits"|"halls", "min": ...}` to select the
  patches whose ground lies most over the caves' own field: Rootheave Wood grows where a patch's heart has the most Root
  Vault mouths under it (`min` 0.42 within 64 blocks: about one forest patch in five), and a hidden landscape with a
  tell moves its site to the strongest point of the field near it (Karst Fields sit on a sinkhole, `min` 0.62).
* **Hidden sites look for their land:** each cell tries up to eight spots for its site's middle (the first is where
  the one try was before), so a landscape of a rare land (meadows, flower forests) is found in most cells that hold a
  little of it.
* **Terraces need a slope** (0.45.6): `calcite_terraces` lays nothing where the ground falls less than three blocks over a
  disc, so a site on level ground was a meadow with no terraces in it (one of 18 in 24,000 blocks square on seed
  `8675309`). The land's `seat` now asks for a `rise`: at least 8 blocks between the lowest and highest ground of the
  site, looked at where `level` looks. A site that had it stays where it was.
* **Sub-biomes take their parent's climate** (`inherit` gains `climate`, in "all"), so rain and snow stop at no
  border; and a sub-biome with no rock of its own keeps its parent's for the caves' walls under it.
* **`/depths land find [radius] [step]`** (default 4000 and 16): each land's columns round you (sub-biomes and, since
  0.44.0, the plain biomes left between them), its nearest column and the middles of the 128-block cells it fills most (teleport targets well inside a patch). In `remix_land/`.

### The temperate lands' looks pass (0.40.0)

Taran, after Phase 2: "It doesn't look as good as WWOO. I think it's because the flowers and trees are distributed
uniformly and I'm used to seeing it with terrain slabs. Moss and azalea bushes look bad in a few places."

* **Groves, glades and drifts:** a placement `esoterra_depths:grove` (`salt` 8 to 31, `size` in blocks, `low`, `high`,
  optional `invert` and `floor`) keeps each try with a chance read off a world-seeded noise field: none below `low`,
  all above `high`, smooth between (`floor` the least it ever keeps). Every temperate tree, bush, flower, grass, boulder
  and moss placement reads one of five fields: the woods (56 blocks; the glades' 44), which kind of tree (96), the
  flower meadows (32) and the lush ground (24). Trees stand in groves with glades between them, plains oaks in copses,
  great oaks in loose groups, birches in patches among the oaks and firs in a few stands, bushes on the groves' fringes,
  flowers in drifts of one kind each (a few strays between), tall grass in swathes, boulders in clusters.
* **Bushes:** three kinds mixed (small round, wider mounds and crooked scrub trees) instead of one mound.
* **Pale Heath:** heather (low pink petal mats) instead of azalea shrubs. **Moss:** moss beds (moss carpet with ferns
  and grass, ragged edges) only in Fernwood Dells; no moss blocks on the other woods' floors, and less on fallen logs,
  snags, stumps and boulders (none on granite).
* **Leaf shades:** oak, dark oak and birch leaves in the temperate lands are drawn in a mix of greens, crown by crown
  (`leaf_tints.json` `shades`: the lands, `size` 8-block cells round jittered middles, `stand` 0.7 for whole stands
  leaning together over about 48 blocks, leans pushed toward their ends so most crowns read clearly lighter or deeper,
  brightness up to 28% either way, the lighter fresher and the deeper bluer, up to about a fourteenth of the colour
  wheel; 22% was too faint to see in the game). Client setting `lands.leafShades` (on).
* **Grass:** about twice 0.39.9's grass patches (ten a chunk in the open lands, nine on the woods' floors), thinner where
  the lush field runs low; WWOO's woods have some twenty vanilla patches a chunk.
* **Pale Heath's stones** in outcrop fields with open heath between (three a chunk where the kind field runs highest).

### Tree shapes and woodland edges (0.40.1)

* **Living wood.** A branch turns one block at a time so its logs meet face to face. Twigs can only grow from a
  joint the branch reached. A trunk blocked below its fork gives up before any logs are placed. The optional
  `bark` provider uses vanilla all-sided wood where a bend or a root would show a cut end. The straight runs still
  give ordinary logs. Fallen logs and stumps keep their cut ends. Bushes check that a sapling could grow at their
  foot before they place dirt, so a shrub cannot take root on another tree's crown.
* **Crowns.** Branches turn by the golden angle and grow out from the side of a fork facing the light. Leaves fan
  out along the branch, rising on birches and spreading in shallow layers on wisteria. Firs carry needles over the
  lower branches and finish each skirt at full width. In 150 flat-ground plans for each of the 19 earlier tree
  kinds, the average tree used 70 logs and 469 leaves, up from 58 logs and down from 524 leaves in 0.40.0.
* **Elder oaks.** Oak Parkland and Old Oakwood can grow a three-block-wide oak about 42 to 44 blocks tall on level
  ground. One main stem leaves room for five boughs within the 256-log limit. Roots take the remaining space.
  `esoterra_depths:landmark` chooses one candidate chunk inside the middle half of each 16 by 16 chunk square.
  Its single attempt still needs the right biome, lowland or foothill heights, and soil under the full 3 by 3 foot.
  Try `/place feature esoterra_depths:tree/elder_oak` on open grass to see one.
* **Forest edges.** `esoterra_depths:edge_depth` measures distance into each of the three edges as a fraction of
  its local width. Tall grass favours the open end, shrubs the middle and trees the inner end. The grove fields
  still break up the growth along the edge. The existing 16 to 48 block widths and the biome map stay the same.
* **Flower drifts.** A patch picks a species once. `esoterra_depths:drift` places four to eight small clumps along a
  loose curve, sampling the ground under each. A clump more than four blocks above or below the centre is skipped.
  The inner vanilla flower feature still supplies individual plants for bone meal.

To walk the changes, use fresh terrain. On test seed `52493` with Tectonic 3.0.17, the elder by the water in
Old Oakwood stood at `2889 71 -1896`. The meadow meets Forest Edge near `-1088 896` (X Z), with Birch Glades near
`-3712 -1280` and the flower forest near `5760 -1792`. Other biome packs and terrain settings can move these sites.

### Wisteria in bloom (0.40.2)

* **Shape.** The `cascade` crown winds its main stem across the direction it leans. A long low arm reaches the
  other way. Each bough carries its own domed cluster of leaves with a scalloped rim. The purple and white trees
  use the same form and the same acacia wood. The existing colour mix, locations and chances for bees still apply.
* **Flowers.** With `clustered` enabled, `hanging_blossoms` starts a spray at an exposed edge. Nearby leaves can
  carry shorter strands. Each strand stops above obstacles. Wisteria climbing an old oak keeps its own placement
  rules. It shares the new leaf and flower models, including the short sprays around the corners of the leaves.
* **Existing worlds.** Existing trees get the new textures and models. The new shape grows in fresh chunks.
  To try both on clear grass, use `/place feature esoterra_depths:tree/wisteria` and
  `/place feature esoterra_depths:tree/white_wisteria` at separate sites.

### From the woods to the Upper Caves (0.40.3)

* **Rootheave Wood.** A knoll checks the old oak's full 3 by 3 footing before raising the soil. The crest
  levels out and the sides blend into the slope. Each root starts at the trunk, follows the mound and
  arches to a patch of soil within three blocks of the original ground height. A blocked arch or one that
  would end over water is skipped. A tree that fails to grow leaves a grassy hill.
* **Karst Fields.** Broader green patches break up the limestone. The cliffs and scree use the same pale
  stone as the pavement, with calcite where Create is absent. Ferns grow on moss at the foot of the cracks.
  A crack stops where cutting it would break through a cave roof or displace water, ore or a structure.
* **Plants on slopes.** Another chunk can grow a tall plant across the boundary before the local ground
  features run. After changing the ground, the features check both halves and remove any unsupported plant.
* **Old woods.** The cream-edged bracket fungus spreads in a fan, with a matching outline you can stand on.
  In Deepwood, three small caps of different heights share a patch. They keep the same position and lean
  as the pale blue spots and rims light up at night. The lighting level and the rate of growth are unchanged.

In an existing world the new models apply immediately. Visit new chunks for terrain changes.

#### A walk through the temperate lands

These views use a fresh overworld on seed `52493` with Forge 1.20.1, Tectonic 3.0.17 and Immersive
Weathering 2.0.5. The survey used vanilla lighting, without Terrain Slabs, WWOO or Create. Biome packs and
terrain settings can move the sites. In spectator mode, put `/tp @s` before the five numbers to visit a
view. Some cameras are high above the ground.

| Place | X Y Z yaw pitch | What to look for |
| --- | --- | --- |
| Oak Parkland | `-526.5 98 633.5 90 -9` | An oak above low scrub and open grass |
| Boulder Downs | `-2773.5 137 -2739.5 45 30` | Patches of granite across the grey crag |
| Pale Heath | `-1436.5 88 1077.5 150 8` | Low pink heather and white flowers |
| Old Oakwood | `2912.5 81 -1943.5 15 9` | Bracket fungus along the trunk by the river |
| Fernwood Dells | `2688.5 70 192.5 148 4` | A fallen log and ferns beside the meadow |
| Rootheave Wood | `-1364.5 85 1420.5 38 5` | The oak rooted into the bank |
| Root Vaults | `-1363.5 66 1472.5 45 -11` | A shaft below the wood, with hanging berries |
| Birch Glades | `-588.5 115 3847.5 -164 1` | Gold crowns among green ones |
| Deepwood | `-3711.5 118 -1023.5 -23 3` | Shelves on the left, glowcaps ahead |
| Silverwood | `4318.5 70 -670.5 150 -8` | Pale birches and sage grass |
| Calcite Terraces | `-771.5 146 -5340.5 30 16` | Stepped pools framed by wisteria |
| Karst Fields | `-1591.5 83 1231.5 120 37` | The pale lip of a sinkhole |
| Sinkhole | `-1598.5 48 1222.5 45 -9` | The pool and vines below the same opening |
| Forest Edge | `-1068.5 122 866.5 36 14` | Flowers and grass grading into woods |
| Birch Forest Edge | `-511.5 128 3840.5 22 30` | Single birches along the skyline |
| Dark Forest Edge | `-3647.5 140 -1023.5 22 30` | Open grass between dark oak and snowy spruce |

For later landscapes, look across a valley first, then walk underneath the canopy. A group of gold
birches is a landmark from the opposite slope. Up close, gaps between the wisteria sprays keep the view
through to the pools. In the Karst Fields the old expanse of white hid the shape of the ground. Groups
of grass blocks break up the white from a distance, while the ferns mark individual cracks at walking height.

### Phase 3 · Cold lands and mountains (0.41.0–0.41.1)

The cold and mountain families cover 16 parent biomes. Phase 3 adds 11 landscape designs, four
hidden landscapes, a tundra edge and a snow line. The registry has 47 entries for these families
because several designs occur in more than one parent. Each entry can keep the right wildlife,
music, ore tags and weather for that parent. The snow caps supply their own freezing climate.

`surface.subBiomes` controls subdivision of the land. `surface.lands` controls the replacement
features and colours. Generate fresh chunks to see the changes. The old and new terrain can meet
at a visible seam. The definitions live in `tools/surface_cold.py`. The file named
`temperate_lands.json` now holds the ordered features for all three families. Adding shared vegetation
through separate Forge modifiers can put the same plants on opposite sides of another mod’s
features and prevent the world from loading. `tools/check_data.py` checks both ordering and ownership.

#### Trees and open ground

* **Fir Highlands** grow on taiga and grove slopes in the foothills and montane band. Narrow, six-tiered
  firs grow in stands, with shorter spruce along the fringes. The grove keeps its snow. Spruce needles
  take a blue-green tint here. The `spruce` entry in `leaf_tints.json` colours them by biome, with half
  the usual variation between crowns. Unlisted biomes keep vanilla spruce green.
* **Ancient Spruce Stands** grow in both old-growth taigas up to the montane band. The oldest trees have
  two-by-two trunks, flared roots and long, drooping boughs. Young spruce, moss beds and ferns break up
  the open floor. On level test ground the giants reached 40 blocks, with a mean of 203 logs in 150 trees.
* **Windbent Pines** grow in the montane band of meadows and snowy slopes. The `swept` crown turns with
  a prevailing wind set by the world seed. The direction changes smoothly across a ridge. Each trunk
  bends towards the top and its branches fan out on the downwind side. Solid snow can hold a tree's
  foot, but powder snow cannot.
* **Spruce Bogs** occupy lower taiga. Short spruce and fern beds grow around shallow clay and mud
  pools, with moss concentrated along the waterline.
* **Pale Tundra** opens snowy plains into drifts, sage grass, low spruce and small lichen-covered
  boulders. **Tundra Edge** lets scattered trees return over the last 24 to 56 blocks near woodland.
* **Frost Woods** grow in snowy taiga where the underground hall field is strong. Hoarfrost coats
  exposed leaf sides and undersides right out to the tips. Snow stays on top of the crowns.

#### Above the woods

* **Tarn Basins** break mountain meadows into flowered shelves and clear alpine pools. The wettest
  patches have the largest basins. A pool checks its entire bed and banks before cutting the ground.
* **Scree Slopes** occur on snowy slopes and the three peak types. The local fall line guides the
  patches of loose gravel and cobble. Grass survives on quieter ground between them.
* **Granite Uplands** bring warm tors and boulders into windswept hills. **Andesite Highlands** on
  jagged and stony peaks keep grey ridges with small meadows in the hollows. **Deepslate Crags**
  in windswept forests and gravelly hills have broken dark fins and pockets of windbent pine.
* The upper snow band takes precedence over other landscapes. Its boundary follows the ground,
  local temperature and seed. The tree line is lower, at the top of the montane band. Exposed
  slopes carry rock and packed ice beneath the snow, with thicker drifts on the summits.

#### Four hidden landscapes

| Landscape | Where to look | What to look for |
| --- | --- | --- |
| Steam Springs | Taigas, snowy slopes and cherry groves | Blue pools with living gold and amber mats, white calcite rims and steam vents. Water stays liquid over a mat up to four blocks below it. On a hillside, where no wide pool finds its footing, the pools are small (0.45.6). In a cherry grove a few cherries stand between them (0.45.6, `land/pool_cherries`). |
| Frostglass Fields | Snowy plains and ice spikes | Frozen ponds, broken blue ice rims and a strong underground hall field. |
| Basalt Columns | Windswept hills and stony peaks | Groups of dark pillars over cooled flows. Steam rises through cracks in the solid rock. |
| Stone Forest | Windswept forests | Tall grey spires with moss and ferns on their ledges and spruce between them. |

Frost Woods and Frostglass Fields are clues to the Frost Fern Grotto. They use the same field
as the cave generator, so a search below them is more promising than a random dig. Cave depth,
river clearance and den entrances can still rule out a particular spot. Cold rifts also use the
grotto climate and decoration. Their ledges and channel follow the original rift shape.

#### Camera route

Use a fresh overworld with seed `-7882295043318416185`, Minecraft 1.20.1, Tectonic 3.0.17 and
Immersive Weathering 2.0.5. These are spectator positions with a 64° field of view unless marked.
The survey used vanilla lighting, without shaders, WWOO or Terrain Slabs. Use night vision for the
underground views. Changing the terrain pack or exploring previously generated chunks can move the sites.

| View | Spectator command |
| --- | --- |
| Snowy Fir Highlands from the scree (59°) | `/tp @s -10.5 150 -683.5 112 -13` |
| Ancient Spruce Stands | `/tp @s -1087.5 151 -1087.5 166 -16` |
| Windbent Pines | `/tp @s -431.5 151 -239.5 138 10` |
| Spruce Bogs | `/tp @s -287.5 124 -1103.5 -45 31` |
| Pale Tundra and Tundra Edge | `/tp @s -287.5 134 0.5 62 17` |
| Frost Woods | `/tp @s 1056.5 124 -7247.5 5 21` |
| Tarn Basins | `/tp @s -2207.5 158 816.5 -139 28` |
| Scree Slopes | `/tp @s -287.5 153 -287.5 110 26` |
| Granite Uplands | `/tp @s -3359.5 96 2496.5 -95 11` |
| Andesite Highlands | `/tp @s -479.5 203 -479.5 -121 20` |
| Deepslate Crags | `/tp @s -47.5 99 -2543.5 -76 2` |
| Snowbound summit | `/tp @s -383.5 232 -575.5 -132 -4` |
| Steam Springs | `/tp @s -723.5 137 -1490.5 -113 34` |
| Warm spring bank | `/tp @s -707.5 120 -1500.5 -125 8` |
| Frostglass Fields | `/tp @s -431.5 102 -2255.5 15 30` |
| Basalt Columns | `/tp @s 5692.5 199 -7489.5 -48 16` |
| Stone Forest | `/tp @s 20802.5 170 2387.5 -81 25` |
| At the foot of the spires | `/tp @s 20802.5 145 2387.5 -118 -14` |
| Frost Fern Grotto under Frostglass Fields | `/tp @s -451.5 -25 -2195.5 -46 0` |
| Cold rift under Pale Tundra | `/tp @s -247.5 -50 -63.5 -115 3` |

#### Design checks for later families

* **Read the silhouette twice.** Look at a ridge from above, then walk beneath it. Flat tops made
  the early crags look like towers. A common slope with a broken shoulder connected them to the hill.
  The straight joints make a useful contrast in the basalt fields.
* **Keep open space between features.** A single white blanket hid the alpine hollows. Patches of
  snow and exposed rock bring the contours back. A similar gap between frozen ponds leaves a route
  through the spires. In the old spruce stands, open ground beneath the boughs shows the trunk height.
* **Use colour to locate something.** Continuous yellow-green moss made the first bogs look flat.
  Concentrating moss at the pools points to the water. In a spring, the amber band marks the shallow
  rim. In a rift, a ribbon of blue ice leads into the dark stone.
* **Check physical joins close up.** A thin summit coating left brown strips visible in steep cuts.
  Follow the stone down the face, and check a pool from its lower bank for exposed water.
  Keep the seed, viewpoint and lens fixed while judging each change.

### Phase 4 · Dry lands (0.42.0, revised in 0.42.1)

The dry family is seven parent biomes: the desert, the savanna, the savanna plateau, the windswept savanna and the
three badlands. Phase 4 adds five sub-biomes and three hidden landscapes, and gives the parents themselves groves and
drifts in place of WWOO's and vanilla's even scatter. `surface.subBiomes` and `surface.lands` switch them, as for the
other families. The definitions live in `tools/surface_dry.py`; the ordered features of all four families are still
the one file `temperate_lands.json`.

#### The ground comes first

A dry land is mostly its ground, so one feature shapes it before anything grows: `esoterra_depths:dry_ground`
(`DryGroundFeature`), one run a chunk at the local modifications step. Every shape is worked out from the world's seed
and the column alone, so it runs on over chunk borders whichever chunk is made first. Where a dune stops short of a pit
or a cliff's foot it goes by the ground next door as it lay before that chunk's own dunes (0.50.7); until then such a dune
ended in a straight line at the chunk's edge if the chunk beside it was made first.

* **Dune Sea** (desert). Tectonic has no dunes, so they are sand raised on the desert's own floor (`DuneField`): long
  winding crests about 64 blocks apart lying across the world's wind, the same wind the windbent trees lean with. Each
  has a long gentle back and a short steep slip face. Crests rise and fall along their length, typically 10 blocks and
  up to about 17 on this pack (24 at the very most). Small dunes a block or two high cross the troughs in stretches.
  The dunes fade out over the last blocks before the Dune Sea's border, stand back from pits and water so nothing
  spills in, and lie low round a village or temple. Down a hillside they go on whole, and from a cliff's edge they climb
  back in a slope (`DuneField.beside`, 0.50.8); until then any place five blocks lower held them down, and a desert that
  slopes had trenches in its dunes, up to six blocks deep, all along the slope. Nothing grows on them. (A temple learns its
  height only once it is built. Until 0.49.5 the chunks made before that took one on high ground for something deep in the
  rock and raised their dunes in full, up to a sheer wall of sand right through it; `Shelter.room`, `KeepOff.heightLater`.)
* **Rocky Desert** (desert). Plates of stone lie flush in the sand: sandstone, smooth sandstone and pale patches of
  limestone (Create's, or calcite without Create), with joints of open sand between them and a little grit along some
  plates' rims. Benches of sandstone stand one to four blocks over the plain, capped with the pale stone more often
  than the level ground is. Low olive scrub, cacti in stands and dead bushes in drifts.
* **Salt Flats** (hidden, desert). The site is made level at the middle height of its own ground, never under the
  sea's level. White salt crust lies over it, heaved up a block along the seams of plates some thirty blocks across.
  Shallow pools of pale blue brine lie flush with the crust on beds of smooth salt pan, in many sizes. Some pools, in
  some parts of a flat only, are ringed yellow and then orange. Toward the rim the crust breaks up into the sand. A
  few dark rocks stand out of it. Ground within 3 blocks of the floor comes right to it, and from there to 12 blocks
  the ground climbs evenly back to its own height (`LevelGround`, 0.45.4), so a flat ends in a slope and cuts no wall.
* **Oasis** (hidden, desert). A basin a block lower than the desert round it, with a pool at its heart up to three
  blocks deep on clay and sand, cattails in its shallows, lily pads on the deeper water, turf out to about three quarters
  of the site and tufts of oasis grass beyond. Sandy inlets interrupt the turf and the cattails. Low fan palms and
  dune lilies grow among the taller date palms. Their crowns have an upright centre, arching blades and smaller
  fans between them. The site follows the pits' own field, so an oasis hollow lies below it.
* **Level ground** (0.45.4). A site of either is taken only where the pack's own ground lies near one height all over it:
  within 15 blocks for the Salt Flats and 9 for an Oasis (`level` in the `seat` of its sub-biome file, looked at in the
  middle and on three rings). A cell looks at up to 400 places for a Salt Flat. An Oasis stays over a pit of the caves'
  field: it takes the strongest one near each of its tries that lies under level ground. In 24,000 blocks square (seed
  8675309) that leaves about as many as before, on far flatter ground: 21 Salt Flats with a median rise of 9 blocks (it was 24
  with 27), and 45 Oases with 2 (it was 44 with 7). A site that was level enough stays where it was.
* **Lone Monoliths** (hidden, badlands). One whaleback of red sandstone (`MonolithShape`), 60 to 140 blocks long,
  25 to 75 wide and 16 to 46 high: a blunt head, a long tail, one flank broader than the other, steep flanks under a
  broad back that swells and sags and is nowhere level, ribs and gullies down its flanks and tilted strata banding
  its faces. Thin ochre seams follow the top of some red beds and fade along the face. Up to three smaller domes
  stand beside it, and red sand lies blown against its foot. A site is chosen by
  its land alone and badlands are seldom level, so the rock looks for ground that rises and falls no more than 9
  blocks under its foot: at the site's middle, then on three rings of places out to half the site's radius. It takes
  the largest of three sizes that fits there with its whole foot inside its own landscape. A site that is all
  hillside, or too small, has no rock: on a slope it stood over the low side as a tower.

#### How the wind lays the sand (0.50.8)

The cities of Esoterra: Spires lie buried in dunes that climb an eighth of a block at a time, and in the badlands in red sand,
while the land round them went up in steps of a whole block and was bare clay. Taran asked for the land to match the cities
and not the other way round (31 Dec 2026: "It might have been better to change the terrain generation to match the cities
instead").

* **Sand in slopes**, in the desert's lands, the thorn scrub and the badlands. The wind has filled every step: from the foot of
  one ledge to the next the sand climbs in layers of an eighth of a block, over at most 8 blocks (`BlownSand.lean`). The Dune
  Sea's crests go up and down the same way.
* **Red sand over the badlands.** Sheets of it lie on the bare clay in long tongues down the wind (`BlownSand.sheet`), thin on
  the flats, deeper in the hollows and under the cliffs, with nothing on crests and brinks (`BlownSand.hollow`). They cover
  about a fifth of level rock and four fifths of the hollows (`BlownSandTest`), in all 36 % of the land round a lone monolith
  (seed 8675309, 6450 -2820), so the red rock stays what one sees. They thin out over the last blocks before another land, and
  Distant Horizons' first rough land has them too (`LaysGround`).
* **Close to a buried city** the sheets run together: all but closed for the first 30 blocks, then less and less until 90
  blocks from its walls (`BlownSand.round`).
* **How it is made.** `esoterra_depths:blown_sand` runs once a chunk after the land's other ground is laid, and goes by how the
  land lay before any of it (`LandBlocks.before`), so slopes run on over chunk borders whichever chunk is made first. A
  chunk's own heightmap counts whatever was laid on it since, so how its land lay is kept apart (`LandBefore`): in memory for
  the last 8,192 chunks, and in the file of a chunk that sand was heaped up in. It leaves
  alone what a structure stands on, and any column whose ground was moved since: a pool, a bench, a gully. It lays whole blocks
  of sand at once. Nothing takes root in a thin layer, though, so what is left over is only noted for the chunk (`FineSand`),
  the dunes' own as well, and `esoterra_depths:fine_sand` lays it at the very last step, when everything has grown and been
  built: on open sand or clay alone, and in the place of a half block of Terrain Slabs where one lies there. A plant that would
  stand half a block or more under the sand round it gets a block of sand under it instead of a hole, and a cactus already
  where two layers would lie, for it breaks where anything firm lies against it (beside one there is one layer at most).
* **The layers are Immersive Weathering's** (`sand_layer_block`, `red_sand_layer_block`), found by name. Without that mod the
  desert keeps its steps, and red sand lies in whole blocks where it would be most of one deep.

#### The savannas

* **Baobab Woodland** (savanna, foothills and up). Baobabs of grey acacia wood stand well apart over the grass: a
  bottle trunk four or five blocks through that draws in at the shoulders, with rising boughs that splay out under
  thin flat pads of leaves. One giant stands to about every 190 blocks of woodland. A few umbrella acacias grow where
  the baobabs thin out. Much savanna lies on hillsides, so a broad trunk takes root on uneven ground: each column of
  its foot stands on its own ground, up to three blocks under the trunk's foot and two over it, and takes the place of
  any slab Terrain Slabs laid on a step there (`TreePlan`, `Space.gives`). Without that, three baobabs in four found
  no footing on a slope. (Since 0.46.2 a few baobabs and pools stand past the woodland's and the wetland's borders; see
  [One savanna, one swamp](#one-savanna-one-swamp-0462).)
* **Savanna Wetland** (savanna, lowland and foothills). Wet patches some 90 blocks across with dry grass between.
  `esoterra_depths:waterhole` digs shallow pools on mud and clay, wide in a patch's heart and small toward its edge,
  each flush with the ground on its low side. Much savanna lies on hillsides, so a pool takes the level part of its
  footprint (`ContourPool`): the bench that lies within a block or two of one height. Its high side is dug that far
  into the hill and cut back a step at a time, and its low edge follows the ground's own contour, so a hillside holds
  pools one above another like the steps of a terrace. No column of water has lower ground beside it, not even at a
  corner. A lower pool stops cutting its outer steps at the waterline of any higher pool beside it, including
  waterlogged cattail beds. A smaller pool can fit where a wide one fails, even with terrain slabs on the steps.
  Tall cattails stand in groups across the waterline. Low sedge, bluets and daisies leave gaps along the banks (until
  0.46.2 blue orchids too, the swamps' flower). Rafts of dead reed float on the water.
* **High Steppe** (savanna plateau). Short grass, a shade cooler than the plain's (spring green until 0.46.2), windbent acacias with their pads all to one side
  and small drifts of bluets, daisies, alliums and cornflowers.
* The parents keep their names. Savanna: umbrella acacias in loose groves with wide grass between, scrub on the
  fringes, a few termite mounds of packed mud. Badlands: red boulders in fields, cacti in stands, loose flint on the
  ground (Esoterra: Core's block, the flint card's first option). Wooded badlands: short crooked oaks. The surface
  rules lay soil there over y 97 only, and four tenths of these lands lie lower in the pack, bare red sand without a
  tree. Since 0.45.4 grass and coarse dirt lie under the oaks' groves there too.

#### New blocks

Salt crust, salt pan, yellow salt crust and orange salt crust are brittle as calcite and can be dug by hand or
pickaxe. The pools have sedge, tall sedge, cattails and floating reed mats. The palms use jungle wood and
the baobabs use acacia.

#### Surface colour (0.42.1)

The same grass texture darkens each biome's tint. Muted greens lost much of their colour on the shaded sides of
hills. The revised palettes use stronger greens in grass and leaves, from the warmer savannas to the cooler high
woods. The golden birch stands, snow, sky, water and fog keep their previous colours.

The `dry` section in `assets/esoterra_depths/leaf_tints.json` varies acacia and jungle leaves in dry biomes. Its
12-block patches and lower strength keep the wide crowns together. The `shades` section now includes the oaks of
the wooded badlands. Both follow the client setting `lands.leafShades`. The tint changes apply to existing terrain
when a world is reopened. New tree shapes, planting and ground features appear in newly generated chunks.

#### Two rules for a pack's own features

* `parent_ground` in a sub-biome's file. A pack's surface rules name biomes one by one, so a sub-biome is unknown land
  to them and gets grass on dirt. With `"parent_ground": true` the rules are handed the parent instead
  (`SurfaceSystemMixin`): the Dune Sea is desert sand, the Lone Monoliths badlands terracotta. The temperate and cold
  sub-biomes leave it off.
* The biome tag `esoterra_depths:keeps_to_itself` (the Dune Sea, the Salt Flats, the Oasis, and since then the wet
  lands, the jungles and the coasts). The game runs a feature in every chunk that has its biome within a chunk, and only a
  feature's own biome filter keeps it inside. Some mods leave the filter off where they want a biome to spill over, as
  WWOO did with its riverside oaks, which stood all over an Oasis beside a river. In a tagged land every feature is held
  to the rule its filter would have given it (`OwnLands`, `PlacedFeatureMixin`). Only the spot a feature starts from is
  checked.

A few more things worth knowing:

* The three hidden landscapes stay wild. Their `not_tags` name `minecraft:has_structure/` and
  `esoterra_depths:has_structure/`, so no village, temple or ruin town starts inside one. A ruin is planned from the
  pack's ground, before the ground is shaped: it would stand buried in a monolith or hang over a levelled salt flat.
  (The temperate and cold hidden landscapes keep only vanilla's structures out.)
* A biome's border is fuzzy block by block in all three directions, so the top of a raised dune can read as the biome
  next door: check a column's foot.
* Immersive Weathering's dry lake beds (`dry_lakebed`, `dry_lakebed_large`) turn the water of a desert or badlands into
  earthen clay. On the seas and rivers the pack has there they made dark red rafts, over three quarters of the water in
  one river, so since 0.45.6 they are stripped from every dry land (`dry_strip.json`), not only from the Oasis and the
  Salt Flats.
* Its sheets of earthen clay and sandy dirt replace a savanna's grass over wide stretches, and its dune grass patches
  are rounds of yellow sand with dead bushes. All three are stripped from every savanna (`dry_grass_strip.json`). Until
  0.46.2 they were left in the plain ones, where eight columns in ten were clay or sandy dirt, in sheets that stopped dead
  at the next part's border.
* Terrain Slabs lays a slab on the low side of every step of a slope, about a fifth of a hillside's columns. A slab is
  neither air nor ground, so a feature that needs ground over several columns fails on it unless it treats a laid
  slab as open (`TerrainSlabsCompat.washable`).
* `Perlin.noise2` is exactly zero along whole edges of its lattice, because its gradients include the four that lie
  along the axes. A shape drawn where the field is near zero (a joint, a seam, a crack) then runs ruler straight
  along x or z for a whole cell. The pavement's joints and the salt ridges use a slice of the 3D field instead
  (`noise3(x, 0, z)`), which has no such lines.
* The pack's deserts are nearly flat, and their one-block steps run straight for a long way. With Terrain Slabs on
  them they read as drawn lines from above. They are the pack's ground, not the pavement's.
* The pack's savannas are hillsides as often as plains. Of seven Savanna Wetlands looked at on the test seed three
  lie on gentle ground (a block of fall in eight or less), three on hillsides that fall a block in every three to
  five, and one mostly under shallow sea. A sub-biome is chosen by its parent and its height band, never by how level
  the ground is, so whatever is made for level ground has to stand on a slope as well: a pool takes the level bench
  of its footprint, and a broad trunk stands each column of its foot on its own ground.

#### Camera route

Seed `8675309` with the pack (Tectonic, Terrain Slabs, WWOO), shaders off. The far places take a few minutes to load.

| View | Spectator command |
|---|---|
| Dune Sea by the beach | `/tp @s -570.5 115 -1000.5 180 32` |
| On the dunes | `/tp @s -570.5 84 -1035.5 180 12` |
| A wide Dune Sea | `/tp @s -2912.5 175 4340.5 180 38` |
| Rocky Desert | `/tp @s -520.5 104 -1140.5 180 38` |
| On the pavement | `/tp @s -520.5 70 -1170.5 180 6` |
| Oasis beside a Salt Flat (0.45.4) | `/tp @s -492.5 87 -1172.5 180 26` |
| An Oasis pool and the pit down to its hollow (0.45.4) | `/tp @s -474.5 75 -1212.5 120 35` |
| Salt Flats (0.45.4) | `/tp @s -502.5 103 -1080.5 180 30` |
| Salt Flats by the sea (0.45.4) | `/tp @s -394.5 101 -1376.5 180 30` |
| Lone Monolith from above | `/tp @s 6449.5 215 -2740.5 180 35` |
| Lone Monolith from the east | `/tp @s 6560.5 190 -2838.5 90 28` |
| At the Monolith's foot | `/tp @s 6449.5 134.5 -2780.5 180 -28` |
| Baobab Woodland, a giant among the baobabs | `/tp @s -2785.5 137 2078.5 180 -8` |
| Through the woodland | `/tp @s -2812.5 141 2064.5 -116 0` |
| A baobab and a termite mound | `/tp @s -2890.5 141 2044.5 152 0` |
| Baobabs on a hillside | `/tp @s 190.5 170 -1740.5 -90 24` |
| Savanna Wetland on a plateau | `/tp @s -2825.5 180 2030.5 180 38` |
| At a cattail pool | `/tp @s -2826.5 147 1998.5 180 8` |
| Wetland pools by the sea | `/tp @s 436.5 112 -1440.5 180 32` |
| Pools on a hillside's benches | `/tp @s 438.5 76 -1546.5 90 12` |
| High Steppe from above | `/tp @s 41.5 168 -1440.5 180 26` |
| In the steppe's grass | `/tp @s 41.5 138 -1497.5 180 4` |

#### Visual checks for 0.42.1

Use the same seed at noon and FOV 64. These checks used fresh terrain with Tectonic 3.0.17 and Immersive
Weathering 2.0.5, without shaders, WWOO, Terrain Slabs, Create or Esoterra Core.

| Spectator command | What to look for |
|---|---|
| `/tp @s 41.5 138 -1497.5 180 4` | Grass stays distinct from the grey boulder, even in the shade of the steps. |
| `/tp @s 576.5 165 768.5 53 24` | The pale birches and pink flowers stand out from the green heath. |
| `/tp @s 201.5 138 -1740.5 51 5` | The baobab's broad foot sits on the slope. The trunk narrows just under the fork. |
| `/tp @s -440.5 86 -1222.5 90 20` | Sand runs between the palms to the water. Tufts of oasis grass cross the edge of the turf. |
| `/tp @s 438.5 76 -1546.5 90 12` | Look for gaps in the cattails, low flowers and a clear waterline between each pair of terraces. |
| `/tp @s -430.5 96 -1136.5 90 22` | White salt frames the mineral colours round the brine. Keep large stretches of crust clear. |

### Phase 5 · Wet and tropical lands (0.43.0–0.44.2)

Cypress Swamp and Reed Marsh are the first two new landscapes in this family, and the
[jungle lands](#the-jungle-lands-0440) add three more, and the
[fens and mushroom lands](#the-fens-the-open-swamp-and-the-mushroom-lands-0441) two. All of them keep their
parent biome's climate, music, spawning and carving. The changes to terrain and vegetation apply to new chunks. The plant artwork
also updates in existing worlds.

| Landscape | Where to look | What changes |
|---|---|---|
| Mangrove Swamp | `minecraft:mangrove_swamp` | Raised root arches, tall groves and a lower fringe around still, dark channels (blue until 0.46.2). The original biome ID stays in place. |
| Cypress Swamp | `esoterra_depths:cypress_swamp` in swamp | Deep woods standing in black water: winding cypresses that close overhead, mossy trunks, hanging moss on some of them, knees and ferns in the mud, mist on the water. |
| Reed Marsh | `esoterra_depths:reed_marsh` in swamp | Small clearings of cattail beds, channels and pools that follow the ground up a slope. A crooked cypress or a willow stands out in it here and there (0.46.2). |
| Swamp | `minecraft:swamp`, what is left beside the two above | The light, open one (0.44.1): low green isles in still water, wide mossy oaks, lilies and cattails, a few cypresses and willows from next door (0.46.2). |
| Mistfens | `esoterra_depths:mistfens` in swamp and mangrove swamp | Rare. Ribbons of wet ground between dark still pools, weeping willows, drowned snags and white cottongrass, under mist all day; fireflies at night. |
| Mushroom Fields | `minecraft:mushroom_fields` | Groves of tall brown parasols and stands of red domes and bells, small ones in drifts at their feet. |
| Glowcap Isles | `esoterra_depths:glowcap_isles` in mushroom fields | Round isles in a lagoon under giant light blue glowcaps that light up at dusk. |
| Jungle, Sparse Jungle, Bamboo Jungle | the vanilla biomes | Redrawn without WWOO in vanilla's own jungle wood: kapoks on buttresses, billowing and flat crowns, palms and tree ferns in stands, glades between. |
| Cloud Forest | `esoterra_depths:cloud_forest` on the jungles' heights | Low, wound trees furred with moss from root to twig, tree ferns, clouds drifting between the trunks. |
| Fern Gullies | `esoterra_depths:fern_gullies` in all three jungles | Steep, mossy ravines with a stream in each that falls from reach to reach, tree ferns on their banks and ferns down their walls. |
| Veridium Crags | `esoterra_depths:veridium_crags` in jungle and sparse jungle | Leaning crags of Create's green veridium, moss and trees on their shelves and vines down their faces. |

In `tools/surface_wet.py`, Cypress Swamp takes 0.56 of the ordinary swamp in patches. Since 0.43.3 Reed Marsh
is a hidden landscape: one site at most in every 340 by 340 blocks, 80 to 140 blocks across, about a tenth of
the swamp in all. Its `warp` (in blocks) pushes the outline about, so a marsh has arms and bays. The other
hidden landscapes leave `warp` out and keep the shapes they had. The remainder keeps the parent swamp's
vegetation. The planting pass checks each column so that a bed of cattails in a mixed chunk stops at the
biome boundary.

#### Spooky deep woods (0.43.3)

Taran asked for more trees to cover the cypress swamp, twisting branches, Immersive Weathering's moss on the
trees, hanging moss on only some of them and lighter at its ends, and smaller reed marshes: "The biome should
read as being spooky deep woods."

| Tree (`land/…`) | Height | What it is |
|---|---|---|
| `old_cypress` | 18 to 25 | Two blocks thick with a ridged, swollen foot and two to five knees. Half of them wear hanging moss. |
| `cypress` | 12 to 17 | The common one. About one in five wears hanging moss. |
| `crooked_cypress` | 7 to 10 | Low and leaning, in the gaps between the tall ones. One in eight wears hanging moss. |
| `dead_cypress` | 11 to 16 | Bare limbs, one try in every three chunks. Half of them wear hanging moss. |

`twist` on a tree or on its `branches` is how far the wood winds round its own line, in blocks. A winding limb
also sweeps to one side and the longest fork twice. Trees without a `twist` grow exactly as they did. `roots`
takes `flutes` (how high the ridges round the foot climb), `knees` (how many) and `knee` (their block).

`wet_ground` places the trees on the ground or on the bed of water up to `max_water_depth` deep, and looks for
it through whatever crowns hang over the column. The heightmaps stop at the crowns a neighbouring chunk has
already grown, which thinned the wood along chunk borders. On the test ground leaves went from covering a
quarter of the swamp to nine tenths of it.

The `moss_cover` decorator grows Immersive Weathering's moss over a finished tree in patches: `foot` and `top`
are the shares of the wood it hides at the foot and at the top, `limbs` the share of the limbs' upper sides.
One side of each tree is damper than the other.

`marsh_edge` plants the floor: ferns, large ferns and low moss, black mud by the water, rafts of duckweed, small
rings of brown mushrooms and a rare blue orchid. Cattails stand mostly in the marshes. Mossy fallen trunks lie
between the trees. Duckweed, cattails and sedge are drawn dimmer where the land's grass is dark, and lily pads
where its water is nearly black, or their bright greens would shine out of the shade.

Banks of mist form over the swamp's still water and thin out as you walk into them. They are faint at noon and
thicker at night and in rain. Since 0.46.2 they lie over every swamp, fewer of them where it is open. `lands.swampMist` in
the client config turns them off.

The floor is dark. About two fifths of it gets sky light 7 or less, so monsters can spawn there by day, as they
can in a dark forest.

#### Mangroves and WWOO (0.43.1)

The first pass replaced entire patches of mangroves with marsh. The new generator reserves mangrove country
for rooted trees. Its tallest trees have trunks starting five to eight blocks above the bed. Lower crowns fill
the gaps. The two taller forms start in up to four blocks of water and the short fringe in up to two, leaving
the deeper channels open. The trees use Minecraft's mangrove roots, logs, leaves, hanging propagules and vines.

`mangrove_strip` removes Wythers features and the ordinary mangrove tree and dead bush placements.
The land modifier supplies three tree placements. The biome keeps its mud, aquatic plants, lily pads,
spawns and climate. `keeps_to_itself` guards against trees spilling in from adjacent biomes through
unfiltered placement. No mangrove placement or color depends on WWOO. Other biome families still have
work left before a pack-wide switch.

#### Plant silhouettes (0.43.1)

Repeated bright tips stood out twice on the crossed plant models. Short and tall sedge now form low
curved fans. Each hanging moss block has a wide tuft and a thinner wisp offset behind it. The two clumps
taper independently, with lighter sage edges around the shaded folds. All three body textures connect
to any of the three tips, so a strand stays continuous as it grows.

The swamps, savanna pools and oases share one tall shoreline plant, `esoterra_depths:cattails`. Each height
has five looks, including paired chestnut heads, a green bud and a tawny head opening into down. Every
part of a plant draws the same variant from the position of its foot. Older worlds map the former
`esoterra_depths:reeds` block and item to cattails. The floating reed mat and the underground seep reeds
keep their own identities.

#### Trees and water

The cypress uses spruce logs and all-sided wood with oak leaves. It can root on the bed under up to four
blocks of water. Hanging moss grows in groups on the lower rim of a crown and under bare limbs, up to seven
blocks long with space below. Its tip and body share the wisteria rule for attaching to leaves. Each body
block knows how many hang under it (`above`, 1 to 5), and its drawing pales from dark olive at the top to a
soft grey green at the tip (0.43.3). Strands in chunks explored before keep one tone until something next to
them changes.

On higher ground, Reed Marsh reuses the Savanna Wetland's pool shapes and checks for sound ground.
It fills more of the dry shelves. A single planting pass covers both the new pools and existing water.
The patch of stems on a bank can continue into the shallows and across a chunk boundary. A separate
pattern places the small floating plants. Keeping these patterns independent leaves stretches of open water
along otherwise dense banks.

| Block | In play |
|---|---|
| `esoterra_depths:duckweed` | Place on still water. The fronds float over seagrass, have no collision and break when they lose their water. Three textures rotate four ways. Its green follows the land's grass (0.43.3), so it dims under the cypresses. |
| `esoterra_depths:cattails` | Brown seed heads on two or three blocks of blades. They grow on firm banks and in one-block shallows. The waterlogged foot leaves water behind when broken. The plant drops once from its foot. |
| `esoterra_depths:hanging_moss` | Plant the tip underneath leaves or a solid support. Bone meal lengthens the strand. |
| `esoterra_depths:cypress_knee` | Stands on firm ground, in or out of water, and on another knee. A stack of them is one tapering spire. An axe is quickest. |

#### The jungle lands (0.44.0)

The plan's words for them: a Cloud Forest of "mist, tree ferns and moss-hung trunks", Fern Gullies that are
"steep wet ravines of tree ferns and falling water", and Veridium Crags, "crags of Create's green veridium hung
with vines". `tools/surface_jungle.py` writes all six lands. `jungle_strip` takes WWOO's whole set out of them, with
the vanilla trees, bamboo, grass and flowers that Esoterra's replace, and Immersive Weathering's loam, which lay
over every jungle hill as dark brown ground. Melons, pumpkins, sugar cane, vines, cocoa and the animals stay.

| Tree (`tree/…`) | Height | What it is |
|---|---|---|
| `kapok` | 30 to 34 | The giants: a bare column two blocks thick on tall buttresses, a wide thin crown over everything else. One at most in every 4 by 4 chunks of jungle, 9 by 9 of the other two. |
| `canopy_jungle`, `open_canopy_jungle` | 17 to 23 | The canopy, billowing or in flat pads with light between them. |
| `umbrella_jungle` | 12 to 16 | Alone over the sparse jungle's grass, like a parasol. |
| `shade_jungle`, `young_jungle` | 9 to 13, 4 to 7 | Under the canopy, with vines and cocoa. |
| `jungle_palm` | 8 to 13 | Leaning, in stands of its own. |
| `cloud_tree`, `old_cloud_tree` | 8 to 12, 12 to 16 | The Cloud Forest's: wound and forking, moss over nearly all of the wood, hanging moss on most. |

`buttress` on a tree's `roots` is how high the walls of wood at its foot climb. `grip` builds a thick trunk's low
side down to the ground, so it can stand on a slope. All the jungles' trees and undergrowth are placed by
`wet_ground`, which looks through the crowns that are there already.

The first try at the canopy stood so thick that the floor got 4.6 of 15 light, less than the cypress swamp's.
A jungle should have shafts of light with palms and tree ferns standing in them, so the canopy came down to five
tries a chunk, gathered into groves with glades between. In 0.44.1 it came down again, to four, with the glades
wider: leaves had still covered 92% of the ground and the floor got 7 of 15 light on average. Now they cover 83%
and it gets 10.

**The ravines** (`fern_gullies`, shaped by `GullyField`) run over the first chunk columns the biome gives them, one
run for the ground and one for the water after Terrain Slabs has laid its slabs. Streams follow the zero lines of
a noise field. Each stream is cut into level reaches, and where two reaches meet the water falls. The field
answers for any column of the world alone, so a chunk knows its neighbours' beds without looking at them, and no
stream has an open side. The lowest reach stands level with the sea and opens into it (until 0.46.1 it stood a block
higher and ended out in the water, in a basin with moss walls). The `gully` placement filter keeps plants a chosen distance from the nearest stream:
tree ferns stand 3 to 13 blocks from it, and the canopy keeps 12 away, which leaves the water in the light.

**The crags** (`veridium_crags`, shaped by `CragShape`) lean, overhang and end in slanted tops at different
heights. One stands only where its whole foot lies in the land and away from structures. The ground's steep faces
are veridium here, and so are the caves' walls under it. Without Create both are mossy cobblestone.

`steep_ground` shows rock and moss on slopes of three blocks or more in every jungle land.
It runs first in a chunk,
so whatever shapes the ground after it has to take the rock it laid for ground too (`FernGullyFeature.natural`). Until
0.46.1 the ravines and the crags did not. A chunk beside one that had already risen saw a cliff at the border, turned
its own first two columns to rock, and then left them as they were: slots two blocks wide and up to 16 deep along the
chunks' borders.

**No plant hangs on nothing** (0.46.1, `world.surface.LoosePlants`). A chunk grows its ferns and vines before the
next one shapes its ground, and world generation sends no neighbour updates, so a wall cut away next door left them
in the air. Once all of a chunk's features have run, every plant on the surface in it and in the row of blocks
round it is asked whether what it grows on is still there. Vines under a bough stay, whatever side they show. In
chunks made before, a hanging fern with no rock behind it falls away by itself when it gets a random tick, within
minutes of someone being near. A chunk that is finished and saved takes no more changes from its neighbours, so where
the game had stopped before the chunk next door was saved too, the pass over that one, made again, asked two plants
after each other for ever: no more land came up there, and the world would not close. Since 0.49.2 what stays is not
asked about again.

The three jungles' leaves have shades of their own (`wet` in `leaf_tints.json`). WWOO shades the jungle's grass as
a dark forest's, which dulled its green until 0.44.1 turned that off. The clouds between the Cloud Forest's
trees and the mist on the Fern Gullies' streams are the swamp mist's particle and go with its setting,
`lands.swampMist`. The clouds have four sprites of their own (`cloud_bank_0` to `_3`), round and soft where the
swamp's banks are level streaks. Since 0.44.2 they are as tall as they are wide to each side and face the screen, the
large ones fainter than the small. The long upright sheets they were before ran to a point across the view.

Since 0.46.1 the low banks and the Mistfens' veils are two things in one: the upright sheet, for an eye near the
ground, and a round patch flat on the water (`mist_patch_0` to `_3`), which takes its place the steeper you look down.
Upright alone, each bank showed its edge from above, and all of them together drew arcs of streaks round the point
under you. The banks' own sprites are a few broad swells now instead of two dozen thin strands. In the gullies mist forms
only where the water has a bank on two sides, so none lies over the open sea.

| Block | In play |
|---|---|
| `esoterra_depths:tree_fern` | A crown of fronds two blocks wide on every side, on soil or on a stem. Only its heart is solid, so you walk through the fronds. Bone meal lifts it a block at a time, to between three and seven, the same height for a place every time. |
| `esoterra_depths:tree_fern_stem` | The fern's thin trunk, with a swollen foot of roots. An axe is quickest. |
| `esoterra_depths:wall_fern` | Hanging Fern: three lengths, on damp rock, soil or jungle wood (`#esoterra_depths:damp_wall`). |

`tools/check_data.py` now refuses a model whose boxes reach out of the game's bounds (-16 to 32), turn by an angle the
game does not take, or name a parent that is not there. The tree fern's heart had one box too long, and the game
throws the whole model away for that and draws its missing texture.

#### The fens, the open swamp and the mushroom lands (0.44.1)

The plan's Phase 5 asks for two hidden landscapes here, the Mistfens and the Glowcap Isles, and at night "a soft
blue glow in a few of those places, fireflies over the fens and glowing caps in the darkest woods, so the surface
answers the caves". `tools/surface_fens.py` writes both, with the plain swamp and the mushroom fields redone
without WWOO's features.

**The ground** (`wet_land`, shaped by `WetField`) turns a wet land into land and shallow water from one noise field.
`strings` winds ribbons of peat between the fens' pools, `islets` lays low lobes in the swamp and `domes` raises
the round isles. The field answers for any column alone, so chunks agree along their borders. No tussock or
hole is a single block wide, and every bank meets the water at its own level, one block at a time. Deep water and
high ground at a land's edge are left as they were.

| Land | How often | What grows |
|---|---|---|
| Mistfens | One site at most in every 900 by 900 blocks of swamp, 190 to 330 across | `fen_willow` and `old_fen_willow`, their crowns hanging to the water; `drowned_snag`, bare and grey, out in the pools; cattails and sedge round the edges, cottongrass over the wet ground. |
| Swamp | The rest of the swamp, a little under half | `swamp_oak` and `old_swamp_oak`, wide and low, hung with the cypresses' moss (vanilla's vines until 0.46.2), shrubs, cattails, lily pads, a few blue orchids. |
| Mushroom Fields | All of them | Brown parasols up to 15 blocks tall and red domes and bells, each kind in groves of its own. |
| Glowcap Isles | One site at most in every 520 by 520 blocks of mushroom fields, 180 to 290 across | Giant glowcaps from a block or two to 16 blocks tall, pale glowcaps under them. |

**The giant mushrooms** (`giant_mushroom`, planned by `MushroomPlan`) have caps of five shapes: `parasol`, `dome`, `bell`,
`funnel` and `button`. A cap has its skin outside and its flesh inside, with lower halves of blocks along its
slopes, and the stem always reaches it. One that would grow more than a little way into another is not placed.

**Night.** Each giant glowcap notices the dusk in its own time. The light starts at one block and runs over the whole
mushroom in a second or two, and at dawn it goes out the same way. The light is soft light blue and comes from the
flesh under the cap. The mist over the fens lies lower and wider than the cypress swamps' and goes with the same
setting, `lands.swampMist`. From dusk to dawn on dry nights fireflies of the same light blue wander over the reeds,
each glowing up and going dark in its own time; `lands.fenFireflies` in the client config turns them off. They are
only seen: the caves' blue fireflies are creatures, these are not. Since 0.46.2 some of them wander over the other swamps too.

| Block | In play |
|---|---|
| `esoterra_depths:giant_glowcap` | The cap. Pale by day, lit from below at night (light 13). It bounces like slime. Drops up to two pale glowcaps, or itself with Silk Touch. |
| `esoterra_depths:giant_glowcap_stem` | Its stem, placed along any axis. Drops with Silk Touch only, as vanilla's mushroom stems do. |
| `esoterra_depths:cottongrass` | A plant with white, woolly heads, on soil and mud. |
| `esoterra_depths:pale_glowcap` | Bone meal grows it into a giant glowcap, two tries in five, where there is room for one. |

#### The caves under the jungles (0.44.2)

A Silver Fern Rift or an Ivory Root Cavern that lies under a jungle or a mangrove swamp is its lush kin instead.
`UpperShapes.underJungle` asks nine spots round each corner of a 32-block lattice whether the ground there is tropical
and draws the line where half of them say so. Rivers do not count, so a river through a jungle does not cut the rift
under it in two. The shapes are the same on both sides of the line; only the biome, the rock and the plants change.

| Cave | The rock (`Palette.lushRift`, `Palette.lushIvory`) | What grows (`tools/caves_lush.py`) |
|---|---|---|
| Lush Fern Rift (`lush_fern_rift`) | Moss over nearly every ledge, veridium with its chalcopyrite in the walls above, asurine by the floor as before | Hanging ferns down the walls, tree ferns on the ledges, curtains of weeping ivy, glow berries here and there, spore blossoms, mossy banks along the water |
| Lush Root Cavern (`lush_root_cavern`) | Seams of veridium between the layers of limestone and calcite, moss on most of the terraces and under the vault | The same, without Immersive Weathering's ivy, and clay pools with dripleaves flush in the terraces |

The glow berries are the one warm colour here and hang in few places, close together, so the long views stay open
between them. The weeping ivy, olive in the Root Vaults, hangs a deep green where the grass is as green as a jungle's
(`ClientSetup.greened`). Axolotls live in the pools, and the green caves' monsters come here as they do next door.

#### Visual checks

Use a fresh world with seed `8675309`, noon light, spectator mode and FOV 64. The checks used Tectonic
3.0.17 and Immersive Weathering 2.0.5 without shaders, Terrain Slabs, WWOO, Create or Esoterra Core.
The five cypress and marsh views are from 0.43.3, the jungles' from 0.44.0, the fens', the open swamp's and the
mushroom lands' from 0.44.1 and the caves' from 0.44.2, at FOV 70, with Terrain Slabs 4.0.3-beta, WWOO 2.0.0 and
Create 6.0.8 installed too.

| Spectator command | What to look for |
|---|---|
| `/tp @s -1109.5 68 8460.5 74 4` | Look across the lagoon. The canopy should close over each bank while the deeper channel stays open. |
| `/tp @s -1124.5 65 8532.5 150 0` | Stand in open water and check the gaps between roots, the mud line and the hanging greenery. |
| `/tp @s -1931.5 89 7798.5 -147 32` | The crowns close over the wood in uneven tiers. Hanging moss shows on some of the trees and not on others. |
| `/tp @s -1904.5 64 7776.5 180 0` | Winding limbs, moss on the trunks, mist over black water. Lily pads and duckweed stay as dim as the grass. |
| `/tp @s -1916.3 65.5 7751.2 -42 -15` | Every strand of hanging moss is dark where it leaves the bough and pale at its tip, long or short. |
| `/tp @s -1878.5 63 7831.5 -135 0` | Knees stand a block or two clear of the water round the trunks, none touching them. |
| `/tp @s -1800.5 96 7640.5 130 22` | A marsh is a clearing with an uneven edge inside the cypress wood. The camera is over oakwood, so the sky here is blue and turns grey-green as you cross. |
| `/tp @s -328.5 95 2382.5 -150 -6` | A stream along the bottom of a ravine: mossy walls on both sides, ferns hanging from them, tree ferns on the ledges. |
| `/tp @s -407.5 104 2372.5 -90 -6` | The water falls from one reach into the next. No fall ends in the air, and no stream spills over its bank. |
| `/tp @s -614.5 119 2204.5 -120 16` | Green crags stand over the jungle, each leaning its own way. |
| `/tp @s -600.5 111 2199.5 60 -6` | One of them from its foot: moss on the shelves, vines from their edges. |
| `/tp @s 151.5 136 -423.5 -150 -6` | Wound, mossy trunks close together, tree ferns between them, faint cloud drifting at head height. |
| `/tp @s -538.5 94 -1963.5 30 16` | Light falls through gaps in the canopy onto palms, ferns and shrubs. |
| `/tp @s -576 126 -1940 180 22` | From above, the canopy rolls in rounded and flat crowns with a kapok standing out here and there. |
| `/tp @s 572.5 116 -869.5 -150 -6` | Open grass under single wide-crowned trees. |
| `/tp @s 504.5 118 -833.5 0 -6` | Closed groves of bamboo with grassy glades between. |
| `/tp @s -2273.5 64 7402.5 -90 -6` | Dark pools between willows, mist lying on the water, a snag at the end of the view. At night, fireflies. |
| `/tp @s -2211.5 65 7523.5 -120 -6` | White cottongrass over the wet ground, cattails behind it. No bank stands sheer out of a pool. |
| `/tp @s -2118.5 64 7640.5 150 -6` | The open swamp: green isles, wide oaks, a pale slate sky (blue until 0.46.2). |
| `/tp @s -1885.5 72 -56.5 -30 -6` | Red domes and bells in a stand of their own, brown parasols behind them. |
| `/tp @s -1841.5 78 107.5 30 6` | Isles in the lagoon under light blue caps. At night, let a minute pass with the default random tick speed and they light up one after another. |
| `/tp @s -520.5 -38 -1743.5 210 -12` | The lush rift: water falls past walls hung with ferns, ivy and a few glow berries onto mossy banks, and the rift stays open to its far end. |
| `/tp @s -548.5 39 -2057.5 30 -12` | The lush cavern: green ivy between the columns, seams of veridium in the white walls, dripleaves in the clay pools. Nothing hangs from the jellyfish caps. |


### Phase 6 · Coasts and water (from 0.45.0)

The doc's last phase remakes the beaches, the stony shores, the rivers and the oceans, 14 of vanilla's biomes, and with
them the last of WWOO's features leave the surface. `tools/surface_coasts.py` writes them and `tools/coast_tiles.py` draws
their blocks.

#### The coasts (0.45.0)

The pack lays its beaches dead level at the sea and drops them straight into fifteen blocks of water. Its stony shores are
smooth grey faces some forty blocks high. `coast_ground` (`CoastGroundFeature`) shapes both before anything else in a chunk,
one run over the chunk's own columns, so that slabs, structures and plants all find the ground as it ends up:

| Land | How often | What it is |
|---|---|---|
| Beach, Snowy Beach | What the two below leave | The sand runs on under the water and shelves away slowly, so the shallows are light. A low step marks the last high tide, with beach grass behind it. Palms near warm seas and hot lands. The snowy ones have gravel in patches. |
| Dune Shore (`dune_shore`) | 38% of beaches, in patches | Dunes up to eight blocks high behind the beach, gapped by the wind down to the sand, held by beach grass. |
| Gravel Beach (`shingle_beach`) | 32% of beaches, in patches | Three banks of gravel, each thrown up by a greater storm than the last, with driftwood and loose flint. |
| Stony Shore | The rest of the cliffs | Weathered faces: hard beds stand out as ledges, ribs and clefts run down them, the waves have cut a notch at the foot, broken rock and boulders lie under half of them. Turf, thrift and heather on top. |
| Chalk Cliffs (`chalk_cliffs`, hidden) | One site at most in every 1900 by 1900 blocks, 260 to 380 across, on cliffs of mild and cool seas | Sheer white cliffs with rows of flint, slides of fallen chalk and gravel at their foot, under rolling downs with poppies, cornflowers and daisies. A row of white stacks runs out from the best headland: an arch, a needle, two blades. |
| Sea Stacks (`sea_stacks`, hidden) | One site at most in every 1500 by 1500 blocks, 240 to 340 across | Pillars of the cliff's own beds standing in the water off it, one of them an arch, with low teeth of rock between them. |

**Shapes.** `CoastChunk` reads the pack's own ground round a chunk on a lattice of four blocks: how far a column lies from
the water's edge, how much high ground is near, how near each kind of coast is and which way a cliff looks. `PackRock` is the
pack's density there. `CliffShape`, `SeaStacks` and `ShoreSand` answer from those and the seed alone, never from the blocks
in the world, so chunks agree whichever is made first. Nothing is shaped within 28 blocks of a structure. The pass costs
a few milliseconds a chunk by the sea and next to nothing away from it.

**Seats.** A hidden landscape by the sea takes the cliff and the water before it, which its lands alone cannot say. `seat` in
a sub-biome's file names the lands its middle must lie in, what must lie `beside` it within `reach`, and the `low` and
`high` of the ground there. Up to 96 tries a cell find such a place.

**Colours.** Water is clear blue: lighter in the cold and over warm seas' sand, deeper over deep water. `coast_looks_*` set
it over vanilla's or WWOO's on all 14 biomes, and turn WWOO's sound loops off there.

| Block | In play |
|---|---|
| `esoterra_depths:chalk` | Soft white rock, white all the way into the cliff. A pickaxe is quickest. |
| `esoterra_depths:flinty_chalk` | Chalk with a row of flints in it. Drops one or two flints, or itself with Silk Touch. |
| `esoterra_depths:beach_grass`, `tall_beach_grass` | Grow on sand and gravel as well as on soil. |
| `esoterra_depths:sea_thrift` | Cushions of pink flowers, on turf, gravel and bare rock. |

Views, on seed `8675309` with Tectonic, Terrain Slabs, Create and Immersive Weathering and without WWOO:

| Spectator command | What to look for |
|---|---|
| `/tp @s -1205 74 -3372 158 4` | Chalk Cliffs: the arch, the needle and the blades in a row, rows of flint level across them all. |
| `/tp @s -1300 106 -3460 -50 12` | The downs over them, poppies near, the arch beyond. No block hangs in the air. |
| `/tp @s 95 74 1690 -90 4` | Sea Stacks, each its own height and shape, in deep blue water. |
| `/tp @s 165 68 1620 -40 4` | The same cliff from its foot: ledges with thrift, a dark band where the tide reaches. |
| `/tp @s 1235 74 -100 60 12` | Dune Shore: gaps blown through the dunes, grass thickest on their crests. |
| `/tp @s 2800 72 1800 -120 8` | Gravel Beach: banks one over the other, sand showing between, driftwood along the tide line. |

#### The rivers and oceans (0.45.1)

The pack cuts a river as one trough, seven to ten blocks deep from bank to bank, and its seabeds are smooth slopes of one
gravel or one sand. `water_ground` (`WaterGroundFeature`) shapes both straight after the coasts, and `water_plants`
(`WaterPlantsFeature`) grows everything in them in one run a chunk, in stands with open bed between:

| Water | What it is |
|---|---|
| River, Frozen River | Bars of gravel and sand along a third of it, awash at the bank and sloping out under the water, with boulders stranded on them. Between them the bed is sand, gravel and clay in patches. Grass in the stream here and there. |
| Reed Banks (`reed_banks`) | 36% of rivers, in patches. The shallows have silted up one block deep in shelves and islets that fall away softly into the stream. Cattails stand in them close together, with lanes of open water between, sedge behind them on the bank, and torn mats of reed, duckweed and lilies on the still water before them. |
| Ocean, Cold Ocean and their deeps | Fields of sand, gravel and clay that run into each other. Reefs of bare rock stand up to ten blocks out of them, cut by gullies, with forests of kelp over them. Sea grass in meadows on the sand. |
| Frozen Ocean | The same bed, darker, with little kelp. |
| Lukewarm and Warm Ocean | Reefs of living coral, five kinds in stands of one colour each about a dozen blocks across, with vanilla's coral trees, claws and tables on them, and meadows of sea grass on white sand between. A warm sea has more of them. |
| Atoll (`atoll`, hidden) | One site at most in every 3000 by 3000 blocks of the warm seas, over a bed 12 to 38 blocks deep with no land within 130 blocks. |

**The atoll.** `AtollShape` builds a ring of coral up from the bed to the surface, about 160 blocks across, and drops it away
steeply outside, where grooves with sand in them run down the reef. Islets of sand stand on it in a broken string, with
beach grass, low scrub and date palms. Two or three passes lead through it into a shallow lagoon, with heads of coral and sea
grass on its white floor. Turtles come ashore there.

**Reaching the bank.** A river's own biome is only its deep middle, and the shallows along it belong to the land beside it. The
bars and the reeds' silt therefore go by `CoastChunk`'s distance from the water's edge and by how near a river is, not by
the biome of the column. A bank of rock keeps its foot, and nothing is shaped where the water stands above the sea's level.

**Room.** An island cut the first atoll in half. A `seat` can now name the `room` round a landscape's middle in which only the
lands it takes may lie, looked at on three rings.

Vanilla's own kelp, sea grass, pickles and coral, its lone river oaks and scattered dandelions go from all 14 biomes, with
WWOO's plants. Sugar cane and vanilla's disks of clay and sand stay. The two passes together took about 3 ms a chunk in the
offline preview.

| Spectator command, same seed | What to look for |
|---|---|
| `/tp @s -1343 230 1190 180 58` | An atoll whole: the ring, its islets, the pale lagoon, the passes. |
| `/tp @s -1343 68 992 60 4` | Its lagoon from inside. |
| `/tp @s 262 72 30 180 14` | Reed Banks: close stands with lanes between, the shelf sloping into the stream. |
| `/tp @s 776 100 -376 180 40` | A river's bars from above, one after another along its bends. |
| `/tp @s -2160 66 -1310 -45 22` | A coral reef in a warm sea, each colour in its own stand. |
| `/tp @s 3360 92 1480 180 46` | Kelp forests over the reefs of a cold sea. |

**Two lands mended for packs with WWOO.** Since 0.41.0 a Cherry Grove had no cherry trees there and Ice Spikes no spikes:
Esoterra took WWOO's out and WWOO's files leave vanilla's out. Both lands now ask for vanilla's by name, and get them once.

#### WWOO leaves (0.45.2)

Every surface biome is Esoterra's own now, so William Wythers' Overhauled Overworld can come out of the pack. Take its jar
out of the mods folder and start the game; saved worlds open as before, since WWOO adds no biomes or blocks of its own.
Chunks already made keep what stands in them. What changes in new ones:

| | With WWOO 2.0.0 beside Depths | Without it |
|---|---|---|
| Plants and ground | None of WWOO's features grow since 0.45.0. Its biome files also leave out sugar cane, pumpkins, melons, sweet berries, rooted azaleas and emerald ore in many lands. | All of those are back where vanilla has them, but for the azalea trees, which 0.48.7 took out everywhere. |
| Weather | Snowy lands have warm patches where it rains and no snow lies. | Snow lies everywhere in a snowy land, and frozen rivers freeze over. |
| Animals and monsters | Ravagers, vexes, vindicators and hoglins spawn in some lands. Dark forests have no sheep, cows or pigs, and frogs have their colours the wrong way round. | Vanilla's spawns. |
| Sound and air | Nether music in windswept hills, ash in the air over them and over the frozen peaks. | Vanilla's music and clear air. |
| Caves | Olive water in dripstone caves. | Blue. |
| Piglins | Piglins and hoglins stay as they are in the overworld (`piglin_safe`). | They turn into their zombie kinds, as in vanilla. |

What Depths did only because of WWOO is gone:

* `remove_upper_lava`, which took the blobs of lava out of WWOO's volcanic hills. The lands' `strip_features` take all of
  WWOO's features out of every biome, that one too.
* `keeps_sand`, which stopped WWOO's beach cliffs from paving the Dune Sea's edge with stone.
* The caves' rock under four lands, which was the stone WWOO turned them into. The stony peaks have andesite under them now, as
  on their faces, the mangrove swamps veridium like the jungles, and the windswept hills and mushroom fields limestone.

Whoever installs WWOO all the same gets Esoterra's lands: the `strip_features` files keep naming its namespace, and Depths
still loads after it (`mods.toml`). With `surface.lands` off its features come back, volcanic lava included.

**The survey without it** (23 Dec 2026): all 120 lands of the surface, sub-biomes and Minecraft's own together, were made
new on seed `8675309` with Tectonic, Terrain Slabs, Create and Immersive Weathering but no WWOO, counted (ground, trees,
plants, water, rock that hangs loose) and looked at in pictures. They hold up on their own. What it turned up is fixed in
0.45.6: the loam on the Dark Forest Edge, the clay rafts on the dry lands' water, Calcite Terraces on level ground, hot
springs on a hillside with no pool, and the springs of cherry groves with no cherry tree.
What it does not cover: worlds that WWOO made in part, where old and new chunks meet in a straight seam, and the pack's
other mods.

### Cave entrances in the land (0.45.8)

Every way from the surface into the caves is the mod's own: the Root Vaults' **mouths** under woods, the **sinkholes** under
open grass and snow, the **oasis hollows** under sand and terracotta. They used to be cut clean through the ground, and from
0.39.9 on the rule that bares the rock of steep ground (`SteepGroundFeature`, `ColdGroundFeature`) took each of them for a
cliff and laid a collar of grey stone round it, one to six blocks wide. Now the land runs into them:

* **The land's own ground goes in.** The floor and the walls of an open way keep the land's biome, and with it its grass,
  plants, colours and sounds, down to where the roof closes; the Root Vaults begin there, and the turf gives way to moss over
  the last blocks before it. No rule takes an opening for a cliff any more, and no tree grows in one.
* **The rims are no longer sheer all round.** A stretch of a sinkhole's rim has slid in and lies in slopes of turf, up to 10
  blocks wide, and the forest ways have banks up to 7 wide, while the rest stands. How much is the land's (`cave_rims/soft`
  and `cave_rims/sheer`): most of a rim in the plains, the meadows and the dunes, little of it where the land is rock.
* **A roof is thick or there is none.** A forest way that came out just under the turf ran on right under the grass, and the
  pack's own ground lies a block or two over the estimate the shapes go by, on hills up to ten, so skins of turf were left
  hanging over the ways. Where its roof would come out thinner than a block or two a way lies open now, up to 12 blocks over
  the estimate (`ROOF_OPEN`, `WAY_SKY`; the sinkholes have `PIT_SKY`), but for a lip of turf along its edge, two blocks out
  at most, which grass and roots trail from (`LIP`); elsewhere it keeps three blocks of soil over it at least
  (`ROOF_LEAST`). And a piece of ground still cut off all round, between two openings say, is taken away before the rims are
  dressed (`LooseGround`).
* **A wall of bare earth shows what lies in it**: the turf's roots in its top (rooted dirt), coarse dirt in patches, and the
  rock standing up into it in tongues, rather than one brown sheet over a straight line of rock.
* **Each land dresses its rims**, 7 blocks out and 10 down (since 0.48.9 with much less: the land's own ground is all there is,
  see "Cave entrances that belong to the land" below; what hangs and grows there is as the table says):

| Lands | Round their entrances |
|---|---|
| Oak and dark woods, dells | Rooted soil and leaf mould where the turf is worn, mossy rock breaking out of the banks, roots and ivy from the lips, ferns on the way in |
| Birch woods | Grass and wildflowers down into the dell, some pink granite, trailing grass |
| Jungles, Veridium Crags | Mossy boulders (veridium in the crags), vines down the walls, weeping ivy, ferns thick on the floor |
| Taigas, pine stands, spruce bogs | Podzol and gravel, mossy rocks, roots, wall moss, ferns |
| Snowy woods | Drifted snow on the slopes, snow on the rocks, icicles from the brows, hoarfrost, frosty ferns |
| Snowy plains, tundra | Deep snow to the edge and down the slopes, bare rock between, icicles and hoarfrost |
| Cherry groves | Petals and heather down into the dell, andesite |
| Deepslate Crags, Stone Forest, windswept forest | Their own dark or grey rock standing out of the edge in ledges, hardly a slope |
| Plains, meadows, parkland | Turf slumped in, a few ledges of the rock under it, trailing grass; ivy in half of the pits |
| Karst Fields, Boulder Downs, Pale Heath | Limestone, pink granite or pale diorite standing out in ledges, and lone rocks |
| Savannas | Worn coarse earth, grey rocks, trailing grass and ivy |
| Deserts, Dune Sea | Sand running in between ledges of sandstone; nothing green over the rim, so a hollow still comes as a surprise |
| Badlands, Lone Monoliths | Their own bands of terracotta, broken into steps |

Lands with no entrance (mushroom fields, beaches, rivers and seas) are as they were. The mountains and the swamps have had
their own since 0.45.9 (below).

**How it is built.** `UpperShapes` knows the openings: `wayIn` (which one lies over a column), `rimOut` (how far out from
its edge), `wayShade` (how near the roof), `landReaches` (how far down the land goes), and carves the slopes (`slumpFloor`
for a pit, `bankFloor` for a way). A slope hands out its distance past its end too (`pastSlope`): the game works the cut out
block by block only where its blend between noise cells comes near an opening, so a distance that jumps leaves a step.
`SurfaceContextMixin` lets the game's own surface rules reach down there, `CaveMouths` keeps trees out. Two features dress
the rims, `esoterra_depths:cave_rims` (rock, soil, fallen rocks; before anything grows) and
`esoterra_depths:cave_rim_plants` (after everything has), each with a list of lands in which the first that fits counts. The
tables are in `tools/cave_rims.py`; `python3 tools/gen_data.py` writes the data. A new land goes into one of its groups; a
land in none keeps plain rims.

**Checking.** `/depths land entrances [radius] [step]` lists what opens where and in which biome. `WaysInTest` checks the
shapes. On seed `8675309`:

| `/tp` | What you see |
|---|---|
| `/tp @s -692 92 6948 -75 53` | Rootheave Wood from above: two sunken ways side by side, banks of turf and roots |
| `/tp @s -602 74 6890 15 38` | A plains sinkhole: turf slumped in all round, ledges of stone, its pool below |
| `/tp @s -178 151 7114 15 38` | A dell in a Cherry Grove, petals down to the cave |
| `/tp @s -7576 145 -58 0 26` | Birch Glades: a grassy dell with wildflowers, granite in one bank |
| `/tp @s -936 121 5620 -30 32` | Taiga: podzol, mossy rock and roots |
| `/tp @s -886 122 5613 -30 34` | Snowy Taiga: drifts to the edge, icicles under the brow |
| `/tp @s 2805 104 -136 120 45` | Karst Fields: a sheer pit between ledges of limestone |
| `/tp @s -2502 91 4928 -135 28` | The Dune Sea: sand sliding into an oasis hollow |
| `/tp @s -2554 119 4561 135 39` | Badlands: a hollow cut down through the bands |

### Caves in the mountains, pools in the swamps, and room round every opening (0.45.9)

Taran, 25 Dec 2026: "Can you build all three of those cave entrance ideas please?" The three: cave mouths in the mountains,
entrances in the swamps, and buildings that keep off the rims.

**Caves in the cliffs** (`CliffCaves`). The windswept hills and the high peaks, snowy slopes and ice spikes among them, had no
way into the caves. A mountain is walked into from the side: the cave opens in the face of a cliff, level with the ground
before it, runs in under the rock, bends down or up, and comes out in a tunnel of the Root Vaults. None is a dead end; where no
tunnel lies in reach there is no cave. About one to every 100 chunks, close together in crags and far apart on shoulders.

* **The mouth** is a cleft, a round arch or a low wide shelter, as high as its cliff bears, broken along the beds of the rock.
* **Rock arches** stand before some of them: one that leaps from the cliff to the ground, or one left of the cave's own roof
  where the rest of it fell in.
* **Scree** lies at the foot of the cliff on both sides, fine at the top and coarse below, with boulders where it ends (until
  0.48.9, when it became loose rock on the land's own slope instead of heaps set before it).
* **Ice caves** in cold lands: flows of ice down the walls, blue in their hearts, icicles from the brow, snow blown in over the
  floor.
* The rock is each land's own: granite in the Granite Uplands, deepslate in the gravelly hills, andesite in the Andesite
  Highlands, basalt among the columns.

**Pools in the swamps** (`SwampPools`). A swamp's ground stands in water, so what opens there floods; these are ways in that are
meant to be under water. A deep pool narrows to a shaft, a short passage at its foot leads under the floor of a room of the Root
Vaults, and you come up in that room's own pool. The dive is some 35 blocks long (a breath lasts for about 60); roots down the
shaft and glow lichen that thickens with the depth show the way. About one to every 100 chunks.

* About half are wide and open. Over the others **a big tree stands on arching roots** (`TreePlan.raised`, the kinds
  `tree/pool_*`): cypress in the cypress swamps, willow and cypress in the Mistfens, drowned snags and willows in the reed
  marshes, mangrove, and oak elsewhere. You dive in between the roots.
* **The water never runs.** Water at the swamp's level stands over a room twenty blocks lower, all of it still water, and every
  block beside or under it is water or rock: the shapes keep the pack's caves, the warrens and each other off it
  (`SwampPools.seals`, `keep`).
* The banks are mud and moss in patches with low mossy rocks and, among cypresses, their knees.

**Room round every opening** (`KeepOff`, `RimGap`). The game sets a building down by the height of the ground at a corner or
two, so village houses stood at the very edge of a sinkhole, and streets ran into it. Everything built on the land now stops at
least three blocks short of a way into the caves, the slopes of its rim counted in (`UpperShapes.openingOut`):

* **Villages and outposts**: the room their pieces may take has holes where the openings lie, so a house that would come too near
  is refused as one that runs into another house is, and the village tries another there or grows on elsewhere. Its middle steps
  aside when it has to. Lithostitched, which Tectonic needs, puts villages together with a generator of its own, so the rule is
  hooked into that (`LithostitchedJigsawMixin`) as well as into the game's (`JigsawPlacementMixin`).
* **Buildings that stand alone** (temples, huts, igloos, portals, mansions) are built up to three chunks aside, or not at all where
  no ground is clear there either.
* **Ruins and their roads** look for themselves: a ruin finds another site, a road goes round.
* What lies under the ground goes on as it was: a mine that a sinkhole cuts into is a find.

Over 4,000 by 4,000 blocks round -700 5400 (seed `8675309`), 105 pieces of 127 buildings stood within three blocks of an
opening without the rule; with it none does, and all 127 are still built.

**How it is built.** `UpperShapes` holds both shapes beside the warrens, rifts and pits (kinds `CLIFFS` and `POOLS`): each is
planned for a whole square of the land from its seed, the same in every chunk. `UpperSeal` adds the rock of arches, scree and
banks and keeps a pool's walls whole, all of it under `UpperShapes.top`. The features `esoterra_depths:cliff_caves` and
`esoterra_depths:swamp_pools` lay what they are made of by land, from the tables `CLIFFS` and `POOLS` in `tools/cave_rims.py`.
The pools' trees come from `tools/surface_wet.py`.

**Checking.** `CliffCavesTest` walks into every cave and on to its tunnel and looks for rock that hangs free; `SwampPoolsTest`
checks that no water would run and swims every dive on one breath; `RimGapTest` and `RuinTownsTest` check the gap.
`/depths land entrances` lists the new ways in with the others, `/depths shapes cliffs [n]` and `/depths shapes pools [n]` the
nearest of them, `/depths land buildings [radius] [set]` what is built round you and how near it comes to an opening, with and without
the rule.

On seed `8675309`:

| `/tp` | What you see |
|---|---|
| `/tp @s -5036 99 9295 -167 -2` | Windswept gravelly hills: a rock arch before a mouth hung with vines |
| `/tp @s -37 105 4593 81 -9` | Scree Slopes: an ice cave, icicles along its brow |
| `/tp @s 1565 214 1804 -1 -3` | Jagged Scree: a rock arch before an ice cave |
| `/tp @s -3562 235 1771 -11 -8` | Stony Scree: a low wide shelter under a cliff |
| `/tp @s -113 148 4796 -95 -5` | Ice spikes: a cleft, the spikes a few blocks off it |
| `/tp @s -1504 66 7492 173 0` | Mistfens: a cypress on arching roots over its pool |
| `/tp @s -1973 65 7588 -67 21` | Cypress Swamp: an open pool between mossy rocks; dive to its bottom and on to the east |
| `/tp @s -1692 45 7872 -115 12` | The root room under another cypress pool, which you come up in |
| `/tp @s -886 122 5613 -30 34` | Taiga: a village that stops short of a cave mouth |
| `/tp @s -478 168 5106 0 48` | Snowy plains: a village round a pit |


### Cave entrances gathered in the hills (0.48.1)

Taran, 28 Dec 2026: "Can you please refine cave entrances [...]? I think sinkholes are too common right now. It would also feel
better if most of the cave entrances were gathered together in hilly and mountainous regions."

A count bore this out. Up to 0.48.0 a way in opened wherever its own noise rose, so flat land held as many as the hills, one to
every 150 by 150 blocks whatever the land, and one in three was a sinkhole. Over 16.9 km² of dry land round six places (seed `8675309`):

| | 0.47.0 | 0.48.1 |
|---|---|---|
| Ways in to a km² | 45 | 27 |
| ... in flat and rolling land | 38 and 46 | 7 and 8 |
| ... in hilly and steep land | 41 and 55 | 30 and 61 |
| Share of them in hilly and steep land | 53 % | 87 % |
| Sinkholes | 247 | 49 |
| Sunken lanes | 271 | 25 |
| Caves in hillsides | 227 | 369 |
| Pools | 17 | 9 |
| With three others or more within 150 blocks | 47 % | 62 % |
| From any place on flat land to the nearest, half of them / nine in ten | 81 / 187 blocks | 209 / 420 blocks |

(Spread at random, 27 to a km² would have three others within 150 blocks in 30 % of cases, 45 to a km² in 62 %: they were
spaced out before and lie in groups now.)

**Where they gather** (`CaveCountry`). The shape of the land has the first say: how far its ground rises and falls within some 64
blocks. Under 30 blocks it is flat and gathers nothing, over 62 it is hills all through. In the hills a slow noise lays out **cave
country**, hillsides some hundred blocks long with several openings in sight of each other, about one part in twenty of them;
between those there are a few by themselves. Small **lone spots** let a way in open where none gather, so flat woods and grassland
keep one here and there.

* **Caves in hillsides open in every land now**, not only in bare mountains: cherry groves, heaths, savannas, taigas, badlands and
  the rest, up to six to a square of 144 blocks. The first is a large one, those beside it are 0.55 to 0.95 as large, at least 26
  blocks apart. None opens where the ground before it falls away steeper than a stair, so each can be walked up to.
* **Sinkholes**: 0.3 of them open in the hills and about a third of that elsewhere, the largest first, so those that are left are
  the grand ones. **Sunken lanes** and the swamps' **pools** thin out in the same way.
* **Lands that tell of the caves under them keep all of theirs**: Rootheave Wood, Karst Fields and the oases (biome tag
  `esoterra_depths:upper/tells`).

**What they look like.**

* **Rock frames a cave in a hillside** (until 0.48.9): round the mouth and over its brow the turf turns to the land's own rock, a
  few ledges keep their grass, and the brow juts out up to two blocks. It shows from the next hill. Hanging plants leave the
  middle free.
* **Lanes have wider, softer banks** (up to nine blocks, before seven, and more of them), and a track of gravel, or of needles
  under firs and pines, runs down the middle and in under the brow (the track is gone since 0.48.9). Rock shows in their walls,
  closes round the brow and lines the roof just inside it.
* **Bare walls** of lanes and sinkholes are rock up to the turf along part of their length (`faces` in `tools/cave_rims.py`)
  instead of bare soil all round, and the soils lie in patches instead of single blocks.

**Settings** (`esoterra_depths-world.toml`, `[upperCaves]`): `gatherEntrances` (on; off is the spread of 0.47.0) and
`sinkholeShare` (0.3; 0 to 1). Both count for new chunks.

**How it is built.** `UpperShapes` takes `Openings` (gathered or not, and the share of sinkholes) and asks `CaveCountry` for
`gathers` and `alone` at the middle of an opening; a pure function of the seed and the ground, looked up on a grid of 32 blocks.
`Overhead.level` hands it the ground and `Overhead.tells` the lands that keep theirs. `CliffCaves` plans a square's caves from the
largest to the smallest. `CaveRimFeature`, `CliffCaveFeature` and `CaveRimPlantsFeature` lay the ground, from the tables in
`tools/cave_rims.py`.

**Checking.** `CaveCountryTest` looks at a made-up land that is flat in the west and hills in the east: what is left on the plain,
that caves open beside each other under woods, grass and sand, that each is walked into and on to a tunnel, and that the lands
that tell keep theirs. `/depths land entrances` lists what opens round you.

On seed `8675309`:

| `/tp` | What you see |
|---|---|
| `/tp @s -4467 143 5792 -130 -13` | Pale Heath: caves one over the other up a hillside, each in a frame of rock |
| `/tp @s -3404 137 7076 140 -14` | Cherry Grove: two caves on either side of a waterfall, four more round them |
| `/tp @s -3469 109 5851 159 11` | High Steppe over a savanna: a low wide cave behind a worn forecourt |
| `/tp @s -3664 89 6646 -57 -9` | Savanna Plateau: a wide cave at the foot of a cliff |
| `/tp @s -1120 87 10818 -130 0` | Badlands: three caves under the painted cliff |
| `/tp @s -758 191 10479 -43 -14` | Lone Monoliths: a rock arch before a cave |
| `/tp @s 135 228 6108 175 8` | Frozen peaks: an ice cave behind its arch, more of them round it |
| `/tp @s -3974 115 7139 -80 1` | Meadow: a cave at the head of a gully |
| `/tp @s -1916 67 7937 165 11` | Forest: a large sunken lane |
| `/tp @s -2832 78 7516 137 33` | Rootheave Wood: its largest lane, all of it |
| `/tp @s -4415 70 6959 130 27` | Plains: one of the sinkholes that are left |

### Sunken ways in dense woods, no ravines at the surface (0.48.5)

Taran, 29 Dec 2026: "Can you make sunken ways in the woods common in densely wooded areas? Also remove vanilla surface
ravines."

**Sunken ways.** Since 0.48.1 woods on flat land had hardly any left. Dense woods are now an exception to the gathering in the
hills: a sunken way lies about 140 blocks from the next there, whatever the lie of the land. Counted over the same six areas as
above, 3.9 km² of dense woods:

| | 0.47.0 | 0.48.1 | 0.48.5 |
|---|---|---|---|
| Sunken ways to a km² of dense wood | 30 | 2 | 50 |
| The same in all other woods | 24 | 3 | 3 |

* **Dense woods** are the ones whose crowns close over the ground (biome tag `esoterra_depths:upper/dense_woods`, `UPPER_DENSE_WOODS`
  in `tools/worldgen.py`): forests, dark forests, birch forests, jungles, old growth taigas and the mod's own thick woods (Old
  Oakwood, Fernwood Dells, Deepwood, Silverwood, Cloud Forest, Fern Gullies, the Ancient Stands, Fir Highlands, Frost Woods). Their
  edges and glades, open taigas, groves, cherry woods and swamps are not among them.
* **How.** `UpperShapes.mouthRamp` takes nothing from the mouths' field there (`Overhead.wooded`) and adds a second one of smaller
  patches (`WOODS_SCALE` 45, `WOODS_FEWER` 0.08; lower gives more). Raising the first field instead ran the largest ways together
  into pits as wide as a clearing. With `gatherEntrances` off nothing of this applies.

**Ravines.** Vanilla's canyon carver cut about 5 ravines to a km² open to the sky, one in six of all it makes. Those are left out
whole (`SurfaceRavines`): each ravine is walked before it is cut, with the carver's own random numbers, and its top held against
the ground over it. So none ends at a chunk's border or keeps a roof of turf. Ravines that stay under the ground, and those that
open only in the sea's floor, are kept. The Fern Gullies are the mod's own and stay too. `[upperCaves] surfaceRavines` (off) brings
them back. New chunks only: beside land made before, a ravine can end at the border.

**Checking.** `CaveCountryTest` (sunken ways under dense woods on a plain), `SurfaceRavinesTest` (which ravines are left out). The same
land made by 0.48.1 and 0.48.5 differs in its ravines and sunken ways only.

Where to look (seed 8675309; build with Tectonic, fly first with `/gamemode spectator`):

| | |
|---|---|
| `/tp @s -2049 73 8010 90 31` | Forest: a lane between the oaks, its brow at the far end |
| `/tp @s -2979 73 8088 -90 31` | Deepwood: a wide mouth under the great trunks |
| `/tp @s -2933 71 8263 135 34` | Deepwood: a small deep one, walled with rock |
| `/tp @s -3122 71 6959 45 36` | Bamboo Jungle: a hollow with a rock in the middle |
| `/tp @s -3261 80 7865 -130 37` | Birch Forest: a dip round a dark way in |
| `/tp @s -3178 81 7999 135 34` | Dark Forest: a lane under the crowns |
| `/tp @s 1846 81 852 -20 0` | Old Growth Spruce Taiga: inside a lane with rock walls |
| `/tp @s 668 84 -92 -118 38` | Dark Forest: two ravines crossed here before |

### Cave entrances that belong to the land (0.48.9)

Taran, 29 Dec 2026: "Can you please keep tuning cave entrances? I think that they still look like placed features rather than part
of the landscape and some of them have different ground cover than what's around them. I'm also wondering if you should tune the
caves at the surface at the same time since they're connected." With it came two pictures, of a lane in a dark forest and of a cave
in a grey mountain.

**What gave them away.** Five things, in the pictures and in fifteen more places:

1. *Rock was added to the land.* Two fans of scree, cut off like cones, stood before every cave in a hillside, and beds of rock up
   to three blocks high round the rims of lanes and sinkholes.
2. *The way in was a trench*, as wide at the top as at the bottom, with walls that leaned in.
3. *A frame of the land's rock* was laid over the turf round each mouth, whatever the slope.
4. *The ground came from lists*: gravel, coarse dirt, moss and podzol in patches of their own, on land that was none of these.
5. *The cave's biome came out into the open.* A way in is cut far down into the land, to where the caves have biomes of their own,
   and the game reads a block's biome from up to a cell off. About one floor block in six before the hillside caves read the cave's,
   and so did the foot of a sinkhole's slopes and the inner ends of the lanes. There the game laid its plain turf: strips of it across
   red sand, clay or snow.

**The rule since then**: an opening is only ever cut into the land, its rim runs over into it, the ground in it is the land's own,
and rock shows only where it stands too steep to hold soil. Nothing is stacked on the turf and nothing is laid over it.

* **A cave in a hillside** lies at the back of a **hollow** worn into its hill (`CliffCaves`): a bay with a round back, open to the
  front, whose floor climbs gently to the brow. Round the mouth its sides are rock in **leaning beds** with ledges between them, out
  before it they lie back ever softer, and the turf has slumped over its rim. How sheer, how wide and how deep in rubble is each
  side's own, and in the face of a cliff there is hardly any hollow. It ends where the hill over the way in is thick enough to
  hold, so it is never deeper than the mouth is high. Arches stand in the bare mountains only, before sheer cliffs, and the bridge
  left of a fallen roof is five blocks thick.
* **The land's ground runs in**: turf, needles, sand or snow lie over the floors, the banks and the slumped slopes, laid by the
  game's own rules (`UpperShapes.landReaches`), and in under the brow in patches that give out within a dozen blocks. Where the
  ground falls off three blocks or more the soil under the turf's edge gives out within a block or three and the rock shows: the
  column's own, or what the land bares on its own steep slopes (`faces` in `tools/cave_rims.py`). In the mountains the land's own
  steep ground runs right into the hollows, bare where its slopes are.
* **The land's biome holds** wherever a way in lies open to the sky, a hollow, a lane or a sinkhole's slumped slopes, down to eight
  blocks under its floor (`UpperShapes.landHolds`, asked by `DeepBiomeResolver`), and with it the land's ground, plants, colours and
  sounds; the cave's begins where the roof does.
* **Rocks that have come down** lie half sunk at the foot of the slopes, and the turf runs up to their sides. Loose rock lies in
  tongues down the slopes of the bare mountains, in the ground and not on it.
* **Ivy hangs in sheets** with bare rock between, not leaf by leaf over all of a wall.
* **Sinkholes' sides stand in beds** some five and a half blocks thick that jut out or lie back, with ledges between
  (`UpperShapes.bedRadius`); as one even slope they came out as rows of posts a block wide. Every ledge of the shaft has turf a
  block thick over rock, or none, where each had shown five to eight blocks of brown soil, and a lip of soil that hangs out over the
  shaft is a bed of rock with turf on it. The quick part of the wall's roughness (`PIT_GRAIN`) went from 0.35 to 0.8.
* **No root logs in an open lane**, where they stood like stumps: they start under its roof now.
* **Under the badlands** the bands of clay run in round the brow, where the caves' paler rock had stood round every mouth like a
  lining. The ground of a hollow there is what the land before it has, red sand or an oak grove's turf, all over
  (`DryGroundFeature.wooded`).
* **Immersive Weathering's clusters of icicles**, which stand up from the ground in the open too, keep nine blocks off the ways in
  (`CaveMouths.CLUSTER`): in a row before an ice cave they looked put there. The caves hang icicles of their own along the brow.

**The first stretch inside.** Between its mouth and the tunnels a cave was a plain stone tube of one width. Its passage now swells
into low wide galleries and tall clefts and draws together between them (from two or three blocks to a dozen), its outline runs from
round to flat-roofed, hollows are worn along its beds, its floor is uneven, and past the last of the land's soil lies gravel the
rain has washed down its middle (sand under the sand lands).

**What stays**: where the entrances lie and how many there are, their kinds, and everything further down. Lanes and sinkholes are
all where they were; of 136 hillside caves in seven lands 125 lie in the same spot, six new ones came and eleven went, where the
hill bears no hollow or the passage needs more rock over it. Only land made from 0.48.9 on has the new look.

**How it is built.** `CliffCaves.hollow`, `beds` and `stand` shape the hollow, `line` and `body` the passage; `UpperShapes.rockyHollow`
and `CaveMouths.sunken` tell the lands' own rules for steep ground where they may run in. `CliffCaveFeature` (`faces`, `soil`,
`scree`, `bands`), `CaveRimFeature` (`edge`, `bared`, `vaulted`, `damp`) and `CaveRimPlantsFeature` lay the little that is left to
lay. `CaveRimFeature` asks for the biome at the land's own height: a few blocks down a sinkhole's sides are its cave's.
`CliffCaves.At` hands on the next cave near a column, and `own` is the distance to that one cave alone; ask `dist` only for the
nearest of them all.

**Checking.** `CliffCavesTest` checks that no mouth without an arch has a block of rock set over the ground within 26 blocks of it,
that each is in a hollow and that nothing in its middle drops more than three blocks; `SinkholesTest` that each height of a shaft
still opens as one piece and no rock is left loose; `WaysInTest` that whatever biome the game may read for a floor under the open sky
is the land's.

Where to look (seed 8675309; build with Tectonic, fly first with `/gamemode spectator`):

| `/tp` | What you see |
|---|---|
| `/tp @s -3404 137 7076 140 -14` | Cherry Grove: three mouths in one mountainside, petals up to the brows |
| `/tp @s -3469 109 5851 159 11` | High Steppe: turf runs down into a hollow, the rock shows round the mouth alone |
| `/tp @s -3664 89 6646 -57 -9` | Savanna Plateau: a cave half way up a cliff |
| `/tp @s -1120 87 10818 -130 0` | Badlands: two caves in the bands of clay, red sand up to both |
| `/tp @s -758 191 10479 -43 -14` | Lone Monoliths: where sandstone and clay meet |
| `/tp @s -3122 71 6959 45 36` | Bamboo Jungle: a sunken way, its banks slumped |
| `/tp @s -4408 74 6936 65 30` | Plains: a sinkhole, the grass run down into it all round |

**The slopes meet the land (0.49.0).** Checking that last spot showed two flaws that 0.48.9 had left. All round the dip stood a step of
bare soil two or three blocks high, and round the shaft lay a ring of gravel.

* *The step* came from a guess. The shapes follow a height read once for every 4 by 4 columns, without the blend the game makes between
  its noise cells, and took the real ground to lie a block and a half over it. In that spot it lies up to three over it, elsewhere from
  four under it to nine over it, and the slopes ran out where the guess was. Now they ask the pack's own density where its ground ends
  (`UpperShapes.land`), which is the top block of the finished world in 94 of 100 columns there, the rest being ponds and boulders laid
  later. Only the columns on a slope or within six blocks of one ask, so it costs no time that can be measured. The same holds for the
  banks beside the sunken ways and for what dresses the rims (`landLevel`).
* *In low land* a slope used to run as deep as elsewhere and end on a flat shelf just over the sea's level. Now the whole slope is the
  shallower for it.
* *The ring* was the sinkhole's own floor, which took the last two blocks of the slope before the shaft
  (`UpperShapes.openWall`). The land's soil lies there now, three deep, right to the edge.

Of the edge of that dip, 91 blocks in 100 are a step of one block now (4 before). Over a square of 1848 blocks round the first
of Taran's two pictures the edges of the sunken ways went from 21 in 100 to 34, and of those that still fall five blocks or more
nine in ten are brows, with the cave running on in under them. `WaysInTest.slopesRunOutAtTheRealGround` keeps it so, over land that
lies up to three blocks under the guess and seven over it.

### Gravel for shingle, and no azalea trees (0.48.7)

Taran: "Can you replace shingle with gravel everywhere and remove shingle from the game?" The beaches, river bars, sea
floors, cliff feet and rock falls that lay shingle lay vanilla's gravel in the same places and shapes, and Terrain Slabs
puts its own gravel slabs on their steps. Shingle and its slab are gone, with their recipe. In a world made before, shingle
turns to gravel and shingle slabs to Terrain Slabs' gravel slabs (whole gravel without that mod), placed or in a chest
(`ERRemaps`). The Shingle Beach is called Gravel Beach; its id is still `shingle_beach`, since older worlds' chunks name it.

Taran: "Can you also stop vanilla's azalea trees from generating?" `no_azalea_trees.json` takes
`minecraft:rooted_azalea_tree` out of every biome: the tree, the rooted dirt under it and the roots that hang from that into
the lush cave below. The caves' azalea bushes stay, and bone meal still grows one into a tree. Trees already standing stay.

### Which land lies where (0.46.0)

Taran, 27 Dec 2026: "Can you lay out biomes so that they look good with the ones next to them? Add more biomes or change
existing ones if needed." Two screenshots showed the worst of it: jungle, an olive savanna, a cherry grove and snowy firs
within a few hundred blocks of each other; and red badlands between grey sea cliffs with thrift on them, with a wedge of
yellow sand and a river full of reeds.

**Why it was so**, measured on 655 square kilometres of Tectonic's land. Tectonic shapes the ground and leaves the biomes to
the game's own table, which goes by the climate alone. The table puts snow on every mountain of a temperate climate, however
warm the land at its foot; its coasts and rivers are the same grey cliffs and the same water in any climate; and the climate's
humidity changes so fast that jungle and savanna lie some 200 blocks apart.

**The layout** (`LandLayout`, written by `tools/surface_layout.py` into the registry `esoterra_depths:land_layout`) reads from
the game's table only what kind of place a column is: a lowland, a slope, a peak, a shore, a river. Which land lies there it
reads from a chart, a list of rules of which the first that fits wins, over four measures that change slowly over the ground:

| Measure | What it is |
|---|---|
| `warm` | The climate's temperature. |
| `cold` | The same less the ground's height, so that the way up a mountain is the way north. A hot land's mountains lose less of it, and stay clear of snow. |
| `rain` | The climate's humidity. |
| `wet` | The same less a drying toward the desert, so that dry grass and scrub lie all round a desert and never a jungle. |

So the lands lie in belts, each beside lands that suit it, wherever the climate runs:

* from cold to hot: open snow, firs under snow, dark firs or moor, green woods and meadows, prairie, savanna, thorn scrub, sand
  or red rock;
* up a mountain the same belts from its foot's own climate to snow, at the height where it is cold enough: one snow line for the world;
* in a warm climate from dry to wet: savanna, prairie, forest, sparse jungle, jungle.

The terrain is Tectonic's, block for block, whether the layout is on or off (`surface.landLayout`, on). The chart names a column's
parent land, and the sub-biomes split it as before. The lines between two lands stray by a dozen blocks or so.

**The check.** `python3 tools/surface_layout.py` walks the whole chart, every climate at every height, and fails when two lands
that do not suit each other can meet at all. `SUITS` in that file says what suits what. `gen_data.py` runs it each time.

| Share of the land that lies | 0.45.9 | 0.46.0 |
|---|---|---|
| within 250 blocks of both snow and hot land (savanna, jungle, desert, badlands) | 5.3% | 0.8% |
| within 250 blocks of both a jungle and desert or badlands | 5.2% | 3.2% |
| within 120 blocks of both a cherry grove and snow or dry land | 2.9% | 1.6% |

Of all the borders between two lands, 17.2% were a jump to a very different colour, and 9.9% are now. The belts make more borders,
11.4 kilometres to a square kilometre instead of 9.7, most of them between two lands much alike.

**Eleven lands on the way between the old ones:**

| Land | Where | What it is |
|---|---|---|
| Tallgrass Prairie (`prairie`) | Between the green lands and the savanna | Tall grass in wide, thick stands, with short turf and drifts of dandelions and daisies between them, a yellower green than the plains. Oaks by ones and twos where it leaves the green lands, umbrella acacias where it reaches the savanna. |
| Thorn Scrub (`thorn_scrub`) | Between the savanna and the desert | The savanna's last grass, low bent thorn trees and scrub, with more and more sand breaking through. |
| Frost Moor (`frostmoor`) | Between the green lands and the snow, where it is dry | Cool turf under wide swathes of heather, white cottongrass in small stands, lichen on the rocks, dark tarns, a few low spruces. |
| Snowy Cliffs, Red Cliffs, Sandstone Cliffs, Fern Cliffs (`snow_cliffs`, `red_cliffs`, `sun_cliffs`, `fern_cliffs`) | Stony shores along snow, badlands, deserts and savannas, jungles | The same weathered cliffs in the rock of the land behind them: grey under snow with ice in the seams; the badlands' banded clay, its bands running through; sandstone; mossy stone with ferns hanging down it and palms leaning over. |
| Red River, Desert River, Savanna River, Jungle River (`red_river`, `sand_river`, `savanna_river`, `jungle_river`) | Rivers through those lands | Red sand and nothing growing; pale sand with date palms and a little green; sand bars with small stands of cattails and sedge; mud, ferns and lilies. Clear water in all of them. |

**Ground that runs over.** `land_blend` (`LandBlendFeature`) lays one land's ground into the next in patches, more of them the nearer
the line is, by the same measure that the line goes by: sand through the thorn scrub's turf, red sand among pale where a desert
meets the badlands, and patches of snow before the snow line. The placement `air` thins or thickens a land's trees on the way
through it in the same way. Cherry groves thin out into the woods and meadows round them: a few more cherries close by, one here and
there up to fifty blocks off, with petals under them (`CHERRY_FRINGE` in `tools/surface_temperate.py`).

**Snow.** The game snows on any windswept hill over 120 blocks and any taiga over 160, whatever lies round them. With the layout on
those biomes are a little warmer (`land_climate`, 0.3), so that snow begins at the layout's own line.

**In a world begun before 0.46.0** new chunks follow the layout and old ones stay as they are, so a border can show where they
meet. Only the biome changes there, not the shape of the ground. With `surface.landLayout` off in the world's settings new
chunks go on as before.

`/depths land` also prints the layout's place and measures under you. `LandLayoutTest` lays the shipped chart over made-up climates.

**Changed beside it.** Cave mouths in the prairie, the thorn scrub and the moor have rims of their own (`tools/cave_rims.py`). Rivers no longer
get Immersive Weathering's silt: a chunk made later ran its patches into the finished bed next door, in dark strips along the borders. The
Rocky Desert's gravel lies only on level ground, as it showed as grey spots on steep slopes.

On seed `8675309`, from a camera in the air (spectator):

| `/tp` | What you see |
|---|---|
| `/tp @s 5760 134 12520 118 9` | A headland of sandstone and red cliffs before the badlands. In 0.45.9 it was grey, with turf and pink thrift on it |
| `/tp @s 5300 187 -7300 -135 16` | Badlands that grow wooded toward a savanna. In 0.45.9 a wedge of pale dunes lay here between the red rock and deep green woods |
| `/tp @s -3650 250 6700 -40 15` | Grey peaks with cherry trees on their ledges. In 0.45.9 snow and blue ice lay here right over a brown savanna |
| `/tp @s 5700 180 850 -35 20` | Snowy firs, and a moor breaking up into snow along a river. In 0.45.9 an oak forest stood right against the snow here |
| `/tp @s 7942 107 13040 90 17` | Tallgrass Prairie, oaks and acacias mixed |
| `/tp @s -3033 103 5694 119 22` | Thorn Scrub, the turf breaking up into sand between a savanna with baobabs and the desert |
| `/tp @s -4784 95 6848 90 19` | Frost Moor, wide swathes of heather with few spruces and dark tarns |
| `/tp @s 2987 98 9055 135 21` | Frost Moor breaking up into snow |
| `/tp @s 6166 101 12266 -112 10` | Red Cliffs below wooded badlands |
| `/tp @s 5162 122 12928 90 13` | Sandstone Cliffs over a reef |
| `/tp @s 5786 108 8816 90 13` | Snowy Cliffs, icebergs beside them |
| `/tp @s 9110 114 10890 -112 7` | Fern Cliffs below a jungle |
| `/tp @s 4223 74 12899 -120 14` | A Red River under a banded wall |
| `/tp @s 3416 74 13339 60 14` | A Desert River with date palms |
| `/tp @s 2420 74 13458 90 14` | A Savanna River between baobabs |
| `/tp @s 7819 97 15199 135 21` | A Jungle River, bamboo down to the water |
| `/tp @s 3450 167 11198 -45 22` | Cherry trees thinning out into an oak wood |

The routes in the sections above were walked before the layout, so some of them pass through another land now. With `surface.landLayout` off a new
world has the lands they describe.

### One savanna, one swamp (0.46.2)

Taran, 27 Dec 2026: "Can you please make savannas and swamps look more cohesive?" Read as two families, each of which
should look like one land: the savanna with its woodland, wetland, plateau, steppe and thorn scrub, and the swamp with its
cypress woods, marshes, fens and mangroves.

**What was in the way**

* **The colours never arrived in single-player.** Embeddium replaces `Biome.getGrassColor` and `getFoliageColor` with
  methods that read the biome's own `specialEffects`, which Forge's modifiers do not touch: they fill
  `ModifiableBiomeInfo` beside it. So every land of Minecraft's that a `biome_looks` modifier colours, 49 of them, showed
  vanilla's grass and leaves next to sub-biomes in Esoterra's. A dedicated server sends its players the finished biome, so
  the test rig always looked right. `BiomeLooksModifier.settle` now writes the finished effects into the biome when a
  server starts. **Look at a change of colour in a single-player world, never only on the rig's server.**
* **Every part had colours, water and ground of its own**, chosen one land at a time. The table has the widest distance
  between any two parts of a family, in steps of red, green and blue (`LandFamiliesTest` holds the limits):

| | Savannas 0.46.1 | 0.46.2 | Swamps 0.46.1 | 0.46.2 |
|---|---|---|---|---|
| Grass (in single-player, as meant) | 83, 55 | 22 | 55, 72 | 49 |
| Leaves (the same) | 91, 41 | 19 | 104, 95 | 44 |
| Water | 24 | 0 | 122 | 37 |
| Sky | 0 | 0 | 158 | 84 |
| Fog | 0 | 0 | 174 | 90 |

* **Caves' biomes came up into the swamps.** `wet_land` lays a swamp's ground at the water's level, ten blocks and more
  under what the pack left at a hill's foot. The Root Vaults and the pack's dripstone caves, which keep their distance
  from the pack's ground, lay open there, and their turquoise or bright blue water ran in a band across the swamp's. A
  swamp now keeps its own biome from eight blocks under the sea's level up (`DeepBiomeResolver.swampSkin`).

**The savannas** (`SAVANNAS` in `tools/surface_dry.py`) run from a warm yellow green in the thorn scrub and the baobabs to
a cooler one in the wetland and on the heights, over one blue water. All of them have the same outcrops of stone, two to
four boulders leaning together, the same termite mounds, scrub and drifts of tall grass. Baobabs, acacias and the
plateau's windbent trees stand a little way out in the next part (`stray_baobabs`, `stray_acacias`,
`stray_windbent_acacias`), and a pool or two lies just outside a wetland (`stray_pools`, `near_land` with a sub-biome's
own name). A wetland's pools get smaller toward its edge, by the share of the ground 22 blocks round that is not wetland.
Immersive Weathering's sheets of clay and sandy dirt are out of all of them.

**The swamps** (`SWAMPS` in `tools/surface_wet.py`) run from the cypresses' dusk to the mangroves' daylight in one order,
in grass, leaves, water, sky and fog: cypress swamp, reed marsh, Mistfens, swamp, mangrove swamp.

* *Water.* One dark slate water over one bed, mud with a little clay (`WetLandFeature.swampBed`). `marsh_edge` lays it
  under every shallow of the marshes and the cypress woods, under lilies and roots too, where Immersive Weathering's brown
  silt had shown through as bare flats.
* *Trees.* The open swamp's oaks and the mangroves wear the cypresses' hanging moss, not vines, and there are half as many
  oaks. Cypresses, willows and snags stand out in the next swamp, fewer of them (`STRAYS`), so none ends at a line of
  trees.
* *Plants.* All four lands read the same noise fields (`MarshPlants`), so a bed of reeds, a raft of duckweed or a drift of
  cottongrass runs on over a border, and each land only says how much of each it has. Under a crown the cypresses' floor
  grows whichever swamp the tree stands in.
* *Air.* Mist lies over all of them, thickest in the cypresses and the fens, and a few fireflies leave the fens at night.
  The mist has a shader of its own (`shaders/core/swamp_mist`, `SwampMist.register`). The game's particle shader leaves
  out whatever is fainter than a tenth. That hid more than half of each patch and ended it along an edge, plain to see on
  the dark water. A shader pack draws the particles itself, so with one the edges stay.

| Of 1000 columns (seed 8675309, about 63,000 looked at) | Cypress | Marsh | Fens | Swamp |
|---|---|---|---|---|
| under leaves, 0.46.1 | 920 | 210 | 370 | 650 |
| under leaves, 0.46.2 | 920 | 300 | 390 | 470 |
| water over mud or clay, 0.46.1, of its water | 30 | 60 | 880 | 790 |
| water over mud or clay, 0.46.2, of its water | 880 | 970 | 980 | 980 |

The colours, the mist and the fireflies change in every world at once. Trees, plants, beds, boulders and the caves' water
change only in chunks made from now on.

On seed `8675309`, spectator:

| `/tp` | What you see |
|---|---|
| `/tp @s -3104 142 5734 0 26` | Baobab woodland, wetland and plain savanna meet. Baobabs and pools stand on both sides of the lines |
| `/tp @s -3104 133 5978 180 26` | The same place from the plain savanna, which was orange clay up to a line |
| `/tp @s 32 180 -1410 180 24` | Plain, plateau and high steppe up one mountain, the thorn scrub's sand to the left |
| `/tp @s -2352 125 7434 180 26` | Open swamp, fens, cypress woods and a marsh in one view |
| `/tp @s -2397.5 69 7417.5 150 6` | Low over the open swamp's water |
| `/tp @s -2645 100 7275 180 38` | The hill's foot where the turquoise band was |

### What the lands sound like (0.49.2)

Taran, 30 Dec 2026: "Can you add subtle atmospheric sounds to overworld biomes?" Nothing in the pack gave the surface a sound of
its own but the rain's. Now each land has a soft one, from what stands round you rather than from its name on the map: the leaves are as
loud as there are leaves near, the sea as near as it is. So one land fades into the next as you walk, and a clearing, a
village or a wood you planted sounds like what it is. Other mods' lands work the same way.

**What plays, and where**

| Sound | Where and when |
|---|---|
| A breeze, and grass stirring in it | Open land: plains, meadows, prairie, savanna, tundra |
| Leaves rustling | Under and beside any broadleaved trees, and bamboo |
| The deeper sigh of needles | Among firs and spruces |
| Broad wind | High up on open slopes, ridges and peaks, and at the bare edge of a cliff or a hill |
| Still, warm air | Deserts and badlands, their cliffs and rivers |
| A far chorus of crickets | Dry nights in every land from the birch woods to the savannas. None in the firs, the moors and the snow, none in the rain |
| Frogs far off | Swamps, marshes, fens, mangroves, bogs and oases at night, and more softly on a rainy day |
| Insects in the trees | Jungles, day and night, most at night |
| The sea, and waves running up the shore | Along every coast, thinner inland, and only a wash out on the open water |
| Water lapping at the bank | Lakes and rivers within about 15 blocks. Never at a ditch or a well |

And now and then, each set where it happens:

* An old tree creaks as a gust leans on it: dark forests, old growth, Old Oakwood, cypress swamps, the Mistfens, windbent pines.
* Snow slides off a bough near you, and a little of it is seen to sift down.
* Something big booms far off over a cypress swamp or the Mistfens at night, once in a minute or three.
* One cricket sings from the grass on a warm night, and goes quiet when you walk up to it, as in the caves (`nearCrickets`).

**The wind.** All the winds rise and sink with the same gusts, the same for everyone in a world. A gust takes several seconds to come,
half a minute or more lies between two, and at times the air lies all but still. Rain and storms make it blow harder, snow on
the ground and the boughs takes the edge off it.

**Indoors and underground.** Forty-four ways up from your head are looked along, two a tick, to see how much of the sky is open to you.
Behind walls the sounds fade away, but for a little of the deep ones (the sea, the heights, the desert) wherever daylight gets in. A
wood's leaves let everything through. Under the ground and under water there is nothing of them.

**How soft.** At their fullest in fair weather, in a gust or with a chorus all round, they are softer than the crickets in a small
Upper Cave, and about half as loud to the ear as those in a big one. Between the gusts the wind is softer again, and in a lull it
all but goes. A storm makes it some 4 dB louder, under the game's own rain.
The loops are 40 to 60 seconds long and have no ends to hear. Nothing in them whistles, hisses or chirps by itself.

| In dB(A) under full scale, worked out from the files and checked against recordings made in the game | |
|---|---|
| A wood by day, in a lull, mostly, in a gust | 58, 51, 46 |
| Crickets, frogs or insects at night | 46 to 44 |
| The heights, mostly and in a gust | 48, 44 |
| The sea at the waterline | 43 |
| For comparison: the caves' crickets, in a small cave and in a big one | 42, 36 |

**Settings**, in `esoterra_depths-client.toml` under `sounds`: `landSounds` turns them all off; `landWindVolume`,
`landCreaturesVolume` and `landWaterVolume` set how loud the wind, the crickets, frogs, insects and the far call, and the sea and the lakes are
(0 none, 1 as made, 2 twice that). The game's own Ambient/Environment slider holds all of them.

**For pack makers.** Seven biome tags, `esoterra_depths:sounds/…`, say what blocks cannot: `dry`, `jungle`, `frogs`, `old_woods`,
`deep_swamp`, `sea` (its water has surf) and `quiet_nights` (warm, but no crickets). A sub-biome joins its parent's. The block
tag `esoterra_depths:needle_leaves` holds the leaves that sigh instead of rustling. `tools/surface_sounds.py` writes them all.

**How it works.** `client.LandSurvey` looks at 150 columns round you in a fixed pattern out to 62 blocks, five of them a tick;
`client.LandMix` turns what it finds, the hour and the weather into volumes, never more than four loops at once, as the game can
stream only eight sounds; `client.LandSounds` plays the loops and `client.LandCalls` the small sounds. All of it runs on each player's own
game. The files are the mod's own, made by `tools/synth_surface_sounds.py` and measured against public domain recordings of
real wind, surf and frogs, none of which is in the mod.

### The caves take after the land over them (0.46.3)

Taran, 28 Dec 2026: "Can you please give some more focus to the upper caves now that the biome overhauls are done? I
really like how they're looking so far though." Read as: leave the caves that look good alone, and find the dull ones. A
walk under twelve lands on seed `8675309` found two:

* **Under the dry lands** a cave had nothing of the land over it. Red badlands stood on grey stone, and the ordinary
  caves in it grew the same green moss and azaleas as under an oak wood.
* **The halls over the old floor**, y -64 to about -25, are the widest of all the ordinary caves, most of them with a
  lake in them, and were bare black rock.

Both now take a look from where they lie (`world.terrain.LandCaves`). Shapes, water, Tectonic's rivers, the Root Vaults
and the great set pieces are as they were.

**Painted Caves** (`painted_caves`), under deserts, badlands, thorn scrub, the red and the sun cliffs and the dry
rivers:

* *The rock* (`PaintedRock`) is painted through and through, not only where a cave shows it: one body of layers from 18
  blocks under the ground down to a wavy contact with the deepslate about 39 blocks over the old floor. A layer sags and
  swells over a few hundred blocks, swirls over some fifty and ripples over a dozen, and no two are the same thickness,
  so none repeats or lies level for long. Every depth holds its share of each colour, in every world
  (`PaintedRock.EVEN`). Under sand: cream sandstone and white clay with seams of ochrum, orange, pink
  and a little light blue. Under the badlands: white, orange, red, pink and magenta. The oasis hollows, the pack's canyons
  and every tunnel between them are cut from the same layers, so a colour runs on from one cave into the next. The blobs
  of ochrum under the deserts keep their place, with the palest layers drawn through them.
* *Selenite* grows over the palest layers, on ceilings more than on floors, big crystals in the middle of a patch and
  buds round them (`CrystalPatchFeature`). Its light, 4 for a bud to 12 for a cluster, is what shows the colours. It is as
  soft as gypsum: a hand breaks it off whole.
* *The light* is near white instead of the brown of Minecraft's dim light, and the dark between the crystals is lifted a
  little, as pale rock throws light on, so the layers show in their own colours right across a hall
  (`CaveAtmosphere.LIGHT_TINT`, whose sixth number is that lift). A torch still brings warm light.
* *Shores.* Some of the pools have sand laid along the water, with oasis grass, a few fan palms and dune lilies on it
  (`OasisShoreFeature`), and others are bare rock. Crystals lie under the water too, and no magma. Sand and red sand lie
  in broad drifts in the hollows of the floors, with a dead bush here and there. A little dust trickles from the layers,
  and crickets sing.
* *Gardens.* Where the plant caves grow strongest (`PlantCaves.HEART`), one cave in five or six under a dry land, the
  lush cave stays, with its moss, vines and clay pools on the coloured layers. More than half of the caves there were
  lush before. For the moss the painted rock is in Minecraft's `moss_replaceable`, so bone meal on a moss block spreads
  moss over sandstone and terracotta beside it too, as over stone.
* The deserts' fossils (Minecraft's `fossil_upper`) lie in the painted rock and show in the walls of its caves.

**Glowworm Caverns** (`glowworm_caverns`), in the dark rock under that contact, in every land that is not cold; one
stretch in six stays bare, and lush caves that reach this deep keep their places.

* *The glowworms* hang under every ceiling with five blocks of air below it, one to three handfuls to a block, as thick
  as `GlowwormSky` has them: a thin scatter of lone lights nearly everywhere, and a winding band in which they crowd in
  clouds with dark lanes between, as in the Milky Way. They lie thicker over water. Each handful is a few cubes a pixel
  or two wide and always bright, with a beaded thread of silk under it, so that it is a point of light from across the
  lake and an animal from close by. One takes them with any tool and hangs them up again, up to three handfuls together.
* *The lakes mirror them* (`client.render.GlowwormMirror`). Minecraft's water mirrors nothing, and a night sky over black
  water looks like half a picture, so each light within 84 blocks is drawn a second time where a mirror would show it, a
  little drawn out and trembling, and brighter at a low angle. `caves.glowwormReflections` in the client config turns it
  off, and a shader pack does too, whose water has reflections of its own. The Deep Gardens' oil mirrors them too since
  0.48.2 (see "The gardens' looks").
* *The light* on the rock round them, 5 for one handful to 9 for three, is their own light blue instead of the brown of
  Minecraft's dim light, and so is the dark between them. A torch still brings warm light (`CaveAtmosphere.LIGHT_TINT`,
  whose fifth number is new).
* *The rock* keeps the same folded layers in deepslate, tuff and smooth basalt, so the walls show some grain close by.
  Pale lime rims lie along some of the shores (`LimeRimFeature`). Magma, orange under the water, and glow lichen are left
  out.

Both are on in new worlds and have a switch each, `paintedCaves` and `glowwormCaverns` under `upperCaves` in
`esoterra_depths-world.toml`. Old worlds get them in chunks made from now on. The light blue water of the oasis hollows,
turquoise before, changes in every world.

Numbers, on seed `8675309`:

* The palest layer holds 21 to 56 % of the painted rock over 200 worlds. By its noise alone it held 6 to 67 %, over 55 % in
  one world of eleven.
* A 128-block square of badlands grows 3 blocks of selenite a chunk and, in its gardens, 42 of moss, one of desert 14 of
  selenite, and one of savanna lakes 19 of glowworms.
* Making the chunks takes no longer than in 0.46.2 (96 by 96 blocks each, one run of each build: desert 31.3 s then
  30.9 s, savanna lakes 38.0 and 35.6, badlands 31.3 and 29.5, oak forest 31.8 and 30.2), and `/depths samechunks` finds
  the same blocks whichever way a chunk is made.

*Ores.* Minecraft's own ores lie in the painted rock as they did in the stone (`stone_ore_replaceables`), and now and then
in the Sun Cliffs' faces of smooth sandstone. Esoterra: Core has its own list of rocks for its ores, and up to Core 0.158.0
five of the painted ones were missing from it, so its coal seams and red beds broke off at each. Core 0.159.0 adds them.
Counted between y -25 and 70, 64 chunks each: badlands held 454 ore blocks a chunk in 0.46.2, 180 in the painted rock with
the older Core and 447 with 0.159.0, a desert 82, 55 and 80. Core's tin, zinc, lead, chalcopyrite and pyrite lie in no
sandstone or terracotta, so under a dry land they start below the contact.

On seed `8675309`, spectator:

| `/tp` | What you see |
|---|---|
| `-617.5 -9 -1071.5 30 -12` | a garden in the painted rock under badlands: moss, vines, crystals and pools among the layers |
| `-541.5 -8 -1110.5 30 -12` | folded layers round a painted cave, lit by selenite |
| `-556.5 30 -1104.5 270 -12` | an oasis hollow cut from the same layers |
| `-1756.5 -18 -1246.5 210 4` | a painted cave under a desert, over a green pool |
| `-12.5 -51 -1096.5 120 -12` | a glowworm lake under a savanna |
| `-3.5 -52 -1116.5 90 -6` | the same lake from low over the water, lights mirrored in it |
| `-56.5 -50.6 -1087.5 0 -28` | glowworms from close by, with their threads |

### The caves under swamps and rivers (0.49.3, calmer since 0.51.3)

Taran, 30 Dec 2026: "Can you make it so that caves near the surface in swamps and rivers have their own look and
dripping water?" The first answer (0.49.3) gave each a rock of its own, peat and clay under the swamps and swirled
marble along the rivers, pools from wall to wall and water running down the walls. Taran, 1 Jan 2027: "Those are both
bigger changes than what I was hoping for. Can you get rid of the flowing water and river marble and give the river
caves some shores to walk on? Riverworn Caves should mostly look like the caves of the climate they're in. I'm
conflicted about the Foxfire Hollows because they look good but I don't like how different they are to everywhere else."
So since 0.51.3 neither has rock of its own: both are the caves of their land, with still pools, shores, dripping water
and a few plants on top.

`world.terrain.WetCaves` says where they lie: from 6 blocks under the ground to about 48 under the water, under every
kind of swamp, and 9 to 27 blocks out under the banks of every river, all with edges that stray. Sinkholes, rifts, halls
and Tectonic's underground rivers keep their own looks.

**Along the rivers** the caves take the biome of their climate (`DeepBiomeResolver.riverside`):

* *What grows there stays*: lush caves, dripstone caves, the Frost Fern Grotto, Root Vaults.
* *What the pack leaves bare* becomes Root Vaults, whose water is now light blue in every world (it was turquoise);
  under cold land frozen Root Vaults; under deserts and badlands the Painted Caves wherever the rock is painted; and
  under jungles, from 18 blocks down, lush caves.
* *River crowfoot* (`RiverCrowfootBlock`, light 9) grows on some of the pools, white stars on light blue water, with
  sedge on the shores and ferns on the walls over them. None of them in the cold.
* The biome `riverworn_caves` is left for the chunks that have it. New ones don't.

**Under the swamps** the **Foxfire Hollows** (`foxfire_hollows`) are Root Vaults with a swamp over them: the vaults'
stone, dirt and moss, their ferns, ivy and roots, under any ground.

* *Foxfire* is the light: a fungus of dead wood that glows a faint green for real. Small caps in steps on the walls and
  roots, bonnets on the floors, buttons under the ceilings, all in a net of glowing threads (`FoxfireBlock`, light 8).
  It grows in gardens some ten blocks across with dark between them.
* *The pools* have a swamp's dark green water, with duckweed on some, and shores of mud and peat. Moss and roots hang
  from the ceilings. Peat burns in a furnace for 20 seconds, digs with a shovel, and things grow on it.

**Ponds and shores** (`world.terrain.CavePools`, laid by `WetCavePoolsFeature` before Terrain Slabs lays its half
steps):

* Ponds of still water, up to nine blocks across and one or two deep, lie in the open parts of a cave, a dozen blocks or
  two from one to the next (`WetCaves.pondRank`) and never within two blocks of each other. Where a floor is uneven the
  water lies level with the pond's middle: what is a step higher is cut down, what is lower fills, and a step down
  beside it is banked up, so none of it runs out.
* Along one wall of a passage a shore stays, two to four blocks wide; on the other the water may lap at the rock. That
  side changes from one stretch to the next.
* No pond cuts a cave in two: where one would lie from wall to wall, a strip along the shorter wall stays dry. Passages
  under four blocks wide have none.
* The pack's own water gets shores too where it is four blocks wide or more and no more than three deep, and the lush
  caves' own clay pools leave the shore along one wall dry (`WaterloggedVegetationPatchFeatureMixin`). Where one of the
  pack's lakes would spill over its edge into a deeper cave, its outermost blocks are a bank instead.
* The ground by the water goes by the land: sand and gravel, in the cold gravel, in the dry lands their own sand, under
  jungles clay and mud, under swamps mud and peat.
* Each chunk lays its own blocks by what the rock was before any ponds, which the last two thousand chunks or so are
  remembered by, so it comes out the same whichever chunk is made first.

**The water drips** (`client.CaveDrips`), in all of these caves but the frozen ones:

* A drop gathers under the ceiling, stretches, falls, and makes rings on still water or breaks into beads on rock. Where
  it drips and how often hangs on the block alone (`DripSpots`), so a spot goes on dripping when one comes back and
  every player sees the same ones: 4 or 5 of a hundred blocks of a level ceiling, 16 of those that hang lower than their
  neighbours, 24 of the ends of moss and roots, each every 2 to 10 seconds.
* *It is heard where it lands*, softly, in vanilla's own dripstone drips: most of the drops at one's feet, few of those
  farther off, none beyond 18 blocks. The drips that were taken out of the upper caves in 0.38.3 came from nowhere and
  had once rung like birds. No crickets sing in the Foxfire Hollows.
* The tunnels Tectonic's underground rivers run through drip too, about half as much, and are otherwise as they were.
* No springs open in any of them (`SpringFeatureMixin`): nothing flows but the rivers themselves.

In chunks from before 0.51.3 the marble turns into stone, blocks and items, and the water on the walls goes
(`ERRemaps`); their peat and their pools stay as they are.

Settings: `foxfireHollows` and `riverwornCaves` under `upperCaves` in `esoterra_depths-world.toml`, for chunks made from
then on, and `caves.drips` (0 to 4 times as many, 0 for none) and `caves.dripVolume` (0 to 2) in the client's.

On the seed 8675309, all in new chunks:

| What | Command |
| --- | --- |
| A Foxfire Hollow with a dark pond, moss and foxfire all round | `/tp @s -2054.5 23 7653.5 270 4` |
| The same from its other end | `/tp @s -2040.5 23 7653.5 90 4` |
| Foxfire and hanging moss round a great root | `/tp @s -1928.5 45 7747.5 120 -12` |
| A river cave in temperate land, green as its Root Vaults | `/tp @s 261.5 41 20.5 210 4` |
| A pond with crowfoot and a shore of sand | `/tp @s 246.5 41 49.5 150 4` |
| Ponds along a deeper passage | `/tp @s 256.5 23 -67.5 120 5` |
| A river cave in the badlands, its ponds under selenite | `/tp @s -336.5 23 -1181.5 -23 5` |
| One under a jungle, moss and berries round its pond | `/tp @s -1683.5 35 3477.5 -82 19` |
| An underground river of Tectonic's, dripping | `/tp @s 216.5 64 158.5 203 -4` |

### Caves of the elements (0.47.0)

Taran, 28 Dec 2026: "Can you add the new cave biomes to Depths based around elements? Focus on looks first, then gameplay
and realism. I don't want to make it required but assume depths will be played alongside this mod" (Esoterra: Core), and
"Can you also add a mushroom to the Deep Gardens that emits UV light?" Six biomes, each made of one element or of a few that
nature puts together, in the minerals they really come in. Everything in them is rock or crystal to build with and drops
itself (`ERElements`). With Esoterra: Core its machines take them as they are, and its own ores for these elements stay out of
the world; without it they are only beautiful.

**In the Blue Reaches**, each 600-block cell plans one of each of two (`NetPlanner.elementCaves`): right after the rift, whose place
they leave alone, and before the deep dark, which fades round them. They are rooms of the network, on its ways.

* **Kunzite Halls** (`kunzite_halls`; lithium). 76 to 92 blocks across and 34 to 40 tall, in white cleavelandite and
  graphic granite (feldspar grown through with rods of quartz that look like writing), round a pool two or three deep. Six
  great crystals (`GreatCrystals`), the longest 42 blocks in a typical hall and 49 at most, rise from one side over the
  water, some to the other wall: pink kunzite, one green hiddenite and one white spodumene, all the same mineral, which
  really grows crystals like felled trees (42 feet, at the Etta mine in South Dakota). Each has a fan of lesser ones round
  its foot, more grow from the walls, the shore and the pool, and a crust of buds and clusters thins out round them. The pink
  and the green ones give light 15 and glint, and the light round them is theirs instead of the brown of Minecraft's dim
  light. No crystal stands in a way or low over it.
* **Lepidolite Grottoes** (`lepidolite_grotto`; rubidium, caesium). 26 to 32 across and 13 to 17 tall, within 40 blocks of a
  hall's wall. Lilac mica with books of it standing out of the walls, square blocks of feldspar and mica in relief, kunzite
  in clusters, and to one side of the way a heap of pollucite as big as a cottage, which carries the light (12).
**In the Wasteland's Ash Hollows** (since 0.48.6; Taran, 29 Dec 2026: "Can you please move the Pitchblende Hollow to the Ash
Hollows in the wasteland?" In 0.47.0 it was a room of the Blue Reaches, and from 0.48.0 one of the Deep Gardens), every
patch of ash has one (since 0.48.8; Taran, the same day: "Can you make it so that every ash hollow is guaranteed one reactor pool?
I think it makes sense because the pool explains why there's no plant life growing there.").

* **Pitchblende Hollows** (`pitchblende_hollows`; uranium, and what it decays into). 40 to 65 across and 13 to 23 tall. Lumps
  of black pitchblende in the ash's own tuff and smooth basalt, each rimmed in gummite, orange and yellow, with sklodowskite's
  yellow needles (light 7) and torbernite's green plates (4) in patches of their own. Reactor Pitchblende lies in the bed of the
  pool in a ring of clay, as at Oklo: water slowed the neutrons and set it going, its heat boiled the water off, and it stopped
  until the water came back, half an hour on and two and a half off. Here a turn is five minutes on one clock for the whole
  world, and it is awake for the first fifty seconds of it: blue light runs through its cracks, the water over it glows and
  bubbles, it hums and steams. It wakes anywhere with water beside it, and a comparator reads it.
  The ash lies round the pool now: the place of the pool is chosen first, one to each 500 by 500 blocks, and the refuge is the
  ground it has killed (`PitchblendeHollow.ash`), one patch in one piece, 130 to 240 blocks across, its edge wandering, with some
  Wasteland left between two neighbours. Before 0.48.8 the ash was a noise of its own: seven patches to a square kilometre, most
  of them small, and three in four without a pool. Now there are four, all of a size to walk about in, over 8 % of the layer
  (7.5 % before). A patch reaches through all the layer's storeys, and the pool lies on one of them. In a Wasteland set to so few
  rows that no pool fits, there is no ash either.
  Where one lies is a function of the seed: of up to 900 places in its cell it takes the first good one
  where one sheet of the Wasteland's tunnels lies within 7.5 blocks of level, two of its tunnels or more come to the
  room's rim, which are its doorways, and the sheets over and under it leave it room. It keeps off the lowest sheet, whose rows
  the Basalt Galleries share, and the rows under the Deep Gardens that the green vents' throats come out in, so no way down has
  to give way. `WastelandField.fineBlocks` cuts it out of the finished rock block by block. Its pool is the only water in the
  layer, and nothing hunts in it, as nothing does in the ash. The nearest is about 205 blocks away in the median, 320 in nine
  cases of ten; there are 4 to a square kilometre (1.7 to 1.9 in 0.48.6, 2.6 while they lay in the Gardens).

**In the Basalt Galleries**, three of the halls between the Caldera, the Causeway and the Basalt Rifts in nine are made of
ore, one in nine of each (`GalleriesLandscape.reef`), with the walls round them. Their shapes are the halls' own, and so is
the lava cycle, whose reset takes back what grows there and puts mined ore back as basalt, as everywhere in the Galleries.

* **Chromite Reefs** (`chromite_reefs`; chromium, and platinum, palladium, rhodium and ruthenium). Black chromitite and white
  anorthosite in folded bands from the floor to the vault, as at the Dwars River in South Africa, with green uvarovite and
  rubies on the black. One seam a block thick, speckled like brass and silver, runs all through a hall, as the Merensky Reef
  runs under a whole country: that is the Platinum Reef.
* **Nickel Falls** (`nickel_falls`; nickel). Pentlandite sank out of the melt as a liquid metal: it runs down the walls in
  sheets, hangs from the vault and lies in heaps, with molten seams down the middle of the falls (light 11; they burn whoever
  stands on them) and an apple green crust of nickel bloom along its edges.
* **Cobalt Gardens** (`cobalt_gardens`; cobalt). Beds of cobalt bloom along dark, rosy veins of cobaltite. A cobalt salt holds
  water while it is cool and is pink with it, and heat drives the water out and turns it blue, so the bloom tells the time
  of the lava: pink in the calm, turning in its last two minutes, violet under the warning and blue as the lava climbs, a
  bed at a time (`CobaltHeat`). Lava, fire, a lit campfire or magma within two blocks turns a bloom blue anywhere. Its light
  goes from 4 to 10, and a comparator reads it in steps of five.

**Blacklight Caps**, in the Deep Gardens: violet mushrooms that give off ultraviolet. Until 0.48.1 a feature of their own
strewed groves of them over the finished caves, in 0.48.2 they grew all through the gardens, and since 0.48.3 they have
small groves to themselves, on floors, on walls and as giants (see "The gardens' looks"). What can be seen of their light is
5. With Esoterra: Core each is an ultraviolet lamp for the blocks round it (`esoterra_core:gives_ultraviolet`), and shines in
the hand too, and under two huddles in five lies one of Core's hidden ores, scheelite, which looks like the rock until
ultraviolet falls on it. Bone meal brings up one or two more beside a cap.

*Ultraviolet.* With Esoterra: Core's lamp or a cap by them, kunzite and selenite glow and go on glowing for a while after,
spodumene, ruby and sklodowskite glow, and hiddenite and torbernite stay dark, as the real ones do. A texture glows if a
picture named after it with `_uvglow` stands beside it (`_uvglow_lingers` for the afterglow).

*Radiation.* With Esoterra: Core the ores of the hollows are radioactive and seep radon, more than its own ores in the rock,
and the awake reactor is something to keep away from. `data/esoterra_depths/radioactivity` holds the numbers.

Numbers:

* In 180 cells over five seeds every hall has its six great crystals. In 108 cells there are 108 halls and 108 grottoes.
* Every one of 6400 cells over four seeds has a hollow, and every patch of ash in 27 square kilometres over three seeds has
  one pool. Finding its place takes 5 ms a cell, 50 at worst, once.
* The rock of a whole chunk takes the Blue Reaches as long as before and the Galleries about a millisecond more.

On seed `12345`, spectator:

| `/tp` | What you see |
|---|---|
| `392.5 -184 393.5 -184 -8` | a Kunzite Hall from the shore of its pool |
| `433 -182.6 319 -130 6` | the Lepidolite Grotto beside it: the heap of pollucite, with kunzite at its foot |
| `336.5 -572 184.5 0 8` | a Pitchblende Hollow in the Ash Hollows, over its pool (`-380.5 -598 108.5 0 8`: another). The reactor wakes whenever `/time query gametime` is a multiple of 6000 |
| `-320 -691.6 180 70 -14` | Nickel Falls (first `/depths lava set calm`, then `/depths lava freeze`) |
| `242 -729 -113 47 -8` | a Cobalt Garden: pink in the calm. `/depths lava set rise 3` turns it, for players who are not spectators |
| `-66 -722 -252 103 -13` | a Chromite Reef |

### Plants of the deep dark (0.51.1)

Taran, 1 Jan 2027: "Can you add some more sculk themed plants to give some more atmosphere to the Deep Dark and Spires' ancient
cities?" and, with Spires 0.5.0: "Spires was updated in another conversation to overhaul ancient cities."

Six plants, drawn in the game's own sculk and bone colours (`tools/sculk_plants.py`: pictures, models, looks), registered in
`ERSculkPlants`. A tall feeler's stalk is on a sheet of its own, and since 0.51.2 on a second one across it that follows the
stalk piece by piece (`_side`), so that it is a stalk from every side and never a thread:

| Plant | Blocks | What it is | How it breaks |
|---|---|---|---|
| Sculk Feelers | `sculk_feelers` | a sensor's tendrils as ground cover, in four looks | built over like grass, drops to shears |
| Tall Sculk Feelers | `tall_sculk_feelers` and `_plant` | the same on stalks with rolled-up ends; bone meal grows them up to 8 blocks | drops itself |
| Hush Lily | `hush_lily` | bone petals round a small light (light 6), in three looks | drops itself |
| Ribfern | `ribfern` | a fern whose fronds are ribs, in two looks | drops itself |
| Sculk Shroud | `sculk_shroud` and `_plant` | torn skin hanging in strands, climbed like vines; bone meal grows it | drops itself |
| Sculk Ears | `sculk_ears` | small cups on a wall, their hollows turned to the room, in three looks | drops itself |

**Where they grow** (`world.feature.SculkGardens` plans, `SculkPlanting` reads the chunk and plants). All of them root in sculk
blocks and nowhere else, so they follow the sculk: in the natural halls, and in the part of a city of Spires that it has taken.
What the sculk has left alone stays bare. No sculk is laid for them.

* Feelers lie in drifts about ten blocks wide with open ground between them, over about a quarter of the sculk's floors. In the
  middle of some drifts they grow tall, one block at a grove's edge and up to six at its heart.
* Hush lilies stand alone or in groups of up to ten, some fifteen blocks apart, so that from one light the next can be seen, and
  by still water.
* Ribferns keep to the feet of walls, one place in nine, never two side by side.
* Shrouds hang in groups, most from the edges of ledges, up to 11 blocks long, and end three blocks over the floor where there is
  the room for it.
* Ears open in clusters on the walls, most of them in the lowest nine blocks.
* Nothing grows beside a sensor or a shrieker, and nothing taller than short feelers within two blocks of one: what listens
  must be seen. Lilies, ribferns and groves need level ground, and leave a wall's narrow steps alone.

It is no biome feature but the last step of a chunk's decoration (`mixin.SculkPlantingMixin`), because Spires lays a city at the
end of it, over whatever stood there, and keeps other features out. It works the same with any mod that lays sculk in the Blue
Reaches by then. The game's patches of sculk run on over a chunk's edge into chunks that were planted before, so each chunk plans
the nearest 8 blocks of its neighbours again with its own. Everything is a function of the place and the seed, so nothing is
planted twice and no edge shows (`SculkGardensTest`). A chunk without sculk costs a look at its sections' palettes, one with sculk
about two milliseconds, a third of a percent of a new chunk's work.

**They answer to sound.**

* *Ripples* (`client.SculkRipples`): every sound of a player, a creature, a block or a record player in the world starts a ring
  there, which runs out at 0.7 blocks a tick and lights each plant as it passes. The louder the sound, the brighter the ring and
  the farther it goes: 8 blocks for a step, 14 for a voice, 32 for a Warden's. Nothing in the world changes and the server takes
  no part. Each picture that lights up has a second one, `<name>_lit`, that is added over the plant. There are at most 24 rings at
  a time, and nothing farther than 64 blocks is lit. `caves.sculkRipples` in `esoterra_depths-client.toml` turns them off. They
  come from the sounds the client is told of, so they also show with the volume turned down.
* *Hush lilies* (`HushLilyBlock`, `HushLilyBlockEntity`) hear what a sculk sensor would hear within 12 blocks, by the same rules:
  sneaking and wool keep it from them. They fold and go dark as the ring reaches them, the nearest first, and open again after 8
  to 11 quiet seconds. They give no redstone signal, they don't wake a shrieker, and they make no sound of their own.

Old chunks keep what they have; new ones get the plants.

### The gardens' looks (0.48.3)

Taran, 28 Dec 2026, first: "Can you update the Deep Gardens so that blacklight caps feel more integrated and glowworm threads
include the new glowworms that are in the Upper Caves? Have the new glowworms and glowworm threads both reflect in the oil
pools. [...] try to keep its identity the same. I like how the Deep Gardens right now start out kind of quiet and get more
interesting as you descend." 0.48.2 answered with four kinds of garden that ran over into each other all through the lower
two bands. Then: "I really like how the blacklight caps and oil look but I think the biomes each have way too much. There are
a lot of competing styles that make the landscape look chaotic and I don't think that those type of biome transitions work as
well for the Deep Gardens as they do in the overworld. I think the giant glow caps could get an overhaul to look more like the
giant blacklight caps, as long as the blacklight caps are still distinct." And: "Can you fit blacklight cap biomes into the top
layer instead?", "Or maybe the middle layer too if it fits nicely there. Just away from vents."

So the kinds of garden are gone (the Starlit Seeps came back in 0.48.6 as rooms of their own, below), with their biomes, their fields of small chimneys and their
blended borders. The caves, the vents and the three bands are what they were. **Each band has one look**, and each garden in it
one colour, dealt by a slow noise about 120 blocks long (`GardensDress` T1, T2 and HUE_L):

| Band | Colours | What grows there | Glow mats | Grass | Glow caps | Tube worms | Glowworms | Threads |
|---|---|---|---|---|---|---|---|---|
| Seep Beds | light blue | the quiet: glowworms and threads over the oil, which mirrors them, and reeds along it | 0 | 0 | 0 | 0 | 29 | 24 |
| Chimney Halls | violet, a third light blue | bare black halls, small gardens close round the live vents, the first small glow caps, threads in the dark between | 36 | 17 | 5 | 1 | 13 | 24 |
| Vent Domes | magenta, a third violet | broad gardens of tall grass under giant glow caps, tube worms at the vents' feet; bare rock in clearings between them (`CLEARING`) | 161 | 116 | 59 | 19 | 0 | 10 |

(For every 1000 blocks of floor, `GardensGroveTest`; a giant glow cap counts with every block of its cap.) Lime keeps to the
vents that lead down.

* **Blacklight Groves** (`GardensGrove` where, `GardensGroves` what, biome `blacklight_groves`): small biomes 40 to 60 blocks
  long, one to a cell of 152 blocks in the Seep Beds and of 192 in the Chimney Halls at most, about 43 and 22 to a square
  kilometre. None in the Vent Domes. Each is one room of its own where the plan has the most open ground, up to 15 blocks
  high, with no pillars and no shaft through its floor or its roof; its pools lie in its lowest places alone. No vent stands
  within 14 blocks of its edge, no small chimney in or beside it is live, and the neon gives out 4 to 12 blocks short of it, so
  between a garden and a grove lies bare rock, and the caps begin at the line. In it stand giant Blacklight Caps so close that
  their parasols lap, huddles and rings of small ones round their feet, and shelves of them up the walls and the dead chimneys.
* **Starlit Seeps** (0.48.6; Taran, 29 Dec 2026: "Can you please re-add starlit seeps and retexture black dripstone?" Before
  that: "No vents should be in the seeps."). `GardensGrove` too (`seep`), biome `starlit_seeps`: clean-edged rooms 50 to 68 blocks
  long in the lower two bands, where the Seep Beds' quiet does not reach, about 9 to a square kilometre in the Vent Domes and 7 to
  10 in the Chimney Halls. No neon grows there and no vent's foot stands within 14 blocks. The floor is levelled into one broad
  pool, half the ground, with low islands and reeds along its shore, and over it hangs the thickest sky of glowworms in the
  layer, 430 to 510 of them and 650 to 800 blocks of thread, all of it mirrored in the oil. They keep off the groves. Dials:
  `GardensGrove` SEEP_CELL, SEEP_MIN and SEEP_MAX, SHORE, ISLE; `GardensDress` SKY_SEEP, THREADS_SEEP, LONG_SEEP, REEDS_SEEP. They cost about
  what a grove does: 15 to 21 ms a frame on a computer without a graphics card, a garden beside them 11 to 12.
* **Black dripstone** (0.48.6, `tools/black_dripstone.py`): drawn anew as typed grids. It was one tile of noisy stripes that
  repeated at every block, on floors too. Now it is flowstone that ran down like wax: four sides whose drips run on from block to
  block, three pooled faces for floors and ceilings, and spikes of the same stone (five each way) with a wet rim of light on the
  left. The drops on it shine blue under Blacklight Caps.
* **The giants** (`GardensGiants`) are built alike now: a pale stem with a wider foot, and a cap that is a shell one block
  thick with its rim turned down, so that from under it one looks up into its gills, which run outward from the stem and shine by
  themselves. The two stay apart by their shape and their light. A **giant glow cap** (`glow_cap`, `tools/vent_caps.py`) is a tall
  bell in full neon on a straight stem (up to 11 across, on stems up to 16, often with a young one or two at its foot); a **giant
  Blacklight Cap** a wide, flat, nearly black parasol with violet gills on a thin, bent one (up to 12 across, on stems up to 14).
* **Glowworm threads** hang from the glowworms of the Glowworm Caverns (`GlowwormSky`, the same winding bands and clouds): the
  most in the Seep Beds, over the oil, a few in the halls, hardly any over the bright domes. A thread breaks when the glowworms
  over it are taken.
* **The oil mirrors them** (`client.render.GlowwormMirror`). Oil is thicker and smoother than water, so it shows the glowing
  parts of the blocks themselves, bead by bead, like a dark mirror. They bend slowly as the oil rolls, and its film turns
  some of them violet. A light shows only where nothing solid stands between it and the pool. A shader pack's water has
  reflections of its own, but it takes oil for any other block, so with a pack on the oil's images are added to the
  finished picture, as the runes' light is. `caves.glowwormReflections` turns them off as it does the lakes'. The oil
  comes from Esoterra: Core: without it the seep pools stay dry, as before.
* **One air and one light** for the whole layer (`CaveAtmosphere`): the biomes share one fog and one cool blue violet dusk, so what
  tells the levels apart is what glows there. Everywhere under the ground the colours of the air and the light now change softly
  (`AirColours`; Taran: "I think the camera color shifts are way too noticeable when you move between different locations"): they
  are read from up to 18 blocks round the camera, so the next place's come in over some 30 blocks of way, and follow with a time
  constant of 2.5 seconds, where they were read from 4 to 6 blocks off and followed in a third of a second. The fog's
  brightness no longer jumps with the light in the camera's own block. A camera that is moved 32 blocks at once sees the new place
  as it is. Without a shader pack: a pack draws its own fog and light.

*What it costs.* Three things slowed the Gardens down in 0.48.2 (Taran: "I get really bad framerate in some places"), and the
two big ones are mended in Esoterra: Core 0.166.0, which this needs beside it to be fast: the caps' light on the rock was worked
out anew for each frame, and the models of one Core machine filled the game's memory until it stopped for a second to clear it. The
third was that there was simply more to draw: plants and lit blocks had 2 to 5 times the faces of 0.48.1's. In a square of 256 by
256 blocks a column through all three bands now has 20 faces to draw, 0.48.2 had 27 and 0.48.1 19. In the game (software rendering,
1280 by 720, no shaders) the slowest grove takes 25 ms a frame, 0.48.2's took 48 to 99 with Core 0.163.0. A new chunk of the
Gardens takes 27.8 ms, 28.3 in 0.48.2 and 27.0 in 0.48.1.

On seed `8675309`, spectator, from the top down:

| `/tp` | What you see |
|---|---|
| `-244.5 -310 -283.5 210 4` | the Seep Beds: threads and glowworms over black oil, and in it |
| `-324.5 -322 -501.5 90 -8` | a Blacklight Grove in the Seep Beds |
| `-357.5 -322 -488.5 210 0` | the same grove across one of its pools |
| `-445.5 -343 -321.5 330 -8` | a Blacklight Grove in the Chimney Halls, over a pool |
| `-335.5 -357 -467.5 330 -4` | another, its giants at every height |
| `-425.5 -420 -413.5 -30 14` | a light blue garden by the oil in the halls |
| `-395.5 -421 -393.5 120 14` | a wide pool under the lights, a grove and a light blue garden on its far shore |
| `-299.5 -463 -387.5 60 -12` | a magenta garden in the Vent Domes under giant glow caps |
| `-412.5 -465 -402.5 180 -12` | a violet one, with a vent |
| `-419.5 -464 -380.5 0 -12` | the lime garden round a vent that leads down |
| `-43.5 -459 -55.5 0 -4` | a Starlit Seep in the Vent Domes (0.48.6) |
| `-194.5 -396 -53.5 60 -6` | one in the Chimney Halls |

## Outposts and villages in the land

Since 0.49.4 (Taran, 30 Dec 2026, on a card about what should feel like part of the landscape next, picked "Outposts and villages:
outposts on sheer stone mounds and houses on stone plinths get slopes of the land's own ground round them").

The game sets a building down by the height of the land at one spot, mostly its door, and then shapes the ground no farther than
12 blocks round it: bare rock is heaped up under it, and the hill over it cut back, whatever the land does farther out. On
Tectonic's hillsides that left outposts on round, sheer mounds up to 8 blocks high, and houses on plinths with a rock wall as
sheer behind them.

Now the land itself is moved (`world.terrain.BuildingGround`, `world.structure.BuildingLand`):

* **The ground** is level with a building's foot up to one block from its walls, here and there up to three. From there the
  land goes on as it was, but higher or lower by as much as the building needed on that side, less and less, until it is the
  land's own again: after 2.7 blocks for each block it was moved, 22 at most. So a hill keeps its shape, its bumps and its
  crags, and is only a little steeper near the wall. The slopes' lines wander, as a straight wall came out as a flight of even
  steps.
* **It is the land's ground** down to the wall: its soil, grass, flowers and trees, its snow or sand, and its biome. Rock shows
  where the land's own rule puts it, where it is too steep for soil.
* **A house goes up or down with its plot** (`BuildingGround.heights`) where the spot it was set by was no fair one, a door in a
  cleft or on a crag: by what is more than 3 blocks amiss, 16 at most. Houses side by side come within a few steps of each
  other. Lamps, trees, hay and golems stand on the ground as it will be; the streets follow it as they always did.
* **Nobody builds on the face of a cliff** (`Built.sheer`): a house is left out where the ground falls more than 15 blocks, and
  0.8 for each block of its length, from one side of it to the other. A tower on a cliff's edge stands right at the edge.
* **People clear the ground they build on** (`world.surface.land.Plots`): the land's boulders, crags, knolls and pools keep two
  blocks off houses and streets. They are laid before anything is built, and stood in the streets and before the doors.
* **A wall is no cliff.** The rules that lay rock bare on steep land took a tower that stood in the chunk next door for one, and
  left a strip of bare stone along its foot.
* No ground is heaped up over an opening of the caves, none is cut to under the sea's level, and none is moved for what hangs
  in the air or lies deep in the rock. The land's height is that of the ground as it is seen from above
  (`UpperShapes.groundTop`): on a steep crag's real top, and on the roof of a cave that runs close under the land. The guess that
  the ways in go by lies 15 blocks off and more there, and left thin posts of rock.

This holds for whatever is put together from pieces on the ground and asks the game to shape it (`beard_thin` or `beard_box`, in the
step `surface_structures`): villages, outposts, and other mods' and packs' buildings of that kind. Temples, huts, igloos and
mansions are set down in the game's own way.

**How it is built.** A start's pieces are grouped into houses once they are chosen (`StructureMixin`), and moved to their heights
before anything of them is saved. A chunk's noise then gets the ground from a table (`world.density.GroundBeard`) in place of what
the game would heap up for these buildings, and is told of every building whose slopes reach it, 23 blocks off and not 12
(`ChunkGeneratorMixin`). Biomes, soil, water in the rock and the short cuts of `CellSpans` ask the same table. The heights of the
land come from `UpperShapes`, so all this needs `noiseShapes` and `mergeWithPackCaves`.

**Numbers.** Within 2,500 blocks of the start on two seeds stand 46 villages with 636 houses, 4 more were left out for the cliff they would
hang on. The land is moved by 8 blocks or more for about one house in six, and by 16 or more for 14. Steps of 3 blocks and more within 12
blocks of a house went from 42 a house to 15 in the middle of a savanna village on a steep hill, from 46 to 16 and from 24 to 1 on two plains.

* `/depths land buildings [radius] [set]` tells for every village and outpost how far the land is heaped up and cut for its houses, and
  `/depths samechunks [count] here` makes the chunks round you, a village's say, with its ground both ways.
* `BuildingGroundTest` holds the shapes: level at the walls, no wall and no needle on the slope, no straight line, what goes with
  what, and the same ground after a village was saved.

Setting: `buildingSlopes` under `[surface]` in `esoterra_depths-world.toml` (on), for chunks made from then on; off gives the game's
mounds back.

On seed `8675309`:

| Where | What |
|---|---|
| `/tp @s -1159 131 5403 67 20` | an outpost on the very edge of a cliff |
| `/tp @s 155.5 213.8 4936.5 90 32` | one on a steep mountain |
| `/tp @s 344.3 129.4 1798 -162 25` | a savanna village on a steep hill: a house with grass up to its walls |
| `/tp @s 317.9 136.4 1702.2 -18 32` | the same village from above |
| `/tp @s 876.5 117.4 1371 90 15` | a plains village on a hill |
| `/tp @s -839.5 71.4 2272.5 -180 25` | a village out on the sea, an islet to each house |
| `/tp @s -513.3 147.4 5065.3 -36 25` | a snowy one on a mountain |

## Cities of another mod in the land

Since 0.50.7 (Taran, 31 Dec 2026: "Can you get Spires and Depth to agree on details?"). The cities of Esoterra: Spires are 400 to 500
blocks across and are laid by a feature, chunk by chunk, so nothing here could see one coming: the dunes and patches of rock had to be
kept out of a city's chunks from its side, and stopped in straight lines some 22 blocks before its walls.

Now the two tell each other (`world.structure.BuiltLand`):

* **It tells us where it builds**: how far any column lies outside a city, and the top block of the land itself under it.
* **What has a shape gives it room**, as it does a temple (`Shelter`): dunes, benches, pools, crags and gullies run out between 28 and
  5 blocks from the limits, and a monolith that would be cut in two does not stand.
* **What only lays another block on top of the land goes on up to the city**: bare rock and scree, pavement, gravel, patches of
  soil, and the salt crust, which there lies on the ground as it is and has no brine. An oasis under a city is only green ground.
* **Sand goes on from the city's into the land's** (0.50.8): the deserts' sand lies in the same thin layers as a buried city's, and
  red sand all but closes over the badlands round a city that is buried in that
  ([How the wind lays the sand](#how-the-wind-lays-the-sand-0508)). For this the other mod tells how deep in sand its city lies.
* **A roof is no cliff.** A chunk that looks at the ground next door for how steep the land is hears the land's own height there
  (`LandBlocks.ground`), whichever of the two chunks was made first. Which chunk a thread lays features on is told when it begins
  (`ChunkGeneratorMixin`), not read off its region: Distant Horizons lays those of nine chunks in one.
* **We tell it** the block on top of our land at any column, before that is made (`FarGround.Columns`: the surface rules for that
  column's own biome and height, then what our features lay there), the way the wind blows that heaped up our dunes, and, in the
  chunk whose features are being laid, how far thin sand will reach over a column's top block once it is laid (`fine`, 0.50.8).

The other mod finds all this by name, so neither needs the other to be built. The methods `tell`, `tops`, `wind` and `fine` may not
change their shape (`ShelterTest`). `tell` takes two answers for a town (how far outside, how high the land) or three (how deep in
sand), so a Spires from before 0.4.0 still works. Without such a mod nothing here does anything, and the land is block for block what it was.

## Ruins on the surface

Since 0.38.7 the overworld's land holds ruins, all that is left of a fallen old people; since 0.39.1 they stand in
**ruin sites** of three or four small towns joined by old roads (Taran, 16 Dec 2026: "Lay them out so that it's more
like connected towns rather than one big city").

* **Sites:** one to each cell of 64 by 64 chunks (the structure set `esoterra_depths:ruin_pockets`, placement
  `esoterra_depths:ruin_towns`), so sites lie about 1,000 blocks apart, each town at least 8 chunks inside its cell. A
  site is a **main town** and two or three **hamlets**, each hamlet 150 to 220 blocks from the town it hangs from and at
  least 140 from every other town, joined to it by a road; now and then (35%) one more road closes a loop between two
  hamlets. No town starts within 8 chunks of a village's start, and no road runs within 80 blocks of a town it does not
  join. A town where no level, dry ground holds its heart (on water, on a steep slope) is left out, and the roads toward
  it with it. `/locate structure esoterra_depths:ruin_pocket` finds the nearest main town.
* **Towns:** the main town is 7 to 10 ruins within about 46 blocks of its heart, each 9 to 26 blocks from the next, round
  a **tower** 12 to 18 blocks tall, the site's landmark; a hamlet is 4 to 7 ruins within about 32 blocks, 8 to 22 apart,
  round a low centrepiece (a tower stump, a roofless hall or a ring of columns). Before 0.39.1 a lone pocket was 8 to
  14 ruins within about 60 blocks, about 900 blocks from the next.
* **Roads:** three blocks wide, from a ruin at a town's edge to the middle of the way to the next town, where the other
  town's half meets it. Each road finds its way round hills (never more than a block up for each block along, and the gentlest
  way where it can), water and the towns' ruins, then is straightened where the land lets it and sways a little to the side. Its stones (cobblestone, mossy cobblestone,
  andesite and stone bricks, with gravel and coarse dirt where it is most worn; sandstone and sand in the deserts, red
  sandstone in the badlands) lie in the ground's own dirt, sand, gravel or snow: worn away along its edges and in
  stretches, and about one stretch in eight gone under the grass altogether. Every 34 to 58 blocks something stands
  beside it: a **milestone** (four in ten; standing, fallen or broken, its carved head on top or lying beside it, now
  and then a glyph stone), a fallen column, rubble, wall stumps, a broken wall line, a plinth or a well.

* **Mostly easy to miss.** About six ruins in ten are low traces, a block or two over the ground: a room's outline,
  wall stumps, a fallen column, a heap of rubble, a patch of paving, steps up a slope, a well, a broken wall line, a
  plinth. About three in ten are broken walls up to six blocks tall: a corner, an arch, a wall with a doorway, a
  colonnade, a roofless room, a shrine. About one in ten is a taller shell: a tower stump, a roofless hall or a ring of
  columns. Every pocket has one of these shells at its heart as its **centrepiece**, mostly under 8 blocks tall.
* **Paths:** faint, broken paths of gravel, cobblestone and coarse dirt (sandstone bits in the deserts) join some of
  the ruins near each other, only over the ground's own dirt, sand and gravel.
* **Buried rooms:** about half the main towns and a third of the hamlets have one: a stair of four steps goes down beside a ruin (mostly the
  centrepiece, else a roofless room or a shrine) to a small, low room under the ground, one corner of its ceiling
  fallen in on a heap of gravel, with cobwebs, an unlit candle and a carved block set in its far wall.
* **Loot:** about one ruin in ten holds a chest, and some towns none. Each is a stone chest of the ruin's stone (mossy
  stone brick; sandstone in the deserts and badlands), set into the floor, or against the far wall of the buried room
  when the town has one. It holds a few scraps (`esoterra_depths:chests/surface_ruin`): bones, iron and gold nuggets,
  bread, wheat, string, flint, candles, paper, a worn stone tool, now and then a plain book or an emerald.
* **Glyph stones:** the centrepiece, and in half the towns one more of the arches, doorways, plinths, shrines and
  shells, has its carved blocks cut as glyph stones (Glyph Stone, Glyph Sandstone, Glyph Red Sandstone), each worn and
  cut with one of four signs, a ring, roots, the depths or a spiral, picked by where it stands. The other carved
  blocks are vanilla's chiseled stone bricks and chiseled sandstone. Glyph stones are decoration and drop themselves.
* **Looks by place:** worn stone bricks (mossy and cracked, with patches of cobblestone and andesite, columns of
  polished andesite) on most land; cut and smooth sandstone in the deserts, red sandstone in the badlands. In warm, wet
  woods moss carpets their tops and vines hang down their walls; where it is cold, snow settles on them; in the deserts
  sand drifts against their feet.
* **Where:** forests, taigas, jungles, savannas, badlands, plains, sunflower plains, snowy plains, meadows, cherry
  groves, groves, deserts, swamps, dark forests and the windswept hills (`#esoterra_depths:has_structure/ruin_pocket`);
  never oceans, rivers, beaches, mushroom fields or the high peaks. Every ruin stands on dry, fairly level, solid
  ground: none over water, a sinkhole or a cave mouth, and none on a tree. Low stones, rubble and paving lie along the
  ground as it goes; walls stand level, on at most three blocks of footing where the ground dips (a column that would
  need more is left out, as is one over water or a tree).
* **The undead at night:** a site's towns, and now and then its roads, are where zombies and skeletons come out after
  dark (see [Hostile mobs in groups](#hostile-mobs-in-groups)).
* **Setting:** `ruins` under `[surface]` in `esoterra_depths-world.toml` (read when the server starts); `false` makes no
  new towns. A data pack that sets the structure set's placement back to a random spread makes lone pockets as 0.38.7
  did.

## The Nether

* **Quartz veins** (0.33.3; Esoterra: Core's since 0.36.2): the Nether's quartz in long winding veins of Create's
  crimsite through the netherrack was this mod's from 0.33.3 to 0.36.1. Since 0.36.2 Esoterra: Core (0.91.0 on)
  draws the veins, in the same places, with its crimsite nether quartz ore as their ore and a thin fringe of vanilla's
  nether quartz ore round them, and takes vanilla's scattered quartz out; this mod draws none and leaves the scattered
  quartz alone, so without Esoterra: Core the Nether has vanilla's quartz. Create's layered stone bands stay out of
  the Nether (since 0.33.9); `createBands` under `nether` in `esoterra_depths-world.toml` brings them back.
* **Nether gravel** (0.34.6): the Nether's gravel is nether gravel, vanilla's gravel in netherrack's reds. The game
  recolours vanilla's own gravel texture as it loads, so the block keeps gravel's pebbles pixel for pixel; since 0.36.1
  its reds are a shade lighter than netherrack's (an average of #6D2F2F to netherrack's #622626), so the beaches stand
  out from the rock round them. It falls like gravel and sounds like gravel; a fire lit on it burns forever as on
  netherrack (in every dimension); it is dug with a shovel and drops flint one time in ten, more with Fortune, as gravel
  does (itself to Silk Touch); and it is in the `forge:gravel` tags, for other mods' recipes that take any gravel. All
  the gravel the Nether makes is nether gravel instead, in the numbers and places it always had: the beaches by the
  lava sea, the patches under basalt deltas and soul sand valleys, the blobs through the netherrack (in the same
  shapes), Amplified Nether's and any other mod's, and the gravel round lava springs. Only new ground changes: chunks
  made before keep their gravel, and gravel a player places stays gravel. The biomes are the tag
  `esoterra_depths:nether_gravel` (every Nether biome); `gravel` under `nether` in `esoterra_depths-world.toml` turns
  it off.
* **Nether gravel slab** (0.36.1): half a block of nether gravel that falls as gravel falls (a top slab lands as a
  bottom one) and burns forever as the block does (a fire on a double or top slab never goes out); three nether gravel
  in a row make six. Terrain Slabs lays it on nether gravel's steps as it lays its gravel slab on gravel's: on the
  beaches' steps, under nether gravel ceilings, and on the blobs where it turns the netherrack slabs beside an ore of
  nether gravel, so no grey gravel slab and no netherrack slab lies on the red gravel. With Terrain Slabs installed it
  is that mod's own falling slab made of nether gravel, so everything it does with its gravel slab it does with this
  one: a laid slab drops as nether gravel does (flint now and then), a falling block that lands on a laid slab fills it
  out into a block, lava flowing in washes a laid slab out. A slab a player made drops itself, two from a double slab
  (Terrain Slabs' gravel slab drops nothing then without Silk Touch). Without Terrain Slabs it is the mod's own slab,
  which falls, lands and drops the same way and is never laid.

## Hostile mobs in groups

Vanilla's hostile mobs come out in groups of their own kind, each kind in its own home, in place of vanilla's scattered
spawns in the overworld:

* **Ruin sites, at night** (0.39.1; Taran: "have zombies, skeletons, strays, drowned, and husks spawn only there at
  night"): the towns of the [ruins on the surface](#ruins-on-the-surface) (their ruins and 12 blocks round them) and,
  now and then, the roads between them (a stretch of road a quarter as likely to take a group as as much town); trail ruins, ocean ruins, ruined portals, desert pyramids and
  jungle temples (their pieces and 24 blocks round them; the tag `#esoterra_depths:ruin_sites`). Not villages (the
  pack's villages are ruins of Esoterra: Core's, which keeps its own few zombie villagers there), strongholds or
  mineshafts. The kind goes by the spot: drowned where the water is two blocks deep or more, husks or skeletons in a
  desert, strays or zombies on snowy land, zombie groups or skeleton groups elsewhere, about half each, never the two
  together. They come out only at night (the sky dark: night, or a thunderstorm) and only where it is dark enough, 24
  to 96 blocks from you, two groups round you and a third now and then, and once out they roam where they like; by
  day they burn or seek shade as vanilla's do. Before 0.39.1 zombies and skeletons came out in the woods and savannas,
  husks in deserts, strays on snowy land and drowned in rivers and the sea; none of those come out there now. Each
  zombie and each skeleton wears one of four looks of its own (see below).
* **Dark oak forests:** spider packs (a few cave spiders among them where the biome has them) and witch covens of two.
* **The green Upper Caves** (lush caves, Rootvaults and frozen Rootvaults, Silver and Lush Fern Rifts, Lush Root
  Caverns, the Frost Fern Grotto):
  creepers and slimes, in groups of their own kind.
* **Everywhere else** (woods, plains, deserts, snowy land, the sea away from its ruins, ordinary caves, the deep
  layers): nothing but a lone enderman now and
  then, at most one near you and often none. Biomes with no monsters at all (mushroom fields, the deep dark, the
  Basalt Galleries) stay empty, but for Alex's Mobs' skreechers in the deep dark (below).

A group is 3 to 5 (a witch coven 2) and comes out 24 to 80 blocks from you (96 at a ruin site), only where it is dark
enough, as vanilla's monsters do; two groups of each home are kept round you and a third comes now and then. A group roams together (a
member that strays more than 8 blocks from its leader walks back), fights together (when one turns on you, the others
within 24 blocks come too) and despawns together. Grouped monsters never hurt or turn on one another (a skeleton's
arrow does not hurt a zombie in its way), though a creeper's blast still hurts everything round it; a slime comes out
no bigger than its spot has room for. Spawners, the structures' own spawns (witch huts, ocean monuments,
pillager outposts), patrols, phantoms, village sieges, the Nether and the End are untouched. Sizes, counts and the
enderman's chance are in `esoterra_depths-world.toml` (`[mobGroups]`, read while the server runs; `enabled = false`
brings vanilla's own spawning back; `woodsCanopy` is gone with the woods' groups).

**Alex's Mobs' skreechers** (0.39.0). With Alex's Mobs, skreechers come out on the Deep Dark's sculk, but no more than
four within 128 blocks of you, none within 32 blocks of another, and a new one at most every 30 seconds round you.
Alex's Mobs puts them among the Deep Dark's monster spawns but files the creature itself as a creature, so the game's
limit on monsters never counts one, and without this the spawner put out another on every dark sculk block it tried;
their weight in Alex's Mobs' own settings changes nothing, since the Deep Dark lists no other monster. Spawners, spawn
eggs and commands are untouched. The three numbers, and `fewerSkreechers = false` for Alex's Mobs' own spawning, are in
`esoterra_depths-world.toml` (`[alexsMobs]`, read while the server runs); `/depths groups stats` counts the spots
judged and the skreechers that came out.

**Their looks.** Every zombie and every skeleton wears one of four looks of its own, picked by the mob (the same each
time you meet it), so a group is a mix of them; vanilla's are retired. The zombies are people the woods took, in faded,
torn clothes: a woodcutter in a checked flannel shirt and a knitted cap, sleeves rolled, one torn off over a bite; a
miner in a dented steel helmet with a dead lamp and a long sooty coat; a hunter in a dusk-blue hood and cloak, a quiver
on the back and cloth wound round the forearms and shins; a farmer in denim overalls and a flat cap, one boot lost. The
skeletons are weathered by the woods: sun-bleached chalk-white; grey-green, moss over the crown and the shoulders and
creeping up from the feet, a sprig in one eye; old and cracked, a hole knocked in the skull, teeth and a rib gone, rags
knotted round the hips; and charred dark by a fire, ash on the crown and the shoulders. Hoods, coats, moss and rags stand
a little off the body, as a player's outer skin layer does. Husks, strays, drowned and wither skeletons keep vanilla's.

## How hostile mobs fight

Vanilla's hostile mobs of the overworld (zombies, husks, zombie villagers and drowned; skeletons and strays; spiders and
cave spiders; creepers; endermen; witches; slimes; pillagers and vindicators) fight harder, and show each blow before
it lands (0.23.8). They have a quarter more health and hit half again as hard (a zombie has 25 health and slams for 4.5
on Normal); vindicators, pillagers, witches and creepers keep their damage. Every blow winds up first, about half a
second, with the mob's own voice, a rush of air, a glint at its eyes and a pose of its body, so it can be parried,
blocked, stepped out of or stopped by a strong attack, as the cave hunters' blows can; a blow that misses leaves the mob
open for longer than one that lands. No more than two mobs wind up at one player at a time: the rest circle, the first
behind the player and the next on the flanks, and step in as a turn comes free.

Each kind has a move of its own:

* **Zombies** raise both arms over their head and slam them down with a lurch of about two blocks; a slam that misses
  drives their fists into the ground.
* **Skeletons** aim where a running player will be, creak and glint on the last of every draw (time to raise a guard and
  turn the arrow back), back off from a player who comes near and kick away one who reaches them. Without a bow they
  swipe. They shoot by turns: two at a time draw on one player (strays too), each keeping its turn until it could draw
  again, while the rest keep their distance and wait in the order they came.
* **Spiders** crouch with their front legs up and pounce from 2.4 to 5 blocks away, and let go onto a player below a
  ledge or a wall they cling to; cave spiders do it quicker.
* **Creepers** crouch and shudder as they swell, and once lit run down the last blocks, so backing off at a walk no
  longer saves you.
* **Endermen** blink behind a player 4 to 16 blocks away, with a sound, and wind up an overhead claw a little later than
  usual: time to turn round.
* **Witches** wind up each throw and keep their distance; a bottle parried flies back at the witch.
* **Slimes** squash before each hop, and hurt only in a landing slam that throws you, never by touch.
* **Vindicators** chop overhead with the axe, slowly; **pillagers** show each bolt before it goes.

Their bodies move as bodies do (0.29.3). A blow bends them at the hips with their feet kept on the ground, each part
follows the one it hangs from a moment late and settles with a little give, a move broken off eases out instead of
jumping back to rest, and their feet stay on the ground as they walk. A hit rocks them away from where it came from and
they wobble back; while they reel they stand on their feet with their arms hanging. Standing, they breathe and shift
their weight now and then. Since 0.31.8 each wind-up's pose is a little smaller, three quarters of what it was, while
its sound, its glint and the blow itself are unchanged. Each zombie shambles its own way, the same in every game (it comes from the zombie's id): a
limp on one leg, a lurch bent over its feet, a foot that drags or a steady walk, with its head tilted and its arms held
unevenly; skeletons stalk. The Nether's and the End's mobs and this mod's own creatures are untouched. The kinds, the damage and health, the wind-ups' length, the glint and how many
strike at once are in `esoterra_depths-world.toml` (`[foes]`, read while the server runs; `enabled = false` brings
vanilla's fights back; `archers` sets how many shoot at once, 0 for all at will), and the poses can be turned off in `esoterra_depths-client.toml` (`foePoses`).

**Ragdolls** (0.32.x). Every mob falls as a ragdoll when it dies, thrown by the blow that killed it, its body taken apart
from its model's parts as it was drawn the moment it died; a skeleton falls apart into its bones, and a dead fish floats
up belly first. Another mod's mob is taken apart only if one of vanilla's models draws it, or (0.39.0) if it is Alex's
Mobs': its creatures are drawn by Citadel's models, read part by part as Citadel draws them (a baby's big head included),
and its sea creatures float up belly first as fish do. Its creatures made of a string of segments (the centipede, the
anaconda, the bone serpent, the void worm, the murmur and its head) and the guster die their own way, the segments
tipping over with their head. A mob whose body cannot be made from its model (another mod's, drawn its own way) tips
over as vanilla's do from its first frame (0.39.0; before, it stood stiff a moment and then fell). Things a layer draws
with a model of its own (an elephant's harness and chest, a sombrero) stay where the living mob would have them.

## Players

**Their bodies** (0.36.0). A player who dies falls as a ragdoll, as the monsters do, and lies where they come to rest
as a body that keeps everything they dropped: laid out as their inventory was (armour along the top row, the hotbar on
the fifth), wearing their armour, holding what was in their hands, with the arrows still in it. It stays until it is
looted, takes no harm and never despawns; twenty minutes of the world's time after the death it is bones (its look
only: no skeleton comes), and once emptied it crumbles away. A right click opens it like a big chest (things can only be
taken out); a sneak right click takes everything at once, each thing back into the slot it came from. As you die the
view pulls back from your eyes to watch your body fall and stays on it, turning slowly round it, until you respawn. Who
may loot a body, when it turns to bones, the experience and an empty body are in `esoterra_depths-world.toml`
(`[bodies]`); the ragdoll and the death view in `esoterra_depths-client.toml` (`playerRagdolls`, `deathView`).

**Their moves in third person** (0.36.0: yourself in F5 and everyone else, never your own first-person view). Players
move as the monsters' bodies do: they lean into their walk (more at a sprint) and into their turns, their weight rolls
onto the leg they stand on and their arms swing a beat behind their steps. They climb ladders and vines hand over hand,
legs stepping in turn, hands holding still when they stop; food goes to the mouth in bites and a drink is tipped back
with the head; a drop of more than a block and a quarter lands in a crouch as deep as the drop was long; in a fall the
arms go out for balance and wave on a long one; standing still they breathe and shift their weight from foot to foot;
a blow jolts them away from where it came from. Each move can be turned off, and all of them made bigger or subtler, in
`esoterra_depths-client.toml` (`[players]`).

**Their attacks** (0.36.5) move the whole body too. A sword or axe swing coils the hips and chest, rocks back onto the
back foot and steps through, the free arm going out the other way for balance; each cut is one clean arc, edge first,
as in first person (the slash down from over the shoulder, the rising backhand, the overhead chop), carried past the
blow and settling, and the next swing of a chain starts from wherever the last one left the body. A sword's strong
attack draws back at the hip and lunges, its point level at your aim; an axe's is heaved up overhead with both arms and
comes down with both hands on the handle; a jump attack tucks the knees up in the air and lands deep. Anything else strikes its own blow at a creature or the air: a fist
jabs with the other fist up, a pickaxe or a hoe chops, a shovel or a trident thrusts, anything else gives a short
forehand (mining and placing keep vanilla's swing). `swings` in `[players]` turns this off (the swinging arm and chest
alone, as before), and `motionScale` sizes it with the other moves.

## Health coming back

A player's health comes back once they have gone 5 seconds unhurt, two hearts a second, so it takes a run of blows close
together to bring someone down (0.23.8). It needs more than three drumsticks and costs a third of the food vanilla's
healing would for the same health (a whole bar for five drumsticks); vanilla's own slow healing from a full food bar is
gone, so nothing heals you mid-fight. The hearts ripple while it works, as with Regeneration. The `naturalRegeneration`
game rule turns it off with vanilla's. The wait, the rate, the cost, whether falls and fire restart the wait, and
whether vanilla's healing stays are in `esoterra_depths-world.toml` (`[recovery]`).

## Runes

Runes replace vanilla enchanting. They are items set into sockets at an enchanting table: use the table with a
weapon, a piece of armor (held or worn) or a tool, and the view eases onto the table with the gear's sockets floating
over the book. Runes come from the rune stones hidden in each layer, from the hostile creatures killed underground
(now and then one of their layer's collect runes) and from librarians; chests hold none (an enchanted book in a chest
comes as a plain book), and gear found or worn by mobs comes plain. Of the mod's own creatures the Mossback, the giant
Skein and the Chimney Spider drop runes; the Skein drops none (0.34.2). A rune a creature drops bursts out of its body
as it dies, in a flash and a ring of light with a glassy chime, hangs a moment over it, then flies to whoever killed it
and into their pack, as a broken rune stone's do (0.34.2; one killed with nobody to fly to leaves its runes lying by it).
With JEI installed (0.37.2), its list has no enchanted books, and its anvil hides the recipes with one in them (gear
taking a book); the anvil's repairs stay. The creative inventory and `/give` still have them. `client/jei/DepthsJeiPlugin`,
which JEI finds by its annotation; JEI's API is compile-only, so the mod runs without it.

* **Weapons** (swords, bows, crossbows) have three sockets: an **active** rune (what is cast), a **modifier** (how:
  Swift, Heavy, Wide, Seek, Arc, Bounce, Pierce, Siphon, Fan) and a **passive** (an element over the whole weapon, or
  On hit or After a moment). A sword casts on the cast key (**R** by default) and again each time it is ready while
  the key is held; a bow or crossbow casts with a full shot, and its own actives (Glow, Rope, Snare, Volley, Mine) go
  off where the arrow lands. Each cast is paid from the weapon's energy; full-strength hits on creatures fighting you
  charge it, and Siphon knocks loose white motes that refill it. Every active rune has a second, stronger phase,
  awake while your XP level is at or above the rune's own. Cleave is a chain (0.27.0, held since 0.28.3):
  holding the cast key sets the sword slashing in front of you five times a second, each slash paid from its energy,
  until the energy runs out; the slash that spends the last of it is the finisher, twice as wide and hard. The slashes
  hold what they hit where it stands; the finisher throws it back. Let go, swing or raise the guard to stop it early
  (a tap is one slash). (Barrier left in 0.27.0: old Barrier runes are Cleave runes now.)
* **Armor**: each piece has an effect socket of its own (helmet: Lantern, Sense, Far Sight; chestplate: Glide, Second
  Wind, Steadfast; leggings: Stride, Climb, Swim; boots: Leap, Feather, Frost Walk) and two collect sockets. A collect
  rune (Mend, Vigor, Fleet, Thirst, Ward, Wisdom) does nothing alone: on three pieces its set wakes, on all four it is
  full, and the action bar says so.
* **Tools** have one socket: Haste, Bounty or Gentle (vanilla's Efficiency, Fortune and Silk Touch), or **Skyward**
  (0.35.9, first found in the Upper Caves): hold use with the tool for six seconds to rise up through the rock to
  the surface straight above you (over water, the nearest dry ground within 64 blocks, else afloat on it). The tool
  goes up to the sky as light gathers round you over a rising hum, a ring round the crosshair fills, and you come up in
  a flash and a wash of light blue. A hit, letting go or taking another item breaks it (the light falls away). It does
  not start under the open sky or in the Nether, and falls away at the end if there is nowhere to stand above. Use does
  what it always did first: stripping a log, tilling, a shield or food in the other hand.
* **Looks**: a weapon's active rune lays its own pattern of light over it, close round the blade, its sides included,
  and in light blue (an element passive tints it towards its own colour), while it has the energy to cast; when it is
  ready again a bright band sweeps from the hand to the tip with a soft note. A tool with a tool rune, and a weapon with
  a passive rune but no active one (bows too), wear a softer glow breathing slowly, about half as bright, in light blue
  or its element's tint (0.35.9). An armor effect rune gives its piece a look of its own, and a woken collect set rises
  over its pieces as a band of light in the set's colour.

The creative tab **Runes** holds every rune. Limits and who runes may touch (other players only with
`runesHurtPlayers` on) are in the server config `esoterra_depths-runes.toml`.

| Command | Does |
|---|---|
| `/depths rune give <rune\|all> [count]` | rune items |
| `/depths rune set <runes>` | sets the held weapon's sockets: rune ids in any order, each to the socket of its kind |
| `/depths rune armor <piece> <runes>` | sets the sockets of the piece worn there (`_` alone empties it) |
| `/depths rune tool <rune\|clear>` | sets the socket of the tool in your main hand |
| `/depths rune clear` | empties the held weapon's sockets |
| `/depths plating test` | runs a smithing table and a grindstone through plating a piece and taking it off, and checks a full set, a mixed one and a struck creature's grudge (your armor is put back after) |
| `/depths plating near` | your plating set, and each Mossback, Skein and giant Skein within 32 blocks with whom it is after |
| `/depths rune energy [amount]` | fills the held weapon's energy, or sets it |
| `/depths rune table <pos>` | opens the rune sockets of what you hold and wear at the enchanting table there |
| `/depths rune info` | the held weapon's runes read out at your XP level, with its energy |
| `/depths rune worn` | what the runes you wear do, and how far each collect set has come |

## Swords and axes

Swords (other mods' too) and axes swing the timed way. A tap of the attack button is a light swing that lands a
quarter of a second after the press; light swings in a row make a chain (a sword's slash, rising backhand and overhead chop;
an axe's slower slash and chop), and after the chain's last swing comes a 1.2 second cooldown in which only a strong
attack can be made. Held, the swing turns strong: the blade draws back and fires on its own half a second after the
press (an axe's 0.7), lunges about a block and a half and strikes everything in its line; then nothing can start for
2 seconds. Held in mid-air, a sword's attack is a jump attack that comes down hard on its target alone, up to twice
as hard again after a fall of about eight blocks, with the same 2-second cooldown. Every swing that lands is at full
strength (vanilla's charge bar is gone for these weapons). A strong attack that lands while a Mossback or a Skein
rears to strike stops the strike and leaves it reeling. Marks under the crosshair show the chain and the cooldown. A
press on a block the weapon is meant for (an axe on wood, a sword on a cobweb) with nothing in reach mines it as ever.

**Through plants** (0.35.8): a sword or an axe swings through grass, flowers, ferns, crops, saplings, mushrooms,
vines, lichen, hanging roots and kelp (the caves' own plants and other mods' too) instead of cutting them, so a press
at a mob walking up behind them is always a swing, and the blow goes on through to it. Sneak and press to cut a plant.
Plants you can stand on or bump into (a lily pad, an azalea, the dripleaf's leaf, bamboo) stop a blade as rock does,
and a press still clears a cobweb. The plants a blade passes through throw off a few bits of leaf the way it went, with
a soft rustle, and stay whole: your swings, other players' and armed mobs', and an axe slam's ring. Both can be turned
off in the client settings (`swingThroughPlants`, `plantRustle`).

A sword **guards** on right click (when the other hand's own use, a shield or food, doesn't take the click): a guard
takes two thirds off a blow from the front and halves its push, and blocks arrows from the front. Raised just before a
blow lands, it **parries**: the attacker is thrown back a step and reels, a parried arrow flies back, and the sword
gains energy as from a full hit. A shield still blocks everything, as ever.

## Commands

`/depths` is for operators, to look around a test world (`/remix`, its name until 0.36.6, still works):

| Command | Does |
|---|---|
| `/depths layers` | lists the layers and bands |
| `/depths info` | where you are: layer, biome, and in a deep layer the network's chamber, tunnel, climb or rift there and the way down |
| `/depths pits [radius]` | the sinkholes and oasis hollows within that many blocks (1000 if not given), nearest first: each one's centre, lake, radius at depth, undercut, overhang and grooves; makes no chunk but is slow over a wide radius (about 15 minutes for 3000); works from the server console with `execute positioned` |
| `/depths tp <1-4>` | the landing at the top of a layer |
| `/depths tp gate <1-4>` | the landing above a band, where its gate starts (band 3 has none: see `/depths tp deepvent`) |
| `/depths tp deepvent` | the floor of the nearest deep vent that leads down to the Wasteland (within 1500 blocks), facing its throat's mouth |
| `/depths tp bedrock` | the bedrock landing of the last layer's network in this cell |
| `/depths dengates` | the Mossback dens' gates in the nine cells round you, nearest first, with the top of each ramp and where each den's crack meets a Silver Fern Rift; works from the server console |
| `/depths tp denlink [along]` | onto the floor of the nearest den's crack to the rifts, `along` blocks from the den's middle (20 if not given; negative: that far short of the rift), facing on to the rift; `/depths dengates link [along]` says the spot without moving you |
| `/depths tp biome <name>` | a deep biome's nearest chamber in the nine cells round you, set pieces first, on an open floor; also the Upper Caves' `rootvaults`, `frozen_rootvaults`, `sinkhole`, `oasis_hollow`, `frost_fern_grotto`, `painted_caves`, `glowworm_caverns`, `foxfire_hollows`, `riverworn_caves` (since 0.51.3 the nearest cave along a river, whatever its biome), `lush_fern_rift` and `lush_root_cavern` (the last two under jungles only) |
| `/depths view <name> [n]` | a spot with a wide view into a biome, facing it (n: Root Vaults look 0 to 2, `tropical_rootvaults` the same in a jungle or mangrove cluster, frozen Root Vaults 0 the snowy zone round the openings or 1 the thawed halls deep inside, oasis rock 0 sand or 1 red, or the n-th place of a deep biome); also `lush_veridium`, where a Root Vault's descent opens into a lush cave, and `rootvaults_mouth [1]`, the nearest Root Vault mouth (1: a frozen one) seen from inside, looking up it at the daylight |
| `/depths entrances [cells]` | the Upper Caves' entrances in the 64-block cells round you: how many cells of each cover got one and why the others did not, and the nearest of each kind; works from the server console with `execute positioned` |
| `/depths seas find [radius]` | the Root Vaults' tunnels against the sea within that many blocks (200 if not given, at most 1000), a column every 4 blocks: how many columns of the sea, of the land near it and of the land further off lie over them, now and with the sea not kept off, and the nearest shores where they ran on under the sea before |
| `/depths seas map <x> <z> [radius]` | a picture of the ground round (x, z) from above (200 blocks each way if not given, at most 512), a pixel a block, with the Root Vaults' tunnels over it: white where they run now and ran before, violet where they ran before and no longer do, green where they run only now (their bends); in `remix_seas/`. Both are slow on ground nobody has asked about yet, and the server stands still while they run (8 minutes for `find 600`) |
| `/depths ruins` | the ruin town you stand in: its ruins and paths, numbered, each with its kind, where it stands, its size, what it holds (centrepiece, buried room, chest, glyph, by the road) and its look, and its roads' pieces and the remains beside them; works from the server console with `execute positioned` |
| `/depths ruins tp <n>` | onto the middle of the town's n-th ruin or path |
| `/depths ruins site` | the ruin site of the cell you stand in: its towns (the main town first), where each starts, how far off it is and whether it stands, and its roads; works from the server console with `execute positioned` |
| `/depths ruins plan` | the town that starts in your chunk, or else the site's town nearest you, as it would be planned, without making anything: its ruins, paths and road pieces, or that none fits there; `/locate structure esoterra_depths:ruin_pocket` finds the nearest main town |
| `/depths land` | the land under you and the sub-biome there, the ground's height over the sea, the temperature, the height band (its edges' wandering and shift there), the patch, what the land layout reads there (its place and measures, since 0.46.0) and any hidden landscape near; works from the server console with `execute positioned` |
| `/depths land census [radius] [step]` | the land round you (3000 blocks, a column every 16, if not given): each biome's ground heights over the sea (least, 5th to 95th percentile, most) and mean temperature, the heights in 10-block bins with their commonest biomes, the bands' shares and the sub-biomes' columns, in `remix_land/`; makes no chunk (about 15 s for 4000) |
| `/depths land map [radius] [scale]` | a picture of the land round you from above (1500 blocks, a pixel every 4, if not given): the sea by its depth, the land by height band (lowland green, foothills olive, montane dark green, alpine grey, snow white), sub-biomes lighter, biome borders dark; in `remix_land/` |
| `/depths land entrances [radius] [step]` | the ways into the caves round you (2000 blocks, a column every 4, if not given), by the land they lie in: each one's kind, middle, ground, length and width, and how many each land has for its size; writes them to `remix_land/`; works from the server console with `execute positioned` and takes about a minute |
| `/depths land buildings [radius] [set]` | what would be built on the land round you (2000 blocks if not given; with `set` only the structure sets with that in their names, `mansions` say) and how near it comes to a way into the caves, each kind counted with and without the rule that keeps it off; for villages and outposts how far the land is heaped up and cut back for their houses (0.49.4); every building and its least distance in `remix_land/`; makes no chunk, and holds the server while it runs (about 90 s for 2000) |
| `/depths shapes <kind> [n] [view]` | the nearest of one kind of the Upper Caves' shapes within 640 blocks (`warrens`, `mouth`, `rifts`, `halls`, `sinkholes`, `hollows`, `bulbs`, since 0.45.9 `cliffs` and `pools`, and more), and with `view` you are set down before the `n`th nearest; without a kind, everything the shapes know of the column you stand in |
| `/depths land offline <radius>` | the ground and the pack's rock round you as one file in `remix_land/`, to work the caves' shapes out on without the game |
| `/depths land dump <radius> <step>` | the ground's height, the land and the sub-biome of every column round you, and since 0.46.0 its climate, as one binary file in `remix_land/` for offline maps and measurements; makes no chunk |
| `/depths land pack <radius>` | everything a coast's shapes read of the pack's land round you (ground, lands, warmth, rock and hidden sites), for drawing a coast without the game |
| `/depths slice [x\|z] [half width]` | a picture of the blocks under you, in `remix_slices/` |
| `/depths columns [count]` | the search for water another mod makes down far columns (Alex's Mobs', for a pupfish pond), down to the last row it would take a pond in and down to the floor, against each column worked out whole: `count` columns (8 if not given, at most 64) 640 blocks and more round you, each answer compared and all timed (see **Searches down a column**); holds the server while it runs |
| `/depths census [radius]` | how overgrown and lit the caves around you are, per biome |
| `/depths lava` | the Basalt Galleries' lava cycle: its phase, the time left in it, the lava's height, how many chunks round the players are still catching up, and what the flood costs per tick |
| `/depths lava set <phase> [seconds]` | jumps the cycle to that far into `calm`, `warning` (the quakes' build-up), `rise`, `full` or `drain` |
| `/depths lava level <blocks>` | jumps the lava to that height over its table (0 to 127 with the layer's default shape) and holds the cycle there |
| `/depths lava freeze`, `/depths lava unfreeze` | holds the cycle where it is, or lets it run on |
| `/depths lava length <minutes>` | the cycle's length from now on, keeping its place in the phase (0: back to the config's) |
| `/depths deadends [radius]` | the blind cave ends left above the old floor in the loaded chunks round you, what lies round them, how many generation joined and why the rest were not, any lava in the caves there, and how many of the surface biome's ore placements generation let into the plant caves' and entrances' rock |
| `/depths gold [radius]` | the gold in the loaded chunks within that many chunks (8 if not given), and how many of them are badlands: Native Gold (how many, in how many chunks, its rows, the nearest), gold quartz above the first band (and how much under badlands) and under it, and what generation set down and took out since the server started; works from the server console with `execute positioned` |
| `/depths gold tp [n]` | in front of the n-th nearest cluster of Native Gold showing in a wall (1 if not given), close enough that the block under the cross is one of its ores |
| `/depths nether [radius]` | in the Nether, the loaded chunks within that many chunks (6 if not given): the quartz veins' crimsite and quartz ore (vanilla's, and Esoterra: Core's crimsite nether quartz ore), any of Create's band stones, the nether gravel, its slabs and how many of them Terrain Slabs laid, any gravel left and Terrain Slabs' gravel slabs (none in new chunks), and what the gravel passes did since the server started; works from the server console with `execute in minecraft:the_nether positioned` |
| `/depths nether tp veins [n]`, `/depths nether tp gravel [n]` | to a spot in the open looking at the stretch of quartz vein, or of nether gravel (a beach, a patch, a blob in a wall), within 8 chunks that shows the n-th most (1 if not given) |
| `/depths groups list [radius]` | the groups of hostile mobs round you: each one's leader, members and how far they keep |
| `/depths groups here` | the group home of the ground or cave where you are, the ruin site you stand in and the undead it would take, the ruin sites loaded round you, whether it is night, the groups of each home round you, and any monsters round you in no group |
| `/depths groups spawn <kind>` | a group of `zombies`, `skeletons`, `spiders`, `witches`, `creepers`, `slimes`, `husks`, `strays` or `drowned` near you, at the first place of its home dark enough to take it (the undead at a ruin site round you, by day too; drowned only in its water) |
| `/depths groups stats` | what the group spawner has done since the server started |
| `/depths foes` | the reworked hostile mobs within 24 blocks of you: what each is doing, its health and what it is after; how many hold a turn at you and how many wait; how long since you were last hurt, and whether your health is coming back |
| `/depths foes hold <targets> <move> <phase> <ticks> <at>` | holds mobs still `at` ticks into a phase of a move `ticks` long (`slam windup 10 5`), drawn so on every game that sees them, for pictures; give them `NoAI` first, or their own fight poses them otherwise |
| `/depths foes release <targets>` | lets them go |
| `/depths ember spawn` | a heliozoa where you look, stood up on its spines over the floor there |
| `/depths ember list [radius]` | the heliozoa round you (64 blocks), nearest first: where each is, what it is doing (whom it chases) and how fast it goes |
| `/depths ember tp [n] [distance]` | to the n-th nearest heliozoa, standing 8 blocks (or the distance given) ahead of it on its tunnel's floor, facing it |
| `/depths ember flare` | the nearest heliozoa flares, as if hurt, for ten seconds |
| `/depths ember chase` | the nearest heliozoa (within 32 blocks) comes for you, as if you hurt it |
| `/depths ember refill` | one heliozoa set down out of sight round you now, as the top-up near players would |
| `/depths ember counts` | the floors looked at and the heliozoa set down with the world since the server started, and by the top-up |
| `/depths bats spawn [count]` | a colony of Cave Bats (kept for good) hanging at home from the ceiling over where you look |
| `/depths bats list [radius]` | the colonies round you (64 blocks), nearest first, and what each is doing |
| `/depths bats startle`, `/depths bats scatter` | the nearest colony goes up as if you had walked under it, or bursts apart as if struck at |
| `/depths bats land`, `/depths bats home` | the nearest colony hangs at once from the best ceiling near it, or flies home now |
| `/depths bats view [distance]` | into the air about 8 blocks (or the distance given) from the colony that went up last (in the last half minute) or else the nearest, a little under it, facing it |
| `/depths bats lizard [distance] [hunt]` | a Mossback set down about 24 blocks (or the distance given) from the floor under the nearest colony, walking (or with `hunt`, running) there |
| `/depths bats homes` | the colonies set down with the world since the server started (and how many gave way to one close by in the same cave), those loaded now, those the slow spawner brought into caves made before, and vanilla's bats: how many biomes still list them among their spawns (none, when the mod's biome modifier works) and how many were kept out or cleared; and how many loaded colonies have a home out in the open or none, and since the start how many loaded in the air, lost their way back in from the open, moved from the open to a cave, or left with no cave near |
| `/depths bats density [radius] [samples]` | at random spots a player could stand on in the Upper Caves round you, how many colonies are within 32 and 64 blocks and in sight |
| `/depths bats watch [ticks]` | every colony writes what it does (startles, flights, roosts, homecomings) to the server log as `[bats]` lines for a while |
| `/depths bats way`, `/depths bats ways [radius]` | the nearest colony's way to the sky planned again now (its points, how far through the cave, where it comes out), or every colony's within 160 blocks (or the radius given): how many have one, how long they are |
| `/depths bats dusk`, `/depths bats dawn` | the nearest colony with a way to the sky goes out for the night now along it, or the nearest one out comes home now |
| `/depths bats ambush` | a Mossback set down lying still where the nearest colony's way to the sky passes low over a dry floor, its jaws in reach of it, and for two minutes every Mossback in wait by a stream snaps a bat out of it; you are taken to watch its jaws (then send the colony out with `dusk` or the time) |
| `/depths bats mouth [distance]` | to watch the mouth of the nearest colony's way to the sky from outside, about 10 blocks (or the distance given) off the way its bats come out |
| `/depths mossback hold [what]` | the nearest Mossback holds that animal (a Cave Bat if not named) up in its jaws for a minute, as just after a snap |
| `/depths mossback sight` | what the nearest Mossback makes of you: how far off you are, how far round from its look, sneaking or not, rock between, and whether it sees you and would notice you |
| `/depths mossback trace [ticks]` | logs what every Mossback within 64 blocks does every 4 ticks (state, rush, place, how far it went a tick, its quarry) as `[mossback trace]` lines in the server log |

## Building

```
./gradlew build                 # jar in build/libs, runs the terrain tests
python3 tools/gen_data.py       # regenerates every datapack JSON, model, texture and lang file from tools/*.py
python3 tools/synth_sounds.py   # regenerates the drips (plops and splashes), the Deep Blue Rift's roar and the rolls of distant rumbling
python3 tools/synth_layer_sounds.py  # regenerates each layer's own ambience (crickets, cold draft, vents, the Galleries' rumble) and the lake ice
python3 tools/synth_surface_sounds.py  # regenerates the lands' sounds on the surface (a name or two after it: only those)
python3 tools/synth_lava_sounds.py  # regenerates the lava cycle's rumbles and surge
python3 tools/synth_swing_sounds.py # regenerates the swings' and the hunters' wind-up sounds
```

The Distant Horizons API (`dh_api_version` in `gradle.properties`, 7.1.0) is compile only: the build takes
`libs/DistantHorizonsApi-<version>.jar` when it is there and Modrinth's maven otherwise. Nothing of it goes in the jar.
Since 0.39.3 the far-column mixin also compiles against Distant Horizons itself (`dh_version`, 3.3.0, the oldest the
mod supports; `libs/DistantHorizons-<version>-fabric-forge.jar` or Modrinth's maven), compile only as well.

`src/preview` holds an offline preview (`TerrainPreview`) that draws each deep layer's network, sections through its
set pieces and the stack of layers without Minecraft. The generated folders are owned by
`tools/gen_data.py`: edit the Python, not the JSON.

### Branches and releases

`main` is the version players have: it moves only on a release, and each release is tagged `v<version>`. Work lands
on `dev` first.

- New work branches from `dev`, and its pull request merges into `dev`. A build takes the version one above the last
  build's (`mod_version` in `gradle.properties`); a change to only tools, tests or docs takes none.
- A release moves `main` forward to the `dev` commit the published jar was built from, and tags it. Run the whole
  test suite on that build first. `python3 tools/release.py 0.39.0` shows what releasing 0.39.0 would do and lists
  the pull requests since the last release, for the release notes; `--go` does it. It takes the newest `dev` commit at
  that version (docs merged after the build go with it), only ever fast-forwards `main`, and stops, changing nothing,
  when the version is already tagged or not above the last release's.
- A fix that can't wait for the next release branches from `main` and merges into `main`, with a fourth number on the
  version it fixes (0.39.0 fixed is 0.39.0.1). `python3 tools/release.py 0.39.0.1 --go` tags it; then `main` is
  merged into `dev`, keeping `dev`'s own `mod_version`, so `dev` has the fix and the next release fast-forwards again.
- `tools/quicktest.py` and `tools/look_preview.py` count a branch's changes from where it left `dev`, or `main` for a
  fix.

### Testing only what a change touches

The whole test suite takes over 20 minutes on a fast desktop and an hour or more on a small cloud machine. For a change
to a few files:

```
python3 tools/quicktest.py            # the tests that ran the changed code, and the guards; records what they ran
python3 tools/quicktest.py --plan     # which tests it would run and why, with the time each took last, without running
python3 tools/quicktest.py --area creature --tests 'Skein*'   # tests by package or class name instead
python3 tools/quicktest.py --catch-up # also the tests whose code other merges changed since they last ran
python3 tools/quicktest.py --status   # how much of the suite the test map knows, and how fresh it is
```

For the files changed since the branch left `dev` (or `main`, for a fix to a release), committed or not, it picks every
test class that ran code from a changed file when it last ran, every test class that names a changed class or reads a
changed resource, a changed test class itself, and the guards: `CommonClassesTest` after any Java change and, after a
change to `tools/` or the data, a check (in a scratch copy) that `tools/gen_data.py` still writes exactly the data in
the repo, then `tools/check_data.py`. What each test class ran comes from the test map, which every quick run keeps
fresh: Gradle's `-PtestMap` runs the tests under JaCoCo's agent and writes, for each test class, the classes it ran
(`build/test-map/`). `--all` records the whole suite. The big world-generation tests are tagged `unrecorded`
(`@Tag("unrecorded")`): JaCoCo makes them 3 to 25 times slower (GalleriesFieldTest 139 s plain, 17 minutes recorded), so
a `-PtestMap` run leaves them out and the quick test runs them in a Gradle run of its own without the agent, keeping
what a recording last found them to run; `--record-all` (`-PrecordAll`) records them too. Tag a test the same way when
the agent makes it minutes slower. Run the whole suite before a release, as before.

```
python3 tools/look_preview.py                         # every block and item whose texture, model or block state changed
python3 tools/look_preview.py glowbell 'jellyfish*'   # blocks and items by id
python3 tools/look_preview.py --textures 'block/glow_mat_*'
```

draws a sheet in a second or two, without the game (`build/look-preview/`): each block in 3D from the south-east and
the north-west as the game bakes its model (element and block state turns, face UVs and their turns, the game's face
shading, back faces culled, cutout, cutout_mipped and translucent transparency, the block atlas's paletted sprites),
and, when a face glows (Forge's `block_light`), as it reads in a dark cave, from the side that shows the glow; each item
as its sprite; every texture its faces draw, large with its pixel grid. Each look is named by its block state (a
multipart part by its condition). Other mods' models and textures come from their jars in Gradle's caches. It leaves
out what is drawn in code (block entities, creatures), shaders, the world's light and `uvlock` (it says so on the
block).

For a look in the game without the pack, the test rig's `quick.sh` starts a fresh world at the spot the check looks
at, or a flat one for blocks, items and creatures on a stand, through two JVM properties:
`-Desoterra_depths.dev.spawnAt=x,z` (or `x,y,z`) puts a new world's spawn there with no spawn search (a world that
exists keeps its own), and `-Desoterra_depths.dev.spawnRadius=r` (1 to 11) prepares and keeps loaded a start area of
radius r instead of vanilla's 11 (21 x 21 ticking chunks; 2 is 3 x 3). Neither does anything when unset.

package com.explorationremix.world.terrain;

/**
 * The cave biomes the deep world places itself: the four deep layers' biomes, and the two regions carved into the
 * pack's own caves above the first band. The game-side registry maps these to biome ids.
 */
public enum DeepBiome {
    // Blue Reaches
    DEEP_BLUE_RIFT("deep_blue_rift", Role.ROUTE),
    DEEP_DARK("minecraft:deep_dark", Role.HUNTING),
    ASURINE_GEODES("asurine_geodes", Role.REFUGE),
    // Deep Gardens
    LANTERN_LAKE("lantern_lake", Role.ROUTE),
    EMBER_GARDENS("ember_gardens", Role.HUNTING),
    RUST_SPRINGS("rust_springs", Role.REFUGE),
    // Basalt Galleries (since 0.5 the bottom layer, under the Wasteland)
    BASALT_GALLERIES("basalt_galleries", Role.ROUTE),
    OBSIDIAN_TUBES("obsidian_tubes", Role.REFUGE),
    // Upper caves, carved into the pack's caves between y -64 and about 0
    SILVER_FERN_RIFT("silver_fern_rift", Role.SAFE),
    IVORY_ROOT_CAVERN("ivory_root_cavern", Role.SAFE),
    // Since 0.5 (appended so the older biomes keep their feature order). The Wasteland: the old Basalt Galleries' look,
    // where predators will hunt, and its bare refuge.
    WASTELAND("wasteland", Role.HUNTING),
    ASH_HOLLOWS("ash_hollows", Role.REFUGE),
    // The Basalt Galleries' lifeless sub-biomes (Taran's pick, 2026-11-01): the crater where eruptions start, basalt
    // column tops over the lava, and rifts of banded lava flows (red Create scoria until 0.20.4, when Taran asked for no
    // scoria: now the Basalt Rifts, basalt and smooth basalt with thin scorchia bands; the id stays for old worlds).
    CALDERA("caldera", Role.ROUTE),
    CAUSEWAY("causeway", Role.ROUTE),
    SCORIA_CANYONS("scoria_canyons", Role.ROUTE),
    // Deep Gardens round 2 (appended, as above): the vent field's three bands, top to bottom. The older Deep Gardens
    // biomes stay, for worlds that hold them.
    SEEP_BEDS("seep_beds", Role.ROUTE),          // top band: the oil seep flats
    CHIMNEY_HALLS("chimney_halls", Role.REFUGE), // middle band: the dark chimneys
    VENT_DOMES("vent_domes", Role.HUNTING),      // bottom band: the live vent domes, with the most neon life
    // 0.47.0, the element caves (appended, as above), each round one or a few chemical elements. In the Blue Reaches,
    // rooms of their own in the network: lithium's great crystals, and rubidium's and caesium's mica.
    KUNZITE_HALLS("kunzite_halls", Role.ROUTE),
    LEPIDOLITE_GROTTO("lepidolite_grotto", Role.ROUTE),
    // uranium's ore, in the Ash Hollows since 0.48.4 (PitchblendeHollow; the Blue Reaches first, then the Deep Gardens)
    PITCHBLENDE_HOLLOWS("pitchblende_hollows", Role.ROUTE),
    // In the Basalt Galleries, whole halls of the main Galleries: chromium's striped reefs, frozen falls of nickel ore, and
    // cobalt's blooms, which tell the time of the lava by their colour.
    CHROMITE_REEFS("chromite_reefs", Role.ROUTE),
    NICKEL_FALLS("nickel_falls", Role.ROUTE),
    COBALT_GARDENS("cobalt_gardens", Role.ROUTE),
    // 0.48.3, small groves of Blacklight Caps in the upper two bands of the vent field (GardensGrove; 0.48.2's lay in the
    // lower two, whole lands of them)
    BLACKLIGHT_GROVES("blacklight_groves", Role.ROUTE),
    // 0.48.4, dark rooms of glowworms over one broad pool of oil, in the lower two (GardensGrove.seep; 0.48.2 had them as
    // whole lands)
    STARLIT_SEEPS("starlit_seeps", Role.ROUTE);

    /** Refuges are bare and calm, routes have some growth, hunting grounds are the most overgrown; upper caves are safe. */
    public enum Role { REFUGE, ROUTE, HUNTING, SAFE }

    public final String id;
    public final Role role;

    DeepBiome(String id, Role role) {
        this.id = id;
        this.role = role;
    }
}

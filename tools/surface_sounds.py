"""Which lands on the surface sound like what (0.49.2), as biome tags the client's LandSounds reads. Called from surface.py.

Most of what is heard outdoors goes by what stands round the player (leaves, needles, grass, water, height), so most lands
need no word here, another mod's neither. These tags say only what the blocks cannot. A sub-biome joins the tags its parent is
in (SubBiomeTags), so a tag that names the swamp has the marshes too.
"""
MOD = "esoterra_depths"
MC = "minecraft"


def own(*names): return [f"{MOD}:{n}" for n in names]
def game(*names): return [f"{MC}:{n}" for n in names]


SOUNDS = {
    # still, warm air in place of a breeze through grass, and no crickets
    "dry": game("desert", "badlands", "eroded_badlands") + own("red_cliffs", "sun_cliffs", "red_river", "sand_river"),
    # thick with insects, by day too
    "jungle": ["#minecraft:is_jungle"] + own("jungle_river", "fern_cliffs"),
    # frogs at night (the swamp's and the mangroves' own lands join them: cypress swamps, reed marshes, mistfens)
    "frogs": ["#forge:is_swamp"] + game("swamp", "mangrove_swamp") + own("reed_banks", "savanna_wetland", "spruce_bogs", "oasis"),
    # old trees that creak as the wind leans on them
    "old_woods": game("dark_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga") + own(
        "old_oakwood", "rootheave_wood", "cypress_swamp", "mistfens", "windbent_pines", "snowy_windbent_pines", "frost_woods", "cloud_forest"),
    # where something booms far off over the water at night
    "deep_swamp": own("cypress_swamp", "mistfens"),
    # the water in these is the sea, and has surf; any other lies still and laps
    "sea": ["#minecraft:is_ocean", "#minecraft:is_beach"] + game("stony_shore", "mushroom_fields"),
    # warm, but no crickets: nothing lives there that would sing
    "quiet_nights": game("mushroom_fields"),
}
# leaves that sigh in the wind as needles do, and do not rustle
NEEDLES = ["minecraft:spruce_leaves"]


def write_all(tag, known):
    """known: every surface biome's id, vanilla's and our own; a name that is none of them is a mistake here."""
    for kind, lands in SOUNDS.items():
        for land in lands:
            assert land.startswith("#") or land in known, f"sounds/{kind}: {land} is not a land on the surface"
        assert len(lands) == len(set(lands)), kind
        tag(MOD, "worldgen/biome", "sounds/" + kind, lands)
    tag(MOD, "blocks", "needle_leaves", NEEDLES)

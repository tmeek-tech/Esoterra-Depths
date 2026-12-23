"""The caves under the jungles (biome overhaul, Phase 5, 0.44.2): the Lush Fern Rift and the Lush Root Cavern, which take
the place of the Silver Fern Rift and the Ivory Root Cavern under jungles and mangrove swamps (DeepBiomeResolver,
UpperShapes.underJungle). The same shapes, overgrown: veridium in their walls and moss over their ledges come from the
rock itself (Palette.lushRift, lushIvory); what grows on it is here. Called from worldgen.build_features, after the caves
they are kin to, whose glowing plants, caps and pearls they share (the features there that list them)."""
import worldgen as w

RIFT, CAVERN = "lush_fern_rift", "lush_root_cavern"
LOCAL, WALLS, PLANTS = "local_modifications", "underground_decoration", "vegetal_decoration"
SOFT = ["minecraft:moss_block", "minecraft:clay", "minecraft:grass_block", "minecraft:dirt", "minecraft:rooted_dirt"]
MOD, simple, state, uniform = w.MOD, w.simple, w.state, w.uniform


def upper(n): return [w.count(n), w.SQUARE, w.layer("upper")]
def on_floors(n, *more): return upper(n) + w.floor() + [*more, w.BIOME]
def on_ceilings(n, *more): return upper(n) + w.ceiling() + [*more, w.BIOME]
def weighted(*pairs): return {"type": "minecraft:weighted_state_provider", "entries": [{"data": d, "weight": k} for d, k in pairs]}
def grows(plant): return {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:would_survive", "state": plant}}
def on_soft(): return {"type": "minecraft:block_predicate_filter",
                       "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": SOFT}}


def wall_ferns(n, on):
    """The gullies' hanging ferns, in all three sizes, down the lips of the ledges and out of the damp walls."""
    sizes = weighted(*((state(f"{MOD}:wall_fern", size=k), share) for k, share in ((0, 3), (1, 4), (2, 4))))
    return w.attach(sizes, "walls_hanging", n, f"#{MOD}:{on}", radius=6, height=5)


def tree_ferns(tries, *heights):
    """A few tree ferns together: a foot of roots, a stem, a crown where there is room for it, young crowns between them."""
    stem = f"{MOD}:tree_fern_stem"
    def grown(lo, hi):
        return {"type": "minecraft:block_column", "config": {
            "direction": "up", "allowed_placement": w.AIR, "prioritize_tip": True,
            "layers": [{"height": 1, "provider": simple(stem, foot="true")}, {"height": uniform(lo, hi), "provider": simple(stem, foot="false")},
                       {"height": 1, "provider": simple(f"{MOD}:tree_fern", raised="true")}]}}
    young = {"type": "minecraft:simple_block", "config": {"to_place": simple(f"{MOD}:tree_fern", raised="false")}}
    here = [grows(state(f"{MOD}:tree_fern", raised="false"))]
    kinds = [{"feature": {"feature": grown(*h), "placement": here}, "chance": .3} for h in heights]
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": 4, "y_spread": 2, "feature": {
        "feature": {"type": "minecraft:random_selector", "config": {"features": kinds, "default": {"feature": young, "placement": here}}},
        "placement": w.floor(steps=5)}}}


def under_rock():
    """Keeps to spots under the cave's own rock or moss, so that nothing hangs from the halls' jellyfish caps."""
    return {"type": "minecraft:block_predicate_filter",
            "predicate": {"type": "minecraft:matching_block_tag", "offset": [0, 1, 0], "tag": f"{MOD}:cave_rock"}}


def undergrowth():
    """Ferns and grass, with a carpet of moss here and there."""
    return weighted((state("minecraft:fern"), 5), (state("minecraft:large_fern"), 3), (state("minecraft:grass"), 3), (state("minecraft:moss_carpet"), 2))


def floor_plants(tries, xz):
    return w.patch(undergrowth(), state("minecraft:fern"), tries=tries, xz=xz, y=3, on=SOFT)


def dripleaves(tries):
    """Big and small dripleaves out of the clay under shallow water and on the banks."""
    return {"type": "minecraft:random_patch", "config": {"tries": tries, "xz_spread": 4, "y_spread": 1, "feature": {
        "feature": "minecraft:dripleaf",
        "placement": w.floor(steps=4, through=w.AIR_OR_WATER) + [
            {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": ["minecraft:clay"]}}]}}}


def build_features():
    # a pool or two of clay with dripleaves, flush in the treads of the halls
    w.feature("lush_root_cavern/clay_pools", LOCAL, [CAVERN],
              {"type": "minecraft:waterlogged_vegetation_patch", "config": {
                  "replaceable": f"#{MOD}:cave_rock", "ground_state": simple("minecraft:clay"),
                  "vegetation_feature": {"feature": "minecraft:dripleaf", "placement": []}, "surface": "floor", "depth": 2,
                  "extra_bottom_block_chance": .8, "vertical_range": 4, "vegetation_chance": .12, "xz_radius": uniform(3, 5),
                  "extra_edge_column_chance": .6}},
              on_floors(1))

    # moss over the rift's banks, down where the rock is blue and its own moss thin
    w.feature("lush_fern_rift/moss_banks", LOCAL, [RIFT],
              {"type": "minecraft:vegetation_patch", "config": {
                  "replaceable": f"#{MOD}:cave_rock", "ground_state": simple("minecraft:moss_block"),
                  "vegetation_feature": {"feature": {"type": "minecraft:simple_block", "config": {"to_place": undergrowth()}}, "placement": []},
                  "surface": "floor", "depth": 1, "extra_bottom_block_chance": 0, "vertical_range": 5, "vegetation_chance": .3,
                  "xz_radius": uniform(4, 7), "extra_edge_column_chance": .5}},
              on_floors(7))

    # sheets of growth on the walls, before the plants of the floors and the ceilings take their spots
    w.feature("lush_fern_rift/wall_ferns", WALLS, [RIFT], wall_ferns(96, "damp_wall"), on_floors(30))
    w.feature("lush_root_cavern/wall_ferns", WALLS, [CAVERN], wall_ferns(64, "cave_rock"), on_floors(12))
    # Immersive Weathering's ivy over the rift's walls and vaults from top to bottom (none in the halls: Taran, 0.14.0)
    w.feature("lush_fern_rift/ivy", WALLS, [RIFT],
              w.attach(simple("immersive_weathering:ivy"), "walls_ceiling", 48, f"#{MOD}:cave_rock", radius=6, height=6), upper(16) + [w.BIOME])

    w.feature("lush_fern_rift/tree_ferns", PLANTS, [RIFT], tree_ferns(9, (1, 2), (3, 5)), on_floors(5))
    w.feature("lush_root_cavern/tree_ferns", PLANTS, [CAVERN], tree_ferns(8, (1, 2), (2, 4)), on_floors(2))
    # the mod's weeping ivy under the vaults (in the jungles' green here, ClientSetup.greened), a curtain of glow berries
    # now and then, and a few spore blossoms, whose spores drift through the air under them. The berries light the place,
    # but they are its one warm colour: a third as many as at first, close together, so that views stay open between them.
    w.feature("lush_fern_rift/vines", PLANTS, [RIFT], w.hanging_patch(w.berry_vines(2, 14, .2), tries=11, xz=3, y=3, keep=[under_rock()]), on_ceilings(4))
    w.feature("lush_root_cavern/vines", PLANTS, [CAVERN], w.hanging_patch(w.berry_vines(1, 8, .14), tries=9, xz=3, y=2, keep=[under_rock()]), on_ceilings(2))
    w.feature("lush_fern_rift/weeping_ivy", PLANTS, [RIFT],
              w.hanging_patch(w.hanging_column(f"{MOD}:weeping_ivy_plant", f"{MOD}:weeping_ivy", 2, 12), tries=10, xz=5, y=3, keep=[under_rock()]), on_ceilings(16))
    w.feature("lush_root_cavern/weeping_ivy", PLANTS, [CAVERN],
              w.hanging_patch(w.hanging_column(f"{MOD}:weeping_ivy_plant", f"{MOD}:weeping_ivy", 1, 7), tries=9, xz=4, y=2, keep=[under_rock()]), on_ceilings(8))
    w.feature("lush_caves/spore_blossoms", PLANTS, [RIFT, CAVERN],
              {"type": "minecraft:simple_block", "config": {"to_place": simple("minecraft:spore_blossom")}},
              on_ceilings(4, under_rock(), grows(state("minecraft:spore_blossom"))))

    w.feature("lush_caves/dripleaves", PLANTS, [RIFT, CAVERN], dripleaves(16), upper(14) + w.floor(through=w.AIR_OR_WATER) + [w.BIOME])
    w.feature("lush_caves/azaleas", PLANTS, [RIFT, CAVERN],
              w.patch(w.mix((simple("minecraft:azalea"), 4), (simple("minecraft:flowering_azalea"), 1)), state("minecraft:azalea"), tries=8, xz=4, y=2, on=SOFT),
              on_floors(3))
    w.feature("lush_fern_rift/floor_plants", PLANTS, [RIFT], floor_plants(40, 5), on_floors(50))
    w.feature("lush_root_cavern/floor_plants", PLANTS, [CAVERN], floor_plants(32, 5), on_floors(26))

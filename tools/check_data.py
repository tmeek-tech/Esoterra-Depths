#!/usr/bin/env python3
"""Checks the generated datapack against the ids the game knows, so a typo fails here instead of stopping a world from
loading. Minecraft refuses the whole datapack over one unknown id ("Unknown registry key"), and unit tests never load
it, so gen_data.py runs this after writing.

Known ids: vanilla 1.20.1 and Create 6.0.8 from tools/known_ids.json, the few of Immersive Weathering's the mod uses
(listed here); the mod's own blocks from its blockstates, its
features, placements and state providers from ERWorldgen.java, its block tags from the files gen_data.py wrote.
Ids of other namespaces (forge tags and the like) are not checked.
"""
import json, os, re, sys
from graphlib import CycleError, TopologicalSorter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src/main/resources")
MOD = "esoterra_depths"
DATA = os.path.join(RES, "data", MOD)


# Immersive Weathering 2.0.5's ids the mod uses (a required dependency since 0.4.1), from its jar.
IW_BLOCKS = {"frosty_fern", "frosty_grass", "frost", "icicle", "ivy",
             # 0.39.9: the leaf piles the temperate lands' litter lays
             *(f"{w}_leaf_pile" for w in ("oak", "birch", "dark_oak", "spruce", "acacia")),
             # 0.43.3: the moss that grows over the cypresses and their fallen trunks
             "moss"}
IW_FEATURES = {"icicle_cluster"}
# Vanilla 1.20.1's tree decorators, which the tree builder's trees take (surface.py, 0.39.8).
TREE_DECORATORS = {"minecraft:" + i for i in ("trunk_vine", "leave_vine", "cocoa", "beehive", "alter_ground", "attached_to_leaves")}
# Vanilla tree parts used by the temperate bushes and the raised mangroves.
TREE_PARTS = {"minecraft:" + i for i in ("bush_foliage_placer", "straight_trunk_placer", "two_layers_feature_size",
                                            "mangrove_root_placer", "upwards_branching_trunk_placer", "random_spread_foliage_placer")}


def load(path):
    with open(path) as f:
        return json.load(f)


def files(folder):
    """Every json under folder, by its id (path without the extension)."""
    out = {}
    for base, _, names in os.walk(folder):
        for n in names:
            if n.endswith(".json"):
                p = os.path.join(base, n)
                out[os.path.relpath(p, folder)[:-5].replace(os.sep, "/")] = p
    return out


def registered(kind):
    """Names the mod registers with KIND.register("name", ...) in ERWorldgen.java."""
    src = open(os.path.join(ROOT, "src/main/java/com/explorationremix/registry/ERWorldgen.java")).read()
    return set(re.findall(kind + r'\.register\(\s*"([a-z0-9_/]+)"', src))


def main():
    known = load(os.path.join(ROOT, "tools/known_ids.json"))
    ids = {
        "feature": {"minecraft:" + i for i in known["feature"]} | {f"{MOD}:{i}" for i in registered("FEATURES")},
        "placement": {"minecraft:" + i for i in known["placement_modifier_type"]} | {f"{MOD}:{i}" for i in registered("PLACEMENT_TYPES")},
        "provider": {"minecraft:" + i for i in known["block_state_provider_type"]} | {f"{MOD}:{i}" for i in registered("STATE_PROVIDERS")},
        "predicate": {"minecraft:" + i for i in known["block_predicate_type"]},
        "int": {"minecraft:" + i for i in known["int_provider_type"]},
        "float": {"minecraft:" + i for i in known["float_provider_type"]},
        "height": {"minecraft:" + i for i in known["height_provider_type"]} | {f"{MOD}:{i}" for i in registered("HEIGHT_PROVIDERS")},
        "block": {"minecraft:" + i for i in known["block"]} | {"create:" + i for i in known["create_block"]}
                 | {f"{MOD}:{i}" for i in files(os.path.join(RES, "assets", MOD, "blockstates"))}
                 | {"immersive_weathering:" + i for i in IW_BLOCKS},
    }
    ids["feature"] |= {"immersive_weathering:" + i for i in IW_FEATURES}
    any_type = set().union(*(v for k, v in ids.items() if k != "block")) | TREE_DECORATORS | TREE_PARTS \
        | {f"{MOD}:{i}" for i in registered("TREE_DECORATORS")}
    block_tags = {f"#{MOD}:{t}" for t in files(os.path.join(DATA, "tags", "blocks"))}
    configured = files(os.path.join(DATA, "worldgen", "configured_feature"))
    placed = files(os.path.join(DATA, "worldgen", "placed_feature"))
    errors = []

    def block(where, b):
        if not isinstance(b, str):
            return
        if b.startswith("#"):
            if b.startswith(f"#{MOD}:") and b not in block_tags:
                errors.append(f"{where}: no block tag {b}")
        elif b.split(":")[0] in ("minecraft", "create", MOD, "immersive_weathering") and b not in ids["block"]:
            errors.append(f"{where}: unknown block {b}")

    def typed(where, obj, kind):
        t = obj.get("type") if isinstance(obj, dict) else None
        if isinstance(t, str) and t not in ids[kind]:
            errors.append(f"{where}: unknown {kind} type {t}")

    def walk(where, obj):
        """Checks every typed object (a feature where it has a config, a placement in a placement list, any other
        type against all the registries above) and every block name."""
        if isinstance(obj, dict):
            t = obj.get("type")
            if isinstance(t, str) and t not in any_type:
                errors.append(f"{where}: unknown type {t}")
            if "type" in obj and "config" in obj:
                typed(where, obj, "feature")
            if "Name" in obj:
                block(where, obj["Name"])
            if t == "minecraft:matching_blocks":
                for b in obj["blocks"] if isinstance(obj["blocks"], list) else [obj["blocks"]]:
                    block(where, b)
            if "feature" in obj and "placement" in obj:  # an inline placed feature
                if isinstance(obj["feature"], str):
                    ref(where, obj["feature"])
                for p in obj["placement"]:
                    typed(where, p, "placement")
            # 0.39.9: the selectors take placed features (an id names a placed feature; a configured feature's id there
            # stops the world from loading with "Unbound values in registry ... placed_feature")
            cfg = obj.get("config") if isinstance(obj.get("config"), dict) else {}
            if t == "minecraft:random_selector":
                for f in [e.get("feature") for e in cfg.get("features", [])] + [cfg.get("default")]:
                    placed_ref(where, f)
            elif t == "minecraft:simple_random_selector":
                fs = cfg.get("features")
                for f in fs if isinstance(fs, list) else [fs]:
                    placed_ref(where, f)
            elif t == "minecraft:random_boolean_selector":
                placed_ref(where, cfg.get("feature_true"))
                placed_ref(where, cfg.get("feature_false"))
            for v in obj.values():
                walk(where, v)
        elif isinstance(obj, list):
            # A block list (a HolderSet) is one "#tag" or a list of block ids; a tag inside a list fails to load.
            if any(isinstance(v, str) and v.startswith("#") for v in obj):
                errors.append(f"{where}: a tag inside a list {obj}; use one tag instead")
            for v in obj:
                walk(where, v)

    def ref(where, feature):
        ns, _, path = feature.partition(":")
        if ns == MOD and path not in configured:
            errors.append(f"{where}: no configured feature {feature}")

    def placed_ref(where, feature):
        if isinstance(feature, str) and feature.partition(":")[0] == MOD and feature.partition(":")[2] not in placed:
            errors.append(f"{where}: no placed feature {feature}")

    for name, path in configured.items():
        walk(f"configured_feature/{name}", load(path))
    # 0.39.8: vanilla's own features the mod overrides (its stone blobs and lava lakes, surface.py)
    vanilla = os.path.join(RES, "data", "minecraft", "worldgen")
    for name, path in files(os.path.join(vanilla, "configured_feature")).items():
        walk(f"minecraft configured_feature/{name}", load(path))
    for name, path in files(os.path.join(vanilla, "placed_feature")).items():
        pf = load(path)
        if not isinstance(pf.get("feature"), str) or not pf["feature"].startswith("minecraft:"):
            errors.append(f"minecraft placed_feature/{name}: an override should place vanilla's own feature")
        for p in pf["placement"]:
            typed(f"minecraft placed_feature/{name}", p, "placement")
        walk(f"minecraft placed_feature/{name}", pf["placement"])
    for name, path in placed.items():
        pf = load(path)
        where = f"placed_feature/{name}"
        if isinstance(pf["feature"], str):
            ref(where, pf["feature"])
        else:
            walk(where, pf["feature"])
        for p in pf["placement"]:
            typed(where, p, "placement")
        walk(where, pf["placement"])
    for name, path in files(os.path.join(DATA, "worldgen", "biome")).items():
        for step in load(path).get("features", []):
            for f in step:
                ns, _, p = f.partition(":")
                if ns == MOD and p not in placed:
                    errors.append(f"biome/{name}: no placed feature {f}")
    # Shared plants must be inserted by the same modifier, in a consistent order. Otherwise
    # Forge can insert a third mod's vegetation between two families and create a cycle.
    land_owner, order = {}, TopologicalSorter()
    for name, path in files(os.path.join(DATA, "forge", "biome_modifier")).items():
        m = load(path)
        if m.get("type") == "forge:add_features":
            fs = m.get("features")
            for f in fs if isinstance(fs, list) else [fs]:
                placed_ref(f"biome_modifier/{name}", f)
        for land in m.get("lands", []) if m.get("type") == f"{MOD}:land_features" else []:
            for step, fs in land.get("features", {}).items():
                for f in fs:
                    placed_ref(f"biome_modifier/{name}", f)
                    owner = land_owner.setdefault((step, f), name)
                    if owner != name:
                        errors.append(f"land feature {f} is shared across modifiers {owner} and {name}")
                for first, second in zip(fs, fs[1:]):
                    order.add((step, second), (step, first))
    try:
        order.prepare()
    except CycleError as cycle:
        errors.append(f"land feature order cycle: {cycle.args[1]}")
    for name, path in files(os.path.join(DATA, "tags", "blocks")).items():
        for v in load(path)["values"]:
            block(f"tags/blocks/{name}", v["id"] if isinstance(v, dict) else v)
    # The mod's biomes in #immersive_weathering:icy (so IW's icicles there never melt) also get IW's own icicle clusters
    # from its biome modifier, which ignore the mod's filters: each must be in a forge:remove_features for them.
    icy = os.path.join(RES, "data", "immersive_weathering", "tags", "worldgen", "biome", "icy.json")
    if os.path.exists(icy):
        removed = set()
        for path in files(os.path.join(DATA, "forge", "biome_modifier")).values():
            m = load(path)
            feats = m.get("features")
            feats = [feats] if isinstance(feats, str) else (feats or [])
            if m.get("type") == "forge:remove_features" and "immersive_weathering:icicles" in feats:
                bs = m.get("biomes")
                removed |= set([bs] if isinstance(bs, str) else bs)
        for v in load(icy)["values"]:
            b = v["id"] if isinstance(v, dict) else v
            if b.startswith(MOD + ":") and b not in removed:
                errors.append(f"immersive_weathering icy tag: {b} keeps Immersive Weathering's own icicle clusters")
    errors += bottom_layers(configured, placed)
    errors += structures()
    errors += model_boxes()
    errors += particle_sprites()
    errors += particle_types()
    errors += sound_files()
    return sorted(set(errors))


def structures():
    """0.38.7: every structure of the mod's must be of a type ERStructures.java registers, in a biome tag that is there, and
    in a structure set; a structure set must name structures that are there. A structure whose type is unknown stops the
    world from loading; one without a set never generates. The chests' loot its pieces name (RuinWriter) must be there."""
    errors = []
    src = open(os.path.join(ROOT, "src/main/java/com/explorationremix/registry/ERStructures.java")).read()
    types = {f"{MOD}:{t}" for t in re.findall(r'TYPES\.register\(\s*"([a-z0-9_/]+)"', src)}
    found = files(os.path.join(DATA, "worldgen", "structure"))
    biome_tags = files(os.path.join(DATA, "tags", "worldgen", "biome"))
    in_sets = set()
    for name, path in files(os.path.join(DATA, "worldgen", "structure_set")).items():
        for e in load(path)["structures"]:
            st = e["structure"]
            in_sets.add(st)
            if st.startswith(MOD + ":") and st.split(":", 1)[1] not in found:
                errors.append(f"structure_set/{name}: no structure {st}")
    for name, path in found.items():
        st = load(path)
        if st["type"].startswith(MOD + ":") and st["type"] not in types:
            errors.append(f"structure/{name}: type {st['type']} is not registered in ERStructures")
        b = st.get("biomes")
        if isinstance(b, str) and b.startswith(f"#{MOD}:") and b[len(MOD) + 2:] not in biome_tags:
            errors.append(f"structure/{name}: no biome tag {b}")
        if f"{MOD}:{name}" not in in_sets:
            errors.append(f"structure/{name}: in no structure set, so it never generates")
    for java in ("world/structure/RuinWriter.java",):
        text = open(os.path.join(ROOT, "src/main/java/com/explorationremix", java)).read()
        for table in re.findall(r'new ResourceLocation\(ExplorationRemix\.MOD_ID, "(chests/[a-z0-9_/]+)"\)', text):
            if not os.path.exists(os.path.join(DATA, "loot_tables", table + ".json")):
                errors.append(f"{java}: no loot table {MOD}:{table}")
    return errors


def model_boxes():
    """The game throws away a whole model, and every model made from it, where one box reaches out of -16 to 32 or turns by
    anything but steps of 22.5 degrees up to 45: it then draws the missing texture (0.44.0, the tree ferns' dead fronds)."""
    errors = []
    for name, path in files(os.path.join(RES, "assets", MOD, "models")).items():
        model = load(path)
        for box in model.get("elements", []):
            if any(not -16 <= c <= 32 for c in box["from"] + box["to"]):
                errors.append(f"models/{name}: a box from {box['from']} to {box['to']} reaches out of -16 to 32")
            if box.get("rotation", {}).get("angle", 0) not in (0, 22.5, 45, -22.5, -45):
                errors.append(f"models/{name}: a box turned by {box['rotation']['angle']} degrees")
        parent = model.get("parent", "")
        if parent.startswith(MOD + ":") and not os.path.exists(os.path.join(RES, "assets", MOD, "models", parent.split(":", 1)[1] + ".json")):
            errors.append(f"models/{name}: its parent {parent} is not there")
    return errors


def particle_sprites():
    """Every sprite a particle of the mod's lists must be a texture: a missing one is a missing-texture square in game."""
    errors = []
    folder = os.path.join(RES, "assets", MOD, "particles")
    for name, path in files(folder).items():
        for sprite in load(path).get("textures", []):
            ns, _, tex = sprite.partition(":") if ":" in sprite else ("minecraft", "", sprite)
            if ns == MOD and not os.path.exists(os.path.join(RES, "assets", MOD, "textures", "particle", tex + ".png")):
                errors.append(f"particles/{name}: no texture particle/{tex}.png")
    return errors


def particle_types():
    """Every particle type ERParticles.java registers must have its particles/<name>.json: a type the game binds a sprite
    set to but finds no file for keeps an empty set, and spawning one crashes the game."""
    errors = []
    src = open(os.path.join(ROOT, "src/main/java/com/explorationremix/registry/ERParticles.java")).read()
    folder = os.path.join(RES, "assets", MOD, "particles")
    for name in re.findall(r'PARTICLES\.register\(\s*"([a-z0-9_]+)"', src):
        if not os.path.exists(os.path.join(folder, name + ".json")):
            errors.append(f"particle {MOD}:{name}: registered in ERParticles but no particles/{name}.json")
    return errors


def sound_files():
    """Every sound event ERSounds.java registers must be in sounds.json, and every file of the mod's that sounds.json names
    must be there: the game only logs a missing one and plays nothing."""
    errors = []
    src = open(os.path.join(ROOT, "src/main/java/com/explorationremix/registry/ERSounds.java")).read()
    path = os.path.join(RES, "assets", MOD, "sounds.json")
    events = load(path) if os.path.exists(path) else {}
    for name in re.findall(r'register\(\s*"([a-z0-9_.]+)"\s*\)', src):
        if name not in events:
            errors.append(f"sound {MOD}:{name}: registered in ERSounds but not in sounds.json")
    registered = set(re.findall(r'register\(\s*"([a-z0-9_.]+)"\s*\)', src))
    for biome, bpath in files(os.path.join(DATA, "worldgen", "biome")).items():
        fx = load(bpath).get("effects", {})
        named = [fx.get("ambient_sound"), (fx.get("additions_sound") or {}).get("sound"), (fx.get("mood_sound") or {}).get("sound")]
        for ref in named:
            if isinstance(ref, str) and ref.startswith(MOD + ":") and ref.split(":", 1)[1] not in registered:
                errors.append(f"biome {biome}: sound {ref} is not registered in ERSounds (the biome would not load)")
    for name, event in events.items():
        for sound in event.get("sounds", []):
            ref = sound["name"] if isinstance(sound, dict) else sound
            if isinstance(sound, dict) and sound.get("type") == "event":
                continue
            ns, _, file = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
            if ns == MOD and not os.path.exists(os.path.join(RES, "assets", MOD, "sounds", file + ".ogg")):
                errors.append(f"sounds.json {name}: no sounds/{file}.ogg")
    return errors


# 0.5.1: the two bottom layers. Natural stone only (Taran, 2026-11-02: "Polished blackstone doesn't fit. It looks too
# unnatural"), and nothing alive in the Basalt Galleries' five biomes (2026-11-01: "none of them should have life of any
# kind").
BOTTOM = ["wasteland", "ash_hollows", "basalt_galleries", "obsidian_tubes", "caldera", "causeway", "scoria_canyons"]
GALLERIES = ["basalt_galleries", "obsidian_tubes", "caldera", "causeway", "scoria_canyons"]
# 0.8.0: "layered" too (Create's layered scoria and scorchia are stonecut blocks), and a chain is made, not grown
WORKED = re.compile(r"polished|bricks?\b|chiseled|_tiles\b|cut_|_cut\b|layered|_slab|_stairs|_wall\b|smooth_stone|chain")
# every block a feature may place in the Galleries: rock, fluids, and the mod's light and stand-ins
GALLERIES_BLOCKS = {"minecraft:" + b for b in (
    "basalt", "smooth_basalt", "blackstone", "gilded_blackstone", "magma_block", "obsidian", "crying_obsidian", "tuff", "calcite",
    "lava", "water", "air", "cave_air", "deepslate_gold_ore", "brown_terracotta")} | {
    "create:scoria", "create:scorchia", f"{MOD}:ember_crust", f"{MOD}:smooth_ember_crust"}


def blocks_in(obj, out):
    """Every block id named in a feature's or placement's JSON: state "Name"s, block lists, and plain ids."""
    if isinstance(obj, dict):
        if isinstance(obj.get("Name"), str):
            out.add(obj["Name"])
        for k, v in obj.items():
            if k in ("blocks", "block", "fluid", "rock") and isinstance(v, str) and ":" in v:
                out.add(v)
            blocks_in(v, out)
    elif isinstance(obj, list):
        for v in obj:
            if isinstance(v, str) and ":" in v and not v.startswith("#"):
                out.add(v)
            blocks_in(v, out)
    return out


def bottom_layers(configured, placed):
    errors = []
    for name in BOTTOM:
        path = os.path.join(DATA, "worldgen", "biome", name + ".json")
        if not os.path.exists(path):
            errors.append(f"biome/{name}: missing")
            continue
        biome = load(path)
        for step in biome.get("features", []):
            for f in step:
                ns, _, p = f.partition(":")
                if ns != MOD or p not in placed:
                    continue
                pf = load(placed[p])
                found = blocks_in(pf, set())
                feat = pf["feature"]
                if isinstance(feat, str) and feat.partition(":")[2] in configured:
                    found |= blocks_in(load(configured[feat.partition(":")[2]]), set())
                for b in sorted(found):
                    if WORKED.search(b.split(":")[-1]):
                        errors.append(f"biome/{name}: {f} places worked stone {b}")
                    if name in GALLERIES and b not in GALLERIES_BLOCKS and not b.startswith("#"):
                        errors.append(f"biome/{name}: {f} places {b}, which is not lifeless rock, fluid or light")
        if name in GALLERIES:
            for group, entries in biome.get("spawners", {}).items():
                if entries:
                    errors.append(f"biome/{name}: something spawns ({group})")
            if biome.get("spawn_costs"):
                errors.append(f"biome/{name}: spawn costs")
            particle = biome.get("effects", {}).get("particle", {}).get("options", {}).get("type")
            if particle not in (None, "minecraft:ash", "minecraft:white_ash"):
                errors.append(f"biome/{name}: ambient particle {particle} is not ash")
    for tag in ("basalt_rock", "cave_rock"):
        path = os.path.join(DATA, "tags", "blocks", tag + ".json")
        if os.path.exists(path):
            for v in load(path)["values"]:
                b = v["id"] if isinstance(v, dict) else v
                if WORKED.search(b.split(":")[-1]) and "deepslate_tiles" not in b:
                    errors.append(f"tags/blocks/{tag}: worked stone {b}")
    return errors


if __name__ == "__main__":
    errs = main()
    for e in errs:
        print(e)
    print(f"data check: {len(errs)} problems")
    sys.exit(1 if errs else 0)

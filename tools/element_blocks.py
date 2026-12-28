"""The element caves' blocks (0.47.0): their models, block states and items, in gen_data.BLOCKS' kind "element". Each block
there names one of the makers below (option make); the textures are tools/element_looks.py's.

The caves are the Blue Reaches' Kunzite Halls and Lepidolite Grottoes, the Deep Gardens' Pitchblende Hollows and the Basalt Galleries'
Chromite Reefs, Nickel Falls and Cobalt Gardens, each round one or a few chemical elements that nature puts together
there, and the Deep Gardens' Blacklight Cap, which gives off ultraviolet.
"""
import amethyst_looks

MOD = "esoterra_depths"
SIDES = ("north", "east", "south", "west")
FACES = ("down", "east", "north", "south", "up", "west")
# A crystal points along its facing; the model points up. These are vanilla amethyst's turns.
FACE6 = {"down": {"x": 180}, "east": {"x": 90, "y": 90}, "north": {"x": 90}, "south": {"x": 90, "y": 180}, "up": {}, "west": {"x": 90, "y": 270}}
LICHEN_TURNS = {"north": {}, "east": {"y": 90, "uvlock": True}, "south": {"y": 180, "uvlock": True}, "west": {"y": 270, "uvlock": True},
                "up": {"x": 270, "uvlock": True}, "down": {"x": 90, "uvlock": True}}
FULL = {"forge_data": {"block_light": 15}}


def ref(name):
    return f"{MOD}:block/{name}"


def looks(name, n):
    return [name] + [f"{name}_{k}" for k in range(2, n + 1)]


def one_or_all(entries):
    return entries[0] if len(entries) == 1 else entries


def face(texture, uv=(0, 0, 16, 16), **more):
    return dict({"uv": list(uv), "texture": texture}, **more)


# ---------------------------------------------------------------------------------------------------- templates
def _cube(keys, extra=None):
    return dict({"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": k, "cullface": f} for f, k in keys.items()}}, **(extra or {}))


def _box(frm, to, big, edge, thin, rotation=None):
    """A mica book: a slab thin along one axis (x, y or z), its two broad faces in {@code big} and its edges, where the
    leaves show, in {@code edge} with the leaves running along it."""
    size = [to[k] - frm[k] for k in range(3)]
    axis = "xyz".index(thin)
    faces = {}
    for f, a in (("down", 1), ("up", 1), ("north", 2), ("south", 2), ("west", 0), ("east", 0)):
        w, h = {1: (size[0], size[2]), 2: (size[0], size[1]), 0: (size[2], size[1])}[a]
        if a == axis:
            faces[f] = face(big, (2, 2, 2 + w, 2 + h))
        elif axis == 1 or (axis, a) not in ((0, 1), (2, 0), (2, 1), (0, 2)):
            faces[f] = face(edge, (0, 0, w, h))
        else:
            # the leaves stand on end: the edge's picture turned a quarter
            standing = (axis == 0) or a == 0
            if standing:
                faces[f] = face(edge, (0, 0, h, w), rotation=90)
            else:
                faces[f] = face(edge, (0, 0, w, h))
    el = {"from": list(frm), "to": list(to), "faces": faces}
    if rotation:
        el["rotation"] = rotation
    return el


def _turn(origin, axis, angle):
    return {"origin": list(origin), "axis": axis, "angle": angle}


BOOKS = {
    "a": [([2, 0, 5], [10, 9, 8], "z", _turn((6, 0, 6.5), "x", -22.5)),
          ([8, -1, 6], [15, 6, 9], "z", _turn((11, 0, 7.5), "y", 45)),
          ([3, 0, 9], [10, 3, 15], "y", _turn((6.5, 0, 12), "z", 22.5)),
          ([9, 0, 2], [11, 6, 7], "x", _turn((10, 0, 4.5), "z", -22.5))],
    "b": [([5, 0, 3], [8, 11, 12], "x", _turn((6.5, 0, 7.5), "z", 22.5)),
          ([8, -1, 8], [16, 7, 11], "z", _turn((12, 0, 9.5), "x", 22.5)),
          ([8, 0, 1], [14, 2.5, 8], "y", _turn((11, 0, 4.5), "x", 22.5)),
          ([1, 0, 10], [7, 5, 12], "z", _turn((4, 0, 11), "y", -45))],
}


def _books(name):
    return {"parent": "minecraft:block/block", "textures": {"particle": "#top"},
            # mica shines: its sheets never go quite dark
            "elements": [dict(_box(a, b, "#top", "#side", thin, turn), forge_data={"block_light": 9}) for a, b, thin, turn in BOOKS[name]]}


def _cap(x, z, stem, height, cap, crown, lean=None):
    """One Blacklight Cap: a pale stem, a plate of gills that shines all round its rim and beneath, and over it a stepped
    cap, dark but for its flecks. Sizes in pixels: the stem's width, how high the gills hang, the cap's width, whether
    it has a crown."""
    half, w = cap / 2, stem / 2
    u = 8 - half
    els = [{"from": [x - w, 0, z - w], "to": [x + w, height, z + w], "faces": {f: face("#stem", (0, 16 - height, stem, 16)) for f in SIDES}}]
    gills = {"from": [x - half + 0.5, height - 0.5, z - half + 0.5], "to": [x + half - 0.5, height + 0.6, z + half - 0.5],
             "faces": dict({f: face("#gills", (u + 0.5, 0, u + cap - 0.5, 1)) for f in SIDES}, down=face("#gills", (u + 0.5, u + 0.5, u + cap - 0.5, u + cap - 0.5)))}
    els += [dict(gills, shade=False, **FULL)]
    thick = 2 if cap > 6 else 1.5
    els.append({"from": [x - half, height + 0.6, z - half], "to": [x + half, height + 0.6 + thick, z + half],
                "faces": dict({f: face("#cap", (u, 0, u + cap, 2)) for f in SIDES}, up=face("#top", (u, u, u + cap, u + cap)),
                              down=face("#gills", (u, u, u + cap, u + cap)))})
    if crown:
        c = half - 2 if cap > 6 else half - 1
        top = height + 0.6 + thick
        els.append({"from": [x - c, top, z - c], "to": [x + c, top + 1.5, z + c],
                    "faces": dict({f: face("#cap", (8 - c, 0, 8 + c, 1.5)) for f in SIDES}, up=face("#top", (8 - c, 8 - c, 8 + c, 8 + c)))})
        if cap > 8:
            els.append({"from": [x - 1, top + 1.5, z - 1], "to": [x + 1, top + 2.5, z + 1],
                        "faces": dict({f: face("#cap", (7, 0, 9, 1)) for f in SIDES}, up=face("#top", (7, 7, 9, 9)))})
    if lean:
        for el in els:
            el["rotation"] = _turn((x, 0, z), *lean)
    return els


CAPS = {
    "a": _cap(8.5, 8.5, 2, 8, 10, True) + _cap(3, 12.5, 1, 4, 5, True),
    "b": _cap(6, 6.5, 2, 6, 8, True, ("z", 22.5)) + _cap(12, 11, 1, 4, 6, True) + _cap(12.5, 3.5, 1, 2.5, 4, False),
    "c": _cap(8, 8, 2, 10, 10, True) + _cap(12.5, 13, 1, 3.5, 5, True, ("x", 22.5)),
}

TEMPLATES = {
    # rock that never goes quite dark: its own colour shows a little by itself
    **{f"lit_cube_{n}": {"parent": "minecraft:block/block", "textures": {"particle": "#all"},
                         "elements": [_cube({f: "#all" for f in FACES}, {"forge_data": {"block_light": n}})]} for n in (6, 13)},
    # vanilla's rock with a cutout over it, on every face
    "ore_over_rock": {"parent": "minecraft:block/block", "textures": {"particle": "#rock"},
                      "elements": [_cube({f: "#rock" for f in FACES}), _cube({f: "#ore" for f in FACES})]},
    # a rock, and over it what glows of it
    "cube_and_glow": {"parent": "minecraft:block/block", "textures": {"particle": "#all"},
                      "elements": [_cube({f: "#all" for f in FACES}), _cube({f: "#glow" for f in FACES}, dict(FULL, shade=False))]},
    **{f"mica_books_{k}": _books(k) for k in BOOKS},
    **{f"blacklight_cap_{k}": {"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {"particle": "#top"}, "elements": v}
       for k, v in CAPS.items()},
}


def template(name):
    return f"{MOD}:block/template/{name}"


# -------------------------------------------------------------------------------------------------------- makers
def rock(bid, opts):
    """A whole block of rock in a few looks, each turned four ways about y."""
    parent = template(f"lit_cube_{opts['lit']}") if "lit" in opts else "minecraft:block/cube_all"
    models = {t: {"parent": parent, "textures": {"all": ref(t)}} for t in looks(bid, opts["looks"])}
    return models, {"variants": {"": [dict({"model": ref(t)}, **({"y": y} if y else {})) for t in models for y in (0, 90, 180, 270)]}}, {"parent": ref(bid)}


def layered(bid, opts):
    """A rock with a top of its own (a mica's broad leaves) and layers down its sides."""
    models = {t: {"parent": "minecraft:block/cube_bottom_top",
                  "textures": {"top": ref(t.replace(bid, bid + "_top")), "bottom": ref(t.replace(bid, bid + "_top")), "side": ref(t.replace(bid, bid + "_side"))}}
              for t in looks(bid, opts["looks"])}
    return models, {"variants": {"": [dict({"model": ref(t)}, **({"y": y} if y else {})) for t in models for y in (0, 90, 180, 270)]}}, {"parent": ref(bid)}


def gem(bid, opts):
    """A block of a great crystal: vanilla's block of amethyst in the crystal's colours, turned every way so that a crystal as
    big as a tree shows no pattern."""
    models = {bid: {"parent": "minecraft:block/cube_all", "textures": {"all": amethyst_looks.sprite("block/amethyst_block", opts["look"])}}}
    turns = [dict(({"x": x} if x else {}), **({"y": y} if y else {})) for x in (0, 90, 180, 270) for y in (0, 90, 180, 270)]
    return models, {"variants": {"": [dict({"model": ref(bid)}, **t) for t in turns]}}, {"parent": ref(bid)}


def spray(bid, opts):
    """Needles or plates growing from any face, in a few looks, drawn on two crossed planes."""
    models = {}
    for t in looks(bid, opts["looks"]):
        lit = opts.get("glow")
        models[t] = {"parent": template("cross_glow") if lit else "minecraft:block/cross", "render_type": "minecraft:cutout",
                     "textures": dict({"cross": ref(t)}, **({"glow": ref(t + "_glow")} if lit else {}))}
    return models, {"variants": {f"facing={f}": one_or_all([dict({"model": ref(t)}, **turn) for t in models]) for f, turn in FACE6.items()}}, \
        {"parent": "minecraft:item/generated", "textures": {"layer0": ref(bid)}}


def books(bid, opts):
    models = {}
    for k in BOOKS:
        models[f"{bid}_{k}"] = {"parent": template(f"mica_books_{k}"), "textures": {"top": ref(opts["texture"] + "_top"), "side": ref(opts["texture"] + "_side")}}
    return models, {"variants": {f"facing={f}": [dict({"model": ref(m)}, **turn) for m in models] for f, turn in FACE6.items()}}, \
        {"parent": ref(f"{bid}_a")}


def _sheets(models, when=None):
    """Vanilla's parts of a sheet on any of the six faces, for one set of looks."""
    parts = []
    for f, turn in LICHEN_TURNS.items():
        apply = [dict({"model": ref(m)}, **turn) for m in models]
        parts.append({"when": dict({f: "true"}, **(when or {})), "apply": apply})
    return parts


def film(bid, opts):
    """A crust over the faces of the rock beside it."""
    models = {t: {"parent": template("lichen"), "render_type": "minecraft:cutout", "textures": {"texture": ref(t)}} for t in looks(bid, opts["looks"])}
    return models, {"multipart": _sheets(models)}, {"parent": "minecraft:item/generated", "textures": {"layer0": ref(bid)}}


def bloom_film(bid, opts):
    """The cobalt bloom's crust, in its four colours by how warm it is (property heat)."""
    models, parts = {}, []
    for h in range(4):
        names = looks(f"{bid}_{h}", opts["looks"])
        for t in names:
            models[t] = {"parent": template("lichen"), "render_type": "minecraft:cutout", "textures": {"texture": ref(t)}}
        parts += _sheets(names, {"heat": str(h)})
    return models, {"multipart": parts}, {"parent": "minecraft:item/generated", "textures": {"layer0": ref(f"{bid}_0")}}


def bloom_spray(bid, opts):
    """The cobalt bloom's sprays, in its four colours by how warm it is."""
    models, variants = {}, {}
    for h in range(4):
        names = looks(f"{bid}_{h}", opts["looks"])
        for t in names:
            models[t] = {"parent": "minecraft:block/cross", "render_type": "minecraft:cutout", "textures": {"cross": ref(t)}}
        for f, turn in FACE6.items():
            variants[f"facing={f},heat={h}"] = [dict({"model": ref(t)}, **turn) for t in names]
    return models, {"variants": variants}, {"parent": "minecraft:item/generated", "textures": {"layer0": ref(f"{bid}_0")}}


def ore(bid, opts):
    """An ore in one of vanilla's rocks: the rock as vanilla draws it, and ours over it."""
    models = {t: {"parent": template("ore_over_rock"), "render_type": "minecraft:cutout", "textures": {"rock": opts["rock"], "ore": ref(o)}}
              for t, o in zip(looks(bid, opts["looks"]), looks(opts["texture"], opts["looks"]))}
    return models, {"variants": {"": [dict({"model": ref(t)}, **({"y": y} if y else {})) for t in models for y in (0, 90, 180, 270)]}}, {"parent": ref(bid)}


def reactor(bid, opts):
    """The natural reactor's ore, asleep and awake."""
    asleep = {t: {"parent": "minecraft:block/cube_all", "textures": {"all": ref(t)}} for t in looks(bid, opts["looks"])}
    awake = {t: {"parent": template("cube_and_glow"), "render_type": "minecraft:cutout", "textures": {"all": ref(t), "glow": ref(t + "_glow")}}
             for t in looks(bid + "_awake", opts["looks"])}
    turned = lambda ms: [dict({"model": ref(t)}, **({"y": y} if y else {})) for t in ms for y in (0, 90, 180, 270)]
    return dict(asleep, **awake), {"variants": {"awake=false": turned(asleep), "awake=true": turned(awake)}}, {"parent": ref(bid)}


def seamed(bid, opts):
    """Rock with glowing seams through it."""
    models = {t: {"parent": template("cube_and_glow"), "render_type": "minecraft:cutout", "textures": {"all": ref(t), "glow": ref(t + "_glow")}}
              for t in looks(bid, opts["looks"])}
    return models, {"variants": {"": [dict({"model": ref(m)}, **({"y": y} if y else {})) for m in models for y in (0, 90, 180, 270)]}}, {"parent": ref(bid)}


def cap(bid, opts):
    """The Blacklight Cap, in three stands of one to three, each turned four ways."""
    models = {f"{bid}_{k}": {"parent": template(f"blacklight_cap_{k}"), "render_type": "minecraft:cutout",
                             "textures": {"top": ref(bid + "_top"), "cap": ref(bid + "_side"), "gills": ref(bid + "_gills"), "stem": ref(bid + "_stem")}}
              for k in CAPS}
    return models, {"variants": {"": [dict({"model": ref(m)}, **({"y": y} if y else {})) for m in models for y in (0, 90, 180, 270)]}}, \
        {"parent": "minecraft:item/generated", "loader": "forge:item_layers",
         "textures": {"layer0": f"{MOD}:item/{bid}", "layer1": f"{MOD}:item/{bid}_glow"},
         "forge_data": {"layers": {"1": {"block_light": 15, "sky_light": 15}}}}


# --------------------------------------------------------------------------------------------------------- blocks
BLOCKS = {
    # the Kunzite Halls: lithium
    "kunzite_crystal": ("Kunzite Crystal", "element", {"make": gem, "look": "kunzite"}),
    "hiddenite_crystal": ("Hiddenite Crystal", "element", {"make": gem, "look": "hiddenite"}),
    "spodumene_crystal": ("Spodumene Crystal", "element", {"make": gem, "look": "spodumene"}),
    "small_kunzite_bud": ("Small Kunzite Bud", "crystal", {"amethyst": "small_amethyst_bud", "look": "kunzite"}),
    "medium_kunzite_bud": ("Medium Kunzite Bud", "crystal", {"amethyst": "medium_amethyst_bud", "look": "kunzite"}),
    "large_kunzite_bud": ("Large Kunzite Bud", "crystal", {"amethyst": "large_amethyst_bud", "look": "kunzite"}),
    "kunzite_cluster": ("Kunzite Cluster", "crystal", {"amethyst": "amethyst_cluster", "look": "kunzite"}),
    "hiddenite_cluster": ("Hiddenite Cluster", "crystal", {"amethyst": "amethyst_cluster", "look": "hiddenite"}),
    "cleavelandite": ("Cleavelandite", "element", {"make": rock, "looks": 3}),
    "graphic_granite": ("Graphic Granite", "element", {"make": rock, "looks": 3}),
    # the Lepidolite Grottoes: rubidium in the mica, caesium in the pollucite
    "lepidolite": ("Lepidolite", "element", {"make": layered, "looks": 3}),
    "lepidolite_books": ("Lepidolite Books", "element", {"make": books, "texture": "lepidolite_books"}),
    "pollucite": ("Pollucite", "element", {"make": rock, "looks": 3, "lit": 13}),
    # the Pitchblende Hollows: uranium, and what it turns into
    "pitchblende": ("Pitchblende", "element", {"make": rock, "looks": 4}),
    "gummite": ("Gummite", "element", {"make": rock, "looks": 3, "lit": 6}),
    "sklodowskite": ("Sklodowskite", "element", {"make": spray, "looks": 3, "glow": True}),
    "torbernite": ("Torbernite", "element", {"make": spray, "looks": 3}),
    "reactor_pitchblende": ("Reactor Pitchblende", "element", {"make": reactor, "looks": 3}),
    # the Chromite Reefs: chromium, and the platinum metals in the seam between
    "chromitite": ("Chromitite", "element", {"make": rock, "looks": 4}),
    # Core has an Anorthosite of its own, the moon's
    "anorthosite": ("Mottled Anorthosite", "element", {"make": rock, "looks": 3}),
    "platinum_reef": ("Platinum Reef", "element", {"make": rock, "looks": 3}),
    "uvarovite": ("Uvarovite", "element", {"make": film, "looks": 3}),
    "ruby_bud": ("Ruby Bud", "crystal", {"amethyst": "medium_amethyst_bud", "look": "ruby"}),
    "ruby_cluster": ("Ruby Cluster", "crystal", {"amethyst": "amethyst_cluster", "look": "ruby"}),
    # the Nickel Falls
    "pentlandite": ("Massive Pentlandite", "element", {"make": rock, "looks": 4}),
    "molten_pentlandite": ("Molten Pentlandite", "element", {"make": seamed, "looks": 4}),
    "nickel_bloom": ("Nickel Bloom", "element", {"make": film, "looks": 3}),
    # the Cobalt Gardens
    "cobaltite_ore": ("Cobaltite Ore", "element", {"make": ore, "looks": 3, "texture": "cobaltite", "rock": "minecraft:block/smooth_basalt"}),
    "cobalt_bloom": ("Cobalt Bloom", "element", {"make": bloom_spray, "looks": 3}),
    "cobalt_crust": ("Cobalt Crust", "element", {"make": bloom_film, "looks": 3}),
    # the Deep Gardens' ultraviolet mushroom
    "blacklight_cap": ("Blacklight Cap", "element", {"make": cap}),
}
# Rock and ore, which a pickaxe is quickest at, and which /depths census counts as floor and not as growth.
STONE = [b for b in BLOCKS if b != "blacklight_cap"]

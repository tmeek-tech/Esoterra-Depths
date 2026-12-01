"""Plants of two entrances to the Upper Caves: the sinkholes under the plains (daylit pits over a pool) and the oasis
hollows under the deserts (sandstone hollows round a spring).

Same rules as tools/plants.py: 16 by 16, vanilla style, a short ramp of shades per material, hard pixels, transparent
background. Since Taran asked for "more polished textures for trailing grass, ... fan palm, oasis grass, and dune
lilly" (1 Dec 2026), every texture here is drawn pixel by pixel as a character grid ('.' is transparent), so a pixel
only moves when its grid does. A painter registered with glow=[colours] gets an overlay of those pixels that glows in
the dark.

The trailing grass is a vine: every body tile has its strands on the same columns on rows 0 and 15 (a thread on 0 and
10, ribbons on 2-3, 6-7 and 12-13), so any body stacks on any other and the tips continue them from row 0. The fan palm
is drawn on one 16 by 32 grid and cut in two, so its halves join.
"""
from PIL import Image
from plants import hexc, grid, register

PAINTERS = {}


def _tall(rows, palette):
    """A 16 by 32 grid, for a plant two blocks tall: the top half is the upper block."""
    assert len(rows) == 32, len(rows)
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        assert len(row) == 16, (y, row, len(row))
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hexc(palette[ch])
    return img


# ------------------------------------------------------------------------------------------------ Sinkholes
# Trailing grass: grass hanging over the rim of a daylit sinkhole. Long ribbon blades that twist as they hang (a lit
# face, lit on its left, turns through a one-pixel edge to its darker back and round again, a pixel further over), with
# thin dark threads of grass behind them; the tips end at ragged heights in pale points. Its greens start from the
# plains' grass (vanilla's grass tinted for the plains runs #3D5025 to #688740) and sit a step lighter and fresher, as
# Taran picked on 1 Dec 2026 ("A lighter, fresher green"), so a curtain reads as young turf spilling over the edge.
TRAIL = {"a": "#3A5427", "b": "#4C6C31",                                     # threads behind: deep, dark
         "c": "#5E833A", "d": "#729C45", "e": "#89B352", "f": "#A3C863"}     # blades: shade, edge, face, lit
TRAIL_BODY_1 = [
    "a.ec..ec..a.ec..",
    "b.fc..ec..b.ec..",
    "b.fc..fc..b..d..",
    "b.fc..fc...b.bd.",
    "b.ec..fc...a.bd.",
    "b..d..ec...b.be.",
    ".a.bd.ec...b.be.",
    ".b.be..d...b.bd.",
    ".b.be..bd..a.bd.",
    ".b.be..be.b..d..",
    ".b.bd..be.b.ec..",
    ".b.d...bd.b.fc..",
    "a.ec...bd.a.fc..",
    "b.fc...bd.b.ec..",
    "b.fc...d..b.ec..",
    "b.ec..ec..b.ec..",
]
TRAIL_BODY_2 = [
    "a.ec..ec..a.ec..",
    "b.ec..ec..b.ec..",
    "b.fc..ec..b.fc..",
    "b.fc...d..b.fc..",
    "a.fc...bd.b.ec..",
    "b.ec...be.a..d..",
    "b.ec...be.b..bd.",
    "b.ec...bd.b..be.",
    "b..d...bd.b..be.",
    ".a.bd..bd.b..bd.",
    ".b.be..d..b..bd.",
    ".b.be.ec..a..d..",
    ".b.bd.fc..b.ec..",
    "a..d..fc..b.fc..",
    "b.ec..ec..b.fc..",
    "a.ec..ec..b.ec..",
]
TRAIL_TIP_1 = [
    "a.ec..ec..a.ec..",
    "b.fc..ec..b.ec..",
    "b.fc..fc..b..d..",
    "b.fc..fc...b.bd.",
    "b.ec..fc...a.bd.",
    "b..d..ec...b..e.",
    ".c.bd.ec...b..f.",
    "...be..d...b....",
    "...bd..bd..b....",
    "....e..be..b....",
    "....f..be..c....",
    ".......bd.......",
    "........e.......",
    "........f.......",
    "................",
    "................",
]
TRAIL_TIP_2 = [
    "a.ec..ec..a.ec..",
    "b.ec..ec..b.ec..",
    "b.fc..ec..b.fc..",
    "b.fc...d..b.fc..",
    "a.e....bd.b.ec..",
    ".bf....be.a.ec..",
    ".b.....be.c..d..",
    ".b.....bd....bd.",
    ".b.....bd....be.",
    ".b.....bd....e..",
    ".c......e...f...",
    "........e.......",
    "........f.......",
    "................",
    "................",
    "................",
]

register(PAINTERS, "trailing_grass_plant", lambda: grid(TRAIL_BODY_1, TRAIL))
register(PAINTERS, "trailing_grass_plant_2", lambda: grid(TRAIL_BODY_2, TRAIL))
register(PAINTERS, "trailing_grass", lambda: grid(TRAIL_TIP_1, TRAIL))
register(PAINTERS, "trailing_grass_2", lambda: grid(TRAIL_TIP_2, TRAIL))


# ------------------------------------------------------------------------------------------------ Oasis hollows
# Fan palm: a small palm standing in the sand of the oasis hollows, like a dwarf palmetto. A crown of pleated fans on
# long stalks: a big fan on top, a second ring of fans to the sides below it and old fans drooping low, each fan's
# folds alternately lit and shaded, its segments free at their pale tips. The trunk is a short lattice of old leaf
# bases, grey-brown, lit from the left. Look 2 has a shorter trunk, its top fan lower, a new leaf still folded (a pale
# spike) rising beside it, one fan to each side at different heights and one old fan drooping.
PALM = {"2": "#284B2C", "3": "#335E35", "4": "#42743F", "5": "#55894A", "6": "#6EA25A", "7": "#8CBB6E",   # leaves
        "s": "#3E5B2E", "S": "#557A3A",                                                               # stalks
        "a": "#2E2721", "b": "#433930", "c": "#5A4D40", "d": "#736452"}                               # trunk
FAN_PALM_1 = [
    "................",
    ".......7........",
    "...7...65...7...",
    "....6..64..6....",
    ".7..56.64.45..7.",
    "..6.45564434.6..",
    "...55456434443..",
    "7...54564343...7",
    ".65554456343344.",
    "..4445553433332.",
    ".....33S33......",
    "...7...S....7...",
    ".7..6..S...6..7.",
    "..6.45.S..44.6..",
    "...5545S.4434...",
    "6...5543S344...6",
    ".5554433S333444.",
    "...44333S3333...",
    "..4.....s....4..",
    ".43.....s...334.",
    "432.....s....234",
    "53....dcbb....35",
    "6.....cdca.....6",
    "......bcdb......",
    "......cbcc......",
    "......dcbb......",
    "......cdca......",
    "......bcdb......",
    "......cbcc......",
    "......dcbb......",
    ".....acdca......",
    ".....bbcdba.....",
]
FAN_PALM_2 = [
    "..........7.....",
    "..........6.....",
    "..........5.....",
    ".......7..5.....",
    "...7...65.5.7...",
    "....6..64.46....",
    ".7..56.64.45..7.",
    "..6.45564434.6..",
    "...55456434443..",
    "7...54564343...7",
    ".65554456343344.",
    "..4445553433332.",
    ".....33S33.6..7.",
    ".......S..54.6..",
    "...7...S.5455...",
    ".7..6..S.455...6",
    "..6.45.Sss44555.",
    "...5545s.3344...",
    "6...554s.....4..",
    ".55544ss....334.",
    "...443ss.....234",
    ".......s......35",
    "......dcbb.....6",
    "......bcdb......",
    "......cbcc......",
    "......dcbb......",
    "......cdca......",
    "......bcdb......",
    "......cbcc......",
    "......dcbb......",
    ".....acdca......",
    ".....bbcdba.....",
]

register(PAINTERS, "fan_palm_top", lambda: _tall(FAN_PALM_1, PALM).crop((0, 0, 16, 16)))
register(PAINTERS, "fan_palm_bottom", lambda: _tall(FAN_PALM_1, PALM).crop((0, 16, 16, 32)))
register(PAINTERS, "fan_palm_top_2", lambda: _tall(FAN_PALM_2, PALM).crop((0, 0, 16, 16)))
register(PAINTERS, "fan_palm_bottom_2", lambda: _tall(FAN_PALM_2, PALM).crop((0, 16, 16, 32)))


# Oasis grass: tufts of fresh green grass by the springs, the blades one pixel wide, gathered at a narrow foot and
# fanning out to uneven heights, the outer ones curving away; shaded dark at the foot, light up the blade, pale at the
# tip, the blades behind two shades darker. Small silvery seed heads stand over them on thin stems.
OASIS = {"3": "#3A6D2C", "4": "#4A8535", "5": "#5F9D42", "6": "#7DB656", "7": "#9CCB6E",   # blades
         "w": "#E2E8DA", "x": "#BFC9B4", "y": "#94A08A", "s": "#6E8A50"}                   # seed heads, stems
OASIS_TUFT_1 = [
    "..........w.....",
    "......7...wx....",
    "......6...xy....",
    "......6...5.....",
    ".....56...5..7..",
    "..7..55..5s..7..",
    "...6..5575..7...",
    "...6..4564.6....",
    "....57456476....",
    ".76.5744546..67.",
    "...5.564576.5...",
    "....54644645....",
    "....44.454.4....",
    ".....443434.....",
    "......3343......",
    "......3333......",
]
OASIS_TUFT_2 = [
    "................",
    "....w...........",
    "....wx...5......",
    "....x7...5..w...",
    "....y6...5.7wx..",
    "....5.6..5.6xy..",
    "....5s6.4.65y...",
    ".7...55.4.55s...",
    "..6..45.455s..7.",
    "...6..5745.s.6..",
    ".77.5.4635s.5...",
    "...6.53574s5.77.",
    "....64.56s4.6...",
    ".....4.45s44....",
    ".....333434.....",
    "......3333......",
]
OASIS_TUFT_3 = [
    "......w.........",
    "......wx........",
    "......xy...w....",
    "......y....wx...",
    "......s....xy...",
    "......s.7..y....",
    "...7..5.6..s....",
    "....7.5.6.5...7.",
    "....7.5s5.5..6..",
    ".76..6.755..6...",
    "...5..665475....",
    "....5.57475.....",
    "....4.46464.....",
    ".....4.45.4.....",
    "......3343......",
    "......3333......",
]

register(PAINTERS, "oasis_grass", lambda: grid(OASIS_TUFT_1, OASIS))
register(PAINTERS, "oasis_grass_2", lambda: grid(OASIS_TUFT_2, OASIS))
register(PAINTERS, "oasis_grass_3", lambda: grid(OASIS_TUFT_3, OASIS))


# Dune lily: a pale lily of the oasis sands, long narrow sage leaves arching out of one root (two pixels wide, lit
# along their top edge), and trumpets on tall stems, seen three-quarter on: a moon-white tube flaring to a ring of petal
# tips round a mouth that glows light blue from inside, brightest at its heart (light blue, never cyan or warm, by
# Taran's colour rules; under a shader a glowing pixel shines at about 2.5 times its luminance, so the glow is a
# saturated light blue rather than a pale one that would clip to white). The petals and the tube do not glow, so a
# trumpet keeps its shape when it is lit. Look 2 has one big trumpet and a bud.
LILY = {"1": "#43594B", "2": "#5A7462", "3": "#76917C", "4": "#97B09B",                   # leaves
        "g": "#5E7A66", "h": "#7A977F",                                                   # stems
        "P": "#F5F8FB", "p": "#DDE4EC", "w": "#E6EBF1", "v": "#B9C4D1",                   # petal tips, petals, tube
        "G": "#86BCFF", "H": "#C4E0FF"}                                                   # glowing: the mouth, its heart
LILY_GLOW = [LILY["G"], LILY["H"]]
DUNE_LILY_1 = [
    "................",
    "..PP............",
    ".PGGp...........",
    ".pGHGp..........",
    "..pGGww.........",
    "...ppvww......PP",
    "......vg.....pGG",
    "......g.....pGHG",
    "......g....wwGGp",
    "...3..h...wwvpp.",
    "..4.3.g...gv.4..",
    "...323g...32....",
    "..32323..32333..",
    ".32.222..222223.",
    "4....12gg21....4",
    "......1221......",
]
DUNE_LILY_2 = [
    "................",
    "...........PP...",
    "..........pGGP..",
    "..P......PGHHGP.",
    "..pw....wpGHGGp.",
    "..vww..wwvGGpP..",
    "...vw.wwvvpp....",
    "...gg.gv.P......",
    "...g..g.........",
    "...h..h.........",
    "....3.g....333..",
    "..34g3.g..32..4.",
    ".3223h3h..333...",
    ".4..223g.22223..",
    ".....122.21..234",
    "......1221......",
]

register(PAINTERS, "dune_lily", lambda: grid(DUNE_LILY_1, LILY), glow=LILY_GLOW)
register(PAINTERS, "dune_lily_2", lambda: grid(DUNE_LILY_2, LILY), glow=LILY_GLOW)

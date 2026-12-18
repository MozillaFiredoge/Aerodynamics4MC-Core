"""Build Windward Cove for Minecraft Java 1.21.1 with A4MC Core and Content.

Requires numpy and nbtlib. Supply an unused output directory and optionally --wind, --sailing, --workshop, --downpour, --natural or --passage.
Coordinates increase east (+X) and seaward (+Z). Sea surface is at Y=63.
"""

import argparse
import io
import json
import math
import struct
import time
import zlib
from itertools import pairwise
from pathlib import Path
from random import Random

import nbtlib as n
import numpy as np

C, S, L = n.Compound, n.String, n.List
I, B = n.Int, n.Byte
rng = Random(112038)
pick = rng.choice
HALF = 160
SIDE = HALF * 2
SEA = 62
moving_flags = False
sailing = False
shipping = False
MOD = "aerodynamics4mc:"
ids = {}
palette = []
entities = {}
blocks = np.zeros((192, SIDE, SIDE), dtype=np.uint16)


def state(name, **props):
    key = (name, tuple(sorted(props.items())))
    if key not in ids:
        ids[key] = len(palette)
        tag = C(Name=S(name if ":" in name else "minecraft:" + name))
        if props:
            tag["Properties"] = C({k: S(str(v).lower()) for k, v in props.items()})
        palette.append(tag)
    return ids[key]


air = state("air")
water = state("water", level=0)
grass = state("grass_block")
sand = state("sand")
stone = state("stone")
leaves = state("spruce_leaves", persistent=True, distance=1)
wood = state("spruce_log", axis="y")
pine = state("spruce_planks")
dark = state("dark_oak_planks")
limewash = state("calcite")
rock = ["andesite", "stone", "cobblestone", "stone_bricks", "mossy_cobblestone"]


def get(x, y, z):
    return blocks[y + 64, z + HALF, x + HALF]


def put(x, y, z, block, **properties):
    if isinstance(block, str):
        block = state(block, **properties)
    blocks[y + 64, z + HALF, x + HALF] = block
    entities.pop((x, y, z), None)


def box(x, y, z, x2, y2, z2, block, **props):
    if isinstance(block, str):
        block = state(block, **props)
    blocks[y + 64 : y2 + 65, z + HALF : z2 + HALF + 1, x + HALF : x2 + HALF + 1] = block


def tile(x, y, z, block, kind=None, data=None, **props):
    put(x, y, z, block, **props)
    kind = kind or block
    tag = C(x=I(x), y=I(y), z=I(z), id=S(kind if ":" in kind else "minecraft:" + kind))
    if data:
        tag.update(data)
    entities[(x, y, z)] = tag


def item(slot, name, count=1):
    return C(Slot=B(slot), id=S(name if ":" in name else "minecraft:" + name), count=I(count))


def barrel(x, y, z, *contents):
    items = L[C]([item(i, name, count) for i, (name, count) in enumerate(contents)])
    tile(x, y, z, "barrel", data={"Items": items}, facing="up")


def steps(x, y, z, material, direction, half="bottom"):
    put(x, y, z, material + "_stairs", facing=direction, half=half)


def railing(x, y, z, axis):
    put(
        x, y, z, "spruce_fence", east=axis == "x", west=axis == "x", north=axis == "z", south=axis == "z"
    )


def light(x, y, z, hanging=False):
    put(x, y, z, "lantern", hanging=hanging)


def flag(x, y, z, height=6, sign=-1):
    # A stepped swallowtail in vermilion and ivory. Vanilla banners below it can move.
    for i in range(height):
        put(x, y + i, z, "dark_oak_fence")
    if moving_flags:
        tile(x, y + height, z, "red_banner", "banner", rotation=0)
        return
    put(x, y + height, z, "cut_copper_slab")
    for i in range(1, 5):
        mat = "white_wool" if i == 2 else "red_wool"
        put(x + sign * i, y + height - 1, z + (i // 4), mat)
        if i < 4:
            put(x + sign * i, y + height - 2, z, mat)
    put(x + 3 * sign, y + height - 1, z + 1, "red_wool")
    tile(x, y + height - 3, z + 1, "red_wall_banner", "banner", facing="south")


def path_distance(x, z, nodes):
    d = 1e6
    for (a, b), (c, e) in pairwise(nodes):
        u, v = c - a, e - b
        t = min(1.0, max(0.0, ((x - a) * u + (z - b) * v) / (u * u + v * v)))
        d = min(d, math.hypot(x - a - t * u, z - b - t * v))
    return d


def ground(x, z):
    return int(height[z + HALF, x + HALF])


def terrain(*, flight=False):
    global height
    z, x = np.mgrid[-HALF:HALF, -HALF:HALF]

    def hill(cx, cz, rx, rz):
        return np.exp(-(((x - cx) / rx) ** 2) - ((z - cz) / rz) ** 2)

    def smooth(v):
        t = np.clip(v, 0, 1)
        return t * t * (3 - 2 * t)

    # A sheltered beach, rocky headlands, a forested ridge and two offshore reefs.
    crinkle = (
        np.cos(0.22 * x + 0.19 * z)
        + np.sin(0.42 * x - 0.1 * z) * 0.5
        + np.cos(0.35 * z - 0.11 * x) * 0.7
        + np.cos(0.91 * z + 0.75 * x) * 0.23
    )
    shore = 11 + 3 * np.sin(x * 0.10) + 2 * np.sin(x * 0.22) + 0.6 * np.cos(x * 0.56)
    shore += 14 * hill(-45, 0, 18, 120) + 17 * hill(55, 0, 19, 100)
    shore = 11 + (shore - 11) * smooth((np.abs(x) - 4) / 17)
    shore += np.clip(np.abs(x) - 9, 0, 30) * 0.04 * crinkle
    bank = 62.8 + np.clip((shore - z) * 0.46, -14, 2.7)
    inland = smooth((-z + np.maximum(np.abs(x) - 15, 0) * 0.56) / 26)
    high = (
        4
        + 19 * hill(-53, -47, 40, 31)
        + 31 * hill(28, -81, 33, 35)
        + 15 * hill(63, -8, 31, 25)
        + 15 * hill(-66, 15, 24, 22)
        + 11 * hill(-10, -91, 68, 31)
        + 3 * np.cos(x * 0.12 + z * 0.09)
        + 1.6 * crinkle
    )
    land = bank + high * inland * smooth((shore - z + 2) / 12)
    # Preserve a level building site and a gentle walk to the water.
    clear = smooth(np.maximum((np.abs(x) - 21) / 12, (-z - 15) / 12))
    land = bank + (land - bank) * clear
    land += 0.42 * crinkle * smooth((np.abs(x) - 5) / 14) * smooth((z - 2) / 6)
    edge = smooth((146 - np.maximum(np.abs(x), np.maximum(-z, z))) / 40)
    land = 50 + (land - 50) * edge
    for cx, cz, rx, rz, top in [
        (-35, 78, 15, 11, 70),
        (-52, 73, 8, 5, 65),
        (48, 102, 28, 15, 77),
        (64, 107, 23, 17, 82),
        (24, 94, 6, 4, 65),
        # Leave a water landing under the optional flight course.
        (-82, 95 if flight else 61, 16, 12, 75),
        (-92, 89 if flight else 55, 16, 12, 80),
        (99, 41, 23, 19, 72),
    ]:
        d = ((x - cx) / rx) ** 2 + ((z - cz) / rz) ** 2
        island = top - (top - 62) * d + crinkle * 1.35
        land = np.maximum(land, island)
    land = np.where((x + 35) ** 2 + (z - 78) ** 2 <= 38, 70.3, land)
    height = np.floor(land).astype(int)
    beach = (height <= 64) | ((height == 65) & (z > 5 + crinkle))
    stones = (np.hypot(*np.gradient(land)) > 0.94) | ((z > 40) & (height < 68))
    beach &= ~stones
    cover = np.where(
        stones, np.where(crinkle > 0.45, state("andesite"), stone), np.where(beach, sand, grass)
    )
    for y in range(-64, int(height.max()) + 1):
        if y == -64:
            blocks[0] = state("bedrock")
        elif y < 44:
            blocks[y + 64] = stone
        else:
            core = np.where((height - y > 3) | stones, stone, np.where(beach, sand, state("dirt")))
            blocks[y + 64] = np.where(
                height < y, water if y <= SEA else air, np.where(height == y, cover, core)
            )
    # Hollow the swimming channel and keep the seaward boat clear of the beach.
    for i in range(-6, 18):
        for k in range(12, 41):
            h = ground(i, k)
            new = min(h, max(56, 61 - (k - 12)))
            if new < h:
                box(i, new + 1, k, i, 62, k, water)
                put(i, new, k, sand)
                height[k + HALF, i + HALF] = new


def tree(x, z, tall, birch=False):
    base = ground(x, z)
    leafy = state("birch_leaves", persistent=True, distance=1) if birch else leaves
    tip = base + tall
    box(x, base + 1, z, x, tip - 2, z, "birch_log" if birch else "spruce_log")
    if birch:
        layers = [1, 2, 2, 2, 1]
    else:
        layers = [0, 1, 1, 2, 1, 2, 2, 1, 3, 2, 1, 3, 3, 2, 1, 3, 2, 3][: max(5, tall - 2)]
    for dy, r in enumerate(layers):
        for a in range(-r, r + 1):
            for b in range(-r, r + 1):
                if math.hypot(a, b) > r + rng.uniform(-0.45, 0.25) and (r > 1 or abs(a) + abs(b) > 1):
                    continue
                if get(x + a, tip - dy, z + b) == air:
                    put(x + a, tip - dy, z + b, leafy)
    put(x, tip, z, leafy)


def garden():
    anchors = [
        (-22, 2, 14),
        (-25, -3, 17),
        (-20, -8, 10),
        (-17, -15, 17),
        (1, -15, 14),
        (7, -14, 18),
        (22, -3, 15),
        (26, 4, 11),
        (-30, 8, 13),
        (29, -9, 16),
        (-58, 72, 9),
        (-45, 78, 9),
        (43, 100, 13),
    ]
    occupied = set()

    def plant(x, z, h, b=False):
        if not 65 <= ground(x, z) <= 92 or (x, z) in occupied:
            return
        tree(x, z, h, b)
        for i in range(-3, 4):
            for k in range(-3, 4):
                if i * i + k * k < 14:
                    occupied.add((x + i, z + k))

    for a in anchors:
        plant(*a)
    for _ in range(10000):
        x, z = rng.randrange(-130, 131), rng.randrange(-127, 125)
        if (-21 <= x <= 21 and -17 <= z <= 25) or (x + 35) ** 2 + (z - 78) ** 2 < 120:
            continue
        y = ground(x, z)
        if get(x, y, z) != grass or y < 66 or y > 92:
            continue
        birch = rng.random() < 0.11
        plant(x, z, rng.randint(7, 10) if birch else rng.randint(9, min(108 - y, 18)), birch)
    for x in range(-122, 123):
        for z in range(-123, 122):
            h = ground(x, z)
            if -17 <= x <= -3 and -14 <= z <= 2 or 7 <= x <= 19 and -12 <= z <= 5:
                continue
            if get(x, h + 1, z) != air:
                continue
            if get(x, h, z) == grass and rng.random() < 0.34:
                mat = pick(
                    ["short_grass"] * 10
                    + ["fern"] * 3
                    + ["poppy", "azure_bluet", "dandelion", "oxeye_daisy", "cornflower"]
                )
                put(x, h + 1, z, mat)
            elif get(x, h, z) == sand and h > 62 and rng.random() < 0.025:
                put(x, h + 1, z, "dead_bush")
    for _ in range(640):
        x, z = rng.randint(-107, 107), rng.randint(-79, 118)
        y = ground(x, z)
        if -22 < x < 23 and -17 < z < 40 or (x + 35) ** 2 + (z - 78) ** 2 < 91 or not 60 <= y <= 80:
            continue
        for i in range(7):
            a, b = x + rng.randint(-1, 1), z + rng.randint(-1, 1)
            h = ground(a, b)
            if get(a, h + 1, b) in (air, water):
                put(a, h + 1, b, pick(rock))
        if get(x, y + 1, z) not in (air, water):
            put(x, y + 2, z, pick(rock))

    paths = [
        [(-10, 1), (-10, 4), (-5, 6), (1, 7), (2, 11)],
        [(-8, 5), (0, 4), (6, 1), (6, -6), (10, -8)],
        [(-3, 5), (-1, 2)],
        [(-9, 4), (-18, 4), (-25, 7)],
    ]
    for x in range(-25, 13):
        for z in range(-10, 12):
            h = ground(x, z)
            if z < 2 and x <= -4 or (x >= 8 and z >= -6) or h < 63:
                continue
            if min(path_distance(x, z, p) for p in paths) < rng.uniform(0.85, 1.78):
                put(x, h + 1, z, air)
                put(
                    x,
                    h,
                    z,
                    pick(
                        ["dirt_path", "dirt_path", "coarse_dirt", "packed_mud", "gravel", "rooted_dirt"]
                    ),
                )
    for x, z in [
        (-18, 2),
        (-16, 3),
        (-13, 4),
        (-5, 3),
        (2, 0),
        (4, 0),
        (5, -4),
        (6, 5),
        (14, 6),
        (-17, 6),
        (-14, -14),
        (1, -6),
        (19, 0),
    ]:
        y = ground(x, z)
        for i in range(-1, 2):
            for k in range(-1, 2):
                if i * k and rng.random() < 0.72:
                    continue
                put(x + i, ground(x + i, z + k) + 1, z + k, "oak_leaves", persistent=True)
        put(x, y + 2, z, "oak_leaves", persistent=True)


def house():
    # Whitewashed timber house, copper roof, gable facing the harbour.
    box(-17, 66, -13, -3, 80, 1, air)
    for x in range(-16, -3):
        for z in range(-12, 2):
            put(x, 65, z, pick(rock))
            put(x, 66, z, pick([pine] * 5 + ["stripped_spruce_log"]))
    for x in range(-16, -3):
        for z in range(-12, -1):
            if z not in (-12, -2) and x not in (-16, -4):
                put(x, 66, z, pine)
                continue
            beam = x in (-16, -11, -9, -4) if z in (-12, -2) else z in (-7, -10)
            box(x, 67, z, x, 70, z, wood if beam else limewash)
            put(x, 71, z, "dark_oak_log", axis="x" if z in (-12, -2) else "z")
            if not beam:
                put(x, 67, z, "stripped_spruce_log", axis="x" if z in (-12, -2) else "z")
    for z in (-12, -2):
        for x in range(-15, -4):
            top = 76 - abs(x + 10)
            box(x, 72, z, x, top, z, wood if x in (-13, -10, -7) else limewash)
            if x in (-12, -11, -9, -8):
                put(x, 72, z, "light_blue_stained_glass")
                put(x, 73, z, "light_blue_stained_glass")
        for x in (-13, -7):
            # Two independently folding rows make a clear 3 by 2 opening.
            for a in range(x - 1, x + 2):
                for y in (68, 69):
                    put(
                        a,
                        y,
                        z,
                        "spruce_trapdoor",
                        facing="south" if z == -2 else "north",
                        half="top" if y == 69 else "bottom",
                        open=z == -12,
                    )
            if z == -2:
                for a in (x - 2, x + 2):
                    for y in (68, 69):
                        put(a, y, -1, "dark_oak_trapdoor", facing="south", open=True)
    for z in (-12, -2):
        for y in (67, 68):
            put(
                -10,
                y,
                z,
                "spruce_door",
                facing="south" if z == -2 else "north",
                half="lower" if y == 67 else "upper",
                hinge="left",
                open=False,
            )
        steps(-10, 66, -13, "spruce", "south")
    for x in (-16, -4):
        for z in (-9, -8, -5, -4):
            for y in (68, 69):
                put(x, y, z, "glass_pane", north=True, south=True)
    for x in (-16, -4):
        box(x, 67, 1, x, 70, 1, wood)
        put(x, 67, 1, "stone_bricks")
        steps(x, 70, 0, "spruce", "south", "top")
    box(-17, 71, -1, -3, 71, 1, "spruce_slab", type="top")
    box(-17, 71, 1, -3, 71, 1, "dark_oak_log", axis="x")
    for x in range(-17, -2):
        steps(x, 71, 2, "dark_oak", "north")
        steps(x, 72, 1, "weathered_cut_copper", "north")
        if -15 <= x <= -5 and abs(x + 10) > 1:
            railing(x, 67, 1, "x")
    for x in (-15, -5):
        light(x, 70, 1, True)
    for x in (-12, -8):
        put(x, 70, 1, "spruce_fence")
        light(x, 69, 1, True)
    for x in (-15, -14, -13, -7, -6, -5):
        put(x, 66, 2, "moss_block")
        put(x, 66, 3, "spruce_trapdoor", open=True, facing="south")
        put(x, 67, 2, pick(["red_tulip", "oxeye_daisy", "poppy", "cornflower"]))
    for x in (-16, -12, -8, -4):
        put(x, 66, 2, "spruce_trapdoor", open=True, facing="east" if x in (-12, -4) else "west")
    for x in range(-11, -8):
        steps(x, 66, 2, "spruce", "north")
    for a in (-16, -4):
        for k in (-1, 0):
            railing(a, 67, k, "z")
    for x in (-15, -13, -7, -5):
        put(x, 67, 0, "potted_" + pick(["poppy", "blue_orchid", "red_tulip", "oxeye_daisy"]))
    for x in range(-17, -2):
        dist = abs(x + 10)
        y = 78 - dist
        for z in range(-13, 1):
            trim = x in (-17, -3) or z in (-13, 0)
            if not dist:
                put(x, y, z, "dark_oak_log", axis="z")
                put(x, y + 1, z, "dark_oak_slab")
            else:
                mat = (
                    "dark_oak" if trim else pick(["oxidized_cut_copper"] * 7 + ["weathered_cut_copper"])
                )
                steps(x, y, z, mat, "east" if x < -10 else "west")
                steps(
                    x,
                    y - 1,
                    z,
                    "spruce" if not trim else "dark_oak",
                    "west" if x < -10 else "east",
                    "top",
                )
        if dist in (2, 4, 6):
            put(x, y - 1, 1, "spruce_log", axis="z")
    for z in (-10, -6, -3):
        box(-16, 71, z, -4, 71, z, "spruce_log", axis="x")
        for x in (-15, -5):
            steps(x, 70, z, "dark_oak", "west" if x == -15 else "east", "top")
    box(-10, 73, -2, -10, 76, -2, wood)
    put(-10, 75, -1, "dark_oak_fence")
    light(-10, 74, -1, True)
    # Loft, hearth, books and a desk by the sea window.
    box(-15, 71, -11, -5, 71, -9, pine)
    for y in range(67, 72):
        put(-5, y, -7, "ladder", facing="west")
    for x in (-14, -13, -12, -11, -10, -9, -8):
        railing(x, 72, -9, "x")
    for x in (-13, -12, -11):
        put(x, 72, -11, "bookshelf")
    barrel(-8, 72, -11, ("paper", 12))
    light(-10, 72, -10)
    for y in range(67, 77):
        for z in (-8, -7):
            for x in (-16, -15):
                put(x, y, z, pick(["bricks", "granite", "bricks", "polished_granite"]))
    for z in (-8, -7):
        put(-15, 77, z, "brick_wall")
        tile(-15, 78, z, "campfire", lit=True, signal_fire=False)
        for k in (67, 68):
            put(-15, k, z, air)
        tile(-15, 67, z, "campfire", lit=True, signal_fire=False)
        put(-14, 67, z, "iron_bars", north=True, south=True)
        put(-14, 69, z, "dark_oak_slab", type="top")
    for z in (-9, -6):
        box(-15, 67, z, -15, 69, z, "stone_bricks")
        put(-14, 67, z, "polished_andesite")
    for k in (-8, -7):
        for a in (-16, -14):
            put(a, 78, k, "iron_trapdoor", open=True, facing="west" if a == -16 else "east")
    put(-15, 78, -6, "iron_trapdoor", open=True, facing="south")
    put(-15, 78, -9, "iron_trapdoor", open=True, facing="north")
    put(-14, 70, -7, "flower_pot")
    for x in (-14, -13, -12):
        put(x, 67, -3, "spruce_slab", type="top")
    put(-14, 68, -3, "potted_fern")
    light(-12, 68, -3)
    steps(-13, 67, -4, "dark_oak", "north")
    for z in (-10, -11):
        tile(-6, 67, z, "red_bed", "bed", part="head" if z == -11 else "foot", facing="north")
    put(-7, 67, -11, "bookshelf")
    light(-7, 68, -11)
    put(-12, 67, -11, "cartography_table")
    put(-13, 67, -11, "crafting_table")
    barrel(-14, 67, -11, ("bread", 12), ("spyglass", 1))
    # Navigation desk in the windward corner.
    for z in (-4, -5, -6):
        put(-5, 67, z, "spruce_slab", type="top")
    put(-5, 68, -6, "potted_red_tulip")
    put(-5, 68, -4, "light_blue_candle", candles=3, lit=True)
    steps(-6, 67, -5, "spruce", "west")
    put(-5, 67, -9, "bookshelf")
    tile(
        -5,
        70,
        -6,
        "cyan_wall_banner",
        "banner",
        facing="west",
        data={"patterns": L[C]([C(pattern=S("minecraft:triangle_bottom"), color=S("white"))])},
    )
    for a in range(-12, -7):
        for b in range(-8, -4):
            put(a, 67, b, ("cyan" if a in (-12, -8) or b in (-5, -8) else "white") + "_carpet")
    box(-10, 70, -6, -10, 70, -6, "chain")
    light(-10, 69, -6, True)
    for a, b in [(-16, 3), (-4, 3), (-19, -10), (-13, -14)]:
        put(a, 66, b, pick(["flowering_azalea", "azalea"]))
    put(-10, 80, -5, "dark_oak_fence")
    tile(-10, 81, -5, MOD + "wind_vane", facing="east")


def hearth():
    for x in range(-4, 1):
        for z in range(-1, 4):
            d = math.hypot(x + 2, z - 1)
            if d <= 2.1:
                put(x, 66, z, air)
                put(x, 65, z, pick(["gravel", "coarse_dirt", "cobblestone", "andesite"]))
            if 0 < d < 1.5:
                put(x, 66, z, pick(["cobblestone_slab", "andesite_slab", "mossy_cobblestone_slab"]))
    tile(-2, 66, 1, "campfire", lit=True, signal_fire=False)
    for a in (-3, -2, -1):
        put(a, 66, -1, "spruce_log", axis="x")
    for k in (0, 1, 2):
        put(1, 66, k, "spruce_log", axis="z")
    for x, z in [(-3, -2), (0, -5), (1, -5), (5, 2), (6, 2), (-19, 4), (-20, 4)]:
        barrel(x, ground(x, z) + 1, z)
    for x, z in [(0, -5), (6, 2), (-20, 4)]:
        light(x, ground(x, z) + 2, z)
    flag(-18, ground(-18, 4) + 1, 4, 7)
    for a, b in [(-12, 6), (-3, 7), (7, 5), (17, 4), (-22, 9)]:
        y = ground(a, b)
        put(a, y + 1, b, "spruce_fence")
        light(a, y + 2, b)


def pier():
    # Separate the launch side (west) from the display boat berth (east).
    for z in range(8, 37):
        left = -2 if z >= 30 else 0
        right = 6 if 21 <= z <= 29 else 4
        for x in range(left, right + 1):
            if z == 8:
                if get(x, 64, z) == air:
                    put(x, 64, z, "dirt_path")
                continue
            put(x, 63, z, pick([pine, pine, pine, pine, "stripped_spruce_wood", "oak_planks"]))
            put(x, 64, z, air)
    for z in (9, 14, 19, 24, 29, 34, 36):
        for x in (0, 4) if z < 21 else (0, 6) if z < 30 else (-2, 4):
            box(x, 54, z, x, 64, z, wood)
            if (x, z) == (-2, 36):
                flag(x, 65, z, 6, -1)
            elif z in (9, 19, 24, 36) or x > 0:
                put(x, 65, z, "dark_oak_fence")
                light(x, 66, z)
    for z in (14, 29):
        x = 0
        box(x, 65, z, x, 67, z, "spruce_fence")
        tile(
            x,
            67,
            z - 1,
            "red_wall_banner",
            "banner",
            facing="north",
            data={"patterns": L[C]([C(pattern=S("minecraft:stripe_middle"), color=S("white"))])},
        )
        if moving_flags and z == 14:
            tile(x, 68, z, "yellow_banner", "banner", rotation=0)
        else:
            light(x, 68, z)
    for x, z in [(4, 12), (3, 12), (4, 13), (0, 20), (0, 21), (-2, 32), (-1, 32), (-2, 33), (5, 22)]:
        barrel(x, 64, z, ("fishing_rod", 1), ("cod", 6))
    barrel(4, 65, 12, ("lead", 2))
    barrel(-2, 65, 32, ("spyglass", 1))
    barrel(-1, 64, 34, (MOD + "sailboat", 3), (MOD + "wind_meter", 1))
    for k in (16, 26, 32):
        for y in (61, 62, 63):
            put(-1 if k < 30 else -3, y, k, "ladder", facing="west", waterlogged=y <= 62)
    tile(4, 65, 34, MOD + "wind_vane", facing="east")
    for x, z in [(-13, 34), (22, 44), (-1, 56)]:
        put(x, 62, z, "red_concrete")
        put(x, 63, z, "white_concrete")
        light(x, 64, z)


def sailboat():
    # The moored cutter is scenery. Its hull points out to sea.
    for z, w in enumerate([1, 2, 2, 3, 3, 3, 3, 3, 3, 3, 3, 2, 2, 1, 0], 18):
        for i in range(-w, w + 1):
            x = 11 + i
            rim = abs(i) == w or z == 18
            box(x, 61, z, x, 62, z, dark)
            put(x, 63, z, "stripped_spruce_wood" if rim else pine)
            if rim:
                put(x, 64, z, "dark_oak_planks" if z < 21 or z > 29 else "dark_oak_slab")
                if z in (18, 19, 31, 32):
                    put(x, 65, z, "spruce_slab")
        if w >= 2:
            for a in (-1, 1):
                put(
                    11 + (w + 1) * a,
                    62,
                    z,
                    "dark_oak_stairs",
                    facing="east" if a < 0 else "west",
                    waterlogged=True,
                )
    box(9, 64, 20, 13, 65, 22, pine)
    for a in (9, 13):
        for k in (21, 22):
            put(a, 65, k, "light_blue_stained_glass")
    box(9, 66, 20, 13, 66, 22, "dark_oak_slab")
    for a in (9, 13):
        light(a, 66, 19)
    for x in (10, 12):
        put(x, 65, 22, "glass")
    # Wind fills the mainsail to port and the smaller jib to starboard.
    # Both slope away from the mast so their outline reads from the beach.
    box(11, 64, 25, 11, 81, 25, "stripped_spruce_log")
    for i in range(1, 9):
        z = 25 - (i + 1) // 2
        put(11 - i, 67, z, "spruce_log", axis="x")
        if i % 2 == 1:
            put(11 - i, 67, z + 1, "spruce_log", axis="z")
    for y in range(68, 81):
        spread = min(8, 1 + (80 - y) * 2 // 3)
        for i in range(1, spread + 1):
            depth = round(1.2 * math.sin(math.pi * i / (spread + 1)) * math.sin(math.pi * (y - 67) / 14))
            z = 25 - (i + 1) // 2 + depth
            mat = "red_wool" if y == 69 or (i == 1 and y >= 77) else "white_wool"
            put(11 - i, y, z, mat)
            if i == 1 and z == 24:
                put(10, y, 25, mat)
    for y in range(66, 79):
        spread = min(6, 1 + (78 - y) // 2)
        for i in range(1, spread + 1):
            z = 25 + i
            mat = "red_wool" if y == 67 else "white_wool"
            put(11 + i, y, z, mat)
            put(11 + i, y, z - 1, mat)
    # A slender masthead pennant, with hanging lanterns at bow and stern.
    put(11, 82, 25, "dark_oak_fence")
    put(11, 83, 25, "dark_oak_fence")
    if moving_flags:
        tile(11, 84, 25, "red_banner", "banner", rotation=0)
    else:
        box(8, 83, 25, 10, 83, 25, "red_wool")
        box(9, 82, 25, 10, 82, 25, "red_wool")
        put(11, 84, 25, "cut_copper_slab")
    box(11, 65, 31, 11, 65, 35, "spruce_log", axis="z")
    for x in (8, 14):
        for k in (23, 28):
            put(x, 64, k, "dark_oak_planks")
            railing(x, 65, k, "z")
    for a in (9, 13):
        put(a, 65, 19, "spruce_fence")
    if not moving_flags:
        tile(11, 82, 26, "red_wall_banner", "banner", facing="south")
    for x, z in [(9, 23), (13, 23), (12, 29)]:
        barrel(x, 64, z)
    light(11, 66, 32)


def beacon():
    cx, cz = -35, 78
    for x in range(-5, 6):
        for z in range(-5, 6):
            r = math.hypot(x, z)
            if r > 5.2:
                continue
            a, b = x + cx, z + cz
            box(a, 68, b, a, 71, b, pick(rock))
            if r < 4.4:
                box(a, 72, b, a, 73, b, "stone_bricks")
            if r < 3.65:
                box(a, 74, b, a, 79, b, "white_concrete")
                box(a, 80, b, a, 82, b, "red_concrete")
            if r < 2.95:
                box(a, 83, b, a, 87, b, "white_concrete")
                box(a, 88, b, a, 89, b, "red_concrete")
            if r < 4.1:
                put(a, 90, b, "polished_deepslate")
                if r >= 3.1:
                    put(a, 91, b, "iron_bars", north=True, south=True, east=True, west=True)
            if r < 2.9:
                box(a, 91, b, a, 94, b, "glass" if r > 2.1 else "ochre_froglight")
                if abs(x) == abs(z) == 2:
                    box(a, 91, b, a, 94, b, "deepslate_bricks")
            if r < 3.65:
                put(a, 95, b, "deepslate_tiles")
            if r < 2.99:
                put(a, 96, b, "weathered_cut_copper")
            if r < 1.8:
                put(a, 97, b, "oxidized_cut_copper")
    for y in (75, 83, 87):
        for t in (0, 1):
            put(cx, y + t, cz - (3 if y == 75 else 2), "black_stained_glass")
            put(cx + (3 if y == 75 else 2), y + t, cz, "black_stained_glass")
    flag(cx, 98, cz, 4, -1)
    # Landing and an accessible stairway on the harbour side.
    for z in range(56, 70):
        for a in (-1, 0, 1):
            put(cx + a, 63, z, pine)
        if z % 4 == 0:
            for a in (-1, 1):
                if sailing and z == 56 and a == 1:
                    continue
                box(cx + a, 53, z, cx + a, 64, z, wood)
                light(cx + a, 65, z)
    for i in range(10):
        for a in (-1, 0, 1):
            z = 64 + i
            box(cx + a, 57, z, cx + a, 63 + i, z, "stone_bricks")
            box(cx + a, 64 + i, z, cx + a, 72 + i, z, air)
            steps(cx + a, 64 + i, z, "stone_brick", "south")
    # A continuous ladder up the hollow shaft, reached from the landing.
    box(cx, 74, cz - 4, cx, 75, cz - 3, air)
    box(cx, 74, cz - 1, cx, 90, cz - 1, "stone_bricks")
    for h in range(74, 91):
        put(cx, h, cz - 2, "ladder", facing="north")
    box(cx, 91, cz - 2, cx, 93, cz - 2, air)
    box(cx, 91, cz - 3, cx, 91, cz - 3, air)
    for i in (-1, 1):
        light(cx + i, 74, cz - 4)
    # Landward ladder and slab access back from swimming.
    for h in range(61, 64):
        put(cx, h, 55, "ladder", facing="north", waterlogged=h < 63)


def homeward_channel():
    # Leave the northeast corner of the lighthouse pier clear for launching.
    barrel(-36, 64, 58, (MOD + "sailboat", 1), (MOD + "wind_meter", 1))
    flag(-36, 65, 58, 3)
    # Match the two pairs by colour. The last red marker replaces an existing buoy.
    for x, z, colour in [(-24, 43, "red"), (-18, 52, "cyan"), (-13, 34, "red"), (-8, 43, "cyan")]:
        put(x, 62, z, "sea_lantern")
        put(x, 63, z, colour + "_concrete")
        put(x, 64, z, "white_concrete")
        box(x, 65, z, x, 66, z, "dark_oak_fence")
        tile(x, 67, z, colour + "_banner", "banner", rotation=0)


def wind_tunnel():
    # Project recipe test layout. Probe at +4, lamp beside dust number eight.
    box(8, 66, -11, 19, 70, 3, air)
    for x in range(8, 20):
        for z in range(-11, 4):
            put(x, 65, z, "spruce_planks" if x in (8, 19) or z in (-11, 3) else "stone_bricks")
    for x in (8, 19):
        for z in (-11, 3):
            put(x, 66, z, "spruce_log")
            light(x, 67, z)
    put(10, 66, -7, "polished_andesite")
    tile(10, 67, -7, MOD + "fan", enabled=True, facing="east")
    for x in (11, 12):
        for z in range(-8, -5):
            for y in range(66, 69):
                if z != -7 or y != 67:
                    put(x, y, z, MOD + "duct")
    tile(14, 66, -7, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    for i in range(1, 9):
        put(14, 66, -7 + i, "redstone_wire", north="side", south="side", power=0)
    put(14, 66, 2, "redstone_lamp", lit=False)
    barrel(
        17,
        66,
        -9,
        (MOD + "duct", 32),
        (MOD + "wind_meter", 1),
        (MOD + "fan", 1),
        (MOD + "wind_turbine_probe", 1),
        ("redstone", 16),
        ("redstone_lamp", 2),
    )
    put(18, 66, -9, "crafting_table")
    for x in (9, 18):
        box(x, 66, -10, x, 70, -10, wood)
        steps(x, 69, -9, "spruce", "north", "top")
    for x in range(8, 20):
        for z in range(-11, -8):
            put(x, 71, z, "cyan_wool" if x % 2 == 0 else "white_wool")
        put(x, 70, -8, "cyan_wool" if x % 2 == 0 else "white_wool")
    light(10, 70, -9, True)
    light(17, 70, -9, True)
    tile(19, 68, -11, MOD + "wind_vane", facing="east")
    put(19, 67, -11, "spruce_fence")
    for x in (8, 19):
        for z in range(-8, 3):
            if x == 8 and -6 <= z <= -3:
                continue
            if z in (-8, 2):
                put(x, 66, z, "spruce_log")
                light(x, 67, z)
            else:
                railing(x, 66, z, "z")
    # The lamp and its input stay visible from the footpath.
    for a in (10, 11, 12, 16, 17):
        put(a, 66, 3, "oak_leaves", persistent=True)


def workshop():
    """A playable two-way dispatch bench. All controls and receivers use survival blocks."""
    # The main line runs east (+X). A second fan sends drops south (+Z).
    box(7, 66, -12, 22, 80, 3, air)
    for key in list(entities):
        x, y, z = key
        if 7 <= x <= 22 and 66 <= y <= 80 and -12 <= z <= 3:
            del entities[key]
    for x in range(7, 23):
        for z in range(-12, 4):
            put(x, 65, z, "spruce_planks" if x in (7, 22) or z in (-12, 3) else "stone_bricks")
    for x in (7, 22):
        for z in (-11, 3):
            put(x, 66, z, "stripped_spruce_log")
            light(x, 67, z)
        box(x, 66, -9, x, 72, -9, wood)
        steps(x, 71, -8, "spruce", "north", "top")
        box(x, 72, -11, x, 72, -6, "spruce_log", axis="z")
    box(7, 72, -9, 22, 72, -9, "spruce_log", axis="x")
    for x in range(7, 23):
        colour = "cyan_wool" if x % 2 == 0 else "white_wool"
        box(x, 73, -11, x, 73, -7, colour)
        put(x, 72, -6, colour)
    for x in (8, 13, 17, 21):
        put(x, 72, -8, "spruce_planks")
        light(x, 71, -8, True)
    tile(22, 75, -9, MOD + "wind_vane", facing="east")
    put(22, 74, -9, "spruce_fence")

    def label(x, y, z, *lines):
        text = [S('{"text":"' + line + '"}') for line in lines]
        face = C(messages=L[S](text), color=S("white"), has_glowing_text=B(1))
        tile(x, y, z, "dark_oak_wall_sign", "sign", data={"front_text": face}, facing="south")

    # Raised deck gives the operator a direct view through the duct windows.
    box(8, 66, -5, 15, 66, -2, "spruce_planks")
    for x in range(8, 16):
        steps(x, 66, -1, "spruce", "north")
    for z in range(-5, -1):
        steps(7, 66, z, "spruce", "east")
    for x in (8, 15):
        put(x, 66, -2, "stripped_spruce_log")
    for x in (8, 12):
        put(x, 66, -5, "stripped_spruce_log")
    # Keep ordinary walking players outside the pickup radius of the branch.
    # A low cap leaves a clear view of the lever and prevents auto-jumping onto the rail.
    for z in range(-5, -1):
        put(15, 67, z, "glass")
        put(15, 68, z, "spruce_trapdoor", facing="east", half="bottom", open=False)
    # Main line. The button drops one real item into the first air cell.
    box(9, 66, -7, 17, 66, -7, pine)
    box(9, 67, -7, 17, 67, -7, "polished_andesite")
    tile(9, 68, -7, MOD + "fan", facing="east", redstone_controlled=True, enabled=False)
    put(9, 68, -6, "lever", face="wall", facing="south", powered=False)
    supply = L[C]([item(i, "gold_ingot", 64) for i in range(3)])
    tile(10, 69, -7, "dropper", data={"Items": supply}, facing="down", triggered=False)
    put(10, 69, -6, "stone_button", face="wall", facing="south", powered=False)
    put(10, 68, -8, "dark_oak_planks")
    label(9, 67, -6, "01", "主风扇", "拉杆开启", "POWER")
    label(10, 67, -6, "02", "上方按钮", "按一次发货", "SEND")
    for x in range(11, 14):
        for z in range(-8, -5):
            for y in range(67, 70):
                if y != 68 or z != -7:
                    put(x, y, z, "glass" if y == 68 and z == -6 else MOD + "duct")
    tile(14, 67, -7, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    put(14, 67, -6, "redstone_lamp", lit=False)
    put(14, 66, -6, "spruce_planks")
    label(13, 67, -5, "风力", "对准靶心", "使用风速计", "FLOW")
    # A second fan blows across the first one. No change to the cargo or destination inventory.
    tile(16, 68, -8, MOD + "fan", facing="south", redstone_controlled=True, enabled=False)
    put(16, 69, -8, "lever", face="floor", facing="south", powered=False)
    box(16, 70, -9, 16, 71, -9, "dark_oak_planks")
    label(16, 70, -8, "03  分流", "关    蓝桶", "开    橙桶", "ROUTE")
    for x in (14, 15, 17, 18):
        put(x, 68, -8, "blue_terracotta")
    for z in range(-6, -3):
        put(16, 67, z, "orange_concrete")
    for x in (15, 17):
        put(x, 67, -7, "light_blue_concrete")
    for x, z, colour, name in [(18, -7, "light_blue", "蓝"), (16, -3, "orange", "橙")]:
        tile(x, 67, z, "hopper", facing="down", enabled=True)
        tile(x, 66, z, "barrel", facing="south", open=False)
        tile(x + 1, 66, z, "comparator", facing="west", mode="compare", powered=False)
        put(x + 2, 66, z, "redstone_lamp", lit=False)
        put(x + 2, 67, z, colour + "_concrete")
        label(x + 2, 67, z + 1, name + "桶", "亮灯取货", "清空熄灯", "ARRIVAL")
    put(19, 68, -7, "light_blue_stained_glass")
    put(16, 68, -2, "orange_stained_glass")
    put(16, 66, -2, "orange_carpet")
    put(18, 66, -6, "light_blue_carpet")
    # Parts for rebuilding a lane and trying vertical lift.
    barrel(8, 66, -9, (MOD + "duct", 48), ("glass", 8), (MOD + "fan", 3),
           (MOD + "wind_turbine_probe", 2), ("hopper", 4), ("barrel", 4),
           ("dropper", 2), ("redstone", 32), ("lever", 4), ("comparator", 4), ("redstone_lamp", 4))
    put(8, 66, -8, "crafting_table")
    flag(21, -10, 65, height=9)
    flag(8, 2, 65, height=5)



def sea_mail():
    """A survival delivery route with ordinary inventories and redstone, no scripted rewards."""
    def board(x, y, z, facing, *lines):
        messages = L[S]([S(json.dumps({"text": line, "color": "gold" if i == 0 else "white"},
                                     ensure_ascii=False)) for i, line in enumerate(lines)])
        face = C(messages=messages, color=S("white"), has_glowing_text=B(1))
        tile(x, y, z, "dark_oak_wall_sign", "sign", data={"front_text": face, "is_waxed": B(1)}, facing=facing)

    board(-8, 68, 2, "north", "01  海 上 邮 路", "带铜锭去东南", "沿黄旗找海站", "108  /  76")
    box(3, 64, 34, 3, 66, 34, wood)
    board(3, 66, 33, "north", "黄旗航道", "W 升帆  A D 转", "无风长按 W", "S 收帆靠岸")
    # Gates cross x=0, z=64, x=64. Leave room to tack or take a different line.
    for x, z in [(11, 54), (36, 64), (65, 72), (88, 76)]:
        for dz in (-6, 6):
            put(x, 62, z + dz, "sea_lantern")
            put(x, 63, z + dz, "yellow_concrete")
            put(x, 64, z + dz, "white_concrete")
            box(x, 65, z + dz, x, 66, z + dz, "dark_oak_fence")
            tile(x, 67, z + dz, "yellow_banner", "banner", rotation=0)

    # A copper-roofed post office and a low berth on the western side.
    box(102, 63, 71, 114, 63, 81, pine)
    box(96, 63, 74, 102, 63, 78, pine)
    for x in (96, 102, 108, 114):
        for z in ((74, 78) if x == 96 else (71, 81)):
            box(x, 40, z, x, 64, z, wood)
            light(x, 65, z)
    for z in (75, 76, 77):
        box(96, 60, z, 96, 63, z, wood)
        for y in (61, 62, 63):
            put(95, y, z, "ladder", facing="west", waterlogged=y <= 62)
    for x in (103, 113):
        for z in (72, 79):
            box(x, 49, z, x, 68, z, wood)
            light(x, 67, z + (1 if z == 72 else -1), True)
    for z in (72, 79):
        box(103, 68, z, 113, 68, z, "stripped_spruce_log", axis="x")
    for x in (103, 113):
        box(x, 68, 72, x, 68, 79, "stripped_spruce_log", axis="z")
    for k in range(5):
        for z, facing in ((71 + k, "south"), (80 - k, "north")):
            material = "waxed_oxidized_cut_copper" if k == 0 else "waxed_weathered_cut_copper"
            box(102, 69 + k, z, 114, 69 + k, z, material + "_stairs", facing=facing)
            for x in (103, 113):
                box(x, 69, z, x, 68 + k, z, limewash)
    box(107, 73, 75, 109, 74, 76, "waxed_cut_copper")
    box(108, 75, 75, 108, 80, 75, "spruce_fence")
    tile(108, 81, 75, "yellow_banner", "banner", rotation=0)
    tile(107, 75, 76, MOD + "wind_vane", facing="north")
    for x in (106, 109):
        box(x, 64, 73, x, 67, 73, "dark_oak_planks")
    board(106, 66, 74, "south", "02  寄出", "铜锭放入左桶", "右桶取紫晶", "取回铜锭复位")
    board(109, 66, 74, "south", "03  回港", "紫晶送风扇工坊", "小屋东侧蓝顶", "10  /  -7")
    # The lamp is powered by the receiving barrel. Any deposit triggers a rising edge.
    barrel(106, 64, 74)
    tile(107, 64, 74, "comparator", facing="west", mode="compare", powered=False)
    tile(108, 64, 74, "dropper", data={"Items": L[C]([item(0, "amethyst_shard", 64)])},
         facing="east", triggered=False)
    barrel(109, 64, 74)
    tile(110, 64, 74, "comparator", facing="west", mode="compare", powered=False)
    put(111, 64, 74, "redstone_lamp", lit=False)
    put(106, 64, 75, "orange_carpet")
    put(109, 64, 75, "purple_carpet")
    barrel(113, 64, 77, (MOD + "sailboat", 2), ("bread", 8))
    # Keep the workshop's existing button, fan, diverter, windows and two receiving lamps.
    # The intake is accessible from the operating deck even with the fan running.
    entities[(10, 69, -7)]["Items"] = L[C]()
    tile(10, 70, -7, "hopper", facing="down", enabled=True)
    barrel(10, 71, -7)
    box(9, 69, -7, 9, 70, -7, "stripped_spruce_log")
    board(9, 70, -6, "south", "04  寄回", "右上桶放紫晶", "开主扇 按按钮", "看蓝桶到货灯")
    board(10, 67, -6, "south", "02  发货", "先装上方木桶", "按钮发出一件", "SEND")


def weather_station():
    # No timed effects or command blocks. Read the live thermodynamic column.
    box(-8, 66, 3, -8, 68, 3, "stripped_spruce_log")
    light(-8, 69, 3)
    lines = [{"text": "海 风 观 测 站", "color": "aqua"},
             {"text": "手持测风仪", "color": "white"},
             {"text": "对空右键读数", "color": "white"},
             {"text": "潜行查看详情", "color": "gold"}]
    face = C(messages=L[S]([S(json.dumps(line, ensure_ascii=False)) for line in lines]),
             color=S("white"), has_glowing_text=B(1))
    tile(-8, 68, 2, "dark_oak_wall_sign", "sign", data={"front_text": face, "is_waxed": B(1)}, facing="north")


def rain_watch():
    # The only scripted action replays the local weather preview. The pier stays walkable.
    box(-8, 66, 3, -8, 68, 3, "stripped_spruce_log")
    light(-8, 69, 3)
    lines = [{"text": "海 湾 暴 雨", "color": "aqua"},
             {"text": "右键 · 望向海面", "clickEvent": {"action": "run_command", "value": "/aero_downpour"}},
             {"text": "沿栈桥听雨"},
             {"text": "回窗边避雨", "color": "gold"}]
    face = C(messages=L[S]([S(json.dumps(line, ensure_ascii=False)) for line in lines]),
             color=S("white"), has_glowing_text=B(1))
    tile(-8, 68, 2, "dark_oak_wall_sign", "sign", data={"front_text": face, "is_waxed": B(1)}, facing="north")


def level():
    # Flat ocean outside this handcrafted island. No player UUID or command blocks.
    def mc(s):
        return S("minecraft:" + s)

    def dim(k):
        return C(
            type=mc(k),
            generator=C(
                type=mc("noise"),
                settings=mc("nether" if k == "the_nether" else "end"),
                biome_source=C(type=mc("multi_noise"), preset=mc("nether"))
                if k == "the_nether"
                else C(type=mc("the_end")),
            ),
        )

    layers = L[C](
        [
            C(block=mc(b), height=I(h))
            for b, h in (("bedrock", 1), ("stone", 111), ("sand", 3), ("water", 12))
        ]
    )
    sea = C(
        type=mc("overworld"),
        generator=C(
            type=mc("flat"),
            settings=C(biome=mc("lukewarm_ocean"), features=B(0), lakes=B(0), layers=layers),
        ),
    )
    world = C(
        seed=n.Long(112038),
        bonus_chest=B(0),
        generate_features=B(0),
        dimensions=C(
            {
                "minecraft:overworld": sea,
                "minecraft:the_nether": dim("the_nether"),
                "minecraft:the_end": dim("the_end"),
            }
        ),
    )
    kit = [
        (MOD + "wind_meter", 1),
        (MOD + "sailboat", 1),
        ("spyglass", 1),
        (MOD + "meteorological_map", 1),
        (MOD + "wind_vane", 1),
        (MOD + "duct", 16),
    ]
    if moving_flags:
        kit.extend([("dark_oak_fence", 16), ("red_banner", 4), ("cyan_banner", 4)])
    if shipping:
        kit = [(MOD + "wind_meter", 1), (MOD + "sailboat", 1), (MOD + "duct", 24),
               ("glass", 8), (MOD + "fan", 2), ("hopper", 2), ("lever", 2), ("gold_ingot", 16)]
    player = C(
        Pos=L[n.Double]([-34.45, 64.0, 56.35] if sailing else [-9.5, 67.0, 1.5]),
        Motion=L[n.Double]([0.0, 0.0, 0.0]),
        Rotation=L[n.Float]([-126.0, 42.0] if sailing else [-13.0, 4.0]),
        Dimension=mc("overworld"),
        playerGameType=I(1),
        abilities=C(
            invulnerable=B(1),
            mayfly=B(1),
            instabuild=B(1),
            mayBuild=B(1),
            flying=B(0),
            walkSpeed=n.Float(0.10),
            flySpeed=n.Float(0.05),
        ),
        Health=n.Float(20),
        foodLevel=I(20),
        OnGround=B(1),
        Air=n.Short(300),
        SelectedItemSlot=I(1 if sailing else 6),
        Inventory=L[C]([item(i, k, v) for i, (k, v) in enumerate(kit)]),
    )
    if shipping:
        player["Pos"] = L[n.Double]([10.65, 67.0, -2.9])
        player["Rotation"] = L[n.Float]([160.0, 2.0])
        player["SelectedItemSlot"] = I(8)
    if downpour or natural:
        player["Pos"] = L[n.Double]([-9.5, 67.0, 0.0])
        player["Rotation"] = L[n.Float]([-35, 2])
        player["SelectedItemSlot"] = I(0 if natural else 8)
        player["Inventory"] = L[C]([item(i, k, v) for i, (k, v) in enumerate(kit[:5])])
    if passage:
        player["playerGameType"] = I(0)
        for key in ("invulnerable", "mayfly", "instabuild"):
            player["abilities"][key] = B(0)
        player["Inventory"].extend([item(5, "copper_ingot", 4), item(6, "bread", 8)])
    rules = C(
        {
            k: S("false")
            for k in (
                "doFireTick",
                "doMobSpawning",
                "doDaylightCycle",
                "doWeatherCycle",
                "doTraderSpawning",
                "doPatrolSpawning",
                "doInsomnia",
            )
        }
    )
    rules.update(spawnRadius=S("0"), randomTickSpeed=S("0"))
    if passage:
        rules["doDaylightCycle"] = S("true")
        rules["randomTickSpeed"] = S("3")
    data = C(
        DataVersion=I(3955),
        version=I(19133),
        Version=C(Id=I(3955), Name=S("1.21.1"), Series=S("main"), Snapshot=B(0)),
        LevelName=S("Windward Cove | 迎风湾" + (" · 海上邮路" if passage else " · 海风观测站" if natural else " · 海湾暴雨" if downpour else " · 风扇工坊" if shipping else " · 灯塔返航" if sailing else " · 风旗" if moving_flags else "")),
        DragonFight=C(NeedsStateScanning=B(1), DragonKilled=B(0), PreviouslyKilled=B(0)),
        GameType=I(0 if passage else 1),
        Difficulty=B(0),
        allowCommands=B(1),
        initialized=B(1),
        hardcore=B(0),
        SpawnX=I(-10),
        SpawnY=I(67),
        SpawnZ=I(1),
        SpawnAngle=n.Float(-13),
        LastPlayed=n.Long(int(time.time() * 1000)),
        Time=n.Long(10600),
        # The optional voyage starts after the island has had time to warm up.
        DayTime=n.Long(5500 if passage else 6000 if natural else 10600),
        raining=B(0),
        thundering=B(0),
        clearWeatherTime=I(0),
        rainTime=I(12000),
        thunderTime=I(12000),
        Player=player,
        WorldGenSettings=world,
        GameRules=rules,
        DataPacks=C(Enabled=L[S]([S("vanilla"), S("mod_data")]), Disabled=L[S]([])),
        WasModded=B(1),
        forgeLifecycle=S("stable"),
    )
    return n.File({"Data": data}, gzipped=True)


def pack(values, bits):
    # Non-straddling compact arrays, with no value split across two longs.
    per = 64 // bits
    v = np.pad(values.astype(np.uint64), (0, (-len(values)) % per)).reshape(-1, per)
    shifts = np.arange(per, dtype=np.uint64) * bits
    words = np.bitwise_or.reduce(v << shifts, axis=1)
    return n.LongArray(words.view(np.int64))


def chunk(cx, cz):
    x, z = cx * 16 + HALF, cz * 16 + HALF
    arr = blocks[:, z : z + 16, x : x + 16]
    sections = L[C]()
    biome = "lukewarm_ocean" if height[z + 8, x + 8] <= 63 else "forest"
    for y in range(-4, 20):
        a = arr[(y + 4) * 16 : (y + 5) * 16].reshape(-1)
        if len(a) == 0 or not a.any():
            continue
        indices, values = np.unique(a, return_inverse=True)
        states = C(palette=L[C]([palette[i] for i in indices]))
        if len(indices) > 1:
            states["data"] = pack(values.reshape(-1), max(4, (len(indices) - 1).bit_length()))
        sections.append(
            C(Y=B(y), block_states=states, biomes=C(palette=L[S]([S("minecraft:" + biome)])))
        )
    be = L[C]([v for (a, b, c), v in entities.items() if a // 16 == cx and c // 16 == cz])
    data = n.File(
        {
            "DataVersion": I(3955),
            "Status": S("minecraft:full"),
            "xPos": I(cx),
            "zPos": I(cz),
            "yPos": I(-4),
            "LastUpdate": n.Long(0),
            "InhabitedTime": n.Long(0),
            "sections": sections,
            "block_entities": be,
            "block_ticks": L[C](),
            "fluid_ticks": L[C](),
            "structures": C(References=C(), starts=C()),
            "isLightOn": B(0),
        }
    )
    buffer = io.BytesIO()
    data.write(buffer)
    return zlib.compress(buffer.getvalue(), 5)


def export(folder):
    folder.mkdir(parents=True, exist_ok=False)
    region = folder / "region"
    region.mkdir()
    level().save(folder / "level.dat")
    if natural:
        settings = folder / "aerodynamics4mc/weather"
        settings.mkdir(parents=True)
        (settings / "mode_minecraft_overworld.txt").write_text("natural\n", encoding="utf-8")
    for rz in (-1, 0):
        for rx in (-1, 0):
            with (region / f"r.{rx}.{rz}.mca").open("wb") as out:
                head = bytearray(8192)
                out.write(head)
                for z in range(-HALF // 16, HALF // 16):
                    for x in range(-HALF // 16, HALF // 16):
                        if (x // 32, z // 32) != (rx, rz):
                            continue
                        raw = chunk(x, z)
                        size = (len(raw) + 5 + 4095) // 4096
                        pos = ((x % 32) + (z % 32) * 32) * 4
                        struct.pack_into(">I", head, pos, (out.tell() // 4096) * 256 + size)
                        struct.pack_into(">I", head, 4096 + pos, int(time.time()))
                        out.write(struct.pack(">IB", len(raw) + 1, 2) + raw)
                        out.write(bytes(size * 4096 - len(raw) - 5))
                out.seek(0)
                out.write(head)
    print("Wrote", folder, "with", len(entities), "block entities")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--wind", action="store_true", help="Use fence-mounted banners for the wind motion preview.")
    previews = parser.add_mutually_exclusive_group()
    previews.add_argument("--workshop", action="store_true", help="Start beside the two-way fan dispatch bench.")
    previews.add_argument("--sailing", action="store_true", help="Start at the lighthouse with a boat and a marked route home.")
    previews.add_argument("--downpour", action="store_true", help="Watch a passing rain band from the porch.")
    previews.add_argument("--natural", action="store_true", help="Start from still air at the sea breeze station.")
    previews.add_argument("--passage", action="store_true", help="Sail the survival mail route under evolving skies.")
    args = parser.parse_args()
    passage = args.passage
    natural = args.natural or passage
    downpour = args.downpour
    sailing = args.sailing
    shipping = args.workshop
    moving_flags = args.wind or sailing or shipping or downpour or natural
    terrain()
    garden()
    house()
    hearth()
    pier()
    sailboat()
    beacon()
    if sailing or shipping or downpour or natural:
        homeward_channel()
    if shipping or downpour or natural:
        workshop()
    else:
        wind_tunnel()
    if downpour:
        rain_watch()
    if natural:
        weather_station()
    if passage:
        sea_mail()
    export(args.output)

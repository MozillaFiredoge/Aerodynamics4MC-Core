"""Build the Windward Cove airship route. Requires numpy and nbtlib."""
import argparse
import math
from pathlib import Path

import generate as c
from generate import B, C, I, L, MOD, S, barrel, box, item, light, put, tile
from helm import board
from launch import build

X, Y, Z = 26, 84, 66
# Create controller order: forward, back, left, right, jump, sneak.
KEYS = ("red_wool", "blue_wool", "yellow_wool", "lime_wool", "white_wool", "black_wool")


def stack(name):
    return C(id=S("minecraft:" + name), count=I(1))


def controller(slot):
    channels = [C(slot=I(i), item=stack("feather" if i % 2 else KEYS[i // 2])) for i in range(12)]
    control = item(slot, "create:linked_controller")
    control["components"] = C({"create:linked_controller_items": L[C](channels)})
    return control


def propeller(x, y, z, face, rpm, key):
    """A Create motor, reversible transmission, two receivers and one real Aeronautics propeller."""
    dx, dy, dz = {"east": (1, 0, 0), "north": (0, 0, -1), "south": (0, 0, 1), "down": (0, -1, 0)}[face]
    tile(x, y, z, "create:creative_motor", "create:motor", facing=face, data={"ScrollValue": I(rpm)})
    x, y, z = x+dx, y+dy, z+dz
    ports = ("north", "south") if dy else ("up", "down")
    tile(x, y, z, "simulated:directional_gearshift", facing=ports[0], axis_along_first=bool(dx),
         left_powered=False, right_powered=False)
    for i, port in enumerate(ports):
        sign = 1-2*i
        tile(x, y+(0 if dy else sign), z-(sign if dy else 0), "create:redstone_link",
             facing=port, receiver=True, powered=False,
             data={"FrequencyFirst": stack(KEYS[key+i]), "FrequencyLast": stack("feather"), "Transmitter": B(0)})
    tile(x+dx, y+dy, z+dz, "aeronautics:wooden_propeller", facing=face, reversed=False)


def sock(x, y, z, height=3):
    box(x, y, z, x, y+height-1, z, "dark_oak_fence")
    tile(x, y+height, z, "orange_banner", "banner", rotation=4,
         data={"patterns": L[C]([C(pattern=S("minecraft:stripe_middle"), color=S("white"))])})


def airship(rail_height=3, main_rpm=134, side_rpm=126):
    x, y, z = X, Y, Z
    box(x-4, y, z-2, x+4, y, z+2, c.pine)
    box(x-4, y, z-1, x+4, y, z+1, "oak_planks")
    for side in (-1, 1):
        edge = z+2*side
        box(x-4, y, edge, x+4, y, edge, "stripped_spruce_log", axis="x")
        box(x-3, y+1, edge, x+3, y+1, edge, "dark_oak_fence", west=True, east=True)
        for i in (-3, 3):
            box(x+i, y+2, edge, x+i, y+3, edge, "dark_oak_fence")
        box(x-2, y+rail_height, z+side, x+3, y+rail_height, z+side, "aeronautics:levitite")
        box(x-3, y+rail_height+1, z+side, x+4, y+rail_height+1, z+side, "simulated:white_symmetric_sail", axis="z")
        light(x+4, y+1, edge)
        put(x-4, y+1, edge, "cut_copper")
        sock(x-4, y+2, edge, 1)
        propeller(x+3, y+rail_height, edge, "east", main_rpm, 0)
        # Centre both pairs on the midpoint of the two six-crystal rails.
        propeller(x+(side+1)//2, y+3, z-2*side, "north" if side > 0 else "south", side_rpm*side, 2)
        propeller(x+(3 if side > 0 else -2), y-1, z, "down", 146, 4)
    box(x-3, y+4, z, x+4, y+4, z, "orange_wool")
    box(x-2, y+5, z, x+3, y+5, z, "white_wool")
    box(x+3, y+1, z-1, x+3, y+1, z+1, "stripped_spruce_log")
    tile(x+3, y+1, z, "barrel", data={"Items": L[C]([controller(0)])}, facing="up")
    board(x-2, y+1, z+1, 12, "空手右键放飞", "第 2 格 · 右键", "W S 前后", "A D 左右平移",
          command=f"execute if block {x} {y} {z} minecraft:oak_planks run "
                  f"sable assemble area {x-4} {y-3} {z-4} {x+5} {y+5} {z+4}")
    board(x-2, y+1, z-1, 12, "升降 · 轻点", "空格升  蹲下降", "右键退出遥控", "送铜到绿灯")


def terminal(front, direction):
    """Open landing edge, striped stop line, mooring lights and a covered waiting area."""
    def col(offset):
        return front+direction*offset

    def span(a, b, y, z, h, w, block, **props):
        box(min(col(a), col(b)), y, z, max(col(a), col(b)), y+h-1, z+w-1, block, **props)

    span(0, 10, Y-1, Z-10, 2, 21, c.pine)
    for dz in (-9, -5, 5, 9):
        for offset in (1, 8):
            x, z = col(offset), Z+dz
            box(x, 51, z, x, Y, z, "stripped_spruce_log")
            box(x, 59, z, x, 63, z, "stone_bricks")
        span(0, 9, Y-2, Z+dz, 1, 1, "dark_oak_log", axis="x")
    for dz in range(-10, 11):
        put(front, Y, Z+dz, "yellow_concrete" if dz % 2 else "black_concrete")
    for dz in (-9, 9):
        sock(col(1), Y+4, Z+dz)
        light(col(2), Y+1, Z+dz)
    colour = "lime" if direction < 0 else "orange"
    span(0, 0, Y-1, Z-4, 2, 9, colour+"_concrete")
    for dz in (-5, 5):
        for h in range(-4, 8):
            block = "sea_lantern" if h in (-1, 4) else colour+"_concrete" if h % 3 else "white_concrete"
            put(col(1), Y+h, Z+dz, block)
        span(0, 6, Y, Z+dz, 1, 1, "white_concrete")
        for i in range(5):
            span(i+1, i+1, Y-3-i, Z+dz, 2, 1, "stripped_spruce_log", axis="x")
    # Flush, full-block windbreaks. No protruding posts for a side propeller to catch on.
    for dz in (-9, 9):
        span(-11, 1, Y-1, Z+dz, 2, 1, "stripped_dark_oak_log", axis="x")
        span(-11, 1, Y+1, Z+dz, 2, 1, "light_blue_stained_glass")
        span(-11, 1, Y+3, Z+dz, 1, 1, "waxed_oxidized_cut_copper")
        for offset in (-11, -5, 1):
            box(col(offset), 53, Z+dz, col(offset), Y+2, Z+dz, "stripped_spruce_log")
            put(col(offset), Y+3, Z+dz, "sea_lantern")
    for i in range(-3, 4):
        span(1, 1, Y+6+abs(i)//2, Z+i, 2-abs(i)//2, 1, "sea_lantern" if i == 0 else colour+"_concrete")
    span(1, 1, Y+8, Z-5, 1, 11, "stripped_dark_oak_log", axis="z")
    for dz in (-6, 6):
        for offset in (5, 9):
            box(col(offset), Y+1, Z+dz, col(offset), Y+4, Z+dz, "stripped_spruce_log")
        light(col(6), Y+4, Z+dz, True)
    for i in range(-7, 8):
        span(4, 10, Y+5, Z+i, 1, 1, "white_wool" if i % 2 else "cyan_wool")
    span(9, 9, Y+1, Z-5, 1, 11, "dark_oak_planks")
    for dz in (-5, 5):
        barrel(col(8), Y+1, Z+dz, ("orange_banner", 2), ("white_dye", 2), ("dark_oak_fence", 8))
    put(col(8), Y+1, Z+4, "loom", facing="east")


def ports():
    # A sheltered eastern berth. Leave a clear approach from the west.
    for x in range(17, 57):
        for z in range(70, 98):
            crest = 43 * math.exp(-((x-33)/13)**2-((z-81)/6)**2)
            top = int(51+crest+math.sin(z*0.6+x))
            if top < 62:
                continue
            box(x, 50, z, x, top-1, z, "stone")
            put(x, top, z, c.grass)
    terminal(34, 1)
    terminal(-27, -1)
    # A real receiving circuit. The beacon stays visible from the approach.
    barrel(-27, Y+1, Z)
    tile(-28, Y+1, Z, "comparator", facing="east", powered=False, mode="compare")
    put(-29, Y+1, Z, "redstone_lamp", lit=False)
    board(-28, Y+1, Z-1, 12, "灯塔空港", "铜锭放进木桶", "灯亮即送达", "S 倒飞返航")
    board(37, Y+1, Z, 4, "东港 · HOME", "绿灯在西边", "船上看相对风", "岸上看海风")


def site():
    ports()
    airship()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="An unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Windborne", "灯塔空港", (X+1.5, Y+1, Z+0.5, 72, 17),
          inventory=[controller(1), item(2, MOD+"wind_meter"), item(3, "copper_ingot", 8),
                     item(4, "spyglass"), item(5, "create:wrench")])

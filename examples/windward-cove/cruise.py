"""Build a northbound cargo flight with a 90-degree auxiliary sail. Requires NumPy and nbtlib."""
import argparse
from pathlib import Path

from generate import B, C, I, L, MOD, air, barrel, box, ground, item, light, put, tile, tree
from helm import board
from launch import build
from windborne import KEYS, controller, propeller, sock, stack


X, Y, Z = 34, 84, 124
NORTH, SOUTH = 38, 132


def radio(x, y, z, face, colour, receiver):
    tile(x, y, z, "create:redstone_link", facing=face, receiver=receiver, powered=False,
         data={"FrequencyFirst": stack(colour), "FrequencyLast": stack("feather"),
               "Transmitter": B(not receiver)})


def sail(x, y, z):
    # The same spring return as the Cockpit. A quarter-turn presents the broad
    # face to the sea breeze. On the return leg the cloth lies along the keel.
    put(x+1, y+2, z+3, "lever", face="floor", facing="south", powered=False)
    radio(x+1, y+1, z+4, "south", "orange_wool", False)
    radio(x, y+7, z+2, "up", "orange_wool", True)
    tile(x, y+6, z+3, "create:creative_motor", "create:motor", facing="north", data={"ScrollValue": I(-12)})
    tile(x, y+6, z+2, "simulated:directional_gearshift", facing="up", axis_along_first=False,
         left_powered=False, right_powered=False)
    tile(x, y+6, z+1, "simulated:torsion_spring", facing="north", powered=False, data={"ScrollValue": I(90)})
    tile(x, y+6, z, "create:gearbox", axis="x")
    tile(x, y+7, z, "create:mechanical_bearing", facing="up", data={"ScrollValue": I(2)})
    for dz in range(-2, 3):
        for h in range(2 if abs(dz) == 2 else 3):
            dye = "orange" if h == 2 else "white"
            put(x, y+8+h, z+dz, "simulated:"+dye+"_symmetric_sail", axis="x")


def lateral(x, y, z, side):
    face = "east" if side > 0 else "west"
    tile(x, y, z, "create:creative_motor", "create:motor", facing=face, data={"ScrollValue": I(35*side)})
    tile(x+side, y, z, "simulated:directional_gearshift", facing="up", axis_along_first=True,
         left_powered=False, right_powered=False)
    radio(x+side, y+1, z, "up", KEYS[2], True)
    radio(x+side, y-1, z, "down", KEYS[3], True)
    tile(x+2*side, y, z, "aeronautics:wooden_propeller", facing=face, reversed=False)


def ship(x, y, z):
    # Cockpit hull turned north. Balance the pair of main shafts on the
    # flotation rails and put the ballast at the bow to trim both directions.
    box(x-1, y, z-4, x+1, y, z+4, "oak_planks")
    for side in (-1, 1):
        edge = x+2*side
        box(edge, y, z-4, edge, y, z+4, "stripped_spruce_log", axis="z")
        box(edge, y+1, z-3, edge, y+1, z+3, "dark_oak_fence", north=True, south=True)
        for dz in (-3, 3):
            box(edge, y+2, z+dz, edge, y+3, z+dz, "dark_oak_fence")
        for dz in (0, 1, 3):
            put(x+side, y+3, z+dz, "stripped_spruce_log", axis="x")
        box(x+side, y+4, z-2, x+side, y+4, z+3, "aeronautics:levitite")
        box(x+side, y+5, z-3, x+side, y+5, z+4, "simulated:white_symmetric_sail", axis="x")
        light(edge, y+1, z+4)
        put(edge, y+1, z-4, "cut_copper")
        sock(edge, y+2, z-4, 1)
        propeller(edge, y+4, z+3, "south", 143, 0)
        lateral(edge, y+3, z+(side+1)//2, side)
        propeller(x, y-1, z+(3 if side > 0 else -2), "down", 72, 4)
        put(x+side, y, z-4, "stone")
    box(x, y+4, z-3, x, y+4, z+4, "orange_wool")
    box(x, y+5, z-2, x, y+5, z+3, "white_wool")
    box(x-1, y+1, z+3, x+1, y+1, z+3, "stripped_spruce_log")
    tile(x, y+1, z+3, "barrel", data={"Items": L[C]([controller(0)])}, facing="up")
    put(x+1, y+3, z+3, "redstone_lamp", lit=False)

    # A rightward breeze keys A, a leftward breeze keys D. Neither channel can
    # drive the main engines. The lever above the dial disables this assistance.
    tile(x-1, y+1, z-2, MOD+"wind_dial", facing="south", apparent=False, pulse=True)
    put(x-1, y+2, z-2, "lever", face="floor", facing="south", powered=False)
    radio(x, y+1, z-2, "east", KEYS[2], False)
    radio(x-2, y+1, z-2, "west", KEYS[3], False)
    sail(x, y, z)
    board(x+1, y+1, z-2, 0, "空手右键放飞", "风速计点左表", "转身拉杆开帆", "第二格右键遥控",
          command=f"execute if block {x} {y} {z} minecraft:oak_planks run "
                  f"sable assemble area {x-4} {y-3} {z-4} {x+4} {y+10} {z+5}")
    board(x+2, y+2, z-1, 2, "铜锭送到绿门", "WS 前后 AD 左右", "空格升 Shift 降", "白标后降约4秒")
    board(x-2, y+2, z-1, 14, "侧推补偿已开", "表顶拉杆停用", "空手右键表盘", "切换相对风")
    board(x-1, y+2, z+3, 8, "", "顺风开左拉杆", "过绿标收帆", "逆风用 S 返航")


def port(front, direction):
    colour = "lime" if direction < 0 else "orange"
    for i in range(11):
        z = front+direction*i
        box(X-10, Y-1, z, X+10, Y, z, "spruce_planks")
        if i >= 4:
            box(X-7, Y+5, z, X+7, Y+5, z, "white_wool" if i % 2 else "cyan_wool")
    for dx in range(-10, 11):
        put(X+dx, Y, front, "yellow_concrete" if dx % 2 else "black_concrete")
    box(X-4, Y, front, X+4, Y, front, colour+"_concrete")
    for side in (-1, 1):
        x = X+9*side
        for i in (-11, -5, 1, 9):
            z = front+direction*i
            box(x, 51, z, x, Y, z, "stripped_spruce_log")
            box(x, 60, z, x, 63, z, "stone_bricks")
        for i in range(-11, 2):
            z = front+direction*i
            box(x, Y-1, z, x, Y, z, "dark_oak_log", axis="z")
            box(x, Y+1, z, x, Y+2, z, "light_blue_stained_glass")
            put(x, Y+3, z, "sea_lantern" if i in (-11, -5, 1) else "waxed_oxidized_cut_copper")
        sock(x, Y+4, front+direction)
        x = X+5*side
        for i in (1, 9):
            box(x, 51, front+direction*i, x, Y, front+direction*i, "stripped_spruce_log")
        for h in range(-4, 9):
            block = "sea_lantern" if h in (-1, 4) else colour+"_concrete" if h % 3 else "white_concrete"
            put(x, Y+h, front+direction, block)
        for i in (4, 10):
            box(x, Y+1, front+direction*i, x, Y+4, front+direction*i, "stripped_spruce_log")
        light(x, Y+4, front+direction*6, True)
    box(X-5, Y+8, front+direction, X+5, Y+8, front+direction, "dark_oak_log", axis="x")
    for i in range(-3, 4):
        put(X+i, Y+6+abs(i)//2, front+direction, "sea_lantern" if i == 0 else colour+"_concrete")


def site():
    # Replace only the tall trees under the southern approach with short spruces.
    for x in range(27, 47):
        for z in range(92, 110):
            box(x, max(64, ground(x, z)+2), z, x, 97, z, air)
    for x, z in ((36, 95), (39, 100), (43, 100), (35, 102), (30, 104), (36, 106)):
        put(x, ground(x, z)+1, z, "fern")
        if ground(x, z) <= 73:
            tree(x, z, 78-ground(x, z))
    port(NORTH, -1)
    port(SOUTH, 1)
    barrel(X, Y+1, NORTH)
    tile(X, Y+1, NORTH-1, "comparator", facing="south", powered=False, mode="compare")
    put(X, Y+1, NORTH-2, "redstone_lamp", lit=False)
    board(X+1, Y+1, NORTH-1, 0, "北港 · 交货", "铜锭放进木桶", "灯亮即送达", "收帆倒飞返航")
    board(X, Y+1, SOUTH+3, 8, "南港 · HOME", "北港在绿门", "返航收帆", "右键退出遥控")
    for x in (X-11, X+11):
        for z in (62, 84, 106):
            box(x, 51, z, x, Y-1, z, "stripped_spruce_log")
            put(x, Y, z, "sea_lantern")
            put(x, Y+1, z, "lime_concrete" if z == 62 else "orange_concrete" if z == 106 else "white_concrete")
            sock(x, Y+2, z, 2)
    ship(X, Y, Z)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="An unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Cruise", "顺风货运", (X+0.5, Y+1, Z+1.5, -162, 17),
          inventory=[controller(1), item(2, MOD+"wind_meter"), item(3, "copper_ingot", 8),
                     item(4, "spyglass"), item(5, "create:wrench")])

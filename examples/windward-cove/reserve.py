"""Build the paired wind-powered copper mills at Windward Cove. Requires NumPy and nbtlib."""
import argparse
from pathlib import Path

from generate import B, I, MOD, box, entities, item, light, put, tile
from helm import board
from launch import build
from windborne import sock
from windworks import ascent, crusher


def plaque(x, y, z, facing, *lines):
    board(x, y, z, 0, *lines)
    front = entities[x, y, z]["front_text"]
    tile(x, y, z, "dark_oak_wall_sign", "sign", facing=facing,
         data={"front_text": front, "is_waxed": B(1)})


def mill(x, colour, buffered):
    for side in (-2, 2):
        box(x+side, 72, 49, x+side, 76, 49, "stripped_spruce_log")
        light(x+side, 77, 49)
    box(x-1, 76, 49, x+1, 76, 49, colour+"_wool")
    box(x, 73, 52, x, 73, 54, "waxed_oxidized_cut_copper")
    tile(x, 74, 54, MOD+"wind_power_bearing", facing="south")
    tile(x, 74, 55, "create:radial_chassis", "create:chassis", axis="z",
         sticky_north=True, sticky_south=True, sticky_west=True, sticky_east=True,
         data={"ScrollValue": I(6)})
    for u, v in ((1, 0), (0, 1), (-1, 0), (0, -1)):
        put(x+u, 74+v, 55, "create:sail_frame", facing="south")
        for r in range(2, 6):
            for d in (0, 1):
                dye = colour if r == 5 or r == 3 and d == 1 else "white"
                put(x+r*u-d*v, 74+r*v+d*u, 55, "create:"+dye+"_sail", facing="south")
    if buffered:
        tile(x, 74, 53, MOD+"wind_flywheel", axis="z")
        plaque(x-1, 73, 54, "west", "二 · 储能", "空手右键轴承", "等约三十秒", "沿橙线去关闸")
        plaque(x-1, 73, 53, "west", "右键查储量", "顶上拉杆", "开 · 锁住储能", "关 · 自动接力")
    else:
        tile(x, 74, 53, "create:shaft", "create:simple_kinetic", axis="z")
        plaque(x+1, 73, 54, "east", "一 · 直驱", "空手右键轴承", "回头开二号机", "橙帆有飞轮")
    crusher(x, 74, 53)
    name = "二 · 飞轮" if buffered else "一 · 直驱"
    board(x-1, 72, 48, 8, name, "上桶加粗铜", "下桶收碎铜", "每站六十四枚")
    board(x+1, 72, 48, 8, "停风不停工", "关闸后再看", "哪组还在转", "对比下桶产量")


def gauge():
    # The comparator looks back at the flywheel and drives a 15-segment meter.
    # The lever on the other face inhibits discharge without interrupting charge.
    put(7, 75, 53, "lever", face="floor", facing="south", powered=False)
    put(8, 73, 53, "waxed_oxidized_cut_copper")
    tile(8, 74, 53, "comparator", facing="west", mode="compare", powered=False)
    for lo, hi in ((9, 16), (20, 24)):
        box(lo, 72, 53, hi, 72, 53, "dark_oak_log", axis="x")
    # Dust also lights the lamp next to its support. Offset the display by one
    # so the last lit segment matches the signal, including levels 1 and 15.
    put(9, 73, 53, "waxed_oxidized_cut_copper")
    for x in range(9, 24):
        put(x+1, 73, 53, "redstone_lamp", lit=False)
        put(x, 74, 53, "redstone_wire", west="side", east="side", power=0)
    board(11, 73, 52, 8, "十五格储量灯", "风来自动充能", "半满就能试", "下楼关风闸")


def gate():
    # Start flat over the water. For chassis on an X axle, sticky_east is the +Z face.
    for x in range(-13, 14):
        tile(x, 68, 57, "create:radial_chassis", "create:chassis", axis="x",
             sticky_east=True, data={"ScrollValue": I(12)})
        for i in range(1, 13):
            plank = "stripped_dark_oak_log" if x % 6 == 0 or abs(x) == 13 else "spruce_planks"
            if i == 1 or i == 12:
                plank = "waxed_oxidized_cut_copper"
            if i in (5, 6):
                plank = "white_concrete" if x % 4 < 2 else "yellow_concrete"
            put(x, 68, 57+i, plank)
    box(14, 50, 57, 14, 67, 57, "stone_bricks")
    tile(14, 68, 57, "create:mechanical_bearing", facing="west", data={"ScrollValue": I(0)})
    tile(15, 68, 57, "create:copper_valve_handle", "create:valve_handle", facing="east",
         data={"ScrollValue": I(-90)})


def deck():
    for x in (-12, -7, 0, 7, 14):
        for z in (45, 53):
            box(x, 50, z, x, 70, z, "stripped_spruce_log")
        for step in range(4):
            put(x, 70-step, 54-step, "dark_oak_planks")
    for z in (45, 53):
        box(-12, 70, z, 14, 70, z, "dark_oak_log", axis="x")
    box(-12, 71, 45, 14, 71, 54, "spruce_planks")
    box(-12, 72, 49, 14, 72, 54, "oak_planks")
    for x in (-7, 7):
        for side in (-4, -3, -2, 2, 3, 4):
            put(x+side, 72, 48, "spruce_stairs", facing="south")
    box(-4, 72, 49, -4, 72, 53, "cyan_concrete")
    box(4, 72, 49, 4, 72, 53, "orange_concrete")
    ascent(1, 64, 37, 8, "south")
    box(-12, 73, 49, -12, 73, 54, "dark_oak_fence", north=True, south=True)
    for x in (-12, 14):
        sock(x, 73, 51)
        box(x, 72, 45, x, 73, 45, "stripped_spruce_log")
        light(x, 74, 45)
    box(-11, 72, 45, -1, 72, 45, "dark_oak_fence", west=True, east=True)
    box(3, 72, 45, 13, 72, 45, "dark_oak_fence", west=True, east=True)
    board(0, 73, 54, 8, "双机对照", "下层取产物", "沿橙线关闸", "留意橙帆飞轮")


def steps_to_gate():
    # Players walk under the live meter on the descent to the valve handle.
    box(15, 71, 45, 21, 71, 49, "spruce_planks")
    box(15, 72, 48, 21, 72, 49, "oak_planks")
    box(3, 71, 47, 18, 71, 47, "orange_concrete")
    box(17, 72, 48, 19, 72, 48, "spruce_stairs", facing="south")
    for x in (15, 21):
        box(x, 50, 45, x, 72, 45, "stripped_spruce_log")
        light(x, 73, 45)
    box(16, 72, 45, 20, 72, 45, "dark_oak_fence", west=True, east=True)
    box(21, 72, 46, 21, 72, 47, "dark_oak_fence", north=True, south=True)
    box(21, 73, 48, 21, 73, 49, "dark_oak_fence", north=True, south=True)
    board(19, 72, 47, 4, "风闸 →", "沿楼梯向下", "右键铜轮外圈", "再去看粉碎轮")
    ascent(18, 67, 55, 6)
    box(15, 66, 56, 21, 66, 60, "spruce_planks")
    box(16, 66, 57, 18, 66, 57, "orange_concrete")
    for x in (15, 21):
        box(x, 50, 60, x, 67, 60, "stripped_spruce_log")
        light(x, 68, 60)
    box(16, 67, 60, 20, 67, 60, "dark_oak_fence", west=True, east=True)
    box(21, 67, 56, 21, 67, 59, "dark_oak_fence", north=True, south=True)
    box(15, 67, 56, 15, 67, 58, "stripped_spruce_log")
    board(15, 68, 56, 12, "两机共用风闸", "右键铜轮外圈", "竖起挡风板", "蹲下右键复位")
    board(15, 68, 58, 12, "现在回去看", "去比两边产量", "再试拉杆锁存", "关掉继续供能")
    box(23, 50, 53, 23, 71, 53, "stripped_spruce_log")


def site():
    deck()
    steps_to_gate()
    mill(-7, "cyan", False)
    mill(7, "orange", True)
    gauge()
    gate()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Reserve", "停风不停工", (-3.4, 73, 54.5, 90, 2),
          inventory=[item(1, MOD+"wind_meter"), item(2, "spyglass"), item(3, "create:goggles"),
                     item(4, "raw_copper", 32), item(5, "create:wrench")])

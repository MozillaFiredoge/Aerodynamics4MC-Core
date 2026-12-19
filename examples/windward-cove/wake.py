"""Build a staggered wind farm with a wireless rotor speed display. Requires NumPy and nbtlib."""
import argparse
from pathlib import Path

from generate import B, MOD, box, item, light, put, tile
from helm import board
from launch import build
from reserve import plaque
from windborne import sock, stack
from windworks import ascent, crusher, rotor


# The first line is directly upwind of the second in the saved sea breeze.
MILLS = (
    (-7, 70, "orange", "一 · 前排", 79),
    (0, 54, "cyan", "二 · 正后", 76),
    (19, 54, "lime", "三 · 错列", 73),
)


def link(x, y, z, colour, receiver):
    tile(x, y, z, "create:redstone_link", facing="north" if receiver else "up",
         receiver=receiver, powered=False, data={
             "Transmitter": B(not receiver), "FrequencyFirst": stack(colour+"_wool"),
             "FrequencyLast": stack("raw_copper")})


def instrument(x, z, colour, side):
    # Leave the side facing the walkway free for the player's hand and meter.
    for offset in (side, 2*side):
        put(x+offset, 73, z, "waxed_oxidized_cut_copper")
    tile(x+side, 74, z, "comparator", facing="east" if side < 0 else "west",
         mode="compare", powered=False)
    put(x+2*side, 74, z, colour+"_concrete")
    link(x+2*side, 75, z, colour, False)


def display(y, colour, name):
    # Dust lights the lamp next to its powered support as well as the one below.
    # Offset the first lamp by one so each bar has exactly fifteen levels.
    box(10, y-1, 59, 10, y-1, 75, colour+"_wool")
    box(10, y, 59, 10, y+1, 59, "waxed_oxidized_cut_copper")
    link(10, y+1, 58, colour, True)
    put(10, y, 60, colour+"_concrete")
    plaque(9, y, 60, "west", "", name, "转速 →", "")
    for z in range(60, 75):
        put(10, y, z+1, "redstone_lamp", lit=False)
        put(10, y+1, z, "redstone_wire", north="side", south="side", power=0)
    put(10, y+1, 75, "dark_oak_slab", type="top")


def mill(x, z, colour, name, y):
    # Air can pass through the front guard at hub height. The landing below the
    # collection window is also open to the lower sampling point of the rear mill.
    for side in (-2, 2):
        box(x+side, 73, z-4, x+side, 76, z-4, "stripped_spruce_log")
        put(x+side, 74, z-4, "dark_oak_fence", west=True, east=True)
        light(x+side, 77, z-4)
    box(x-1, 76, z-4, x+1, 76, z-4, colour+"_wool")
    put(x, 73, z, "waxed_oxidized_cut_copper")
    rotor(x, 74, z, colour)
    crusher(x, 74, z)
    box(x-1, 74, z-4, x+1, 74, z-4, "glass_pane", west=True, east=True)
    instrument(x, z, colour, 1 if colour == "lime" else -1)
    display(y, colour, name)
    board(x-1, 72, z-5, 8, name, "上桶放粗铜", "下桶收碎铜", "每站六十四枚")
    board(x+1, 72, z-5, 8, "测风选址", "手持风速计", "蹲下右键轴承", "停机也能测")
    if colour == "cyan":
        plaque(x+1, 73, z, "east", name, "先空手右键", "回头开三号机", "再走橙色栈桥")
    elif colour == "lime":
        plaque(x-1, 73, z, "west", name, "空手右键轴承", "沿橙线去海上", "比较青绿灯条")
    else:
        plaque(x+1, 73, z, "east", name, "开机看青灯", "再点一次停机", "回头看灯变化")


def wharf():
    # The 16-block spacing leaves a clear water channel. Top slabs under the
    # front mill keep its static deck out of the 12-block near-surface wind rays.
    for x in (-4, 4, 15, 23):
        for z in (45, 53):
            box(x, 50, z, x, 70, z, "stripped_spruce_log")
    for z in (45, 53):
        box(-5, 70, z, 24, 70, z, "dark_oak_log", axis="x")
    box(-5, 71, 45, 24, 71, 54, "spruce_planks")
    box(-5, 72, 50, 24, 72, 54, "oak_planks")
    for x in (-11, -3, 4, 8):
        for z in (61, 69):
            box(x, 50, z, x, 70, z, "stripped_spruce_log")
    for z in (61, 69):
        box(-12, 70, z, 9, 70, z, "dark_oak_log", axis="x")
    box(-12, 71, 61, 9, 71, 70, "spruce_slab", type="top")
    box(-12, 72, 66, 9, 72, 70, "oak_planks")
    for x, z, *_ in MILLS:
        for side in (-4, -3, -2, 2, 3, 4):
            put(x+side, 72, z-5, "spruce_stairs", facing="south")
    ascent(1, 64, 37, 8, "south")
    box(-4, 72, 45, -1, 72, 45, "dark_oak_fence", west=True, east=True)
    box(3, 72, 45, 23, 72, 45, "dark_oak_fence", west=True, east=True)
    for x, z in ((-5, 54), (24, 54), (-12, 70)):
        box(x, 73, z-4, x, 73, z, "dark_oak_fence", north=True, south=True)
        sock(x, 74, z-2, 2)
        box(x, 72, z-9, x, 73, z-9, "stripped_spruce_log")
        light(x, 74, z-9)


def walkway():
    # Pass between the two rotor discs. At the narrowest point the sails occupy
    # x <= 7 and x >= 12, and the entire path stays inside the gap.
    box(8, 72, 55, 11, 72, 57, "spruce_planks")
    box(7, 72, 56, 9, 72, 65, "spruce_planks")
    box(7, 73, 56, 7, 73, 60, "dark_oak_fence", north=True, south=True)
    box(8, 71, 54, 9, 71, 61, "dark_oak_log", axis="z")
    box(8, 50, 58, 8, 70, 58, "stripped_spruce_log")
    box(4, 72, 52, 8, 72, 52, "cyan_concrete")
    box(10, 72, 52, 15, 72, 52, "lime_concrete")
    box(9, 72, 52, 9, 72, 57, "orange_concrete")
    box(8, 72, 57, 8, 72, 68, "orange_concrete")
    box(-4, 72, 68, 7, 72, 68, "orange_concrete")
    box(-4, 72, 68, -4, 72, 70, "orange_concrete")
    for z in (59, 76):
        box(10, 50, z, 10, 71, z, "stripped_spruce_log")
    box(10, 72, 76, 10, 81, 76, "stripped_spruce_log")
    box(10, 81, 59, 10, 81, 75, "dark_oak_log", axis="z")
    for z in (59, 76):
        light(10, 82, z)
    board(9, 73, 50, 0, "海风吹向东北", "先开青绿两机", "去海上开橙机", "谁在谁的下风")
    board(7, 73, 65, 8, "先看两排灯", "青绿转速相近", "开一号再看", "哪排灯变短了")
    board(-2, 73, 69, 12, "风吹向北偏东", "后排青色风车", "正好在下风口", "转身比灯条")


def survey_platform():
    # A bare bearing at the proposed site lets the player check the prediction
    # before spending any sails. Keep the white path behind the rotor plane.
    box(-18, 71, 45, -6, 71, 49, "spruce_planks")
    box(-18, 71, 50, -12, 71, 54, "spruce_planks")
    box(-18, 72, 50, -12, 72, 54, "oak_planks")
    for z in (45, 49):
        box(-18, 70, z, -6, 70, z, "dark_oak_log", axis="x")
        box(-9, 50, z, -9, 72, z, "stripped_spruce_log")
        light(-9, 73, z)
    for x in (-18, -12):
        for z in (45, 53):
            box(x, 50, z, x, 70, z, "stripped_spruce_log")
        box(x, 73, 50, x, 73, 54, "dark_oak_fence", north=True, south=True)
    box(-18, 72, 46, -18, 72, 49, "dark_oak_fence", north=True, south=True)
    box(-18, 72, 45, -10, 72, 45, "dark_oak_fence", west=True, east=True)
    box(-12, 72, 49, -10, 72, 49, "dark_oak_fence", west=True, east=True)
    for z in (45, 49):
        box(-8, 72, z, -6, 72, z, "dark_oak_fence", west=True, east=True)
    box(-14, 71, 47, 3, 71, 47, "white_concrete")
    put(-14, 71, 48, "white_concrete")
    box(-16, 72, 49, -13, 72, 49, "spruce_stairs", facing="south")
    box(-14, 72, 50, -14, 72, 54, "white_concrete")
    put(-16, 73, 54, "white_concrete")
    tile(-16, 74, 54, MOD+"wind_power_bearing", facing="south")
    board(3, 73, 50, 0, "三机都转时", "手持风速计", "蹲下右键二号", "沿白路去复测")
    board(-3, 72, 46, 0, "← 白色候选位", "向西十六格", "空轴承也能测", "比较尾流损失")
    plaque(-15, 73, 54, "east", "白 · 候选位", "风速计再测", "蹲下右键轴承", "无需组装风车")


def site():
    wharf()
    walkway()
    for line in MILLS:
        mill(*line)
    survey_platform()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Wake", "错列风场", (3.6, 73, 54.5, 90, 2),
          inventory=[item(1, MOD+"wind_meter"), item(2, "spyglass"), item(3, "create:goggles"),
                     item(4, "raw_copper", 32), item(5, "create:wrench")])

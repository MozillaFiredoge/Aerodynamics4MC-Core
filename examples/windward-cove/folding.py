"""Build the Folding sail flight deck. Requires NumPy and nbtlib."""
import argparse
from pathlib import Path

from generate import I, MOD, box, item, light, put, tile
from helm import board
from launch import build
from windborne import sock


def glider():
    # Leave the western deck clear for the moving cloth. The motor only turns the hinge.
    box(-4, 85, 78, 4, 85, 82, "spruce_planks")
    box(0, 85, 79, 3, 85, 81, "oak_planks")
    for z in (78, 82):
        for x in ((-4, -3, 3) if z == 78 else (0, 1, 2)):
            put(x, 86, z, "dark_oak_fence")
            put(x, 87, z, "aeronautics:levitite")
    box(4, 86, 78, 4, 86, 82, "dark_oak_fence")
    tile(3, 86, 79, "create:creative_motor", "create:motor", facing="west", data={"ScrollValue": I(12)})
    tile(2, 86, 79, "simulated:directional_gearshift", facing="up", axis_along_first=True,
         left_powered=False, right_powered=False)
    put(2, 87, 79, "lever", face="floor", facing="south", powered=False)
    tile(1, 86, 79, "simulated:torsion_spring", facing="west", powered=False, data={"ScrollValue": I(90)})
    tile(0, 86, 79, "create:mechanical_bearing", facing="west", data={"ScrollValue": I(2)})
    for x in range(-4, 0):
        for z in range(79, 83):
            colour = "orange" if z == 82 else "white"
            put(x, 86, z, "simulated:" + colour + "_symmetric_sail", axis="y")
    board(0, 86, 81, 12, "空手右键放飞", "右转拨拉杆", "开 · 竖帆借风", "过绿标收帆",
          command="execute if block 0 85 81 minecraft:oak_planks run sable assemble area -4 85 78 4 87 82")


def course():
    # The fixed two-block scale makes changes in speed visible without a stopwatch.
    for x in (-7, 7):
        box(x, 84, 65, x, 84, 82, "stripped_spruce_log", axis="z")
        for z in (65, 72, 80):
            box(x, 49, z, x, 83, z, "stripped_spruce_log")
            box(x, 60, z, x, 63, z, "stone_bricks")
        for z in range(68, 81, 2):
            put(x, 85, z, "sea_lantern")
            colour = "lime" if z == 72 else "orange" if z == 80 else "white"
            put(x, 86, z, colour + "_concrete")
            if z in (80, 72):
                sock(x, 87, z)
            else:
                light(x, 87, z)
    box(-7, 84, 62, 7, 85, 67, "spruce_planks")
    box(-7, 85, 67, 7, 85, 67, "lime_concrete")
    for x in (-5, 5):
        for z in (63, 66):
            box(x, 49, z, x, 89, z, "stripped_spruce_log")
        light(x, 86, 67)
    for x in range(-6, 7):
        box(x, 90, 62, x, 90, 66, "white_wool" if x % 2 else "cyan_wool")
    board(2, 86, 66, 0, "折帆试飞", "两灯相距两格", "收帆还有惯性", "当心漂移")


def site():
    glider()
    course()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="An unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Folding", "折帆试飞", (2.5, 86, 81.5, 90, 29),
          inventory=[item(1, MOD+"wind_meter"), item(2, "feather", 8), item(3, "spyglass")])

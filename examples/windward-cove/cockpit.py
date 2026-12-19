"""Build the Windward Cove cockpit, crosswind-assist circuit and trimming sail."""
import argparse
from pathlib import Path

from aux_sail import rig
from generate import B, MOD, box, item, put, tile
from helm import board
from launch import build
from windborne import KEYS, X, Y, Z, airship, controller, ports, stack


def cabin(x, y, z):
    # The upper rig raises the centre of mass. Move the same two crystal rails up
    # one block. Keep the main shafts at the height of the flotation rails.
    airship(rail_height=4, main_rpm=143, side_rpm=48)
    for side in (-1, 1):
        for dx in (0, 1, 3):
            put(x+dx, y+3, z+side, "stripped_spruce_log", axis="z")

    # Ballast near the bow keeps the propellers from pitching the laden craft up.
    put(x-2, y, z, "stone")
    put(x-2, y, z+1, "stone")
    put(x+3, y+3, z-1, "redstone_lamp", lit=False)
    board(x-2, y+1, z-1, 12, "空手右键放飞", "转身拉杆借风", "第 2 格遥控", "对天空右键",
          command=f"execute if block {x} {y} {z} minecraft:oak_planks run "
                  f"sable assemble area {x-4} {y-3} {z-4} {x+5} {y+10} {z+4}")
    board(x-1, y+2, z-2, 14, "运铜到绿门", "W S 前后", "A D 左右平移", "空格升 蹲下降")
    board(x-1, y+2, z+2, 10, "侧推补偿已开", "表顶拉杆停用", "空手右键表盘", "切换相对风")
    board(x+3, y+2, z+1, 4, "先放飞再开帆", "拨左边拉杆", "开 · 借风西行", "关 · 回正返航")


def assist(x, y, z):
    # A westbound pilot's right is north. When air travels north, the north
    # transmitter keys the same channel as A (port thrust). The other keys D.
    tile(x, y, z, MOD+"wind_dial", facing="east", apparent=False, pulse=True)
    put(x, y+1, z, "lever", face="floor", facing="east", powered=False)
    for side, face, key in ((-1, "north", 2), (1, "south", 3)):
        tile(x, y, z+side, "create:redstone_link", facing=face, powered=False, receiver=False,
             data={"Transmitter": B(1), "FrequencyFirst": stack(KEYS[key]), "FrequencyLast": stack("feather")})


def shore_dial(x, y, z):
    # This stationary copy drives lamps directly. It shares no wireless channels with the ship.
    box(x, y, z-2, x, y, z+2, "waxed_oxidized_cut_copper")
    tile(x, y+1, z, MOD+"wind_dial", facing="east", apparent=False, pulse=False)
    for side in (-1, 1):
        put(x, y+1, z+side, "redstone_lamp", lit=False)
    board(x, y+1, z+2, 12, "岸上看海风", "风往哪边吹", "哪侧灯就亮", "船上接了侧桨")
    board(x, y+1, z-2, 12, "试试脉冲", "空手蹲下右键", "风越强", "灯亮得越久")


def site():
    ports()
    cabin(X, Y, Z)
    assist(X-2, Y+1, Z+1)
    rig(X, Y, Z)
    shore_dial(-34, Y+1, Z)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="An unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Cockpit", "借风驾驶舱", (X+1.5, Y+1, Z+0.5, 108, 17),
          inventory=[controller(1), item(2, MOD+"wind_meter"), item(3, "copper_ingot", 8),
                     item(4, "spyglass"), item(5, "create:wrench")])

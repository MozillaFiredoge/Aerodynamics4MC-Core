"""Build the NeoForge 1.21.1 sail-trimming and cargo voyage. Requires numpy and nbtlib."""
import argparse
import json
from pathlib import Path

import generate as c
from generate import B, C, I, L, MOD, S, barrel, box, flag, light, put, tile
from launch import build


def board(x, y, z, rotation, *lines, command=None):
    messages = []
    for i, text in enumerate(lines):
        line = {"text": text, "color": "gold" if not i else "white"}
        if i == 0 and command:
            line["clickEvent"] = {"action": "run_command", "value": "/" + command}
        messages.append(S(json.dumps(line, ensure_ascii=False)))
    face = C(messages=L[S](messages), color=S("white"), has_glowing_text=B(1))
    tile(x, y, z, "dark_oak_sign", "sign", data={"front_text": face, "is_waxed": B(1)}, rotation=rotation)


def boat():
    # The mast is a real bearing driven by a 45-degree valve through a vertical gearbox.
    box(-15, 63, 33, -9, 64, 39, c.pine)
    box(-14, 64, 34, -10, 64, 38, "oak_planks")
    for x in (-15, -9):
        for z in (33, 39):
            put(x, 64, z, "stripped_spruce_log")
    tile(-12, 65, 36, "create:gearbox", axis="x")
    tile(-12, 65, 37, "create:copper_valve_handle", "create:valve_handle", facing="south",
         data={"ScrollValue": I(45)})
    tile(-12, 66, 36, "create:mechanical_bearing", facing="up", data={"ScrollValue": I(2)})
    for y in range(67, 70):
        for z in range(34, 39):
            colour = "red" if y == 69 else "white"
            put(-12, y, z, "simulated:" + colour + "_symmetric_sail", axis="x")
    tile(-15, 65, 33, MOD + "wind_vane", facing="west")
    flag(-9, 65, 33, 1)
    barrel(-14, 65, 38, ("copper_ingot", 8))
    board(-15, 65, 38, 0, "货物 →", "取走八枚铜锭", "送到绿旗码头", "灯亮即送达")
    board(-10, 65, 36, 0, "右键铜阀轮", "两次 · 迎风", "再两次 · 侧帆", "蹲下反转")


def departure():
    # Replace the two old course buoys, leaving the whole northbound fairway open.
    for x, z in [(-13, 34), (-8, 43)]:
        for y in range(62, 71):
            put(x, y, z, c.water if y == 62 else c.air)
    box(-7, 63, 33, -3, 63, 40, c.pine)
    box(-7, 64, 36, -5, 64, 40, c.pine)
    box(-7, 63, 37, -7, 64, 39, "stripped_spruce_log")
    for z in (33, 40):
        box(-7, 51, z, -7, 64, z, c.wood)
        light(-7, 65, z)
    board(-7, 65, 38, 4, "右键 · 解缆", "转身取铜锭", "空手点铜轮两次", "驶向绿旗",
          command="sable assemble area -15 63 33 -9 69 39")
    board(-7, 65, 37, 4, "掌风 / HELM", "空手点铜阀轮", "船头到黄线", "再点两次靠岸")


def receiving():
    # The bow meets the north fender. A broadside sail can then catch the fixed cross-jet.
    box(-19, 61, 15, -3, 63, 15, "spruce_log", axis="x")
    box(-4, 61, 16, -1, 63, 24, c.pine)
    box(-17, 63, 15, -6, 63, 15, "yellow_concrete")
    for x in (-18, -5):
        put(x, 63, 15, "yellow_concrete")
        flag(x, 64, 15, 4)
        light(x-1, 64, 15)
    for z in (16, 23):
        box(-4, 57, z, -4, 65, z, "stripped_spruce_log")
        box(-4, 66, z, -4, 67, z, "dark_oak_fence")
        tile(-4, 68, z, "lime_banner", "banner", rotation=4)
    box(-20, 63, 16, -19, 63, 22, c.pine)
    for z in range(17, 22):
        box(-20, 64, z, -19, 65, z, "polished_andesite")
        tile(-20, 66, z, "create:creative_motor", "create:motor", facing="east", data={"ScrollValue": I(256)})
        tile(-19, 66, z, "create:encased_fan", facing="east")
    # Vanilla barrel, comparator and lamp. Only the launch sign runs a command.
    barrel(-4, 64, 19)
    tile(-3, 64, 19, "comparator", facing="west", powered=False, mode="compare")
    put(-2, 64, 19, "redstone_lamp", lit=False)
    put(-4, 64, 18, "stripped_spruce_log")
    board(-4, 65, 18, 4, "收货桶", "放入八枚铜锭", "灯亮即送达", "DELIVERY")
    board(-4, 64, 21, 4, "靠泊", "帆转到侧面", "让鼓风机推船", "靠近绿旗")


def site():
    departure()
    boat()
    receiving()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="An unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Helm", "掌风运铜", (-10.0, 65, 38.5, -90, 13))

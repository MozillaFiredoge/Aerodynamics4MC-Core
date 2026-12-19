"""Build the Windward Cove ship-to-ship wind workshop for NeoForge 1.21.1."""
import argparse
from pathlib import Path

import generate as c
from generate import I, MOD, barrel, box, light, put, tile
from helm import board
from launch import build, panel, raft


def deck(x, z):
    box(x-3, 63, z-3, x+3, 64, z+3, c.pine)
    box(x-2, 64, z-2, x+2, 64, z+2, "oak_planks")
    for dx in (-3, 3):
        for dz in (-3, 3):
            put(x+dx, 64, z+dz, "stripped_spruce_log")


def courier(x, z, colour, dx, dz):
    # A clear block above the probe lets the same jet hit the top row of sail behind it.
    box(x-1-dx, 63, z-1-dz, x+1+dx, 63, z+1+dz, "oak_planks")
    sail = "simulated:" + colour + "_symmetric_sail"
    axis = "x" if dx else "z"
    for i in (-1, 1):
        a, b = x+dz*i, z+dx*i
        put(a, 64, b, "simulated:white_symmetric_sail", axis=axis)
        put(a, 65, b, "redstone_lamp", lit=False)
        put(a, 66, b, sail, axis=axis)
    put(x, 64, z, "stripped_spruce_log")
    put(x+dx, 65, z+dz, sail, axis=axis)
    put(x+dx, 66, z+dz, sail, axis=axis)
    tile(x, 65, z, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    return f"sable assemble area {x-1-dx} 63 {z-1-dz} {x+1+dx} 66 {z+1+dz}"


def gate(x, z, colour, dx, dz):
    for i in range(-2, 3):
        a, b = x+dz*i, z+dx*i
        box(a, 59, b, a, 63, b, "stripped_spruce_log")
        if abs(i) == 2:
            box(a, 64, b, a, 66, b, "dark_oak_fence")
            tile(a, 67, b, colour + "_banner", "banner", rotation=4 if dx else 8)
        else:
            put(a, 63, b, colour + "_concrete")


def turntable():
    deck(-18, 32)
    tile(-18, 65, 32, "create:gearbox", axis="x")
    tile(-18, 65, 33, "create:copper_valve_handle", "create:valve_handle", facing="south",
         data={"ScrollValue": I(90)})
    # Each 90-degree stop should return an editable fan with its new facing.
    tile(-18, 66, 32, "create:mechanical_bearing", facing="up", data={"ScrollValue": I(0)})
    tile(-18, 67, 32, MOD + "fan", facing="east", enabled=True, redstone_controlled=False)
    for i in (1, 2, 3):
        put(-18+i, 64, 32, "red_concrete")
        put(-18, 64, 32+i, "cyan_concrete")
    # Execute all three releases from one sign. The last command takes the sign with it.
    panel(-17, 34, False, ["右键 · 放三船", "空手点左侧铜轮", "红帆 → 青帆", "蹲下再点转回"],
          courier(-11, 32, "red", 1, 0), courier(-18, 39, "cyan", 0, 1),
          "sable assemble area -21 63 29 -15 67 35", y=65, rotation=4)
    # Short fenders keep the floating workshop lined up as the daytime breeze develops.
    for x, z in [(-20, 28), (-16, 28), (-20, 36), (-16, 36), (-22, 32), (-14, 32),
                 (-12, 30), (-10, 30), (-12, 34), (-10, 34), (-20, 40), (-16, 40), (-18, 36)]:
        box(x, 57, z, x, 63, z, "stripped_spruce_log")
    gate(-5, 32, "red", 1, 0)
    gate(-18, 45, "cyan", 0, 1)


def tug():
    deck(-18, 21)
    for z in (20, 21, 22):
        tile(-16, 65, z, "create:creative_motor", "create:motor", facing="east", data={"ScrollValue": I(192)})
        tile(-15, 65, z, "create:encased_fan", facing="east")
    panel(-16, 26, True, ["右键 · 放双船", "鼓风机 192 RPM", "黄帆向前", "风机船后退"],
          raft(-10, 21, "yellow", "x"), "sable assemble area -21 63 18 -15 65 24")
    gate(-5, 21, "yellow", 1, 0)


def site():
    for x, z in [(-13, 34), (-8, 43)]:
        for y in range(62, 71):
            put(x, y, z, c.water if y == 62 else c.air)
    # Dredge the towing lane to give the moving fan barge room to recoil.
    box(-34, 57, 16, -5, 62, 25, c.water)
    box(-23, 63, 26, -3, 63, 27, c.pine)
    for x in (-23, -20, -13, -7):
        box(x, 54, 26, x, 64, 26, c.wood)
        light(x, 65, 26)
    board(-18, 64, 27, 0, "二号泊位", "鼓风机拖船", "跳上栈桥", "右键放双船 →")
    barrel(-21, 64, 27, (MOD + "fan", 8), (MOD + "wind_turbine_probe", 8), ("redstone_lamp", 8),
           ("create:encased_fan", 8), ("create:creative_motor", 8), ("simulated:white_symmetric_sail", 32))
    turntable()
    tug()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Tug", "接风船坞", (-20.25, 65, 34.5, -90, 17), sea_breeze=False)

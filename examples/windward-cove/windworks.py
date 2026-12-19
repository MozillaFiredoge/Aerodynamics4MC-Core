"""Build three survival windmills and copper crushing lines. Requires NumPy and nbtlib."""
import argparse
import math
from pathlib import Path

import generate as c

from generate import B, I, MOD, air, barrel, box, entities, item, light, put, tile
from helm import board
from launch import build
from windborne import sock, stack


MILLS = (
    (0, 74, 54, "cyan", "一 · 海岸"),
    (24, 92, 47, "orange", "二 · 山脊"),
    (-24, 76, 43, "lime", "三 · 避风谷"),
)


def rotor(x, y, z, colour):
    # Four glued faces on the hub keep all four blades in the rotor plane.
    tile(x, y, z, MOD+"wind_power_bearing", facing="south")
    tile(x, y, z+1, "create:radial_chassis", "create:chassis", axis="z",
         sticky_north=True, sticky_south=True, sticky_west=True, sticky_east=True,
         data={"ScrollValue": I(8)})
    for u, v in ((1, 0), (0, 1), (-1, 0), (0, -1)):
        put(x+u, y+v, z+1, "create:sail_frame", facing="south")
        for r in range(2, 8):
            for d in (0, 1):
                dye = colour if r == 7 or r == 3 and d == 1 else "white"
                put(x+r*u-d*v, y+r*v+d*u, z+1, "create:"+dye+"_sail", facing="south")


def crusher(x, y, z):
    # The two side cogs spin together. Reverse only the eastern output so the
    # centre of the wheel pair pulls ore down. The glass guards keep players out.
    for dx in (-1, 0, 1):
        tile(x+dx, y, z-1, "create:cogwheel", "create:simple_kinetic", axis="z")
    tile(x-1, y, z-2, "create:speedometer", facing="west", axis_along_first=False)
    tile(x+1, y, z-2, "create:gearbox", axis="y")
    for dx in (-1, 1):
        tile(x+dx, y, z-3, "create:crushing_wheel", axis="z")
    barrel(x, y+2, z-3, ("raw_copper", 64))
    # A single-item batch skips most of the processing time in Create 6.0.10.
    # Two at a time makes ore throughput respond to actual shaft speed.
    tile(x, y+1, z-3, "create:smart_chute", powered=False,
         data={"Filter": stack("raw_copper"), "FilterAmount": I(2), "UpTo": B(0)})
    tile(x, y, z-3, "create:crushing_wheel_controller", facing="down", valid=False)
    tile(x, y-1, z-3, "create:chute", facing="down", shape="window")
    tile(x, y-2, z-3, "barrel", facing="north")
    box(x-1, y-1, z-4, x+1, y+1, z-4, "glass")
    # Leave the front of the receiving barrel and the chute accessible from below.
    box(x, y-2, z-4, x, y-1, z-4, air)


def headlands():
    # Use put when grading over the old navigation marks. It also removes their banner data.
    trees = {(-39, 50): 9, (-36, 54): 6, (-42, 53): 7, (-38, 46): 8,
             (-12, 54): 6, (-13, 58): 5, (32, 42): 8, (33, 39): 6, (28, 48): 6}
    for cx, cz, rx, rz, height in ((24, 41, 17, 12, 85), (-38, 50, 8, 10, 88), (-12, 54, 5, 8, 84)):
        for x in range(cx-rx, cx+rx+1):
            for z in range(cz-rz, cz+rz+1):
                distance = ((x-cx)/rx)**2 + ((z-cz)/rz)**2
                if distance > 1:
                    continue
                roughness = math.sin(x*0.8+z*0.6) + 0.5*math.cos(z*0.8-x)
                top = int(height - (height-57)*distance + roughness)
                rock = "andesite" if roughness > 0.8 else "stone"
                for y in range(49, top):
                    put(x, y, z, rock)
                put(x, top, z, "grass_block" if top > 62 else "gravel")
                c.height[z+c.HALF, x+c.HALF] = top
                if top > 63 and (13*x+7*z) % 10 < 3:
                    put(x, top+1, z, "fern" if (x+z) % 3 else "short_grass")
    for (x, z), h in trees.items():
        c.tree(x, z, h)
    for x, z in ((-18, 52), (-1, 56), (-24, 43)):
        for y in range(63, 68):
            put(x, y, z, air)


def floodgate():
    # The horizontal axle carries one sticky chassis for each column of the gate.
    # With the windbreak upright it is just two blocks upwind of the sail plane.
    for x in range(-29, -18):
        tile(x, 71, 46, "create:radial_chassis", "create:chassis", axis="x",
             sticky_north=True, data={"ScrollValue": I(10)})
        for y in range(72, 81):
            block = "spruce_planks"
            if x in (-29, -24, -19):
                block = "stripped_dark_oak_log"
            if y in (72, 80):
                block = "waxed_oxidized_cut_copper"
            if y in (76, 77):
                block = "white_concrete" if x % 4 < 2 else "lime_concrete"
            put(x, y, 46, block)
    box(-18, 50, 46, -18, 70, 46, "stone_bricks")
    tile(-18, 71, 46, "create:mechanical_bearing", facing="west", data={"ScrollValue": I(0)})
    tile(-17, 71, 46, "create:copper_valve_handle", "create:valve_handle", facing="east",
         data={"ScrollValue": I(90)})


def station(x, y, z, colour, name):
    for dx in (-4, 4):
        for dz in (-8, -1):
            box(x+dx, 49, z+dz, x+dx, y-3, z+dz, "stripped_spruce_log")
        for step in range(4):
            put(x+dx, y-4-step, z-1-step, "dark_oak_planks")
    for dz in (-8, -1):
        box(x-4, y-4, z+dz, x+4, y-4, z+dz, "dark_oak_log", axis="x")
    box(x-5, y-3, z-9, x+5, y-3, z, "spruce_planks")
    box(x-5, y-2, z-4, x+5, y-2, z, "oak_planks")
    for dx in (-5, 5):
        box(x+dx, y-1, z-4, x+dx, y-1, z, "dark_oak_fence", north=True, south=True)
        sock(x+dx, y, z-2, 2)
    for dx in (-4, -3, -2, 2, 3, 4):
        put(x+dx, y-2, z-5, "spruce_stairs", facing="south")
    for dx in (-2, 2):
        box(x+dx, y-1, z-4, x+dx, y+2, z-4, "stripped_spruce_log")
        light(x+dx, y+3, z-4)
        put(x+dx, y-2, z-4, colour+"_concrete")
    box(x-1, y+2, z-4, x+1, y+2, z-4, colour+"_wool")
    put(x, y-1, z, "waxed_oxidized_cut_copper")
    rotor(x, y, z, colour)
    crusher(x, y, z)
    board(x+1, y-1, z, 12, name, "空手右键轴承", "用风速计查看", "楼下取产物")
    front = entities[x+1, y-1, z]["front_text"]
    tile(x+1, y-1, z, "dark_oak_wall_sign", "sign", facing="east",
         data={"front_text": front, "is_waxed": B(1)})
    board(x-1, y-2, z-5, 8, name, "上桶放粗铜", "下桶收产物", "每站六十四枚")
    board(x+1, y-2, z-5, 8, "从左边上楼", "走到叶片背面", "空手右键轴承", "再点一次停转")


def span(x1, z1, x2, z2, y, colour):
    """Three-wide boardwalk on trestles, with the middle plank marking the route."""
    box(x1, y, z1, x2, y, z2, "spruce_planks")
    along_x = z2-z1 == 2
    if along_x:
        box(x1, y, z1+1, x2, y, z1+1, colour+"_concrete")
    else:
        box(x1+1, y, z1, x1+1, y, z2, colour+"_concrete")
    for side in (-1, 1):
        for i in range((x2-x1 if along_x else z2-z1)+1):
            x = x1+i if along_x else x1+1+side*2
            z = z1+1+side*2 if along_x else z1+i
            put(x, y, z, "dark_oak_planks")
            if i % 6 == 3:
                box(x, 53, z, x, y+1, z, "stripped_spruce_log")
                light(x, y+2, z)
            else:
                put(x, y+1, z, "dark_oak_fence", west=along_x, east=along_x,
                    north=not along_x, south=not along_x)


def ascent(x, y, z, count, face="north"):
    east = face == "east"
    for step in range(count):
        for side in range(-2, 3):
            px, pz = (x+step, z+side) if east else (x+side, z+step if face == "south" else z-step)
            h = y+step
            put(px, h-1, pz, "dark_oak_planks")
            if abs(side) < 2:
                put(px, h, pz, "spruce_stairs", facing=face)
            else:
                if step % 5 == 1:
                    box(px, 52, pz, px, h-1, pz, "stripped_spruce_log")
                put(px, h, pz, "stripped_dark_oak_log")
                put(px, h+1, pz, "dark_oak_fence")


def paths():
    # Orange ascent to the ridge. The second flight passes below the blade tips.
    ascent(6, 72, 47, 10, "east")
    box(16, 81, 46, 18, 81, 48, "orange_concrete")
    ascent(17, 82, 45, 8)
    box(16, 89, 35, 18, 89, 37, "orange_concrete")
    box(19, 89, 35, 21, 89, 37, "spruce_planks")
    box(19, 89, 36, 20, 89, 36, "orange_concrete")
    for x, z, y in ((16, 48, 81), (18, 48, 81), (16, 35, 89), (21, 35, 89)):
        box(x, 52, z, x, y, z, "stripped_spruce_log")
        light(x, y+1, z)

    # Lime walkway descends to the handle before climbing past the end of the gate.
    span(-12, 46, -6, 48, 71, "lime")
    box(-17, 70, 45, -13, 70, 48, "spruce_planks")
    box(-13, 71, 46, -13, 71, 48, "spruce_stairs", facing="east")
    box(-16, 70, 47, -14, 70, 47, "lime_concrete")
    box(-17, 52, 47, -17, 70, 47, "stripped_spruce_log")
    light(-17, 71, 47)
    board(-17, 71, 45, 12, "三号风闸", "先开谷底风车", "右键铜轮外圈", "蹲下右键关闸")
    ascent(-14, 71, 44, 3)
    box(-18, 73, 35, -14, 73, 41, "spruce_planks")
    box(-15, 73, 36, -15, 73, 41, "lime_concrete")
    box(-19, 73, 36, -16, 73, 36, "lime_concrete")
    for x in (-14, -18):
        for z in (35, 41):
            box(x, 52, z, x, 73, z, "stripped_spruce_log")
            light(x, 74, z)

    # Walk down to the old pier, leaving the display boat and its mast in view.
    ascent(1, 64, 37, 8, "south")


def lookout():
    # Pass the eastern blade tips on the outside of the rotor disc. Keep the
    # crossing low over the water so the coast mill still has a clear fetch.
    for dx in range(5, 13):
        put(dx, 72, 51, "cyan_concrete")
        put(dx, 72, 50, "spruce_planks")
        if dx > 5:
            put(dx, 72, 52, "spruce_planks")
    put(5, 73, 51, air)
    for dx in (7, 12):
        box(dx, 51, 50, dx, 72, 50, "stripped_spruce_log")
        light(dx, 73, 50)
    board(5, 73, 50, 4, "海上观景台", "沿青色栈桥", "登梯看风车", "带上望远镜")
    ascent(11, 65, 60, 8)
    span(10, 61, 12, 87, 64, "cyan")
    box(10, 64, 88, 12, 64, 91, "spruce_planks")
    box(11, 64, 88, 11, 64, 90, "cyan_concrete")
    put(10, 64, 90, "cyan_concrete")
    span(0, 89, 9, 91, 64, "cyan")
    box(-6, 64, 88, -1, 64, 92, "spruce_planks")
    board(-2, 65, 89, 12, "观景台", "沿梯子向上", "北望三台风车", "第三格望远镜")
    for x in (-7, -1):
        for z in (87, 92):
            box(x, 49, z, x, 84, z, "stripped_spruce_log")
            light(x, 85, z)
            for t in (0, 1, 2):
                put(x+(t+1 if x == -7 else -t-1), 81+t, z, "dark_oak_log", axis="x")
    box(-7, 84, 87, -1, 84, 92, "spruce_planks")
    for x in (-7, -1):
        box(x, 85, 88, x, 85, 91, "dark_oak_fence", north=True, south=True)
    box(-6, 85, 87, -2, 85, 87, "dark_oak_slab", type="bottom")
    box(-6, 85, 92, -2, 85, 92, "dark_oak_fence", west=True, east=True)
    box(-4, 65, 89, -4, 84, 89, "stripped_spruce_log")
    box(-4, 65, 90, -4, 84, 90, "ladder", facing="south")

    # Seen facing north from the output barrel.
    board(-4, 72, 45, 0, "← 绿色栈桥", "三号 · 谷地", "风车为何停转", "试试铜阀轮")
    board(4, 72, 45, 0, "橙色楼梯 →", "二号 · 山脊", "青色栈桥 →", "海上观景台")


def site():
    headlands()
    floodgate()
    for x, y, z, colour, name in MILLS:
        station(x, y, z, colour, name)
    paths()
    lookout()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Unused directory. The zip is written next to it.")
    build(parser.parse_args().output, site, "Windworks", "山海风场", (3.6, 73, 54.5, 90, 2),
          inventory=[item(1, MOD+"wind_meter"), item(2, "spyglass"), item(3, "create:goggles"),
                     item(4, "raw_copper", 32), item(5, "create:wrench")])

"""Build two optional Phase 1 survival saves. Run once per site with numpy and nbtlib."""

import argparse
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

import generate as c
from generate import MOD, B, C, I, L, S, barrel, box, flag, item, light, n, put, tile


def sign(x, y, z, side, *lines):
    messages = L[S](
        [
            S(json.dumps({"text": line, "color": "gold" if i == 0 else "white"}, ensure_ascii=False))
            for i, line in enumerate(lines)
        ]
    )
    face = C(messages=messages, color=S("white"), has_glowing_text=B(1))
    tile(x, y, z, "dark_oak_wall_sign", "sign", data={"front_text": face, "is_waxed": B(1)}, facing=side)


def clear(x1, y1, z1, x2, z2):
    box(x1, y1, z1, x2, 127, z2, c.air)
    for x, y, z in list(c.entities):
        if x1 <= x <= x2 and z1 <= z <= z2 and y >= y1:
            c.entities.pop((x, y, z))


def tower(x, height):
    z = 23
    tile(x, 65, z, "campfire", lit=True, facing="south", signal_fire=False, waterlogged=False)
    for y in range(66, 66 + height):
        for dx in (-1, 1):
            for dz in (-1, 0, 1):
                skin = "cut_copper" if y in (66, 65 + height) else "bricks"
                put(x + dx, y, z + dz, skin if dz else "glass")
        put(x, y, z - 1, "bricks")
        if y > 66:
            put(x, y, z + 1, "glass")
    for dx in (-1, 1):
        box(x + dx, 65, z - 1, x + dx, 65, z + 1, "polished_deepslate")
    put(x, 65, z - 1, "bricks")
    tile(x, 65, z + 1, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    put(x, 65, z + 2, "redstone_lamp", lit=False)
    if height > 6:
        tile(
            x,
            67,
            z + 1,
            "dropper",
            data={"Items": L[C]([item(0, "copper_ingot", 64)])},
            facing="down",
            triggered=False,
        )
        put(x, 67, z + 2, "stone_button", face="wall", facing="south", powered=False)
    sign(
        x - 1,
        67,
        z + 2,
        "south",
        f"{height} 格烟道",
        "右键探针顶面",
        "读进气口风速",
        "按按钮送铜锭" if height > 6 else "比较两座塔",
    )


def receiver(x, y, z):
    # The fan only reaches the open rim. The vertical lift comes from heat.
    tile(x - 2, y, z, MOD + "fan", facing="east", enabled=True, redstone_controlled=False)
    put(x - 2, y - 1, z, "cut_copper")
    box(x + 3, y, z, x + 3, y + 1, z, "glass")
    box(x + 2, y, z - 1, x + 2, y + 1, z - 1, "glass")
    box(x + 2, y, z + 1, x + 2, y + 1, z + 1, "glass")
    tile(x + 2, y - 1, z, "hopper", facing="down", enabled=True)
    tile(x + 2, y - 2, z, "barrel", facing="south", open=False)
    put(x + 3, y - 1, z, "glass")
    box(x + 2, y - 3, z - 1, x + 5, y - 3, z + 2, c.pine)
    for a in range(x + 2, x + 6):
        c.railing(a, y - 2, z - 1, "x")
        if a != x + 4:
            c.railing(a, y - 2, z + 2, "x")
    for b in (z, z + 1):
        c.railing(x + 5, y - 2, b, "z")
    # A strongly powered block conducts the comparator output through
    # the deck. The lamp can be seen from the inlet and the ladder.
    tile(x + 2, y - 2, z + 1, "comparator", facing="north", mode="compare", powered=False)
    put(x + 2, y - 2, z + 2, "cut_copper")
    put(x + 2, y - 3, z + 2, "redstone_lamp", lit=False)
    box(x + 4, 65, z + 2, x + 4, y - 3, z + 2, c.wood)
    for h in range(65, y - 2):
        put(x + 4, h, z + 3, "ladder", facing="south")
    sign(x + 3, 67, z + 2, "west", "到 货 灯", "等约十秒", "灯亮上楼取货", "取完熄灭")


def stacks():
    # The fire is below the side inlet. A clear vertical bore and open rim
    # are intentional. Only the horizontal unloading chute has a fan.
    clear(21, 65, 16, 45, 36)
    box(21, 64, 16, 45, 64, 36, c.pine)
    for x in (21, 33, 45):
        for z in (16, 26, 36):
            box(x, 49, z, x, 64, z, c.wood)
            if z != 26:
                light(x, 65, z)
    for z in (16, 36):
        for x in range(21, 46):
            if x not in (21, 33, 45):
                c.railing(x, 65, z, "x")
    for x in (21, 45):
        for z in range(17, 36):
            if z in (25, 26, 27) and x == 21:
                continue
            c.railing(x, 65, z, "z")
        flag(x, 66, 20, 4)
    for x in range(5, 22, 4):
        box(x, 50, 26, x, 63, 26, c.wood)
    box(3, 64, 25, 21, 64, 27, c.pine)
    for x, height in [(28, 3), (37, 12)]:
        box(x - 2, 64, 20, x + 2, 64, 26, "stone_bricks")
        box(x, 64, 27, x, 64, 31, "cut_copper")
        tower(x, height)
    receiver(37, 78, 23)
    for x in (32, 33):
        box(x, 65, 23, x, 67, 23, c.dark)
        light(x, 68, 23)
    sign(32, 67, 24, "south", "双 塔 试 验", "同样的火", "哪座抽得快", "塔顶亮灯取货")
    sign(33, 67, 24, "south", "关 闭 进 气", "封住按钮下方", "观察灯和铜锭", "拆掉再测一次")
    barrel(32, 65, 24, ("bricks", 32), ("glass", 32), ("campfire", 4), (MOD + "wind_turbine_probe", 2))
    barrel(33, 65, 24, ("copper_ingot", 32), ("ladder", 24), ("bricks", 64), ("glass", 32))
    return (32.5, 65, 35.25), (180, -21), [("bricks", 8), ("stone_pickaxe", 1), ("glass", 12), ("copper_ingot", 8)]


def ridge():
    # Keep the measured hill and coastal plain. A roof and two walls give
    # a protected reference within a short walk of the exposed mast.
    x, z = 26, -82
    y = max(c.ground(a, b) for a in range(x - 8, x + 9) for b in range(z - 6, z + 7)) + 2
    clear(x - 8, y - 1, z - 6, x + 8, z + 6)
    box(x - 8, y - 1, z - 6, x + 8, y - 1, z + 6, c.pine)
    for a in [x - 8, x, x + 8]:
        for b in [z - 6, z, z + 6]:
            box(a, c.ground(a, b) - 1, b, a, y - 1, b, c.wood)
    for a in range(x - 8, x + 9):
        c.railing(a, y, z + 6, "x")
        c.railing(a, y, z - 6, "x")
    for b in range(z - 5, z + 6):
        if b != z:
            c.railing(x - 8, y, b, "z")
        c.railing(x + 8, y, b, "z")
    for a in (x - 6, x - 1):
        flag(a, y, z + 4, 4 if a == x - 6 else 3)
    put(x - 4, y, z + 2, "stone_bricks")
    tile(x - 4, y + 1, z + 2, MOD + "wind_vane", facing="east")
    tile(x - 2, y, z + 3, "campfire", lit=True, signal_fire=False)
    box(x + 2, y, z - 4, x + 7, y + 3, z + 2, c.dark)
    box(x + 3, y, z - 3, x + 6, y + 2, z + 1, c.air)
    box(x + 1, y + 3, z - 5, x + 8, y + 3, z + 3, "oxidized_cut_copper")
    box(x + 2, y, z - 2, x + 2, y + 1, z - 2, c.air)
    for a in (x + 3, x + 4, x + 5):
        put(a, y + 1, z + 2, "glass")
    light(x + 6, y + 2, z, hanging=True)
    box(x, y, z + 1, x, y + 2, z + 1, c.wood)
    sign(x, y + 1, z, "north", "山 脊 观 测", "先到红旗旁", "再进左边木屋", "对空测两次风")
    light(x, y + 3, z + 1)
    barrel(x + 1, y, z + 1, ("red_bed", 1), ("spyglass", 1), ("ladder", 64))
    for h in range(c.ground(x - 9, z) + 1, y):
        put(x - 8, h, z, c.wood)
        put(x - 9, h, z, "ladder", facing="west")
    return (x + 0.5, y, z - 3.5), (16, -4), [("red_bed", 1), ("spyglass", 1), (MOD + "wind_vane", 3), ("bread", 6)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("site", choices=["stacks", "ridge"])
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    c.passage = c.shipping = c.downpour = c.sailing = False
    c.natural = c.moving_flags = True
    for build in [
        c.terrain,
        c.garden,
        c.house,
        c.hearth,
        c.pier,
        c.sailboat,
        c.beacon,
        c.homeward_channel,
        c.workshop,
        c.weather_station,
    ]:
        build()
    pos, rotation, extra = stacks() if args.site == "stacks" else ridge()
    title = "Windward Cove - " + args.site.title()
    folder = args.output / title
    c.export(folder)
    file = n.load(folder / "level.dat")
    data = file["Data"]
    data["LevelName"] = S("迎风湾 · " + ("双塔工坊" if args.site == "stacks" else "山脊观测站"))
    data["GameRules"]["doDaylightCycle"] = S("true")
    data["GameType"] = I(0)
    data["DayTime"] = n.Long(3900)
    for coord, value in zip("XYZ", pos):
        data["Spawn" + coord] = I(int(value // 1))
    data["SpawnAngle"] = n.Float(rotation[0])
    p = data["Player"]
    p["Pos"] = L[n.Double](pos)
    p["Rotation"] = L[n.Float](rotation)
    p["playerGameType"] = I(0)
    for key in ("invulnerable", "mayfly", "instabuild"):
        p["abilities"][key] = B(0)
    kit = [(MOD + "wind_meter", 1), (MOD + "meteorological_map", 1), *extra]
    p["Inventory"] = L[C]([item(i, name, count) for i, (name, count) in enumerate(kit)])
    file.save()
    with ZipFile(folder.with_suffix(".zip"), "w", compression=ZIP_DEFLATED) as archive:
        for path in sorted(folder.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(args.output))
    print(title, pos, rotation)


if __name__ == "__main__":
    main()

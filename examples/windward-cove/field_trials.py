"""Build optional survival field trials. Run once per site with numpy and nbtlib."""

import argparse
import json
import math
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


def standby(x, z):
    """Read the east lamp. Subtract a full-strength inhibit signal from the standby lever."""
    def wire(dx, dz, y=67, **sides):
        put(x + dx, y, z + dz, "redstone_wire", power=0, **sides)

    def repeater(dx, dz, facing, y=67):
        put(x + dx, y, z + dz, "repeater", facing=facing, delay=1, locked=False, powered=False)

    box(x - 6, 65, z - 4, x + 5, 66, z - 4, c.dark)
    box(x - 6, 65, z - 3, x - 6, 66, z - 1, c.dark)
    box(x - 5, 65, z - 1, x - 4, 66, z - 1, c.dark)
    box(x + 5, 65, z - 3, x + 5, 66, z - 1, c.dark)
    box(x + 5, 67, z - 2, x + 5, 67, z - 1, "oxidized_cut_copper")
    repeater(5, -1, "south", 68)
    wire(5, -2, 68, north="side", south="side")
    wire(5, -3, north="side", south="up")
    wire(5, -4, south="side", west="side")
    for i in range(-5, 5):
        if i == 0:
            repeater(i, -4, "east")
        else:
            wire(i, -4, west="side", east="side")
    wire(-6, -4, south="side", east="side")
    for i in (-3, -2):
        wire(-6, i, north="side", south="side")
    wire(-6, -1, north="side", east="side")
    repeater(-5, -1, "west")
    tile(x - 4, 67, z - 1, "comparator", facing="north", mode="subtract", powered=False)
    box(x - 4, 65, z - 2, x - 4, 67, z - 2, "cut_copper")
    put(x - 4, 68, z - 2, "lever", face="floor", facing="north", powered=False)
    sign(x - 4, 67, z - 3, "north", "自 动 补 风", "拉下后保东送", "海风够送纸时", "风扇自动关")


def crosswind():
    # Two roof intakes, one continuous passage. The four lamps are all vanilla
    # comparator circuits. The upper pair reads wind and the lower reads inventory.
    x, z = -9, 32
    clear(-17, 64, 24, -3, 42)
    box(-17, 64, 24, -3, 64, 42, c.pine)
    box(-3, 64, 30, -1, 64, 31, c.pine)
    for a in (-17, -3):
        for b in (24, 35, 42):
            box(a, 51, b, a, 65, b, c.wood)
            light(a, 66, b)
        for b in range(25, 42):
            if b != 35 and (a == -17 or b not in (30, 31)):
                c.railing(a, 65, b, "z")
    for b in (24, 42):
        for a in range(-16, -3):
            c.railing(a, 65, b, "x")
    # Raise the operating deck so the player can reach over the front glass.
    for front, back in ((z + 3, z + 7), (z - 7, z - 5)):
        box(x - 6, 65, front, x + 5, 65, back, c.pine)
        for a in range(x - 6, x + 6):
            c.steps(a, 65, front - 1, "spruce", "south")
            c.steps(a, 65, back + 1, "spruce", "north")
    for a in (x - 6, x + 5):
        flag(a, 66, z - 6, 4)
    # Seven cells. 7 rear panels, 4 overhead and 1 floor are copper duct.
    box(x - 3, 65, z, x + 3, 65, z, c.dark)
    box(x - 3, 66, z, x + 3, 66, z, "oxidized_cut_copper")
    box(x - 3, 67, z - 1, x + 3, 67, z - 1, MOD + "duct")
    box(x - 3, 67, z + 1, x + 3, 67, z + 1, "glass")
    box(x - 2, 68, z, x + 2, 68, z, MOD + "duct")
    put(x - 2, 66, z, MOD + "duct")
    tile(x, 66, z, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    put(x, 65, z, "redstone_lamp", lit=False)
    tile(x, 68, z, "dropper", data={"Items": L[C]([item(0, "paper", 64)])}, facing="down", triggered=False)
    put(x, 68, z + 1, "stone_button", face="wall", facing="south", powered=False)
    for side, face, inward in ((-1, "south", "east"), (1, "north", "west")):
        end = x + 3 * side
        column = x + 5 * side
        box(column, 65, z, column, 68, z, c.wood)
        box(end + side, 66, z, end + side, 67, z, "cut_copper")
        tile(end, 65, z, "barrel", facing="south", open=False)
        tile(end, 66, z, "hopper", facing="down", enabled=True)
        tile(end, 68, z, MOD + "wind_catcher", facing=face, stage=0)
        for height in (65, 68):
            tile(end + side, height, z, "comparator", facing=inward, mode="compare", powered=False)
            put(column, height, z, "redstone_lamp", lit=False)
        put(column, 69, z, "oxidized_cut_copper_slab", type="bottom")
    tile(x - 4, 67, z, MOD + "fan", facing="east", redstone_controlled=True, enabled=False)
    put(x - 4, 67, z + 1, "lever", face="wall", facing="south", powered=False)
    sign(x - 5, 67, z + 1, "south", "备 用 风 扇", "先保持关闭", "拉杆向右送", "试试送铜锭")
    sign(x - 1, 66, z + 1, "south", "海 风 邮 局", "按上方按钮", "跟着纸走", "亮灯后开桶")
    sign(x + 1, 66, z + 1, "south", "寄 一 封 回 信", "空手右键", "两只风斗", "再按一次")
    sign(x + 5, 67, z + 1, "south", "上灯预报", "自然风去向", "下灯亮起", "桶里有信")
    standby(x, z)
    sign(x + 5, 66, z + 1, "south", "自 动 补 风", "绕到背面", "拉下开关", "再转风斗")
    barrel(x + 5, 66, z + 4, (MOD + "wind_catcher", 2), (MOD + "duct", 32), ("glass", 32),
           ("hopper", 2), ("barrel", 2), ("comparator", 4), ("redstone", 32), ("redstone_lamp", 4))
    return (x + 0.5, 66, z + 7.2), (180, 4), [("paper", 16), ("copper_ingot", 8), ("stone_pickaxe", 1)]


def cabin(x, z, variant):
    # Identical 5 × 5 × 4 interiors. Only the gates and hatches vary at spawn.
    front = z + 3
    accent = ("yellow", "cyan", "light_blue")[variant]
    box(x - 3, 64, z - 3, x + 3, 64, front, "stripped_spruce_wood")
    box(x - 2, 64, z - 2, x + 2, 64, z + 2, "birch_planks")
    for side in (-3, 3):
        box(x - 3, 65, z + side, x + 3, 68, z + side, c.limewash)
        box(x + side, 65, z - 3, x + side, 68, front, c.limewash)
        box(x - 3, 65, z + side, x + 3, 65, z + side, "stone_bricks")
        box(x + side, 65, z - 3, x + side, 65, front, "stone_bricks")
        box(x + side, 66, z - 1, x + side, 67, z + 1, "glass")
        for corner in (-3, 3):
            box(x + side, 65, z + corner, x + side, 69, z + corner, c.wood)
    box(x - 3, 69, z - 3, x + 3, 69, front, c.dark)
    for depth in (-3, 3):
        for step in range(3):
            half = 2 - step
            box(x - half, 70 + step, z + depth, x + half, 70 + step, z + depth, c.pine)
        box(x, 70, z + depth, x, 72, z + depth, accent + "_concrete")
        box(x - 1, 66, z + depth, x + 1, 67, z + depth, "glass")
    # A tiled pitched roof with copper edging and a clear shaft over both hatches.
    for dx in range(-4, 5):
        y = 73 - abs(dx)
        for b in range(z - 4, z + 5):
            if not dx:
                if b not in (z - 1, z):
                    put(x, y, b, "cut_copper_slab")
                continue
            edge = b in (z - 4, z + 4)
            c.steps(x + dx, y, b, "cut_copper" if edge else "deepslate_tile", "east" if dx < 0 else "west")
            if abs(dx) < 4:
                put(x + dx, y - 1, b, c.dark if edge else "deepslate_tiles")
    for b in (z - 1, z):
        put(x, 69, b, "spruce_trapdoor", half="bottom", open=variant == 2, facing="west")
    for h, half in [(65, "lower"), (66, "upper")]:
        put(x - 2, h, front, "spruce_door", facing="north", half=half, hinge="left", open=False)
    for a in (-1, 1):
        put(x + a, 66, front, "spruce_fence_gate", facing="north", open=variant != 0)
        put(x + a, 66, z - 3, "spruce_fence_gate", facing="south", open=variant == 1)
    tile(x + 2, 66, front, MOD + "room_gauge", facing="south", reading=0)
    put(x + 2, 65, front, "cut_copper")
    tile(x, 65, z - 1, "campfire", facing="south", lit=True, signal_fire=False, waterlogged=False)
    box(x - 1, 64, z - 2, x + 1, 64, z, "polished_andesite")
    light(x - 2, 68, z - 2, hanging=True)
    light(x + 2, 68, z - 2, hanging=True)
    for a in (-3, 3):
        light(x + a, 68, front + 1, hanging=True)
    box(x - 2, 68, front, x + 2, 68, front, "stripped_spruce_log", axis="x")
    tile(x, 70, front + 1, accent + "_wall_banner", "banner", facing="south",
         data={"patterns": L[C]([C(pattern=S("minecraft:stripe_middle"), color=S("white"))])})
    title, detail, action = (
        ("一  密 闭 屋", "门窗都关上", "留意升温"),
        ("二  穿 堂 风", "南北同高开窗", "关两扇后窗"),
        ("三  热 浮 力", "低窗进风", "关两扇天窗"),
    )[variant]
    sign(x + 2, 67, front + 1, "south", title, "右键下方表盘", detail, action)
    sign(x + 2, 67, front - 1, "north", "屋 内 测 量", "关门再读数", "手持风速计", "潜行看进排气")
    box(x - 2, 64, front + 1, x - 2, 64, front + 6, accent + "_concrete")


def cabins():
    x, z = -32, 32
    clear(-49, 64, 24, -15, 54)
    box(-49, 64, 24, -15, 64, 54, c.pine)
    for a in range(-49, -14):
        for b in (24, 54):
            c.railing(a, 65, b, "x")
    for a in (-49, -15):
        for b in range(24, 55):
            if a == -49 or b not in (39, 40, 41):
                c.railing(a, 65, b, "z")
    for a in (-49, -38, -26, -15):
        for b in (24, 44, 54):
            box(a, 50, b, a, 65, b, c.wood)
            light(a, 66, b)
    for i, a in enumerate((x - 10, x, x + 10)):
        cabin(a, z, i)
    for b in range(35, 42):
        box(-4, 64, b, -2, 64, b, c.pine)
    box(-15, 64, 39, -3, 64, 41, c.pine)
    for a in (-14, -9, -4):
        box(a, 49, 39, a, 64, 39, c.wood)
        box(a, 49, 41, a, 64, 41, c.wood)
        light(a, 65, 41)
    for a in (x - 5, x + 5):
        flag(a, 65, z + 3, 5)
    # Observation walk and spare parts. No command blocks, timers or scripted heat.
    box(-47, 64, 42, -17, 64, 42, "stripped_dark_oak_log", axis="x")
    for a, title, one, two, three in (
        (-34, "三 间 木 屋", "同样的营火", "哪间最热", "看门边温差表"),
        (-32, "手持风速计", "进屋后关门", "手持连续读数", "潜行测量详情"),
        (-30, "改 一 扇 窗", "开关栅栏门", "抬头找天窗", "观察温度变化"),
    ):
        put(a, 65, 45, "stripped_spruce_log", axis="y")
        sign(a, 65, 46, "south", title, one, two, three)
    box(-36, 65, 49, -28, 65, 52, c.pine)
    for a in range(-36, -27):
        c.steps(a, 65, 48, "spruce", "south")
        c.steps(a, 65, 53, "spruce", "north")
    barrel(-17, 65, 42, (MOD + "room_gauge", 4), (MOD + "wind_catcher", 4), ("comparator", 4),
           ("redstone", 48), ("redstone_lamp", 4), ("spruce_trapdoor", 12), ("spruce_fence_gate", 8))
    barrel(-18, 65, 42, ("glass", 32), ("campfire", 4), ("spruce_planks", 64), ("ladder", 24))
    return (x + .5, 66, 51.75), (180, -5), [("stone_shovel", 1), ("flint_and_steel", 1), ("bread", 6)]


def glasshouse(x, z, automatic):
    # Two 7 × 5 × 3 enclosures, 30 glass roof blocks over 30 wheat plants.
    front = z + 3
    color = "lime" if automatic else "orange"
    metal = "oxidized_cut_copper" if automatic else "cut_copper"
    box(x - 4, 64, z - 3, x + 4, 68, front, "glass")
    box(x - 3, 65, z - 2, x + 3, 67, z + 2, c.air)
    box(x - 4, 64, z - 3, x + 4, 64, front, "polished_andesite")
    for a in range(x - 3, x + 4):
        for b in range(z - 2, z + 3):
            if a == x:
                put(a, 64, b, "spruce_slab", type="top", waterlogged=b == z)
            else:
                put(a, 64, b, "farmland", moisture=7)
                put(a, 65, b, "wheat", age=(4, 5, 3, 6, 4)[(a - x + 2 * (b - z)) % 5])
    # Opaque ridge above the aisle. Leave the crop columns entirely clear.
    box(x, 68, z - 2, x, 68, z + 2, c.wood)
    box(x, 69, z - 2, x, 69, z + 2, metal + "_slab", type="bottom")
    for a in (x - 4, x + 4):
        box(a, 65, z - 2, a, 65, z + 2, "stone_bricks")
        box(a, 66, z, a, 68, z, "stripped_spruce_log", axis="y")
        box(a, 68, z - 2, a, 68, z + 2, metal)
        for b in (z - 3, front):
            box(a, 65, b, a, 69, b, c.wood)
            put(a, 70, b, metal + "_slab")
        light(a, 67, front + 1, hanging=True)
        put(a, 68, front + 1, "dark_oak_slab", type="top")
    for b in (z - 3, front):
        box(x - 3, 68, b, x + 3, 68, b, "stripped_dark_oak_log", axis="x")
        for dx in range(-3, 4):
            put(x + dx, 69, b, metal + "_slab", type="bottom")
        for dx in (-1, 1):
            put(x + dx, 69, b, metal + "_stairs", facing="east" if dx < 0 else "west")
        put(x, 69, b, metal)
        put(x, 70, b, metal + "_slab", type="bottom")
    for a in (-2, 2):
        put(x + a, 67, z - 3, "spruce_fence_gate", facing="south", open=True, powered=False)
    for h, half in [(65, "lower"), (66, "upper")]:
        put(x, h, front, "spruce_door", facing="north", half=half, hinge="left", open=False)
    put(x, 67, front, "stripped_dark_oak_log", axis="x")
    put(x + 1, 65, front, "spruce_fence_gate", facing="north", open=False, powered=False)
    tile(x - 2, 66, front, MOD + "room_gauge", facing="south", reading=0, thermostat=False)
    put(x - 2, 65, front, metal)
    tile(x + 3, 65, front, MOD + "room_gauge", facing="south", reading=0, thermostat=automatic)
    put(x + 2, 65, front, "waxed_cut_copper")
    put(x + 2, 66, front, "redstone_lamp", lit=False)
    if automatic:
        # Real vanilla loop. A repeater points into the copper jamb beside the low gate.
        tile(x + 3, 65, front + 1, "comparator", facing="north", mode="compare", powered=False)
        put(x + 3, 65, front + 2, "redstone_wire", north="side", west="side", power=0)
        put(x + 2, 65, front + 2, "redstone_wire", north="side", east="side", power=0)
        put(x + 2, 65, front + 1, "repeater", facing="south", delay=1, locked=False, powered=False)
    else:
        put(x + 2, 65, front + 1, "lever", face="wall", facing="south", powered=False)
    tile(x, 69, front + 1, color + "_wall_banner", "banner", facing="south",
         data={"patterns": L[C]([C(pattern=S("minecraft:flower"), color=S("white"))])})
    sign(x - 2, 67, front + 1, "south", "二  自 动 温 室" if automatic else "一  手 动 温 室",
         "点下方温差表", "进屋记得关门", "适温 18～28°C")
    sign(x + 2, 67, front + 1, "south", "温 控 电 路" if automatic else "开 窗 拉 杆",
         "右边表接电路" if automatic else "过热拉下开关", "27°C 开窗" if automatic else "灯亮看温度",
         "20°C 关窗" if automatic else "绿星是促生")
    for a in (x - 3, x + 3):
        tile(a, 68, front + 1, color + "_wall_banner", "banner", facing="south")
    for b in range(front + 1, front + 8):
        put(x, 64, b, color + "_concrete")
    for a in (x - 4, x + 4):
        box(a, 65, z + 5, a, 65, z + 6, "moss_block")
        put(a, 66, z + 5, "oxeye_daisy")
        put(a, 66, z + 6, "cornflower" if automatic else "orange_tulip")


def greenhouse():
    x, z = -32, 32
    clear(-49, 64, 24, -15, 54)
    box(-49, 64, 24, -15, 64, 54, c.pine)
    for a in range(-49, -14):
        for b in (24, 54):
            c.railing(a, 65, b, "x")
    for a in (-49, -15):
        for b in range(24, 55):
            if a == -49 or b not in (39, 40, 41):
                c.railing(a, 65, b, "z")
    for a in (-49, x, -15):
        for b in (24, 44, 54):
            box(a, 50, b, a, 65, b, c.wood)
            light(a, 66, b)
    box(-4, 64, 35, -2, 64, 41, c.pine)
    box(-15, 64, 39, -3, 64, 41, c.pine)
    for a in (-14, -9, -4):
        for b in (39, 41):
            box(a, 49, b, a, 64, b, c.wood)
        light(a, 65, 41)
    # Enclose the waterlogged irrigation slabs at sea level.
    for a in (x - 7, x + 7):
        box(a - 4, 63, z - 3, a + 4, 63, z + 3, c.wood)
        glasshouse(a, z, a > x)
        box(a - 4, 64, 43, a + 4, 64, 43, "stripped_dark_oak_log", axis="x")
    for a in (-47, -17):
        flag(a, 65, 34, 6)
    box(x - 1, 65, 30, x + 1, 65, 35, "moss_block")
    for b in range(30, 36):
        put(x - 1, 66, b, "poppy" if b % 2 else "allium")
        put(x + 1, 66, b, "white_tulip" if b % 2 else "dandelion")
    put(x, 66, 34, "stone_bricks")
    tile(x, 67, 34, MOD + "wind_vane", facing="east")
    for a, title, one, two, three in (
        (x - 2, "橙  手 动 温 室", "等到过热", "拉下门边拉杆", "进屋后关门"),
        (x, "海 边 温 室", "手持风速计", "留意麦田绿星", "潜行测量详情"),
        (x + 2, "绿  自 动 温 室", "右边温差表", "空手潜行右键", "切换温控模式"),
    ):
        box(a, 65, 47, a, 66, 47, "stripped_spruce_log", axis="y")
        sign(a, 66, 48, "south", title, one, two, three)
    box(-36, 65, 50, -28, 65, 52, c.pine)
    for a in range(-36, -27):
        c.steps(a, 65, 49, "spruce", "south")
        c.steps(a, 65, 53, "spruce", "north")
    barrel(-18, 65, 42, (MOD + "room_gauge", 4), ("glass", 64), ("comparator", 4), ("repeater", 4),
           ("redstone", 32), ("redstone_lamp", 4), ("spruce_fence_gate", 8), ("spruce_planks", 64))
    barrel(-19, 65, 42, ("water_bucket", 1), ("wheat_seeds", 32), ("potato", 24), ("carrot", 24),
           ("beetroot_seeds", 32), ("stone_hoe", 1), ("ladder", 24), ("orange_wool", 48))
    return (x + .5, 66, 52.1), (180, 0), [("wheat_seeds", 32), ("stone_hoe", 1), ("bread", 6)]


def storm():
    # An open pier and a three-sided shelter share the same weather column.
    clear(-16, 64, 17, -1, 29)
    box(-16, 63, 17, -1, 63, 29, "spruce_planks")
    for x in (-16, -7, -1):
        for z in (17, 23, 29):
            box(x, 56, z, x, 63, z, "dark_oak_log")
    for z in (17, 22):
        for x in (-7, -1):
            box(x, 64, z, x, 68, z, "stripped_dark_oak_log")
        box(-7, 68, z, -1, 68, z, "dark_oak_log", axis="x")
    box(-6, 64, 17, -2, 67, 17, "spruce_planks")
    box(-5, 65, 17, -3, 66, 17, "glass_pane", east=True, west=True)
    for x in (-7, -1):
        box(x, 64, 18, x, 67, 21, "spruce_planks")
        box(x, 65, 19, x, 66, 20, "glass_pane", north=True, south=True)
        light(x, 67, 23, True)
    for z in range(16, 24):
        y = 71 - min(3, abs(z - 20))
        box(-8, y, z, 0, y, z, "waxed_weathered_cut_copper")
        if y > 68:
            box(-7, 68, z, -1, 68, z, "spruce_planks")
            for x in (-7, -1):
                box(x, 69, z, x, y, z, "waxed_weathered_cut_copper")
    light(-4, 67, 20, True)
    barrel(-6, 64, 18, (MOD + "wind_vane", 3), ("comparator", 3), ("redstone", 24),
           ("repeater", 6), ("redstone_lamp", 3), ("bell", 1), ("spruce_planks", 48))
    sign(-6, 65, 18, "south", "观 测 备 件", "看风向标", "比较器读天气", "自己接一口钟")
    # Split the signal before and after six dust. Only nearby or local
    # precipitation reaches the bell, while heavy cloud lights the first lamp.
    box(-15, 64, 27, -6, 64, 27, "stripped_spruce_log", axis="x")
    box(-11, 64, 25, -11, 64, 26, "stripped_spruce_log")
    tile(-15, 65, 27, MOD + "wind_vane", facing="north")
    tile(-14, 65, 27, "comparator", facing="west", mode="compare", powered=False)
    for x in range(-13, -7):
        put(x, 65, 27, "redstone_wire", west="side", east="side", north="side" if x == -11 else "none", power=0)
    put(-11, 65, 26, "repeater", facing="south", delay=1, powered=False)
    put(-7, 65, 27, "repeater", facing="west", delay=1, powered=False)
    put(-11, 65, 25, "redstone_lamp", lit=False)
    put(-6, 65, 27, "redstone_lamp", lit=False)
    tile(-6, 66, 27, "bell", facing="north", attachment="floor", powered=False)
    sign(-11, 64, 24, "north", "云 水 灯", "信号 5", "云里积了水", "不一定会下雨")
    sign(-6, 64, 26, "north", "报 雨 钟", "10 附近有雨", "15 本站降水", "回檐下避雨")
    sign(-7, 65, 23, "south", "海 风 值 守", "看灯 等钟声", "沿栈桥走出去", "回屋檐下听雨")
    flag(-16, 64, 29, 5)
    flag(-1, 64, 28, 4)
    return (-3.5, 64, 22.7), (22, -2), [("spyglass", 1), ("bread", 6), (MOD + "sailboat", 1)]


def flight_gate(x, low, top, colour):
    # Open bottom. A miss drops the pilot into water.
    for side in (-1, 1):
        z = 45 + 4 * side
        box(x, 54, z, x, 63, z, "dark_oak_log")
        for h in range(64, top):
            put(x, h, z, "sea_lantern" if h == low else colour if h >= low else "dark_oak_fence")
        put(x, top, z - side, colour)
        put(x, top, z, "sea_lantern")
        put(x, top + 1, z - 2 * side, "white_wool")
    box(x, top + 1, 44, x, top + 1, 46, colour)


def flight():
    # A westbound course. The sea is south, so an onshore breeze crosses
    # both the archery range and the windward face of the breakwater.
    clear(-108, 63, 32, -12, 62)
    for x in range(-100, -29):
        peak = 77 + int(1.8 * math.sin(x * .23) + 1.2 * math.cos(x * .69))
        peak -= max(0, -93 - x, x + 35) * 2
        for z in range(32, 43):
            lip = 38 + int(1.4 * math.sin(x * .35))
            h = peak - max(0, z - lip) * 2 - max(0, z - 40) * 3 - c.rng.randrange(2)
            if h < 63:
                continue
            box(x, 55, z, x, h - 1, z, "stone")
            for y in range(63, h):
                if (x + z + y // 3) % 7 < 2:
                    put(x, y, z, "andesite")
            put(x, h, z, "grass_block" if z <= lip else c.rng.choice(["andesite", "stone", "moss_block"]))
            if z == 37 and x % 11 == 0:
                flag(x, h + 1, z, 3)
            elif z == 36 and x % 3 == 0:
                put(x, h + 1, z, "short_grass")
            elif z == 34 and x % 5 == 0:
                c.height[z + c.HALF, x + c.HALF] = h
                c.tree(x, z, c.rng.randint(7, 14))
    # Keep the water under the arches completely clear.
    box(-108, 58, 43, -27, 62, 61, c.water)
    # Cedar launch tower with a return ladder on the seawater side.
    box(-26, 77, 40, -15, 77, 60, "spruce_planks")
    for x in (-25, -16):
        for z in (40, 50, 60):
            box(x, 54, z, x, 77, z, "stripped_dark_oak_log")
    for z in (40, 50, 60):
        box(-26, 77, z, -15, 77, z, "dark_oak_log", axis="x")
        for x in range(-26, -14):
            c.railing(x, 78, z, "x")
        flag(-26, 78, z, 4)
    for z in range(40, 61):
        if z != 50:
            c.railing(-15, 78, z, "z")
    # Walk between lanes. A low sill keeps the target visible from the firing mark.
    box(-23, 78, 50, -21, 78, 50, c.air)
    for z in range(51, 60):
        put(-26, 78, z, "dark_oak_trapdoor", half="bottom", facing="west")
    put(-16, 77, 50, c.air)
    put(-16, 78, 50, c.air)
    box(-16, 62, 47, -14, 62, 49, "spruce_planks")
    put(-16, 62, 49, "sea_lantern")
    box(-16, 55, 51, -16, 77, 51, "dark_oak_log")
    for y in range(61, 78):
        put(-16, y, 50, "ladder", facing="north", waterlogged=y <= 62)
    for z in (44, 46):
        box(-26, 77, z, -18, 77, z, "yellow_concrete")
    for x in (-25, -22, -19):
        for z in (44, 46):
            put(x, 77, z, "sea_lantern")
    for z in (54, 56):
        box(-25, 77, z, -18, 77, z, "light_blue_concrete")
    put(-21, 77, 55, "sea_lantern")
    for z in (42, 48, 52, 58):
        box(-24, 78, z, -24, 80, z, "stripped_spruce_log")
        light(-24, 81, z)
    sign(-23, 79, 42, "east", "01  海 崖 滑 翔", "副手拿风速计", "黄线尽头冲刺跳", "下落时再按跳跃")
    sign(-23, 79, 48, "east", "02  迎 风 坡", "保持水平向西", "沿右侧崖壁飞", "落水后爬梯返回")
    sign(-23, 79, 52, "east", "03  海 风 靶", "站在蓝道亮格", "满弓瞄上方白灯", "右风试左侧黄格")
    sign(-23, 79, 58, "east", "04  再 试 一 次", "把风速计收进包", "同样瞄点再射", "用望远镜看落点")
    box(-20, 78, 50, -20, 79, 50, "stripped_spruce_log")
    sign(-20, 79, 49, "north", "侧 风 靶 场", "穿过缺口到蓝线", "沿黄线起飞", "按 F 切换借风")
    barrel(-18, 78, 49, ("elytra", 1), (MOD + "wind_meter", 2), ("bow", 2), ("arrow", 64),
           ("golden_carrot", 32), ("ladder", 32))
    tile(-25, 80, 50, MOD + "wind_vane", facing="north")
    box(-25, 78, 50, -25, 79, 50, "dark_oak_log")
    flight_gate(-39, 72, 82, "yellow_concrete")
    flight_gate(-59, 69, 79, "cyan_concrete")
    flight_gate(-81, 66, 77, "orange_concrete")
    # A landing jetty and a separate target. The white aiming mark floats
    # above the target to account for vanilla arrow drop.
    # Leave the approach open below the deck. A short flight can surface under it.
    box(-124, 65, 41, -100, 65, 49, "spruce_planks")
    box(-124, 65, 44, -100, 65, 46, "yellow_concrete")
    for z in (41, 49):
        for x in range(-124, -99):
            if x in (-124, -117, -107, -100):
                box(x, 52, z, x, 66, z, "dark_oak_log")
                light(x, 67, z)
            elif z != 49 or x != -104:
                c.railing(x, 66, z, "x")
        flag(-111, 67, z, 4)
    for x in range(-101, -121, -3):
        for z in range(44, 47):
            put(x, 65, z, "redstone_lamp", lit=False)
            put(x, 66, z, "birch_pressure_plate", powered=False)
    # Flush finish line, no wall in the flight path.
    for x in (-122, -123):
        for z in range(42, 49):
            put(x, 65, z, "white_concrete" if (x + z) % 2 else "black_concrete")
    for z in (42, 48):
        flag(-124, 66, z, 5)
    barrel(-105, 66, 48, ("oak_boat", 6), ("bread", 6))
    box(-104, 55, 49, -104, 65, 49, "dark_oak_log")
    for y in range(61, 66):
        put(-104, y, 50, "ladder", facing="south", waterlogged=y <= 62)
    box(-106, 62, 51, -102, 62, 52, "spruce_planks")
    box(-102, 63, 51, -102, 64, 51, "dark_oak_log")
    sign(-103, 64, 51, "west", "返 航", "沿海面向东划船", "起飞台下有爬梯", "再去蓝道练射箭")
    for z in (51, 59):
        box(-76, 54, z, -76, 79, z, "dark_oak_log")
        flag(-76, 80, z, 3)
    box(-76, 66, 51, -76, 74, 59, "white_wool")
    box(-76, 67, 52, -76, 73, 58, "cyan_wool")
    box(-76, 68, 53, -76, 72, 57, "white_wool")
    box(-76, 69, 54, -76, 71, 56, "red_wool")
    put(-76, 70, 55, "target", power=0)
    for y, z in [(70, 54), (70, 56), (69, 55), (71, 55)]:
        put(-76, y, z, "redstone_lamp", lit=False)
    box(-77, 79, 51, -77, 79, 59, "dark_oak_log", axis="z")
    put(-77, 79, 55, "sea_lantern")
    put(-77, 79, 56, "yellow_concrete")
    return (-19.5, 78, 45.5), (90, 0), [("bow", 1), ("arrow", 64), ("bread", 8), ("oak_boat", 1)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sites = {"stacks": (stacks, "双塔工坊"), "ridge": (ridge, "山脊观测站"),
             "crosswind": (crosswind, "海风邮局"), "cabins": (cabins, "三间木屋"),
             "greenhouse": (greenhouse, "海边温室"), "storm": (storm, "守雨栈桥"),
             "flight": (flight, "海崖飞场")}
    parser.add_argument("site", choices=sites)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    c.passage = c.shipping = c.downpour = c.sailing = False
    c.natural = c.moving_flags = True
    for build in [
        lambda: c.terrain(flight=args.site == "flight"),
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
    builder, label = sites[args.site]
    pos, rotation, extra = builder()
    title = "Windward Cove - " + args.site.title()
    folder = args.output / title
    c.export(folder)
    file = n.load(folder / "level.dat")
    data = file["Data"]
    data["LevelName"] = S("迎风湾 · " + label)
    data["GameRules"]["doDaylightCycle"] = S("true")
    data["GameType"] = I(0)
    # Time selects a point in the simulated day. The packaging pass computes
    # the full atmospheric history from tick zero up to this point.
    checkpoints = {"crosswind": 5500, "cabins": 5500, "greenhouse": 5500, "storm": 77440, "flight": 5500}
    data["DayTime"] = n.Long(checkpoints.get(args.site, 3900))
    if args.site in checkpoints:
        data["GameRules"]["randomTickSpeed"] = S("3")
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
    if args.site == "flight":
        p["Inventory"] = L[C]([item(-106, MOD + "wind_meter", 1), item(102, "elytra", 1),
                               *[item(i, name, count) for i, (name, count) in enumerate(kit[1:])]])
        p["Inventory"].append(item(6, "spyglass", 1))
        p["SelectedItemSlot"] = I(5)
    file.save()
    if args.site in checkpoints:
        print(f'Prepare the atmosphere with tools/check-coarse-grid-runtime.py --prepare-{args.site} "{folder}"')
        return
    with ZipFile(folder.with_suffix(".zip"), "w", compression=ZIP_DEFLATED) as archive:
        for path in sorted(folder.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(args.output))
    print(title, pos, rotation)


if __name__ == "__main__":
    main()

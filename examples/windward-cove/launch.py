"""Build the 1.21.1 Create Aeronautics dock with the Passage sea-breeze checkpoint."""

import argparse
import json
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

import generate as c
from generate import B, C, I, L, MOD, S, barrel, box, item, light, n, put, tile


def panel(x, z, south, lines, *commands, y=64, rotation=None):
    messages = []
    for i, text in enumerate(lines):
        line = {"text": text, "color": "gold" if i == 0 else "white"}
        if i < len(commands):
            line["clickEvent"] = {"action": "run_command", "value": "/" + commands[i]}
        messages.append(S(json.dumps(line, ensure_ascii=False)))
    face = C(messages=L[S](messages), color=S("white"), has_glowing_text=B(1))
    tile(x, y, z, "dark_oak_sign", "sign", data={"front_text": face, "is_waxed": B(1)},
         rotation=rotation if rotation is not None else (0 if south else 8))


def raft(x, z, colour, axis):
    box(x-1, 63, z-1, x+1, 63, z+1, "oak_planks")
    for i in range(-1, 2):
        for y in (64, 65):
            put(x + (i if axis == "z" else 0), y, z + (i if axis == "x" else 0),
                "simulated:" + colour + "_symmetric_sail", axis=axis)
    return f"sable assemble area {x-1} 63 {z-1} {x+1} 65 {z+1}"


def pier():
    # Keep the space in front of the sails clear. No motors on the two boats under test.
    for x in range(-27, -2):
        for z in range(32, 37):
            put(x, 63, z, "spruce_planks" if z not in (32, 36) else "dark_oak_planks")
            for y in range(64, 71):
                put(x, y, z, c.air)
    for x in (-27, -16, -4):
        for z in (32, 36):
            box(x, 52, z, x, 64, z, "spruce_log")
            light(x, 65, z)
    for x, colour in ((-13, "cyan"), (-7, "white")):
        box(x-1, 63, 32, x+1, 63, 32, colour + "_concrete")
    box(-16, 65, 32, -16, 66, 32, "dark_oak_fence")
    tile(-16, 67, 32, MOD + "wind_vane", facing="north")
    tile(-16, 68, 32, "yellow_banner", "banner", rotation=0)
    barrel(-4, 64, 34, (MOD + "wind_meter", 2), ("minecraft:feather", 16),
           ("simulated:white_symmetric_sail", 32), ("oak_planks", 64))
    panel(-10, 32, True, ["一起放船", "右键此牌", "哪块帆先靠岸？", "LAUNCH BOTH"],
          raft(-13, 25, "cyan", "x"), raft(-7, 25, "white", "z"))
    panel(-16, 34, True, ["西侧泊位", "到栈桥另一侧", "试试吹和吸", "← FAN DOCK"])

    # The second berth has a stationary Create fan. Only the motor and the initial release are wired.
    for x in (-27, -26, -25):
        for z in range(37, 43):
            put(x, 63, z, "spruce_planks")
    # A low bumper at the far end keeps the red sail within the fan's suction range.
    for z in range(40, 43):
        box(-12, 57, z, -12, 63, z, "spruce_log")
    light(-12, 64, 40)
    light(-12, 64, 42)
    put(-24, 63, 41, "polished_andesite")
    tile(-24, 64, 41, "create:encased_fan", facing="east")
    tile(-22, 63, 41, MOD + "wind_turbine_probe", tunnel_mode=True, power=0)
    put(-22, 63, 40, "redstone_lamp", lit=False)
    panel(-23, 36, False, ["1 · 放船", "红帆无动力", "右键此牌", "LAUNCH"], raft(-20, 41, "red", "x"))
    motor = "setblock -25 64 41 "
    for x, label, rpm, colour in ((-21, "2 · 吹 / PUSH", 192, "lime"), (-19, "停 / STOP", 0, "white"),
                                  (-17, "3 · 吸 / PULL", -192, "orange")):
        put(x, 63, 36, colour + "_concrete")
        controls = [motor + "air"]
        if rpm:
            controls.append(motor + f"create:creative_motor[facing=east]{{ScrollValue:{rpm}}}")
        panel(x, 36, False, [label, f"{rpm} RPM", "右键切换", "看探针旁的灯"], *controls)


def build(folder, site=pier, name="Twin Sails", title="双帆试航", start=(-9.5, 64, 35.3, 180, 14),
          sea_breeze=True, inventory=None):
    c.passage = c.sailing = c.shipping = c.downpour = False
    c.natural = c.moving_flags = True
    c.terrain()
    c.garden()
    c.house()
    c.hearth()
    c.pier()
    c.sailboat()
    c.beacon()
    c.homeward_channel()
    c.workshop()
    c.weather_station()
    site()
    c.export(folder)
    save = n.load(folder / "level.dat")
    data = save["Data"]
    x, y, z, yaw, pitch = start
    data.update(LevelName=S(f"迎风湾 · {title} | {name}"), DayTime=n.Long(5500),
                SpawnX=I(int(x // 1)), SpawnY=I(y), SpawnZ=I(int(z)), SpawnAngle=n.Float(yaw))
    data["GameRules"]["doDaylightCycle"] = S("true")
    data["Player"].update(Pos=L[n.Double]([x, y, z]), Rotation=L[n.Float]([yaw, pitch]),
                          SelectedItemSlot=I(0), Inventory=L[C](inventory if inventory is not None else [
                              item(1, MOD + "wind_meter"), item(2, "feather", 16),
                              item(3, "create:wrench"), item(4, "spyglass"), item(5, "glass")]))
    save.save()
    checkpoint = "aerodynamics4mc/weather/atmosphere_minecraft_overworld.bin"
    if sea_breeze:
        with ZipFile(Path(__file__).with_name("Windward-Cove-Passage.zip")) as previous:
            (folder / checkpoint).write_bytes(previous.read("Windward Cove - Passage/" + checkpoint))
    with ZipFile(folder.with_suffix(".zip"), "x", ZIP_DEFLATED) as output:
        for path in sorted(folder.rglob("*")):
            if path.is_file():
                output.write(path, Path("Windward Cove - " + name) / path.relative_to(folder))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Unused directory. The zip will be written next to it.")
    build(parser.parse_args().output)

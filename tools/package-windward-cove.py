#!/usr/bin/env python3
"""Build and verify both Windward Cove .mrpack files offline, using Python 3.11+."""
import argparse
import gzip
import json
import re
import tomllib
import zlib
from io import BytesIO
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
MAPS = ROOT / "examples/windward-cove"
MC = "1.21.1"
LOADER = "21.1.268"
FARMS = ("Wake", "Reserve", "Windworks")
VOYAGES = ("Cruise", "Cockpit", "Folding", "Windborne", "Twin Sails", "Helm", "Tug")
MOD_CLASSES = {
    "aerodynamics4mc": "runtime/MovingAir",
    "aerodynamics4mc-content": "windworks/WindPowerBearingBlockEntity",
    "aerodynamics4mc-compat-create-aeronautics": "compat/createaeronautics/CruiseAssist",
}

FARM_GUIDE = """错列风场 | Wake
空手右键青色轴承，再启动绿色风车。记下灯墙上亮着几盏灯。
沿橙色栈桥启动海上风车，看看哪排灯变短了。用第 2 格风速计潜行右键青色轴承，检查尾流。
下一站去「停风不停工 | Reserve」。给飞轮充能后再关闸，看看哪条产线还能运转。

Right-click the cyan bearing with an empty hand, then start the green mill. Count the lights.
Follow the orange pier and start the offshore mill. Which row gets shorter?
Sneak and use the wind meter in slot 2 on the cyan bearing to check for a wake.
Next, open Reserve. Charge the flywheel, close the gate and see which line keeps running.
"""

FLIGHT_GUIDE = """顺风货运 | Cruise
空手右键放飞牌一次，等飞艇浮稳。用第 3 格风速计右键左侧风仪。顺风时拨亮船尾拉杆开帆。
拿第 2 格遥控器对空右键，按 W 飞向绿门。A、D 横移，空格上升，Shift 下降。
看到绿标就松开 W，对空右键退出遥控，关掉船尾拉杆收帆。慢慢靠泊，把第 4 格铜锭放入木桶。

Right-click the launch sign once with an empty hand. Let the airship settle.
Use the wind meter in slot 3 on the left dial. In a tailwind, switch on the stern lever.
Right-click the sky with the controller in slot 2. Fly toward the green gate with W.
Move sideways with A or D, climb with Space and descend with Shift.
At the green markers release W, right-click the sky to exit and switch off the stern lever.
Ease into the berth, then deliver the copper in slot 4 to the barrel.
"""


def require(ok, message):
    if not ok:
        raise ValueError(message)


def downloads():
    # Pinned primary files from the Modrinth version records. Only the launcher downloads these.
    pins = json.loads(Path(__file__).with_name("windward-cove-dependencies.json").read_text(encoding="utf-8"))
    files = {}
    for name, pin in pins.items():
        url = pin["url"]
        match = re.fullmatch(r"https://cdn\.modrinth\.com/data/\w+/versions/\w+/([\w.+-]+\.jar)", url)
        require(match and pin["fileSize"] > 0, f"Invalid download for {name}")
        hashes = pin["hashes"]
        require(re.fullmatch("[0-9a-f]{40}", hashes["sha1"]) and re.fullmatch("[0-9a-f]{128}", hashes["sha512"]),
                f"Invalid hashes for {name}")
        files[name] = dict(path="mods/" + match[1], hashes=hashes, fileSize=pin["fileSize"],
                           env={"client": "required", "server": "required"}, downloads=[url])
    require(len({entry["path"] for entry in files.values()}) == 3, "Expected three distinct dependencies")
    return files


def release_jar(directory, name, version):
    filename = f"{name}-{version}-neoforge+{MC}.jar"
    data = (directory / filename).read_bytes()
    with ZipFile(BytesIO(data)) as jar:
        meta = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
        mod, = meta["mods"]
        mod_id = name.replace("-", "_")
        require((mod["modId"], mod["version"]) == (mod_id, version), f"Wrong mod or version in {filename}")
        required = {d["modId"]: d["versionRange"] for d in meta["dependencies"][mod_id] if d["type"] == "required"}
        require(required["minecraft"] == MC and "neoforge" in required, f"Wrong target in {filename}")
        jar.getinfo("com/aerodynamics4mc/" + MOD_CLASSES[name] + ".class")
        require(jar.testzip() is None, f"Corrupt JAR {filename}")
    return "overrides/mods/" + filename, data


def read_chunks(region):
    # The example generator writes Anvil sectors with zlib-compressed NBT.
    require(len(region) >= 8192 and len(region) % 4096 == 0, "Truncated region")
    for i in range(0, 4096, 4):
        start = int.from_bytes(region[i:i + 3], "big") * 4096
        if not start:
            continue
        capacity = region[i + 3] * 4096
        size = int.from_bytes(region[start:start + 4], "big")
        require(8192 <= start and start + capacity <= len(region) and 1 < size <= capacity - 4
                and region[start + 4] == 2, "Invalid chunk location or compression")
        yield zlib.decompress(region[start + 5:start + 4 + size])


def save(name):
    prefix = f"Windward Cove - {name}/"
    regions = [f"region/r.{x}.{z}.mca" for x in (-1, 0) for z in (-1, 0)]
    mode = "aerodynamics4mc/weather/mode_minecraft_overworld.txt"
    weather = "aerodynamics4mc/weather/atmosphere_minecraft_overworld.bin"
    paths = ["level.dat", mode, *regions]
    if name != "Tug":  # Tug starts in still air.
        paths.append(weather)
    with ZipFile(MAPS / f"Windward-Cove-{name.replace(' ', '-')}.zip") as source:
        require(sorted(source.namelist()) == sorted(prefix + p for p in paths), f"Wrong save layout in {name}")
        data = {p: source.read(prefix + p) for p in paths}
    level = gzip.decompress(data["level.dat"])
    require(level.startswith(b"\x0a\x00\x00\x0a\x00\x04Data") and f" | {name}".encode() in level,
            f"Wrong level.dat in {name}")
    require(data[mode].strip() == b"natural" and (name == "Tug" or data[weather].startswith(b"A4WX")),
            f"Invalid weather in {name}")
    chunks = b"".join(chunk for path in regions for chunk in read_chunks(data[path]))
    if name in FARMS:
        require(b"aerodynamics4mc:wind_power_bearing" in chunks and b"simulated:" not in chunks
                and b"aeronautics:" not in chunks, f"Wrong wind farm blocks in {name}")
    else:
        require(b"simulated:" in chunks and b"sable assemble" in chunks, f"Missing ship in {name}")
    return {"overrides/saves/" + prefix + p: value for p, value in data.items()}


def write_pack(path, version, edition, jars, worlds, third_party):
    full = edition == "Aeronautics"
    selected = VOYAGES + FARMS if full else FARMS
    dependencies = ("create", "sable", "create-aeronautics") if full else ("create",)
    index = dict(formatVersion=1, game="minecraft", versionId=f"{version}-{edition.lower()}",
                 name=f"Windward Cove - {edition}",
                 summary="Fly cargo in Cruise and visit ten wind-powered worlds." if full else
                         "Start with Wake and explore three wind farms.",
                 files=[third_party[name] for name in dependencies],
                 dependencies={"minecraft": MC, "neoforge": LOADER})
    guide = (f"迎风湾 · Windward Cove   |   Aerodynamics4MC {version}   |   {edition}\n"
             f"Minecraft {MC}   |   NeoForge {LOADER}   |   Java 21\n\n"
             "在单人游戏中选择下列存档。重新导入到新实例即可从头再玩。\n"
             "Choose a world in Singleplayer. Import into a fresh instance to start over.\n\n")
    guide += (FLIGHT_GUIDE + "\n" if full else "") + FARM_GUIDE
    files = {"modrinth.index.json": json.dumps(index, indent=2).encode(),
             "overrides/START-HERE.txt": guide.encode()}
    for name, (dest, data) in jars.items():
        if full or "-compat-" not in name:
            files[dest] = data
    for world in selected:
        files.update(worlds[world])
    with ZipFile(path, "w") as pack:
        for dest, data in sorted(files.items()):
            info = ZipInfo(dest)  # Fixed timestamp, independent of the checkout or build machine.
            info.create_system = 3
            info.external_attr = 0o100644 << 16
            pack.writestr(info, data, compress_type=ZIP_DEFLATED, compresslevel=6)
    with ZipFile(path) as pack:
        require(pack.namelist() == sorted(files), f"Unexpected entries in {path.name}")
        for dest, data in files.items():
            require(pack.read(dest) == data, f"Bytes changed for {dest}")
    print(f"PASS {path.name} - {len(selected)} saves, {len(dependencies)} launcher downloads")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--directory", type=Path, required=True, help="Collected release JARs")
    parser.add_argument("--output", type=Path, required=True, help="GitHub release asset directory")
    args = parser.parse_args()
    mod = tomllib.loads((ROOT / "stonecutter.properties.toml").read_text(encoding="utf-8"))["mod"]
    version = mod["version"] + mod["channel_tag"]
    jars = {name: release_jar(args.directory, name, version) for name in MOD_CLASSES}
    worlds = {name: save(name) for name in FARMS + VOYAGES}
    third_party = downloads()
    args.output.mkdir(exist_ok=True, parents=True)
    with TemporaryDirectory(dir=args.output) as tmp:
        for edition in ("Create", "Aeronautics"):
            path = Path(tmp) / f"Windward-Cove-{version}-{edition}.mrpack"
            write_pack(path, version, edition, jars, worlds, third_party)
        for path in Path(tmp).glob("*.mrpack"):
            path.replace(args.output / path.name)


if __name__ == "__main__":
    main()

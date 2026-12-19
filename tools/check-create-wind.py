#!/usr/bin/env python3
"""Run the Create-only and full Sable tests on throwaway copies of a NeoForge 1.21.1 server."""
import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import tomllib
import zipfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("server", type=Path, help="Installed server with eula.txt, libraries and Create. "
                    "Sable and Create Aeronautics are optional for --windworks, --reserve and --wake.")
scenarios = parser.add_mutually_exclusive_group()
for flag, name, description in [
    ("--voyage", "Helm", "Run the natural-wind Helm voyage and copper delivery"),
    ("--tug", "Tug", "Run the Tug demo, its valve and shipboard lamps"),
    ("--windborne", "Windborne", "Fly the Windborne airship and compare wind directions"),
    ("--cockpit", "Cockpit", "Test cockpit instruments, crosswind compensation and the auxiliary sail"),
    ("--cruise", "Cruise", "Deliver cargo by powered airship and compare sailing times with identical throttle"),
    ("--folding", "Folding", "Open and fold a sail on the airborne test platform"),
    ("--windworks", "Windworks", "Run the coastal factory and controlled windmill tests with Create and, if installed, Aeronautics"),
    ("--reserve", "Reserve", "Compare direct and buffered drive, including a server restart with stored energy"),
    ("--wake", "Wake", "Test the staggered wind farm, wake direction, removal and server restart"),
]:
    scenarios.add_argument(flag, dest="scenario", action="store_const", const=name, help=description)
args = parser.parse_args()
scenario = args.scenario
factory = scenario in ("Windworks", "Reserve", "Wake")
server = args.server.resolve()
out = root / "build/reports/create-wind"
out.mkdir(parents=True, exist_ok=True)
mod = tomllib.loads((root / "stonecutter.properties.toml").read_text())["mod"]
version = mod["version"] + mod["channel_tag"]
release = os.environ.get("MOD_IS_RELEASE", "").lower() == "true"
libs = root / "build/libs" / version if release else root / "versions/1.21.1-neoforge/build/libs"
suffix = f"{version}-neoforge+1.21.1" + ("" if release else "-SNAPSHOT")


def one(directory, pattern):
    matches = list(directory.glob(pattern))
    if len(matches) != 1:
        raise SystemExit(f"Expected one {pattern} in {directory}, found {matches}")
    return matches[0]


launch = one(server / "libraries", "net/neoforged/neoforge/21.1.*/unix_args.txt")
core, content = [one(libs, f"aerodynamics4mc{part}-{suffix}.jar")
                 for part in ("", "-content")]
create = one(server / "mods", "create-1.21.1-*.jar")
full_mods = ("sable-neoforge-1.21.1-*.jar", "create-aeronautics-bundled-1.21.1-*.jar")
combinations = (True,) if scenario else (False, True)
if factory:
    combinations = (False, True) if all(any((server / "mods").glob(p)) for p in full_mods) else (False,)
if any(combinations):
    compat = one(libs, f"aerodynamics4mc-compat-create-aeronautics-{suffix}.jar")
    sable, aero = [one(server / "mods", pat) for pat in full_mods]


def check(log, boats):
    if "WIND_TEST_DONE" not in log or "WASHED_WOOL" not in log:
        raise AssertionError("Test interrupted or the washing line did not produce white wool")
    jets = {}
    for name, speed, own, push, pull, power in re.findall(r"^JET (\w+) (\S+) (\S+) (\w+) (\w+) (-?\d+)", log, re.M):
        jets[name] = (float(speed), float(own), push == "true", pull == "true", int(power))
    for name, direction in (("push", 1), ("pull", -1), ("blocked", 0), ("idle", 0)):
        dx, own, blow, suck, power = jets[name]
        if (own != 0 or blow != (direction > 0) or suck != (direction < 0)
                or (power > 0) != bool(direction) or (dx*direction <= 0 if direction else dx != 0)):
            raise AssertionError((name, jets[name]))
    print("Create push, pull, stop, obstruction, probe and wool washing passed", jets["push"], jets["pull"])
    if not boats:
        return
    trials = {}
    tugs = {}
    self_test = {}
    for name, speed, data in re.findall(r"^BOATS (\w+) (\S+)\n(.*?)^END_BOATS", log, re.M | re.S):
        positions = re.findall(r"Position: (\S+) (\S+) (\S+)", data)
        if name.startswith("mobile"):
            lanes = {z: sorted(float(x) for x, _, pos in positions if round(float(pos)-0.5) == z)
                     for z in (0, 12, 24)}
            if any(len(pair) != 2 for pair in lanes.values()):
                raise AssertionError((name, lanes))
            self_test[name], = (float(x) for x, _, pos in positions if round(float(pos)-0.5) == 36)
            tugs[name] = lanes
            print(name, "source and receiver positions", lanes)
            continue
        trials[name] = {round(float(z)-0.5): float(x)-5.5 for x, y, z in positions}
        print(f"{name}  wind={speed} m/s  dx", {k: round(v, 3) for k, v in sorted(trials[name].items())})
    east, west, disabled, dock = (trials[k] for k in ("east", "west", "disabled", "dock"))
    if not (east[0] > 2 and west[0] < -2 and 0 < east[36] < east[0]*0.6
            and abs(east[12]) < east[0]*0.25 and 0 < east[24] < east[0]*0.5 and abs(disabled[0]) < 0.01):
        raise AssertionError("Wind reversal, shelter, sail orientation, bare hull or disable failed")
    if not (dock[0] > 0.25 and dock[12] < -0.25 and dock[24] > 0.1 and abs(dock[36]) < 0.01):
        raise AssertionError("Dock push, pull, redstone fan or calm control failed")

    if abs(self_test["mobile"] - self_test["mobileBaseline"]) > 0.02:
        raise AssertionError("The onboard fan accelerated its own sail")
    print("Fan facing its own sail, carrier positions", self_test)
    for z, sign in ((0, 1), (12, -1), (24, 0)):
        source, receiver = tugs["mobile"][z]
        normal, still = tugs["mobileBaseline"][z]
        if abs(source-normal) > 0.03 or abs(still-6.5) > 0.01:
            raise AssertionError(f"Native propulsion changed or control boat moved in lane {z}")
        if ((receiver-still)*sign < 0.25 if sign else abs(receiver-still) > 0.01):
            raise AssertionError(f"Moving jet or wall failed in lane {z}")
    if not (jets["mobilePush"][0] > 0 and jets["mobilePull"][0] < 0
            and jets["mobileWall"][0] == jets["mobileOff"][0] == 0):
        raise AssertionError("Incorrect mobile current readings")

    powered, = trials["powered"].values()
    baseline, = trials["baseline"].values()
    if abs(baseline) < 0.1 or abs(powered-baseline) > 0.02:
        raise AssertionError("A fan on its own craft must produce the same propulsion in still air")
    fleet = list(trials["fleet"].values())
    if len(fleet) != 12 or min(fleet) < 1 or max(fleet)-min(fleet) > 0.5:
        raise AssertionError("Sampling should reach every boat in a large fleet")


def run(work, boats):
    name = scenario.lower() if scenario else "aeronautics" if boats else "create"
    if factory:
        name += "-aeronautics" if boats else "-create"
    print("Running", name, "in", work, flush=True)
    (work / "libraries").symlink_to(server / "libraries", target_is_directory=True)
    shutil.copyfile(server / "eula.txt", work / "eula.txt")
    mods = work / "mods"
    mods.mkdir()
    for jar in [core, content, create] + ([compat, sable, aero] if boats else []):
        shutil.copyfile(jar, mods / jar.name)
    with zipfile.ZipFile(core) as jar:
        api, = [n for n in jar.namelist() if "aerodynamics4mc-api-" in n and n.endswith(".jar")]
        (work / "api.jar").write_bytes(jar.read(api))
    classes = work / "classes"
    (classes / "META-INF").mkdir(parents=True)
    (classes / "META-INF/neoforge.mods.toml").write_text('''modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="a4mcwindtest"
version="1.0.0"
displayName="A4MC wind test"
''')
    cp = [jar for jar in (server / "libraries").rglob("*.jar")
          if not any(tag in jar.name for tag in ("-slim", "-unpacked", "-extra"))]
    tests = ["CreateWindRuntimeTest.java"]
    if scenario:
        tests = [f"{scenario}RuntimeTest.java"]
        cp.extend([content, create])
        if boats:
            with zipfile.ZipFile(sable) as jar:
                companion, = [n for n in jar.namelist() if "/sable-companion-common-" in n and n.endswith(".jar")]
                (work / "companion.jar").write_bytes(jar.read(companion))
            cp.extend([sable, work / "companion.jar"])
        with zipfile.ZipFile(root / f"examples/windward-cove/Windward-Cove-{scenario}.zip") as save:
            save.extractall(work)
        (work / f"Windward Cove - {scenario}").rename(work / "world")
        flight = scenario in ("Windborne", "Cockpit", "Cruise")
        if flight:
            tests.append("AirshipFlight.java")
            # The linked controller stores its channels in the single-player inventory.
            shutil.copyfile(work / "world/level.dat", work / "flight.dat")
        if factory or flight:
            with zipfile.ZipFile(create) as jar:
                ponder, = [n for n in jar.namelist() if "/ponder-neoforge-" in n and n.endswith(".jar")]
                (work / "ponder.jar").write_bytes(jar.read(ponder))
            cp.append(work / "ponder.jar")
    classpath = os.pathsep.join(map(str, [core, work / "api.jar", *cp]))
    subprocess.run(["javac", "-proc:none", "--release", "21", "-cp", classpath, "-d", classes,
                    *(root / "tools/tests/create" / test for test in tests)], check=True)
    subprocess.run(["jar", "cf", mods / "windtest.jar", "-C", classes, "."], check=True)
    (work / "server.properties").write_text("""server-ip=127.0.0.1
server-port=0
online-mode=false
level-seed=421908
gamemode=creative
difficulty=peaceful
generate-structures=false
view-distance=3
simulation-distance=3
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:stone","height":134},{"block":"minecraft:water","height":7}],"biome":"minecraft:plains"}
""")
    log = out / f"{name}.log"
    with log.open("w") as stream:
        def launch_server(*flags):
            subprocess.run(["java", "-Xmx2900m", "-XX:ActiveProcessorCount=4", "-Da4mc.windtest=true",
                            *flags, "-Dterminal.jline=false", "-Dterminal.ansi=false", "@" + str(launch), "nogui"],
                           cwd=work, stdin=subprocess.DEVNULL, stdout=stream, stderr=subprocess.STDOUT,
                           timeout=300 if scenario == "Cruise" else 180, check=True)

        launch_server()
        if factory:
            if scenario.upper() + "_SAVE" not in log.read_text():
                raise AssertionError(f"Factory run failed, see {log}")
            launch_server("-Da4mc.windtest.reopen=true")
    if scenario:
        lines = [line for line in log.read_text().splitlines() if line.startswith(scenario.upper())]
        if not any(line.startswith(scenario.upper() + "_PASS") for line in lines):
            raise AssertionError(f"{scenario} failed, see {log}")
        print(*lines, sep="\n")
    else:
        check(log.read_text(), boats)


for full in combinations:
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        run(Path(tmp), full)

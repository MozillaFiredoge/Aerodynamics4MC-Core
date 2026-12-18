#!/usr/bin/env python3
"""Check wind mail, the fan workshop, survival wind tunnel, sailing, crafting, coarse-grid concurrency and weather on an isolated NeoForge 1.21.1 server."""
import argparse
import csv
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--skip-build", action="store_true", help="Use an already built jar and server launch arguments")
parser.add_argument("--room-cost", action="store_true", help="Measure cabin and open-shed callbacks on the test server")
parser.add_argument("--weather-origin", choices=("flat", "cove", "natural", "worldgen"),
                    help="Run the terrain probe and thermal weather integration tests in a disposable world")
parser.add_argument("--wind-seed", type=int, metavar="SEED",
                    help="Measure natural wind at a survival spawn and run a paired water-surface experiment")
parser.add_argument("--wind-only", action="store_true", help="With --wind-seed, omit the artificial lake control")
parser.add_argument("--sailing-checkpoints", action="store_true",
                    help="With --wind-seed, keep natural weather snapshots for trial voyages and skip workshop fixtures")
parser.add_argument("--weather-days", type=int, metavar="N",
                    help="Run 1–30 full diurnal cycles on the bay and verify both grids, ledgers and restarts")
parser.add_argument("--front-days", type=int, metavar="N",
                    help="Record a natural gust-front trial on the bay or at --wind-seed spawn")
prepare = parser.add_mutually_exclusive_group()
prepare.add_argument("--prepare-passage", type=Path, metavar="DIR",
                    help="Package a fresh --passage map after simulating its morning from sunrise")
prepare.add_argument("--prepare-crosswind", type=Path, metavar="DIR",
                     help="Verify both delivery directions and package a fresh Crosswind map")
prepare.add_argument("--prepare-cabins", type=Path, metavar="DIR",
                     help="Verify and package the three cabins with a morning weather checkpoint")
prepare.add_argument("--prepare-greenhouse", type=Path, metavar="DIR",
                     help="Check the two glasshouses in morning weather and package the survival save")
prepare.add_argument("--prepare-storm", type=Path, metavar="DIR",
                     help="Simulate the bay from day one and verify a natural shower after resuming the save")
prepare.add_argument("--prepare-flight", type=Path, metavar="DIR",
                     help="Verify the headland lift and crosswind range and package a morning survival save")
parser.add_argument("--greenhouse-trip", choices=[f"{sky}-{vent}" for sky in ("sun", "cloud", "calm")
                                                  for vent in ("shut", "open")],
                    help="Use --prepare-greenhouse for a 60 s manual vs automatic window test instead of packaging")
args = parser.parse_args()
if args.greenhouse_trip and not args.prepare_greenhouse:
    parser.error("--greenhouse-trip requires --prepare-greenhouse DIR")
prepare_dir = (args.prepare_flight or args.prepare_storm or args.prepare_greenhouse or args.prepare_cabins
               or args.prepare_crosswind or args.prepare_passage)
if args.room_cost and (prepare_dir or args.weather_origin or args.weather_days is not None
                       or args.front_days is not None or args.wind_seed is not None):
    parser.error("--room-cost needs a separate run")
if args.front_days is not None:
    if not 1 <= args.front_days <= 30 or prepare_dir or args.weather_origin or args.weather_days is not None or args.wind_only:
        parser.error("--front-days needs 1–30 days and optionally --wind-seed")
    if args.wind_seed is None:
        args.weather_origin = "natural"
if args.sailing_checkpoints:
    if args.wind_seed is None or args.front_days:
        parser.error("--sailing-checkpoints requires --wind-seed without --front-days")
    args.wind_only = True
if args.wind_only and args.wind_seed is None:
    parser.error("--wind-only requires --wind-seed")
if args.wind_seed is not None:
    if args.weather_origin or args.weather_days is not None or prepare_dir:
        parser.error("--wind-seed needs a separate run")
    if not -(1 << 63) <= args.wind_seed < (1 << 63) or args.wind_seed == 0:
        parser.error("Choose a nonzero signed 64-bit seed")
    args.weather_origin = "resource"
if prepare_dir:
    if args.weather_origin or args.weather_days is not None:
        parser.error("Map preparation is a separate run")
    args.weather_origin = "passage"
    prepare_dir = prepare_dir.resolve()
    mode = Path("aerodynamics4mc/weather/mode_minecraft_overworld.txt")
    if not (prepare_dir / mode).is_file() or (prepare_dir / mode).read_text().strip() != "natural":
        parser.error("Supply a newly generated natural map directory")
if args.weather_days is not None:
    if args.weather_origin or not 1 <= args.weather_days <= 30:
        parser.error("--weather-days needs 1–30 days and a separate run from --weather-origin")
    args.weather_origin = "natural"
variant = root / "versions/1.21.1-neoforge"
if not args.skip_build:
    subprocess.run([str(root / "gradlew"), ":1.21.1-neoforge:jar", ":1.21.1-neoforge:contentJar",
                    ":1.21.1-neoforge:createServerLaunchScript"], cwd=root, check=True)
properties = (root / "stonecutter.properties.toml").read_text()
version = re.search(r'^mod.version\s*=\s*"([^"]+)"', properties, re.MULTILINE)[1]
channel = re.search(r'^mod.channel_tag\s*=\s*"([^"]*)"', properties, re.MULTILINE)[1]
suffix = "" if os.environ.get("MOD_IS_RELEASE", "").lower() == "true" else "-SNAPSHOT"
artifact = variant / f"build/libs/aerodynamics4mc-{version}{channel}-neoforge+1.21.1{suffix}.jar"
if not artifact.is_file():
    raise SystemExit(f"Core jar missing; build first: {artifact}")
content = artifact.with_name(artifact.name.replace("aerodynamics4mc-", "aerodynamics4mc-content-", 1))
dev = variant / "build/moddev"
classpath = (dev / "serverRunClasspath.txt").read_text().splitlines()[1]
merged = next((dev / "artifacts").glob("neoforge-*-merged.jar"))
report_root = root / "build/reports" / ("weather-origin" if args.weather_origin else "coarse-grid-runtime")
report_root.mkdir(parents=True, exist_ok=True)
# Retain logs and source injection separately from all release artifacts and player saves.
work = Path(tempfile.mkdtemp(prefix="run-", dir=report_root))
classes, addon, server = work / "classes", work / "addon", work / "server"
classes.mkdir()
(addon / "META-INF").mkdir(parents=True)
(server / "mods").mkdir(parents=True)
shutil.copy2(content, server / "mods" / content.name)
compile_classpath = classpath + ":" + str(merged) + ":" + str(content)
checks = ["GreenhouseRuntimeTest", "RoomClimateRuntimeTest", "ContentRecipesRuntimeTest",
          "ChimneyRuntimeTest", "WindLineRuntimeTest", "FeatherRuntimeTest", "CoarseGridConcurrencyTest",
          "WeatherAtmosphereRuntimeTest", "WindSpeedRuntimeTest"]
sources = checks + ["SailingRuntimeTest", "WindTunnelRuntimeTest"]
if args.room_cost:
    checks = ["RoomCostBenchmark"]
    sources = checks + ["WindLineRuntimeTest", "WindTunnelRuntimeTest", "SailingRuntimeTest"]
elif args.front_days:
    checks = sources = ["WeatherFrontTrial"]
elif args.sailing_checkpoints:
    checks = sources = ["WindResourceRuntimeTest"]
elif args.wind_seed is not None:
    checks = ["WindResourceRuntimeTest", "ContentRecipesRuntimeTest"]
    sources = checks + ["SailingRuntimeTest", "WindTunnelRuntimeTest"]
elif args.weather_days or prepare_dir:
    checks = sources = ["WeatherDaysRuntimeTest"]
elif args.weather_origin == "worldgen":
    checks = sources = ["WorldgenWeatherRuntimeTest"]
elif args.weather_origin:
    checks = ["WeatherOriginProbe", "ThermalWeatherRuntimeTest"]
    sources = checks + ["SpatialWeatherRuntimeTest"]
subprocess.run(["javac", "-proc:none", "-cp", compile_classpath, "-d", str(classes),
                *(str(root / "tools/tests" / f"{name}.java") for name in sources)], check=True)
wrapper = work / "IssueTests.java"
wrapper.write_text('''package a4mc.issuetests;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import com.aerodynamics4mc.runtime.*;
@Mod("a4mc_issue_tests")
public class IssueTests {
 public IssueTests(){NeoForge.EVENT_BUS.addListener(this::started);}
 void started(ServerStartedEvent event){
  try {
   var level = event.getServer().overworld();
   // RUN_CHECKS
   java.nio.file.Files.writeString(java.nio.file.Path.of("result.txt"),"PASS\\n");
  }
  catch(Throwable e){e.printStackTrace();try{java.nio.file.Files.writeString(java.nio.file.Path.of("result.txt"),"FAIL: "+e);}catch(Exception ignored){}}
  event.getServer().halt(false);
 }
}
'''.replace('// RUN_CHECKS', '\n   '.join(f'{name}.run(level);' for name in checks)))
subprocess.run(["javac", "-proc:none", "-cp", compile_classpath + ":" + str(classes),
                "-d", str(addon), str(wrapper)], check=True)
(addon / "META-INF/neoforge.mods.toml").write_text('''modLoader="javafml"
loaderVersion="[4,)"
license="MIT"
[[mods]]
modId="a4mc_issue_tests"
version="1.0"
displayName="Coarse grid concurrency contracts"
''')
# The contract class uses package access; put it into the temporary core copy to avoid module split packages.
with zipfile.ZipFile(artifact) as source, zipfile.ZipFile(server / "mods/core.jar", "w", zipfile.ZIP_DEFLATED) as output:
    if len(source.namelist()) != len(set(source.namelist())):
        raise SystemExit(f"Duplicate entries in Core jar: {artifact}")
    for item in source.infolist():
        output.writestr(item, source.read(item))
    for item in classes.rglob("*.class"):
        output.write(item, item.relative_to(classes).as_posix())
subprocess.run(["jar", "cf", str(server / "mods/contracts.jar"), "-C", str(addon), "."], check=True)
# Load production jars, without leaking development classes or API dependencies into the mod loader.
clean = ":".join(p for p in classpath.split(":") if not any(x in p for x in
                 ("/build/classes/", "/build/resources/", "/build/generated/", "/api/build/libs/", "PacketHandler-")))
cp_file = work / "classpath.txt"
cp_file.write_text("-classpath\n" + clean)
(server / "eula.txt").write_text("eula=true\n")
port = 0 if args.weather_origin else 25579
properties = (f"online-mode=false\nserver-ip=127.0.0.1\nserver-port={port}\n"
              "view-distance=2\nsimulation-distance=2\n")
if args.wind_seed is not None:
    properties += f"level-seed={args.wind_seed}\ngamemode=survival\nmax-tick-time=-1\n"
elif args.weather_origin == "worldgen":
    properties += "level-seed=4803728757851384643\n"
else:
    properties += ('generate-structures=false\nlevel-type=minecraft:flat\n'
                   'generator-settings={"biome":"minecraft:plains","layers":'
                   '[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},'
                   '{"block":"minecraft:grass_block","height":1}]}\n')
(server / "server.properties").write_text(properties)
if (args.front_days and args.wind_seed is None) or args.weather_days or args.prepare_crosswind or args.prepare_storm or args.greenhouse_trip:
    # This fixture advances many days inside one synthetic server tick.
    with (server / "server.properties").open("a") as config:
        config.write("max-tick-time=-1\n")
if args.weather_origin == "flat":
    with (server / "server.properties").open("a") as config:
        config.write("level-seed=4803728757851384643\n")
elif prepare_dir:
    # Only the generated map data is needed. Never run in or modify the source.
    src = prepare_dir
    inputs = [Path("level.dat"), mode, *(file.relative_to(src) for file in sorted((src / "region").glob("*.mca")))]
    if len(inputs) == 2:
        parser.error("Missing map region files")
    for name in inputs:
        dest = server / "world" / name
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src / name, dest)
elif args.weather_origin in ("cove", "natural"):
    edition = "Natural" if args.weather_origin == "natural" else "Downpour"
    with zipfile.ZipFile(root / f"examples/windward-cove/Windward-Cove-{edition}.zip") as save:
        world = server / "world"
        for item in save.infolist():
            target = world / Path(item.filename).relative_to(f"Windward Cove - {edition}")
            if not target.resolve().is_relative_to(world.resolve()):
                raise ValueError(f"Unexpected map path: {item.filename}")
            if not item.is_dir():
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(save.read(item))
log = work / "console.log"
print(f"Running isolated server; report: {work}", flush=True)
vm = ["-Xmx1408m", "-XX:ActiveProcessorCount=3"] if args.wind_seed is not None else ["-Xmx2G"]
if args.front_days:
    vm.append(f"-Da4mc.test.frontDays={args.front_days}")
    if args.wind_seed is None:
        vm.append("-Da4mc.test.bay=true")
if args.prepare_flight:
    vm.append("-Da4mc.test.flight=true")
if args.prepare_storm:
    vm.append("-Da4mc.test.storm=true")
if args.greenhouse_trip:
    vm.extend(["-XX:ActiveProcessorCount=3", f"-Da4mc.test.trip={args.greenhouse_trip}"])
if args.prepare_greenhouse:
    vm.append("-Da4mc.test.greenhouse=true")
if args.prepare_cabins:
    vm.append("-Da4mc.test.cabins=true")
if args.prepare_crosswind:
    vm.append("-Da4mc.test.crosswind=true")
if args.wind_only:
    vm.append("-Da4mc.test.windOnly=true")
if args.sailing_checkpoints:
    vm.append("-Da4mc.test.sailing=true")
timeout = 900 if args.wind_seed is not None or args.prepare_storm or args.greenhouse_trip else 180 + 120 * (args.weather_days or 0)
if args.front_days:
    timeout = 480 + 240 * args.front_days
with log.open("w") as output:
    completed = subprocess.run(["java", *vm, f"-Da4mc.test.days={args.weather_days or 0}", "@" + str(cp_file), "@" + str(dev / "serverRunVmArgs.txt"),
                               "net.neoforged.devlaunch.Main", "@" + str(dev / "serverRunProgramArgs.txt"), "nogui"],
                              cwd=server, stdout=output, stderr=subprocess.STDOUT, check=False, timeout=timeout)
result = server / "result.txt"
if completed.returncode or not result.exists() or result.read_text().strip() != "PASS":
    print("\n".join(log.read_text().splitlines()[-50:]))
    raise SystemExit(f"Isolated server check failed; see {log}")
for line in log.read_text().splitlines():
    if line.startswith(("ORIGIN ", "THERMAL ", "RESOURCE ", "GARDEN_TRIP ", "COST tick ")) or any(tag in line for tag in ("GREENHOUSE_PASS", "ROOM_CLIMATE_PASS", "WIND_LINE_PASS", "CHIMNEY_PASS", "COARSE_GRID_", "CONTENT_RECIPES_PASS", "WIND_TUNNEL_PASS", "SAILING_PASS", "WORKSHOP_PASS")):
        print(line)
if args.front_days:
    subprocess.run([sys.executable, str(root / "tools/weather-front.py"), str(server),
                    "--output", str(work / "Gust-Front.html")], check=True)
elif args.weather_origin == "worldgen":
    # A transient load could disappear from the runtime chunk count. Also
    # check on disk, after shutdown, over both full background windows.
    for x, z in ((131072, -98304), (-163840, 196608)):
        for region in (server / "world/region").glob("r.*.*.mca"):
            _, rx, rz, _ = region.name.split(".")
            if abs(int(rx) - x // 512) <= 11 and abs(int(rz) - z // 512) <= 11:
                raise SystemExit(f"Unexpected remote chunk data: {region}")
    with (server / "terrain.csv").open(newline="") as csv_file:
        cells, frames = [], {}
        for row in csv.DictReader(csv_file):
            tick = int(row["tick"])
            cell = [int(float(row[key])) for key in ("x", "z", "height", "wet")]
            frame = frames.setdefault(tick, [])
            if tick == 0:
                cells.append(cell)
            elif cell != cells[len(frame)]:
                raise ValueError("Terrain coordinates changed between samples")
            frame.append([round(float(row[key]), 4) for key in ("east", "south", "airK", "surfaceK", "rainMmHour")])
    if list(frames) != list(range(0, 2049, 128)) or any(len(f) != 33 * 33 for f in frames.values()):
        raise ValueError("Missing samples in Overworld terrain report")
    report = work / "Overworld.html"
    template = (root / "tools/weather-terrain.html").read_text(encoding="utf-8")
    data = json.dumps({"cells": cells, "frames": frames}, allow_nan=False, separators=(",", ":"))
    report.write_text(template.replace("__DATA__", data), encoding="utf-8")
    print(f"Terrain samples and local wind: {server / 'terrain.csv'}")
    print(f"Overworld report: {report}")
print(f"PASS; report: {log}")

if args.weather_days:
    with (server / "coast.csv").open(newline="") as samples:
        rows = [{key: float(value) for key, value in row.items()} for row in csv.DictReader(samples)]
    journal = work / "Weather-Journal.html"
    template = (root / "tools/weather-journal.html").read_text(encoding="utf-8")
    journal.write_text(template.replace("__DATA__", json.dumps(rows, allow_nan=False, separators=(",", ":"))),
                       encoding="utf-8")
    print(f"Weather time series: {server / 'coast.csv'}")
    print(f"Weather journal: {journal}")
elif prepare_dir and not args.greenhouse_trip:
    edition = ("Flight" if args.prepare_flight else "Storm" if args.prepare_storm else "Greenhouse" if args.prepare_greenhouse else "Cabins" if args.prepare_cabins
               else "Crosswind" if args.prepare_crosswind else "Passage")
    package = work / f"Windward-Cove-{edition}.zip"
    with zipfile.ZipFile(package, "w", zipfile.ZIP_DEFLATED) as saved:
        for name in inputs:
            saved.write(src / name, f"Windward Cove - {edition}/{name}")
        saved.write(server / "long-run/morning.bin", f"Windward Cove - {edition}/aerodynamics4mc/weather/atmosphere_minecraft_overworld.bin")
    print(f"Prepared survival save: {package}")

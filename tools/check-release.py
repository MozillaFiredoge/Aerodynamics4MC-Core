#!/usr/bin/env python3
"""Verify collected release JARs and optionally stage the GitHub downloads."""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import sys
import tomllib
from pathlib import Path
from zipfile import BadZipFile, ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
TARGETS = ("neoforge+1.21.1", "neoforge+1.21.11", "fabric+1.21.11")
CREATE = "neoforge+1.21.1"
COMPAT = "aerodynamics4mc-compat-create-aeronautics"
X64 = ("linux-x86_64/libaero_lbm.so", "windows-x86_64/aero_lbm.dll")
ARM = ("linux-arm64/libaero_lbm.so", "macos-arm64/libaero_lbm.dylib")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def verify_native(path, data, symbols):
    require(len(data) > 100_000, f"Truncated library {path}")
    if path.endswith(".so"):
        machine = 183 if "arm64" in path else 62
        valid = data.startswith(b"\x7fELF\x02\x01") and int.from_bytes(data[18:20], "little") == machine
    elif path.endswith(".dll"):
        header = int.from_bytes(data[60:64], "little")
        valid = data.startswith(b"MZ") and data[header:header + 6] == b"PE\0\0\x64\x86"
    else:
        valid = data.startswith(b"\xcf\xfa\xed\xfe\x0c\0\0\x01")
    require(valid, f"Unexpected native architecture or file format in {path}")
    # Export names are present in PE, ELF and Mach-O even when debug symbols are stripped.
    missing = sorted(symbol for symbol in symbols if symbol + b"\0" not in data)
    require(not missing, f"{path} lacks {len(missing)} JNI names, first {missing[:1]}")
    return hashlib.sha256(data).hexdigest()


def verify_mod(jar, mod_id, version, target):
    loader, minecraft = target.split("+")
    if loader == "fabric":
        meta = json.loads(jar.read("fabric.mod.json"))
        actual = meta["id"], meta["version"]
        icon = meta["icon"]
        deps = meta["depends"]
        require("fabric-api" in deps, "Missing Fabric API dependency")
        core_version = f">={version}"
    else:
        meta = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
        mod, = meta["mods"]
        actual = mod["modId"], mod["version"]
        icon = mod["logoFile"]
        deps = {dep["modId"]: dep["versionRange"] for dep in meta["dependencies"][mod_id]
                if dep["type"] == "required"}
        core_version = f"[{version},)"
    require(actual == (mod_id, version), f"Unexpected mod metadata {actual}")
    require(icon == "assets/icon.png", f"Wrong icon path for {mod_id}")
    require(jar.read(icon) == (ROOT / "src/main/resources" / icon).read_bytes(),
            f"Stale mod icon in {mod_id} for {target}")
    require(deps["minecraft"] == minecraft, f"Wrong Minecraft dependency for {target}")
    if mod_id != "aerodynamics4mc":
        require(deps["aerodynamics4mc"] == core_version, "Wrong Core dependency")
    if mod_id.endswith("_content"):
        require("create" not in deps, "Create must remain optional in Content")
        if target == CREATE:
            require(any(dep["modId"] == "create" and dep["type"] == "optional"
                        for dep in meta["dependencies"][mod_id]), "Missing optional Create dependency")
    if mod_id == COMPAT.replace("-", "_"):
        for dependency in ("neoforge", "create", "sable", "simulated", "aeronautics"):
            require(dependency in deps, f"Compat must require {dependency}")
    names = jar.namelist()
    require(len(names) == len(set(names)), "Duplicate entries")
    require(not any(n.endswith(("RuntimeTest.class", "RoomCostBenchmark.class")) for n in names), "Test code in mod")
    require(jar.testzip() is None, "CRC failure")


def verify_compat(root, version):
    suffix = f"{version}-{CREATE}"
    prefix = "com/aerodynamics4mc/compat/createaeronautics/"
    with ZipFile(root / f"{COMPAT}-{suffix}.jar") as jar:
        verify_mod(jar, COMPAT.replace("-", "_"), version, CREATE)
        for name in ("StructureWind", "WindSurfaces", "ShipInstruments", "ShipJets", "CruiseAssist"):
            jar.getinfo(prefix + name + ".class")
        require(not any(name.endswith(".jar") or (name.endswith(".class") and not name.startswith(prefix))
                        for name in jar.namelist()), "Unexpected code embedded in Compat")
    with ZipFile(root / f"{COMPAT}-{suffix}-sources.jar") as sources:
        sources.getinfo(prefix + "CruiseAssist.java")
        require(sources.testzip() is None, "Compat sources CRC failure")


def stage_assets(root, version, destination):
    # Stage into a separate directory so no unrelated file can join the upload.
    destination.mkdir(parents=True, exist_ok=True)
    require(not any(destination.iterdir()), f"Use an empty output directory: {destination}")
    for jar in root.glob("*.jar"):
        shutil.copyfile(jar, destination / jar.name)
    for target in TARGETS:
        # Only the two gameplay JARs belong in a general-purpose download.
        path = destination / f"Aerodynamics4MC-{version}-{target.replace('+', '-')}.zip"
        with ZipFile(path, "x") as bundle:
            for part in ("", "-content"):
                name = f"aerodynamics4mc{part}-{version}-{target}.jar"
                bundle.writestr(ZipInfo(name), (destination / name).read_bytes())
    subprocess.run([sys.executable, ROOT / "tools/package-windward-cove.py",
                    "--directory", root, "--output", destination], check=True)
    hashes = [f"{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}\n" for p in sorted(destination.iterdir())]
    (destination / "SHA256SUMS.txt").write_text("".join(hashes), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--all-natives", action="store_true", help="Require Linux and macOS ARM64 as well as x64")
    parser.add_argument("--directory", type=Path, help="Override build/libs/<release version>")
    parser.add_argument("--stage", type=Path, help="Stage JARs, gameplay ZIPs, demo packs and checksums in an empty directory")
    args = parser.parse_args()
    mod = tomllib.loads((ROOT / "stonecutter.properties.toml").read_text())["mod"]
    version = mod["version"] + mod["channel_tag"]
    root = args.directory or ROOT / "build/libs" / version
    expected = {f"aerodynamics4mc{part}-{version}-{target}{classifier}.jar"
                for target in TARGETS for part, classifier in (
                    ("", ""), ("", "-sources"), ("", "-javadoc"), ("-content", ""), ("-content", "-sources"))}
    expected.update(f"{COMPAT}-{version}-{CREATE}{classifier}.jar" for classifier in ("", "-sources"))
    actual = {path.name for path in root.glob("*.jar")}
    if actual != expected:
        raise SystemExit(f"Wrong release files in {root}. Missing: {sorted(expected - actual)}. "
                         f"Unexpected: {sorted(actual - expected)}")
    required = X64 + ARM if args.all_natives else X64
    symbols = {name for file in (ROOT / "native/src").glob("*.cpp")
               for name in re.findall(rb"\bJava_com_aerodynamics4mc_\w+", file.read_bytes())}
    require(symbols, "No JNI declarations found")
    hashes = {}
    for target in TARGETS:
        suffix = f"{version}-{target}"
        try:
            with ZipFile(root / f"aerodynamics4mc-{suffix}.jar") as core:
                verify_mod(core, "aerodynamics4mc", version, target)
                core.getinfo("com/aerodynamics4mc/ModTemplate.class")
                core.getinfo("com/aerodynamics4mc/client/WindLabCommands.class")
                core.getinfo("com/aerodynamics4mc/runtime/TunnelWorker.class")
                for resource in ("tunnel.html", "tunnel.js", "tunnel-mesh.js"):
                    core.getinfo("aerodynamics4mc/" + resource)
                require("com/aerodynamics4mc/block/RoomClimate.class" not in core.namelist(), "Content in Core")
                require(not any("/windworks/" in n for n in core.namelist()), "Create integration in Core")
                mixins = json.loads(core.read("aerodynamics4mc.mixins.json"))
                require("RoomBlockChangeMixin" in mixins["mixins"], "Missing room invalidation hook")
                for path in required:
                    digest = verify_native(path, core.read("natives/" + path), symbols)
                    require(hashes.setdefault(path, digest) == digest, f"Inconsistent libraries for {path}")
            with ZipFile(root / f"aerodynamics4mc-content-{suffix}.jar") as content:
                verify_mod(content, "aerodynamics4mc_content", version, target)
                content.getinfo("com/aerodynamics4mc/block/RoomClimate.class")
                content.getinfo("com/aerodynamics4mc/block/WindDialBlockEntity.class")
                content.getinfo("com/aerodynamics4mc/officialcontent/client/WindDialRenderer.class")
                for recipe in ("fan", "wind_meter", "wind_dial", "sailboat"):
                    json.loads(content.read(f"data/aerodynamics4mc/recipe/{recipe}.json"))
                for name in ("com/aerodynamics4mc/windworks/WindPowerBearingBlockEntity.class",
                             "com/aerodynamics4mc/windworks/RotorField.class",
                             "com/aerodynamics4mc/windworks/WindSiteReadout.class",
                             "com/aerodynamics4mc/windworks/WindFlywheelBlockEntity.class",
                             "com/aerodynamics4mc/windworks/client/WindFlywheelRenderer.class",
                             "data/aerodynamics4mc/recipe/wind_flywheel.json",
                             "assets/aerodynamics4mc/blockstates/wind_flywheel.json",
                             "assets/aerodynamics4mc/textures/block/wind_flywheel_gauge.png",
                             "com/aerodynamics4mc/windworks/client/WindworksClient.class",
                             "data/aerodynamics4mc/recipe/wind_power_bearing.json",
                             "assets/aerodynamics4mc/blockstates/wind_power_bearing.json"):
                    require((name in content.namelist()) == (target == CREATE),
                            f"Incorrect Create integration scope for {name}")
                require(not any(n.endswith(".jar") or n.startswith("com/simibubi/") for n in content.namelist()),
                        "Third-party mod embedded in Content")
            with ZipFile(root / f"aerodynamics4mc-{suffix}-sources.jar") as sources:
                sources.getinfo("com/aerodynamics4mc/ModTemplate.java")
                require(sources.testzip() is None, "Sources CRC failure")
            with ZipFile(root / f"aerodynamics4mc-content-{suffix}-sources.jar") as sources:
                sources.getinfo("com/aerodynamics4mc/block/WindDialBlock.java")
                require(sources.testzip() is None, "Content sources CRC failure")
            with ZipFile(root / f"aerodynamics4mc-{suffix}-javadoc.jar") as docs:
                require(docs.testzip() is None, "Javadoc CRC failure")
            if target == CREATE:
                verify_compat(root, version)
        except (BadZipFile, OSError, ValueError, KeyError) as error:
            raise SystemExit(f"FAIL {suffix} - {error}") from error
        extra = ", Create Aeronautics Compat" if target == CREATE else ""
        print(f"PASS {suffix} - Core, Content{extra}, sources, {len(required)} native libraries")
    if args.stage:
        stage_assets(root, version, args.stage)


if __name__ == "__main__":
    main()

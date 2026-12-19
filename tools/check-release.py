#!/usr/bin/env python3
"""Check the actual Core and Content jars that the release jobs will upload."""
import argparse
import hashlib
import json
import re
import tomllib
from pathlib import Path
from zipfile import BadZipFile, ZipFile

ROOT = Path(__file__).resolve().parents[1]
TARGETS = ("neoforge+1.21.1", "neoforge+1.21.11", "fabric+1.21.11")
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
    if mod_id.endswith("_content"):
        require(deps["aerodynamics4mc"] == core_version, "Wrong Core dependency")
    names = jar.namelist()
    require(len(names) == len(set(names)), "Duplicate entries")
    require(not any(n.endswith(("RuntimeTest.class", "RoomCostBenchmark.class")) for n in names), "Test code in mod")
    require(jar.testzip() is None, "CRC failure")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--all-natives", action="store_true", help="Require Linux and macOS ARM64 as well as x64")
    parser.add_argument("--directory", type=Path, help="Override build/libs/<release version>")
    args = parser.parse_args()
    mod = tomllib.loads((ROOT / "stonecutter.properties.toml").read_text())["mod"]
    version = mod["version"] + mod["channel_tag"]
    root = args.directory or ROOT / "build/libs" / version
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
                mixins = json.loads(core.read("aerodynamics4mc.mixins.json"))
                require("RoomBlockChangeMixin" in mixins["mixins"], "Missing room invalidation hook")
                for path in required:
                    digest = verify_native(path, core.read("natives/" + path), symbols)
                    require(hashes.setdefault(path, digest) == digest, f"Inconsistent libraries for {path}")
            with ZipFile(root / f"aerodynamics4mc-content-{suffix}.jar") as content:
                verify_mod(content, "aerodynamics4mc_content", version, target)
                content.getinfo("com/aerodynamics4mc/block/RoomClimate.class")
                for recipe in ("fan", "wind_meter", "sailboat"):
                    json.loads(content.read(f"data/aerodynamics4mc/recipe/{recipe}.json"))
            with ZipFile(root / f"aerodynamics4mc-{suffix}-sources.jar") as sources:
                sources.getinfo("com/aerodynamics4mc/ModTemplate.java")
                require(sources.testzip() is None, "Sources CRC failure")
        except (BadZipFile, OSError, ValueError, KeyError) as error:
            raise SystemExit(f"FAIL {suffix} - {error}") from error
        print(f"PASS {suffix} - Core, Content, sources, {len(required)} native libraries")


if __name__ == "__main__":
    main()

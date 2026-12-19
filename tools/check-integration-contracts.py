#!/usr/bin/env python3
"""Check climate, airflow, terrain API and particle rules without Minecraft using JDK 17+."""
import subprocess
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[1]
sources = list((root / "api/src/main/java").rglob("*.java"))
sources += [root / "tools/tests/AeroTerrainApiContractTest.java"]
sources += [root / "tools/tests/AeroAtmosphereApiContractTest.java",
            root / "tools/tests/WindLimitsContractTest.java",
            root / "src/main/java/com/aerodynamics4mc/runtime/CoarseGridLayout.java",
            root / "tools/tests/CoarseGridLayoutContractTest.java",
            root / "src/main/java/com/aerodynamics4mc/runtime/MoistAtmosphere.java",
            root / "src/main/java/com/aerodynamics4mc/runtime/ColdPool.java",
            root / "tools/tests/MoistAtmosphereTest.java",
            root / "tools/tests/ColdPoolTest.java",
            root / "tools/tests/ThermalClimateTest.java"]
sources += [root / "src/content/java/com/aerodynamics4mc/vehicle/AirResponse.java",
            root / "tools/tests/AirResponseTest.java",
            root / "src/compatCreateAeronautics/java/com/aerodynamics4mc/compat/createaeronautics/CruiseAssist.java",
            root / "tools/tests/CruiseAssistTest.java",
            root / "src/content/java/com/aerodynamics4mc/block/FlightWind.java",
            root / "tools/tests/FlightWindTest.java",
            root / "src/content/java/com/aerodynamics4mc/block/WindPressure.java",
            root / "tools/tests/WindPressureTest.java",
            root / "src/contentCreate/java/com/aerodynamics4mc/windworks/RotorPower.java",
            root / "tools/tests/RotorPowerTest.java",
            root / "src/contentCreate/java/com/aerodynamics4mc/windworks/RotorField.java",
            root / "tools/tests/RotorFieldTest.java",
            root / "src/contentCreate/java/com/aerodynamics4mc/windworks/FlywheelReserve.java",
            root / "tools/tests/FlywheelReserveTest.java",
            root / "src/content/java/com/aerodynamics4mc/block/RoomHeat.java",
            root / "tools/tests/RoomHeatTest.java",
            root / "src/client/java/com/aerodynamics4mc/client/CourseWind.java",
            root / "tools/tests/CourseWindTest.java",
            root / "src/client/java/com/aerodynamics4mc/client/ParticleWindRules.java",
            root / "tools/tests/ParticleWindRulesContractTest.java"]
runtime = root / "src/main/java/com/aerodynamics4mc/runtime"
sources += [runtime / f"{name}.java" for name in (
    "AerodynamicSolver", "NativeLibraryLoader", "NativeSimulationBridge",
    "TunnelExperiment", "TunnelGrid", "TunnelWorker")]
sources.append(root / "tools/tests/OfflineTunnelTest.java")
with tempfile.TemporaryDirectory(prefix="a4mc-contracts-") as output:
    subprocess.run(["javac", "--release", "17", "-d", output, *map(str, sources)], check=True)
    for test in ["com.aerodynamics4mc.api.AeroTerrainApiContractTest",
                 "com.aerodynamics4mc.api.AeroAtmosphereApiContractTest",
                 "com.aerodynamics4mc.api.WindLimitsContractTest",
                 "com.aerodynamics4mc.runtime.CoarseGridLayoutContractTest",
                 "com.aerodynamics4mc.runtime.OfflineTunnelTest",
                 "com.aerodynamics4mc.runtime.MoistAtmosphereTest",
                 "com.aerodynamics4mc.runtime.ColdPoolTest",
                 "com.aerodynamics4mc.runtime.ThermalClimateTest",
                 "com.aerodynamics4mc.vehicle.AirResponseTest",
                 "com.aerodynamics4mc.compat.createaeronautics.CruiseAssistTest",
                 "com.aerodynamics4mc.block.FlightWindTest",
                 "com.aerodynamics4mc.block.WindPressureTest",
                 "com.aerodynamics4mc.windworks.RotorPowerTest",
                 "com.aerodynamics4mc.windworks.RotorFieldTest",
                 "com.aerodynamics4mc.windworks.FlywheelReserveTest",
                 "com.aerodynamics4mc.block.RoomHeatTest",
                 "com.aerodynamics4mc.client.CourseWindTest",
                 "com.aerodynamics4mc.client.ParticleWindRulesContractTest"]:
        subprocess.run(["java", "-cp", output, test], check=True)

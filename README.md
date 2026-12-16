![logo](docs/dsotm_v20_ca_blue_grid.png)

[![Build Status](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml)
[![Native Matrix](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Modrinth downloads](https://img.shields.io/modrinth/dt/aerodynamics4mc?logo=modrinth&color=242629&labelColor=5CA424)](https://modrinth.com/mod/aerodynamics4mc)

> Send an item down a wind tunnel, then flip a lever to blow it into a different hopper. Measure the jet, improve the ductwork, or head out to sea and catch the wind in a sailboat.

| Open fan · 1.70 m/s | Two duct rings · 2.58 m/s |
| --- | --- |
| ![In-game wind meter reading at the marked probe. The lamp beyond eight redstone dust is dark.](docs/wind-tunnel-open.png) | ![The same fan, probe and circuit with two copper rings. The lamp is lit.](docs/wind-tunnel-ducted.png) |

## Installation

For the wind tunnel, instruments and sailboat, install **Core** (`aerodynamics4mc-…jar`) and **Content** (`aerodynamics4mc-content-…jar`) for the same Minecraft version, loader and mod release. Put both in the instance’s `mods/` folder. For multiplayer, install the matching pair on the server and each client. Published releases are listed on [Modrinth](https://modrinth.com/mod/aerodynamics4mc/versions).

| Minecraft | Loader | What to install for gameplay |
| --- | --- | --- |
| 1.21.1 | NeoForge | Core + Content |
| 1.21.11 | NeoForge | Core + Content |
| 1.21.11 | Fabric | Fabric API + Core + Content |

Core alone provides weather and the wind API for other mods. The separate Create Aeronautics compatibility JAR is for NeoForge 1.21.1 packs running Sable, Simulated and Aeronautics. Update clients and server together for 0.3.0. This version changes the weather encoding and adds fan and probe block states.

## Your first wind tunnel

The 0.3.0 experiment needs one fan, a wind meter and 16 ducts. A turbine probe and eight redstone dust let you turn the measurement into a circuit.

1. Place a support block on the floor. Set the fan on top while looking horizontally in the direction you want the wind to blow. Give its bladed face a clear run of four air blocks. Empty-hand use switches the fan on or off.
2. Mark the floor under the **fourth air block**. Use the meter on the mark’s top face. The spark marks the sample point. A single fan gives about **1.70 m/s** here. The second number on the meter shows the local weather wind.
3. At the first and second air blocks, build one upright 3×3 ring per block. Each ring uses eight ducts with an open centre. Measure at the original mark again to get **2.58 m/s** and the *Hold That Breeze* advancement.
4. Remove the top middle duct from either ring. The same point now reads **2.43 m/s**. Plug the centre with a solid block or switch off the fan to bring the fan reading to zero.

The arrangement viewed from the side, with the two ring centres left open

```text
        duct   duct
fan →   air    air    air    sample
        duct   duct           probe
         1      2      3        4
```

For a redstone readout, replace the marked floor block with a turbine probe. Sneak-use it with an empty hand to select wind tunnel mode. Its target face samples the air directly above it once a second. The open setup outputs **6/15**. With two rings it outputs **10/15**, enough to light a lamp at the end of eight dust. The probe’s original weather turbine mode is available by toggling again.

The server estimates fan flow along a straight centreline up to 20 blocks long, using the open air path and the eight wall positions around each section. The handheld and fixed instruments use this same model in singleplayer and multiplayer. The optional client CFD solver supplies local airflow visualization. The experiment works with that solver switched off.

## Build a fan-powered delivery line

[Watch the workshop in action](examples/windward-cove/preview/workshop.mp4) · [Download the Windward Cove workshop](examples/windward-cove/Windward-Cove-Workshop.zip)

Place a fan at floor level facing along a row of solid blocks. Throw an item in front of it or put a dropper pointing down into the first air block. Put a hopper in the floor under the **fifth** air block. The fan pushes the loose item into the hopper. It leaves players, mobs and stored items alone.

- **Switch the line.** Use the fan with an empty hand to start or stop it. Sneak-use with an empty hand to switch to redstone control. Any positive signal runs it at full speed. Sneak-use again to keep the current state under manual control. Existing fans stay in manual mode.
- **Extend the line.** Grounded items need at least 1.25 m/s to slide. On ordinary stone a free jet stalls around block six. Try a hopper at block nine, then build three duct rings around blocks two through four. A full clear or stained glass block directly beside the bore can replace one of the eight ducts in each ring. Leave the corners intact. Panes leave a gap.
- **Divert the next item.** Aim a second fan across block seven from one block away. Put a hopper four blocks down that branch. Switch the side fan on to turn the next delivery into the branch. Opposing jets can cancel. Upward jets can also lift loose items.
- **See what arrived.** Put a probe in the floor in tunnel mode to read airflow. Use a comparator on the receiving barrel to light a separate lamp while it holds cargo. Stop the fan mid-delivery, then restore power to send the same item on its way.

The server applies the measured fan velocity to ordinary dropped items every two ticks. Stacks keep their normal pickup, merging and despawn rules. A solid obstruction or liquid stops the jet. The example uses a flat stone floor and the default fan speed. Slippery floors, a running throw or a full hopper can change where items stop.

## Survival recipes

Picking up the ingredient in the second column unlocks the recipe in the crafting table’s recipe book.

| Craft | Unlock ingredient | 3×3 crafting table |
| --- | --- | --- |
| Sailboat | White wool | White wool at the top centre, a stick in the centre, any three planks across the bottom |
| Wind meter | Compass | Compass in the centre, eight feathers around it |
| Meteorological map | Wind meter | Wind meter in the centre, eight sheets of paper around it |
| Fan | Redstone dust | Redstone dust in the centre, iron ingots above and below, any planks on either side |
| 8 ducts | Copper ingot | Four copper ingots, one on each side of an empty centre |
| Wind turbine probe | Redstone torch | One redstone torch centred above a row of three copper ingots |
| Wind vane | Feather | A feather followed by two iron nuggets in a row, with a stick under the middle nugget |

## Your first sail

Place a sailboat on open water and board it. Tap **W** to hoist the sail, then let go and steer with **A/D**. The top-left arrow points downwind, with the bow always up. Use it to pick a course. The yellow pennant shows the wind you feel as the boat moves, so it can point a different way as you pick up speed. Try putting the arrow across the dial for a fast reach. Sail 20 blocks under wind power in one leg to earn *Catch the Wind*.

| Default controls | What happens |
| --- | --- |
| Tap W | Hoist the sail with automatic trim, or switch back to automatic trim |
| Hold W | Paddle when the wind cannot get you moving |
| A / D | Tap for a small correction or hold for a tighter turn. You can steer from rest |
| Z / X | Pull the sail in / let it out. Match the white marker to the gold target for extra speed |
| S | Lower the sail and slow down. Hold to brake harder |

If the bow points directly into the wind, steer diagonally and zigzag toward your destination. In a lull, hold forward to row. Dismounting from the helm lowers the sail. The controls follow your movement bindings and the two trim keys can be rebound under Gameplay.

[Watch the lighthouse run](examples/windward-cove/preview/sailing.mp4) or [try the marked channel in Windward Cove](examples/windward-cove/README.md). The boat takes its wind from the server. Local cinematic previews have no effect on the rig or your speed. Update Content on the server and clients together for the new sail control channel and synced sail state.

## Watch rain cross the bay

[Watch the downpour with sound](examples/windward-cove/preview/downpour.mp4) · [Download the Windward Cove rain preview](examples/windward-cove/Windward-Cove-Downpour.zip)

In the single-player save, right-click the sign in front of the porch and turn slightly right. Watch the lighthouse fade while the beach is still dry. Walk out toward the pier, then step inside the house and listen at the window.

The 75-second preview is local to the host. Use `/aero_downpour` in a single-player Overworld to replay it from your current position. The band moves north. In a commands-enabled world, `/aero cinematic clear` stops it early. The boat and instruments continue to use the measured wind. In ordinary play, the rain effects follow live weather. For the full water and mist effects, try it with shader packs off.

## Lift cargo with a campfire

[Try the twin chimneys](examples/windward-cove/Windward-Cove-Stacks.zip) · [Measure wind on a ridge](examples/windward-cove/Windward-Cove-Ridge.zip) · [Building instructions and measurements (中文)](docs/phase1-field-trials.md)

![Two glazed chimneys with intake lamps and an elevated unloading platform](examples/windward-cove/preview/stacks.png)

These two peaceful survival saves use the **Phase 1 preview** of Core and Content. Extract one into `saves`. Both start in calm air with natural weather enabled. The instructions on the signs are in Chinese. Use a separate copy for each Minecraft version.

* **Twin chimneys.** Use the meter on the red target under each opening. Press the button on the tall chimney with an empty hand and step back. Look for a copper ingot in the glass shaft. A horizontal fan at the rim sends it into a hopper. The lamp under the upper deck lights when the barrel receives cargo. Block the intake and compare the readings.
* **Ridge.** Use the meter outdoors by the flag, then inside the cabin. Watch the smoke, pennant and vane as the day progresses. A roof and solid walls can shelter the meter even when the weather map shows wind in the area.

In any world with Content installed, use a wind meter on a campfire for instructions. Leave a 1×1 shaft above a lit campfire. Enclose it with full blocks for 3–16 courses. Leave one side inlet in the first course, with two clear blocks extending out from the shaft. Leave the top open. Place a probe directly below the inlet and sneak-use it with an empty hand to select tunnel mode. The chimney works in calm weather. It lifts dropped items when the updraft is strong enough. It does not set the outdoor wind.

## Sail the mail route

[Download Windward Cove – 海上邮路](examples/windward-cove/Windward-Cove-Passage.zip) · [Route and controls (中文)](examples/windward-cove/README.md) · [Weather model and tests (中文)](docs/thermal-weather.md)

![Copper-roofed post office at the end of the yellow course](examples/windward-cove/preview/passage.png)

Install the matching 0.3 preview Core and Content jars. Extract the save into `saves`. The map is in 1.21.1 format. Use a separate copy for 1.21.11. This peaceful survival world starts with a boat, a wind meter, a weather map and a shipment of copper. Daylight advances. The save includes the late morning breeze, computed on this map from still air at sunrise to tick 5500.

1. Use the weather map while looking into open air. Arrows point downwind. Pick a cell southeast of the gold dot for the heading, approximate distance between cell centres and the lowest sampled wind speed along the straight line at the selected altitude. A warning flags weak or opposing winds. This is a snapshot. Check shallows and local shelter in person. Keys **1–5** switch fields, **− / +** change scale and **Page Up / Page Down** change altitude.
2. Launch at the pier. Follow the **yellow** pairs to the copper roof at **X 108, Z 76**. In light air, hold W to paddle. Put one copper ingot in the left barrel and take the amethyst receipt from the right. Retrieve the copper to reset the circuit. The comparator detects any item.
3. Sail home. At the workshop east of the cottage (**X 10, Z −7**), put the receipt in the high intake barrel, turn on the main fan and press the button. Leave the side fan off and watch the blue destination lamp.

## Watch a sea breeze form

[Get the fixed-noon weather station](examples/windward-cove/Windward-Cove-Natural.zip) · [Early prototype recording](examples/windward-cove/preview/natural.mp4)

In either save, use the meter outdoors to compare the ground and air temperatures as the wind builds. Sneak-use for the water fraction, stored soil water, pressure and cloud water. The older video shows a wetter starting atmosphere. A fresh world can now stay dry for several days.

Natural weather works in an existing world. No custom generator, new seed or pregeneration is required. The server samples already loaded blocks, including player edits. For unseen terrain it estimates elevation and surface type from the world's own generator without requesting chunks. An uninterrupted flat grass plain can stay calm. Add a lake and its different heating rate can create a breeze.

The experimental two-layer model runs on the server CPU. Daytime heating and nighttime cooling balance over a clear day at the reference temperature. A coast can develop an onshore breeze by day and an offshore breeze at night. Nearby players share weather. Up to four separated areas per dimension can run at once. Departing areas retain surveyed terrain, heat, wind and moisture. Returning after a long trip weakens old gusts and allows a short catch-up. Unattended regions have no continuous simulation. See [weather storage, limitations and reproducible tests](docs/thermal-weather.md).

Other saves default to `classic`. With admin permission, use `/aero weather observe` to run the model alongside ordinary weather, then `/aero weather` to compare readings. Use `/aero weather natural` to drive local weather, sailing and instruments or `/aero weather classic` to pause the simulation. The selection takes effect on the next refresh. Back up the world's `aerodynamics4mc/weather/` directory with the rest of your save. Each dimension has a mode file, a versioned atmosphere snapshot, a rotating backup and sparse regional history. History grows as you explore. The model leaves the vanilla global weather cycle alone.

## Wind sampling API for mod developers

Core supplies the API at runtime. Add the standalone API to your mod’s compile classpath. The examples below work with the published 0.2.3 artifact.

```kotlin
repositories {
    maven("https://mozillafiredoge.github.io/Aerodynamics4MC-Core/maven/")
}

dependencies {
    compileOnly("io.github.mozillafiredoge:aerodynamics4mc-api:0.2.3")
}
```

The public API uses Minecraft-free `A4mc*` value types. Declare Core as a runtime dependency in your mod metadata when your mod requires wind sampling.

**Server-side gameplay sampling**

Pass block coordinates from your server tick. The returned velocities are in metres per second.

```java
import com.aerodynamics4mc.api.A4mcBlockPos;
import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.A4mcVec3;
import com.aerodynamics4mc.api.A4mcWorldRef;
import com.aerodynamics4mc.api.AeroWindApi;
import com.aerodynamics4mc.api.GameplayWindSample;
import com.aerodynamics4mc.api.SamplePolicy;

A4mcWorldRef world = A4mcWorldRef.server(A4mcId.of("minecraft", "overworld"));
A4mcBlockPos position = A4mcBlockPos.of(x, y, z);

GameplayWindSample wind = AeroWindApi.sampleGameplay(
    world,
    position,
    SamplePolicy.GAMEPLAY_SERVER_ONLY
);

if (wind.isTrustedForGameplay()) {
    A4mcVec3 mean = wind.meanVelocityVector();
    A4mcVec3 effective = wind.effectiveVelocityVector();
    float turbulence = wind.turbulenceIntensity();
}
```

**Client-side visual sampling**

```java
import com.aerodynamics4mc.api.A4mcId;
import com.aerodynamics4mc.api.A4mcVec3;
import com.aerodynamics4mc.api.A4mcWorldRef;
import com.aerodynamics4mc.api.AeroWindSample;
import com.aerodynamics4mc.api.SamplePolicy;
import com.aerodynamics4mc.api.client.AeroClientWindApi;

A4mcWorldRef world = A4mcWorldRef.client(A4mcId.of("minecraft", "overworld"));
A4mcVec3 position = A4mcVec3.of(x, y, z);

AeroWindSample sample = AeroClientWindApi.sample(
    world,
    position,
    SamplePolicy.CLIENT_LOCAL_PREFERRED
);
A4mcVec3 visualDrift = sample.effectiveVelocityVector();
```

**Integration examples**

- Aircraft, airships, turbines, gameplay logic → `AeroWindApi.sampleGameplay(...)` + `isTrustedForGameplay()` check.
- Built-in example → place a **Wind Turbine Probe** to see `GameplayWindSample` become redstone output.
- Client particles (smoke, steam, dust) → `SamplePolicy.CLIENT_LOCAL_PREFERRED`.
- Engineering overlays and diagnostics → `AeroWindApi.sample(...)` + `SamplePolicy.VISUAL_LOCAL_FIRST`.
- If your mod is intentionally tied to the same Aerodynamics4MC Minecraft build, the main mod also exposes `com.aerodynamics4mc.api.minecraft.*` bridge helpers for Minecraft `Level`, `Player`, `BlockPos`, and `Vec3`. Cross-version integrations should prefer the pure `A4mc*` API.

See the [wind sampling API contract](docs/wind-sampling-api.md) for sample sources, validity and threading.

<p align="center">
  <img src="docs/airfoil_GUI.gif" width="48%" alt="Airfoil test visualization"/>
  <img src="docs/flight_test_UI.gif" width="48%" alt="Flight test instrumentation"/>
</p>

---

## Building from source

Run `./gradlew buildAndCollect` to build all supported targets. The Core and Content JARs are collected under `build/libs/<version>/`.

The 0.3.0 Core JARs include native solver libraries for Windows x86-64 and Linux x86-64. To build the solver yourself, run the following from the repository root. Toolchain and OpenCL options are in the [native build guide](native/README.md).

```bash
cmake -S native -B native/build
cmake --build native/build -j
```

---

## ⚠️ Known Boundaries

| Scenario                       | Current State                                          |
|--------------------------------|--------------------------------------------------------|
| Near‑sonic aircraft            | Not supported by the in‑game solver.                   |
| Dynamic propeller geometry     | Not in the public wind‑tunnel API.                     |
| Multiplayer L2 feedback        | Requires future validation/aggregation design.         |
| Server‑authoritative L2        | Not the default path; diagnostic use only.             |
| Voxel‑to‑airfoil design        | Out of scope for the runtime API.                      |

For Create:Aeronautics‑style integration, use `SERVER_COARSE_ONLY` for world wind and a separate vehicle‑relative aerodynamic model for wing/propeller coefficients.

---

## 📚 Documentation Map

**Wind system (start here):**

| Document                                                              | Purpose                                    |
|-----------------------------------------------------------------------|--------------------------------------------|
| 📘 [`docs/wind-system-overview.md`](docs/wind-system-overview.md)     | **Authoritative wind‑system overview**     |
| [`docs/release-roadmap.md`](docs/release-roadmap.md)                  | Release roadmap and version boundaries     |
| [`docs/vnext-cinematic-weather-update.md`](docs/vnext-cinematic-weather-update.md) | Current vNext visual-weather plan |
| [`docs/vnext-sailing-prototype.md`](docs/vnext-sailing-prototype.md) | Current vNext wind-powered vehicle prototype |
| [`docs/wind-sampling-api.md`](docs/wind-sampling-api.md)             | Public sampling API contract               |
| [`docs/world-scale-weather-design.md`](docs/world-scale-weather-design.md) | Driver phenomenology (older naming)   |
| [`docs/wind-shear-weather-roadmap.md`](docs/wind-shear-weather-roadmap.md) | ABL / wind‑shear roadmap             |
| [`docs/player-facing-wind-design.md`](docs/player-facing-wind-design.md) | Product philosophy                     |

**Native solver:**

| Document                                                                   | Purpose                      |
|----------------------------------------------------------------------------|------------------------------|
| [`native/README.md`](native/README.md)                                     | Native build details         |
| [`docs/native-jni-interface-reference.md`](docs/native-jni-interface-reference.md) | JNI / channel‑layout ref |
| [`docs/native-physics-engine-todo.md`](docs/native-physics-engine-todo.md) | Native solver to‑do          |
| [`native/docs/wind_tunnel_solver_api.md`](native/docs/wind_tunnel_solver_api.md) | Standalone C ABI        |

**Integration & legacy:**

| Document                                                                         | Purpose                        |
|----------------------------------------------------------------------------------|--------------------------------|
| [`docs/shaderpack-wind-compat-design.md`](docs/shaderpack-wind-compat-design.md) | Iris / BSL bridge design       |
| [`docs/on-demand-l2-prefetch-design.md`](docs/on-demand-l2-prefetch-design.md)   | Brick‑prefetch (aspirational)  |
| [`docs/local-air-patch-design.md`](docs/local-air-patch-design.md)               | Legacy patch concept (deprecated) |
| [`docs/phase2-completion-log.md`](docs/phase2-completion-log.md) etc.            | Historical milestones          |

---

## 📄 License

Released under the [MIT license](LICENSE).

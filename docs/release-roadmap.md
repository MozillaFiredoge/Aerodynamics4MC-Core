# Aerodynamics4MC Release Roadmap

This document is the release-facing roadmap for Aerodynamics4MC. It defines what the mod is, what the public API should promise, and how future work should be prioritized.

## 1.1.0 — Natural weather and Create

[Player notes](releases/1.1.0.md) · [Release checks](release-1.1-qa.md)

Natural weather starts automatically in every dimension without a saved mode. Explicit choices survive upgrades. See the [weather guide](thermal-weather.md) for mode selection and storage.

The [Create integration](create-wind-zh.md) on NeoForge 1.21.1 includes ten playable saves. Three use just Core, Content and Create. In [Windworks](../examples/windward-cove/Windward-Cove-Windworks.zip), a Wind Power Bearing measures sheltered wind across a stationary rotor and powers a copper crushing line. [Reserve](../examples/windward-cove/Windward-Cove-Reserve.zip) adds a Wind Flywheel that stores surplus wind power, drives a stopped shaft and reports charge to a comparator. [Wake](../examples/windward-cove/Windward-Cove-Wake.zip) compares aligned and staggered mills. Players can measure wake losses and survey another site before building a rotor.

The other seven maps use the aircraft compatibility add-on. In [Cruise](../examples/windward-cove/Windward-Cove-Cruise.zip), read the wind along your track and turn an auxiliary sail to shorten the powered leg of a cargo trip. Compare a [manual cargo airship](../examples/windward-cove/Windward-Cove-Windborne.zip) with [a dial and crosswind compensation](../examples/windward-cove/Windward-Cove-Cockpit.zip) on the same route. The [folding sail](../examples/windward-cove/Windward-Cove-Folding.zip) isolates the effect of raising a sail on an unpowered platform. Aeronautics handles lift and propulsion. A4MC adds horizontal wind pressure that fades out between 6 and 14 m/s of horizontal speed.

The sections below describe 1.0.0 and earlier milestones. See the [1.0.0 player notes](releases/1.0.0.md) and [release checks](release-1.0-qa.md).

## v1.0.0 — Survival wind and weather

- Build a fan and two rings of eight duct blocks. A handheld meter resolves the fan jet and the weather wind separately. Aiming at a block face fixes the sample position for repeat measurements. Sneak-use retains the detailed atmospheric diagnostics.
- A turbine probe can measure the space above it and report fan speed as redstone strength. Existing probes start in weather turbine mode. Installed fans start enabled and can be switched off by hand.
- Reach 2.50 m/s at least four blocks downstream to earn the wind tunnel goal. Ring completeness, axial distance, opposing fans and obstructions affect the result on the server.
- Fans, ducts, probes and vanes have survival recipes, recipe-book unlocks and block drops. Each duct recipe makes one ring.

### Fan workshop

Fans move loose items using the same server-side flow as the meter and probe. Each crossing combines visible jets once. Casings extend the reach, and one full glass block beside the bore can seal an inspection window in a ring of seven ducts. Sneak-use with an empty hand to opt into redstone control. Existing fans retain their manual state. The [workshop save](../examples/windward-cove/README.md) has two hopper destinations, a switchable side fan, a wind speed readout and separate comparator lights for stored cargo.

### Wind-powered mail

The [Crosswind field trial](../examples/windward-cove/README.md) lets a pair of windcatchers drive a reversible delivery line. The receiving hood reports passive capacity to a comparator. A tunnel probe reports actual flow with fan assistance. The [design and measurements](phase2-wind-mail.md) cover exposed sites, light cargo and the limits of a single straight passage.

### Indoor air and ventilation

[Three cabins](../examples/windward-cove/README.md) demonstrate temperature changes, wind-driven cross ventilation and buoyancy through high and low openings. A wall thermometer stores the indoor temperature and exposes a comparator signal. A held wind meter shows live conditions in active rooms. See the [equal-area comparison and calm control](phase2-room-air.md).

### Seaside greenhouses

[The greenhouse trial](phase2-greenhouse.md) pairs a manually ventilated wheat bed with a working comparator circuit. A sunlit glass roof adds heat to the room. A wall thermometer enables supplementary growth on moist farmland and can switch to thermostat mode. The default temperature difference signal and ordinary crop growth remain available. See the [room performance checklist for 1.0](#room-performance-checklist-for-the-10-release).

### Reading the weather

The [storm watch trial](phase3-storm-watch.md) resumes a day-four shower from a natural atmosphere checkpoint. A wind vane drives a comparator, two lamps and a bell. The server checks the full sequence through clearing. Review the frequency of cloud alerts across climates and the cost of the low clouds on integrated graphics before release. Keep the existing 1.0 room performance checks.

[Phase 6A](phase6a-cold-pools.md) adds a shallow rain-cooled current to the natural atmosphere. An outflow can turn or oppose an existing breeze. Test how often players can recognize an approaching front without instruments, how long it lasts and whether a second cell actually forms along it. Keep damage and forced entity motion out of this experiment.

[Phase 6B](phase6b-weather.md) lets players spot distant showers under two cloud layers, hear the rain approach and follow a change of wind through foliage, ripples and pennants. Compare the pier, copper eaves and spruce canopy in the same saved weather. Check frame times on physical GPUs before release.

[Phase 6C](phase6c-sailing.md) adds a sea-level course line with current outbound and return winds. [Eastbound and Crossing](../examples/round-trip/README.md) are ready for player testing. Check whether players pick a different time to row, tack or leave after reading the chart, and whether they recognise the limits of the 64-block cells near shore.

### Sailing

The dinghy has a working sail, a masthead pennant, automatic and manual trim, a helm display and a short first-voyage goal. The [lighthouse run](../examples/windward-cove/README.md) provides a marked route for trying it. Install matching Core and Content builds on both ends of a connection. The new Content payload carries the requested sail position.

The helm now builds turn rate gradually and interpolates both the hull and camera between ticks. The dial reports sustained wind relative to the bow. The masthead pennant shows apparent wind. A weak L1 breeze keeps its direction across adjacent blocks, and short gusts change sail drive without forcing a change of tack. See the [steering and sailing wind notes](vnext-sailing-prototype.md).

### Playtest the survival mail route

[Windward Cove – 海上邮路](../examples/windward-cove/README.md) connects wind observations, sailing, a return shipment and the workshop. The weather map shows current wind, clouds, rain, humidity, terrain and lift. A marked cell gives a heading and launch advice. Ordinary saves keep classic weather. The experimental CPU model reads existing terrain without requesting distant chunks. It follows up to four active areas per dimension and stores measurements and dormant weather by location. See the [weather tests](thermal-weather.md) for assumptions and limits.

The first weather pass checks the heat and water budgets, a 60-day uniform land and sea control, and day/night reversal on a simple coast. The [climate tests](../tools/tests/ThermalClimateTest.java) run with the integration contracts. Isolated tests cover an ordinary Overworld, a return after ten game days, and three separated server players.

For the next weather pass, compare a valley, a mountain ridge and a broad coastline under the same clock. Check wind direction and duration, whether cloud and precipitation move together, and what a player can see and hear before rain arrives. Keep calm air, time at sea and sailing against the wind in the playtests.
With natural weather now enabled by default, continue measuring cost and disk growth during long journeys. Test multiplayer groups as they split up, enter overlapping areas and meet again. Collect first-time player feedback on finding the outbound gates and returning a receipt without commands.

### Crafting and weather fixes carried over from the 0.3 preview

- The Content addon packages the shaped-recipe ingredient format for each Minecraft version.
  White wool, a compass and a wind meter unlock the sailboat, wind meter and map respectively.
- NeoForge Core JARs now include each native solver library once, fixing duplicate ZIP entries.
- Update Core on both ends of a multiplayer connection. NeoForge negotiates the new weather
  protocol during setup. Fabric uses a versioned play channel and disconnects peers advertising
  the old channel with an upgrade message. Fabric sends the initial snapshot once both
  the connection and the new channel are ready.
- #21: L1 weather packets and meteorological maps use the snapshot's X/layer/Z index function,
  matching snapshot writes and diagnostics. Multi-layer data no longer mixes Z and layer indices.
- Server rain queries use the weather grid's own Z origin, including when the grid is far
  from the X=Z diagonal. On Minecraft 1.21.1 the same local rain now reaches `Level.isRainingAt`.
- #22: `AeroAtmosphereApi.registerCoriolisProvider` supplies one world-coordinate Coriolis model
  to L0 and L1. Unclaimed dimensions/columns retain their legacy behavior.
- #24: Per-dimension altitude lapse settings are shared by L0, L1, instability thresholds and
  thermal fallback sampling. The default remains `0.0065 K/block`.
- #23: Raise L0/L1, coarse packet/map and gameplay wind limits to a 40 m/s vector magnitude.
  Use finer L1 integration steps without raising the native lattice bound or terrain-refresh rate.
  Update the rain/snow wind input range, preserving its bounded vertex drift.
  Add an external background-wind provider and per-dimension control over additional L0
  terrain/roughness drag; drag remains enabled by default. Strong client weather uses coarse
  wind rather than the experimental L2 atlas's narrower range.

Minecraft-free checks: `python3 tools/check-integration-contracts.py`.
The isolated server suite `python3 tools/check-coarse-grid-runtime.py` checks all nine recipe
book unlocks, their crafting outputs, survival sailboat placement and the wind tunnel from placement
to the meter, advancement and redstone line. It also checks dropped-item travel, control modes, viewing ports, blocked and opposing jets, hopper deliveries and vertical lift. It also exercises local
rain on an offset grid, vanilla rain beyond that grid, rain/cloud/snow packets, all eight map layers,
lapse rates at all four sampling paths, hemisphere turning, a zero Coriolis factor and
forcing invalidation. It also tests external strong wind,
drag switching, diagonal speed limits, native solver stability and coarse packet encoding.
It retains #19's concurrency regressions.
Integrations such as PhysGeo must opt in through the new API; that mod combination is not tested here.
Client packet decoding and strong-weather/L2 source selection can be checked with
`python3 tools/check-wind40-client.py` after building the NeoForge 1.21.1 client classes and
generating `:1.21.1-neoforge:createClientLaunchScript`.

## v0.2.3: #19 teleport stalls

L0 sampling now reads only published terrain/weather data. Missing columns no longer acquire
the refresh lock or create cells on the server thread. L1 weather/map snapshots are built and
published by the coordinator; their readers do not wait for rebuilding grids. Weather packets
are shared within each dimension for a published snapshot, and uncovered destinations defer
wind/weather synchronization until data is available.

Large focus movements request a background refresh before the normal interval. Requests use
the latest destination and retain #20's nearest-copy mapping for wrapping worlds. Grid sampling
publishes the wrap period together with its data so an in-progress refresh cannot change the
coordinate mapping of an older snapshot.

Run `python3 tools/check-coarse-grid-runtime.py` to build and test on an isolated NeoForge 1.21.1
server. Use `--skip-build` after building the core jar and generating its server launch script.
The tests hold refresh locks while checking grid readers and packet builders, verify deferred
misses and weather packet reuse, and cover terrain invalidation, old-snapshot stability, distant
focus changes and wrap seams. Reports are retained in `build/reports/coarse-grid-runtime/`.
All three platform builds passed. In a controlled test holding each grid's lock for 1.5 seconds,
the pre-fix L0 miss and L1 snapshot reads waited about 1500 ms; fixed reads completed in under
0.1 ms. This measures contention on those paths, not whole-server teleport latency.
The reporter's complete 193-mod server setup still needs end-to-end validation.

## v0.2.2: Compatibility fixes

- #15: Call Sable's server-side sublevel container overload directly. Reflecting over all
  overloads resolved `ClientLevel` on dedicated servers and caused a distribution error.
- #16: Apply wind to FBP replacement flame and smoke particles after their overridden ticks,
  including horizontal movement for FBP flame and support for its freeze setting. Add client
  particle class whitelist/blacklist rules, keeping existing particle coverage by default.
- #18: Expose a Minecraft-free coarse terrain provider API with explicit ownership, validation,
  registration handles and L0/L1 cache invalidation. Custom world generators such as Skyforge
  must register their terrain provider to use this API.

Configuration and integration examples: [Wind Sampling API](wind-sampling-api.md).

Validation completed for these changes: all three platform builds (NeoForge 1.21.1,
NeoForge 1.21.11, Fabric 1.21.11), terrain API and particle rule contract checks, a real
NeoForge 1.21.1 server test of L0/L1 terrain changes and fallback restoration, and client
tests with and without FBP 21.1.6.0. FBP runtime behavior on 1.21.11 and Skyforge's own
integration still need validation in those mod combinations.

## Product Definition

Aerodynamics4MC is a Minecraft weather and airflow mod that makes wind observable, predictable, and usable as a gameplay resource.

The current mainline is a high-end wind and weather visual mod with optional wind-powered toys.

The mod is not primarily an aircraft CFD mod. The solvers exist to support player-facing systems:

- weather that has spatial structure,
- terrain-shaped wind,
- cinematic air movement through particles, rain, smoke, sound, and storms,
- optional local airflow affected by buildings, heat, and machines,
- stable wind APIs for other mods.

The earlier visual-weather and sailing work is documented in these two designs.

1. [`vNext: Cinematic Weather Update`](vnext-cinematic-weather-update.md) — strengthen weather and wind as visual spectacle.
2. [`vNext: Sailing Prototype`](vnext-sailing-prototype.md) — prove wind as a simple vehicle resource without touching aircraft handling.

The survival features above define the scope of 1.0. The route tool reports the current wind. Forecasting and larger ventilation systems remain future work.

## Maintenance Principles

### 1. Gameplay Uses `GameplayWindSample`

All gameplay-facing systems should depend on `GameplayWindSample`.

Examples:

- full wind-turbine progression and balance,
- flight feedback,
- weather stations,
- smoke and gas mechanics,
- ventilation,
- Create-style integrations,
- future forecast products.

`AeroWindSample` remains available as the raw/debug sampling record, but gameplay should not directly depend on raw LBM values.

### 2. L0/L1 Are The Authoritative Weather Resource

L0/L1 provide the server-authoritative world wind:

- mean wind,
- gust potential,
- pressure,
- temperature,
- humidity,
- shear,
- turbulence,
- updraft proxies,
- confidence.

These layers should remain cheap, deterministic, and reliable on multiplayer servers.

### 3. L2 Is A Local Modifier

L2 should be treated as local voxel airflow, not as the main source of world weather.

L2 is responsible for:

- shelter behind buildings,
- duct and chimney flow,
- local fan jets,
- heat plume correction,
- wake/turbulence near obstacles,
- visualization.

Client-local L2 is useful for visuals and local feedback. It must not become a trusted server gameplay source without validation.

### 4. Player Experience Wins Over Hidden Fidelity

If a physically richer change cannot be observed, predicted, or used by players, it is lower priority than a simpler rule with clear feedback.

The main success metric is not MLUPS, solver order, or strict CFD realism. The main success metric is whether players can learn and use wind.

## v0.1: Playable Wind API Release

Target date: **2026-05-04**.

### Goal

Ship a stable first public version that proves the core premise:

> Minecraft has a usable wind field, and other systems can safely sample it.

### Included

- Server-authoritative L0/L1 weather wind.
- Client-local L2 marked experimental and not required for gameplay.
- `GameplayWindSample` API as the recommended gameplay contract.
- `AeroWindSample` retained for raw/debug sampling.
- Wind meter displays `GameplayWindSample` for field inspection.
- Wind Turbine Probe demonstrates Gameplay API consumption with redstone output.
- Viridis vector/streamline visualization for local flow debugging.
- Native runtime packaged for supported desktop platforms.
- Public documentation for installation, API usage, and architecture.

### Release Checklist

Must be true before tagging v0.1:

- `./gradlew compileJava compileClientJava processResources processClientResources` passes.
- Native build passes locally.
- GitHub Actions native matrix passes on Windows, Linux, and macOS.
- No known startup crash on systems without OpenCL.
- The runtime starts automatically; `/aero status`, `/aero dump_l1`, and GameplayWindSample wind meter output work in a clean world.
- Wind Turbine Probe updates output and emits redstone in a clean world.
- Default gameplay path does not require server-authoritative L2.
- Client L2 is clearly labeled experimental.
- README links to the release roadmap and wind sampling API.
- `GameplayWindSample` is documented as the gameplay-facing API.
- Known limitations are listed in the release notes.

### v0.1 Non-Goals

Do not block v0.1 on:

- wind turbines,
- weather stations,
- forecast maps,
- Create integration,
- aircraft aerodynamic calculation,
- physically complete NWP,
- full L2 gameplay coupling,
- local mesh refinement,
- offline CFD service.

These belong to later versions.

## vNext A: Cinematic Weather Update

### Goal

Make wind and storms visually compelling without requiring players to care about solver details.

Full scope: [`docs/vnext-cinematic-weather-update.md`](vnext-cinematic-weather-update.md).

### Planned Work

- Strengthen dust, leaves, grass, smoke, rain, snow, fire, and wind ambience.
- Use L1/L0 as the default visual weather source.
- Let client-local L2 add local detail where available, but never require it for ordinary weather visuals.
- Add storm precursors:
  - pressure drop,
  - wind shift,
  - gust pulses,
  - stronger exposed-place ambience.
- Improve rare tornado / vortex presentation as visual weather, not as default world destruction.

### Success Criteria

- Strong wind is visible without debug overlays.
- Storms have readable visual precursors.
- Dust, leaves, smoke, rain, and sound agree on wind direction.
- Disabling client L2 still leaves convincing weather visuals.

## vNext B: Sailing Prototype

### Goal

Prove that wind can drive a simple vehicle in a way players expect and enjoy.

The [playable sailing preview](vnext-sailing-prototype.md) is part of the 0.3.0 development build.

### Implemented

- A horizontal sailing model driven by the server's `GameplayWindSample`.
- Automatic trim on launch, optional manual trim and a low-speed rowing fallback.
- Moving rigging, an apparent-wind pennant and a bow-relative helm display.
- Independent boat controls with no changes to aircraft or Create: Aeronautics flight physics.

### Success Criteria

- A player can cross water using wind without reading documentation.
- Favorable wind clearly improves speed.
- Poor wind changes route planning without making control miserable.
- The system does not require local CFD.

## v0.2: Wind Features And Stronger Wind Resources

### Goal

Make wind more player-visible and useful without waiting for fully self-emergent weather.

Status: superseded as the immediate next release by the Cinematic Weather Update. The `WindFeature` idea can still
support storm visuals later.

### Planned Work

- Add a `WindFeature` system in the world-scale driver.
- Initial feature types:
  - gust band,
  - frontal wind shift,
  - thermal bubble,
  - valley/ridge jet,
  - storm outflow.
- Feed features into L0/L1 and then into `GameplayWindSample`.
- Ensure calm, steady, windy, gusty, and stormy states are all reachable.
- Add diagnostics for nearby active wind features.

### Success Criteria

- Players can encounter useful 3-7 m/s wind outside cyclone cores.
- Strong wind has readable causes and spatial structure.
- Gusts are predictable enough for gameplay, not pure random noise.

## Future milestone — Weather stations and forecast confidence

### Goal

Turn wind from a hidden field into an observable weather system.

### Planned Work

- Add weather station block/entity.
- Track time series:
  - mean wind,
  - gust,
  - pressure,
  - temperature,
  - humidity,
  - turbulence,
  - confidence.
- Add station quality model:
  - height,
  - exposure,
  - obstruction,
  - terrain class,
  - sampling history.
- Let station networks improve local forecast confidence.
- Add basic forecast data products for future UI.

### Success Criteria

- Players can build better measurement networks.
- Forecast confidence depends on station placement.
- Weather becomes a planning tool, not only ambience.

## v0.4: Wind Power Gameplay

### Goal

Make wind a resource.

### Planned Work

- Add minimal wind turbine gameplay or expose stable turbine API.
- Power curve based on `GameplayWindSample.meanWind`.
- Penalties:
  - `shelterFactor`,
  - excessive turbulence,
  - poor placement,
  - wake interaction.
- Add turbine diagnostics for players:
  - wind speed,
  - output factor,
  - turbulence penalty,
  - shelter penalty.

### Success Criteria

- Wind farm placement matters.
- Exposed ridges and open plains are valuable.
- Building and terrain decisions affect output in a readable way.

## v0.5: L2 Semantic Local Airflow

### Goal

Make L2 useful for buildings without making gameplay depend on raw voxel CFD.

### Planned Work

Extract semantic local modifiers from L2:

- `shelterFactor`,
- `wakeTurbulence`,
- `jetContribution`,
- `ventilationFlow`,
- `thermalPlume`,
- `ductFlow`,
- `chimneyDraft`.

Feed these into `GameplayWindSample` and local block systems.

### Success Criteria

- Opening a vent improves ventilation.
- Chimneys and heat sources produce useful draft.
- Fans and ducts are predictable.
- Walls and buildings create meaningful wind shadows.

## v0.6: Integration API

### Goal

Make Aerodynamics4MC useful to other mods without exposing internal solver state.

### Planned Work

- Stabilize `com.aerodynamics4mc.api`.
- Document examples for:
  - wind turbines,
  - gliders/aircraft,
  - particles,
  - weather-aware blocks,
  - server-side gameplay.
- Add optional integration hooks:
  - wind consumer registration,
  - local source/obstacle registration,
  - forecast query,
  - turbine/fan metadata.
- Keep Create/Aeronautics integration as an addon or separate module, not as a hard dependency.

### Success Criteria

- Other mods can consume wind with no dependency on `L0`, `L1`, `L2`, packet formats, or native buffers.
- Server-trusted and client-visual paths are clearly separated.

## v1.0: Stable Weather And Airflow Platform

### Goal

Reach a stable release suitable for modpacks and public servers.

### Required Capabilities

- Stable public API.
- Configurable gameplay wind strength.
- Server-safe default performance.
- Weather stations and forecast confidence.
- Wind power or equivalent resource gameplay.
- L2 local airflow semantics.
- Clear documentation.
- Cross-platform native packaging.
- Reasonable fallback when native acceleration is unavailable.

### Room performance checklist for the 1.0 release

The 1.0 candidate keeps the ten-tick thermal cadence. [Release measurements and caveats](release-1.0-qa.md) include the callback benchmark and the two-player check.

- [x] Cache the enclosure separately from the heat calculation. Invalidate it on relevant construction and chunk changes, refresh known vents when they open or close, and keep a low-frequency consistency check. Include failed searches under large roofs.
- [x] Spread periodic work across ticks and set a per-tick scan budget. Check that rows of identical rooms cannot all update together. Preserve immediate meter feedback and never request unloaded chunks.
- [x] Repeat the tests below with the release build. Record allocations, average and p95 time, and check multiplayer tick times during construction, chunk unloading and reloading.

Phase 2B reference, two warmed runs on an i5-11400H with NeoForge 1.21.1 and Java 21. A 5×5×4 cabin with four openings took a median 0.019–0.020 ms and allocated about 26 kB per scan. The room logic for three cabins averaged 0.016–0.018 ms per tick. A 10×10 array with a fire and a dial per cabin averaged 0.36–0.40 ms per tick. Changing the spacing from 11 to 10 blocks raised p95 from 0.80–0.91 to 3.32–3.67 ms. A hundred lit fires under one open-sided roof averaged 0.44–0.53 ms per tick. These measurements isolate the room callbacks and exclude other server work and rendering.

## Deferred Work

These are valid future directions but not part of the main release path before v1.0:

- offline wing/propeller CFD,
- high-resolution dynamic boundary CFD service,
- local adaptive mesh refinement,
- self-emergent full weather simulation,
- full NWP-style data assimilation,
- vehicle-specific aerodynamic solvers,
- paid hosted forecast/CFD service.

They should not block the core mod from becoming a playable wind and weather system.

## Commercial Release Strategy

The public mod should remain open and easy to install.

Commercial value should come from:

- official builds,
- documentation,
- compatibility work,
- server support,
- integration addons,
- hosted forecast/CFD services later,
- community funding,
- technical credibility.

Do not monetize by locking core gameplay features behind a paid build.

## One-Line Direction

Build a stable wind gameplay platform first; let higher-fidelity CFD and advanced integrations grow on top of that platform later.

# vNext: Cinematic Weather Update

## Position

This update moves Aerodynamics4MC toward a high-end wind and weather visual mod.

The core promise is not "scientific CFD in normal gameplay". The promise is:

> Minecraft air and weather should look like a physical system.

Players should notice moving air through storms, dust, leaves, rain, smoke, clouds, wind sound, and local flow
visualization. They should not need to understand LBM, L0, L1, L2, cumulant collision, or any internal solver
term.

## Why This Is The Next Mainline

Community feedback points toward visual spectacle much more strongly than toward aircraft CFD:

- players compare the project to Weather 2-style storm mods,
- players compare the project to Physics Mod-style high-end visual simulation,
- very few players ask for CFD-derived aircraft handling,
- aircraft wind forces risk making vehicles feel worse unless they are opt-in.

The mod's strongest public signal has been video appeal. The next release should lean into that instead of
trying to justify every system as long-term survival gameplay.

## Product Goal

Make wind visible at world scale.

The player should be able to stand in a world and understand that:

- a storm is approaching,
- wind direction has shifted,
- strong gust bands are passing through,
- dust, leaves, rain, smoke, and fire are responding to the same air,
- tornadoes and cyclone-like systems have coherent wind structure.

## Primary Features

### Storm Presentation

- rotating storm bands,
- strong wind ambience in exposed places,
- pressure-drop and wind-shift cues before severe weather,
- rain and snow slant tied to local wind,
- gust pulses that move through ground particles and foliage,
- rare tornado / vortex events with readable precursor wind.

### Ground-Level Wind Traces

- dust streaks on sand, red sand, dirt, snow, and exposed ground,
- leaf and grass motes that intensify during gusts,
- stronger spawn rates in exposed terrain,
- lower spawn rates in enclosed or sheltered positions.

### Smoke, Fire, And Heat Plumes

- campfire and torch smoke lean with wind,
- flame particles tilt subtly under strong air,
- hot sources produce local vertical hints,
- local L2 can refine visuals when active, but the default effect must still work from L1/L0.

### Weather Debug As A Creative Tool

Debug visualization remains useful, but it should not be the main product surface.

Keep:

- velocity vectors,
- streamlines,
- dump commands,
- solver diagnostics.

Add only if needed:

- a small cinematic weather status command,
- a creative/admin command to trigger storm visual states for recording videos.

In a single-player world the following commands control local sound and visuals.

- `/aero cinematic wind north 4` previews air moving toward the north at 4 m/s for 60 seconds. Use `south`, `east` or `west` to change direction. Speed ranges from 0 to 40 m/s.
- `/aero cinematic downpour` starts a 75-second northbound rain band. The single-player host can also run `/aero_downpour` or click the sign in the [Windward Cove preview](../examples/windward-cove/README.md#海湾暴雨). Look south for the leading edge.
- `/aero cinematic storm [intensity] [duration_seconds]` starts a spatially uniform storm preview with rain. Omit the duration to keep it active until cleared.
- `/aero cinematic status` shows the preview alongside the measured wind.
- `/aero cinematic clear` returns to the live field.

Starting any preview replaces the other. Wind API samples, ship motion, probes and server weather remain live.

### Rain over Windward Cove

Minecraft 1.21.1 and 1.21.11 use the same local weather field for nearby precipitation, drifting snow and rain, wet surfaces, and sky shading. The first incoming field fades in over seconds 3–6 after joining, which hides a transient wet field during startup. Outside the packet footprint, or once the packet is stale, the column query falls back to vanilla. The distant mist layer samples up to 110 loaded columns per tick out to 80 blocks. Water impacts reuse the existing surface patches. Both layers pause with active Iris shader packs.

The single-player preview places the starting shoreline at the player's Z coordinate. The leading edge moves north at 3.5 blocks per second. Gusts and darkening precede the rain. The starting point gets wet around second 13, reaches full intensity around second 22 and dries around second 63. Two distant rolls accompany this preview only. The roof layer responds to live rain as well, fading with distance to the overhead surface. Both use the Weather volume slider. The original sounds can be regenerated with `python3 tools/generate-rain-audio.py` using NumPy and ffmpeg.

The rendering hooks leave level rain and thunder values untouched. These cues do not change a boat's velocity, add lightning entities or predict the server's next simulation step.

### Wind presence preview

The [Windward Cove walkthrough](../examples/windward-cove/README.md) includes a stereo recording of the shutter test. A listener samples the latest two overlapping L1 grids at the same world position and interpolates their effective velocity and gust. Local L2 can still supply detail. A rising gust drives both rustling and the wind accent.

Five short upwind rays use collision shapes around the listener. Nearby particles share a bounded cache of their own rays. This lets a shutter quiet the room while smoke outside keeps moving. Rain and the shader bridge use the outdoor field. This approximation changes client effects only. It does not solve pressure or flow through buildings.

### Wind in motion preview

The [Windward Cove film](../examples/windward-cove/preview/wind-motion.mp4) shows how the same gust reaches a pennant, the water, campfire smoke and foliage. A plain standing banner on a fence becomes a pennant. Stacking up to three fences increases the cloth length. Wall banners and patterned banners keep their original appearance.

The client adds moving blades, canopy fringes and ripples over exposed still water. It checks 120 nearby columns per game tick and keeps at most 144 grass patches, 112 leaf patches and 176 ripple patches. These details leave chunk meshes, collision and fluid behavior intact. An active Iris shader pack disables these three layers to avoid duplicate motion. Smoke and pennants still sample local wind.

## Technical Policy

### Default Source

Use `GameplayWindSample` / coarse server wind for default visual events.

Client-local L2 may add local detail near fans, obstacles, or heat sources, but should not be required for:

- ordinary storm visuals,
- dust and leaf wind traces,
- rain tilt,
- wind ambience,
- tornado precursor effects.

### Authority

Visual effects may use client-local data.

Gameplay-affecting behavior must stay server-trusted and must not depend on client-local L2 unless a later
validation design exists.

### Performance

The update should prefer many cheap, coherent visual hints over a small number of expensive solver showcases.

Targets:

- no always-on high-resolution local CFD requirement,
- particle budgets controlled by exposure, wind speed, and gust pulse,
- server state sync at current coarse-weather cadence unless there is a clear reason to change it.

## Non-Goals

This update does not promise:

- scientifically validated weather simulation,
- accurate hurricane forecasting,
- default aircraft handling changes,
- full block destruction by storms,
- server-authoritative high-resolution L2,
- global Navier-Stokes weather.

Block/entity damage from storms should remain disabled by default or be clearly configurable.

## Implementation Order

1. Strengthen existing wind presence effects.
2. Add storm and gust amplification from local weather data.
3. Add rain/snow tilt and stronger wind ambience.
4. Add admin/creative controls for recording cinematic weather.
5. Add rare tornado/vortex presentation polish.

## Acceptance Criteria

The update is successful when:

- strong wind is visible without opening a debug overlay,
- storms have readable visual precursors,
- dust, leaves, smoke, rain, and sound agree on wind direction,
- disabling client L2 still leaves convincing weather visuals,
- the mod can produce compelling short video demos without relying on aircraft CFD.

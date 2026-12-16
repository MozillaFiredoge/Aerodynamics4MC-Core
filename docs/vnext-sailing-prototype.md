# vNext: Sailing Prototype

## Playable in the 0.3.0 preview

[Watch a run](../examples/windward-cove/preview/sailing.mp4) or [sail the marked channel](../examples/windward-cove/README.md). The player starts at the lighthouse and returns to the west side of the jetty. The large moored ship is scenery. The small craft uses the vanilla hull, seats, buoyancy and collision box. Its mast and sail are visual parts, so a low bridge can intersect them.

The server samples gameplay wind 2.4 blocks above the boat. In light air the L1 gust follows the mean flow across block boundaries and fades with it. The boat follows the horizontal mean direction over 16 seconds, with a maximum turn rate of 1.5° per second while powered. Gusts along that direction affect speed on a two-second timescale. A sustained change over 120° first lets the wind die down. Below 0.1 m/s the boat can acquire a new heading. The helm arrow and course label use this sustained wind relative to the bow. The pennant and trim target use apparent wind, including the boat's motion. The current tack holds through roughly 10° either side of a dead run.

The helm sends a boat ID and requested sail setting on the Content channel. The server checks that the sender controls this boat and accepts only lowered, automatic or 8–82° manual trim. The boat syncs wind and setting to observers. Vanilla vehicle ownership still applies. The local pilot advances the hull once per tick and other clients interpolate it. The cinematic override and client OpenCL have no effect on sailing.

Steering builds angular speed while the pilot holds a key and decays quickly on release. A one-tick tap from rest turns the boat about 0.74°. The pilot computes drive for the upcoming heading, applies the yaw after the hull saves its previous rotation, and rotates the rider once during passenger positioning. This keeps both yaw intervals available for rendering and preserves free look.

The model converts one metre per second of wind to six blocks per second of travel before applying the speed polar, apparent wind and trim losses. This scale is tuned for Minecraft travel. Automatic trim leaves an 8% margin below the available drive. The hard speed limit is 12.5 blocks per second. With 4 m/s steady wind and no paddling, the in-water regression test reaches 0.00 blocks per second into the wind, 11.50 on a beam reach and 9.03 running downwind. The test includes vanilla water drag and omits terrain and waves.

Tap forward to launch or resume automatic trim. Steer left and right. Hold forward to row in a lull. Use Z and X to sheet in or ease. Back lowers the sail and brakes. The server counts forward travel while the sail is up and the wind can supply more than rowing speed. After 20 blocks the helm earns *Catch the Wind*. Lowering the sail, leaving the water or leaving the helm resets the leg.

Run `python3 tools/check-coarse-grid-runtime.py` for the isolated server checks. They cover survival placement, both seats, invalid settings, steering response, gusts across blocks, sustained wind shifts, reversals, trim, points of sail, the speed limit and docking.

## Position

Sailing is the first gameplay loop where wind naturally matters.

Unlike aircraft, players expect wind to affect a sailboat. Wind influence is not a surprise difficulty spike; it
is the point of the vehicle.

The prototype should prove:

> A player can read the wind, set or trust the sail, and move across water because of real world wind.

## Product Goal

Add a small, understandable wind-powered vehicle prototype.

The player should be able to:

- place or use a sailboat,
- see wind direction,
- move faster with favorable wind,
- struggle or tack under poor wind,
- optionally use automatic sail trim,
- understand the result without knowing aerodynamics.

## Why Sailing Comes Before Aircraft Coupling

Aircraft coupling is risky:

- players may read wind forces as broken controls,
- Aeronautics already owns its flight physics,
- accurate aircraft CFD is outside the current scope,
- bad coupling would damage compatibility expectations.

Sailing is safer:

- wind is expected to be the main driver,
- lower speeds make control forgiving,
- a 2D apparent-wind model is enough for useful gameplay,
- the same system can later support Create-style sail blocks or larger ships.

## Core Model

The first version should use a reduced-order 2D sailing model:

```text
apparentWind = worldWind - boatVelocity
sailForce    = f(apparentWindSpeed, angleToSail, sailArea, trim)
hullDrag     = f(forwardSpeed, lateralSlip)
rudderTurn   = f(speed, steeringInput)
```

Use `GameplayWindSample` as the environment input.

Do not use the cumulant D3Q27 solver as the runtime boat physics source.

## Controls

The prototype should default to approachable controls:

- steering controls heading,
- sail trim is automatic by default,
- manual trim is optional,
- wind HUD or item feedback shows headwind / beam reach / tailwind style states.

Manual trim can be added as an advanced mode, but it must not be required for the first playable prototype.

## Tuning Targets

The boat should feel:

- faster than a vanilla boat in good wind,
- slower or awkward directly upwind,
- stable enough for casual play,
- responsive enough to demonstrate wind as a resource.

Avoid:

- hard simulation stalls,
- constant capsizing,
- mandatory tacking for casual travel,
- requiring aviation or sailing knowledge.

## Integration Boundaries

This is not a Create: Aeronautics flight integration.

Possible later integrations:

- Create contraption sail blocks,
- larger ship hulls,
- autopilot or redstone sail controls,
- route planning with the meteorological map.

Out of scope for the prototype:

- accurate keel dynamics,
- full naval architecture,
- wave simulation,
- rigid-body ship construction,
- fluid-structure CFD.

## Implementation Order

1. Add a pure Java sailing force model with unit-style tests.
2. Add a minimal sailboat entity or attachable sail behavior.
3. Add client feedback for wind angle and trim state.
4. Tune automatic trim and speed caps.
5. Add optional manual trim.
6. Consider Create or Aeronautics compatibility only after the standalone prototype feels good.

## Acceptance Criteria

The prototype is successful when:

- a player can cross water using wind without reading documentation,
- favorable wind clearly improves speed,
- poor wind clearly changes route planning,
- automatic trim prevents the system from feeling punishing,
- the model uses Aerodynamics4MC wind data but does not require local CFD.


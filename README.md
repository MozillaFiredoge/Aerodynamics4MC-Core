# Aerodynamics4MC

**Put the wind to work in Minecraft.** Drop a feather beside a copper ingot. The copper lands nearby. The feather drifts downwind. Now put a wall in the way and try again.

[![Aerodynamics4MC 1.0 gameplay trailer — Put the wind to work](docs/media/cover.jpg)](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4)

[**Download 1.0.0**](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases/tag/1.0.0) · [Modrinth](https://modrinth.com/mod/aerodynamics4mc/versions) · [Trailer · 1080p60 MP4](docs/media/aerodynamics4mc-1.0-en.mp4) · [Field guide & recipes](FIELD-GUIDE.md) · [What's new in 1.0](docs/releases/1.0.0.md) · [中文入门](docs/quickstart-zh.md)

## Start here

Install **Core and Content** from the same release for the same loader and Minecraft version. Use Java 21. Put both JARs in `mods/` on each client and the server. If your launcher only installs Core, add Content from the same version page.

| Minecraft Java Edition | Loader | Files for gameplay |
| --- | --- | --- |
| 1.21.1 | NeoForge | Core + Content |
| 1.21.11 | NeoForge | Core + Content |
| 1.21.11 | Fabric | Fabric API + Core + Content |

**Upgrading?** Back up the entire save, including `aerodynamics4mc/weather/`. Replace the old Core and Content JARs together. Use a fresh copy of a 1.21.1 sample world when opening it in 1.21.11.

**Playing in your own world?** Drop a feather with **Q**, then pick it up to unlock the wind vane recipe. In 1.1, terrain-driven wind and rain are on by default in every dimension without a saved weather setting. Existing choices carry over. On 1.0.0, an operator can enable this mode with `/aero weather natural`.

## Your first crossing

[Download Eastbound](examples/round-trip/Sail-Eastbound.zip), a survival world with natural weather already enabled. Unzip it into `saves/` and check for `saves/Sail - Eastbound/level.dat`.

1. At the red flag, open the meteorological map. Click the cell just east of you. Compare **Out** and **Back**. Which leg will be harder?
2. Place the sailboat on the water and board it. Tap **W** to hoist the sail, let go and steer with **A/D**. In a lull, hold **W** to row.
3. Take the paper from the barrel at the cyan flag. Check the wind again and [sail home](FIELD-GUIDE.md#your-first-sail).

## What can you build with wind?

![A gold ingot takes the orange branch when the side fan switches on](docs/media/workshop.webp)

### One dropper, two destinations

Run a fan along a flat floor toward a hopper. Place another fan across the line. Flip the side fan on and the next ingot turns the corner. [Try the workshop](examples/windward-cove/Windward-Cove-Workshop.zip) or [build the junction in survival](FIELD-GUIDE.md#build-a-fan-powered-delivery-line).

Want to tune the jet? Measure the fourth air block in front of a fan. Fit two **3×3 rings** of ducts around the first two air blocks, leaving the centres open. At the same mark, the [test build](FIELD-GUIDE.md#your-first-wind-tunnel) goes from **1.70 to 2.58 m/s**. A turbine probe in wind tunnel mode turns that difference into a redstone signal.

| [Vent a greenhouse](FIELD-GUIDE.md#grow-wheat-in-a-seaside-greenhouse) | [Catch rising air](FIELD-GUIDE.md#ride-the-sea-breeze-at-windward-cove) |
| --- | --- |
| [![A redstone circuit opens the low vent in a glasshouse](docs/media/greenhouse.jpg)](examples/windward-cove/Windward-Cove-Greenhouse.zip) | [![Gliding between the coloured gates along the cliff](docs/media/flight.jpg)](examples/windward-cove/Windward-Cove-Flight.zip) |
| Let sunlight warm the wheat. Wire a wall thermometer in thermostat mode to a fence gate. The vent opens at 27 °C and closes at 20 °C. | Equip a wind meter in your off hand and launch from the cliff with elytra. Fly the same path with an empty off hand and compare where you land. |

### Hear the storm coming

[![A warning bell on the pier with rain crossing the bay](docs/media/rain.jpg)](examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip)

In [Rain on the Bay](examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip), a comparator reads the wind vane. **5** means heavy cloud, **10** means rain nearby and **15** means rain here. Watch the pennant, listen for the bell, then step under the copper roof. [Build the alarm](FIELD-GUIDE.md#original-storm-watch-circuit).

### Put your own build in a wind tunnel

What changes when you cut a window in a wall? Select two corners with `/aero_lab first` and `/aero_lab second`, then run `/aero_lab run east`. Once it finishes, cut the window and use `/aero_lab compare`. Open both runs with `/aero_lab open` and drag the probe through the wake. [Wind Lab](docs/wind-lab.md) is an optional, local OpenCL experiment for static builds. It leaves the weather and gameplay alone.

## Where the wind comes from

In natural mode, land and water heat and cool at different rates. The server uses that difference to simulate regional winds, moisture and rain. It samples loaded terrain, remembers previous measurements and estimates unseen areas from the world generator. You can keep your existing seed, terrain and builds.

- Operators can check the current mode with `/aero weather`. Use `/aero weather classic` for classic weather, `/aero weather observe` to compare both models during classic gameplay, or `/aero weather natural` to restore natural weather.
- The [meteorological map](FIELD-GUIDE.md#your-first-sail) compares both directions using **current** wind. Dashes flag weak stretches. Check again before the return journey.
- A [windcatcher](FIELD-GUIDE.md#send-a-letter-on-the-sea-breeze) can carry mail on a breeze. On a calm day a [campfire chimney](FIELD-GUIDE.md#lift-cargo-with-a-campfire) can still lift cargo.

## Create and Create Aeronautics in the 1.1 preview

On **NeoForge 1.21.1**, point a wind meter into a Create encased fan's current. Reverse the shaft to switch between push and pull. A turbine probe in wind tunnel mode can send the reading to redstone. Core and Content are enough for these instruments.

With Create Aeronautics, Sable and the matching A4MC compatibility add-on, [visit the new fan dock](examples/windward-cove/Windward-Cove-Tug.zip). Release three floating platforms. Turn a copper valve to aim an A4MC fan at the red or cyan sail and light the lamps on the receiving boat. After each quarter turn you can switch the fan off or remove it. At the second berth, launch a barge carrying three Create fans. Watch it recoil as the yellow sail heads for the flags. Reverse the shafts on your own builds to pull a boat closer.

[Take the helm at Windward Cove](examples/windward-cove/Windward-Cove-Helm.zip). Release the boat, pick up eight copper ingots and turn the valve twice to catch the sea breeze. Once the bow reaches the yellow line, turn it twice more to let the dock fans push you alongside the green flags. Put the copper in the receiving barrel to light the lamp.

Prefer a quick comparison? [Release two rafts with different sail angles](examples/windward-cove/Windward-Cove-Twin-Sails.zip). Operators can disable the extra horizontal force with `/aero_ca structure_wind false`. [Setup, controls and test results in Chinese](docs/create-wind-zh.md).

## For mod authors

Core provides weather and the [wind sampling API](docs/wind-sampling-api.md). Content adds the instruments, machines, sailboat and survival recipes. Gameplay uses server calculations. The optional local solver provides client visuals. A separate Create Aeronautics compatibility add-on is available for supported packs.

[API examples](FIELD-GUIDE.md#wind-sampling-api-for-mod-developers) · [Build from source](FIELD-GUIDE.md#building-from-source) · [Native solver](native/README.md) · [Release tests](docs/release-1.0-qa.md) · [MIT license](LICENSE)

[![Build status](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml)
[![Native matrix](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml)

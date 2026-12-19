## Put the wind to work

Drop a feather next to a copper ingot. Watch where they land. Now build a wall on the windy side and try again.

In **Aerodynamics4MC**, the breeze that carries the feather can also move your mail, fill a sail or tell you when to head for cover.

[![Watch the Aerodynamics4MC 1.0 gameplay trailer](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/cover.jpg)](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4)

[**Gameplay trailer · 1080p60 MP4**](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4) · [Survival recipes](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#survival-recipes) · [中文入门](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/quickstart-zh.md)

**Playing for the first time?** Install both **Core** and **Content** from the same release. If your launcher only picked up Core, grab Content from the version page too.

## Give one dropper two destinations

![A second fan sends a gold ingot around the corner](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/workshop.webp)

A fan sends gold down a glass tunnel to the blue hopper. Flip a lever and a second fan blows the next ingot down the orange branch. Block the tunnel and the flow stops.

Try measuring the jet four blocks out. Build two rings of ducts, then check the same spot. A turbine probe can turn the stronger airflow into enough redstone power to light a lamp.

[Play the workshop](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Workshop.zip) · [Build your first wind tunnel](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#your-first-wind-tunnel)

## Can you sail home?

![A sailboat running between the channel markers](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/sail.jpg)

[Try Eastbound](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/round-trip/Sail-Eastbound.zip). Sail to the cyan flag, collect the letter and bring it back to the red flag. Pin your destination on the meteorological map. **Out** and **Back** show the wind right now. A dashed stretch means you may need the oars.

Tap **W** to raise the sail, let go and steer with **A/D**. If the wind is against you, zigzag. Check the map again before you turn for home.

## Watch a shower cross the bay

![The warning bell on the pier as rain reaches the lighthouse](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/rain.jpg)

In [Rain on the Bay](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip), a wind vane and a comparator can ring a bell while the rain is still offshore. Stay on the pier for the first drops, then step under the copper eaves and listen.

Land and water heat and cool at different rates, creating local winds and showers over your existing landscape. In 1.1, natural weather is the default for new and existing dimensions without a saved setting. The game keeps any mode you selected. Operators can choose `/aero weather classic` or `/aero weather natural` at any time. On 1.0.0, classic weather is the default.

## Three more things to try

- [Grow wheat under glass](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Greenhouse.zip). Use a wall thermometer and redstone to open a vent at 27 °C.
- [Glide along a cliff](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Flight.zip). Hold a wind meter in your off hand to catch lift with elytra or feel the crosswind on bow shots.
- [Send a letter through a wind line](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#send-a-letter-on-the-sea-breeze). Put a windcatcher at each end and wait for a breeze.

## Put your own build in a wind tunnel

How far does a breeze reach through a window? [Wind Lab](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/wind-lab.md) lets you compare two versions of a static build with a shared probe, velocity slices and a rotatable 3D view. This optional experiment runs locally with OpenCL on Windows x86-64 or Linux x86-64/ARM64. You can play in survival without it.

## Installation

Use Java 21. Match the release, Minecraft version and loader on each client and the server.

- **Minecraft 1.21.1** — NeoForge with Core + Content
- **Minecraft 1.21.11** — NeoForge with Core + Content, or Fabric with Fabric API + Core + Content

Put the gameplay JARs in `mods/`. Core alone provides weather and the [wind API](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/wind-sampling-api.md). The instruments, machines and boats need Content. Leave sources, Javadoc and optional compatibility files out of a standard installation.

Unzip sample worlds into `saves/` so each world folder contains `level.dat`. They were saved in 1.21.1. Use a separate copy for 1.21.11.

**Upgrading to 1.0?** Back up the entire world including `aerodynamics4mc/weather/`, then replace Core and Content together. [Read the 1.0 release notes](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/releases/1.0.0.md).

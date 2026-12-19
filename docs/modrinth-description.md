## Put the wind to work

Drop a feather next to a copper ingot. Watch where they land. Now build a wall on the windy side and try again.

In **Aerodynamics4MC**, the breeze that carries the feather can move your mail and fill a sail. **1.1** turns on natural weather by default. Wire lamps to a Cockpit Wind Dial to see which way the wind blows.

Install **Core and Content** from the same release. If your launcher only picked up Core, grab Content from the version page too. The Create integrations are optional and use NeoForge 1.21.1.

[**1.0 gameplay**](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4) · [**1.1 wind farms and airships**](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.1-en.mp4) · [Survival recipes](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#survival-recipes) · [中文入门](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/quickstart-zh.md)

## Will a third windmill slow the first two?

![An orange windmill faces two copper mills on the coast](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/preview/wake.png)

Add **Create 6.0.10** and open [Wake](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Wake.zip). Right-click the cyan and green bearings with an empty hand. Start the orange mill out at sea. Watch the lamps on shore to see which mill loses speed. Sneak and use a wind meter on an empty **Wind Power Bearing** to scout a better spot.

In [Reserve](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Reserve.zip), let both mills crush copper until half the lamps light up. Turn the copper valve to block the breeze. One line has stored spare power in a **Wind Flywheel**. Check the barrels to see how much more copper it crushes.

## Fly a cargo run with Create Aeronautics

![A cargo airship with an orange and white sail approaches the green gate](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/preview/cruise.png)

Open [Cruise](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Cruise.zip) with the flight mods listed below. Launch from the sign and use the wind meter on the cockpit dial. If you have a tailwind, pull the stern lever to turn the sail across the deck. Deliver eight copper ingots to the green gate. Try again with the sail edge-on and time the run to the white markers.

[Flight controls and more sample worlds](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core#fly-with-create-aeronautics) · [中文联动指南](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/create-wind-zh.md)

## What can I build with Core and Content?

![A second fan sends a gold ingot around the corner](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/workshop.webp)

**Give one dropper two destinations.** In [the workshop](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Workshop.zip), a fan sends gold to the blue hopper. Flip a lever and the next ingot takes the orange branch. [Fit two duct rings](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#your-first-wind-tunnel) and measure the stronger jet with a wind meter.

### Can you sail home?

![A sailboat running between the channel markers](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/sail.jpg)

In [Eastbound](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/round-trip/Sail-Eastbound.zip), sail to the cyan flag and bring the letter home. Tap **W** to raise the sail, let go and steer with **A/D**. Compare **Out** and **Back** on the meteorological map before turning around. A dashed stretch means you may need the oars.

### Watch a shower cross the bay

![The warning bell on the pier as rain reaches the lighthouse](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/rain.jpg)

Land and water heat and cool at different rates, creating local winds and showers. In [Rain on the Bay](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip), a wind vane and comparator ring a bell while the rain is still offshore. Wait for the first drops, then step under the copper eaves and listen.

### Three more things to try

- [Grow wheat under glass](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Greenhouse.zip). Use a wall thermometer and redstone to open a vent at 27 °C.
- [Glide along a cliff](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/examples/windward-cove/Windward-Cove-Flight.zip). Hold a wind meter in your off hand to catch lift with elytra or feel the crosswind on bow shots.
- [Send a letter through a wind line](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/FIELD-GUIDE.md#send-a-letter-on-the-sea-breeze). Put a windcatcher at each end and wait for a breeze.

## Put your own build in a wind tunnel

How far does a breeze reach through a window? [Wind Lab](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/wind-lab.md) lets you compare two versions of a static build in 3D. This optional experiment runs locally with OpenCL on Windows x86-64 or Linux x86-64/ARM64.

## Installation

Use Java 21. Match the release, Minecraft version and loader on each client and the server.

- **Minecraft 1.21.1** — NeoForge with Core + Content
- **Minecraft 1.21.11** — NeoForge with Core + Content, or Fabric with Fabric API + Core + Content

Put the gameplay JARs in `mods/`. Core alone provides weather and the [wind API](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/blob/main/docs/wind-sampling-api.md). The instruments, machines and boats need Content. Leave sources and Javadoc out.

**Optional on NeoForge 1.21.1**

- For wind farms and encased fan measurements, add [Create 6.0.10](https://modrinth.com/mod/create/version/UjX6dr61) to Core and Content.
- For moving structures, also add the [Create Aeronautics 1.3.3 bundle](https://modrinth.com/mod/create-aeronautics/version/demX2roU), [Sable 2.0.6](https://modrinth.com/mod/sable/version/fg9dTRz9) and the matching `aerodynamics4mc-compat-create-aeronautics` JAR from the version page. Use this extra JAR only with that setup.

Unzip a sample world into `saves/` so its folder contains `level.dat`. Keep the Create worlds on 1.21.1. For other worlds, use a separate copy on 1.21.11.

**Upgrading to 1.1.0?** Back up the entire world including `aerodynamics4mc/weather/`, then replace the A4MC files together. New and existing dimensions without a saved setting use natural weather. Saved choices carry over. Operators can run `/aero weather classic` in a dimension to keep classic weather or `/aero weather natural` to switch back.

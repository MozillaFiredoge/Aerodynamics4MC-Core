# Aerodynamics4MC

**Put the wind to work in Minecraft.** Drop a feather beside a copper ingot. The copper lands nearby. The feather drifts downwind. Now put a wall in the way and try again.

[**Download on Modrinth**](https://modrinth.com/mod/aerodynamics4mc/versions) · [GitHub releases](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases) · [What's new in 1.1.0](docs/releases/1.1.0.md) · [Field guide & recipes](FIELD-GUIDE.md) · [中文入门](docs/quickstart-zh.md)

**New in 1.1** · Let the landscape shape the weather. Wire a [Cockpit Wind Dial](FIELD-GUIDE.md#read-the-wind-with-redstone) to a row of lamps. With Create on NeoForge 1.21.1, [run a wind farm](#power-a-workshop-with-create). Add Create Aeronautics to [fly copper across the bay](#fly-with-create-aeronautics).

| [▶ 1.0 · Put the wind to work](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4) | [▶ 1.1 · Create & Create Aeronautics](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.1-en.mp4) |
| :---: | :---: |
| [![Watch 1.0 gameplay at Windward Cove](docs/media/cover.jpg)](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.0-en.mp4) | [![Watch 1.1 wind farms and a cargo airship at Windward Cove](docs/media/cover-1.1.jpg)](https://raw.githubusercontent.com/MozillaFiredoge/Aerodynamics4MC-Core/main/docs/media/aerodynamics4mc-1.1-en.mp4) |
| 1:21 · 1080p60 · [中文字幕](docs/media/aerodynamics4mc-1.0-zh-CN.srt) | 0:48 · 1080p60 · [中文字幕](docs/media/aerodynamics4mc-1.1-zh-CN.srt) |

## Start here

Use Java 21. Put matching **Core and Content** JARs in `mods/` on each client and the server. If your launcher only installs Core, add Content from the same version page. On [GitHub](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases), extract both JARs from the ZIP for your version.

| Minecraft | Loader | GitHub ZIP with Core and Content |
| --- | --- | --- |
| 1.21.1 | NeoForge | `Aerodynamics4MC-1.1.0-neoforge-1.21.1.zip` |
| 1.21.11 | NeoForge | `Aerodynamics4MC-1.1.0-neoforge-1.21.11.zip` |
| 1.21.11 | Fabric | `Aerodynamics4MC-1.1.0-fabric-1.21.11.zip` |

Install Fabric API separately when using Fabric.

**Upgrading to 1.1.0?** Back up the entire save, including `aerodynamics4mc/weather/`. Replace the old JARs together. Natural weather now applies to every new or existing dimension without a saved mode. Saved choices carry over. To keep classic weather, an operator can run `/aero weather classic` in that dimension.

**Playing in your own world?** Drop a feather with **Q**, then pick it up to unlock the wind vane recipe. For the sample worlds, unzip a fresh copy into `saves/` for each Minecraft version.

### Optional worlds on NeoForge 1.21.1

**Ready to play?** Import one pack from [GitHub releases](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/releases) as a new instance in the Modrinth App. Choose `Windward-Cove-1.1.0-Create.mrpack` for the three wind farms or `Windward-Cove-1.1.0-Aeronautics.mrpack` for all ten worlds. Open **Singleplayer** and start with **Wake** or **Cruise**.

**Installing by hand?** Use the files below and unzip each world into `saves/`.

| Start at Windward Cove | Add to Core and Content on both sides |
| --- | --- |
| [Wake](examples/windward-cove/Windward-Cove-Wake.zip) · [Reserve](examples/windward-cove/Windward-Cove-Reserve.zip) · [Windworks](examples/windward-cove/Windward-Cove-Windworks.zip) | [Create 6.0.10](https://modrinth.com/mod/create/version/UjX6dr61) |
| [Cruise](examples/windward-cove/Windward-Cove-Cruise.zip) and six more voyages | Create 6.0.10 + [Create Aeronautics 1.3.3 bundle](https://modrinth.com/mod/create-aeronautics/version/demX2roU) + [Sable 2.0.6](https://modrinth.com/mod/sable/version/fg9dTRz9) + **A4MC Create Aeronautics Compat** |

Pick the separate `aerodynamics4mc-compat-create-aeronautics` JAR from the same release **only for the second row**. The signs are in Chinese. The [mill](#power-a-workshop-with-create) and [flight](#fly-with-create-aeronautics) instructions below cover the controls in English.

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

## Power a workshop with Create

[Try the staggered wind farm in Wake](examples/windward-cove/Windward-Cove-Wake.zip). Right-click the cyan and green bearings with an empty hand. Follow the orange path and start the seaward mill. Watch the three rows of lamps. Which of the two mills behind it loses speed?

![An orange windmill upwind of two copper mills at Windward Cove](examples/windward-cove/preview/wake.png)

**Survey a site before building the rotor.** Sneak and right-click a Wind Power Bearing with a wind meter. The reading shows how much wind nearby rotors take from this site. Try it at the cyan mill, then follow the white path to the empty bearing and measure again. Wind changes with the weather, so check both directions when planning a wind farm.

<details>
<summary>Store spare power in Reserve and restart a sheltered mill in Windworks</summary>

[Try the twin mills in Reserve](examples/windward-cove/Windward-Cove-Reserve.zip). Start both bearings with an empty hand. When about half the lamps are lit, follow the orange path down and turn the copper valve. The gate blocks the wind for both mills. Check the barrels under the crushing wheels to see which one keeps working.

![Two rotors, a shared wind gate and a row of lamps showing the reserve](examples/windward-cove/preview/reserve.png)

Craft a **Wind Flywheel** from a Create flywheel, a shaft and an A4MC wind vane. Put it in the shaft behind a Wind Power Bearing. It stores spare wind power and takes over at 16 RPM when the shaft stops. A full wheel can run the example pair of crushing wheels for about 83 seconds. Right-click to check the remaining time. Redstone holds the reserve while allowing it to charge. A comparator reads the charge level. Breaking the wheel empties it.

[Explore the three sites in Windworks](examples/windward-cove/Windward-Cove-Windworks.zip). Start a rotor with an empty hand, check its output with a wind meter, then follow the green path to the silent mill. Open its wind gate with the copper valve and watch the crushing wheels start.

![Three wind-powered copper mills above the bay](examples/windward-cove/preview/windworks.png)

Craft a Wind Power Bearing with a Create windmill bearing, an A4MC wind vane and a copper ingot. Mount the shaft horizontally. Wind along the shaft sets available RPM, and extra sails add stress capacity. Use a wrench to set the rotation direction. Reversing the breeze keeps your setting. Fan jets provide no power. Existing Create windmills keep their original behavior.

Point a wind meter into a Create encased fan's current. Reverse the shaft to switch between push and pull. A turbine probe in wind tunnel mode can send the reading to redstone. The instruments work with Core, Content and Create alone.

</details>

## Fly with Create Aeronautics

[Fly a cargo run in Cruise](examples/windward-cove/Windward-Cove-Cruise.zip) with the [full set of flight mods](#optional-worlds-on-neoforge-1211).

1. Right-click the launch sign with an empty hand, then use the wind meter in slot 3 on the cockpit dial. With a tailwind, pull the stern lever to turn the sail broadside.
2. Look at the sky, right-click the controller in slot 2 and hold **W** toward the green gate. If you are above the dock after the white markers, hold **Shift** to descend.
3. At the green markers, release **W** and right-click to leave the controller. Turn the sail edge-on, then rejoin the controls to dock. Tap **S** to brake.
4. Put the eight copper ingots in the barrel under the green gate. When the lamp lights, fly home in reverse with **S**.

![A cargo airship above Windward Cove](examples/windward-cove/preview/cruise.png)

The meter shows horizontal ground speed and the natural wind along your track. At rest it assumes you will move bow-first. Mount the dial so the display faces the pilot. Powered structures get the most help when the propellers and the breeze push in the same direction and the sail catches the wind. On craft with Levitite, cruise assist tapers off between 1.8 and 2.5 m/s to keep the airship controllable. Ordinary wind pressure still applies. Fan jets do not contribute to the cruise assist. The map uses creative motors, so compare travel times at the same RPM.

<details>
<summary>Try six more voyages by air and sea</summary>

[Try the folding sail](examples/windward-cove/Windward-Cove-Folding.zip). Right-click the sign with an empty hand, turn right and throw the lever. The motor raises the sail. The breeze carries the platform past the markers. Fold the sail at the green posts and watch how far you coast.

[Fly with a cockpit wind dial](examples/windward-cove/Windward-Cove-Cockpit.zip). Launch from the sign first, then turn around and pull the lever under the lamp to trim the sail. Look at the sky and right-click the controller in slot 2. Hold W toward the green gate. The dial pulses the side propellers to counter drift. Switch the lever on top of the dial to try flying without assistance. Return the sail to neutral before reversing home.

![A cockpit dial showing apparent wind on approach to the lighthouse](examples/windward-cove/preview/cockpit.png)

**Build your own dial.** Face the bow when placing it. The needle points downwind. Right-click with an empty hand to switch between ground wind (amber G) and apparent wind (cyan A). Sneak and right-click to change between steady and pulsed redstone. Each horizontal face outputs the wind component toward that side. A comparator reads total horizontal speed. Craft it with copper, glass, copper across the top, redstone dust, a wind vane and redstone dust in the middle, and three copper ingots below.

[Try the manual airship on the same route](examples/windward-cove/Windward-Cove-Windborne.zip). Right-click the left sign with an empty hand, then right-click the linked controller in slot 2. Fly toward the green gate with W, slide sideways with A/D to counter drift and tap Space or Shift to change altitude. Exit the controller with another right-click. Put eight copper ingots in the dock barrel and fly home in reverse with S.

![The airship passing above the harbor with two orange and white windsocks on the bow](examples/windward-cove/preview/windborne.png)

Watch the windsocks on the bow and the pier as you accelerate. The ones on the ship show apparent wind. To make one, use a loom to add a single white stripe across the middle of an orange banner, then stand it on a fence post.

[Visit the fan dock](examples/windward-cove/Windward-Cove-Tug.zip). Release three floating platforms. Turn a copper valve to aim an A4MC fan at the red or cyan sail and light the lamps on the receiving boat. After each quarter turn you can switch the fan off or remove it. At the second berth, launch a barge carrying three Create fans. Watch it recoil as the yellow sail heads for the flags. Reverse the shafts on your own builds to pull a boat closer.

[Take the helm at Windward Cove](examples/windward-cove/Windward-Cove-Helm.zip). Release the boat, pick up eight copper ingots and turn the valve twice to catch the sea breeze. Once the bow reaches the yellow line, turn it twice more to let the dock fans push you alongside the green flags. Put the copper in the receiving barrel to light the lamp.

Prefer a quick comparison? [Release two rafts with different sail angles](examples/windward-cove/Windward-Cove-Twin-Sails.zip).

</details>

Operators can disable the extra horizontal force with `/aero_ca structure_wind false`. [Setup, controls and test results in Chinese](docs/create-wind-zh.md).

## For mod authors

Core provides weather and the [wind sampling API](docs/wind-sampling-api.md). Content adds the instruments, machines, sailboat and survival recipes. Gameplay uses server calculations. The optional local solver provides client visuals. A separate Create Aeronautics compatibility add-on is available for supported packs.

[API examples](FIELD-GUIDE.md#wind-sampling-api-for-mod-developers) · [Build from source](FIELD-GUIDE.md#building-from-source) · [Native solver](native/README.md) · [1.0 release tests](docs/release-1.0-qa.md) · [MIT license](LICENSE)

[![Build status](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/build.yml)
[![Native matrix](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml/badge.svg)](https://github.com/MozillaFiredoge/Aerodynamics4MC-Core/actions/workflows/native-matrix.yml)

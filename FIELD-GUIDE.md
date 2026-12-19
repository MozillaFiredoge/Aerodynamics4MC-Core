# Aerodynamics4MC field guide

[Home](README.md) · [Survival recipes](#survival-recipes) · [First sail](#your-first-sail) · [Wind API](#wind-sampling-api-for-mod-developers) · [Build](#building-from-source)

| Open fan · 1.70 m/s | Two duct rings · 2.58 m/s |
| --- | --- |
| ![In-game wind meter reading at the marked probe. The lamp beyond eight redstone dust is dark.](docs/wind-tunnel-open.png) | ![The same fan, probe and circuit with two copper rings. The lamp is lit.](docs/wind-tunnel-ducted.png) |

## Installation

**1.1.0** · [What's new](docs/releases/1.1.0.md) · [Try a round trip by sail](examples/round-trip/README.md) · [Wind farms and airships](README.md#optional-worlds-on-neoforge-1211)

Use Java 21. For the wind tunnel, instruments and sailboat, install **Core** (`aerodynamics4mc-…jar`) and **Content** (`aerodynamics4mc-content-…jar`) for the same Minecraft version, loader and mod release. Put both in the instance’s `mods/` folder. For multiplayer, install the matching set on the server and each client. Published releases are listed on [Modrinth](https://modrinth.com/mod/aerodynamics4mc/versions).

| Minecraft | Loader | What to install for gameplay |
| --- | --- | --- |
| 1.21.1 | NeoForge | Core + Content |
| 1.21.11 | NeoForge | Core + Content |
| 1.21.11 | Fabric | Fabric API + Core + Content |

Core alone provides weather and the wind API for other mods. Leave sources and Javadoc out of `mods/`.

**Optional on NeoForge 1.21.1** · Add Create 6.0.10 to the pair for wind farms and encased fan measurements. To move structures with wind, also add the Create Aeronautics 1.3.3 bundle (includes Simulated), Sable 2.0.6 and the matching `aerodynamics4mc-compat-create-aeronautics` JAR. Leave the compatibility JAR out of other setups.

**Upgrading to 1.1** — Back up the full world first, including its `aerodynamics4mc/weather/` directory. Replace older Core and Content JARs together on both sides. New and existing dimensions without a saved weather mode start in `natural`. To keep classic weather after upgrading, an operator can run `/aero weather classic` in the relevant dimension before or after the upgrade. All saved choices carry over.

## Test the wind with a feather

Face across the wind and drop a feather with **Q**. Watch which way it drifts. Stand just downwind of a solid wall and try again. Pick up the feather to unlock the wind vane recipe.

Only airborne feathers catch the outdoor breeze. They settle on the ground, and the wind stops carrying them after two seconds on a long fall. A fan, windcatcher line or chimney can still move cargo in its path.

## Read the wind with redstone

Craft a [Cockpit Wind Dial](#survival-recipes) and leave the space above it clear. Put a redstone lamp on the east side and another on the west. Aim a fan across the top of the dial toward the east. The needle points downwind and the east lamp lights. Reverse the airflow and the west lamp takes over. You can do this with Core and Content alone.

- Each horizontal face powers the side the wind blows toward. A comparator reads total horizontal speed. Sneak and right-click with an empty hand to switch between steady and pulsed output. Power the dial from above or below to mute the side outputs.
- On a [moving deck](README.md#fly-with-create-aeronautics), face the bow when placing the dial. Right-click with an empty hand to switch between ground wind (amber G) and the wind you feel as you move (cyan A). Use a wind meter on the dial for a sail suggestion based on your course and the natural wind.

## Your first wind tunnel

You need one fan, a wind meter and 16 ducts. A turbine probe and eight redstone dust let you turn the measurement into a circuit.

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
- **Extend the line.** Most grounded items need 1.25 m/s to slide. Paper, feathers and vanilla maps need 0.35 m/s. On ordinary stone an iron ingot stalls around block six in a free jet. Try a hopper at block nine, then build three duct rings around blocks two through four. A full clear or stained glass block directly beside the bore can replace one of the eight ducts in each ring. Leave the corners intact. Panes leave a gap.
- **Divert the next item.** Aim a second fan across block seven from one block away. Put a hopper four blocks down that branch. Switch the side fan on to turn the next delivery into the branch. Opposing jets can cancel. Upward jets can also lift loose items.
- **See what arrived.** Put a probe in the floor in tunnel mode to read airflow. Use a comparator on the receiving barrel to light a separate lamp while it holds cargo. Stop the fan mid-delivery, then restore power to send the same item on its way.

The server applies the measured fan velocity to ordinary dropped items every two ticks. Stacks keep their normal pickup, merging and despawn rules. A solid obstruction or liquid stops the jet. The example uses a flat stone floor and the default fan speed. Slippery floors, a running throw or a full hopper can change where items stop.

## Send a letter on the sea breeze

[Watch seven letters cross the pier](examples/windward-cove/preview/crosswind.mp4) · [Play the Crosswind survival save](examples/windward-cove/Windward-Cove-Crosswind.zip) · [Building and test notes in Chinese](docs/phase2-wind-mail.md)

![The two windcatchers, glass passage and sorting lamps on the pier](examples/windward-cove/preview/crosswind.png)

Leave the levers off. The upper lamp predicts where the breeze will take the next letter. Press the stone button on the dropper and watch the paper cross the glass. A lower lamp means mail is in the barrel. Turn **both** roof grilles with an empty hand and send a reply. The rear lever enables automatic backup for eastbound paper. Try it with the grilles still reversed.

1. Craft two windcatchers. Seal a horizontal **1×1 passage, 3–17 air blocks long**, including the two end cells. Use full cubes for its walls, floor, roof and end caps. Glass makes a good window. Duct blocks on the four inner faces reduce drag.
2. Replace the first and last roof blocks with windcatchers. Clear the block above and in front of each grille. Face one into the breeze and the other downwind. Empty-hand use reverses a grille. Sneak-use turns it 90°. The passage can run across the wind.
3. Replace the floor at each end with a hopper pointing into a barrel. Aim a dropper down through the middle of the roof. Use a wind meter on either grille for the pressure difference, flow and cargo class. Sneak-use adds the length, lining, passive flow and comparator signal.
4. A comparator reading the receiving windcatcher gives **7** for light cargo or **15** for all items. The other end reads **0**. When the breeze cannot move paper, both read zero. A tunnel probe in the floor reads the combined speed, including any inward-facing fan in an end cap. The windcatcher signal ignores fan pressure so a standby circuit can switch off when the breeze returns.

The new save uses natural weather and a simulated morning on this coastline. Windcatchers sample the existing server weather in any world. In a sheltered or calm spot, try a more exposed roof or use a powered fan. The server never requests chunks for a wind line. Keep the whole assembly loaded. Items waiting for wind can despawn.

## Let a room breathe

[Watch a skylight test](examples/windward-cove/preview/cabins.mp4) · [Try the three cabins](examples/windward-cove/Windward-Cove-Cabins.zip) · [Measurements and model limits](docs/phase2-room-air.md)

![Three identical cabins with yellow, teal and blue pennants](examples/windward-cove/preview/cabins.png)

Each cabin has one campfire. The yellow cabin is sealed. The teal one has opposite windows at the same height. The blue one has low windows and roof hatches. Both ventilated cabins have **four openings**. In the blue cabin, shut the door, keep the fire lit and close both hatches. Watch the air exchange rate fall and the temperature rise. Reopen them. Warm air can drive ventilation even on a calm day.

- Hold the wind meter indoors to watch the room temperature, outdoor reference and air exchange rate. Sneak-use on the interior face of a wall for opening heights, directions and flow. Use the meter on a heated room exchanging at least 0.20 m³/s at more than 1°C above ambient to earn **A Breath of Fresh Air**.
- Use full blocks for walls. Try fence gates for side windows and wooden trapdoors for roof hatches. A windcatcher mounted **above** a roof opening with the grille clear can help or oppose the draft. A tunnel probe in the sill of a monitored window can read its flow.
- Replace a wall block with a room thermometer, dial facing outside and air immediately behind it. Use the dial to read the room. A comparator reads the positive temperature difference in 1.5°C steps, up to 15. A thermometer also saves the indoor temperature between sessions.
- The server models a single well-mixed volume of 8–384 cells within 12 × 8 × 12 blocks, using loaded chunks only. Campfires and sunlit glass roofs provide heat. Body temperature is unchanged.

## Ride the sea breeze at Windward Cove

[Watch both flights and the archery trial](examples/windward-cove/preview/flight.mp4) · [Download the survival save](examples/windward-cove/Windward-Cove-Flight.zip) · [Measurements and limits](docs/phase4-flight.md)

![Gliding past the headland towards the cyan and orange gates](examples/windward-cove/preview/flight.png)

The save starts with elytra equipped and a wind meter in your off hand. Face straight ahead, sprint along the yellow lane and jump just before the edge. Press jump again as you start falling. Keep the cliff on your right. Aim for the striped pier beyond the orange gate. Try the same launch with an empty off hand.

Walk through the gap to the blue lane. Stand on the central light and draw the bow fully. Aim at the white light **above** the target to allow for arrow drop. Check the shot through the spyglass. If the breeze pushes right, try the yellow mark to the left. A hit lights the lamps. Vanilla shot spread still applies.

In any world with Content, **equip a wind meter in your off hand** to catch rising air with elytra or let ordinary arrows from a bow drift in crosswinds. Put it away for vanilla gliding and new shots. The meter never steers you. Sneak-use it outdoors in natural weather to check local lift and how the air feels. Heat and cold are informational.

## Listen for rain at Windward Cove

**Rain on the Bay**

[Watch the new playthrough with in-game sound](examples/windward-cove/preview/rain-on-the-bay.mp4) · [Play the survival save](examples/windward-cove/Windward-Cove-Rain-on-the-Bay.zip) · [Field notes and readings (中文)](docs/phase6b-weather.md)

Walk three or four blocks toward the lighthouse. Watch the pennants as the breeze eases. Look for a streak of rain over the sea under the lower of two cloud layers. Listen for the shower before it reaches the pier, then step back under the copper eaves. Try the same shower under a spruce tree. Use the current Core and Content jars, enable Weather and Ambient sounds and turn shader packs off to see the extra geometry.

### Original storm watch circuit

[Watch the 53-second playthrough with sound](examples/windward-cove/preview/storm.mp4) · [Download the survival save](examples/windward-cove/Windward-Cove-Storm.zip) · [Circuit and measurements (中文)](docs/phase3-storm-watch.md)

![The bell is ringing on the pier as a shower reaches the lighthouse](examples/windward-cove/preview/storm.png)

Start a fresh copy with the matching Core and Content jars. The first lamp is already on. Look over the bell at the clouds above the lighthouse. When the bell rings and the second lamp lights up, walk out to the end of the pier. Keep the wind meter in hand. Back up under the copper roof and listen again.

The save resumes the two-layer atmosphere on day four, before a shower. Daylight keeps advancing. Timing depends on the world and the players. In any world running `/aero weather natural`, a comparator behind a wind vane reads **5** for high cloud water, **10** for precipitation in a neighbouring column and **15** for local precipitation. The highest applicable signal wins. **0** means no signal or no natural field. Heavy cloud alone can clear without rain.

**Gusts ahead of rain.** In natural weather, evaporating rain can send cool air ahead of a shower. Watch the pennant and compare the wind meter with the bell. An opposing breeze can weaken or turn before the first drops reach you. The original video shows the Phase 3 timing. [Cold pool trials and replay instructions (中文)](docs/phase6a-cold-pools.md)

Opening an older weather save can update its atmosphere and region files. Use a separate copy if you plan to go back.

## Grow wheat in a seaside greenhouse

[Watch the windows open](examples/windward-cove/preview/greenhouse.mp4) · [Try the two greenhouses](examples/windward-cove/Windward-Cove-Greenhouse.zip) · [Wiring and measurements (中文)](docs/phase2-greenhouse.md)

![Two glasshouses on the pier with orange and green paths](examples/windward-cove/preview/greenhouse.png)

Both beds start with 30 wheat plants and no campfires. Leave the orange lever alone until the wind meter reports overheating. Watch the green house open its own low vent. Then pull the orange lever, step inside and shut the door. Look for green sparkles when a plant gains an extra growth stage.

- Plant wheat, carrots, potatoes or beetroots on moist farmland. Leave air above each plant up to a single layer of clear or stained glass blocks with open sky above. Place a room thermometer in the wall. Sunlight warms the room. Shading the roof cuts both heat and light.
- At **18–28°C** with enough sun, eligible plants share a growth counter. At clear noon, 30 young plants earn one extra growth stage for one plant about every four seconds. Extra thermometers do not multiply the effect. Ordinary growth continues outside the temperature range. Setting random tick speed to zero also stops the bonus.
- Sneak-use the thermometer with an empty hand to toggle thermostat mode. Its comparator turns on at **27°C** and off at **20°C**. Wire it to a low fence gate and leave a high outlet open. The default mode still measures the indoor–outdoor temperature difference.
- Use a wind meter in a ventilated greenhouse with active bonus growth, no lit campfire and at least 0.20 m³/s of air exchange to earn **A Growing Breeze**. Sneak-use on the dial for roof exposure, heat input, plant count and ventilation details.

## Survival recipes

Picking up the ingredient in the second column unlocks the recipe in the crafting table’s recipe book.

| Craft | Unlock ingredient | 3×3 crafting table |
| --- | --- | --- |
| Sailboat | White wool | White wool at the top centre, a stick in the centre, any three planks across the bottom |
| Wind meter | Compass | Compass in the centre, eight feathers around it |
| Meteorological map | Wind meter | Wind meter in the centre, eight sheets of paper around it |
| Fan | Redstone dust | Redstone dust in the centre, iron ingots above and below, any planks on either side |
| 8 ducts | Copper ingot | Four copper ingots, one on each side of an empty centre |
| 2 windcatchers | Duct | Three copper ingots in a row, a duct under each outer ingot |
| Room thermometer | Glass | Copper, glass, copper in one row and copper, redstone dust, copper below |
| Wind turbine probe | Redstone torch | One redstone torch centred above a row of three copper ingots |
| Wind vane | Feather | A feather followed by two iron nuggets in a row, with a stick under the middle nugget |
| Cockpit Wind Dial | Wind vane | Copper, glass, copper across the top. Redstone dust, wind vane, redstone dust in the middle. Three copper ingots along the bottom |

With Create on NeoForge 1.21.1, there are two more recipes. Place the ingredients in any order.

| Craft | Unlock ingredient | Combine with |
| --- | --- | --- |
| [Wind Power Bearing](README.md#power-a-workshop-with-create) | Create windmill bearing | Wind vane and copper ingot |
| [Wind Flywheel](examples/windward-cove/Windward-Cove-Reserve.zip) | Create flywheel | Wind vane and Create shaft |

## Your first sail

**There and back**

[Try Eastbound or Crossing](examples/round-trip/README.md) · [Watch both runs](examples/round-trip/there-and-back.mp4) · [Read the field notes](docs/phase6c-sailing.md)

Sail from the red flag to the cyan flag, take the paper from the barrel and bring it home. Before you leave, open the meteorological map at sea level and click the other landing’s cell. Read **Out** and **Back** together. Both describe the wind right now. A dashed section marks a possible lull. Check the shore with a wind meter and take another reading before returning.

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

These two peaceful survival saves use Core and Content. Extract one into `saves`. Both start in calm air with natural weather enabled. The instructions on the signs are in Chinese. Use a separate copy for each Minecraft version.

* **Twin chimneys.** Use the meter on the red target under each opening. Press the button on the tall chimney with an empty hand and step back. Look for a copper ingot in the glass shaft. A horizontal fan at the rim sends it into a hopper. The lamp under the upper deck lights when the barrel receives cargo. Block the intake and compare the readings.
* **Ridge.** Use the meter outdoors by the flag, then inside the cabin. Watch the smoke, pennant and vane as the day progresses. A roof and solid walls can shelter the meter even when the weather map shows wind in the area.

With Content installed, use a wind meter on an outdoor campfire for instructions. Leave a 1×1 shaft above a lit campfire. Enclose it with full blocks for 3–16 courses. Leave one side inlet in the first course, with two clear blocks extending out from the shaft. Leave the top open. Place a probe directly below the inlet and sneak-use it with an empty hand to select tunnel mode. The chimney works in calm weather. It lifts dropped items when the updraft is strong enough. It does not set the outdoor wind.

## Sail the mail route

[Download Windward Cove – 海上邮路](examples/windward-cove/Windward-Cove-Passage.zip) · [Route and controls (中文)](examples/windward-cove/README.md) · [Weather model and tests (中文)](docs/thermal-weather.md)

![Copper-roofed post office at the end of the yellow course](examples/windward-cove/preview/passage.png)

Install matching Core and Content JARs. Extract the save into `saves`. The map is in 1.21.1 format. Use a separate copy for 1.21.11. This peaceful survival world starts with a boat, a wind meter, a weather map and a shipment of copper. Daylight advances. The save includes the late morning breeze, computed on this map from still air at sunrise to tick 5500.

1. Use the weather map while looking into open air. Arrows point downwind. At sea level, pick a cell southeast of the gold dot to see the approximate distance between cell centres and the current wind for both directions. Page up to inspect winds aloft. Sailing advice returns when you come back to sea level. Check shallows and local shelter in person. Keys **1–5** switch fields, **− / +** change scale and **Page Up / Page Down** change altitude.
2. Launch at the pier. Follow the **yellow** pairs to the copper roof at **X 108, Z 76**. In light air, hold W to paddle. Put one copper ingot in the left barrel and take the amethyst receipt from the right. Retrieve the copper to reset the circuit. The comparator detects any item.
3. Sail home. At the workshop east of the cottage (**X 10, Z −7**), put the receipt in the high intake barrel, turn on the main fan and press the button. Leave the side fan off and watch the blue destination lamp.

## Watch a sea breeze form

[Get the fixed-noon weather station](examples/windward-cove/Windward-Cove-Natural.zip) · [Early prototype recording](examples/windward-cove/preview/natural.mp4)

In either save, use the meter outdoors to compare the ground and air temperatures as the wind builds. Sneak-use for the water fraction, stored soil water, pressure and cloud water. The older video shows a wetter starting atmosphere. A fresh world can now stay dry for several days.

Natural weather works in an existing world. No custom generator, new seed or pregeneration is required. The server samples already loaded blocks, including player edits. For unseen terrain it estimates elevation and surface type from the world's own generator without requesting chunks. An uninterrupted flat grass plain can stay calm. Add a lake and its different heating rate can create a breeze.

The experimental two-layer model runs on the server CPU. Daytime heating and nighttime cooling balance over a clear day at the reference temperature. A coast can develop an onshore breeze by day and an offshore breeze at night. Nearby players share weather. Up to four separated areas per dimension can run at once. Departing areas retain surveyed terrain, heat, wind and moisture. Returning after a long trip weakens old gusts and allows a short catch-up. Unattended regions have no continuous simulation. See [weather storage, limitations and reproducible tests](docs/thermal-weather.md).

Version 1.0.0 defaults to `classic` and 1.1 defaults to `natural`. With admin permission, use `/aero weather` to check the current mode. Use `/aero weather observe` to compare both models while classic weather drives gameplay, `/aero weather natural` to let the simulation drive local weather, sailing and instruments, or `/aero weather classic` to pause it. The selection takes effect on the next refresh. Back up the world's `aerodynamics4mc/weather/` directory with the rest of your save. Each dimension stores explicit mode choices, a versioned atmosphere snapshot, a rotating backup and sparse regional history. History grows as you explore. The model leaves the vanilla global weather cycle alone.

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

The Core and Content JARs are collected under `build/libs/<version>/`.

The release workflow builds the native solver for Windows x86-64, Linux x86-64, Linux ARM64 and macOS ARM64. Local Gradle builds package the libraries already present on disk. Build the solver before running Gradle to include your host library. Toolchain and OpenCL options are in the [native build guide](native/README.md).

```bash
cmake -S native -B native/build
cmake --build native/build -j
./gradlew buildAndCollect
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

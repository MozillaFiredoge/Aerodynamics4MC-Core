# 1.0.0 release checks

The release pairs are NeoForge 1.21.1, NeoForge 1.21.11 and Fabric 1.21.11. Players need the Core and Content JARs from the same pair. Fabric also needs Fabric API. [Player notes](releases/1.0.0.md) are prepended to the generated changelog when the version matches the Git tag.

## Reproduce locally

Build the native libraries first using the [native guide](../native/README.md). For the commands below, stage the x86-64 libraries under `native/dist/natives/{linux-x86_64,windows-x86_64}/` or use the local build paths from the guide. Use Python 3.11+ and a Java 21 toolchain.

```bash
export MOD_IS_RELEASE=true PUB_DRY_RUN=true
./gradlew --no-parallel --max-workers=1 buildAndCollect :1.21.1-neoforge:createServerLaunchScript :1.21.1-neoforge:createClientLaunchScript
python3 tools/check-release.py
python3 tools/check-integration-contracts.py
python3 tools/check-wind40-client.py
python3 tools/check-coarse-grid-runtime.py --skip-build
JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=4 python3 tools/check-coarse-grid-runtime.py --skip-build --room-cost
```

The checker inspects the collected files, including loader metadata, the Core dependency, recipes, native machine types, JNI names and library hashes across the three targets. The tag workflow builds four native targets and requires `python3 tools/check-release.py --all-natives` before uploading and again before platform publishing. The publishing job uses the downloaded artifacts. A mismatched tag stops validation without deleting anything.

## Room callback measurements

NeoForge 1.21.1 on an i5-11400H under Java 21. Values below are from the second pass of the same local benchmark before and after caching. Each run advances the world clock for 400 warm-up ticks before timing callbacks on the server thread. Timing excludes the rest of the game tick. Allocation is per tick. A cabin has 5 × 5 × 4 interior cells, a lit fire and a gauge. The shed has one open-sided roof above 100 fires.

| Fixture | Ticks | Mean ms before → after | P95 ms before → after | Bytes before → after |
| --- | ---: | ---: | ---: | ---: |
| Outside, 100 fires | 2,000 | 0.006 → 0.001 | 0.012 → 0.004 | 5,760 → 624 |
| 3 cabins | 3,000 | 0.015 → 0.008 | 0.056 → 0.039 | 8,677 → 1,220 |
| 100 cabins, 11 blocks apart | 1,000 | 0.413 → 0.251 | 0.940 → 0.521 | 296,051 → 48,468 |
| 100 cabins, 10 blocks apart | 1,000 | 0.406 → 0.224 | 3.834 → 0.477 | 296,384 → 48,528 |
| Shed | 800 | 0.542 → 0.039 | 1.416 → 0.242 | 552,598 → 27,966 |

The checked-in `--room-cost` fixture repeats these layouts using public meter readings for setup. On the rebuilt candidate, the 10-block layout averaged 0.231 ms, with 0.484 ms P95 and 48,208 bytes allocated per tick. The numbers vary with hardware, GC and concurrent load.

Each level allows 12 scheduled enclosure scans per tick. A deferred gauge preserves its output and retries on the next cycle. Successes and failures are rechecked after 200 ticks or after nearby edits or chunk changes. Temperature and airflow still update on a ten-tick cadence. A direct measurement bypasses the scheduled budget.

## Two-player check

Two local Minecraft clients joined an isolated NeoForge 1.21.1 server on the same machine. Both pinned different routes while a fixture changed a cabin roof, wrote 24 blocks per tick, released a distant forced chunk and brought it back. Taking a meter reading while that chunk was absent returned no room and left the chunk absent. The remote gauge and 18-cell room were present on reload. Chart requests left the loaded chunk count unchanged.

These are server tick event timings from Pre to Post on the second run using already generated terrain. The slices overlap the complete sample.

| Segment | Ticks | Mean ms | P95 ms | Max ms |
| --- | ---: | ---: | ---: | ---: |
| Both clients online | 255 | 17.16 | 42.57 | 85.78 |
| Construction and unload | 110 | 22.46 | 54.49 | 85.78 |
| Reload | 45 | 13.50 | 24.94 | 64.53 |
| Steady | 54 | 10.09 | 17.83 | 26.41 |

The first run included a 6.79 s tick when the fixture synchronously forced a distant chunk and built the two cabins. The repeat on saved terrain took 25.74 ms for that operation. The fixture issued the force request explicitly. The construction P95 still exceeded the 50 ms budget for 20 TPS. These short runs do not establish a player capacity for public servers.

## Coverage and remaining release work

- An isolated copy of the Git index built all three targets with only the two freshly compiled x86-64 libraries staged. All non-directory files in the six runtime JARs matched the local test build byte for byte. The NeoForge archives differed in empty directory entries. The Fabric archives were identical. A Gradle dry run selected the collected pairs and sources without scheduling a second mod build.
- The isolated server exercised recipes, workshop routing, chimneys, wind lines, sailing, room heat, greenhouses, atmosphere and wind packets. The room tests include removing and rebuilding the roof and heating without a gauge at odd Y.
- NeoForge 1.21.11 completed the Eastbound round trip and Fabric 1.21.11 completed Crossing. Both clients returned with the paper. The item remained in the Fabric player inventory after reloading the upgraded save. The two-client setup used loopback networking and software rendering.
- The Linux and Windows x86-64 libraries were built from source and exercised with a 24 × 16 × 16 wind tunnel for four solver steps. Linux used CPU OpenCL and Windows used an RTX 3050 Ti. This checks library loading and solver dispatch.
- A NeoForge 1.21.11 Eastbound run with a silent OpenAL device hit the 247-channel sound limit. A separate instrumented trip completed without exhaustion. At tick 1,222, the sound engine held 202 instances of `minecraft:block.trial_spawner.ambient` and one wind breeze loop. Check this route with a normal audio device before attributing any dropouts to the wind mix.
- Before public distribution, verify the full four-library CI build, including Linux ARM64 and macOS ARM64. The local x86-64 checks leave ARM runtime behavior untested. Platform credentials, upload and launcher file selection also need a real release environment.

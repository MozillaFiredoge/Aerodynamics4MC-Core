# 1.1.0 release checks

[English release notes](releases/1.1.0.md) · [中文更新说明](releases/1.1.0-zh.md) · [Modrinth description](modrinth-description.md)

## Files in the candidate

The 17 JARs comprise three sets of Core, Content, their sources and Core Javadoc, plus the Create Aeronautics add-on and its sources for **NeoForge 1.21.1 only**. The three gameplay ZIPs each contain exactly two JARs. Create stays optional in Content. A player using only Create should leave out the Aeronautics add-on.

The two Windward Cove packs ship A4MC and fresh copies of the saves. Their manifests pin the external downloads, file sizes, SHA-1 and SHA-512. The launcher downloads Create for both packs, plus Sable and Create Aeronautics for the full pack. The SHA-256 manifest covers 22 downloads.

## Reproduce the checks

Use a fresh build directory, Java 21, Python 3.11+ and the four libraries under `native/dist/natives/`. See the [native build guide](../native/README.md). The tag workflow builds these libraries from source. Keep `MOD_IS_RELEASE` set for both the build and the runtime tests.

```bash
export MOD_IS_RELEASE=true PUB_DRY_RUN=true
python3 tools/check-integration-contracts.py
./gradlew --no-parallel --max-workers=2 buildAndCollect :1.21.1-neoforge:createServerLaunchScript :1.21.1-neoforge:createClientLaunchScript
python3 tools/check-release.py --all-natives --stage build/release-assets
(cd build/release-assets && sha256sum -c SHA256SUMS.txt)
python3 tools/check-wind40-client.py
python3 tools/check-coarse-grid-runtime.py --skip-build
python3 tools/check-coarse-grid-runtime.py --skip-build --weather-origin worldgen
python3 tools/check-coarse-grid-runtime.py --skip-build --weather-origin flat
PUB_USE_COLLECTED=true ./gradlew publishMods --dry-run
```

Use an empty staging directory each time. A previous build that included the 1.21.11 compatibility add-on will fail the file list check. Rebuild into a fresh collection directory to avoid carrying forward those files.

For the Create tests, point the commands at installed NeoForge 21.1.268 server directories with their own accepted EULA, libraries and mods. The tests use disposable copies. The farm tests need Create 6.0.10. The cargo test also needs the Create Aeronautics 1.3.3 bundle and Sable 2.0.6.

```bash
python3 tools/check-create-wind.py "$CREATE_SERVER" --wake
python3 tools/check-create-wind.py "$CREATE_SERVER" --reserve
python3 tools/check-create-wind.py "$AERONAUTICS_SERVER" --cruise
```

## Local results

| Configuration | Observed result |
| --- | --- |
| NeoForge 1.21.1, Core and Content | Recipe unlocks, workshop, sailing, greenhouse, room climate, wind tunnel, atmosphere and packet tests passed without Create. |
| Weather in fresh and restored worlds | The generated Overworld started in natural mode. The terrain probe kept the loaded chunk count at 841. The flat-world test covered saved modes, checkpoint recovery, overlapping fields, three separated players and regrouping. |
| Create only | Wake and Reserve passed after a server restart. With the gate closed, the direct shaft stopped and the buffered shaft continued at 16 RPM. |
| Create Aeronautics | Cruise completed the cargo route. At Y=130, a 1 m/s tailwind and 143 RPM on both propellers, the same craft travelled 32.891 blocks with its sail furled and 40.132 with it open in 600 ticks. |
| Minecraft 1.21.11 | Scripted clients delivered the return paper on Crossing with Fabric and Eastbound with NeoForge. The first NeoForge process was interrupted. A fresh, smaller-window run finished. |
| Demo packs | Reconstructed both instances from the pack files and locally cached downloads verified against the manifests. A scripted client loaded Wake and observed 11/9/12 lights after startup. Another assembled the Cruise airship and located its dial. |
| Packaging | The verifier rejected the two obsolete compatibility JARs. Staging the corrected input twice produced identical files. Both publishing paths selected Core as primary, Content and Core sources as attachments, and Compat only for NeoForge 1.21.1. |

The local build reused the four native binaries from the 1.0.0 CI build. The native sources are unchanged and the corresponding bytes match the archived 1.0.0 Core JAR. ARM hardware, a clean launcher download and live platform uploads remain untested. Create logged network-space warnings after the Cruise client had saved all dimensions during shutdown. The scripted trips cover gameplay. Performance on a public server needs separate measurement.

## Publication

The release tag is `1.1.0`. Tagging and pushing can publish to external services. Check the repository publishing switches before a public run. Review the fresh CI artifacts and verify that launchers expose Content and the optional add-on. The tagged links in the player notes resolve once the tag is public. The README links to the 1.0 gameplay trailer and the 1.1 Create showcase side by side. Both English videos include separate Chinese subtitle files.

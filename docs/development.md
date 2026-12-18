# Development

## Build

Use JDK 25. From the repository root, run `./gradlew runDatagen` and then `./gradlew build`. On Windows use `gradlew.bat`. The mod JAR is written to `build/libs/`. See the [installation guide](../README.md#installation) for runtime dependencies.

## Java formatting

Use JDK 25 and a Git checkout containing commit `68fc891`. Spotless checks Java files changed since that baseline, including new sources and tests. Generated sources are excluded. Run `./gradlew spotlessApply` to format or `./gradlew spotlessCheck` to verify. The normal build runs the formatting check and `eventTest`.

## HUD preview

Install the same build on the client and server. In a world, run `/atdhud demo` to preview a single achievement, a burst, an ability unlock, a milestone with a simultaneous unlock, and a stack of three notifications over 21 seconds. From second 14, a join, an unlock and an invitation arrive 800 ms apart. They share the upper-right stack with Minecraft toasts, newest first. The preview uses local example values and leaves real progress untouched. Use `/atdhud stop` to return immediately.

### Trailer recording

Run `/atdhud trailer` for a 60-second take. The camera stays under your control. Use F1 to hide the hand as well. Music is added during editing. The team and achievements are local examples. The menu is a visual preview and movement and clicks still control the game. Opening chat or a screen reveals the regular UI while the clock keeps running. Use `/atdhud stop` to end early.

| Time (seconds) | Shot | Retake |
| --- | --- | --- |
| 0–9 | Opening flyover | |
| 9–13.2 | Invitation | `/atdhud trailer invite` |
| 16–21 | Team menu | `/atdhud trailer team` |
| 24–30 | Shared progress | `/atdhud trailer progress` |
| 32–38.6 | Three stacked notifications and boat unlock | `/atdhud trailer stack` |
| 43–46.3 | 250-achievement milestone | `/atdhud trailer milestone` |
| 46.3–60 | Closing flyover | |

Each retake adds 2.5 seconds of clean footage before and after the scene.

## Multiplayer integration test

Pass `--menu` after the server directory to exercise the menu protocol with two primary bots and two additional teammates for the milestone test. This covers server responses and persistence. Check rendering and controls separately in the game client. To also check ability locks, build with `./gradlew build abilityProbeJar` and add `--probe`.

With JDK 25 on PATH or in JAVA_HOME and Python 3.10+, run `python tests/duo.py <fabric-server-directory>` after building. The prepared server directory must include `fabric-server-launch.jar`, an accepted `eula.txt`, Fabric API in `mods/` and BACAP in `world/datapacks/bacap.zip`. Use a single Together jar in `build/libs/`.

The test creates a fresh loopback-only server under `build/duo-*`. Two protocol clients exercise invitations, permissions, shared criteria, rewards, offline changes and restarts. The last phase simulates cooldown expiry in the stopped test world. The test checks team packets, not graphical rendering.

### Normal progression checks

Build with JDK 25 and `./gradlew build abilityProbeJar`. Run each mode separately from the repository root against the prepared server directory above. Both use a temporary world and three survival clients (one solo and two teammates).

- `python tests/duo.py server --route` uses only BACAP and the normal mod. It exercises kill and inventory triggers through the iron-tool checkpoint. Commands stage mobs, damage, loot and crafted outputs. The test compares saved completions, without granting advancements. It does not simulate travel, crafting or resource availability.
- `python tests/duo.py server --progression` awards synthetic criteria on consecutive ticks, alternating teammates. It checks server locks against the normal progression and tests using an eye on a portal frame inside a simulated stronghold. Only the disposable test server loads the probe jar.
- The second run also writes `synced.txt`, `thresholds.txt` and `gates.csv` in the printed test directory. Re-run the analysis with `python tests/gates.py build/duo-...`. Each row counts candidate advancements before a threshold. The filtered column also postpones entire chapters and removes large challenges. Unknown conditions can still count as candidates, while function-only grants are excluded. These counts cannot establish a full survival route.

#### Normal baseline, 26.3

The December 18 run used 1,256 synced BACAP and vanilla entries. A fresh player got `blazeandcave:bacap/root`. A pig kill added `minecraft:adventure/root`, `blazeandcave:biomes/root` and `blazeandcave:animal/bacon`, enough for jump. The staged route passed 4, 10, 32, 50, 71, 104, 116 and 140 points. The separate score sweep checked all 151 abilities through 730 points.

Entering an active End portal unlocks at 471. Inserting an eye into a frame inside a stronghold failed at 471 and 505 and succeeded at 506 on all three clients. Plan for 506 on a fresh world. The gate scan found no shortage of candidates even with the End chapter excluded until 660. This leaves an open survival test for resource access and progression through 224 (Nether), 506 (stronghold) and 730 (enchanting table) without staged items or mobs.

## Local performance comparison

See the [local test report](local-benchmark.md) for measurements and limitations.

Build the probe and production jars as for the progression checks above. Use JDK 25, a local prepared server and the same machine for every run. Run the following separately, with no other workload changes.

```sh
python -B tests/duo.py server --bench base
python -B tests/duo.py server --bench core
```

The core profile downloads Lithium and FerriteCore from Modrinth, checking SHA-512 against `tests/mods-26.3.json`. Other entries in the manifest are candidates only. Each run creates a fresh loopback-only server in the printed build folder. No existing server world or mods are changed. Keep these offline-mode test files local.

The JVM uses a 4 GiB maximum heap and reports five processors to Java. This does not enforce a hosting CPU quota. View and simulation distances are 8 and 5, seed 42. The protocol clients use uncompressed local connections. Each phase measures 200 ticks using the server tick-time buffer and elapsed time. The phases are empty server, five stationary players (a team of four and one solo), the same players with 80 cows, then 40 team advancements and a separate forced save phase with the cows still present. Natural spawning is disabled. The server tick timer excludes some work between ticks. Heap is the highest sampled used Java heap within a phase, not total process memory.

Run `python -B tests/bench_report.py build/duo-... build/duo-...` with the printed paths after shutdown. It reads `results.json` and the local Flight Recorder profile `bench.jfr`. Server thread stack counts are approximate samples from inside each phase. Sparse samples cannot quantify mod overhead. Repeat in reverse order before interpreting small differences. This test does not measure chunk exploration, Internet traffic or 50 simultaneous players.

### Mob AI comparison

[Event server shortlist](event-server.md) and [AI results](ai-benchmark.md). Run each profile on its own, in sequence, with the same test server directory and JDK as above.

```sh
python -B tests/duo.py server --bench ai-control
python -B tests/duo.py server --bench ai-servercore
python -B tests/duo.py server --bench ai-lazy
python -B tests/duo.py server --bench ai-range
```

Append `--behavior-only` to an AI command to run only the delayed pursuit, with results in `delayed.json`. All four include Lithium and FerriteCore. ServerCore uses defaults in `ai-servercore`. The `ai-range` profile also enables its activation range. Only `ai-lazy` loads LazyAI. The test verifies the mob count before and after each pair of 200-tick samples at 100, 300 and 500 cows. Ten zombies then pursue stationary villagers in separate lanes. The last phase records how many zombies reached the end of each group of five lanes. A runner reaching the last four blocks does not establish that it attacked. A second set of lanes opens after a 12-second delay to avoid new-entity grace periods. Inspect `delayed.json`, `pursuit.json`, `results.json` and `bench.jfr` using the paths printed by the harness and the same reporting command as above.

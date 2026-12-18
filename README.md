# ATD: Together

Fabric 26.3 team edition of [AchieveToDo](https://github.com/diskria-minecraft/achievetodo), based on [Averroesmc's port](https://github.com/Averroesmc/achievetodo/tree/port-26.3). The mod ID remains `achievetodo`. Install Together on both sides in place of the original.

Build with JDK 25. Run `./gradlew runDatagen` first, then `./gradlew build`. Install Fabric API and BlazeandCave's Advancements Pack 1.21.1. Set `achievetodo-configName=normal` in server.properties before creating a world. Leave BACAP cooperative mode disabled.

## Java formatting

Use JDK 25 and a Git checkout containing commit `68fc891`. Spotless checks Java files changed since that baseline, including new sources and tests. Generated sources are excluded. Run `./gradlew spotlessApply` to format or `./gradlew spotlessCheck` to verify. The normal build runs the formatting check and `eventTest`.

## Event countdown

The server creates `<world>/atd-together/event.properties` with blank values. Set both dates in Moscow time (24-hour clock). For example, a 48-hour test uses

```properties
start=2026-12-18 00:12
end=2026-12-20 00:12
```

Use `/together admin reloadtimer` after editing. Leave both entries blank to disable the bar. Invalid dates keep the previous running schedule. The countdown uses wall-clock time, including downtime. Before the event it shows time to start. During the event it shows time left and the top team or solo player. It disappears at the end. The schedule controls the display and announcements only. It never resets or locks advancement progress.

Press **K** and choose **Таймер** or run `/together timer` to toggle your own bar. Explicit `/together timer hide` and `/together timer show` also work. The server remembers the preference by UUID. Hiding the bar leaves server announcements enabled.

Standings use the same completed achievements as the HUD. A zero score does not qualify. Ties go to the first competitor to reach that score. The world save preserves tie order and offline scores. On migration, existing teams are seeded in save order and solo players are indexed on their next login. Historical tie times cannot be reconstructed.

## Team menu

Press **K** in a world to open the team menu. The key can be changed in Controls. Solo players can create a team with a name of one to five Latin letters or respond to the latest invitation. A new invitation replaces the previous one. The menu shows live progress, the next ability and up to four members. Leaders can invite available players, rename the team, transfer leadership or remove a member. Joining, leaving, kicking and transferring leadership require confirmation in the menu.

Use `/together create Foxes`, then `/together invite Player`. The invited player has five minutes to run `/together accept`. Joining replaces personal advancement progress with the team's. The leader can use `/together kick Player`. Leaving with `/together leave` or being kicked clears shared advancements and starts a one-hour cooldown. Teams have up to four members.

Use `/together list` and `/together info [team]` to inspect teams. Leaders can use `/together rename <name>`, `/together transfer <member>` and `/together kick <member>`. Offline members can be addressed by their last known name or UUID. The oldest remaining member takes over if the leader leaves. The number beside a player name counts completed shared advancements.

Operators with admin permissions can run `/together admin` followed by `rename <team> <name>`, `transfer <team> <member>`, `kick <team> <member>`, `add <team> <onlinePlayer>` or `disband <team>`. Adding a player replaces their progress. Disbanding resets all members, including offline players on their next login.

Only the player completing the final criterion receives the advancement reward. Together records each paid advancement per player across resets and team changes. Existing worlds have no record of payments from before this feature. Restore team and player data together.

Progress is stored in the world under `atd-together/teams.json`. Back up existing worlds before testing. Multiplayer behavior is experimental.

## Events and HUD preview

Unlocks show the ability icon and name. Particle bursts are visible to nearby teammates or to the player in solo mode. Team milestones at 100, 250, 500, 750, 1000 and 1250 advancements are announced in chat once per team. If one batch crosses several thresholds, only the highest is announced. Solo milestones stay private. HUD notifications also report departures, removals, leadership changes and disbanding.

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

Move the panel with `/atdhud left` or `/atdhud right`, resize with `/atdhud scale 100` (70–150), or hide the persistent panel with `/atdhud toggle`. Preferences persist in `config/atd-together-hud.properties`. Invitations have accept and decline actions in chat.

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

See the [local test report](docs/local-benchmark.md) for measurements and limitations.

Build the probe and production jars as for the progression checks above. Use JDK 25, a local prepared server and the same machine for every run. Run the following separately, with no other workload changes.

```sh
python -B tests/duo.py server --bench base
python -B tests/duo.py server --bench core
```

The core profile downloads Lithium and FerriteCore from Modrinth, checking SHA-512 against `tests/mods-26.3.json`. Other entries in the manifest are candidates only. Each run creates a fresh loopback-only server in the printed build folder. No existing server world or mods are changed. Keep these offline-mode test files local.

The JVM uses a 4 GiB maximum heap and reports five processors to Java. This does not enforce a hosting CPU quota. View and simulation distances are 8 and 5, seed 42. The protocol clients use uncompressed local connections. Each phase measures 200 ticks using the server tick-time buffer and elapsed time. The phases are empty server, five stationary players (a team of four and one solo), the same players with 80 cows, then 40 team advancements and a separate forced save phase with the cows still present. Natural spawning is disabled. The server tick timer excludes some work between ticks. Heap is the highest sampled used Java heap within a phase, not total process memory.

Run `python -B tests/bench_report.py build/duo-... build/duo-...` with the printed paths after shutdown. It reads `results.json` and the local Flight Recorder profile `bench.jfr`. Server thread stack counts are approximate samples from inside each phase. Sparse samples cannot quantify mod overhead. Repeat in reverse order before interpreting small differences. This test does not measure chunk exploration, Internet traffic or 50 simultaneous players.

### Mob AI comparison

[Event server shortlist](docs/event-server.md) and [AI results](docs/ai-benchmark.md). Run each profile on its own, in sequence, with the same test server directory and JDK as above.

```sh
python -B tests/duo.py server --bench ai-control
python -B tests/duo.py server --bench ai-servercore
python -B tests/duo.py server --bench ai-lazy
python -B tests/duo.py server --bench ai-range
```

Append `--behavior-only` to an AI command to run only the delayed pursuit, with results in `delayed.json`. All four include Lithium and FerriteCore. ServerCore uses defaults in `ai-servercore`. The `ai-range` profile also enables its activation range. Only `ai-lazy` loads LazyAI. The test verifies the mob count before and after each pair of 200-tick samples at 100, 300 and 500 cows. Ten zombies then pursue stationary villagers in separate lanes. The last phase records how many zombies reached the end of each group of five lanes. A runner reaching the last four blocks does not establish that it attacked. A second set of lanes opens after a 12-second delay to avoid new-entity grace periods. Inspect `delayed.json`, `pursuit.json`, `results.json` and `bench.jfr` using the paths printed by the harness and the same reporting command as above.

## Upstream README

# AchieveToDo

Minecraft, but the world has stolen your abilities. Reclaim them one by one by completing BlazeandCave's advancements!

## About

This project keeps the vanilla feel—no overpowered features—but flips progression on its head. Instead of starting with every ability, you must earn them through advancements. Explore alternate paths, delve into dungeons, and celebrate every basic resource you manage to unlock.

Built to showcase [BlazeandCave's Advancements Pack](https://modrinth.com/datapack/blazeandcaves-advancements-pack), the mod integrates over 1000 tasks that serve as both a challenge and a tutorial. Whether you’re a newcomer or a veteran, the locked mechanics will force you to rediscover Minecraft in a completely new, demanding way.

### ATD Modpack

You can also play this mod in [ATD modpack](https://modrinth.com/modpack/achievetodo-modpack). It already has BaC and various advancement-QoL mods installed, such as a large window, search, and detailed information about the criteria.

## Gameplay

Early on, you’ll notice a scoreboard on your screen showing your completed advancements:

![Replace this with a description](https://cdn.modrinth.com/data/cached_images/378d8348c437f328781564a630fbef5e83b5f0cf.png)

By default, you start the game with 1 advancement already unlocked (this acts as a little boost). As you earn more advancements, this counter goes up—so you’ll always know how close you are to unlocking the next ability!

In this world, **every ability gradually unlocks** as you complete advancements. You’ll find all abiliies on the AchieveToDo tab in your advancements screen:

![Replace this with a description](https://cdn.modrinth.com/data/cached_images/1722b7f33c6fbb216c62102f2ab845340acba5dc.png)

At first, you’ll see mostly *mystery icons*. The core idea is that **you won’t know** which abilities are locked until you try them. For instance, if you **attempt to jump** right after spawning, you’ll discover that jumping is restricted:

![Replace this with a description](https://cdn.modrinth.com/data/DTTu3Q4G/images/6f6f5ada98dc2204ad7768321ad0965e94f4fe09.png)

From that moment on, the “Jumping” ability is revealed in AchieveToDo tab, so you can track how many advancements you need to earn in order to unlock it:

![Replace this with a description](https://cdn.modrinth.com/data/DTTu3Q4G/images/835bd6f2cfe1c65029d02a9737174b71b6f58dcd.png)

Once you’ve completed the required 7 advancements, a notification will pop up, proudly announcing **your new power to jump**:

![Replace this with a description](https://cdn.modrinth.com/data/DTTu3Q4G/images/3fd02a0562dfcf894a15f4a5286c44e8b7608c56.png)

This same system applies to a wide range of gameplay elements—from basic actions like opening your inventory or breaking blocks, to using specific items, trading with villagers, traveling to different dimensions, or even interaction with objects within structures. Each newly unlocked feature feels like its own mini-achievement in your overall journey!

## World Creation

Don't forget to check the mod settings tab before creating a world:

![Replace this with a description](https://cdn.modrinth.com/data/DTTu3Q4G/images/0fc6facdb1bf32bbba1d94b3671464ac1a7a135a.png)

### Difficulty Modes

**Easy** — Similar to Normal but with even quicker unlocks. All basic abilities are unlocked from the start.

**Normal** — *The recommended mode.* Similar to Hard but with **faster unlocks** to keep you constantly engaged. Only vision is available by default among the basic abilities.

**Hard** — A more RPG-like journey, centering advancements over core AchieveToDo mechanics. Unlocks follow **all** BlazeandCaves advancements, and the first advancement **must be obtained blindly**.

**Chaos** — Abilities get **randomly shuffled** based on the world seed, ensuring every run becomes an unpredictable.

---

<details>
<summary>Custom Configuration</summary>

This makes it easy to create all kinds of custom challenges or special gameplay rules—like giving players powerful abilities from the start or removing entire mechanics altogether.

1. **Launch with a Built-In Mode**. First, start Minecraft with one of the existing AchieveToDo difficulty modes (e.g., easy, normal, hard, or chaos). This will generate the corresponding configuration file in your `config/achievetodo` folder (for example, `normal.toml`).
2. **Locate and Copy the Config File**. Go to `config/achievetodo` in your Minecraft directory, find the file that matches the difficulty you just launched (e.g., `normal.toml`)—copy and rename it to something unique like `custom.toml`.
3. **Edit the Custom Config**. Open `custom.toml` (or whatever you named your file), look for the `[abilities]` section, where each line determines how many advancements are required to unlock a specific ability:
   - **0** (or omitting the line entirely) means the ability is **unlocked by default**.
   - **-1** means the ability is **permanently locked** and cannot be unlocked.
   - Any positive number sets the required number of advancements before the ability becomes available.
4. **Use Your Custom Settings**. When creating a new world, look for the AchieveToDo difficulty switch and select *your custom difficulty* option (named after your new file).

</details>

<details>
<summary>Server-side setup</summary>

1. **Create a Single-Player World**. In the world creation menu, enable all the settings you plan to use on your server (e.g., hardcore mode, Terralith, co-op, rewards, etc.). Review each difficulty’s description (easy, normal, hard, chaos) to understand how it affects gameplay.

2. **Check Data Packs**. Once the single-player world has been generated, open it and run the `/datapack list` command. Take note of which data packs are active, including any external packs (like `bacap.zip`) and AchieveToDo’s built-in overrides (e.g., `achievetodo:bacap_override`).

3. **Replicate the Setup**. Upload the same external `.zip` data packs from your single-player world to your server’s datapacks folder, enable them in the same order shown by the `/datapack list` command and make sure to also enable the corresponding AchieveToDo override packs (e.g., `achievetodo:bacap_override`) in the **same order**.

4. **Configure the Server**. In your server’s `server.properties` file, create the `achievetodo-configName` parameter. Set this parameter to the difficulty name you selected when creating the single-player world (easy, normal, hard, or chaos).

5. **Custom Configuration (Optional)**. Instead of using one of the built-in difficulty modes, you can specify the name of a custom configuration file as the value for the `achievetodo-configName` parameter.

</details>

---

<details>
<summary>Known issues</summary>

- The [C2ME](https://modrinth.com/mod/c2me-fabric) mod is not supported and may be unstable with AchieveToDo. This is because AchieveToDo tracks structure generation to determine their sizes, but does not currently support multithreading.

- The "Goat Simulator" advancement is buggy in vanilla Minecraft, use [MC-264204 Fix](https://modrinth.com/mod/mc+264204-fix) to solve it.

</details>

### Logo!

This is a PNG version of a logo I personally drew in Adobe Illustrator. Feel free to use it anywhere :)

![Logo](https://cdn.modrinth.com/data/cached_images/aea8fb87daa644150ed280db7ac94e0811fe40bd.png)

## Acknowledgments

- **[_Skrepka](https://www.youtube.com/@skrepkaq)** — My original inspiration for AchieveToDo, thanks to the creative Minecraft challenge videos (e.g., "How to complete Minecraft without X?").

- **[Lolotrack](https://www.youtube.com/@lolotrack_minecraft)** — For introducing me to BlazeandCave's Advancement Pack.

- **[Cavinator1](https://modrinth.com/user/Cavinator1)** — Creator of [BlazeandCave's Advancements Pack](https://modrinth.com/datapack/blazeandcaves-advancements-pack). AchieveToDo wouldn't be possible without it.

- **[Stardust Labs](https://modrinth.com/organization/stardust-labs)** — For providing the amazing world generation features across all three dimensions.

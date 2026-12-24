<p align="center">
  <img src="docs/banner.png" alt="ATD: Together" width="100%">
</p>

<p align="center">
  <a href="https://github.com/WilyFoxM/ATD-Together/releases/latest"><img src="https://img.shields.io/github/v/release/WilyFoxM/ATD-Together?label=release&amp;labelColor=272727&amp;color=d1495b" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Minecraft-26.3-d1495b?labelColor=272727" alt="Minecraft 26.3">
  <img src="https://img.shields.io/badge/loader-Fabric-d1495b?labelColor=272727" alt="Fabric">
  <img src="https://img.shields.io/badge/Java-25-d1495b?labelColor=272727" alt="Java 25">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-d1495b?labelColor=272727" alt="MIT"></a>
</p>

<p align="center">
  <a href="https://github.com/WilyFoxM/ATD-Together/releases/latest"><strong>Download</strong></a> ·
  <a href="#installation">Installation</a> ·
  <a href="#commands-and-hud">Commands</a> ·
  <a href="#event-timer-and-standings">Events</a>
</p>

# ATD: Together

In **ATD: Together**, even jumping is an unlock. Play solo or form a team of up to four and earn advancements to unlock everyday abilities. On `normal` difficulty, it takes 4 advancements to jump, 32 to break blocks, and 44 to ride a boat.

Split up to finish a single advancement together. While one teammate searches for a desert, another can head for the snowy peaks. Every biome you discover counts toward the same goal. Everyone shares the unlocks, and offline teammates catch up when they rejoin.

## In game

| Team menu | Crest editor |
| :---: | :---: |
| [![Team progress, next unlock and individual contributions](docs/screenshots/team.png)](docs/screenshots/team.png) | [![Choosing a shield, pattern, symbol and colors for Foxes](docs/screenshots/crest.png)](docs/screenshots/crest.png) |
| **Survival HUD** | **Server leaderboard** |
| [![Tracking team progress at sunset in a cherry grove](docs/screenshots/hud.png)](docs/screenshots/hud.png) | [![Comparing advancement scores across the server](docs/screenshots/leaderboard.png)](docs/screenshots/leaderboard.png) |

*Screenshots show the Russian interface with sample teams and scores. Select an image to view it at full size.*

## Getting started

Press **K** to open the team menu. It shows your score, your next ability, and how many more advancements you need to unlock it. You can rebind the key in Controls.

- **Play solo or create a team.** Choose a name with 1–5 letters from A to Z, such as `Foxes`.
- **Design a team crest.** Leaders can open **K → Manage → Crest** to choose a shield shape, a pattern, one of 48 symbols, and a color for each layer. Your crest appears in invitations, team notifications, the HUD, the player list, and the rankings. You can preview the seven standard frames. Your team score determines the standard frame you wear.
- **Hold Tab** to see your teammates first, followed by other players grouped by score. Each row shows the player’s team, score, and connection quality. Servers with a custom player list header, footer, or scoreboard objective keep the standard list.
- **Invite friends** from the team menu. Invitations expire after five minutes. A new invitation can replace a pending one after 10 seconds. Open the team menu or run `/together info` to review it.
- **Track your progress** on the HUD. Your team sees advancement updates and ability unlocks without repeated announcements in public chat. When your team hits a milestone, you see an animation and other players get a short chat summary. Solo milestones stay private.
- **See who contributed** in the **K** menu. Each teammate’s row shows how many advancements they completed and their share of the team score. Hover over the roster heading or a player to see totals for former members and older advancements with no recorded author.

> [!IMPORTANT]
> A new team starts with its founder’s progress. **Joining an existing team replaces your personal advancement progress with the team’s.** If you leave or get kicked, your progress on shared advancements resets and you must wait one hour before creating or joining a team. The HUD shows the remaining time, including after you reconnect.

Each completed advancement adds one point to the team score. The player who completes the final criterion gets credit. Only that player can receive the reward, and switching teams does not let them claim it twice. The founder gets credit for completed advancements brought into a new team. Joining a team and syncing its progress adds no personal credit.

## Installation

Use **Minecraft Java 26.3**, **Java 25**, **Fabric Loader 0.20.1**, and **Fabric API 0.166.2 for 26.3** on both the client and the server.

1. Place Fabric API and the same ATD: Together JAR in the `mods` folder on both sides. Remove the original AchieveToDo if installed. Both mods use the ID `achievetodo`.
2. On the server, place the [BlazeandCave’s Advancements Pack 1.21.1](https://modrinth.com/datapack/blazeandcaves-advancements-pack/version/YPEkY5bZ) ZIP in your world’s `datapacks` folder, usually `world/datapacks/`. Leave BACAP cooperative mode disabled. Together handles team synchronization.
3. Before creating the world, add `achievetodo-configName=normal` to `server.properties`.
4. Start the server, join the world, and press **K**.

**Building from source** · With JDK 25, run `./gradlew build` from the repository root. On Windows, use `gradlew.bat build`. Gradle generates the ability data and writes the public JAR to `build/libs/`.

### Optional shrine content

The public mod includes shrine mechanics, blocks and animations. The three statue builds, original sound effects and music are distributed separately from this repository. The public JAR works on its own with the dependencies above.

Server owners can supply their own templates and world generation through a data pack. A complete shrine pack uses the `achievetodo` namespace with `eagle`, `griffin` and `angel` templates. The [placement definitions](src/main/java/com/diskree/achievetodo/together/ShrinePlacement.java) specify the interaction block offsets. Keep the orientation markers aligned with the models. The [sound manifest](src/event/resources/assets/achievetodo/sounds.json) lists optional audio events.

Maintainers with the complete local resource set can run `./gradlew buildEvent`. This produces one standalone `-event.jar` in `build/event/`. Install the same variant on both sides. Only one ATD JAR should be present in each mods folder.

## Commands and HUD

Most team actions are available from the **K** menu. You can also use chat commands. Team updates appear as toasts. Errors appear above the hotbar or below the open team menu.

| Action | Command |
| --- | --- |
| Create a team | `/together create Foxes` |
| Invite a player | `/together invite <player>` |
| Accept or decline an invitation | `/together accept` · `/together decline` |
| Open the leaderboard | `/together top` |
| List teams or view a roster | `/together list` · `/together info [team]` |
| Leave your team | `/together leave` |
| Show or hide the progress panel | `/atdhud toggle` |
| Move the panel to either side | `/atdhud left` · `/atdhud right` |
| Set the panel scale from 70% to 150% | `/atdhud scale 100` |

Team leaders can rename the team with `/together rename <name>`, transfer leadership with `/together transfer <member>`, or remove a member with `/together kick <member>`. If the leader leaves, the longest-serving remaining member takes over.

## Event timer and standings

Open the leaderboard from the **K** menu or run `/together top`. Teams and solo players enter the same leaderboard with their first point and remain listed while offline. Hover over an entry to see its roster. Use the center button to jump to your position. The leaderboard checks for updates every five seconds while open.

Before the event, the boss bar counts down to the start. A five-second countdown appears before the start if the bar is visible. During the event, the bar shows the time remaining and the leading team or solo player. Ties go to whoever reached the score first. The bar updates immediately. Chat announces a new leader after 10 seconds in first place, at most once a minute.

Use the timer button in the **K** menu or run `/together timer` to toggle the bar. The server remembers your preference. Chat announcements stay visible even when the bar is hidden.

### Event hearts

You start each scheduled event with **10 hearts**. The first 30 minutes you spend online are protected. You can die during this time without losing a heart. The corner HUD shows your remaining protection. The boss bar shows a separate server-wide countdown to PvP, which opens four hours after the event starts if the server allows it.

- After personal protection expires, each survival death costs **one maximum heart**, including deaths to mobs and falls.
- Kill a rival who loses a heart to gain one, up to **15 hearts**. You can gain a heart from the same player once per hour. Teammates give no hearts.
- To recover up to **10 hearts**, place a Nether Star in the center of a crafting table, Netherite Ingots above and below it, Diamond Blocks to its left and right, and Golden Apples in all four corners. Use the Recovery Heart to regain one maximum heart.
- At **zero hearts**, you can return once a teammate revives you or the event ends. Your team keeps your contributions. If the leader is eliminated, another eligible member takes over, with online players taking priority.

### Reviving a teammate

Select an eliminated teammate and review the cost before confirming. Any surviving teammate can perform the ritual in survival mode. Carry the original BACAP trophies in your inventory or offhand.

- **1-UP Life** from *Whack-a-mole* pays for the entire ritual. Open **K** and select the revive button beside a teammate from anywhere. You keep all your hearts.
- **Standard ritual** is available through **K** in the public build. It costs five maximum hearts and two different trophies. You need at least six hearts. Choose one feat trophy and a second trophy from either row below. Click a slot to cycle through eligible items.

| Slot | Accepted trophies |
| --- | --- |
| Feat | Warden Head, The Cataclyst, Medal of Honor, Cowboy Hat, Stale Milk |
| Additional options for the second slot | Golden Cobblestone, Ice Wand, Roller Coaster Cart, Gilded Blade, Wormhole, Baconator |

When the server provides `data/achievetodo/structure/angel.nbt`, standard revival requires the Angel’s Altar of Life. Right-click the altar, select a teammate and stay within six blocks until you confirm. The altar also restores one lost maximum heart per event, up to 10. Make sure your world has an accessible altar before enabling the template.

The chosen trophies are consumed. Your teammate can reconnect with **three hearts** and **five minutes of online protection** from heart loss. Each player can be revived once per hour, measured from the ritual. The team keeps its progress and current leader.

### Server configuration

The server creates `<world>/atd-together/event.properties`. Set `start` and `end` in Moscow time (`yyyy-MM-dd HH:mm`, 24-hour clock), then run `/together admin reloadtimer`. To disable the timer, clear both values and run the command again.

The start timestamp identifies the event. Change only the end time to extend an event while keeping heart counts and personal timers. A different start time starts a new round of hearts. The event clock keeps running while the server is offline. At the finish, the bar disappears and a podium shows the top three entries and your final position for ten seconds. Players can earn advancements before and after the event, and the timer never resets progress.

<details>
<summary>Team management commands for server admins</summary>

| Command | Action |
| --- | --- |
| `/together admin add <team> <player>` | Add an online player and replace their progress with the team’s |
| `/together admin rename <team> <name>` | Rename a team |
| `/together admin transfer <team> <member>` | Assign a new leader |
| `/together admin kick <team> <member>` | Remove a member |
| `/together admin disband <team>` | Disband a team and reset shared advancement progress for all members |

Resets for offline members take effect the next time they join.

</details>

> [!TIP]
> Back up the entire world before updating. Restore player data and the `atd-together` folder together to keep team membership, advancements, and reward history in sync.

## Credits and license

[WilyFoxM](https://github.com/WilyFoxM/ATD-Together) maintains ATD: Together, a team-focused fork of [AchieveToDo](https://github.com/diskria-minecraft/achievetodo) by diskree, based on [Averroesmc’s port to 26.3](https://github.com/Averroesmc/achievetodo/tree/port-26.3). [Cavinator1](https://modrinth.com/user/Cavinator1) created BlazeandCave’s Advancements Pack.

The mod is available under the [MIT License](LICENSE).

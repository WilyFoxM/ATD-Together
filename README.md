<p align="center">
  <img src="src/main/resources/assets/achievetodo/icon.png" width="80" alt="">
</p>

<h1 align="center">ATD: Together</h1>

<p align="center">
  Unlock abilities by earning advancements, solo or in a team of up to four.
</p>

<p align="center">
  <strong>Minecraft Java 26.3</strong> · Fabric · Java 25 · <a href="LICENSE">MIT</a>
</p>

**ATD: Together** turns survival into a race to unlock everyday abilities. On `normal` difficulty, your first 4 advancements unlock jumping. Reach 32 to break blocks and 44 to ride a boat.

Teammates can split the work on a single advancement. If you need to visit several biomes, for example, each player can explore a different part of the world. Once your team reaches an unlock threshold, everyone gains the ability. Offline teammates catch up when they rejoin.

## Getting started

Press **K** to open the team menu. It shows your score, your next ability, and how many more advancements you need to unlock it. You can rebind the key in Controls.

- **Play solo or create a team.** Choose a name with 1–5 letters from A to Z, such as `Foxes`.
- **Design a team crest.** Leaders can open **K → Manage → Crest** to choose a shield shape, a pattern, one of 48 symbols, and a color for each layer. Your crest appears in invitations, team notifications, the HUD, the player list, and the rankings. You can preview all seven frames. Your team score determines which one appears in play.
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

**Building from source** · With JDK 25, run `./gradlew runDatagen` followed by `./gradlew build` from the repository root. On Windows, use `gradlew.bat`. The JAR is written to `build/libs/`.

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

### Server configuration

The server creates `<world>/atd-together/event.properties`. Set `start` and `end` in Moscow time (`yyyy-MM-dd HH:mm`, 24-hour clock), then run `/together admin reloadtimer`. To disable the timer, clear both values and run the command again.

The clock keeps running while the server is offline. At the finish, the bar disappears and a podium shows the top three entries and your final position for ten seconds. Players can earn advancements before and after the event, and the timer never resets progress.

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

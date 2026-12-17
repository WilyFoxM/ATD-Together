package com.diskree.achievetodo.together;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Team membership operations. Every change of membership keeps advancements consistent:
 * creating a team keeps the founder's progress, joining replaces the player's progress with the team's,
 * leaving resets it.
 */
public final class TeamService {
	static final Pattern NAME = Pattern.compile("[A-Za-z]{1,5}");

	private TeamService() {
	}

	public record Result(boolean ok, Component message) {
		static Result ok(Component message) {
			return new Result(true, Palette.ok(message));
		}

		static Result fail(String message) {
			return new Result(false, Palette.error(Palette.text(message)));
		}
	}

	public static Result create(String name, ServerPlayer founder) {
		TeamStore store = Together.teams();
		if (store.cooldowns.getOrDefault(founder.getUUID(), 0L) > System.currentTimeMillis()) return Result.fail("После выхода из команды должен пройти час.");
        if (!NAME.matcher(name).matches()) {
			return Result.fail("Название команды: от 1 до 5 латинских букв.");
		}
		if (store.byName(name) != null) {
			return Result.fail("Команда с таким названием уже есть.");
		}
		if (store.teamOf(founder.getUUID()) != null) {
			return Result.fail(founder.getName().getString() + " уже состоит в команде.");
		}
		Team team = Team.create(name, founder.getUUID());
		team.replaceProgress(AdvancementSync.capture(founder));
		store.put(team);
        store.names.put(founder.getUUID(), founder.getScoreboardName());
        Together.changed(founder);
		return Result.ok(Palette.text("Команда ").append(Palette.teamTag(name))
			.append(Palette.text(" создана, лидер — " + founder.getName().getString() + ".")));
	}

	public static Result add(Team team, ServerPlayer player) {
		TeamStore store = Together.teams();
		if (store.teamOf(player.getUUID()) != null) {
			return Result.fail(player.getName().getString() + " уже состоит в команде.");
		}
		if (store.cooldowns.getOrDefault(player.getUUID(), 0L) > System.currentTimeMillis()) return Result.fail("После выхода из команды должен пройти час.");
        if (team.isFull()) {
			return Result.fail("В команде уже " + Team.MAX_MEMBERS + " игрока.");
		}
		team.addMember(player.getUUID());
		store.index(player.getUUID(), team);
        store.names.put(player.getUUID(), player.getScoreboardName());
		AdvancementSync.mirror(player, team);
        for (UUID id : team.members()) {
            ServerPlayer member = player.level().getServer().getPlayerList().getPlayer(id);
            if (member != null) Together.notice(member, "join", team, player);
        }
		return Result.ok(Palette.text(player.getName().getString() + " вступает в ").append(Palette.teamTag(team.name()))
			.append(Palette.text(". Прогресс синхронизирован.")));
	}

	public static Result remove(MinecraftServer server, UUID player, String playerName) {
        return remove(server, player, playerName, false);
    }

    static Result remove(MinecraftServer server, UUID player, String playerName, boolean kicked) {
		TeamStore store = Together.teams();
		Team team = store.teamOf(player);
		if (team == null) {
			return Result.fail(playerName + " не состоит в команде.");
		}
        boolean wasLeader = team.leader().equals(player);
        if (wasLeader) TeamCommands.invalidate(team);
        Together.notifyMembers(server, team, kicked ? "kick" : "leave", playerName);
        team.removeMember(player);
        if (wasLeader && !team.members().isEmpty())
            Together.notifyMembers(server, team, "leader", store.names.getOrDefault(team.leader(), "—"));
		store.index(player, null);
		resetOrSchedule(server, player);
		if (team.members().isEmpty()) {
			store.remove(team);
			return Result.ok(Palette.text(playerName + " покидает ").append(Palette.teamTag(team.name()))
				.append(Palette.text(". Команда опустела и распущена.")));
		}
		store.markDirty();
		return Result.ok(Palette.text(playerName + " покидает ").append(Palette.teamTag(team.name()))
			.append(Palette.text(". Его ачивки сброшены.")));
	}

	public static Result disband(MinecraftServer server, Team team) {
		TeamStore store = Together.teams();
        Together.notifyMembers(server, team, "disband", "");
		store.remove(team);
		for (UUID member : team.members()) {
			resetOrSchedule(server, member);
		}
		return Result.ok(Palette.text("Команда ").append(Palette.teamTag(team.name()))
			.append(Palette.text(" распущена, ачивки участников сброшены.")));
	}

	/** Brings a joining player in line with any changes made while they were offline. */
	public static void onJoin(ServerPlayer player) {
		TeamStore store = Together.teams();
		Team team = store.teamOf(player.getUUID());
		if (store.consumePendingReset(player.getUUID()) && team == null) {
			AdvancementSync.mirror(player, null);
			Together.LOGGER.info("Reset advancements of {} (left a team while offline)", player.getName().getString());
		}
		if (team != null) {
			AdvancementSync.mirror(player, team);
		}
	}

	private static void resetOrSchedule(MinecraftServer server, UUID player) {
		String oldName = Together.teams().names.remove(player);
        if (oldName != null) {
            var board = server.getScoreboard();
            var display = board.getPlayersTeam(oldName);
            if (display != null && display.getName().startsWith("atdt_")) {
                board.removePlayerFromTeam(oldName);
                if (display.getPlayers().isEmpty()) board.removePlayerTeam(display);
            }
        }
        Together.teams().cooldowns.put(player, System.currentTimeMillis() + 3600000L);
        ServerPlayer online = server.getPlayerList().getPlayer(player);
		if (online != null) {
			AdvancementSync.mirror(online, null);
		} else {
			Together.teams().addPendingReset(player);
		}
	}
}

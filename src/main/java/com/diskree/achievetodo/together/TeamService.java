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
	private static final Pattern NAME = Pattern.compile("[A-Za-z]{1,5}");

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
			return Result.fail("РќР°Р·РІР°РЅРёРµ РєРѕРјР°РЅРґС‹: РѕС‚ 1 РґРѕ 5 Р»Р°С‚РёРЅСЃРєРёС… Р±СѓРєРІ.");
		}
		if (store.byName(name) != null) {
			return Result.fail("РљРѕРјР°РЅРґР° СЃ С‚Р°РєРёРј РЅР°Р·РІР°РЅРёРµРј СѓР¶Рµ РµСЃС‚СЊ.");
		}
		if (store.teamOf(founder.getUUID()) != null) {
			return Result.fail(founder.getName().getString() + " СѓР¶Рµ СЃРѕСЃС‚РѕРёС‚ РІ РєРѕРјР°РЅРґРµ.");
		}
		Team team = Team.create(name, founder.getUUID());
		team.replaceProgress(AdvancementSync.capture(founder));
		store.put(team);
		return Result.ok(Palette.text("РљРѕРјР°РЅРґР° ").append(Palette.teamTag(name))
			.append(Palette.text(" СЃРѕР·РґР°РЅР°, Р»РёРґРµСЂ вЂ” " + founder.getName().getString() + ".")));
	}

	public static Result add(Team team, ServerPlayer player) {
		TeamStore store = Together.teams();
		if (store.teamOf(player.getUUID()) != null) {
			return Result.fail(player.getName().getString() + " СѓР¶Рµ СЃРѕСЃС‚РѕРёС‚ РІ РєРѕРјР°РЅРґРµ.");
		}
		if (store.cooldowns.getOrDefault(player.getUUID(), 0L) > System.currentTimeMillis()) return Result.fail("После выхода из команды должен пройти час.");
        if (team.isFull()) {
			return Result.fail("Р’ РєРѕРјР°РЅРґРµ СѓР¶Рµ " + Team.MAX_MEMBERS + " РёРіСЂРѕРєР°.");
		}
		team.addMember(player.getUUID());
		store.index(player.getUUID(), team);
		AdvancementSync.mirror(player, team);
		return Result.ok(Palette.text(player.getName().getString() + " РІСЃС‚СѓРїР°РµС‚ РІ ").append(Palette.teamTag(team.name()))
			.append(Palette.text(". РџСЂРѕРіСЂРµСЃСЃ СЃРёРЅС…СЂРѕРЅРёР·РёСЂРѕРІР°РЅ.")));
	}

	public static Result remove(MinecraftServer server, UUID player, String playerName) {
		TeamStore store = Together.teams();
		Team team = store.teamOf(player);
		if (team == null) {
			return Result.fail(playerName + " РЅРµ СЃРѕСЃС‚РѕРёС‚ РІ РєРѕРјР°РЅРґРµ.");
		}
		team.removeMember(player);
		store.index(player, null);
		resetOrSchedule(server, player);
		if (team.members().isEmpty()) {
			store.remove(team);
			return Result.ok(Palette.text(playerName + " РїРѕРєРёРґР°РµС‚ ").append(Palette.teamTag(team.name()))
				.append(Palette.text(". РљРѕРјР°РЅРґР° РѕРїСѓСЃС‚РµР»Р° Рё СЂР°СЃРїСѓС‰РµРЅР°.")));
		}
		store.markDirty();
		return Result.ok(Palette.text(playerName + " РїРѕРєРёРґР°РµС‚ ").append(Palette.teamTag(team.name()))
			.append(Palette.text(". Р•РіРѕ Р°С‡РёРІРєРё СЃР±СЂРѕС€РµРЅС‹.")));
	}

	public static Result disband(MinecraftServer server, Team team) {
		TeamStore store = Together.teams();
		store.remove(team);
		for (UUID member : team.members()) {
			resetOrSchedule(server, member);
		}
		return Result.ok(Palette.text("РљРѕРјР°РЅРґР° ").append(Palette.teamTag(team.name()))
			.append(Palette.text(" СЂР°СЃРїСѓС‰РµРЅР°, Р°С‡РёРІРєРё СѓС‡Р°СЃС‚РЅРёРєРѕРІ СЃР±СЂРѕС€РµРЅС‹.")));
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
		Together.teams().cooldowns.put(player, System.currentTimeMillis() + 3600000L);
        ServerPlayer online = server.getPlayerList().getPlayer(player);
		if (online != null) {
			AdvancementSync.mirror(online, null);
		} else {
			Together.teams().addPendingReset(player);
		}
	}
}

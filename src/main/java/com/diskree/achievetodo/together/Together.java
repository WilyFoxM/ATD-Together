package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import java.util.*;
import static net.minecraft.commands.Commands.*;

public final class Together {
    static final Logger LOGGER = AchieveToDoMod.logger;
    private static TeamStore store;
    private static final Set<UUID> dirty = new HashSet<>();
    private record Invite(UUID team, UUID leader, long expires) {}
    private static final Map<UUID, Invite> invites = new HashMap<>();

    static TeamStore teams() { return store; }
    static void changed(ServerPlayer p) { dirty.add(p.getUUID()); }

    public static void join(ServerPlayer p) {
        TeamService.onJoin(p);
        dirty.remove(p.getUUID());
        refresh(p);
    }

    private static void refresh(ServerPlayer p) {
        var server = p.level().getServer();
        Team team = store.teamOf(p.getUUID());
        int count = 0;
        if (team != null) {
            count = AdvancementSync.completedCount(server, team);
        } else {
            for (var holder : server.getAdvancements().getAllAdvancements()) {
                if (AdvancementSync.isSynced(holder) && p.getAdvancements().getOrStartProgress(holder).isDone()) count++;
            }
        }
        AchieveToDoMod.getServer().setObtainedCount(p, count);
    }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(s ->
            store = TeamStore.load(s.getWorldPath(LevelResource.ROOT).resolve("atd-together")));
        ServerLifecycleEvents.BEFORE_SAVE.register((s, flush, force) -> {
            if (flush) store.flush();
            else store.saveIfDirty();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            if (store != null) store.flush();
            store = null;
            dirty.clear();
            invites.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            store.poll();
            if (dirty.isEmpty()) return;
            var updates = Set.copyOf(dirty);
            dirty.clear();
            for (UUID id : updates) {
                var player = s.getPlayerList().getPlayer(id);
                if (player != null) refresh(player);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            dispatcher.register(literal("together")
                .then(literal("create").then(argument("name", StringArgumentType.word()).executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    return reply(p, TeamService.create(StringArgumentType.getString(c, "name"), p));
                })))
                .then(literal("leave").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    return reply(p, TeamService.remove(c.getSource().getServer(), p.getUUID(), p.getName().getString()));
                }))
                .then(literal("accept").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    Invite invite = invites.remove(p.getUUID());
                    Team team = invite == null ? null : store.teamOf(invite.leader());
                    if (team == null || !team.id().equals(invite.team()) || !team.leader().equals(invite.leader())
                        || invite.expires() <= System.currentTimeMillis()) return fail(p, "Нет действующего приглашения.");
                    return reply(p, TeamService.add(team, p));
                }))
                .then(literal("invite").then(argument("player", EntityArgument.player()).executes(c ->
                    manage(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), false))))
                .then(literal("kick").then(argument("player", EntityArgument.player()).executes(c ->
                    manage(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), true))))
            ));
    }

    private static int manage(ServerPlayer p, ServerPlayer target, boolean kick) {
        Team team = store.teamOf(p.getUUID());
        if (team == null || !team.leader().equals(p.getUUID())) return fail(p, "Только для лидера команды.");
        if (target == p) return fail(p, "Выберите другого игрока.");
        if (kick) {
            if (!team.isMember(target.getUUID())) return fail(p, "Игрок не в вашей команде.");
            var result = TeamService.remove(p.level().getServer(), target.getUUID(), target.getName().getString());
            target.sendSystemMessage(result.message());
            return reply(p, result);
        }
        if (team.isFull() || store.teamOf(target.getUUID()) != null) return fail(p, "Команда заполнена или игрок уже в команде.");
        invites.put(target.getUUID(), new Invite(team.id(), p.getUUID(), System.currentTimeMillis() + 300000L));
        target.sendSystemMessage(Palette.info(Palette.teamTag(team.name()).append(Palette.text(
            " приглашает вас. /together accept в течение 5 минут заменит ваш прогресс командным."))));
        return reply(p, TeamService.Result.ok(Palette.text("Приглашение отправлено.")));
    }

    private static int fail(ServerPlayer p, String message) { return reply(p, TeamService.Result.fail(message)); }
    private static int reply(ServerPlayer p, TeamService.Result result) {
        p.sendSystemMessage(result.message());
        return result.ok() ? 1 : 0;
    }
}

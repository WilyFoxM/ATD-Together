package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import java.util.*;
import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;

public final class Together {
    static final Logger LOGGER = AchieveToDoMod.logger;
    private static TeamStore store;
    private static final Set<UUID> dirty = new HashSet<>();

    // A single advancement may cause a cascade of rewards in the same tick.
    private record Burst(String actor, Component title, int size) {}
    private static final Map<UUID, Burst> bursts = new HashMap<>();

    static void earned(ServerPlayer recipient, ServerPlayer actor, Component title) {
        bursts.merge(recipient.getUUID(), new Burst(actor.getScoreboardName(), title, 1),
            (prev, next) -> new Burst(prev.actor.equals(next.actor) ? prev.actor : "", title, prev.size + 1));
    }

    static void notice(ServerPlayer recipient, String kind, Team team, ServerPlayer actor) {
        send(recipient, new TogetherHudPayload(kind, team.name(), actor.getScoreboardName(), Component.empty(), 0, 0));
    }

    private static void send(ServerPlayer recipient, TogetherHudPayload payload) {
        // Like the ability configuration, the initial snapshot precedes play-channel registration.
        ServerPlayNetworking.send(recipient, payload);
    }

    static TeamStore teams() { return store; }
    static void changed(ServerPlayer p) { dirty.add(p.getUUID()); }

    public static void join(ServerPlayer p) {
        String name = p.getScoreboardName();
        if (store.teamOf(p.getUUID()) != null && !name.equals(store.names.put(p.getUUID(), name))) store.markDirty();
        TeamService.onJoin(p);
        dirty.remove(p.getUUID());
        bursts.remove(p.getUUID());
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
        Burst burst = bursts.remove(p.getUUID());
        send(p, new TogetherHudPayload("progress", team == null ? "" : team.name(),
            burst == null ? "" : burst.actor, burst == null ? Component.empty() : burst.title,
            burst == null ? 0 : burst.size, count));
        var board = server.getScoreboard();
        String key = "atdt_" + (team == null ? p.getUUID() : team.id()).toString().substring(0, 11);
        var display = board.getPlayerTeam(key);
        if (display == null) {
            display = board.addPlayerTeam(key);
            display.setAllowFriendlyFire(true);
            display.setSeeFriendlyInvisibles(false);
        }
        var prefix = team == null ? Component.empty() : Palette.teamTag(team.name()).append(" ");
        var suffix = Palette.muted(" <" + count + ">");
        if (!prefix.equals(display.getPlayerPrefix())) display.setPlayerPrefix(prefix);
        if (!suffix.equals(display.getPlayerSuffix())) display.setPlayerSuffix(suffix);
        var previous = board.getPlayersTeam(p.getScoreboardName());
        if (previous != display) {
            board.addPlayerToTeam(p.getScoreboardName(), display);
            if (previous != null && previous.getName().startsWith("atdt_") && previous.getPlayers().isEmpty())
                board.removePlayerTeam(previous);
        }
    }

    public static void register() {
        TeamMenu.register();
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
            bursts.clear();
            TeamCommands.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            store.poll();
            if (dirty.isEmpty()) return;
            var updates = Set.copyOf(dirty);
            dirty.clear();
            for (UUID id : updates) {
                var player = s.getPlayerList().getPlayer(id);
                if (player != null) refresh(player);
                else bursts.remove(id);
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            TeamCommands.register(dispatcher));
    }
}

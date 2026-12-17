package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import java.util.*;

public final class Together {
    static final Logger LOGGER = AchieveToDoMod.logger;
    private static TeamStore store;
    private static final Set<UUID> dirty = new HashSet<>();

    static TeamStore teams() { return store; }
    static void changed(ServerPlayer p) { dirty.add(p.getUUID()); }

    public static void join(ServerPlayer p) {
        String name = p.getScoreboardName();
        if (store.teamOf(p.getUUID()) != null && !name.equals(store.names.put(p.getUUID(), name))) store.markDirty();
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
        var board = server.getScoreboard();
        String key = "atdt_" + (team == null ? p.getUUID() : team.id()).toString().substring(0, 11);
        var display = board.getPlayerTeam(key);
        if (display == null) {
            display = board.addPlayerTeam(key);
            display.setAllowFriendlyFire(true);
            display.setSeeFriendlyInvisibles(false);
        }
        var prefix = team == null ? net.minecraft.network.chat.Component.empty() : Palette.teamTag(team.name()).append(" ");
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
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
            TeamCommands.register(dispatcher));
    }
}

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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;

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

    static void notifyMembers(MinecraftServer server, Team team, String kind, String actor) {
        var payload = new TogetherHudPayload(kind, team.name(), actor, Component.empty(), 0, 0);
        for (UUID id : team.members()) {
            var member = server.getPlayerList().getPlayer(id);
            if (member != null) send(member, payload);
        }
    }

    // One small burst per player and tick. Do not reveal player positions to opponents.
    private static void sparkle(ServerPlayer player, Team team) {
        if (team == null) {
            sparkleFor(player, player);
            return;
        }
        var players = player.level().getServer().getPlayerList();
        for (UUID id : team.members()) {
            var viewer = players.getPlayer(id);
            if (viewer != null && viewer.level() == player.level()) sparkleFor(player, viewer);
        }
    }

    private static void sparkleFor(ServerPlayer player, ServerPlayer viewer) {
        player.level().sendParticles(viewer, ParticleTypes.TOTEM_OF_UNDYING, false, false,
            player.getX(), player.getY() + 1.0, player.getZ(), 16, .38, .48, .38, .055);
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
        boolean unlocked = AchieveToDoMod.getServer().setObtainedCount(p, count);
        Burst burst = bursts.remove(p.getUUID());
        if (burst != null && unlocked) sparkle(p, team);
        int milestone = Team.milestoneAt(count);
        if (team != null && team.advanceMilestone(milestone)) {
            store.markDirty();
            // Loading an old world or founding a team seeds the watermark silently.
            if (burst != null) {
                var event = new TogetherHudPayload("milestone", team.name(), "", Component.empty(), 0, milestone);
                for (UUID id : team.members()) {
                    var member = server.getPlayerList().getPlayer(id);
                    if (member != null) send(member, event);
                }
                server.getPlayerList().broadcastSystemMessage(Palette.info(Palette.teamTag(team.name())
                    .append(Palette.text(" достигла рубежа в ")).append(Palette.accent(Integer.toString(milestone)))
                    .append(Palette.text(" достижений!"))), false);
            }
        }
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

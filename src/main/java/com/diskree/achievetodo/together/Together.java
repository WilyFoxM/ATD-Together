package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.CrestView;
import com.diskree.achievetodo.networking.s2c.TeamBadge;
import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;

public final class Together {
    static final Logger LOGGER = AchieveToDoMod.logger;
    private static TeamStore store;
    private static final Set<UUID> dirty = new LinkedHashSet<>();
    private static EventBar event;

    // Batch simultaneous milestones for spectators. Members already saw their own animation.
    private record Milestone(String name, int points, List<UUID> members) {}

    private static final Map<UUID, Milestone> milestones = new LinkedHashMap<>();
    private static int publishAt;

    private static void publishMilestones(MinecraftServer server) {
        if (milestones.isEmpty() || server.getTickCount() < publishAt) return;
        for (var viewer : server.getPlayerList().getPlayers()) {
            var line = Palette.accent("◆ Вехи ");
            int count = 0;
            for (var entry : milestones.values()) {
                if (entry.members().contains(viewer.getUUID())) continue;
                if (++count > 3) continue;
                if (count > 1) line.append(Palette.muted(" · "));
                line.append(Palette.teamTag(entry.name()))
                        .append(Palette.text(" " + entry.points()));
            }
            if (count > 3) line.append(Palette.muted(" · ещё " + (count - 3)));
            if (count > 0) viewer.sendSystemMessage(line);
        }
        milestones.clear();
    }

    public static boolean pvpProtected() {
        var schedule = event == null ? null : event.schedule();
        return schedule != null
                && schedule.protectedSeconds(java.time.Instant.now().getEpochSecond()) > 0;
    }

    static EventBar event() {
        return event;
    }

    // A single advancement may cause a cascade of rewards in the same tick.
    private record Burst(String actor, Component title, int size) {}

    private static final Map<UUID, Burst> bursts = new HashMap<>();

    static void earned(ServerPlayer recipient, ServerPlayer actor, Component title) {
        bursts.merge(
                recipient.getUUID(),
                new Burst(actor.getScoreboardName(), title, 1),
                (prev, next) ->
                        new Burst(
                                prev.actor.equals(next.actor) ? prev.actor : "",
                                title,
                                prev.size + 1));
    }

    static void feedback(ServerPlayer recipient, TeamService.Result result) {
        if (result.notified().contains(recipient.getUUID())) return;
        send(
                recipient,
                new TogetherHudPayload(
                        result.ok() ? "success" : "error", "", "", result.message(), 0, 0));
    }

    static void notifyMembers(MinecraftServer server, Team team, String kind, String actor) {
        notifyPlayers(server, team.members(), kind, team.name(), actor, Component.empty());
    }

    static void notifyPlayers(
            MinecraftServer server,
            List<UUID> recipients,
            String kind,
            String team,
            String actor,
            Component detail) {
        var payload = new TogetherHudPayload(kind, team, actor, detail, 0, 0);
        for (UUID id : recipients) {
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
        player.level()
                .sendParticles(
                        viewer,
                        ParticleTypes.TOTEM_OF_UNDYING,
                        false,
                        false,
                        player.getX(),
                        player.getY() + 1.0,
                        player.getZ(),
                        16,
                        .38,
                        .48,
                        .38,
                        .055);
    }

    private static void send(ServerPlayer recipient, TogetherHudPayload payload) {
        // Like the ability configuration, the initial snapshot precedes play-channel registration.
        ServerPlayNetworking.send(recipient, payload);
    }

    static TeamStore teams() {
        return store;
    }

    static void changed(ServerPlayer p) {
        dirty.add(p.getUUID());
    }

    static void syncTeamCooldown(ServerPlayer player) {
        long remaining =
                store.cooldowns.getOrDefault(player.getUUID(), 0L) - System.currentTimeMillis();
        if (remaining > 0) {
            send(
                    player,
                    new TogetherHudPayload(
                            "team_cooldown",
                            "",
                            "",
                            Component.empty(),
                            0,
                            Math.clamp(remaining, 0, Integer.MAX_VALUE)));
        }
    }

    public static void join(ServerPlayer p) {
        String name = p.getScoreboardName();
        if (store.teamOf(p.getUUID()) != null && !name.equals(store.names.put(p.getUUID(), name)))
            store.markDirty();
        AdvancementSync.forget(p.getUUID());
        TeamService.onJoin(p);
        syncTeamCooldown(p);
        dirty.remove(p.getUUID());
        bursts.remove(p.getUUID());
        AdvancementSync.completeJourney(p);
        refresh(p);
        // Refresh can upgrade the badge before the joining player is on the broadcast list.
        for (var badge : badges.values()) ServerPlayNetworking.send(p, badge);
        event.join(p);
    }

    private static final Map<UUID, TeamBadge> badges = new HashMap<>();

    static void publishBadge(MinecraftServer server, Team team) {
        var badge =
                new TeamBadge(
                        team.id(),
                        team.name(),
                        team.crest().encode(),
                        AdvancementSync.frameTier(
                                server, team, AdvancementSync.completedCount(server, team)));
        if (!badge.equals(badges.put(team.id(), badge))) broadcastBadge(server, badge);
    }

    static void removeBadge(MinecraftServer server, Team team) {
        if (badges.remove(team.id()) != null)
            broadcastBadge(server, new TeamBadge(team.id(), "", "", 0));
    }

    private static void broadcastBadge(MinecraftServer server, TeamBadge badge) {
        for (var player : server.getPlayerList().getPlayers())
            ServerPlayNetworking.send(player, badge);
    }

    private static final Map<UUID, UUID> crestTeams = new HashMap<>();

    static void syncCrest(ServerPlayer p, Team team) {
        if (team == null) {
            crestTeams.remove(p.getUUID());
            ServerPlayNetworking.send(p, new CrestView("", ""));
        } else {
            crestTeams.put(p.getUUID(), team.id());
            ServerPlayNetworking.send(
                    p, new CrestView(team.id().toString(), team.crest().encode()));
        }
    }

    private static void refresh(ServerPlayer p) {
        var server = p.level().getServer();
        Team team = store.teamOf(p.getUUID());
        if (!java.util.Objects.equals(crestTeams.get(p.getUUID()), team == null ? null : team.id()))
            syncCrest(p, team);
        int count = 0;
        if (team != null) {
            AdvancementSync.forget(p.getUUID());
            count = AdvancementSync.completedCount(server, team);
            var badge = badges.get(team.id());
            if (badge == null || badge.tier() != AdvancementSync.frameTier(server, team, count))
                publishBadge(server, team);
        } else {
            count = AdvancementSync.soloCount(p);
        }
        if (store.standings.update(
                team == null ? p.getUUID() : team.id(),
                team == null ? p.getScoreboardName() : team.name(),
                team == null,
                count)) store.markDirty();
        // Ability announcements resolve the display name immediately, including the team score.
        updateNameTag(p, team, count);
        boolean unlocked = AchieveToDoMod.getServer().setObtainedCount(p, count);
        Burst burst = bursts.remove(p.getUUID());
        if (burst != null && unlocked) sparkle(p, team);
        int milestone = Team.milestoneAt(count);
        if (team != null && team.advanceMilestone(milestone)) {
            store.markDirty();
            // Loading an old world or founding a team seeds the watermark silently.
            if (burst != null) {
                var event =
                        new TogetherHudPayload(
                                "milestone", team.name(), "", Component.empty(), 0, milestone);
                for (UUID id : team.members()) {
                    var member = server.getPlayerList().getPlayer(id);
                    if (member != null) send(member, event);
                }
                if (milestones.isEmpty()) publishAt = server.getTickCount() + 100;
                milestones.put(team.id(), new Milestone(team.name(), milestone, team.members()));
            }
        }
        send(
                p,
                new TogetherHudPayload(
                        "progress",
                        team == null ? "" : team.name(),
                        burst == null ? "" : burst.actor,
                        burst == null ? Component.empty() : burst.title,
                        burst == null ? 0 : burst.size,
                        count));
    }

    private static void updateNameTag(ServerPlayer p, Team team, int count) {
        var board = p.level().getServer().getScoreboard();
        String key = "atdt_" + (team == null ? p.getUUID() : team.id()).toString().substring(0, 11);
        var display = board.getPlayerTeam(key);
        if (display == null) {
            display = board.addPlayerTeam(key);
            display.setAllowFriendlyFire(true);
            display.setSeeFriendlyInvisibles(false);
        }
        var prefix = team == null ? Component.empty() : Palette.teamTag(team.name()).append(" ");
        var suffix = Palette.text(" <" + count + ">").withColor(0xffce88);
        if (!prefix.equals(display.getPlayerPrefix())) display.setPlayerPrefix(prefix);
        if (!suffix.equals(display.getPlayerSuffix())) display.setPlayerSuffix(suffix);
        var previous = board.getPlayersTeam(p.getScoreboardName());
        if (previous != display) {
            board.addPlayerToTeam(p.getScoreboardName(), display);
            if (previous != null
                    && previous.getName().startsWith("atdt_")
                    && previous.getPlayers().isEmpty()) board.removePlayerTeam(previous);
        }
    }

    public static void register() {
        AngelShrine.register();
        LifeSteal.register();
        TeamMenu.register();
        Ranking.register();
        ServerLifecycleEvents.SERVER_STARTING.register(
                s -> {
                    var dir = s.getWorldPath(LevelResource.ROOT).resolve("atd-together");
                    store = TeamStore.load(dir);
                    event = new EventBar(s, store, dir.resolve("event.properties"));
                });
        ServerLifecycleEvents.SERVER_STARTED.register(
                s -> {
                    event.start();
                    for (var team : store.all()) publishBadge(s, team);
                });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    AdvancementSync.forget(handler.player.getUUID());
                    crestTeams.remove(handler.player.getUUID());
                    event.protection.disconnect(handler.player.getUUID());
                    event.disconnect(handler.player);
                });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register(
                (old, player, alive) -> {
                    event.disconnect(old);
                    event.join(player);
                    if (!alive
                            && player.isAlive()
                            && player.getMaxHealth() > 20
                            && event.schedule() != null
                            && event.schedule().active(java.time.Instant.now().getEpochSecond()))
                        player.setHealth(player.getMaxHealth());
                });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register(
                (server, resources, success) -> {
                    if (!success) return;
                    AdvancementSync.clearSolo();
                    for (var team : store.all()) publishBadge(server, team);
                    for (var player : server.getPlayerList().getPlayers()) changed(player);
                });
        ServerLifecycleEvents.BEFORE_SAVE.register(
                (s, flush, force) -> {
                    event.protection.checkpoint();
                    if (flush) store.flush();
                    else store.saveIfDirty();
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(
                s -> {
                    if (event != null) event.protection.checkpoint();
                    if (store != null) store.flush();
                    event = null;
                    store = null;
                    dirty.clear();
                    crestTeams.clear();
                    AdvancementSync.clearSolo();
                    badges.clear();
                    bursts.clear();
                    milestones.clear();
                    TeamCommands.clear();
                });
        ServerTickEvents.END_SERVER_TICK.register(
                s -> {
                    store.poll();
                    if (!dirty.isEmpty()) {
                        var updates = List.copyOf(dirty);
                        dirty.clear();
                        for (UUID id : updates) {
                            var player = s.getPlayerList().getPlayer(id);
                            if (player != null) refresh(player);
                            else bursts.remove(id);
                        }
                    }
                    publishMilestones(s);
                    event.tick();
                    LifeSteal.disconnectEliminated(s);
                });
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registry, environment) -> TeamCommands.register(dispatcher));
    }
}

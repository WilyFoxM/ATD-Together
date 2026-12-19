package com.diskree.achievetodo.together;

import com.diskree.achievetodo.networking.c2s.RankingRequest;
import com.diskree.achievetodo.networking.s2c.RankingView;
import com.diskree.achievetodo.networking.s2c.RankingView.Entry;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** One shared read-only projection of the standings, built only while requested. */
final class Ranking {
    private List<Entry> entries = List.of();
    private EventSchedule schedule;
    private int revision = 1;
    private int lastTick = -1;

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(RankingRequest.ID, RankingRequest.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RankingView.ID, RankingView.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(
                RankingRequest.ID,
                (request, ctx) -> {
                    var player = ctx.player();
                    var server = player.level().getServer();
                    server.execute(
                            () -> {
                                if (request.screen() > 0
                                        && server.getPlayerList().getPlayer(player.getUUID())
                                                == player)
                                    Together.event()
                                            .ranking
                                            .send(player, request.screen(), request.revision());
                            });
                });
    }

    void send(ServerPlayer viewer, int screen, int knownRevision) {
        var server = viewer.level().getServer();
        if (lastTick != server.getTickCount()) {
            lastTick = server.getTickCount();
            var current = Together.event().schedule();
            var next = snapshot(server);
            if (!next.equals(entries) || !Objects.equals(current, schedule)) {
                entries = next;
                schedule = current;
                revision++;
            }
        }
        if (knownRevision == revision) return;
        ServerPlayNetworking.send(
                viewer,
                new RankingView(
                        screen,
                        revision,
                        Instant.now().getEpochSecond(),
                        schedule == null ? 0 : schedule.start(),
                        schedule == null ? 0 : schedule.end(),
                        entries));
    }

    private static List<Entry> snapshot(MinecraftServer server) {
        var store = Together.teams();
        var result = new ArrayList<Entry>();
        for (var row : store.standings.snapshot()) {
            if (row.solo()) {
                var player = new Person(row.id(), row.name(), false, online(server, row.id()));
                result.add(new Entry(row.id(), row.name(), row.count(), true, List.of(player)));
            } else {
                var team = store.byId(row.id());
                if (team == null) continue;
                var members = new ArrayList<Person>();
                for (var id : team.members()) {
                    members.add(
                            new Person(
                                    id,
                                    store.names.getOrDefault(id, "—"),
                                    id.equals(team.leader()),
                                    online(server, id)));
                }
                result.add(
                        new Entry(row.id(), row.name(), row.count(), false, List.copyOf(members)));
            }
        }
        return List.copyOf(result);
    }

    private static boolean online(MinecraftServer server, UUID id) {
        return server.getPlayerList().getPlayer(id) != null;
    }
}

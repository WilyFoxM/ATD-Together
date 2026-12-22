package com.diskree.achievetodo.together;

import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Session time is monotonic. Only checkpointed online time survives a restart. */
final class EventProtection {
    static final int LIMIT = 30 * 60 * 1000;

    record PlayTime(
            long start, int elapsed, int hearts, Map<UUID, Long> cooldowns, long reviveUntil) {
        PlayTime(long start, int elapsed, int hearts, Map<UUID, Long> cooldowns) {
            this(start, elapsed, hearts, cooldowns, 0);
        }

        PlayTime revived(long now) {
            return new PlayTime(start, LIMIT - 300000, 3, cooldowns, now + 3600);
        }

        PlayTime {
            cooldowns = Map.copyOf(cooldowns);
            if (hearts < 0 || hearts > 15 || elapsed < 0 || elapsed > LIMIT)
                throw new IllegalArgumentException("Invalid event life");
        }

        PlayTime withHearts(int count) {
            return new PlayTime(start, elapsed, count, cooldowns, reviveUntil);
        }

        PlayTime steal(UUID victim, long now) {
            if (hearts == 0 || hearts >= 15 || cooldowns.getOrDefault(victim, 0L) > now)
                return this;
            var updated = new HashMap<>(cooldowns);
            updated.values().removeIf(until -> until <= now);
            updated.put(victim, now + 3600);
            return new PlayTime(start, elapsed, hearts + 1, updated, reviveUntil);
        }

        int remaining(long sessionMillis) {
            return (int) Math.clamp(LIMIT - (long) elapsed - sessionMillis, 0, LIMIT);
        }
    }

    private final TeamStore store;
    private final Map<UUID, Long> sessions = new HashMap<>();
    private long activeStart = Long.MIN_VALUE;

    EventProtection(TeamStore store) {
        this.store = store;
    }

    private static long now() {
        return System.nanoTime() / 1000000L;
    }

    void transition(MinecraftServer server, EventSchedule schedule, long second) {
        long start =
                schedule != null && schedule.active(second) ? schedule.start() : Long.MIN_VALUE;
        if (start == activeStart) return;
        checkpoint();
        sessions.clear();
        activeStart = start;
        for (var player : server.getPlayerList().getPlayers()) join(player);
        if (activeStart != Long.MIN_VALUE)
            for (var team : store.all()) LifeSteal.ensureLeader(server, team);
    }

    void join(ServerPlayer player) {
        UUID id = player.getUUID();
        if (activeStart != Long.MIN_VALUE) {
            var saved = store.safeguard.get(id);
            if (saved == null || saved.start() != activeStart) {
                store.safeguard.put(id, new PlayTime(activeStart, 0, 10, Map.of()));
                store.markDirty();
            }
            sessions.putIfAbsent(id, now());
        }
        LifeSteal.apply(
                player,
                activeStart == Long.MIN_VALUE ? 10 : store.safeguard.get(id).hearts(),
                false);
        ServerPlayNetworking.send(
                player,
                new TogetherHudPayload("safeguard", "", "", Component.empty(), 0, remaining(id)));
    }

    int remaining(UUID id) {
        var since = sessions.get(id);
        return since == null ? 0 : store.safeguard.get(id).remaining(now() - since);
    }

    void disconnect(UUID id) {
        if (sessions.containsKey(id)) {
            recordTime(id, now());
            sessions.remove(id);
        }
    }

    void checkpoint() {
        long time = now();
        for (UUID id : sessions.keySet()) recordTime(id, time);
    }

    private void recordTime(UUID id, long time) {
        long since = sessions.put(id, time);
        var saved = store.safeguard.get(id);
        int elapsed = LIMIT - saved.remaining(time - since);
        if (elapsed != saved.elapsed()) {
            store.safeguard.put(
                    id,
                    new PlayTime(
                            saved.start(),
                            elapsed,
                            saved.hearts(),
                            saved.cooldowns(),
                            saved.reviveUntil()));
            store.markDirty();
        }
    }
}

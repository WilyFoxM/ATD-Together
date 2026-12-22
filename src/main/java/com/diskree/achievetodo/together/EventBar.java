package com.diskree.achievetodo.together;

import com.diskree.achievetodo.networking.s2c.EventCue;
import java.io.IOException;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;

final class EventBar {
    private static final int[] REMINDERS = {86400, 3600, 600, 300, 60};
    private final MinecraftServer server;
    private final TeamStore store;
    private final Path file;
    private final ServerBossEvent bar =
            new ServerBossEvent(
                    UUID.randomUUID(),
                    Component.empty(),
                    BossBarColor.GREEN,
                    BossBarOverlay.PROGRESS);
    private volatile EventSchedule schedule;
    final EventProtection protection;
    final Ranking ranking = new Ranking();

    EventSchedule schedule() {
        return schedule;
    }

    private EventStandings.Entry leader;
    private long previous;
    private final LeaderAnnouncements changes = new LeaderAnnouncements();

    EventBar(MinecraftServer server, TeamStore store, Path file) {
        this.server = server;
        this.store = store;
        protection = new EventProtection(store);
        this.file = file;
        bar.setVisible(false);
    }

    void start() {
        // Seed existing teams even if the entire roster is offline.
        for (var team : store.all()) {
            if (store.standings.update(
                    team.id(), team.name(), false, AdvancementSync.completedCount(server, team)))
                store.markDirty();
        }
        reload();
    }

    TeamService.Result reload() {
        try {
            schedule = EventSchedule.load(file);
        } catch (IOException | DateTimeException | IllegalArgumentException ex) {
            Together.LOGGER.warn("Invalid event schedule in {}", file, ex);
            return TeamService.Result.fail(
                    "Проверьте event.properties. Формат дат по Москве — ГГГГ-ММ-ДД ЧЧ:ММ.");
        }
        previous = 0;
        tick();
        return TeamService.Result.ok(
                Palette.text(schedule == null ? "Таймер отключён." : "Расписание загружено."));
    }

    void join(ServerPlayer p) {
        protection.join(p);
        if (!store.hiddenTimers.contains(p.getUUID())) bar.addPlayer(p);
    }

    void disconnect(ServerPlayer p) {
        bar.removePlayer(p);
    }

    TeamService.Result visibility(ServerPlayer player, String mode) {
        UUID id = player.getUUID();
        boolean hide =
                mode.equals("hide") || (mode.equals("toggle") && !store.hiddenTimers.contains(id));
        if (hide) {
            if (store.hiddenTimers.add(id)) store.markDirty();
            bar.removePlayer(player);
        } else {
            if (store.hiddenTimers.remove(id)) store.markDirty();
            bar.addPlayer(player);
        }
        return TeamService.Result.ok(
                Palette.text(
                        hide
                                ? "Таймер скрыт."
                                : bar.isVisible()
                                        ? "Таймер включён."
                                        : "Таймер включён. Ивент не запущен."));
    }

    private void startCue(int seconds) {
        var phase = seconds == 0 ? EventCue.Phase.START : EventCue.Phase.COUNTDOWN;
        var cue = new EventCue(phase, seconds, List.of(), 0, 0);
        for (var player : server.getPlayerList().getPlayers()) {
            if ((seconds == 0 || !store.hiddenTimers.contains(player.getUUID()))
                    && ServerPlayNetworking.canSend(player, EventCue.ID))
                ServerPlayNetworking.send(player, cue);
        }
    }

    private void finish() {
        var rows = store.standings.snapshot();
        var podium =
                rows.stream()
                        .limit(3)
                        .map(e -> new EventCue.Place(e.id(), e.name(), e.solo(), e.count()))
                        .toList();
        var ranks = new HashMap<UUID, Integer>();
        for (int i = 0; i < rows.size(); i++) ranks.put(rows.get(i).id(), i + 1);
        for (var player : server.getPlayerList().getPlayers()) {
            if (!ServerPlayNetworking.canSend(player, EventCue.ID)) continue;
            var team = store.teamOf(player.getUUID());
            int rank = ranks.getOrDefault(team == null ? player.getUUID() : team.id(), 0);
            ServerPlayNetworking.send(
                    player,
                    new EventCue(
                            EventCue.Phase.FINISH,
                            0,
                            podium,
                            rank,
                            rank == 0 ? 0 : rows.get(rank - 1).count()));
        }
        var winner = rows.isEmpty() ? null : rows.getFirst();
        announce(
                "Ивент завершён",
                winner == null
                        ? "Финиш!"
                        : "Победитель · " + winner.label() + " · " + winner.count() + " ◆");
    }

    void tick() {
        long now = Instant.now().getEpochSecond();
        protection.transition(server, schedule, now);
        if (schedule == null || now >= schedule.end()) {
            if (schedule != null && previous != 0 && previous < schedule.end()) {
                finish();
            }
            if (bar.isVisible()) bar.setVisible(false);
            previous = now;
            return;
        }
        var first = store.standings.first();
        if (previous == now && first == leader) return;
        UUID id = first == null ? null : first.id();
        if (previous != now && now < schedule.start() && schedule.start() - now <= 5)
            startCue((int) (schedule.start() - now));
        if (previous == 0 || now < schedule.start()) {
            changes.reset(id, now);
        } else if (previous < schedule.start()) {
            changes.reset(id, now);
            startCue(0);
            announce("Ивент начался", "До финиша " + schedule.clock(now));
        } else {
            boolean reminder = false;
            for (int threshold : REMINDERS) {
                if (previous < schedule.end() - threshold && now >= schedule.end() - threshold) {
                    announce("До финиша", schedule.clock(now));
                    reminder = true;
                    break;
                }
            }
            if (changes.update(id, now, reminder) && first != null)
                announce("Смена лидера", first.label() + " · " + first.count() + " ◆");
        }
        previous = now;
        leader = first;
        float fraction = schedule.remaining(now);
        var color =
                fraction > .5f
                        ? BossBarColor.GREEN
                        : fraction > .1f ? BossBarColor.YELLOW : BossBarColor.RED;
        var title = Palette.text(schedule.clock(now));
        if (now >= schedule.start()) {
            long safe = schedule.protectedSeconds(now);
            if (safe > 0)
                title.append(Palette.muted("  |  "))
                        .append(
                                Palette.text(
                                                "PvP "
                                                        + String.format(
                                                                Locale.ROOT,
                                                                "%d:%02d:%02d",
                                                                safe / 3600,
                                                                safe / 60 % 60,
                                                                safe % 60))
                                        .withColor(0x9edbc8));
            title.append(Palette.muted("  |  ")).append(Palette.accent("№1 "));
            if (first == null) title.append(Palette.text("—"));
            else
                title.append(Palette.text(first.label()))
                        .append(Palette.accent(" " + first.count() + " ◆"));
        }
        bar.setName(title);
        bar.setColor(color);
        bar.setProgress(fraction);
        bar.setVisible(true);
    }

    private void announce(String heading, String detail) {
        var announcement =
                Palette.accent("━━ ◆ " + heading + " ◆ ━━").append(Palette.text("\n" + detail));
        server.getPlayerList().broadcastSystemMessage(announcement, false);
        for (var p : server.getPlayerList().getPlayers()) {
            p.connection.send(
                    new ClientboundSoundPacket(
                            SoundEvents.NOTE_BLOCK_PLING,
                            SoundSource.MASTER,
                            p.getX(),
                            p.getY(),
                            p.getZ(),
                            .45f,
                            1.25f,
                            0));
        }
    }
}

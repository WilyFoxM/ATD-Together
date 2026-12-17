package com.diskree.achievetodo.together;

import java.io.IOException;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.UUID;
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
    private EventSchedule schedule;
    private EventStandings.Entry leader;
    private long previous;

    EventBar(MinecraftServer server, TeamStore store, Path file) {
        this.server = server;
        this.store = store;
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
                                        : "Таймер включён. Сейчас нет активного ивента."));
    }

    void tick() {
        long now = Instant.now().getEpochSecond();
        if (schedule == null || now >= schedule.end()) {
            if (schedule != null && previous != 0 && previous < schedule.end()) {
                announce(
                        "Ивент завершён!"
                                + (leader == null
                                        ? ""
                                        : " Лидер на финише — "
                                                + leader.label()
                                                + " · "
                                                + leader.count()));
            }
            if (bar.isVisible()) bar.setVisible(false);
            previous = now;
            return;
        }
        var first = store.standings.first();
        if (previous == now && first == leader) return;
        if (previous != 0 && now >= schedule.start()) {
            if (previous < schedule.start()) announce("Ивент начался!");
            else if (first != null && (leader == null || !first.id().equals(leader.id()))) {
                announce("Впереди " + first.label() + " · " + first.count() + " ◆");
            }
            for (int threshold : REMINDERS) {
                if (previous < schedule.end() - threshold && now >= schedule.end() - threshold) {
                    announce("До финиша " + schedule.clock(now));
                    break;
                }
            }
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

    private void announce(String text) {
        server.getPlayerList().broadcastSystemMessage(Palette.info(Palette.accent(text)), false);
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

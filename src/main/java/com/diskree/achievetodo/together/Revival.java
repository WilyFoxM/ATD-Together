package com.diskree.achievetodo.together;

import static com.diskree.achievetodo.together.TeamService.Result;
import static com.diskree.achievetodo.together.Together.teams;

import com.diskree.achievetodo.networking.s2c.RevivalView;
import java.time.Instant;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;

final class Revival {
    private Revival() {}

    private static Map<Relic, Integer> slots(ServerPlayer player) {
        var inv = player.getInventory();
        var found = new EnumMap<Relic, Integer>(Relic.class);
        // Do not sacrifice equipped armour, containers or the stack on the cursor.
        for (int i = 0; i <= inv.getNonEquipmentItems().size(); i++) {
            int slot = i == inv.getNonEquipmentItems().size() ? Inventory.SLOT_OFFHAND : i;
            var type = Relic.match(inv.getItem(slot));
            if (type != null) found.putIfAbsent(type, slot);
        }
        return found;
    }

    private static int mask(Map<Relic, Integer> slots) {
        int mask = 0;
        for (var type : slots.keySet()) mask |= type.bit();
        return mask;
    }

    private static boolean requiresAltar(ServerPlayer player) {
        return player.level()
                .getServer()
                .getResourceManager()
                .getResource(
                        com.diskree.achievetodo.AchieveToDoMod.getIdentifier("structure/angel.nbt"))
                .isPresent();
    }

    static RevivalView view(ServerPlayer p, Team team, int sequence) {
        var self = LifeSteal.life(p.getUUID());
        long now = Instant.now().getEpochSecond();
        List<Integer> delays = new ArrayList<>();
        boolean dead = false;
        for (var member : team.members()) {
            var state = LifeSteal.life(member);
            int wait = -1;
            if (state != null && state.hearts() == 0) {
                dead = true;
                wait = Math.clamp(state.reviveUntil() - now, 0, 3600);
            }
            delays.add(wait);
        }
        return new RevivalView(
                sequence,
                self == null ? 0 : self.start(),
                self == null ? 0 : self.hearts(),
                (dead ? mask(slots(p)) : 0) | (requiresAltar(p) ? 0 : RevivalView.REMOTE_RITUAL),
                delays);
    }

    static Result perform(ServerPlayer actor, Team team, String value) {
        String[] fields = value.split("/", -1);
        if (AngelShrine.cursed(actor)) return Result.fail("Осквернение святыни мешает ритуалу.");
        if (fields.length != 3) return Result.fail("Обновите меню команды.");
        UUID id;
        long start;
        int cost;
        try {
            id = UUID.fromString(fields[0]);
            start = Long.parseLong(fields[1]);
            cost = Integer.parseInt(fields[2]);
        } catch (IllegalArgumentException ex) {
            return Result.fail("Неверные данные ритуала.");
        }
        if (team == null || actor.getUUID().equals(id) || teams().teamOf(id) != team)
            return Result.fail("Выберите союзника из своей команды.");
        var server = actor.level().getServer();
        var from = LifeSteal.life(actor.getUUID());
        var to = LifeSteal.life(id);
        long now = Instant.now().getEpochSecond();
        if (from == null
                || from.start() != start
                || from.hearts() == 0
                || !actor.isAlive()
                || actor.isSpectator()
                || actor.isCreative()) return Result.fail("Ритуал недоступен.");
        if (to == null
                || to.start() != start
                || to.hearts() != 0
                || server.getPlayerList().getPlayer(id) != null)
            return Result.fail("Союзник уже вернулся или ещё в игре.");
        if (to.reviveUntil() > now) return Result.fail("Подождите до следующего возрождения.");
        if (!Relic.valid(cost)) return Result.fail("Выберите подходящие трофеи.");
        boolean free = cost == Relic.LIFE.bit();
        if (!free) {
            var failure = requiresAltar(actor) ? AngelShrine.checkRitual(actor) : null;
            if (failure != null) return failure;
            if (from.hearts() <= 5) return Result.fail("Нужно минимум 6 сердец.");
        }
        var slots = slots(actor);
        if ((mask(slots) & cost) != cost) return Result.fail("Выбранных трофеев нет в инвентаре.");
        // Entire check and exchange runs on the server thread without an asynchronous gap.
        for (var entry : slots.entrySet())
            if ((cost & entry.getKey().bit()) != 0)
                actor.getInventory().removeItem(entry.getValue(), 1);
        actor.getInventory().setChanged();
        if (!free) {
            var after = from.withHearts(from.hearts() - 5);
            teams().safeguard.put(actor.getUUID(), after);
            LifeSteal.apply(actor, after.hearts(), false);
        }
        teams().safeguard.put(id, to.revived(now));
        teams().markDirty();
        teams().saveIfDirty();
        actor.containerMenu.broadcastChanges();
        AngelShrine.revived(actor);
        String name = teams().names.getOrDefault(id, "Союзник");
        for (var member : team.members()) {
            var p = server.getPlayerList().getPlayer(member);
            if (p != null && p != actor)
                p.sendSystemMessage(
                        Palette.accent(
                                "◆ " + actor.getScoreboardName() + " возродил " + name + " · 3 ♥"));
        }
        return Result.ok(Palette.text(name + " может вернуться в игру."))
                .announced(List.of(actor.getUUID()));
    }
}

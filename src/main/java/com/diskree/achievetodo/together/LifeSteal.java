package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import java.time.Instant;
import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public final class LifeSteal {
    private LifeSteal() {}

    private static final Identifier HEALTH = AchieveToDoMod.getIdentifier("event_hearts");
    private static final Set<UUID> eliminated = new HashSet<>();
    private static final Component OUT =
            Component.literal(
                    "Сердца закончились. Вернуться можно после возрождения союзником или завершения ивента.");

    static void register() {
        var key =
                ResourceKey.create(Registries.ITEM, AchieveToDoMod.getIdentifier("recovery_heart"));
        Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new Item(new Item.Properties().setId(key).stacksTo(16)) {
                    @Override
                    public InteractionResult use(Level level, Player player, InteractionHand hand) {
                        if (player instanceof ServerPlayer p) {
                            if (!restore(p)) return InteractionResult.FAIL;
                            p.getItemInHand(hand).consume(1, p);
                        }
                        return InteractionResult.SUCCESS;
                    }
                });
        ServerLivingEntityEvents.AFTER_DEATH.register(
                (entity, source) -> {
                    if (entity instanceof ServerPlayer victim) death(victim, source);
                });
    }

    static EventProtection.PlayTime life(UUID id) {
        var event = Together.event();
        var schedule = event == null ? null : event.schedule();
        if (schedule == null || !schedule.active(Instant.now().getEpochSecond())) return null;
        var state = Together.teams().safeguard.get(id);
        return state != null && state.start() == schedule.start() ? state : null;
    }

    public static Component denial(UUID id) {
        var state = life(id);
        return state != null && state.hearts() == 0 ? OUT : null;
    }

    static void ensureLeader(MinecraftServer server, Team team) {
        if (team == null || denial(team.leader()) == null) return;
        UUID replacement = null;
        for (var member : team.members()) {
            if (denial(member) != null) continue;
            if (replacement == null) replacement = member;
            if (server.getPlayerList().getPlayer(member) != null) {
                replacement = member;
                break;
            }
        }
        if (replacement == null) return;
        TeamCommands.invalidate(team);
        team.setLeader(replacement);
        var store = Together.teams();
        store.markDirty();
        Together.notifyMembers(server, team, "leader", store.names.getOrDefault(replacement, "—"));
    }

    static void disconnectEliminated(MinecraftServer server) {
        if (eliminated.isEmpty()) return;
        Together.teams().saveIfDirty();
        for (UUID id : eliminated) {
            var player = server.getPlayerList().getPlayer(id);
            if (player != null && denial(id) != null) player.connection.disconnect(OUT);
        }
        eliminated.clear();
    }

    static void apply(ServerPlayer player, int hearts, boolean heal) {
        var health = player.getAttribute(Attributes.MAX_HEALTH);
        if (hearts == 0) {
            eliminated.add(player.getUUID());
            return;
        }
        if (health == null) return;
        health.removeModifier(HEALTH);
        if (hearts != 10)
            health.addTransientModifier(
                    new AttributeModifier(
                            HEALTH, 2 * (hearts - 10), AttributeModifier.Operation.ADD_VALUE));
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        if (heal) player.heal(2);
    }

    private static void save(ServerPlayer player, EventProtection.PlayTime state) {
        Together.teams().safeguard.put(player.getUUID(), state);
        Together.teams().markDirty();
    }

    static boolean restore(ServerPlayer player) {
        var current = life(player.getUUID());
        if (current == null
                || current.hearts() == 0
                || current.hearts() >= 10
                || !player.isAlive()
                || player.isSpectator()) {
            player.sendOverlayMessage(
                    Palette.text(
                            current == null
                                    ? "Ивент не активен"
                                    : "Восстановление доступно до 10 ♥"));
            return false;
        }
        gain(player, current.withHearts(current.hearts() + 1));
        return true;
    }

    private static void gain(ServerPlayer player, EventProtection.PlayTime state) {
        save(player, state);
        apply(player, state.hearts(), true);
        player.sendOverlayMessage(Palette.accent("+1 ♥  ·  " + state.hearts() + " ♥"));
    }

    public static Entity attacker(DamageSource source) {
        var actor = source.getEntity();
        if (actor instanceof OwnableEntity pet && pet.getRootOwner() instanceof Player owner)
            return owner;
        if (actor instanceof net.minecraft.world.entity.projectile.Projectile projectile)
            return projectile.getOwner();
        return actor;
    }

    private static void death(ServerPlayer victim, DamageSource source) {
        UUID id = victim.getUUID();
        var current = life(id);
        if (current == null
                || current.hearts() == 0
                || victim.isCreative()
                || victim.isSpectator()
                || Together.event().protection.remaining(id) > 0) return;
        var next = current.withHearts(current.hearts() - 1);
        save(victim, next);
        if (next.hearts() == 0) {
            eliminated.add(id);
            ensureLeader(victim.level().getServer(), Together.teams().teamOf(id));
            victim.level()
                    .getServer()
                    .getPlayerList()
                    .broadcastSystemMessage(
                            Palette.accent(
                                    "◆ "
                                            + victim.getScoreboardName()
                                            + " потерял последнее сердце и выбыл из ивента."),
                            false);
        } else victim.sendSystemMessage(Palette.text("−1 ♥  ·  Осталось " + next.hearts() + " ♥"));
        if (!(attacker(source) instanceof ServerPlayer killer)
                || killer == victim
                || !killer.isAlive()
                || killer.isCreative()
                || killer.isSpectator()
                || Together.pvpProtected()) return;
        var team = Together.teams().teamOf(id);
        if (team != null && team == Together.teams().teamOf(killer.getUUID())) return;
        var original = life(killer.getUUID());
        if (original == null) return;
        var reward = original.steal(id, Instant.now().getEpochSecond());
        if (reward != original) gain(killer, reward);
    }
}

package com.diskree.achievetodo.together;

import static com.diskree.achievetodo.together.Together.teams;

import com.diskree.achievetodo.networking.c2s.TeamRequest;
import com.diskree.achievetodo.networking.s2c.ContributionView;
import com.diskree.achievetodo.networking.s2c.RevivalView;
import com.diskree.achievetodo.networking.s2c.TeamView;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

final class TeamMenu {
    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(
                TeamRequest.ID,
                (request, context) -> {
                    ServerPlayer p = context.player();
                    var server = p.level().getServer();
                    server.execute(
                            () -> {
                                if (server.getPlayerList().getPlayer(p.getUUID()) != p) return;
                                var result = apply(p, request);
                                if (result != null) Together.feedback(p, result);
                                var response = view(p, request, result);
                                ServerPlayNetworking.send(p, response);
                                if (!response.members().isEmpty()
                                        && ServerPlayNetworking.canSend(p, RevivalView.ID))
                                    ServerPlayNetworking.send(
                                            p,
                                            Revival.view(
                                                    p,
                                                    teams().teamOf(p.getUUID()),
                                                    response.sequence()));
                                if (!response.members().isEmpty()
                                        && ServerPlayNetworking.canSend(p, ContributionView.ID)) {
                                    var score =
                                            teams().teamOf(p.getUUID())
                                                    .score(server.getAdvancements());
                                    var points =
                                            response.members().stream()
                                                    .map(member -> score.count(member.id()))
                                                    .toList();
                                    ServerPlayNetworking.send(
                                            p,
                                            new ContributionView(
                                                    response.sequence(),
                                                    points,
                                                    score.former(),
                                                    score.unknown()));
                                }
                            });
                });
    }

    private static TeamService.Result apply(ServerPlayer p, TeamRequest request) {
        var action = request.action();
        if (action == TeamRequest.Action.VIEW || action == TeamRequest.Action.PLAYERS) return null;
        UUID actor = p.getUUID();
        Team team = teams().teamOf(actor);
        // An open confirmation may refer to a team that was disbanded or replaced.
        if (!request.teamId().equals(team == null ? "" : team.id().toString()))
            return TeamService.Result.fail("Состав команды изменился.");
        var server = p.level().getServer();
        String value = request.value();
        return switch (action) {
            case CREST -> {
                if (team == null || !actor.equals(team.leader()))
                    yield TeamService.Result.fail("Только лидер может менять герб.");
                Crest crest = Crest.decode(value);
                if (crest == null) yield TeamService.Result.fail("Некорректный герб.");
                if (!crest.equals(team.crest())) {
                    team.setCrest(crest);
                    Together.publishBadge(server, team);
                    teams().markDirty();
                    for (var id : team.members()) {
                        var member = server.getPlayerList().getPlayer(id);
                        if (member != null) Together.syncCrest(member, team);
                    }
                }
                yield TeamService.Result.ok(Palette.text("Герб сохранён."));
            }
            case BLESS -> AngelShrine.bless(p);
            case ANGEL_PREVIEW -> AngelShrine.preview(p);
            case REVIVE -> Revival.perform(p, team, value);
            case CREATE -> TeamService.create(value, p);
            case ACCEPT -> TeamCommands.accept(p, value);
            case DECLINE -> TeamCommands.decline(p, value);
            case RENAME, TRANSFER, KICK ->
                    TeamCommands.manage(
                            server,
                            team,
                            actor,
                            false,
                            action.name().toLowerCase(Locale.ROOT),
                            value);
            case LEAVE -> TeamService.remove(server, actor, p.getScoreboardName());
            case INVITE -> {
                UUID target;
                try {
                    target = UUID.fromString(value);
                } catch (IllegalArgumentException ex) {
                    yield TeamService.Result.fail("Игрок не найден.");
                }
                yield TeamCommands.invite(p, server.getPlayerList().getPlayer(target));
            }
            default -> throw new IllegalStateException();
        };
    }

    private static TeamView view(ServerPlayer p, TeamRequest request, TeamService.Result result) {
        var players = p.level().getServer().getPlayerList();
        UUID id = p.getUUID();
        Team team = teams().teamOf(id);
        var members = new ArrayList<Person>();
        List<Person> candidates = List.of();
        if (team != null) {
            for (UUID member : team.members()) {
                members.add(
                        new Person(
                                member,
                                teams().names.getOrDefault(member, member.toString()),
                                member.equals(team.leader()),
                                players.getPlayer(member) != null));
            }
            if (request.action() == TeamRequest.Action.PLAYERS
                    && team.leader().equals(id)
                    && !team.isFull()) {
                long now = System.currentTimeMillis();
                candidates =
                        players.getPlayers().stream()
                                .filter(
                                        other ->
                                                teams().teamOf(other.getUUID()) == null
                                                        && teams().cooldowns
                                                                        .getOrDefault(
                                                                                other.getUUID(), 0L)
                                                                <= now)
                                .map(
                                        other ->
                                                new Person(
                                                        other.getUUID(),
                                                        other.getScoreboardName(),
                                                        false,
                                                        true))
                                .sorted(
                                        Comparator.comparing(
                                                Person::name, String.CASE_INSENSITIVE_ORDER))
                                .limit(10000)
                                .toList();
            }
        }
        var invite = team == null ? TeamCommands.current(id) : null;
        var from = invite == null ? null : teams().byId(invite.team());
        return new TeamView(
                request.sequence(),
                result == null || result.ok(),
                "",
                team == null ? "" : team.id().toString(),
                team == null ? "" : team.name(),
                members,
                from == null ? "" : from.name(),
                from == null ? "" : teams().names.getOrDefault(from.leader(), ""),
                from == null ? "" : invite.token().toString(),
                candidates);
    }
}

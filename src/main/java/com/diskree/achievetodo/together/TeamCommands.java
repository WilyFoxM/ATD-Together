package com.diskree.achievetodo.together;

import static com.diskree.achievetodo.together.Together.teams;
import static net.minecraft.commands.Commands.*;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

final class TeamCommands {
    private static final long INVITE_TTL_MS = 300_000L;
    private static final long INVITE_COOLDOWN_MS = 10_000L;

    record Invite(UUID team, UUID token, long expires) {}

    private static final Map<UUID, Invite> invites = new HashMap<>();

    static Invite current(UUID player) {
        Invite invite = invites.get(player);
        if (invite != null && invite.expires <= System.currentTimeMillis()) {
            invites.remove(player);
            return null;
        }
        return invite;
    }

    static void clear() {
        invites.clear();
    }

    static void invalidate(Team team) {
        invites.values().removeIf(i -> i.team.equals(team.id()));
    }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root =
                literal("together")
                        .then(
                                literal("create")
                                        .then(
                                                argument("name", StringArgumentType.word())
                                                        .executes(
                                                                c ->
                                                                        reply(
                                                                                c,
                                                                                TeamService.create(
                                                                                        word(
                                                                                                c,
                                                                                                "name"),
                                                                                        c.getSource()
                                                                                                .getPlayerOrException())))))
                        .then(
                                literal("leave")
                                        .executes(
                                                c -> {
                                                    var p = c.getSource().getPlayerOrException();
                                                    return reply(
                                                            c,
                                                            TeamService.remove(
                                                                    c.getSource().getServer(),
                                                                    p.getUUID(),
                                                                    p.getScoreboardName()));
                                                }))
                        .then(
                                literal("info")
                                        .executes(TeamCommands::ownInfo)
                                        .then(
                                                argument("team", StringArgumentType.word())
                                                        .executes(c -> info(c, named(c)))))
                        .then(
                                literal("list")
                                        .executes(
                                                c -> {
                                                    var text =
                                                            Palette.text(
                                                                    "Команды ("
                                                                            + teams().all().size()
                                                                            + ")");
                                                    for (Team team : teams().all())
                                                        text.append(" ")
                                                                .append(
                                                                        Palette.teamTag(team.name())
                                                                                .withStyle(
                                                                                        s ->
                                                                                                s
                                                                                                        .withClickEvent(
                                                                                                                new ClickEvent
                                                                                                                        .RunCommand(
                                                                                                                        "/together info "
                                                                                                                                + team
                                                                                                                                        .name()))));
                                                    return report(c, text);
                                                }))
                        .then(
                                literal("invite")
                                        .then(
                                                argument("player", EntityArgument.player())
                                                        .executes(
                                                                c ->
                                                                        reply(
                                                                                c,
                                                                                invite(
                                                                                        c.getSource()
                                                                                                .getPlayerOrException(),
                                                                                        EntityArgument
                                                                                                .getPlayer(
                                                                                                        c,
                                                                                                        "player"))))))
                        .then(
                                literal("decline")
                                        .executes(
                                                c ->
                                                        reply(
                                                                c,
                                                                decline(
                                                                        c.getSource()
                                                                                .getPlayerOrException(),
                                                                        null)))
                                        .then(
                                                argument("token", StringArgumentType.word())
                                                        .executes(
                                                                c ->
                                                                        reply(
                                                                                c,
                                                                                decline(
                                                                                        c.getSource()
                                                                                                .getPlayerOrException(),
                                                                                        word(
                                                                                                c,
                                                                                                "token"))))))
                        .then(
                                literal("accept")
                                        .executes(
                                                c ->
                                                        reply(
                                                                c,
                                                                accept(
                                                                        c.getSource()
                                                                                .getPlayerOrException(),
                                                                        null)))
                                        .then(
                                                argument("token", StringArgumentType.word())
                                                        .executes(
                                                                c ->
                                                                        reply(
                                                                                c,
                                                                                accept(
                                                                                        c.getSource()
                                                                                                .getPlayerOrException(),
                                                                                        word(
                                                                                                c,
                                                                                                "token"))))));
        root.then(
                literal("top")
                        .executes(
                                c -> {
                                    Together.event()
                                            .ranking
                                            .send(c.getSource().getPlayerOrException(), 0, 0);
                                    return 1;
                                }));
        var timer =
                literal("timer")
                        .executes(
                                c ->
                                        reply(
                                                c,
                                                Together.event()
                                                        .visibility(
                                                                c.getSource()
                                                                        .getPlayerOrException(),
                                                                "toggle")));
        for (String mode : List.of("show", "hide")) {
            timer.then(
                    literal(mode)
                            .executes(
                                    c ->
                                            reply(
                                                    c,
                                                    Together.event()
                                                            .visibility(
                                                                    c.getSource()
                                                                            .getPlayerOrException(),
                                                                    mode))));
        }
        root.then(timer);
        var admin =
                literal("admin")
                        .requires(hasPermission(LEVEL_ADMINS))
                        .then(
                                literal("reloadtimer")
                                        .executes(c -> reply(c, Together.event().reload())))
                        .then(
                                literal("add")
                                        .then(
                                                argument("team", StringArgumentType.word())
                                                        .then(
                                                                argument(
                                                                                "player",
                                                                                EntityArgument
                                                                                        .player())
                                                                        .executes(
                                                                                c -> {
                                                                                    Team team =
                                                                                            named(
                                                                                                    c);
                                                                                    if (team
                                                                                            == null)
                                                                                        return fail(
                                                                                                c,
                                                                                                "Команда не найдена.");
                                                                                    var player =
                                                                                            EntityArgument
                                                                                                    .getPlayer(
                                                                                                            c,
                                                                                                            "player");
                                                                                    var result =
                                                                                            TeamService
                                                                                                    .add(
                                                                                                            team,
                                                                                                            player);
                                                                                    if (result.ok())
                                                                                        invites
                                                                                                .remove(
                                                                                                        player
                                                                                                                .getUUID());
                                                                                    return reply(
                                                                                            c,
                                                                                            result);
                                                                                }))))
                        .then(
                                literal("disband")
                                        .then(
                                                argument("team", StringArgumentType.word())
                                                        .executes(
                                                                c -> {
                                                                    Team team = named(c);
                                                                    if (team == null)
                                                                        return fail(
                                                                                c,
                                                                                "Команда не найдена.");
                                                                    invalidate(team);
                                                                    return reply(
                                                                            c,
                                                                            TeamService.disband(
                                                                                    c.getSource()
                                                                                            .getServer(),
                                                                                    team));
                                                                })));
        for (String action : List.of("rename", "transfer", "kick")) {
            root.then(management(action, false));
            admin.then(management(action, true));
        }
        admin.then(
                literal("spawnangel")
                        .executes(
                                c ->
                                        ShrinePlacement.spawn(
                                                c.getSource(), ShrinePlacement.Kind.ANGEL)));
        admin.then(
                literal("spawngriffin")
                        .executes(
                                c ->
                                        ShrinePlacement.spawn(
                                                c.getSource(), ShrinePlacement.Kind.GRIFFIN)));
        admin.then(
                literal("spawneagle")
                        .executes(
                                c ->
                                        ShrinePlacement.spawn(
                                                c.getSource(), ShrinePlacement.Kind.EAGLE)));
        admin.then(
                literal("griffintarget")
                        .executes(c -> EagleShrine.target(c.getSource(), false))
                        .then(
                                literal("clear")
                                        .executes(c -> EagleShrine.target(c.getSource(), true))));
        admin.then(
                literal("griffinwrathpreview")
                        .executes(
                                c -> GuardianWrath.preview(c.getSource().getPlayerOrException())));
        admin.then(
                literal("starpreview")
                        .executes(
                                c ->
                                        GriffinShrine.starPreview(
                                                c.getSource().getPlayerOrException(), true))
                        .then(
                                literal("ritual")
                                        .executes(
                                                c ->
                                                        GriffinShrine.starPreview(
                                                                c.getSource()
                                                                        .getPlayerOrException(),
                                                                false))));
        admin.then(
                literal("griffinpreview")
                        .executes(
                                c -> GriffinShrine.preview(c.getSource().getPlayerOrException())));
        admin.then(
                literal("eaglepreview")
                        .executes(
                                c ->
                                        EagleShrine.preview(
                                                c.getSource().getPlayerOrException(), true)));
        admin.then(
                literal("windpreview")
                        .executes(
                                c ->
                                        EagleShrine.preview(
                                                c.getSource().getPlayerOrException(), false)));
        dispatcher.register(root.then(admin));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> management(
            String action, boolean admin) {
        var value =
                argument(action.equals("rename") ? "name" : "member", StringArgumentType.word())
                        .executes(
                                c -> {
                                    Team team = admin ? named(c) : own(c);
                                    UUID actor =
                                            admin
                                                    ? null
                                                    : c.getSource()
                                                            .getPlayerOrException()
                                                            .getUUID();
                                    return reply(
                                            c,
                                            manage(
                                                    c.getSource().getServer(),
                                                    team,
                                                    actor,
                                                    admin,
                                                    action,
                                                    word(
                                                            c,
                                                            action.equals("rename")
                                                                    ? "name"
                                                                    : "member")));
                                });
        var node = literal(action);
        return admin
                ? node.then(argument("team", StringArgumentType.word()).then(value))
                : node.then(value);
    }

    static TeamService.Result manage(
            net.minecraft.server.MinecraftServer server,
            Team team,
            UUID actor,
            boolean admin,
            String action,
            String value) {
        if (team == null) return TeamService.Result.fail("Команда не найдена.");
        if (!admin && !team.leader().equals(actor))
            return TeamService.Result.fail("Только для лидера команды.");
        if (action.equals("rename")) {
            String name = value;
            if (!TeamService.NAME.matcher(name).matches())
                return TeamService.Result.fail("Нужно от 1 до 5 латинских букв.");
            Team other = teams().byName(name);
            if (other != null && other != team) return TeamService.Result.fail("Название занято.");
            if (team.name().equals(name))
                return TeamService.Result.fail("У команды уже это название.");
            team.rename(name);
            Together.publishBadge(server, team);
            Together.notifyMembers(server, team, "rename", name);
            teams().standings
                    .update(team.id(), name, false, AdvancementSync.completedCount(server, team));
            teams().markDirty();
            for (UUID id : team.members()) {
                var p = server.getPlayerList().getPlayer(id);
                if (p != null) Together.changed(p);
            }
            return TeamService.Result.ok(
                            Palette.text("Новое название ").append(Palette.teamTag(name)))
                    .announced(team.members());
        }
        String member = value;
        for (UUID id : team.members()) {
            if (!member.equalsIgnoreCase(name(id)) && !id.toString().equalsIgnoreCase(member))
                continue;
            if (action.equals("transfer")) {
                if (LifeSteal.denial(id) != null)
                    return TeamService.Result.fail("Игрок уже выбыл из ивента.");
                if (id.equals(team.leader()))
                    return TeamService.Result.fail("Этот игрок уже лидер.");
                invalidate(team);
                Together.notifyMembers(server, team, "leader", name(id));
                team.setLeader(id);
                teams().markDirty();
                return TeamService.Result.ok(Palette.text("Лидер команды — " + name(id)))
                        .announced(team.members());
            }
            if (!admin && id.equals(team.leader()))
                return TeamService.Result.fail("Для выхода используйте /together leave.");
            return TeamService.remove(server, id, name(id), true);
        }
        return TeamService.Result.fail("Игрок не состоит в этой команде.");
    }

    static TeamService.Result decline(ServerPlayer player, String token) {
        UUID id = player.getUUID();
        Invite invite = current(id);
        if (invite == null || (token != null && !invite.token.toString().equals(token)))
            return TeamService.Result.fail("Приглашение недействительно.");
        invites.remove(id);
        return TeamService.Result.ok(Palette.text("Приглашение отклонено."));
    }

    static TeamService.Result invite(ServerPlayer p, ServerPlayer target) {
        Team team = teams().teamOf(p.getUUID());
        if (team == null || !team.leader().equals(p.getUUID()))
            return TeamService.Result.fail("Только для лидера команды.");
        if (target == null) return TeamService.Result.fail("Игрок уже вышел из игры.");
        if (team.isFull() || teams().teamOf(target.getUUID()) != null)
            return TeamService.Result.fail("Команда заполнена или игрок уже в команде.");
        long now = System.currentTimeMillis();
        var previous = current(target.getUUID());
        if (previous != null && previous.expires() - now > INVITE_TTL_MS - INVITE_COOLDOWN_MS)
            return TeamService.Result.fail(
                    "Игрок уже получил приглашение. Повторите через 10 секунд.");
        var invite = new Invite(team.id(), UUID.randomUUID(), now + INVITE_TTL_MS);
        invites.put(target.getUUID(), invite);
        Together.notifyPlayers(
                p.level().getServer(),
                List.of(target.getUUID()),
                "invite",
                team.name(),
                p.getScoreboardName(),
                Component.empty());
        return TeamService.Result.ok(Palette.text("Приглашение отправлено."));
    }

    private static int ownInfo(CommandContext<CommandSourceStack> c)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var team = own(c);
        if (team == null) {
            var invite = current(c.getSource().getPlayerOrException().getUUID());
            if (invite != null) {
                var from = teams().byId(invite.team());
                if (from != null) return report(c, invitation(from, invite));
            }
        }
        return info(c, team);
    }

    private static Component invitation(Team team, Invite invite) {
        return Palette.info(
                Palette.teamTag(team.name())
                        .append(
                                Palette.text(
                                        " приглашает вас в команду. Вступление заменит ваш прогресс командным. "))
                        .append(
                                Palette.accent("[Вступить]")
                                        .withStyle(
                                                s ->
                                                        s.withUnderlined(true)
                                                                .withClickEvent(
                                                                        new ClickEvent.RunCommand(
                                                                                "/together accept "
                                                                                        + invite.token))))
                        .append(
                                Palette.muted("  [Отклонить]")
                                        .withStyle(
                                                s ->
                                                        s.withUnderlined(true)
                                                                .withClickEvent(
                                                                        new ClickEvent.RunCommand(
                                                                                "/together decline "
                                                                                        + invite.token)))));
    }

    static TeamService.Result accept(ServerPlayer p, String token) {
        var invite = current(p.getUUID());
        if (invite != null && (token == null || invite.token.toString().equals(token))) {
            Team team = teams().byId(invite.team);
            if (team != null) {
                var result = TeamService.add(team, p);
                if (result.ok()) invites.remove(p.getUUID());
                return result;
            }
        }
        return TeamService.Result.fail("Приглашение недействительно.");
    }

    private static int info(CommandContext<CommandSourceStack> c, Team team) {
        if (team == null) return fail(c, "Команда не найдена.");
        var server = c.getSource().getServer();
        var text =
                Palette.teamTag(team.name())
                        .append(
                                Palette.text(
                                        "  "
                                                + team.members().size()
                                                + "/"
                                                + Team.MAX_MEMBERS
                                                + "  •  Достижений "
                                                + AdvancementSync.completedCount(server, team)));
        for (UUID id : team.members()) {
            text.append(Palette.text("\n" + name(id)))
                    .append(
                            Palette.muted(
                                    (team.leader().equals(id) ? " • лидер" : "")
                                            + (server.getPlayerList().getPlayer(id) == null
                                                    ? " • офлайн"
                                                    : " • в игре")));
        }
        return report(c, text);
    }

    private static String name(UUID id) {
        return teams().names.getOrDefault(id, id.toString());
    }

    private static String word(CommandContext<CommandSourceStack> c, String key) {
        return StringArgumentType.getString(c, key);
    }

    private static Team named(CommandContext<CommandSourceStack> c) {
        return teams().byName(word(c, "team"));
    }

    private static Team own(CommandContext<CommandSourceStack> c)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return teams().teamOf(c.getSource().getPlayerOrException().getUUID());
    }

    private static int fail(CommandContext<CommandSourceStack> c, String reason) {
        return reply(c, TeamService.Result.fail(reason));
    }

    private static int report(CommandContext<CommandSourceStack> c, Component body) {
        c.getSource().sendSuccess(() -> body, false);
        return 1;
    }

    private static int reply(CommandContext<CommandSourceStack> c, TeamService.Result result) {
        var player = c.getSource().getPlayer();
        if (player != null && !c.getSource().isSilent()) {
            Together.feedback(player, result);
            return result.ok() ? 1 : 0;
        }
        if (result.ok()) c.getSource().sendSuccess(result::message, false);
        else c.getSource().sendFailure(result.message());
        return result.ok() ? 1 : 0;
    }
}

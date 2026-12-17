package com.diskree.achievetodo.together;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import static net.minecraft.commands.Commands.*;
import static com.diskree.achievetodo.together.Together.teams;

final class TeamCommands {
    private record Invite(UUID team, UUID token, long expires) {}
    private static final Map<UUID, Invite> invites = new HashMap<>();

    static void clear() { invites.clear(); }
    static void invalidate(Team team) { invites.values().removeIf(i -> i.team.equals(team.id())); }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        var root = literal("together")
            .then(literal("create").then(argument("name", StringArgumentType.word()).executes(c ->
                reply(c, TeamService.create(word(c,"name"), c.getSource().getPlayerOrException())))))
            .then(literal("leave").executes(c -> {
                var p = c.getSource().getPlayerOrException();
                return reply(c, TeamService.remove(c.getSource().getServer(), p.getUUID(), p.getScoreboardName()));
            }))
            .then(literal("info").executes(c -> info(c, own(c)))
                .then(argument("team", StringArgumentType.word()).executes(c -> info(c, named(c)))))
            .then(literal("list").executes(c -> {
                var text = Palette.text("Команды (" + teams().all().size() + ")");
                for (Team team : teams().all()) text.append(" ").append(Palette.teamTag(team.name())
                    .withStyle(s -> s.withClickEvent(new ClickEvent.RunCommand("/together info " + team.name()))));
                return reply(c, TeamService.Result.ok(text));
            }))
            .then(literal("invite").then(argument("player", EntityArgument.player()).executes(TeamCommands::invite)))
            .then(literal("decline").then(argument("token", StringArgumentType.word()).executes(c -> {
                UUID id = c.getSource().getPlayerOrException().getUUID();
                Invite current = invites.get(id);
                if (current == null || !current.token.toString().equals(word(c, "token")))
                    return fail(c, "Приглашение недействительно.");
                invites.remove(id);
                return reply(c, TeamService.Result.ok(Palette.text("Приглашение отклонено.")));
            })))
            .then(literal("accept").executes(c -> accept(c, null))
                .then(argument("token", StringArgumentType.word()).executes(c -> accept(c, word(c,"token")))));
        var admin = literal("admin").requires(hasPermission(LEVEL_ADMINS))
            .then(literal("add").then(argument("team", StringArgumentType.word())
                .then(argument("player", EntityArgument.player()).executes(c -> {
                    Team team = named(c);
                    if (team == null) return fail(c, "Команда не найдена.");
                    var player = EntityArgument.getPlayer(c, "player");
                    var result = TeamService.add(team, player);
                    if (result.ok()) {
                        invites.remove(player.getUUID());
                        player.sendSystemMessage(result.message());
                    }
                    return reply(c, result);
                }))))
            .then(literal("disband").then(argument("team", StringArgumentType.word()).executes(c -> {
                Team team = named(c);
                if (team == null) return fail(c, "Команда не найдена.");
                invalidate(team);
                return reply(c, TeamService.disband(c.getSource().getServer(), team));
            })));
        for (String action : List.of("rename", "transfer", "kick")) {
            root.then(management(action, false));
            admin.then(management(action, true));
        }
        dispatcher.register(root.then(admin));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> management(String action, boolean admin) {
        var value = argument(action.equals("rename") ? "name" : "member", StringArgumentType.word())
            .executes(c -> {
                Team team = admin ? named(c) : own(c);
                if (team == null) return fail(c, "Команда не найдена.");
                if (!admin && !team.leader().equals(c.getSource().getPlayerOrException().getUUID()))
                    return fail(c, "Только для лидера команды.");
                if (action.equals("rename")) {
                    String name = word(c,"name");
                    if (!TeamService.NAME.matcher(name).matches()) return fail(c, "Нужно от 1 до 5 латинских букв.");
                    Team other = teams().byName(name);
                    if (other != null && other != team) return fail(c, "Название занято.");
                    team.rename(name);
                    teams().markDirty();
                    for (UUID id : team.members()) {
                        var p = c.getSource().getServer().getPlayerList().getPlayer(id);
                        if (p != null) Together.changed(p);
                    }
                    return reply(c, TeamService.Result.ok(Palette.text("Новое название ").append(Palette.teamTag(name))));
                }
                String member = word(c,"member");
                for (UUID id : team.members()) {
                    if (!member.equalsIgnoreCase(name(id)) && !id.toString().equalsIgnoreCase(member)) continue;
                    if (action.equals("transfer")) {
                        invalidate(team);
                        team.setLeader(id);
                        teams().markDirty();
                        return reply(c, TeamService.Result.ok(Palette.text("Лидер команды — " + name(id))));
                    }
                    if (!admin && id.equals(team.leader())) return fail(c, "Для выхода используйте /together leave.");
                    var server = c.getSource().getServer();
                    var result = TeamService.remove(server, id, name(id));
                    var target = server.getPlayerList().getPlayer(id);
                    if (target != null) target.sendSystemMessage(result.message());
                    return reply(c, result);
                }
                return fail(c, "Игрок не состоит в этой команде.");
            });
        var node = literal(action);
        return admin ? node.then(argument("team", StringArgumentType.word()).then(value)) : node.then(value);
    }

    private static int invite(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        Team team = own(c);
        if (team == null || !team.leader().equals(p.getUUID())) return fail(c, "Только для лидера команды.");
        var target = EntityArgument.getPlayer(c,"player");
        if (team.isFull() || teams().teamOf(target.getUUID()) != null) return fail(c, "Команда заполнена или игрок уже в команде.");
        var invite = new Invite(team.id(), UUID.randomUUID(), System.currentTimeMillis() + 300000L);
        invites.put(target.getUUID(), invite);
        Together.notice(target, "invite", team, p);
        target.sendSystemMessage(Palette.info(Palette.teamTag(team.name())
            .append(Palette.text(" приглашает вас в команду. Приглашение действует 5 минут. Вступление заменит ваш прогресс командным. "))
            .append(Palette.accent("[Вступить]").withStyle(s -> s.withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/together accept " + invite.token))))
            .append(Palette.muted("  [Отклонить]").withStyle(s -> s.withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/together decline " + invite.token))))));
        return reply(c, TeamService.Result.ok(Palette.text("Приглашение отправлено.")));
    }

    private static int accept(CommandContext<CommandSourceStack> c, String token) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p = c.getSource().getPlayerOrException();
        var invite = invites.get(p.getUUID());
        if (invite != null && invite.expires > System.currentTimeMillis()
                && (token == null || invite.token.toString().equals(token))) {
            for (Team team : teams().all()) if (team.id().equals(invite.team)) {
                var result = TeamService.add(team,p);
                if (result.ok()) invites.remove(p.getUUID());
                return reply(c,result);
            }
        }
        return fail(c, "Приглашение недействительно.");
    }

    private static int info(CommandContext<CommandSourceStack> c, Team team) {
        if (team == null) return fail(c, "Команда не найдена.");
        var server = c.getSource().getServer();
        var text = Palette.teamTag(team.name()).append(Palette.text("  " + team.members().size() + "/" + Team.MAX_MEMBERS
            + "  •  Достижений " + AdvancementSync.completedCount(server, team)));
        for (UUID id : team.members()) {
            text.append(Palette.text("\n" + name(id))).append(Palette.muted(
                (team.leader().equals(id) ? " • лидер" : "") + (server.getPlayerList().getPlayer(id) == null ? " • офлайн" : " • в игре")));
        }
        return reply(c, TeamService.Result.ok(text));
    }

    private static String name(UUID id) { return teams().names.getOrDefault(id, id.toString()); }
    private static String word(CommandContext<CommandSourceStack> c, String key) { return StringArgumentType.getString(c,key); }
    private static Team named(CommandContext<CommandSourceStack> c) { return teams().byName(word(c,"team")); }
    private static Team own(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return teams().teamOf(c.getSource().getPlayerOrException().getUUID());
    }
    private static int fail(CommandContext<CommandSourceStack> c, String reason) {
        return reply(c, TeamService.Result.fail(reason));
    }
    private static int reply(CommandContext<CommandSourceStack> c, TeamService.Result result) {
        if (result.ok()) c.getSource().sendSuccess(result::message, false);
        else c.getSource().sendFailure(result.message());
        return result.ok() ? 1 : 0;
    }
}

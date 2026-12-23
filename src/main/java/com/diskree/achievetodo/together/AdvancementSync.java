package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.BuildConfig;
import com.diskree.achievetodo.ability.generation.AbilityAdvancementsGenerator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Shares advancement progress inside a team at the criterion level.
 *
 * <p>When a member obtains a criterion, the team records it and every online teammate gets it
 * "silently": no rewards (items, xp, BlazeandCave reward function) and no chat announcement.
 * Offline teammates are brought in line when they join ({@link #mirror}).
 */
public final class AdvancementSync {
    private static final Identifier GUARDIANS = AchieveToDoMod.getIdentifier("shrines/guardians");
    private static final List<Identifier> JOURNEY =
            List.of(
                    AchieveToDoMod.getIdentifier("shrines/wind"),
                    AchieveToDoMod.getIdentifier("shrines/guiding_star"),
                    AchieveToDoMod.getIdentifier("shrines/angel"));

    static int frameTier(MinecraftServer server, Team team, int score) {
        var reward = server.getAdvancements().get(GUARDIANS);
        return reward != null && isDone(team, reward) ? Crest.SERAPH : Crest.tierFor(score);
    }

    // Also called after mirroring on login for worlds that predate the final achievement.
    static void completeJourney(ServerPlayer player) {
        var manager = player.level().getServer().getAdvancements();
        var reward = manager.get(GUARDIANS);
        if (reward == null) return;
        var progress = player.getAdvancements();
        if (progress.getOrStartProgress(reward).isDone()) return;
        for (var id : JOURNEY) {
            var stage = manager.get(id);
            if (stage == null || !progress.getOrStartProgress(stage).isDone()) return;
        }
        progress.award(reward, "visit");
    }

    // A login or a silent team reset seeds the set once. Ordinary criterion changes
    // update only their own advancement, including multi-criterion and OR requirements.
    private static final Map<UUID, Set<Identifier>> solo = new HashMap<>();

    static void forget(UUID id) {
        solo.remove(id);
    }

    static void clearSolo() {
        solo.clear();
    }

    static int soloCount(ServerPlayer player) {
        return solo.computeIfAbsent(
                        player.getUUID(),
                        id -> {
                            var completed = new java.util.HashSet<Identifier>();
                            var tracker = player.getAdvancements();
                            for (var holder :
                                    player.level()
                                            .getServer()
                                            .getAdvancements()
                                            .getAllAdvancements()) {
                                if (isSynced(holder) && tracker.getOrStartProgress(holder).isDone())
                                    completed.add(holder.id());
                            }
                            return completed;
                        })
                .size();
    }

    private static int silentDepth;

    private AdvancementSync() {}

    /** True while we are granting or revoking on behalf of the team. */
    public static boolean isSilent() {
        return silentDepth > 0;
    }

    public static boolean allowAnnouncement(AdvancementHolder holder) {
        if (isSilent() || isSynced(holder)) return false;
        Identifier id = holder.id();
        return !id.getNamespace().equals(BuildConfig.MOD_ID)
                || !id.getPath().startsWith(AbilityAdvancementsGenerator.ABILITY_PATH_PREFIX);
    }

    public static boolean allowReward(ServerPlayer player, AdvancementHolder holder) {
        if (isSilent()) return false;
        if (!isSynced(holder)) return true;
        TeamStore store = Together.teams();
        Team team = store.teamOf(player.getUUID());
        if (team != null && isDone(team, holder)) return false;
        return store.claim(player.getUUID(), holder.id().toString());
    }

    private static void silently(Runnable action) {
        silentDepth++;
        try {
            action.run();
        } finally {
            silentDepth--;
        }
    }

    /**
     * Which advancements are shared: visible ones (with a display) that have criteria. Not shared:
     * recipe unlocks (no display), BlazeandCave's technical triggers, our own ability entries.
     */
    public static boolean isSynced(AdvancementHolder holder) {
        Advancement advancement = holder.value();
        if (advancement.display().isEmpty() || advancement.criteria().isEmpty()) {
            return false;
        }
        Identifier id = holder.id();
        if (id.getNamespace().equals("blazeandcave") && id.getPath().startsWith("technical/")) {
            return false;
        }
        return id.getNamespace().equals("minecraft")
                || id.getNamespace().equals("blazeandcave")
                || (id.getNamespace().equals(BuildConfig.MOD_ID)
                        && id.getPath().startsWith("shrines/")
                        && !id.getPath().equals("shrines/guardian_wrath")
                        && !id.getPath().equals("shrines/desecration"));
    }

    /** Called from the mixin after a player really obtained a new criterion. */
    public static void onAwarded(ServerPlayer player, AdvancementHolder holder, String criterion) {
        if (isSilent() || !isSynced(holder)) {
            return;
        }
        TeamStore store = Together.teams();
        Team team = store.teamOf(player.getUUID());
        if (team == null) {
            if (player.getAdvancements().getOrStartProgress(holder).isDone()) {
                var known = solo.get(player.getUUID());
                if (known != null && !known.add(holder.id())) return;
                Together.changed(player);
                Together.earned(player, player, holder.value().display().orElseThrow().title());
                if (JOURNEY.contains(holder.id())) completeJourney(player);
            }
            return;
        }
        String id = holder.id().toString();
        boolean wasDone = isDone(team, holder);
        if (team.grant(id, criterion)) {
            store.markDirty();
        }

        var mates = onlineMates(player.level().getServer(), team, player.getUUID());
        for (ServerPlayer mate : mates) {
            silently(() -> mate.getAdvancements().award(holder, criterion));
        }
        if (!wasDone && isDone(team, holder)) {
            Together.changed(player);
            for (var member : mates) Together.changed(member);
            team.credit(id, player.getUUID());
            var title = holder.value().display().orElseThrow().title();
            Together.earned(player, player, title);
            for (var mate : mates) {
                Together.earned(mate, player, title);
            }
            Together.LOGGER.info(
                    "Team {} completed {} (by {})", team.name(), id, player.getName().getString());
            if (JOURNEY.contains(holder.id())) completeJourney(player);
        }
    }

    /**
     * Called from the mixin after a criterion was revoked from a player (e.g. by an admin command).
     */
    public static void onRevoked(ServerPlayer player, AdvancementHolder holder, String criterion) {
        if (isSilent() || !isSynced(holder)) {
            return;
        }
        TeamStore store = Together.teams();
        Team team = store.teamOf(player.getUUID());
        if (team == null) {
            var known = solo.get(player.getUUID());
            if (!player.getAdvancements().getOrStartProgress(holder).isDone()
                    && (known == null || known.remove(holder.id()))) Together.changed(player);
            return;
        }
        boolean wasDone = isDone(team, holder);
        if (team.revoke(holder.id().toString(), criterion)) {
            if (!isDone(team, holder)) team.removeCredit(holder.id().toString());
            store.markDirty();
        }
        boolean lost = wasDone && !isDone(team, holder);
        if (lost) Together.changed(player);
        for (ServerPlayer mate : onlineMates(player.level().getServer(), team, player.getUUID())) {
            if (lost) Together.changed(mate);
            silently(() -> mate.getAdvancements().revoke(holder, criterion));
        }
    }

    /**
     * Makes the player's shared advancements exactly equal to the team's progress. With {@code team
     * == null} this is a full reset of shared advancements.
     */
    public static void mirror(ServerPlayer player, @Nullable Team team) {
        forget(player.getUUID());
        MinecraftServer server = player.level().getServer();
        Together.changed(player);
        PlayerAdvancements advancements = player.getAdvancements();
        silently(
                () -> {
                    for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
                        if (!isSynced(holder)) {
                            continue;
                        }
                        Set<String> target =
                                team == null ? Set.of() : team.criteria(holder.id().toString());
                        AdvancementProgress progress = advancements.getOrStartProgress(holder);
                        if (progress.hasProgress())
                            for (String done : copy(progress.getCompletedCriteria())) {
                                if (!target.contains(done)) {
                                    advancements.revoke(holder, done);
                                }
                            }
                        for (String criterion : target) {
                            if (holder.value().criteria().containsKey(criterion)) {
                                var existing = progress.getCriterion(criterion);
                                if (existing == null || !existing.isDone())
                                    advancements.award(holder, criterion);
                            }
                        }
                    }
                });
    }

    static void seed(Team team, ServerPlayer founder) {
        team.replaceProgress(capture(founder));
        var manager = founder.level().getServer().getAdvancements();
        for (String id : team.progress().keySet()) {
            var holder = manager.get(Identifier.parse(id));
            if (holder != null && isDone(team, holder)) team.credit(id, founder.getUUID());
        }
    }

    /** The player's current shared progress, used as a new team's starting point. */
    public static Map<String, Set<String>> capture(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        PlayerAdvancements advancements = player.getAdvancements();
        Map<String, Set<String>> out = new HashMap<>();
        for (AdvancementHolder holder : server.getAdvancements().getAllAdvancements()) {
            if (!isSynced(holder)) {
                continue;
            }
            var progress = advancements.getOrStartProgress(holder);
            if (!progress.hasProgress()) continue;
            Set<String> done = new LinkedHashSet<>();
            progress.getCompletedCriteria().forEach(done::add);
            if (!done.isEmpty()) out.put(holder.id().toString(), done);
        }
        return out;
    }

    /** Number of shared advancements the team has completed. */
    public static int completedCount(MinecraftServer server, Team team) {
        return team.score(server.getAdvancements()).total();
    }

    static boolean isDone(Team team, AdvancementHolder holder) {
        Set<String> criteria = team.criteria(holder.id().toString());
        return !criteria.isEmpty() && holder.value().requirements().test(criteria::contains);
    }

    private static List<ServerPlayer> onlineMates(MinecraftServer server, Team team, UUID except) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID member : team.members()) {
            if (!member.equals(except)) {
                ServerPlayer mate = server.getPlayerList().getPlayer(member);
                if (mate != null) {
                    out.add(mate);
                }
            }
        }
        return out;
    }

    private static List<String> copy(Iterable<String> criteria) {
        List<String> out = new ArrayList<>();
        criteria.forEach(out::add);
        return out;
    }
}

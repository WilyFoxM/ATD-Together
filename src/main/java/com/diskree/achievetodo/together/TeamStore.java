package com.diskree.achievetodo.together;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.jspecify.annotations.Nullable;

/** Server-thread state. Only immutable snapshots are passed to the single background writer. */
public final class TeamStore {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private record Snapshot(
            List<Team.Data> teams,
            @SerializedName("pending_reset") List<UUID> pendingReset,
            Map<UUID, Long> cooldowns,
            Map<UUID, Set<String>> paid,
            Map<UUID, String> names,
            List<EventStandings.Entry> standings,
            Set<UUID> hiddenTimers,
            Map<UUID, EventProtection.PlayTime> safeguard) {}

    final Map<UUID, EventProtection.PlayTime> safeguard =
            new java.util.concurrent.ConcurrentHashMap<>();

    final EventStandings standings = new EventStandings();
    final Set<UUID> hiddenTimers = new HashSet<>();

    private final Path file;
    private final Map<UUID, Team> teams = new LinkedHashMap<>();
    private final Map<UUID, Team> teamByPlayer = new HashMap<>();
    private final Set<UUID> pendingReset = new HashSet<>();
    final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Set<String>> paid = new HashMap<>();
    private final Map<UUID, Set<String>> savedPaid = new HashMap<>();
    final Map<UUID, String> names = new HashMap<>();

    boolean claim(UUID player, String id) {
        if (!paid.computeIfAbsent(player, k -> new HashSet<>()).add(id)) return false;
        savedPaid.remove(player);
        markDirty();
        return true;
    }

    private Map<UUID, Set<String>> rewardSnapshot() {
        paid.forEach((id, values) -> savedPaid.computeIfAbsent(id, key -> Set.copyOf(values)));
        return Map.copyOf(savedPaid);
    }

    private boolean dirty;
    private boolean requested;
    private CompletableFuture<Void> writing;

    private TeamStore(Path file) {
        this.file = file;
    }

    public static TeamStore load(Path dir) {
        TeamStore store = new TeamStore(dir.resolve("teams.json"));
        if (!Files.notExists(store.file)) {
            try (var reader = Files.newBufferedReader(store.file)) {
                // Bind directly from the reader. Legacy codecs omitted empty collections.
                Snapshot snapshot = Objects.requireNonNull(GSON.fromJson(reader, Snapshot.class));
                store.standings.restore(snapshot.standings);
                if (snapshot.safeguard != null)
                    store.safeguard.putAll(Map.copyOf(snapshot.safeguard));
                if (snapshot.hiddenTimers != null) store.hiddenTimers.addAll(snapshot.hiddenTimers);
                if (snapshot.teams != null) {
                    for (var data : snapshot.teams) {
                        if (data.id() == null
                                || data.name() == null
                                || data.leader() == null
                                || !data.members().contains(data.leader())
                                || store.teams.containsKey(data.id())
                                || data.members().stream()
                                        .anyMatch(store.teamByPlayer::containsKey)) {
                            throw new IllegalArgumentException(
                                    "Invalid or duplicate team " + data.id());
                        }
                        Team team =
                                new Team(
                                        data.id(),
                                        data.name(),
                                        data.leader(),
                                        List.copyOf(data.members()),
                                        data.progress() == null ? Map.of() : data.progress());
                        // Prime the cache before ticks begin, so the first autosave only copies
                        // changed teams.
                        team.advanceMilestone(data.milestone());
                        team.restoreAuthors(data.authors());
                        var crest = Crest.decode(data.crest());
                        if (crest != null) team.setCrest(crest);
                        team.snapshot();
                        store.put(team);
                    }
                }
                if (snapshot.cooldowns != null)
                    store.cooldowns.putAll(Map.copyOf(snapshot.cooldowns));
                if (snapshot.pendingReset != null)
                    store.pendingReset.addAll(List.copyOf(snapshot.pendingReset));
                if (snapshot.paid != null)
                    snapshot.paid.forEach(
                            (id, values) -> store.paid.put(id, new HashSet<>(values)));
                if (snapshot.names != null) store.names.putAll(snapshot.names);
                store.rewardSnapshot();
                store.dirty = false;
            } catch (Exception e) {
                throw new IllegalStateException(
                        "Failed to read " + store.file + ", refusing to start with lost teams", e);
            }
        }
        Together.LOGGER.info("Loaded {} teams", store.teams.size());
        return store;
    }

    public void saveIfDirty() {
        requested = true;
        poll();
    }

    // Coalesce overlapping autosaves without queuing a backlog of snapshots.
    void poll() {
        if (writing != null) {
            if (!writing.isDone()) return;
            finishWrite();
        }
        if (!requested) return;
        requested = false;
        if (!dirty) return;
        long now = System.currentTimeMillis();
        cooldowns.values().removeIf(until -> until <= now);
        var snapshot =
                new Snapshot(
                        teams.values().stream().map(Team::snapshot).toList(),
                        List.copyOf(pendingReset),
                        Map.copyOf(cooldowns),
                        rewardSnapshot(),
                        Map.copyOf(names),
                        standings.snapshot(),
                        Set.copyOf(hiddenTimers),
                        Map.copyOf(safeguard));
        writing =
                CompletableFuture.runAsync(
                        () -> write(snapshot), Thread.ofVirtual().name("ATD team save")::start);
        dirty = false;
    }

    private void finishWrite() {
        try {
            writing.join();
        } catch (CompletionException e) {
            dirty = true;
            Together.LOGGER.error("Failed to save teams to {}", file, e.getCause());
        } finally {
            writing = null;
        }
    }

    /** Explicit flush and shutdown must include changes made during a previous save. */
    public void flush() {
        if (writing != null) finishWrite();
        saveIfDirty();
        if (writing != null) finishWrite();
        if (dirty) throw new IllegalStateException("Could not flush teams to " + file);
    }

    private void write(Snapshot snapshot) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            try (var writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(snapshot, writer);
            }
            Files.move(
                    tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void markDirty() {
        dirty = true;
    }

    public Collection<Team> all() {
        return Collections.unmodifiableCollection(teams.values());
    }

    Team byId(UUID id) {
        return teams.get(id);
    }

    public @Nullable Team teamOf(UUID player) {
        return teamByPlayer.get(player);
    }

    public @Nullable Team byName(String name) {
        String key = name.toLowerCase(Locale.ROOT);
        for (Team team : teams.values()) {
            if (team.name().toLowerCase(Locale.ROOT).equals(key)) {
                return team;
            }
        }
        return null;
    }

    void put(Team team) {
        teams.put(team.id(), team);
        team.members().forEach(standings::remove);
        team.members().forEach(member -> teamByPlayer.put(member, team));
        markDirty();
    }

    void remove(Team team) {
        teams.remove(team.id());
        standings.remove(team.id());
        team.members().forEach(teamByPlayer::remove);
        markDirty();
    }

    void index(UUID player, @Nullable Team team) {
        if (team == null) {
            teamByPlayer.remove(player);
        } else {
            teamByPlayer.put(player, team);
            standings.remove(player);
        }
        markDirty();
    }

    void addPendingReset(UUID player) {
        pendingReset.add(player);
        markDirty();
    }

    boolean consumePendingReset(UUID player) {
        boolean had = pendingReset.remove(player);
        if (had) {
            markDirty();
        }
        return had;
    }
}

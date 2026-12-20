package com.diskree.achievetodo.together;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.ServerAdvancementManager;

/**
 * A team and its shared advancement progress. The team's progress is the source of truth; members'
 * advancements mirror it.
 */
public final class Team {
    public static final int MAX_MEMBERS = 4;

    // Only immutable data crosses the boundary to the file writer.
    record Data(
            UUID id,
            String name,
            UUID leader,
            List<UUID> members,
            Map<String, Set<String>> progress,
            int milestone,
            String crest,
            Map<String, UUID> authors) {}

    private Map<String, Set<String>> savedProgress;
    private final Map<String, UUID> authors = new HashMap<>();
    private Map<String, UUID> savedAuthors;

    void restoreAuthors(Map<String, UUID> data) {
        if (data != null)
            data.forEach(
                    (key, author) -> {
                        if (author != null && progress.containsKey(key)) authors.put(key, author);
                    });
    }

    void credit(String key, UUID player) {
        authors.put(key, player);
        savedAuthors = null;
        cachedScore = null;
    }

    void removeCredit(String key) {
        if (authors.remove(key) != null) savedAuthors = null;
        cachedScore = null;
    }

    // One tally per progress change, shared by every member refresh and menu poll.
    record Score(int total, Map<UUID, Integer> members, int former, int unknown) {
        int count(UUID member) {
            return members.getOrDefault(member, 0);
        }
    }

    private Score cachedScore;
    private ServerAdvancementManager scoredAgainst;

    Score score(ServerAdvancementManager advancements) {
        if (cachedScore != null && scoredAgainst == advancements) return cachedScore;
        int total = 0, former = 0, unknown = 0;
        var counts = new HashMap<UUID, Integer>();
        for (String key : progress.keySet()) {
            var holder = advancements.get(net.minecraft.resources.Identifier.parse(key));
            if (holder == null
                    || !AdvancementSync.isSynced(holder)
                    || !AdvancementSync.isDone(this, holder)) continue;
            total++;
            UUID author = authors.get(key);
            if (author == null) unknown++;
            else if (!isMember(author)) former++;
            else counts.merge(author, 1, Integer::sum);
        }
        scoredAgainst = advancements;
        cachedScore = new Score(total, Map.copyOf(counts), former, unknown);
        return cachedScore;
    }

    Data snapshot() {
        if (savedAuthors == null) savedAuthors = Map.copyOf(authors);
        if (savedProgress == null) savedProgress = Map.copyOf(progress);
        return new Data(
                id,
                name,
                leader,
                List.copyOf(members),
                savedProgress,
                milestone,
                crest.encode(),
                savedAuthors);
    }

    // A team may lose criteria and cross the same threshold again, even after a restart.
    private int milestone;
    private Crest crest;

    public Crest crest() {
        return crest;
    }

    void setCrest(Crest crest) {
        this.crest = crest;
    }

    public static int milestoneAt(int count) {
        return count < 100 ? 0 : count < 250 ? 100 : Math.min(1250, count / 250 * 250);
    }

    boolean advanceMilestone(int value) {
        if (value <= milestone) return false;
        milestone = value;
        return true;
    }

    private final UUID id;
    private String name;
    private UUID leader;

    /** Members in join order: the first one is the oldest. */
    private final List<UUID> members;

    /** Advancement id -> obtained criteria. */
    private final Map<String, Set<String>> progress = new HashMap<>();

    public Team(
            UUID id,
            String name,
            UUID leader,
            List<UUID> members,
            Map<String, Set<String>> progress) {
        this.id = id;
        this.crest = Crest.initial(id);
        this.name = name;
        this.leader = leader;
        this.members = new ArrayList<>(members);
        progress.forEach((adv, criteria) -> this.progress.put(adv, Set.copyOf(criteria)));
    }

    public static Team create(String name, UUID founder) {
        return new Team(UUID.randomUUID(), name, founder, List.of(founder), Map.of());
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    void rename(String name) {
        this.name = name;
    }

    public UUID leader() {
        return leader;
    }

    void setLeader(UUID leader) {
        this.leader = leader;
    }

    public List<UUID> members() {
        return List.copyOf(members);
    }

    public boolean isMember(UUID player) {
        return members.contains(player);
    }

    public boolean isFull() {
        return members.size() >= MAX_MEMBERS;
    }

    void addMember(UUID player) {
        cachedScore = null;
        if (!members.contains(player)) {
            members.add(player);
        }
    }

    void removeMember(UUID player) {
        cachedScore = null;
        members.remove(player);
        if (player.equals(leader) && !members.isEmpty()) {
            leader = members.getFirst();
        }
    }

    public Map<String, Set<String>> progress() {
        return java.util.Collections.unmodifiableMap(progress);
    }

    /**
     * @return true if the criterion was not obtained by the team before.
     */
    public boolean grant(String advancement, String criterion) {
        Set<String> previous = criteria(advancement);
        if (previous.contains(criterion)) return false;
        var next = new LinkedHashSet<>(previous);
        next.add(criterion);
        progress.put(advancement, Set.copyOf(next));
        cachedScore = null;
        savedProgress = null;
        return true;
    }

    /**
     * @return true if the team had the criterion.
     */
    public boolean revoke(String advancement, String criterion) {
        Set<String> criteria = progress.get(advancement);
        if (criteria == null || !criteria.contains(criterion)) {
            return false;
        }
        cachedScore = null;
        savedProgress = null;
        if (criteria.size() == 1) {
            progress.remove(advancement);
        } else {
            var next = new LinkedHashSet<>(criteria);
            next.remove(criterion);
            progress.put(advancement, Set.copyOf(next));
        }
        return true;
    }

    public Set<String> criteria(String advancement) {
        return progress.getOrDefault(advancement, Set.of());
    }

    void replaceProgress(Map<String, Set<String>> newProgress) {
        cachedScore = null;
        savedProgress = null;
        authors.clear();
        savedAuthors = null;
        progress.clear();
        newProgress.forEach(
                (adv, criteria) -> {
                    if (!criteria.isEmpty()) {
                        progress.put(adv, Set.copyOf(criteria));
                    }
                });
    }
}

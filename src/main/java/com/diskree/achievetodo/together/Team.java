package com.diskree.achievetodo.together;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A team and its shared advancement progress.
 * The team's progress is the source of truth; members' advancements mirror it.
 */
public final class Team {
	public static final int MAX_MEMBERS = 4;

	public static final Codec<Team> CODEC = RecordCodecBuilder.create(i -> i.group(
		UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(t -> t.id),
		Codec.STRING.fieldOf("name").forGetter(t -> t.name),
		UUIDUtil.STRING_CODEC.fieldOf("leader").forGetter(t -> t.leader),
		UUIDUtil.STRING_CODEC.listOf().fieldOf("members").forGetter(t -> List.copyOf(t.members)),
		Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf())
			.optionalFieldOf("progress", Map.of())
			.forGetter(Team::progressForCodec)
	).apply(i, Team::new));

	private final UUID id;
	private String name;
	private UUID leader;
	/** Members in join order: the first one is the oldest. */
	private final List<UUID> members;
	/** Advancement id -> obtained criteria. */
	private final Map<String, Set<String>> progress = new HashMap<>();

	public Team(UUID id, String name, UUID leader, List<UUID> members, Map<String, List<String>> progress) {
		this.id = id;
		this.name = name;
		this.leader = leader;
		this.members = new ArrayList<>(members);
		progress.forEach((adv, criteria) -> this.progress.put(adv, new LinkedHashSet<>(criteria)));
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
		if (!members.contains(player)) {
			members.add(player);
		}
	}

	void removeMember(UUID player) {
		members.remove(player);
		if (player.equals(leader) && !members.isEmpty()) {
			leader = members.getFirst();
		}
	}

	public Map<String, Set<String>> progress() {
		return progress;
	}

	/** @return true if the criterion was not obtained by the team before. */
	public boolean grant(String advancement, String criterion) {
		return progress.computeIfAbsent(advancement, k -> new LinkedHashSet<>()).add(criterion);
	}

	/** @return true if the team had the criterion. */
	public boolean revoke(String advancement, String criterion) {
		Set<String> criteria = progress.get(advancement);
		if (criteria == null || !criteria.remove(criterion)) {
			return false;
		}
		if (criteria.isEmpty()) {
			progress.remove(advancement);
		}
		return true;
	}

	public Set<String> criteria(String advancement) {
		return progress.getOrDefault(advancement, Set.of());
	}

	void replaceProgress(Map<String, Set<String>> newProgress) {
		progress.clear();
		newProgress.forEach((adv, criteria) -> {
			if (!criteria.isEmpty()) {
				progress.put(adv, new LinkedHashSet<>(criteria));
			}
		});
	}

	private Map<String, List<String>> progressForCodec() {
		Map<String, List<String>> out = new HashMap<>();
		progress.forEach((adv, criteria) -> out.put(adv, List.copyOf(criteria)));
		return out;
	}
}

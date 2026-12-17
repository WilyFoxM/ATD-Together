package com.diskree.achievetodo.together;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * All teams of the world, persisted as JSON in {@code <world>/zhbh/teams.json}.
 * Our own file instead of vanilla SavedData: no datafixer involved and admins can read it.
 */
public final class TeamStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private record Snapshot(List<Team> teams, List<UUID> pendingReset, Map<UUID, Long> cooldowns) {
		static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(i -> i.group(
			Team.CODEC.listOf().optionalFieldOf("teams", List.of()).forGetter(Snapshot::teams),
			UUIDUtil.STRING_CODEC.listOf().optionalFieldOf("pending_reset", List.of()).forGetter(Snapshot::pendingReset),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("cooldowns", Map.of()).forGetter(Snapshot::cooldowns)
		).apply(i, Snapshot::new));
	}

	private final Path file;
	private final Map<UUID, Team> teams = new LinkedHashMap<>();
	private final Map<UUID, Team> teamByPlayer = new HashMap<>();
	/** Players removed from a team while offline: their advancements are reset on next join. */
	private final Set<UUID> pendingReset = new HashSet<>();
	private boolean dirty;
    final Map<UUID, Long> cooldowns = new HashMap<>();

	private TeamStore(Path file) {
		this.file = file;
	}

	public static TeamStore load(Path dir) {
		TeamStore store = new TeamStore(dir.resolve("teams.json"));
		if (Files.isRegularFile(store.file)) {
			try (Reader reader = Files.newBufferedReader(store.file, StandardCharsets.UTF_8)) {
				JsonElement json = JsonParser.parseReader(reader);
				Snapshot snapshot = Snapshot.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
				snapshot.teams().forEach(store::put);
                store.cooldowns.putAll(snapshot.cooldowns());
				store.pendingReset.addAll(snapshot.pendingReset());
			} catch (Exception e) {
				throw new IllegalStateException("Failed to read " + store.file + ", refusing to start with lost teams", e);
			}
		}
		Together.LOGGER.info("Loaded {} teams", store.teams.size());
		return store;
	}

	public void saveIfDirty() {
		if (dirty) {
			save();
		}
	}

	public void save() {
		Snapshot snapshot = new Snapshot(List.copyOf(teams.values()), List.copyOf(pendingReset), cooldowns);
		JsonElement json = Snapshot.CODEC.encodeStart(JsonOps.INSTANCE, snapshot).getOrThrow();
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
				GSON.toJson(json, writer);
			}
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			dirty = false;
		} catch (IOException e) {
			Together.LOGGER.error("Failed to save teams to {}", file, e);
		}
	}

	public void markDirty() {
		dirty = true;
	}

	public Collection<Team> all() {
		return teams.values();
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
		team.members().forEach(member -> teamByPlayer.put(member, team));
		markDirty();
	}

	void remove(Team team) {
		teams.remove(team.id());
		team.members().forEach(teamByPlayer::remove);
		markDirty();
	}

	void index(UUID player, @Nullable Team team) {
		if (team == null) {
			teamByPlayer.remove(player);
		} else {
			teamByPlayer.put(player, team);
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

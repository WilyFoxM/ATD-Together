package com.diskree.achievetodo.server;

import com.diskree.achievetodo.ability.DimensionType;
import com.diskree.achievetodo.ability.DimensionalBlockBox;
import com.diskree.achievetodo.ability.LandmarkType;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Server thread only. A structure can intersect chunks far from its start. */
final class LandmarkIndex {
    private record Entry(LandmarkType type, DimensionalBlockBox bounds) {}

    private final Map<LandmarkType, Set<DimensionalBlockBox>> byType =
            new EnumMap<>(LandmarkType.class);
    private final Long2ObjectOpenHashMap<List<Entry>> cells = new Long2ObjectOpenHashMap<>();
    private final List<Entry> large = new ArrayList<>();

    Set<DimensionalBlockBox> snapshot(LandmarkType type) {
        return Set.copyOf(byType.getOrDefault(type, Set.of()));
    }

    boolean update(LandmarkType type, DimensionalBlockBox bounds, boolean load) {
        if (load) {
            if (!byType.computeIfAbsent(type, k -> new HashSet<>()).add(bounds)) return false;
        } else {
            var set = byType.get(type);
            if (set == null || !set.remove(bounds)) return false;
            if (set.isEmpty()) byType.remove(type);
        }
        var entry = new Entry(type, bounds);
        var box = bounds.blockBox();
        if (oversized(box)) {
            if (load) large.add(entry);
            else large.remove(entry);
            return true;
        }
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                long key = ChunkPos.pack(x, z);
                if (load) cells.computeIfAbsent(key, k -> new ArrayList<>()).add(entry);
                else {
                    var list = cells.get(key);
                    list.remove(entry);
                    if (list.isEmpty()) cells.remove(key);
                }
            }
        }
        return true;
    }

    // Bound the indexing and query cost for unusually large custom structures or targets.
    private static boolean oversized(BoundingBox box) {
        return (box.maxX() >> 4) - (box.minX() >> 4) >= 32
                || (box.maxZ() >> 4) - (box.minZ() >> 4) >= 32;
    }

    LandmarkType find(
            DimensionType dimension,
            BoundingBox target,
            UUID player,
            Map<LandmarkType, Set<UUID>> locks) {
        if (oversized(target)) {
            for (var lock : locks.entrySet()) {
                if (!lock.getValue().contains(player)) continue;
                for (var bounds : byType.getOrDefault(lock.getKey(), Set.of())) {
                    if (bounds.dimensionType() == dimension && bounds.blockBox().intersects(target))
                        return lock.getKey();
                }
            }
            return null;
        }
        for (int x = target.minX() >> 4; x <= target.maxX() >> 4; x++) {
            for (int z = target.minZ() >> 4; z <= target.maxZ() >> 4; z++) {
                var entries = cells.get(ChunkPos.pack(x, z));
                if (entries == null) continue;
                var match = match(entries, dimension, target, player, locks);
                if (match != null) return match;
            }
        }
        return match(large, dimension, target, player, locks);
    }

    private static LandmarkType match(
            List<Entry> entries,
            DimensionType dimension,
            BoundingBox target,
            UUID player,
            Map<LandmarkType, Set<UUID>> locks) {
        for (var entry : entries) {
            if (entry.bounds.dimensionType() == dimension
                    && entry.bounds.blockBox().intersects(target)
                    && locks.getOrDefault(entry.type, Set.of()).contains(player)) return entry.type;
        }
        return null;
    }

    void clear() {
        byType.clear();
        cells.clear();
        large.clear();
    }
}

package com.diskree.achievetodo.together;

import java.util.*;

final class EventStandings {
    record Entry(UUID id, String name, boolean solo, int count, long order) {
        String label() {
            return solo ? name : "[" + name + "]";
        }
    }

    private final Map<UUID, Entry> entries = new HashMap<>();
    private final NavigableSet<Entry> ranked =
            new TreeSet<>(
                    Comparator.comparingInt(Entry::count)
                            .reversed()
                            .thenComparingLong(Entry::order)
                            .thenComparing(Entry::id));
    private long sequence;

    Entry first() {
        return ranked.isEmpty() ? null : ranked.first();
    }

    List<Entry> snapshot() {
        return List.copyOf(ranked);
    }

    void restore(List<Entry> saved) {
        if (saved == null) return;
        for (Entry entry : saved) {
            entries.put(entry.id(), entry);
            ranked.add(entry);
            sequence = Math.max(sequence, entry.order());
        }
    }

    boolean remove(UUID id) {
        var old = entries.remove(id);
        return old != null && ranked.remove(old);
    }

    boolean update(UUID id, String name, boolean solo, int count) {
        if (count <= 0) return remove(id);
        var old = entries.get(id);
        if (old != null && old.count() == count && old.name().equals(name) && old.solo() == solo)
            return false;
        long order = old != null && old.count() == count ? old.order() : ++sequence;
        remove(id);
        var entry = new Entry(id, name, solo, count, order);
        entries.put(id, entry);
        ranked.add(entry);
        return true;
    }
}

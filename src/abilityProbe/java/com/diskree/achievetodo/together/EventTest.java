package com.diskree.achievetodo.together;

import java.nio.file.Files;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.UUID;

/** Standalone checks with no Minecraft process or network dependency. */
public final class EventTest {
    public static void main(String[] args) throws Exception {
        var file = Files.createTempFile("event-test-", ".properties");
        try {
            assert EventSchedule.load(file) == null;
            Files.writeString(file, "start=2026-12-18 00:12\nend=2026-12-20 00:12\n");
            var schedule = EventSchedule.load(file);
            long start = Instant.parse("2026-12-17T21:12:00Z").getEpochSecond();
            assert schedule.start() == start;
            assert schedule.end() == start + 172800;
            assert schedule.remaining(start - 1) == 1;
            assert schedule.remaining(start + 86400) == .5f;
            assert schedule.remaining(schedule.end()) == 0;
            assert schedule.clock(start - 5).equals("Старт 00:05");
            assert schedule.clock(start).equals("2д 0ч 0м");
            assert schedule.clock(schedule.end() - 1).equals("00:01");
            assert schedule.clock(schedule.end()).equals("Финиш");
            Files.writeString(file, "start=2026-02-31 00:12\nend=2026-12-20 00:12\n");
            try {
                EventSchedule.load(file);
                throw new AssertionError("Invalid date accepted");
            } catch (DateTimeParseException expected) {
            }
        } finally {
            Files.deleteIfExists(file);
        }
        var scores = new EventStandings();
        UUID team = UUID.randomUUID(), solo = UUID.randomUUID();
        scores.update(team, "Foxes", false, 0);
        assert scores.first() == null;
        scores.update(team, "Foxes", false, 10);
        scores.update(solo, "Alex", true, 10);
        scores.update(team, "Owls", false, 10);
        assert scores.first().label().equals("[Owls]");
        var restored = new EventStandings();
        restored.restore(scores.snapshot());
        assert restored.first().id().equals(team);
        restored.update(solo, "Alex", true, 11);
        restored.update(team, "Owls", false, 11);
        assert restored.first().label().equals("Alex");
        restored.update(solo, "Alex", true, 9);
        assert restored.first().id().equals(team);
        restored.remove(team);
        assert restored.first().id().equals(solo);
        System.out.println(
                "PASS Moscow schedule, countdown, ties, rename, restart, solo and removal");
    }
}

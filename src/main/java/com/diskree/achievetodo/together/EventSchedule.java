package com.diskree.achievetodo.together;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Properties;

public record EventSchedule(long start, long end) {
    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT);

    static EventSchedule load(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(
                    file,
                    "# Moscow time, yyyy-MM-dd HH:mm. Leave both blank to disable.\nstart=\nend=\n");
        }
        var config = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            config.load(reader);
        }
        String from = config.getProperty("start", "").trim();
        String to = config.getProperty("end", "").trim();
        if (from.isEmpty() && to.isEmpty()) return null;
        return new EventSchedule(epoch(from), epoch(to));
    }

    private static long epoch(String date) {
        return LocalDateTime.parse(date, FORMAT).atZone(ZoneId.of("Europe/Moscow")).toEpochSecond();
    }

    public EventSchedule {
        if (end <= start) throw new IllegalArgumentException("Event end must be after start");
    }

    boolean active(long now) {
        return start <= now && now < end;
    }

    long protectedSeconds(long now) {
        return active(now) ? Math.max(0, Math.min(end, start + 4 * 3600) - now) : 0;
    }

    float remaining(long now) {
        return (float) Math.clamp((double) (end - now) / (end - start), 0.0, 1.0);
    }

    public String clock(long now) {
        if (now >= end) return "Финиш";
        long seconds = (now < start ? start : end) - now;
        String prefix = now < start ? "Старт " : "";
        if (seconds < 3600)
            return prefix + String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
        long minutes = (seconds + 59) / 60;
        long days = minutes / 1440;
        return prefix
                + (days > 0 ? days + "д " : "")
                + (minutes / 60 % 24)
                + "ч "
                + (minutes % 60)
                + "м";
    }
}

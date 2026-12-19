package com.diskree.achievetodo.together;

import java.util.Objects;
import java.util.UUID;

/** The live bar follows every overtake. Only stable changes reach chat. */
final class LeaderAnnouncements {
    private UUID announced, candidate;
    private long since, allowedAt;

    void reset(UUID id, long now) {
        announced = candidate = id;
        since = now;
        allowedAt = now + 10;
    }

    boolean update(UUID id, long now, boolean reminder) {
        if (!Objects.equals(id, candidate)) {
            candidate = id;
            since = now;
        }
        if (reminder) allowedAt = Math.max(allowedAt, now + 15);
        if (id == null || id.equals(announced) || now - since < 10 || now < allowedAt) return false;
        announced = id;
        allowedAt = now + 60;
        return true;
    }
}

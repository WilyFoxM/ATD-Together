package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.*;
import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;

final class AngelWatch {
    private static final Map<BlockPos, AngelWatch> watches = new HashMap<>();
    private static final AttachmentType<Boolean> SEEN =
            AttachmentRegistry.<Boolean>builder()
                    .persistent(Codec.BOOL)
                    .copyOnDeath()
                    .buildAndRegister(AchieveToDoMod.getIdentifier("angel_awakened"));
    private final BlockPos altar;
    private final int rotation;
    private final Set<ServerPlayer> viewers = new HashSet<>();
    private long start = -1, lastNear = -1, broken = -1, ritual = -1;
    private boolean changed;

    private AngelWatch(BlockPos altar, int rotation) {
        this.altar = altar;
        this.rotation = rotation;
    }

    static void init() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> watches.clear());
    }

    // V74 eyes are 99 blocks up, 18/19 behind and 2/3 either side of the altar.
    private static AngelWatch find(BlockPos altar, Set<BlockPos> eyes) {
        int yaw = orientation(altar, eyes);
        return yaw < 0 ? null : new AngelWatch(altar, yaw);
    }

    static int orientation(BlockPos altar, Set<BlockPos> eyes) {
        for (var eye : eyes) {
            if (eye.getY() - altar.getY() != 99) continue;
            int x = altar.getX() - eye.getX(), z = altar.getZ() - eye.getZ();
            int lateral = Math.min(Math.abs(x), Math.abs(z));
            if ((lateral != 2 && lateral != 3)
                    || Math.max(Math.abs(x), Math.abs(z)) != 16 + lateral) continue;
            return Math.abs(x) > Math.abs(z) ? (x > 0 ? 1 : 3) : (z > 0 ? 0 : 2);
        }
        return -1;
    }

    static void tick(ServerLevel level, Set<BlockPos> altars, Set<BlockPos> eyes) {
        long now = level.getGameTime();
        for (var a : altars) watches.computeIfAbsent(a, key -> find(key, eyes));
        watches.values().removeIf(w -> w.update(level, now, altars.contains(w.altar)));
    }

    private boolean update(ServerLevel level, long now, boolean loaded) {
        boolean occupied =
                loaded
                        && level.players().stream()
                                .anyMatch(
                                        p ->
                                                !p.isSpectator()
                                                        && p.isAlive()
                                                        && altar.closerToCenterThan(
                                                                p.position(), 64));
        if (occupied) {
            lastNear = now;
            if (start < 0) {
                start = now;
                changed = true;
            }
        } else if (start >= 0 && now - lastNear >= 3600) {
            start = -1;
            changed = true;
        }
        if (broken >= 0 && now - broken >= AngelCue.BREAK) broken = -1;
        viewers.removeIf(
                p -> {
                    if (!level.players().contains(p)) return true;
                    if (loaded && altar.closerToCenterThan(p.position(), AngelCue.RADIUS))
                        return false;
                    ServerPlayNetworking.send(
                            p, new AngelCue(altar, rotation, AngelCue.REMOVE, -1, -1, false));
                    return true;
                });
        if (loaded)
            for (var p : level.players()) {
                if (!altar.closerToCenterThan(p.position(), AngelCue.RADIUS)
                        || !ServerPlayNetworking.canSend(p, AngelCue.ID)) continue;
                boolean joined = viewers.add(p);
                boolean first =
                        start >= 0
                                && altar.closerToCenterThan(p.position(), 64)
                                && !p.isSpectator()
                                && !p.getAttachedOrElse(SEEN, false);
                if (!joined && !changed && !first) continue;
                if (first) p.setAttached(SEEN, true);
                ServerPlayNetworking.send(
                        p,
                        new AngelCue(
                                altar,
                                rotation,
                                start < 0 ? AngelCue.SLEEP : (int) Math.min(now - start, 100000000),
                                broken < 0 ? -1 : (int) (now - broken),
                                ritual < 0 || now - ritual >= ShrineCue.RITUAL
                                        ? -1
                                        : (int) (now - ritual),
                                first));
            }
        changed = false;
        return !loaded && start < 0 && broken < 0;
    }

    static void react(ServerLevel level, BlockPos pos, boolean wrath) {
        var watch =
                watches.values().stream()
                        .filter(w -> wrath ? w.altar.distSqr(pos) < 160 * 160 : w.altar.equals(pos))
                        .min(Comparator.comparingDouble(w -> w.altar.distSqr(pos)))
                        .orElse(null);
        if (watch == null) return;
        long now = level.getGameTime();
        if (watch.start < 0) watch.start = Math.max(0, now - 240);
        watch.lastNear = now;
        if (wrath) watch.broken = now;
        else watch.ritual = now;
        watch.changed = true;
        watch.update(level, now, true);
    }
}

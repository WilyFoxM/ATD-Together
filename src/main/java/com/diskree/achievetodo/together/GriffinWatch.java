package com.diskree.achievetodo.together;

import com.diskree.achievetodo.networking.s2c.GriffinCue;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

final class GriffinWatch {
    private static final Map<BlockPos, GriffinWatch> active = new HashMap<>();
    private final long start;
    private long lastNear;
    private final int rotation;
    private final Set<ServerPlayer> viewers = new HashSet<>();

    private GriffinWatch(long now, int rotation) {
        start = now;
        lastNear = now;
        this.rotation = rotation;
    }

    static void clear() {
        active.clear();
    }

    // NaGaRaT's two dark wall blocks are unique to the eyes. Also works for existing saves.
    static int orientation(ServerLevel level, BlockPos post) {
        if (!level.isLoaded(post) || !level.getBlockState(post).is(GriffinShrine.star)) return -1;
        int yaw = 0;
        for (var turn :
                List.of(
                        Rotation.NONE,
                        Rotation.COUNTERCLOCKWISE_90,
                        Rotation.CLOCKWISE_180,
                        Rotation.CLOCKWISE_90)) {
            var left = post.offset(new BlockPos(-4, 51, -6).rotate(turn));
            var right = post.offset(new BlockPos(4, 51, -6).rotate(turn));
            if (level.isLoaded(left)
                    && level.isLoaded(right)
                    && level.getBlockState(left).is(GriffinShrine.eye)
                    && level.getBlockState(right).is(GriffinShrine.eye)) return yaw;
            yaw++;
        }
        return -1;
    }

    static void tick(ServerLevel level, Set<BlockPos> posts) {
        long now = level.getGameTime();
        for (var post : posts) {
            boolean near =
                    level.players().stream()
                            .anyMatch(
                                    p ->
                                            !p.isSpectator()
                                                    && p.isAlive()
                                                    && post.closerToCenterThan(p.position(), 45));
            if (!near) continue;
            var watch = active.get(post);
            if (watch == null) {
                int yaw = orientation(level, post);
                if (yaw < 0) continue;
                watch = new GriffinWatch(now, yaw);
                active.put(post, watch);
            }
            watch.lastNear = now;
        }
        active.entrySet()
                .removeIf(
                        entry -> {
                            var post = entry.getKey();
                            var w = entry.getValue();
                            boolean asleep = now - w.lastNear >= 3600;
                            boolean visible =
                                    !asleep
                                            && posts.contains(post)
                                            && level.getBlockState(post).is(GriffinShrine.star);
                            w.viewers.removeIf(
                                    p -> {
                                        if (!level.players().contains(p)) return true;
                                        if (visible
                                                && post.closerToCenterThan(
                                                        p.position(), GriffinCue.RADIUS))
                                            return false;
                                        if (ServerPlayNetworking.canSend(p, GriffinCue.ID))
                                            ServerPlayNetworking.send(
                                                    p,
                                                    new GriffinCue(
                                                            post, w.rotation, GriffinCue.REMOVE));
                                        return true;
                                    });
                            if (visible)
                                for (var player : level.players()) {
                                    if (post.closerToCenterThan(
                                                    player.position(), GriffinCue.RADIUS)
                                            && !w.viewers.contains(player)
                                            && ServerPlayNetworking.canSend(
                                                    player, GriffinCue.ID)) {
                                        w.viewers.add(player);
                                        ServerPlayNetworking.send(
                                                player,
                                                new GriffinCue(
                                                        post, w.rotation, (int) (now - w.start)));
                                    }
                                }
                            return asleep;
                        });
    }

    static int preview(ServerPlayer player, Set<BlockPos> posts, int mode) {
        if (player.level().dimension() != Level.OVERWORLD
                || !ServerPlayNetworking.canSend(player, GriffinCue.ID)) {
            player.sendOverlayMessage(
                    Palette.text("Для просмотра нужен клиент с поддержкой Грифона и Верхний мир."));
            return 0;
        }
        var post =
                posts.stream()
                        .filter(p -> p.closerToCenterThan(player.position(), GriffinCue.RADIUS))
                        .min(Comparator.comparingDouble(p -> p.distSqr(player.blockPosition())))
                        .orElse(null);
        int yaw = post == null ? -1 : orientation(player.level(), post);
        if (yaw < 0) {
            player.sendOverlayMessage(Palette.text("Подойдите к загруженной статуе Грифона."));
            return 0;
        }
        ServerPlayNetworking.send(player, new GriffinCue(post, yaw, mode));
        return 1;
    }
}

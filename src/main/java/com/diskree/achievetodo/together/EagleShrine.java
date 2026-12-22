package com.diskree.achievetodo.together;

import com.diskree.achievetodo.networking.s2c.EagleArea;
import com.diskree.achievetodo.networking.s2c.GustCue;
import com.diskree.achievetodo.networking.s2c.WindCue;
import java.util.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class EagleShrine {
    private static final Map<ServerPlayer, BlockPos> listeners = new WeakHashMap<>();
    private static final Set<BlockPos> posts = new HashSet<>();
    private static final Map<BlockPos, Long> cooldowns = new HashMap<>();
    private static final Map<UUID, Long> gustCooldowns = new HashMap<>();
    // Temporary test destination. Never persist it in an event world.
    private static BlockPos testTarget;

    private record Call(ServerPlayer player, ShrineSearch search, long deadline) {}

    private static final Map<BlockPos, Call> calls = new LinkedHashMap<>();
    private static final Map<BlockPos, Long> awake = new HashMap<>();

    static void clear() {
        listeners.clear();
        calls.clear();
        awake.clear();
        posts.clear();
        gustCooldowns.clear();
        cooldowns.clear();
        testTarget = null;
    }

    static void track(BlockPos pos) {
        posts.add(pos);
    }

    static void unload(ChunkPos chunk) {
        posts.removeIf(p -> ChunkPos.containing(p).equals(chunk));
    }

    static void discover(ServerPlayer p) {
        BlockPos nearest = null;
        double distance = 104 * 104;
        if (p.level().dimension() == Level.OVERWORLD) {
            for (var post : posts) {
                double d = post.distToCenterSqr(p.position());
                if (d < distance && p.level().getBlockState(post).is(AngelBlocks.wind)) {
                    nearest = post;
                    distance = d;
                }
            }
        }
        if (!Objects.equals(listeners.get(p), nearest)
                && ServerPlayNetworking.canSend(p, EagleArea.ID)) {
            if (nearest == null) listeners.remove(p);
            else listeners.put(p, nearest);
            ServerPlayNetworking.send(
                    p, new EagleArea(nearest == null ? BlockPos.ZERO : nearest, nearest != null));
        }
        if (nearest != null && distance < 44 * 44 && !p.isSpectator() && p.isAlive()) {
            var level = p.level();
            long now = level.getGameTime();
            if (awake.put(nearest, now + 1200) == null
                    && !calls.containsKey(nearest)
                    && cooldowns.getOrDefault(nearest, 0L) <= now) {
                int yaw = rotation(level, nearest);
                if (yaw >= 0) broadcast(level, new WindCue(nearest, yaw, WindCue.NONE, true));
            }
        }
        if (distance < 26 * 26 && !p.isSpectator()) AngelShrine.award(p, "eagle");
    }

    static int target(CommandSourceStack source, boolean clear) {
        if (source.getLevel().dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Выберите точку в Верхнем мире."));
            return 0;
        }
        var pos = BlockPos.containing(source.getPosition());
        if (!clear && !source.getLevel().getWorldBorder().isWithinBounds(pos)) return 0;
        testTarget = clear ? null : pos;
        source.sendSuccess(
                () ->
                        Palette.accent(
                                clear
                                        ? "Тестовая цель снята."
                                        : "Тестовая цель Орла установлена до перезапуска."),
                false);
        return 1;
    }

    static int rotation(ServerLevel level, BlockPos post) {
        Direction[] back = {Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.EAST};
        for (int i = 0; i < 4; i++) {
            var guide = post.below().relative(back[i]);
            if (level.isLoaded(guide) && level.getBlockState(guide).is(AngelBlocks.guide)) return i;
        }
        return -1;
    }

    private static float bearing(ServerLevel level, BlockPos post, BlockPos target) {
        if (target == null || !level.getWorldBorder().isWithinBounds(target)) return WindCue.NONE;
        int dx = target.getX() - post.getX(), dz = target.getZ() - post.getZ();
        return Math.hypot(dx, dz) < 1 ? WindCue.NONE : (float) Math.atan2(dz, dx);
    }

    static void repel(ServerPlayer p, BlockPos impact) {
        var level = p.level();
        long now = level.getGameTime();
        if (gustCooldowns.getOrDefault(p.getUUID(), 0L) > now) return;
        gustCooldowns.values().removeIf(until -> until <= now);
        gustCooldowns.put(p.getUUID(), now + 100);
        Vec3 center = Vec3.atCenterOf(impact);
        var cue = new GustCue(impact);
        for (var viewer : level.players())
            if (impact.closerToCenterThan(viewer.position(), 64)
                    && ServerPlayNetworking.canSend(viewer, GustCue.ID))
                ServerPlayNetworking.send(viewer, cue);
        level.playSound(
                null,
                impact,
                SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.BLOCKS,
                1.15f,
                .72f);
        level.playSound(null, impact, SoundEvents.PHANTOM_SWOOP, SoundSource.BLOCKS, .58f, 1.45f);
        level.sendParticles(
                ParticleTypes.SMALL_GUST, center.x, center.y, center.z, 12, .54, .54, .54, .09);
        p.sendOverlayMessage(Palette.accent("Встречный ветер · Орёл охраняет святыню"));
        if (p.isCreative() || p.isPassenger() || p.isFallFlying()) return;
        Vec3 away = p.position().subtract(center).multiply(1, 0, 1).normalize();
        p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false, true));
        p.push(away.x * .62, .32, away.z * .62);
        p.syncVelocity = true;
    }

    static void use(ServerPlayer p, BlockPos post) {
        var level = p.level();
        if (!p.isAlive() || !post.closerToCenterThan(p.position(), 7)) return;
        int rotation = rotation(level, post);
        if (rotation < 0) return;
        track(post);
        AngelShrine.award(p, "eagle");
        long now = level.getGameTime();
        cooldowns.values().removeIf(until -> until <= now);
        if (cooldowns.containsKey(post)) return;
        if (calls.containsKey(post)) return;
        if (testTarget != null) {
            finish(level, p, post, testTarget);
            return;
        }
        var search = new ShrineSearch(level, post, ShrinePlacement.Kind.GRIFFIN);
        calls.put(post, new Call(p, search, now + 600));
        if (search.result() == null) p.sendOverlayMessage(Palette.text("Орёл ищет след Грифона…"));
    }

    static void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (now % 20 == 0) awake.values().removeIf(until -> until <= now);
        if (calls.isEmpty()) return;
        var post = calls.keySet().iterator().next();
        var call = calls.get(post);
        var p = call.player;
        if (p.isRemoved()
                || !p.isAlive()
                || p.isSpectator()
                || p.level() != level
                || !post.closerToCenterThan(p.position(), 14)
                || !level.isLoaded(post)
                || !level.getBlockState(post).is(AngelBlocks.wind)) {
            calls.remove(post);
            return;
        }
        BlockPos target = null;
        try {
            if (now < call.deadline) {
                if (!call.search.advance(level)) return;
                target = call.search.result();
            }
        } catch (RuntimeException e) {
            Together.LOGGER.error("Griffin search failed", e);
        }
        calls.remove(post);
        finish(
                level,
                p,
                post,
                target != null && GriffinShrine.valid(level, target) ? target : null);
    }

    private static void finish(ServerLevel level, ServerPlayer p, BlockPos post, BlockPos target) {
        int yaw = rotation(level, post);
        if (yaw < 0) return;
        float angle = bearing(level, post, target);
        cooldowns.put(post, level.getGameTime() + WindCue.DURATION);
        if (angle == WindCue.NONE) {
            p.sendOverlayMessage(Palette.text("Ветер не нашёл следов Грифона."));
            return;
        }
        broadcast(level, new WindCue(post, yaw, angle, false));
        AngelShrine.award(p, "wind");
    }

    private static void broadcast(ServerLevel level, WindCue cue) {
        for (var viewer : level.players())
            if (cue.post().closerToCenterThan(viewer.position(), 112)
                    && ServerPlayNetworking.canSend(viewer, WindCue.ID))
                ServerPlayNetworking.send(viewer, cue);
    }

    static int preview(ServerPlayer p, boolean awakening) {
        if (p.level().dimension() != Level.OVERWORLD
                || !ServerPlayNetworking.canSend(p, WindCue.ID)) return 0;
        var post =
                posts.stream()
                        .filter(a -> a.closerToCenterThan(p.position(), 112))
                        .min(Comparator.comparingDouble(a -> a.distToCenterSqr(p.position())))
                        .orElse(null);
        if (post == null) {
            p.sendOverlayMessage(Palette.text("Подойдите к статуе Орла."));
            return 0;
        }
        int rotation = rotation(p.level(), post);
        if (rotation < 0) return 0;
        float angle =
                bearing(
                        p.level(),
                        post,
                        testTarget != null ? testTarget : GriffinShrine.nearest(p.level(), post));
        if (angle == WindCue.NONE) {
            var look = p.getLookAngle();
            angle = (float) Math.atan2(look.z, look.x);
        }
        ServerPlayNetworking.send(
                p, new WindCue(post, rotation, awakening ? WindCue.NONE : angle, awakening));
        return 1;
    }
}

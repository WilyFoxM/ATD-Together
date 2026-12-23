package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.c2s.StarConfirm;
import com.diskree.achievetodo.networking.s2c.*;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;

final class GuidingStar {
    private GuidingStar() {}

    private static final int DURATION = 1800;

    private record Light(BlockPos target, int remaining, List<BlockPos> paid) {
        static final Codec<Light> CODEC =
                RecordCodecBuilder.create(
                        i ->
                                i.group(
                                                BlockPos.CODEC
                                                        .fieldOf("altar")
                                                        .forGetter(Light::target),
                                                Codec.INT
                                                        .fieldOf("seconds")
                                                        .forGetter(Light::remaining),
                                                BlockPos.CODEC
                                                        .listOf()
                                                        .fieldOf("posts")
                                                        .forGetter(Light::paid))
                                        .apply(i, Light::new));
    }

    private static final AttachmentType<Map<UUID, Light>> LIGHTS =
            AttachmentRegistry.<Map<UUID, Light>>builder()
                    .persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Light.CODEC))
                    .buildAndRegister(AchieveToDoMod.getIdentifier("guiding_stars"));

    private record Offer(BlockPos post, UUID owner, long token, long expires, boolean free) {}

    private record Job(ServerPlayer actor, Offer offer, ShrineSearch search) {}

    private static long sequence;
    private static final Map<ServerPlayer, Offer> menus = new WeakHashMap<>();
    private static final Map<BlockPos, Long> cooldowns = new HashMap<>();
    private static final Set<ServerPlayer> showing = Collections.newSetFromMap(new WeakHashMap<>());
    private static final SequencedMap<UUID, Job> pending = new LinkedHashMap<>();

    static void clear() {
        menus.clear();
        cooldowns.clear();
        showing.clear();
        pending.clear();
    }

    static void register() {
        ShrineSearch.init();
        ServerPlayNetworking.registerGlobalReceiver(
                StarConfirm.ID,
                (packet, ctx) -> {
                    var p = ctx.player();
                    p.level().getServer().execute(() -> confirm(p, packet.token()));
                });
    }

    private static UUID owner(ServerPlayer p) {
        var team = Together.teams().teamOf(p.getUUID());
        return team == null ? p.getUUID() : team.id();
    }

    private static boolean present(ServerPlayer p, ServerLevel level, BlockPos post) {
        return p.level() == level
                && p.isAlive()
                && !p.isSpectator()
                && level.getServer().getPlayerList().getPlayer(p.getUUID()) == p
                && post.closerToCenterThan(p.position(), 7)
                && level.isLoaded(post)
                && level.getWorldBorder().isWithinBounds(post)
                && level.getBlockState(post).is(GriffinShrine.star);
    }

    private static void notice(ServerPlayer p, String text) {
        p.sendOverlayMessage(Palette.text(text));
    }

    private static Map<UUID, Light> lights(ServerLevel level) {
        return level.getAttachedOrElse(LIGHTS, Map.of());
    }

    private static boolean paid(ServerLevel level, UUID id, BlockPos post) {
        var light = lights(level).get(id);
        return light != null && light.paid.contains(post);
    }

    static void open(ServerPlayer p, BlockPos post) {
        var level = p.level();
        if (!present(p, level, post)) return;
        if (GuardianWrath.active(p)) {
            GuardianWrath.warn(p);
            return;
        }
        if (!ServerPlayNetworking.canSend(p, StarOffer.ID)
                || !ServerPlayNetworking.canSend(p, StarGuide.ID)
                || !ServerPlayNetworking.canSend(p, StarFlight.ID)) {
            notice(p, "Обновите клиент ATD Together.");
            return;
        }
        UUID id = owner(p);
        if (pending.containsKey(id)) {
            notice(p, "Грифон уже ищет святыню.");
            return;
        }
        if (cooldowns.getOrDefault(post, 0L) > level.getGameTime()) {
            notice(p, "Ритуал ещё идёт.");
            return;
        }
        int rotation = GriffinWatch.orientation(level, post);
        if (rotation < 0) {
            notice(p, "Дождитесь загрузки статуи.");
            return;
        }
        var offer =
                new Offer(post, id, ++sequence, level.getGameTime() + 1200, paid(level, id, post));
        menus.put(p, offer);
        ServerPlayNetworking.send(p, new StarOffer(post, rotation, offer.token, offer.free));
    }

    private static boolean check(ServerPlayer p, ServerLevel level, Offer o) {
        if (!present(p, level, o.post)
                || !owner(p).equals(o.owner)
                || level.getGameTime() >= o.expires) {
            notice(p, "Откройте алтарь Грифона заново.");
            return false;
        }
        if (GuardianWrath.active(p)) {
            GuardianWrath.warn(p);
            return false;
        }
        if (cooldowns.getOrDefault(o.post, 0L) > level.getGameTime()
                || paid(level, o.owner, o.post) != o.free) {
            notice(p, "Ритуал уже проведён.");
            return false;
        }
        if (!o.free && !StarGifts.available(p.getInventory())) {
            notice(p, "Для ритуала не хватает подношений.");
            return false;
        }
        return true;
    }

    private static void confirm(ServerPlayer p, long token) {
        var o = menus.get(p);
        if (o == null || o.token != token) return;
        menus.remove(p);
        var level = p.level().getServer().overworld();
        if (!check(p, level, o) || pending.containsKey(o.owner)) return;
        var search = new ShrineSearch(level, o.post, ShrinePlacement.Kind.ANGEL);
        pending.put(o.owner, new Job(p, o, search));
        if (search.result() == null) notice(p, "Грифон ищет святыню…");
    }

    static void tick(ServerLevel level) {
        if (!pending.isEmpty()) {
            var job = pending.firstEntry().getValue();
            var o = job.offer;
            var p = job.actor;
            try {
                if (!check(p, level, o)) {
                    pending.remove(o.owner);
                    return;
                }
                if (!job.search.advance(level)) {
                    if (pending.size() > 1) pending.putLast(o.owner, job);
                    return;
                }
            } catch (RuntimeException e) {
                Together.LOGGER.error("Angel search failed", e);
                pending.remove(o.owner);
                notice(p, "Поиск прерван. Дары остались у вас.");
                return;
            }
            pending.remove(o.owner);
            finish(level, p, o, job.search.result());
        }
    }

    private static int direction(double dx, double dz) {
        return Math.floorMod((int) Math.round(Math.atan2(dz, dx) * 16 / Math.PI), 32);
    }

    private static void finish(ServerLevel level, ServerPlayer p, Offer o, BlockPos target) {
        if (target == null || !ShrineSearch.valid(level, target)) {
            notice(p, "Ангел не найден. Дары остались у вас.");
            return;
        }
        if (target.closerToCenterThan(p.position(), 28)) {
            notice(p, "Ангел уже рядом. Дары остались у вас.");
            return;
        }
        int rotation = GriffinWatch.orientation(level, o.post);
        if (rotation < 0) {
            notice(p, "Грифон недоступен. Дары остались у вас.");
            return;
        }
        var updated = new HashMap<>(lights(level));
        var previous = updated.get(o.owner);
        var posts = new ArrayList<BlockPos>();
        if (previous != null) posts.addAll(previous.paid);
        if (!o.free) posts.add(o.post);
        var light = new Light(target, DURATION, List.copyOf(posts));
        updated.put(o.owner, light);
        // Only this server tick commits a confirmed, single-use offer. No work is deferred between
        // checks and deduction.
        if (!check(p, level, o) || (!o.free && !StarGifts.consume(p.getInventory()))) return;
        level.setAttached(LIGHTS, Map.copyOf(updated));
        cooldowns.put(o.post, level.getGameTime() + 320);
        AngelShrine.award(p, "griffin");
        AngelShrine.award(p, "guiding_star");
        var flight =
                new StarFlight(
                        o.post,
                        rotation,
                        direction(target.getX() - o.post.getX(), target.getZ() - o.post.getZ()));
        for (var viewer : level.getServer().getPlayerList().getPlayers()) {
            if (viewer.level() == level
                    && o.post.closerToCenterThan(viewer.position(), GriffinCue.RADIUS)
                    && ServerPlayNetworking.canSend(viewer, StarFlight.ID))
                ServerPlayNetworking.send(viewer, flight);
            if (owner(viewer).equals(o.owner)) send(viewer, light);
        }
    }

    private static void send(ServerPlayer p, Light light) {
        if (!ServerPlayNetworking.canSend(p, StarGuide.ID)) return;
        if (light == null
                || light.remaining <= 0
                || p.level().dimension() != Level.OVERWORLD
                || GuardianWrath.active(p)
                || p.isSpectator()
                || !p.isAlive()) {
            if (showing.remove(p)) ServerPlayNetworking.send(p, new StarGuide(0, 0, 0));
            return;
        }
        var d = net.minecraft.world.phys.Vec3.atCenterOf(light.target).subtract(p.position());
        double distance = Math.hypot(d.x, d.z);
        int band = distance < 150 ? 3 : distance < 500 ? 2 : distance < 2000 ? 1 : 0;
        ServerPlayNetworking.send(p, new StarGuide(direction(d.x, d.z), band, light.remaining));
        showing.add(p);
    }

    static void second(ServerLevel level) {
        long now = level.getGameTime();
        cooldowns.values().removeIf(until -> until <= now);
        menus.values().removeIf(o -> now >= o.expires);
        var lights = lights(level);
        if (lights.isEmpty() && showing.isEmpty()) return;
        var players = level.getServer().getPlayerList().getPlayers();
        var groups = new HashMap<UUID, List<ServerPlayer>>();
        for (var player : players)
            groups.computeIfAbsent(owner(player), id -> new ArrayList<>()).add(player);
        Map<UUID, Light> next = null;
        for (var group : groups.entrySet()) {
            var light = lights.get(group.getKey());
            if (light != null && light.remaining > 0) {
                var target = light.target;
                boolean done =
                        !ShrineSearch.valid(level, target)
                                || group.getValue().stream()
                                        .anyMatch(
                                                p ->
                                                        p.level() == level
                                                                && p.isAlive()
                                                                && !p.isSpectator()
                                                                && target.closerToCenterThan(
                                                                        p.position(), 28)
                                                                && level.isLoaded(target));
                light = new Light(target, done ? 0 : light.remaining - 1, light.paid);
                if (next == null) next = new HashMap<>(lights);
                next.put(group.getKey(), light);
            }
            for (var member : group.getValue()) send(member, light);
        }
        if (next != null) level.setAttached(LIGHTS, Map.copyOf(next));
    }
}

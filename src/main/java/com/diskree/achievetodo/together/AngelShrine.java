package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.ShrineCue;
import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import com.mojang.serialization.Codec;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

final class AngelShrine {
    private AngelShrine() {}

    private static final Set<BlockPos> altars = new HashSet<>(), eyes = new HashSet<>();
    private static final List<Flash> flashes = new ArrayList<>();
    private static final Map<BlockPos, Long> rituals = new HashMap<>();
    private static long announceAfter;
    private static Holder<MobEffect> curse;
    private static AttachmentType<Integer> seconds;
    private static AttachmentType<Long> blessing;

    static void register() {
        AngelBlocks.register();
        GriffinShrine.register();
        GuidingStar.register();
        GuardianWrath.register();
        AngelWatch.init();
        ShrineSpawns.init();
        curse =
                Registry.registerForHolder(
                        BuiltInRegistries.MOB_EFFECT,
                        AchieveToDoMod.getIdentifier("desecration"),
                        new MobEffect(MobEffectCategory.HARMFUL, 0xb52658) {});
        seconds =
                AttachmentRegistry.<Integer>builder()
                        .persistent(Codec.INT)
                        .copyOnDeath()
                        .buildAndRegister(AchieveToDoMod.getIdentifier("desecration_seconds"));
        blessing =
                AttachmentRegistry.<Long>builder()
                        .persistent(Codec.LONG)
                        .copyOnDeath()
                        .buildAndRegister(AchieveToDoMod.getIdentifier("angel_blessing"));
        ServerChunkEvents.CHUNK_LOAD.register(
                (level, chunk, generated) -> {
                    if (level.dimension() == Level.OVERWORLD) scan(level, chunk);
                });
        ServerChunkEvents.CHUNK_UNLOAD.register(
                (level, chunk) -> {
                    if (level.dimension() != Level.OVERWORLD) return;
                    var key = chunk.getPos();
                    EagleShrine.unload(key);
                    GriffinShrine.unload(key);
                    altars.removeIf(pos -> ChunkPos.containing(pos).equals(key));
                    eyes.removeIf(pos -> ChunkPos.containing(pos).equals(key));
                });
        ServerLifecycleEvents.SERVER_STOPPED.register(
                server -> {
                    EagleShrine.clear();
                    ShrineSpawns.clear();
                    GriffinShrine.clear();
                    GuidingStar.clear();
                    altars.clear();
                    eyes.clear();
                    rituals.clear();
                    flashes.clear();
                    announceAfter = 0;
                    ShrinePlacement.clear();
                });
        ServerTickEvents.END_SERVER_TICK.register(
                server -> {
                    ShrinePlacement.tick();
                    var level = server.overworld();
                    GuidingStar.tick(level);
                    EagleShrine.tick(level);
                    long now = level.getGameTime();
                    flashes.removeIf(f -> f.tick(level, now));
                    rituals.entrySet().removeIf(e -> now - e.getValue() >= ShrineCue.RITUAL);
                    if (server.getTickCount() % 10 == 0) {
                        ShrineSpawns.recover(level, eyes);
                        AngelWatch.tick(level, altars, eyes);
                        GriffinShrine.tick(level);
                    }
                    if (server.getTickCount() % 20 == 0) {
                        for (var p : server.getPlayerList().getPlayers()) pulse(p);
                        GuidingStar.second(level);
                        for (var a : altars)
                            level.sendParticles(
                                    ParticleTypes.END_ROD,
                                    a.getX() + .5,
                                    a.getY() + 1.3,
                                    a.getZ() + .5,
                                    3,
                                    .28,
                                    .18,
                                    .28,
                                    .012);
                    }
                });
        PlayerBlockBreakEvents.BEFORE.register(
                (level, player, pos, state, entity) -> {
                    if (GriffinShrine.blocks.contains(state.getBlock())) {
                        if (player instanceof ServerPlayer p
                                && level.dimension() == Level.OVERWORLD
                                && p.isAlive()
                                && !p.isSpectator()
                                && GuardianWrath.trigger(p, pos.immutable())) {
                            p.level().levelEvent(2001, pos, Block.getId(state));
                            flash(
                                    p.level(),
                                    pos.immutable(),
                                    Blocks.AIR.defaultBlockState(),
                                    com.diskree.achievetodo.networking.s2c.WrathCue.REPAIR);
                        }
                        return false;
                    }
                    if (AngelBlocks.eagle.contains(state.getBlock())) {
                        if (player instanceof ServerPlayer p
                                && level.dimension() == Level.OVERWORLD
                                && !p.isSpectator()
                                && p.isAlive()) EagleShrine.repel(p, pos.immutable());
                        return false;
                    }
                    if (!AngelBlocks.stones.contains(state.getBlock())) return true;
                    if (player instanceof ServerPlayer p
                            && level.dimension() == Level.OVERWORLD
                            && !player.isSpectator()) {
                        if (!cursed(p)) desecrate(p, pos.immutable(), state);
                    }
                    return false;
                });
        UseBlockCallback.EVENT.register(
                (player, level, hand, hit) -> {
                    var pos = hit.getBlockPos();
                    if (level.dimension() == Level.OVERWORLD
                            && !player.isSpectator()
                            && level.getBlockState(pos).is(GriffinShrine.star)) {
                        if (player instanceof ServerPlayer p
                                && hand == net.minecraft.world.InteractionHand.MAIN_HAND)
                            GuidingStar.open(p, pos.immutable());
                        return InteractionResult.SUCCESS;
                    }
                    if (level.dimension() == Level.OVERWORLD
                            && !player.isSpectator()
                            && level.getBlockState(pos).is(AngelBlocks.wind)) {
                        if (player instanceof ServerPlayer p
                                && hand == net.minecraft.world.InteractionHand.MAIN_HAND)
                            EagleShrine.use(p, pos.immutable());
                        return InteractionResult.SUCCESS;
                    }
                    if (level.dimension() != Level.OVERWORLD
                            || !level.getBlockState(pos).is(AngelBlocks.altar)
                            || player.isSpectator()) return InteractionResult.PASS;
                    if (player instanceof ServerPlayer p) {
                        track(p.level(), pos, level.getBlockState(pos));
                        award(p, "angel");
                        if (cursed(p))
                            p.sendOverlayMessage(
                                    Palette.text("Осквернение святыни · алтарь закрыт"));
                        else {
                            var life = LifeSteal.life(p.getUUID());
                            boolean used =
                                    life != null
                                            && Objects.equals(
                                                    p.getAttached(blessing), life.start());
                            ServerPlayNetworking.send(
                                    p,
                                    new TogetherHudPayload(
                                            "altar",
                                            "",
                                            "",
                                            Component.empty(),
                                            used ? 1 : 0,
                                            life == null ? 0 : life.hearts()));
                        }
                    }
                    return InteractionResult.SUCCESS;
                });
    }

    static void track(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(GriffinShrine.star)) {
            GriffinShrine.track(level, pos.immutable());
            ShrineSpawns.marker(pos, ShrinePlacement.Kind.GRIFFIN);
        }
        if (state.is(AngelBlocks.wind)) {
            EagleShrine.track(pos.immutable());
            ShrineSpawns.marker(pos, ShrinePlacement.Kind.EAGLE);
        }
        if (state.is(AngelBlocks.altar)) {
            altars.add(pos.immutable());
            ShrineSpawns.marker(pos, ShrinePlacement.Kind.ANGEL);
            ShrineSearch.remember(level, pos);
        }
        if (state.is(AngelBlocks.eye)) eyes.add(pos.immutable());
    }

    private static void scan(ServerLevel level, LevelChunk chunk) {
        ShrineSpawns.load(level, chunk);
        var base = chunk.getPos().getWorldPosition();
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.hasOnlyAir()
                    || !section.maybeHas(
                            s ->
                                    s.is(AngelBlocks.altar)
                                            || s.is(AngelBlocks.eye)
                                            || s.is(GriffinShrine.star)
                                            || s.is(AngelBlocks.wind))) continue;
            int bottom = chunk.getSectionYFromSectionIndex(i) * 16;
            for (int y = 0; y < 16; y++)
                for (int x = 0; x < 16; x++)
                    for (int z = 0; z < 16; z++) {
                        var state = section.getBlockState(x, y, z);
                        if (state.is(AngelBlocks.altar)
                                || state.is(AngelBlocks.eye)
                                || state.is(GriffinShrine.star)
                                || state.is(AngelBlocks.wind))
                            track(
                                    level,
                                    new BlockPos(base.getX() + x, bottom + y, base.getZ() + z),
                                    state);
                    }
        }
    }

    private static BlockPos nearby(ServerPlayer p, double range) {
        if (p.level().dimension() != Level.OVERWORLD) return null;
        for (var a : altars)
            if (a.closerToCenterThan(p.position(), range)
                    && p.level().isLoaded(a)
                    && p.level().getBlockState(a).is(AngelBlocks.altar)) return a;
        return null;
    }

    static boolean cursed(ServerPlayer p) {
        return p.getAttachedOrElse(seconds, 0) > 0;
    }

    private static void pulse(ServerPlayer p) {
        int left = p.getAttachedOrElse(seconds, 0);
        if (left > 0) {
            if (left == 1) {
                p.removeAttached(seconds);
                p.removeEffect(curse);
            } else {
                p.setAttached(seconds, left - 1);
                if (!p.hasEffect(curse)) p.addEffect(new MobEffectInstance(curse, (left - 1) * 20));
            }
        }
        EagleShrine.discover(p);
        GuardianWrath.pulse(p);
        GriffinShrine.discover(p);
        if (nearby(p, 28) != null) award(p, "angel");
    }

    static void award(ServerPlayer p, String key) {
        var adv =
                p.level()
                        .getServer()
                        .getAdvancements()
                        .get(AchieveToDoMod.getIdentifier("shrines/" + key));
        if (adv != null && !p.getAdvancements().getOrStartProgress(adv).isDone())
            p.getAdvancements().award(adv, "visit");
    }

    private static void desecrate(ServerPlayer p, BlockPos pos, BlockState state) {
        var level = p.level();
        long now = level.getGameTime();
        p.setAttached(seconds, 300);
        p.addEffect(new MobEffectInstance(curse, 6000));
        award(p, "angel");
        award(p, "desecration");
        if (!p.isCreative() && p.getHealth() > 1) p.setHealth(Math.max(1, p.getHealth() - 4));
        var bolt = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (bolt != null) {
            bolt.setVisualOnly(true);
            bolt.setPos(p.position());
            level.addFreshEntity(bolt);
        }
        p.sendOverlayMessage(Palette.accent("Осквернение святыни · 05:00"));
        if (now >= announceAfter) {
            level.getServer()
                    .getPlayerList()
                    .broadcastSystemMessage(
                            Palette.accent("⚡ Кто-то осмелился осквернить святыню Ангела…"), false);
            announceAfter = now + 6000;
        }
        level.levelEvent(2001, pos, Block.getId(state));
        flash(level, pos, Blocks.AIR.defaultBlockState(), ShrineCue.REPAIR);
        AngelWatch.react(level, pos, true);
        cue(level, new ShrineCue(pos, true));
    }

    // The real block retains collision and never drops. Only nearby viewers see the fracture.
    private record Flash(BlockPos pos, BlockState display, long start, int duration) {
        boolean tick(ServerLevel level, long now) {
            long age = now - start;
            if (age < 1) return false;
            if (!level.isLoaded(pos)) return true;
            if (age == 1 || age >= duration) {
                var packet =
                        new ClientboundBlockUpdatePacket(
                                pos, age >= duration ? level.getBlockState(pos) : display);
                for (var p : level.players())
                    if (pos.closerToCenterThan(p.position(), 170)) p.connection.send(packet);
            }
            return age >= duration;
        }
    }

    private static void flash(ServerLevel level, BlockPos pos, BlockState display, int duration) {
        flashes.removeIf(f -> f.pos().equals(pos));
        flashes.add(new Flash(pos, display, level.getGameTime(), duration));
    }

    static TeamService.Result checkRitual(ServerPlayer p) {
        var pos = nearby(p, 6);
        if (pos == null) return TeamService.Result.fail("Подойдите к алтарю Ангела.");
        if (rituals.containsKey(pos))
            return TeamService.Result.fail("Дождитесь окончания ритуала.");
        return null;
    }

    static TeamService.Result bless(ServerPlayer p) {
        var pos = nearby(p, 6);
        if (pos == null || !p.isAlive() || p.isSpectator() || cursed(p))
            return TeamService.Result.fail("Алтарь недоступен.");
        if (rituals.containsKey(pos))
            return TeamService.Result.fail("Дождитесь окончания ритуала.");
        var state = LifeSteal.life(p.getUUID());
        if (state == null) return TeamService.Result.fail("Ивент не активен.");
        if (Objects.equals(p.getAttached(blessing), state.start()))
            return TeamService.Result.fail("Благословение уже получено.");
        if (!LifeSteal.restore(p))
            return TeamService.Result.fail("Восстановление доступно до 10 ♥.");
        p.setAttached(blessing, state.start());
        celebrate(p, pos, "restored");
        return TeamService.Result.ok(Palette.text("Ангел вернул вам сердце."))
                .announced(List.of(p.getUUID()));
    }

    static void revived(ServerPlayer p) {
        var a = nearby(p, 6);
        if (a != null) celebrate(p, a, "revival");
    }

    private static void celebrate(ServerPlayer p, BlockPos pos, String key) {
        award(p, "angel");
        award(p, key);
        display(p, pos);
    }

    static TeamService.Result preview(ServerPlayer p) {
        var pos = nearby(p, 6);
        if (!p.isCreative() || pos == null || cursed(p) || rituals.containsKey(pos))
            return TeamService.Result.fail("Ритуал недоступен.");
        display(p, pos);
        return TeamService.Result.ok(Palette.text("Ритуал начался."))
                .announced(List.of(p.getUUID()));
    }

    private static void display(ServerPlayer p, BlockPos pos) {
        if (rituals.putIfAbsent(pos, p.level().getGameTime()) != null) return;
        AngelWatch.react(p.level(), pos, false);
        cue(p.level(), new ShrineCue(pos, false));
    }

    private static void cue(ServerLevel level, ShrineCue cue) {
        for (var viewer : level.players())
            if (cue.pos().closerToCenterThan(viewer.position(), 160)
                    && ServerPlayNetworking.canSend(viewer, ShrineCue.ID))
                ServerPlayNetworking.send(viewer, cue);
    }
}

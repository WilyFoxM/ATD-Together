package com.diskree.achievetodo.together;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.*;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.*;
import net.minecraft.world.level.Level;

final class GuardianWrath {
    private GuardianWrath() {}

    private static AttachmentType<Integer> seconds;
    private static Holder<MobEffect> wrath;

    static void register() {
        wrath =
                Registry.registerForHolder(
                        BuiltInRegistries.MOB_EFFECT,
                        AchieveToDoMod.getIdentifier("guardian_wrath"),
                        new MobEffect(MobEffectCategory.HARMFUL, 0xcb2639) {});
        seconds =
                AttachmentRegistry.<Integer>builder()
                        .persistent(Codec.INT)
                        .copyOnDeath()
                        .buildAndRegister(AchieveToDoMod.getIdentifier("guardian_wrath_seconds"));
    }

    static boolean active(ServerPlayer p) {
        return p.getAttachedOrElse(seconds, 0) > 0;
    }

    static void warn(ServerPlayer p) {
        int left = p.getAttachedOrElse(seconds, 0);
        p.sendOverlayMessage(
                Palette.accent("Гнев стража · %02d:%02d".formatted(left / 60, left % 60)));
    }

    private static void apply(ServerPlayer p, int ticks) {
        ensure(p, wrath, ticks, 0, true);
        ensure(p, MobEffects.WEAKNESS, ticks, 1, false);
        ensure(p, MobEffects.SLOWNESS, ticks, 0, false);
    }

    private static void ensure(
            ServerPlayer p, Holder<MobEffect> effect, int ticks, int strength, boolean icon) {
        var current = p.getEffect(effect);
        if (current == null
                || current.getAmplifier() < strength
                || (!current.isInfiniteDuration() && current.getDuration() < ticks - 20))
            p.addEffect(new MobEffectInstance(effect, ticks, strength, false, false, icon));
    }

    static void pulse(ServerPlayer p) {
        int left = p.getAttachedOrElse(seconds, 0);
        if (left <= 0 || !p.isAlive()) return;
        if (left == 1) {
            p.removeAttached(seconds);
            p.removeEffect(wrath);
            return;
        }
        p.setAttached(seconds, left - 1);
        apply(p, (left - 1) * 20);
    }

    static boolean trigger(ServerPlayer p, BlockPos impact) {
        if (active(p)) return false;
        p.setAttached(seconds, 120);
        apply(p, 2400);
        warn(p);
        AngelShrine.award(p, "griffin");
        AngelShrine.award(p, "guardian_wrath");
        var level = p.level();
        var post = GriffinShrine.nearbyPost(level, impact, 85);
        int rotation = post == null ? -1 : GriffinWatch.orientation(level, post);
        var cue = new WrathCue(post == null ? impact : post, rotation, impact, p.getId());
        for (var viewer : level.players())
            if (impact.closerToCenterThan(viewer.position(), GriffinCue.RADIUS)
                    && ServerPlayNetworking.canSend(viewer, WrathCue.ID))
                ServerPlayNetworking.send(viewer, cue);
        return true;
    }

    static int preview(ServerPlayer p) {
        var level = p.level();
        var post =
                level.dimension() == Level.OVERWORLD
                        ? GriffinShrine.nearbyPost(level, p.blockPosition(), GriffinCue.RADIUS)
                        : null;
        int yaw = post == null ? -1 : GriffinWatch.orientation(level, post);
        if (yaw < 0 || !ServerPlayNetworking.canSend(p, WrathCue.ID)) {
            p.sendOverlayMessage(Palette.text("Подойдите к загруженной статуе Грифона."));
            return 0;
        }
        ServerPlayNetworking.send(p, new WrathCue(post, yaw, post, -1));
        return 1;
    }
}

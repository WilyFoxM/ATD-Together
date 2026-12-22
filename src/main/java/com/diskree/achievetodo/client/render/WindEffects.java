package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.EagleArea;
import com.diskree.achievetodo.networking.s2c.GustCue;
import com.diskree.achievetodo.networking.s2c.WindCue;
import com.mojang.math.Axis;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

final class WindEffects {
    private static final List<WindEffects> active = new ArrayList<>();
    private final ClientLevel world;
    private final WindCue cue;
    private final Vec3 center;
    private final ShrineEffects.Ambience sound;
    private final boolean legacy;
    private int ticks;

    private WindEffects(ClientLevel level, WindCue cue) {
        world = level;
        this.cue = cue;
        center = Vec3.atCenterOf(cue.post());
        // Previously generated eagles have lower eyes and a shorter wingspan.
        var oldEye =
                cue.post()
                        .offset(
                                new BlockPos(1, 9, -3)
                                        .rotate(
                                                switch (cue.rotation()) {
                                                    case 1 -> Rotation.COUNTERCLOCKWISE_90;
                                                    case 2 -> Rotation.CLOCKWISE_180;
                                                    case 3 -> Rotation.CLOCKWISE_90;
                                                    default -> Rotation.NONE;
                                                }));
        legacy =
                AchieveToDoMod.getIdentifier("eagle_eye")
                        .equals(
                                BuiltInRegistries.BLOCK.getKey(
                                        level.getBlockState(oldEye).getBlock()));
        sound =
                cue.awakening()
                        ? new ShrineEffects.Ambience("eagle_awakening", center, .43f, true)
                        : new ShrineEffects.Ambience("wind", center, .83f);
    }

    private boolean stop() {
        Minecraft.getInstance().getSoundManager().stop(sound);
        return true;
    }

    private static final List<Gust> gusts = new ArrayList<>();

    private static final class Gust {
        final ClientLevel world;
        final Vec3 center;
        int age;

        Gust(ClientLevel world, BlockPos impact) {
            this.world = world;
            center = Vec3.atCenterOf(impact);
        }
    }

    private static ClientLevel musicWorld;
    private static Vec3 eagle;

    static double distance(ClientLevel level, Vec3 listener) {
        return musicWorld == level && eagle != null
                ? eagle.distanceTo(listener)
                : Double.POSITIVE_INFINITY;
    }

    static boolean sounding() {
        return !active.isEmpty() || !gusts.isEmpty();
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                EagleArea.ID,
                (cue, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            musicWorld = ctx.client().level;
                                            eagle =
                                                    cue.present()
                                                            ? Vec3.atCenterOf(cue.post())
                                                            : null;
                                        }));
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> {
                    if (musicWorld != mc.level) {
                        musicWorld = null;
                        eagle = null;
                    }
                });
        ClientPlayNetworking.registerGlobalReceiver(
                GustCue.ID,
                (cue, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var level = ctx.client().level;
                                            if (level == null) return;
                                            if (gusts.size() >= 6) gusts.removeFirst();
                                            gusts.add(new Gust(level, cue.impact()));
                                        }));
        ClientTickEvents.END_CLIENT_TICK.register(
                mc ->
                        gusts.removeIf(
                                g ->
                                        mc.level != g.world
                                                || (!mc.isPaused()
                                                        && ++g.age >= GustCue.DURATION)));
        ClientPlayNetworking.registerGlobalReceiver(
                WindCue.ID,
                (cue, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            if (ctx.client().level == null) return;
                                            active.removeIf(
                                                    e ->
                                                            e.cue.post().equals(cue.post())
                                                                    && e.stop());
                                            if (active.size() >= 4) active.removeFirst().stop();
                                            var scene = new WindEffects(ctx.client().level, cue);
                                            active.add(scene);
                                            scene.sound.playIfPresent();
                                        }));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> {
                    musicWorld = null;
                    eagle = null;
                    active.forEach(WindEffects::stop);
                    active.clear();
                    gusts.clear();
                });
        ClientTickEvents.END_CLIENT_TICK.register(
                mc ->
                        active.removeIf(
                                e ->
                                        (mc.level != e.world
                                                        || (!mc.isPaused()
                                                                && ++e.ticks >= WindCue.DURATION))
                                                && e.stop()));
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    for (var g : gusts) {
                        var state = ctx.levelState();
                        var offset = g.center.subtract(state.cameraRenderState.pos);
                        double time = g.age + state.worldPartialTicks;
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) ->
                                                new ShrineGeometry(
                                                                pose, out, offset.reverse(), time)
                                                        .gust());
                        stack.popPose();
                    }
                    for (var e : active) {
                        var state = ctx.levelState();
                        var offset = e.center.subtract(state.cameraRenderState.pos);
                        float yaw = e.cue.rotation() * (float) (Math.PI / 2);
                        var viewer = offset.reverse().yRot(-yaw);
                        double time = e.ticks + state.worldPartialTicks;
                        double angle =
                                e.cue.bearing() == WindCue.NONE
                                        ? Double.NaN
                                        : e.cue.bearing() + yaw;
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        stack.rotate(Axis.YP, yaw);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) -> {
                                            var geometry =
                                                    new ShrineGeometry(pose, out, viewer, time);
                                            if (e.cue.awakening())
                                                new EagleAwakening(geometry).draw(e.legacy);
                                            else geometry.wind(angle, e.legacy);
                                        });
                        stack.popPose();
                    }
                });
    }
}

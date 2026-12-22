package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.networking.s2c.GriffinCue;
import com.mojang.math.Axis;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

final class GriffinAwakening {
    private static final Map<BlockPos, GriffinAwakening> scenes = new HashMap<>();
    private final ClientLevel world;
    private final Vec3 center;
    private final float yaw;
    private int age = -1, preview = -1;
    private final List<ShrineEffects.Ambience> sounds = new ArrayList<>(4);

    // Align the transients rather than the starts of the stereo recordings.
    private enum Accent {
        AWAKENING(56, "griffin_awakening", .55f),
        ROAR(105, "griffin_roar", .77f),
        FORMATION(116, "star_formation", 1f),
        LAUNCH(171, "star_launch", .5f);
        final int tick;
        final String name;
        final float gain;

        Accent(int tick, String name, float gain) {
            this.tick = tick;
            this.name = name;
            this.gain = gain;
        }
    }

    private static final Accent[] ACCENTS = Accent.values();

    private void silence() {
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
        sounds.clear();
    }

    private int time() {
        return preview >= 0 ? preview : age;
    }

    private void play(int tick) {
        for (var accent : ACCENTS)
            if (tick == accent.tick) {
                var sound = new ShrineEffects.Ambience(accent.name, center, accent.gain, true);
                sounds.add(sound);
                sound.playIfPresent();
            }
    }

    private double distanceTo(Vec3 listener) {
        var d = listener.subtract(center).yRot(-yaw);
        // Measure from the footprint and full height of the monument.
        double x = d.x - Math.clamp(d.x, 0, 36),
                y = d.y - Math.clamp(d.y, 0, 61),
                z = d.z - Math.clamp(d.z, -22, 0);
        return Math.sqrt(x * x + y * y + z * z);
    }

    static double distance(ClientLevel level, Vec3 listener) {
        double nearest = StarRitual.distance(level, listener);
        for (var scene : scenes.values())
            if (scene.world == level && scene.time() >= 0)
                nearest = Math.min(nearest, scene.distanceTo(listener));
        return nearest;
    }

    static boolean sounding(ClientLevel level, Vec3 listener) {
        if (StarRitual.distance(level, listener) <= 92) return true;
        for (var scene : scenes.values())
            if (scene.world == level
                    && scene.time() >= 49
                    && scene.time() < 239
                    && scene.distanceTo(listener) <= 92) return true;
        return false;
    }

    private GriffinAwakening(ClientLevel level, GriffinCue cue) {
        world = level;
        center = Vec3.atCenterOf(cue.post());
        yaw = cue.rotation() * (float) (Math.PI / 2);
    }

    private boolean tick(boolean paused) {
        if (!paused) {
            if (time() >= 0 && time() < GriffinCue.DURATION && !StarRitual.visible(center))
                play(time());
            if (age >= 0) age++;
            if (preview >= 0 && ++preview >= GriffinCue.DURATION) preview = -1;
        }
        // A standalone preview can outlive the 12-second animation because of the recorded reverb.
        return age < 0
                && preview < 0
                && sounds.stream().noneMatch(Minecraft.getInstance().getSoundManager()::isActive);
    }

    static void interrupt(BlockPos post) {
        var s = scenes.get(post);
        if (s != null) {
            s.silence();
            s.preview = -1;
            if (s.age >= 0) s.age = Math.max(s.age, GriffinCue.DURATION);
        }
    }

    static void register() {
        GriffinJudgement.register();
        StarRitual.register();
        ClientPlayNetworking.registerGlobalReceiver(
                GriffinCue.ID,
                (cue, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var level = ctx.client().level;
                                            if (level == null) return;
                                            if (cue.age() == GriffinCue.OFFERING) {
                                                ctx.client()
                                                        .gui
                                                        .setScreen(new OfferingScreen(level, cue));
                                                return;
                                            }
                                            if (cue.age() == GriffinCue.STAR) {
                                                StarRitual.start(level, cue);
                                                return;
                                            }
                                            if (cue.age() == GriffinCue.REMOVE) {
                                                StarRitual.stop(cue.post());
                                                var old = scenes.remove(cue.post());
                                                if (old != null) old.silence();
                                                return;
                                            }
                                            var scene =
                                                    scenes.computeIfAbsent(
                                                            cue.post(),
                                                            p -> new GriffinAwakening(level, cue));
                                            if (cue.age() == GriffinCue.PREVIEW) {
                                                StarRitual.stop(cue.post());
                                                GriffinJudgement.stop(cue.post());
                                                scene.silence();
                                                scene.preview = 0;
                                            } else scene.age = cue.age();
                                        }));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> {
                    scenes.values().forEach(GriffinAwakening::silence);
                    scenes.clear();
                });
        ClientTickEvents.END_CLIENT_TICK.register(
                mc ->
                        scenes.values()
                                .removeIf(
                                        s -> {
                                            if (mc.level != s.world) {
                                                s.silence();
                                                return true;
                                            }
                                            return s.tick(mc.isPaused());
                                        }));
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    var state = ctx.levelState();
                    for (var scene : scenes.values()) {
                        if (scene.time() < 0
                                || StarRitual.visible(scene.center)
                                || GriffinJudgement.visible(scene.center)) continue;
                        var offset = scene.center.subtract(state.cameraRenderState.pos);
                        if (offset.lengthSqr() > GriffinCue.RADIUS * GriffinCue.RADIUS) continue;
                        var viewer = offset.reverse().yRot(-scene.yaw);
                        double time = scene.time() + (double) state.worldPartialTicks;
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        stack.rotate(Axis.YP, scene.yaw);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) ->
                                                new GriffinGeometry(
                                                                new ShrineGeometry(
                                                                        pose, out, viewer, time))
                                                        .draw());
                        stack.popPose();
                    }
                });
    }
}

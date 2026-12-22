package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.networking.s2c.*;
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

final class GriffinJudgement {
    private static final Map<BlockPos, GriffinJudgement> scenes = new LinkedHashMap<>();
    private final ClientLevel world;
    private final WrathCue cue;
    private final Vec3 center;
    private final float yaw;
    private final List<ShrineEffects.Ambience> sounds = new ArrayList<>(3);
    private int age;
    private Vec3 target;

    private GriffinJudgement(ClientLevel world, WrathCue cue) {
        this.world = world;
        this.cue = cue;
        center = Vec3.atCenterOf(cue.post());
        target = Vec3.atCenterOf(cue.impact());
        yaw = Math.max(0, cue.rotation()) * (float) (Math.PI / 2);
        if (cue.target() == -1) target = center.add(new Vec3(0, -1.5, 4).yRot(yaw));
    }

    static boolean sounding() {
        return !scenes.isEmpty();
    }

    static boolean visible(Vec3 center) {
        var scene = scenes.get(BlockPos.containing(center));
        return scene != null && scene.age < WrathCue.DURATION;
    }

    private void play(String name, float gain) {
        var sound = new ShrineEffects.Ambience(name, center, gain, true);
        sounds.add(sound);
        sound.playIfPresent();
    }

    private void silence() {
        var manager = Minecraft.getInstance().getSoundManager();
        sounds.forEach(manager::stop);
    }

    static void stop(BlockPos post) {
        var previous = scenes.remove(post);
        if (previous != null) previous.silence();
    }

    private boolean tick(Minecraft mc) {
        if (world != mc.level) {
            silence();
            return true;
        }
        if (mc.isPaused()) return false;
        var player = world.getEntity(cue.target());
        if (player != null && age <= 40 && player.position().distanceToSqr(center) < 144 * 144)
            target = player.position();
        if (age == 0) play("griffin_roar", .87f);
        if (age == 31) play("star_launch", .47f);
        age++;
        return age >= WrathCue.DURATION
                && sounds.stream().noneMatch(mc.getSoundManager()::isActive);
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                WrathCue.ID,
                (cue, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var level = ctx.client().level;
                                            if (level == null) return;
                                            stop(cue.post());
                                            StarRitual.stop(cue.post());
                                            GriffinAwakening.interrupt(cue.post());
                                            if (scenes.size() >= 4)
                                                stop(scenes.keySet().iterator().next());
                                            scenes.put(
                                                    cue.post(), new GriffinJudgement(level, cue));
                                        }));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, mc) -> {
                    scenes.values().forEach(GriffinJudgement::silence);
                    scenes.clear();
                });
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> scenes.values().removeIf(scene -> scene.tick(mc)));
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    var state = ctx.levelState();
                    for (var s : scenes.values()) {
                        if (s.age >= WrathCue.DURATION) continue;
                        var offset = s.center.subtract(state.cameraRenderState.pos);
                        var viewer = offset.reverse().yRot(-s.yaw);
                        var player = s.world.getEntity(s.cue.target());
                        var point =
                                s.age < 40
                                                && player != null
                                                && player.position().distanceToSqr(s.center)
                                                        < 144 * 144
                                        ? player.getPosition(state.worldPartialTicks)
                                        : s.target;
                        var target = point.subtract(s.center).yRot(-s.yaw);
                        var impact =
                                Vec3.atCenterOf(s.cue.impact()).subtract(s.center).yRot(-s.yaw);
                        double time = s.age + (double) state.worldPartialTicks;
                        boolean statue = s.cue.rotation() >= 0;
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        stack.rotate(Axis.YP, s.yaw);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) ->
                                                new GriffinGeometry(
                                                                new ShrineGeometry(
                                                                        pose, out, viewer, time))
                                                        .wrath(impact, target, statue));
                        stack.popPose();
                    }
                });
    }
}

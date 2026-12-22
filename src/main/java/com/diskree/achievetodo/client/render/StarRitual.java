package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.ShrineGeometry.*;
import static java.lang.Math.*;

import com.diskree.achievetodo.networking.s2c.*;
import com.mojang.math.Axis;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** Render the same scene for a local preview or a server-confirmed offering. */
final class StarRitual {
    private static StarRitual active;
    private static final int DURATION = 320;
    private final ClientLevel world;
    private final Vec3 center;
    private final float yaw;
    private final double bearing;
    private final List<ShrineEffects.Ambience> sounds = new ArrayList<>(3);
    private int age;

    private StarRitual(ClientLevel level, GriffinCue cue, double bearing) {
        world = level;
        center = Vec3.atCenterOf(cue.post());
        yaw = cue.rotation() * (float) (PI / 2);
        this.bearing = bearing + yaw;
    }

    static void start(ClientLevel level, GriffinCue cue) {
        start(level, cue, Double.NaN);
    }

    private static void start(ClientLevel level, GriffinCue cue, double bearing) {
        clear();
        GriffinAwakening.interrupt(cue.post());
        GriffinJudgement.stop(cue.post());
        active = new StarRitual(level, cue, bearing);
    }

    static boolean visible(Vec3 post) {
        return active != null && active.center.equals(post);
    }

    static void stop(BlockPos post) {
        if (visible(Vec3.atCenterOf(post))) clear();
    }

    private static void clear() {
        if (active == null) return;
        var manager = Minecraft.getInstance().getSoundManager();
        active.sounds.forEach(manager::stop);
        active = null;
    }

    static double distance(ClientLevel level, Vec3 listener) {
        return active != null && active.world == level
                ? listener.distanceTo(active.center)
                : Double.POSITIVE_INFINITY;
    }

    private void play(String name, float gain) {
        var track = new ShrineEffects.Ambience(name, center, gain, true);
        sounds.add(track);
        track.playIfPresent();
    }

    private void tick(Minecraft mc) {
        if (world != mc.level
                || mc.player == null
                || mc.player.position().distanceTo(center) > GriffinCue.RADIUS) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        switch (age) {
            case 0 -> play("bell", .41f);
            case 54 -> play("star_formation", 1f);
            case 197 -> play("star_launch", .57f);
        }
        if (++age >= DURATION + 30) clear();
    }

    static Vec3 orbit(int index, double t) {
        double rise = ease(t / 39), turn = TAU * index / 3 + t * .043 + t * t * .00054;
        return polar(.42 + rise * 1.85, .76 + rise * (2.45 + .28 * sin(turn * 2)), turn);
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                StarOffer.ID,
                (offer, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var mc = ctx.client();
                                            if (mc.level != null
                                                    && mc.player != null
                                                    && offer.post()
                                                            .closerToCenterThan(
                                                                    mc.player.position(), 7))
                                                mc.gui.setScreen(
                                                        new OfferingScreen(
                                                                mc.level,
                                                                new GriffinCue(
                                                                        offer.post(),
                                                                        offer.rotation(),
                                                                        GriffinCue.OFFERING),
                                                                offer));
                                        }));
        ClientPlayNetworking.registerGlobalReceiver(
                StarFlight.ID,
                (flight, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var mc = ctx.client();
                                            if (mc.level == null
                                                    || mc.player == null
                                                    || !flight.post()
                                                            .closerToCenterThan(
                                                                    mc.player.position(),
                                                                    GriffinCue.RADIUS)) return;
                                            if (mc.gui.screen() instanceof OfferingScreen)
                                                mc.gui.setScreen(null);
                                            start(
                                                    mc.level,
                                                    new GriffinCue(
                                                            flight.post(),
                                                            flight.rotation(),
                                                            GriffinCue.STAR),
                                                    flight.sector() * TAU / 32);
                                        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> {
                    if (active != null) active.tick(mc);
                });
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    var s = active;
                    if (s == null || s.age >= DURATION) return;
                    var state = ctx.levelState();
                    var offset = s.center.subtract(state.cameraRenderState.pos);
                    var viewer = offset.reverse().yRot(-s.yaw);
                    double t = s.age + (double) state.worldPartialTicks;
                    var stack = ctx.poseStack();
                    stack.pushPose();
                    stack.translate(offset.x, offset.y, offset.z);
                    stack.rotate(Axis.YP, s.yaw);
                    if (t < 76) {
                        var resolver = Minecraft.getInstance().getItemModelResolver();
                        for (int i = 0; i < 3; i++) {
                            var p = orbit(i, t);
                            var model = new ItemStackRenderState();
                            resolver.updateForTopItem(
                                    model,
                                    OfferingScreen.GIFTS[i].stack,
                                    ItemDisplayContext.FIXED,
                                    s.world,
                                    null,
                                    i);
                            stack.pushPose();
                            stack.translate(p.x, p.y, p.z);
                            stack.rotate(Axis.YP, (float) (t * .068 + i * TAU / 3));
                            stack.rotate(Axis.ZP, (float) (.17 * sin(t * .09 + i)));
                            float size =
                                    (float) ((1 - ease((t - 50) / 26)) * (.2 + 1.4 * ease(t / 16)));
                            stack.scale(size, size, size);
                            model.submit(
                                    stack,
                                    ctx.submitNodeCollector(),
                                    0xF000F0,
                                    OverlayTexture.NO_OVERLAY,
                                    0);
                            stack.popPose();
                        }
                    }
                    ctx.submitNodeCollector()
                            .submitCustomGeometry(
                                    stack,
                                    RenderTypes.debugQuads(),
                                    (pose, out) ->
                                            new GriffinGeometry(
                                                            new ShrineGeometry(
                                                                    pose, out, viewer, t))
                                                    .offering(s.bearing));
                    stack.popPose();
                });
    }
}

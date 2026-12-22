package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.AngelCue;
import com.mojang.math.Axis;
import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

final class AngelAwakening {
    private static final Map<BlockPos, AngelAwakening> statues = new HashMap<>();
    private static ClientLevel world;
    private final Vec3 center;
    private final int rotation;
    private int age = -1, wrath = -1, ritual = -1, fade = 0, caption = -1;
    private int replay = -1, testWrath = -1, testRitual = -1;
    private ShrineEffects.Ambience boom;

    private AngelAwakening(AngelCue cue) {
        center = Vec3.atCenterOf(cue.altar());
        rotation = cue.rotation();
    }

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                AngelCue.ID, (cue, ctx) -> ctx.client().execute(() -> receive(cue)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(null));
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> {
                    if (mc.level != world) reset(mc.level);
                    if (world == null || mc.isPaused() || mc.player == null) return;
                    double nearest = Double.POSITIVE_INFINITY;
                    boolean duck = false;
                    var listener = mc.player.position();
                    for (var a : statues.values()) {
                        a.tick();
                        var delta = listener.subtract(a.center);
                        // Follow the full height of the monument, including its wings.
                        double dy = delta.y - Math.clamp(delta.y, 0, 130);
                        double distance =
                                Math.sqrt(delta.x * delta.x + delta.z * delta.z + dy * dy);
                        nearest = Math.min(nearest, distance);
                        if (distance <= 92 && a.visible()) {
                            int time = a.time();
                            duck |=
                                    (time >= 21 && time < 103)
                                            || a.ritual >= 0
                                            || a.testRitual >= 0
                                            || (a.wrath >= 0 && a.wrath < 170)
                                            || (a.testWrath >= 0 && a.testWrath < 170);
                        }
                    }
                    ShrineMusic.update(
                            mc,
                            nearest,
                            GriffinAwakening.distance(world, listener),
                            WindEffects.distance(world, listener),
                            duck
                                    || WindEffects.sounding()
                                    || GriffinJudgement.sounding()
                                    || GriffinAwakening.sounding(world, listener));
                });
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    for (var a : statues.values()) {
                        if (!a.visible()) continue;
                        var state = ctx.levelState();
                        var offset = a.center.subtract(state.cameraRenderState.pos);
                        float yaw = a.rotation * (float) (Math.PI / 2);
                        var viewer = offset.reverse().yRot(-yaw);
                        double dt = state.worldPartialTicks;
                        double time = a.time() + dt;
                        double opacity =
                                a.age < 0 && a.replay < 0
                                        ? Math.clamp((a.fade - dt) / 60, 0, 1)
                                        : 1;
                        double wrath =
                                a.testWrath >= 0
                                        ? (a.testWrath >= 140
                                                        ? AngelCue.BREAK - 240 + a.testWrath
                                                        : a.testWrath)
                                                + dt
                                        : a.replay >= 0 || a.wrath < 0 ? -1 : a.wrath + dt;
                        double ritual =
                                a.testRitual >= 0
                                        ? a.testRitual + dt
                                        : a.replay >= 0 || a.ritual < 0 ? -1 : a.ritual + dt;
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        stack.rotate(Axis.YP, yaw);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) ->
                                                new ShrineGeometry(pose, out, viewer, time)
                                                        .angel(opacity, wrath, ritual));
                        stack.popPose();
                    }
                });
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CROSSHAIR,
                AchieveToDoMod.getIdentifier("angel_dawn"),
                (g, delta) -> {
                    var mc = Minecraft.getInstance();
                    if (mc.player == null || mc.gui.screen() != null) return;
                    var a = nearest(mc);
                    if (a == null || !a.visible()) return;
                    double dt = delta.getGameTimeDeltaPartialTick(false), time = a.time() + dt;
                    int w = g.guiWidth(), h = g.guiHeight();
                    double near =
                            a.replay >= 0
                                    ? 1
                                    : Math.clamp(
                                            (110 - a.center.distanceTo(mc.player.position())) / 46,
                                            0,
                                            1);
                    double shade = near * Math.clamp(Math.min(time / 27, (222 - time) / 104), 0, 1);
                    if (shade > 0)
                        g.fillGradient(
                                0,
                                0,
                                w,
                                h,
                                (int) (shade * 102) << 24 | 0x101632,
                                (int) (shade * 40) << 24 | 0x301c30);
                    double impact = near * Math.max(0, 1 - Math.abs(time - 31) / 7);
                    if (impact > 0) g.fill(0, 0, w, h, (int) (impact * 56) << 24 | 0xffecad);
                    if (a.caption < 0) return;
                    double u = a.caption + dt;
                    int alpha =
                            (int) (255 * Math.clamp(Math.min((u - 46) / 25, (181 - u) / 42), 0, 1));
                    if (alpha < 5) return;
                    int y = h * 2 / 3;
                    g.centeredText(
                            mc.font,
                            "✦  С В Я Т Ы Н Я   А Н Г Е Л А  ✦",
                            w / 2,
                            y,
                            alpha << 24 | 0xffcf79);
                    g.centeredText(
                            mc.font,
                            "Он услышал твои шаги.",
                            w / 2,
                            y + 14,
                            alpha << 24 | 0xfff0d7);
                });
    }

    private static void reset(ClientLevel level) {
        ShrineMusic.clear();
        statues.values().forEach(AngelAwakening::silence);
        statues.clear();
        world = level;
    }

    private static void receive(AngelCue cue) {
        var mc = Minecraft.getInstance();
        if (world != mc.level) reset(mc.level);
        if (world == null) return;
        if (cue.age() == AngelCue.REMOVE) {
            var old = statues.remove(cue.altar());
            if (old != null) old.silence();
            return;
        }
        var a = statues.computeIfAbsent(cue.altar(), key -> new AngelAwakening(cue));
        if (cue.wrath() == 0 || cue.ritual() == 0) {
            a.replay = -1;
            a.testRitual = -1;
            a.testWrath = -1;
        }
        if (cue.age() < 0 && a.age >= 0) a.fade = 60;
        a.age = cue.age();
        a.wrath = cue.wrath();
        a.ritual = cue.ritual();
        if (cue.first()) a.caption = 0;
    }

    private static AngelAwakening nearest(Minecraft mc) {
        if (mc.player == null || statues.isEmpty()) return null;
        var pos = mc.player.position();
        return statues.values().stream()
                .min(Comparator.comparingDouble(a -> a.center.distanceToSqr(pos)))
                .orElse(null);
    }

    static int preview() {
        var mc = Minecraft.getInstance();
        var a = nearest(mc);
        if (a == null) {
            if (mc.player != null)
                mc.player.sendOverlayMessage(
                        Component.literal("Подойдите к загруженной статуе Ангела."));
            return 0;
        }
        a.silence();
        a.replay = 0;
        a.caption = 0;
        a.testWrath = -1;
        a.testRitual = -1;
        return 1;
    }

    static void react(BlockPos pos, boolean wrath) {
        var a = nearest(Minecraft.getInstance());
        if (a == null || !pos.closerToCenterThan(a.center, 160)) return;
        a.replay = 240;
        a.testWrath = wrath ? 0 : -1;
        a.testRitual = wrath ? -1 : 0;
    }

    private void silence() {
        if (boom != null) Minecraft.getInstance().getSoundManager().stop(boom);
        boom = null;
    }

    private boolean visible() {
        return age >= 0 || replay >= 0 || fade > 0;
    }

    private int time() {
        return replay >= 0 ? replay : age < 0 ? 300 : age;
    }

    private void tick() {
        if (!visible()) return;
        if (time() == 29 && boom == null) {
            boom = new ShrineEffects.Ambience("boom", center, .87f);
            boom.playIfPresent();
        }
        if (age >= 0) age++;
        if (fade > 0) fade--;
        if (caption >= 0 && ++caption >= 182) caption = -1;
        if (wrath >= 0 && ++wrath >= AngelCue.BREAK) wrath = -1;
        if (ritual >= 0 && ++ritual >= 240) ritual = -1;
        if (testWrath >= 0 && ++testWrath >= 240) testWrath = -1;
        if (testRitual >= 0 && ++testRitual >= 240) testRitual = -1;
        if (replay >= 0 && ++replay >= 500) {
            replay = -1;
            if (age < 0) fade = 60;
        }
        if (boom != null && !Minecraft.getInstance().getSoundManager().isActive(boom)) boom = null;
    }
}

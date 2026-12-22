package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.networking.s2c.ShrineCue;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.fabricmc.fabric.api.client.rendering.v1.hud.*;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.*;

final class ShrineEffects {
    private static final List<Scene> scenes = new ArrayList<>();
    private static ClientLevel world;

    static void register() {
        AngelAwakening.register();
        GriffinAwakening.register();
        WindEffects.register();
        ClientPlayNetworking.registerGlobalReceiver(
                ShrineCue.ID, (cue, ctx) -> ctx.client().execute(() -> start(cue, false)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(
                mc -> {
                    if (world != mc.level) clear();
                    if (world != null && !mc.isPaused()) scenes.removeIf(Scene::tick);
                });
        LevelRenderEvents.COLLECT_SUBMITS.register(
                ctx -> {
                    if (scenes.isEmpty()) return;
                    var state = ctx.levelState();
                    for (var s : scenes) {
                        if (s.ticks >= s.cue.duration()) continue;
                        var offset = s.center.subtract(state.cameraRenderState.pos);
                        if (offset.lengthSqr() > 180 * 180) continue;
                        double age = s.ticks + state.worldPartialTicks;
                        boolean wrath = s.cue.wrath();
                        var stack = ctx.poseStack();
                        stack.pushPose();
                        stack.translate(offset.x, offset.y, offset.z);
                        ctx.submitNodeCollector()
                                .submitCustomGeometry(
                                        stack,
                                        RenderTypes.debugQuads(),
                                        (pose, out) ->
                                                new ShrineGeometry(pose, out, offset.reverse(), age)
                                                        .draw(wrath));
                        stack.popPose();
                    }
                });
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CROSSHAIR,
                AchieveToDoMod.getIdentifier("shrine_sky"),
                (g, delta) -> {
                    var mc = Minecraft.getInstance();
                    if (scenes.isEmpty() || mc.player == null || mc.gui.screen() != null) return;
                    double darkness = 0, light = 0;
                    for (var s : scenes) {
                        double t = s.ticks + delta.getGameTimeDeltaPartialTick(false);
                        double f =
                                Math.clamp(
                                        (40 - s.center.distanceTo(mc.player.position())) / 28,
                                        0,
                                        1);
                        if (s.cue.wrath())
                            darkness =
                                    Math.max(
                                            darkness,
                                            f * Math.clamp(Math.min(t / 9, (92 - t) / 36), 0, 1));
                        else light = Math.max(light, f * Math.max(0, 1 - Math.abs(t - 183) / 10));
                    }
                    int w = g.guiWidth(), h = g.guiHeight();
                    if (darkness > 0) {
                        g.fillGradient(
                                0, 0, w, h, (int) (darkness * 148) << 24 | 0x180622, 0x00180622);
                        g.fillGradient(
                                0,
                                h * 3 / 4,
                                w,
                                h,
                                0x00630519,
                                (int) (darkness * 79) << 24 | 0x630519);
                    }
                    if (light > 0) g.fill(0, 0, w, h, (int) (light * 44) << 24 | 0xffdf96);
                });
    }

    private static void clear() {
        world = null;
        scenes.forEach(Scene::silence);
        scenes.clear();
    }

    static int preview(boolean wrath) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return 0;
        var pos =
                mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                        ? hit.getBlockPos()
                        : mc.player.blockPosition().relative(mc.player.getDirection(), 5);
        AngelAwakening.react(pos, wrath);
        start(new ShrineCue(pos, wrath), true);
        return 1;
    }

    private static void start(ShrineCue cue, boolean preview) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (level != world) {
            clear();
            world = level;
        }
        for (var it = scenes.iterator(); it.hasNext(); ) {
            var scene = it.next();
            if (preview ? scene.preview : scene.cue.pos().equals(cue.pos())) {
                scene.silence();
                it.remove();
            }
        }
        if (scenes.size() >= 4) scenes.removeFirst().silence();
        scenes.add(new Scene(cue, preview));
    }

    // Preserve the recorded stereo field. The short vanilla transients localize the source.
    static final class Ambience extends AbstractTickableSoundInstance {
        private static final float EFFECT_GAIN = 0.25f;
        private final Vec3 origin;
        private final float gain;
        private final boolean wide;

        void playIfPresent() {
            var sounds = Minecraft.getInstance().getSoundManager();
            if (sounds.getSoundEvent(getIdentifier()) != null) sounds.play(this);
        }

        Ambience(String name, Vec3 origin, float gain) {
            this(name, origin, gain, name.equals("boom"));
        }

        Ambience(String name, Vec3 origin, float gain, boolean wide) {
            super(
                    SoundEvent.createFixedRangeEvent(
                            AchieveToDoMod.getIdentifier("shrine." + name), 80),
                    SoundSource.BLOCKS,
                    RandomSource.create());
            this.origin = origin;
            this.gain = gain * EFFECT_GAIN;
            this.wide = wide;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            tick();
        }

        @Override
        public void tick() {
            double distance =
                    Minecraft.getInstance().gameRenderer.mainCamera().position().distanceTo(origin);
            double f =
                    wide
                            ? Math.clamp((160 - distance) / 96, 0, 1)
                            : Math.clamp((80 - distance) / 68, 0, 1);
            volume = (float) (gain * f * f * (3 - 2 * f));
        }
    }

    private static final class Scene {
        final ShrineCue cue;
        final boolean preview;
        final Vec3 center;
        int ticks;
        final List<Ambience> tracks = new ArrayList<>(2);

        Scene(ShrineCue cue, boolean preview) {
            this.cue = cue;
            this.preview = preview;
            center = Vec3.atCenterOf(cue.pos());
        }

        void playTrack(String name, float gain) {
            var track = new Ambience(name, center, gain);
            tracks.add(track);
            track.playIfPresent();
        }

        void silence() {
            for (var track : tracks) Minecraft.getInstance().getSoundManager().stop(track);
        }

        void sound(SoundEvent event, float volume, float pitch) {
            world.playLocalSound(
                    center.x, center.y, center.z, event, SoundSource.BLOCKS, volume, pitch, false);
        }

        boolean tick() {
            if (ticks == 0 && !cue.wrath()) playTrack("bell", .63f);
            if (cue.wrath()) {
                switch (ticks) {
                    case 0 -> {
                        playTrack("ominous", .43f);
                        sound(SoundEvents.GLASS_BREAK, .46f, .65f);
                        if (preview) sound(SoundEvents.TRIDENT_THUNDER.value(), .4f, .8f);
                    }
                    case 9 -> playTrack("horror", .66f);
                    case 17, 36 -> sound(SoundEvents.WARDEN_HEARTBEAT, .5f, .85f);
                    case ShrineCue.REPAIR -> {
                        sound(SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, 1, .65f);
                        sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.4f);
                    }
                }
            } else
                switch (ticks) {
                    case 23, 35, 47, 59 ->
                            sound(
                                    SoundEvents.AMETHYST_BLOCK_CHIME,
                                    .55f,
                                    .7f + (ticks - 23) * .02f);
                    case 64 -> sound(SoundEvents.BEACON_ACTIVATE, .55f, .8f);
                    case 85, 111, 135, 154, 168 ->
                            sound(SoundEvents.WARDEN_HEARTBEAT, .68f, .9f + (ticks - 85) * .005f);
                    case 115 -> sound(SoundEvents.ENCHANTMENT_TABLE_USE, 1.4f, .72f);
                    case 148 -> sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, .85f, 1.3f);
                    case 182 -> {
                        sound(SoundEvents.TOTEM_USE, .9f, 1.15f);
                        sound(SoundEvents.BELL_BLOCK, 1.5f, .6f);
                    }
                    case 206, 220 ->
                            sound(
                                    SoundEvents.AMETHYST_BLOCK_CHIME,
                                    .8f,
                                    ticks == 206 ? 1.1f : 1.55f);
                }
            // Keep ownership of the reverb after the visual ends so replay can stop the tail.
            ticks++;
            return ticks >= cue.duration()
                    && (ticks >= 280
                            || tracks.stream()
                                    .noneMatch(
                                            Minecraft.getInstance().getSoundManager()::isActive));
        }
    }
}

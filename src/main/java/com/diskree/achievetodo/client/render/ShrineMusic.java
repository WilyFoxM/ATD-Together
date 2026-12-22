package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.AchieveToDoMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** One stereo stream per client, shared by overlapping shrine areas. */
public final class ShrineMusic extends AbstractTickableSoundInstance {
    private static ShrineMusic current;
    private static int retry;

    enum Theme {
        ANGEL("music.angel", .45f),
        GRIFFIN("music.griffin", .32f),
        EAGLE("music.eagle", .55f);
        final String id;
        final float gain;

        Theme(String id, float gain) {
            this.id = id;
            this.gain = gain;
        }
    }

    private final Theme theme;
    private float envelope;
    private float mix = 1;
    private boolean inside, duck;

    private ShrineMusic(Theme theme) {
        super(
                SoundEvent.createFixedRangeEvent(AchieveToDoMod.getIdentifier(theme.id), 96),
                SoundSource.MUSIC,
                RandomSource.create());
        this.theme = theme;
        relative = true;
        attenuation = SoundInstance.Attenuation.NONE;
        looping = true;
        volume = .001f;
    }

    public static boolean playing() {
        return current != null && !current.isStopped();
    }

    static void clear() {
        if (current != null) {
            current.stop();
            Minecraft.getInstance().getSoundManager().stop(current);
            current = null;
        }
        retry = 0;
    }

    // Do not switch back and forth when walking along the boundary of two music zones.
    static Theme select(Theme active, double angel, double griffin, double eagle) {
        double closest = Math.min(eagle, Math.min(angel, griffin));
        if (active != null) {
            double currentDistance =
                    switch (active) {
                        case ANGEL -> angel;
                        case GRIFFIN -> griffin;
                        case EAGLE -> eagle;
                    };
            if (currentDistance <= 92 && currentDistance <= closest + 8) return active;
        }
        return closest == angel ? Theme.ANGEL : closest == griffin ? Theme.GRIFFIN : Theme.EAGLE;
    }

    static void update(Minecraft mc, double angel, double griffin, double eagle, boolean duck) {
        var sounds = mc.getSoundManager();
        if (current != null && (!playing() || !sounds.isActive(current))) clear();
        if (mc.options.getFinalSoundSourceVolume(SoundSource.MUSIC) <= 0) {
            if (current != null) clear();
            return;
        }
        var theme = select(current == null ? null : current.theme, angel, griffin, eagle);
        double distance =
                switch (theme) {
                    case ANGEL -> angel;
                    case GRIFFIN -> griffin;
                    case EAGLE -> eagle;
                };
        if (current != null && theme != current.theme) {
            current.setZone(Double.POSITIVE_INFINITY, duck);
            return;
        }
        if (current == null) {
            if (retry > 0) {
                retry--;
                return;
            }
            if (distance > 80
                    || sounds.getSoundEvent(AchieveToDoMod.getIdentifier(theme.id)) == null) return;
            var next = new ShrineMusic(theme);
            next.inside = true;
            next.duck = duck;
            if (sounds.play(next) == SoundEngine.PlayResult.NOT_STARTED) {
                retry = 100;
                return;
            }
            mc.getMusicManager().stopPlaying();
            current = next;
        }
        current.setZone(distance, duck);
    }

    private void setZone(double distance, boolean soften) {
        // Keep the stream alive across small movements at the edge.
        inside = distance <= (inside ? 92 : 80);
        duck = soften;
    }

    @Override
    public void tick() {
        envelope = Math.clamp(envelope + (inside ? 1f / 80 : -1f / 100), 0f, 1f);
        mix = duck ? Math.max(.32f, mix - .095f) : Math.min(1f, mix + .016f);
        volume = theme.gain * mix * envelope * envelope * (3 - 2 * envelope);
        if (!inside && envelope == 0) stop();
    }
}

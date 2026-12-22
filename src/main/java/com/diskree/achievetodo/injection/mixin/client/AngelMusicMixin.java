package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.ShrineMusic;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MusicManager.class)
abstract class AngelMusicMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void together$holdBackgroundMusic(CallbackInfo ci) {
        if (ShrineMusic.playing()) ci.cancel();
    }
}

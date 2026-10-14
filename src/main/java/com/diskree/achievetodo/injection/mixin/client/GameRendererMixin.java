package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.VisionOverlay;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(
        method = "tryTakeScreenshotIfNeeded",
        at = @At("HEAD"),
        cancellable = true
    )
    private void scheduleWorldIconUpdateUntilVisionAbilityUnlocked(CallbackInfo ci) {
        if (VisionOverlay.isVisible()) {
            ci.cancel();
        }
    }
}

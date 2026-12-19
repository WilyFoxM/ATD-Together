package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.TogetherHud;
import com.diskree.achievetodo.client.render.Trailer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
abstract class TrailerHudMixin {
    @Inject(method = "setOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void together$lockMessage(Component message, boolean animated, CallbackInfo ci) {
        if (TogetherHud.onLockMessage(message)) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void together$trailer(
            GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (Trailer.render(graphics)) ci.cancel();
    }
}

package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.ToastStack;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.toasts.Toast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
abstract class ToastInstanceMixin implements ToastStack.Row {
    @Shadow public abstract Toast getToast();
    @Unique private int together$y = -1;

    @Override public int together$height() { return getToast().height(); }
    @Override public void together$position(int y) { together$y = y; }

    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/toasts/Toast;yPos(I)F"))
    private float together$stackPosition(float original) {
        // The music overlay has a separate instance outside the list of corner toasts.
        return together$y < 0 ? original : together$y;
    }
}

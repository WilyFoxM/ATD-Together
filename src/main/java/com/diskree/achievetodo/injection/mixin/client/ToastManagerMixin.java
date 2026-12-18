package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.ToastStack;
import com.diskree.achievetodo.client.render.TogetherHud;
import com.diskree.achievetodo.client.render.Trailer;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastManager.class)
abstract class ToastManagerMixin {
    @Shadow @Final private List<ToastStack.Row> visibleToasts;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void together$layout(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (Trailer.filming()) {
            ci.cancel();
            return;
        }
        if (!visibleToasts.isEmpty()) {
            ToastStack.layout(
                    visibleToasts, TogetherHud.toastTop(graphics.guiWidth()), graphics.guiHeight());
        }
    }
}

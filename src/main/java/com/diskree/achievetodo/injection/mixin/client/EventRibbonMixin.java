package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.EventRibbon;
import com.diskree.achievetodo.client.render.TogetherHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BossHealthOverlay.class)
abstract class EventRibbonMixin {
    // Shift the starting row, keeping vanilla titles and subsequent boss bars in sync.
    @ModifyConstant(method = "extractRenderState", constant = @Constant(intValue = 12))
    private int together$topMargin(int original) {
        var events = ((BossOverlayAccessor) (Object) this).together$events();
        for (var event : events.values()) {
            if (EventRibbon.matches(event)) return original + TogetherHud.TOP_MARGIN;
        }
        return original;
    }

    @Inject(
            method =
                    "extractBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/BossEvent;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void together$eventRibbon(
            GuiGraphicsExtractor g, int x, int y, BossEvent event, CallbackInfo ci) {
        if (!EventRibbon.matches(event)) return;
        EventRibbon.draw(
                g,
                g.guiWidth() / 2,
                y,
                Minecraft.getInstance().font.width(event.getName()),
                event.getProgress(),
                event.getColor(),
                event.getName().getString());
        ci.cancel();
    }
}

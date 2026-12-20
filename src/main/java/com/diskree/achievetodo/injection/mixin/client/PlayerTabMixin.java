package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.TogetherTab;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabMixin {
    @Shadow private Component header;
    @Shadow private Component footer;

    @Shadow
    private List<PlayerInfo> getPlayerInfos() {
        throw new AssertionError();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void together$tab(
            GuiGraphicsExtractor g,
            int width,
            Scoreboard board,
            Objective objective,
            CallbackInfo ci) {
        if (objective == null
                && header == null
                && footer == null
                && TogetherTab.draw(g, getPlayerInfos())) ci.cancel();
    }
}

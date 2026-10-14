package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.LockedLandmarkBorderRenderer;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {

    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Inject(
        method = "prepareTranslucents",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;prepare(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lnet/minecraft/world/phys/Vec3;DD)V",
            shift = At.Shift.AFTER
        )
    )
    private void prepareLockedLandmarkBorder(CallbackInfo ci) {
        LockedLandmarkBorderRenderer.getInstance().prepare(levelRenderState.cameraRenderState.pos);
    }

    @Inject(
        method = "executeClassicTransparency",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;render(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/phys/Vec3;D)V",
            shift = At.Shift.AFTER
        )
    )
    private void renderLockedLandmarkBorder(CallbackInfo ci, @Local(argsOnly = true) RenderPass renderPass) {
        LockedLandmarkBorderRenderer.getInstance().render(renderPass);
    }

    @Inject(
        method = "executeOit",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;renderOit(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lnet/minecraft/world/phys/Vec3;DLnet/minecraft/client/renderer/oit/OitStage;Lcom/mojang/renderpearl/api/commands/RenderPass;)V",
            shift = At.Shift.AFTER
        )
    )
    private void renderLockedLandmarkBorderOit(
        CallbackInfo ci,
        @Local OitStage stage,
        @Local RenderPass renderPass
    ) {
        LockedLandmarkBorderRenderer.getInstance().renderOit(stage, renderPass);
    }
}

package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.render.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.RenderType;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Unique
    private float blackOverlayAlpha = 0.0f;

    @Unique
    private void drawBlackOverlay(@NotNull PoseStack stack) {
        MultiBufferSource.BufferSource immediate = renderBuffers.bufferSource();
        Matrix4f matrix = stack.last().pose();
        VertexConsumer vertexConsumer = immediate.getBuffer(RenderType.gui());
        int blackColor = (int) (blackOverlayAlpha * 255.0f) << 24;
        vertexConsumer.addVertex(matrix, -1.0f, -1.0f, -0.1f).setColor(blackColor);
        vertexConsumer.addVertex(matrix, 1.0f, -1.0f, -0.1f).setColor(blackColor);
        vertexConsumer.addVertex(matrix, 1.0f, 1.0f, -0.1f).setColor(blackColor);
        vertexConsumer.addVertex(matrix, -1.0f, 1.0f, -0.1f).setColor(blackColor);
        immediate.endBatch();
    }

    @Shadow
    @Final
    private RenderBuffers renderBuffers;

    @Shadow
    protected abstract void updateWorldIcon();

    @Inject(
        method = "renderItemInHand",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/Options;getCameraType()Lnet/minecraft/client/CameraType;",
            shift = At.Shift.BEFORE,
            ordinal = 1
        )
    )
    private void lockVision(
        Camera camera,
        float tickDelta,
        Matrix4f matrix4f,
        CallbackInfo ci,
        @Local @NotNull PoseStack stack
    ) {
        if (AchieveToDoClient.isAbilityLocked(AbilityType.VISION)) {
            blackOverlayAlpha = 1.0f;
            drawBlackOverlay(stack);
        } else if (blackOverlayAlpha > 0) {
            blackOverlayAlpha = Math.max(0, blackOverlayAlpha - 0.02f * tickDelta);
            if (blackOverlayAlpha == 0) {
                updateWorldIcon();
            } else {
                drawBlackOverlay(stack);
            }
        }
    }

    @Inject(
        method = "tryTakeScreenshotIfNeeded()V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/Util;getMillis()J",
            shift = At.Shift.AFTER
        ),
        cancellable = true
    )
    private void scheduleWorldIconUpdateUntilVisionAbilityUnlocked(CallbackInfo ci) {
        if (blackOverlayAlpha != 0) {
            ci.cancel();
        }
    }
}

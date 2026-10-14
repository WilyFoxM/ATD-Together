package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.injection.extension.client.CreateWorldScreenExtension;
import com.diskree.achievetodo.injection.extension.client.MovementTutorialStepHandlerExtension;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class GuiMixin {

    @Inject(
        method = "setScreen",
        at = @At("HEAD"),
        cancellable = true
    )
    public void setScreenInject(Screen screen, CallbackInfo ci) {
        Minecraft client = Minecraft.getInstance();
        if (screen instanceof AdvancementsScreen) {
            if (AchieveToDoClient.isNotReady()) {
                LocalPlayer player = client.player;
                if (player != null) {
                    player.sendOverlayMessage(AchieveToDoClient.translate("error.not_ready_yet")
                        .withStyle(ChatFormatting.RED));
                }
                ci.cancel();
            } else if (client.getTutorial().instance
                instanceof MovementTutorialStepHandlerExtension movementTutorialStepHandlerExtension
            ) {
                movementTutorialStepHandlerExtension.achievetodo$onAdvancementsOpened();
            }
        } else if (screen instanceof CreateWorldScreen createWorldScreen &&
            screen instanceof CreateWorldScreenExtension createWorldScreenExtension &&
            createWorldScreenExtension.achievetodo$isWaitingDatapack()
        ) {
            createWorldScreen.onCreate();
            createWorldScreenExtension.achievetodo$setWaitingDatapack(false);
            ci.cancel();
        }
    }
}

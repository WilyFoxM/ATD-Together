package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.CommonColors;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AdvancementToast.class)
public class AdvancementToastMixin {

    @Unique
    private static final ResourceLocation ABILITY_UNLOCKED_NOTIFICATION_BACKGROUND_TEXTURE =
        AchieveToDoMod.getIdentifier("ability_unlocked_notification_background");

    @Unique
    private static final int ABILITY_UNLOCKED_NOTIFICATION_TITLE_COLOR = CommonColors.BLACK;

    @Unique
    private static final int ABILITY_UNLOCKED_NOTIFICATION_SUBTITLE_COLOR = 0x725e3c;

    @Unique
    private @Nullable AbilityType abilityType;

    @Inject(
        method = "<init>",
        at = @At(value = "TAIL")
    )
    private void findAbility(AdvancementHolder advancement, CallbackInfo ci) {
        abilityType = AbilityType.findByAdvancement(advancement);
    }

    @ModifyArg(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V",
            ordinal = 0
        ),
        index = 1
    )
    private ResourceLocation setCustomBackgroundTextureForAbilityUnlockedNotification(ResourceLocation original) {
        return abilityType != null ? ABILITY_UNLOCKED_NOTIFICATION_BACKGROUND_TEXTURE : original;
    }

    @ModifyArg(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)I"
        ),
        index = 1
    )
    private Component setCustomTitleForAbilityUnlockedNotification(Component original) {
        return abilityType != null ? abilityType.getUnlockToastType().getToastTitle() : original;
    }

    @ModifyVariable(
        method = "render",
        at = @At(value = "STORE"),
        ordinal = 0
    )
    private int setCustomTitleColorForAbilityUnlockedNotification(int original) {
        return abilityType != null ? ABILITY_UNLOCKED_NOTIFICATION_TITLE_COLOR : original;
    }

    @ModifyArg(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I",
            ordinal = 0
        ),
        index = 4
    )
    private int setCustomSubtitleColorForAbilityUnlockedNotification(int original) {
        return abilityType != null ? ABILITY_UNLOCKED_NOTIFICATION_SUBTITLE_COLOR : original;
    }

    @ModifyConstant(
        method = "render",
        constant = @Constant(intValue = 16777215)
    )
    private int setCustomTwoLineSubtitleColorForAbilityUnlockedNotification(int original) {
        return abilityType != null ? ABILITY_UNLOCKED_NOTIFICATION_SUBTITLE_COLOR : original;
    }

    @Inject(
        method = "update",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/advancements/DisplayInfo;getType()Lnet/minecraft/advancements/AdvancementType;",
            ordinal = 0
        )
    )
    private void playAbilityUnlockedSound(ToastManager manager, long time, CallbackInfo ci) {
        if (abilityType != null) {
            manager.getMinecraft().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 0.8f, 0.2f)
            );
        }
    }
}

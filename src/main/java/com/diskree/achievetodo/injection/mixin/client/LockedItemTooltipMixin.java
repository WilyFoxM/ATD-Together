package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.render.LockedItemTooltip;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
abstract class LockedItemTooltipMixin {
    @ModifyExpressionValue(
            method = "extractTooltip",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/item/ItemStack;getTooltipImage()Ljava/util/Optional;"))
    private Optional<TooltipComponent> together$lockTooltip(
            Optional<TooltipComponent> image, @Local ItemStack stack) {
        return LockedItemTooltip.attach(stack, image);
    }
}

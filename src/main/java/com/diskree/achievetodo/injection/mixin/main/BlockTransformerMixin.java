package com.diskree.achievetodo.injection.mixin.main;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import net.minecraft.core.component.BlockTransformer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Axe stripping/scraping, hoe tilling, shovel flattening and campfire extinguishing are all block transformers now.
 */
@Mixin(BlockTransformer.class)
public class BlockTransformerMixin {

    @Inject(
        method = "transformBlock",
        at = @At("HEAD"),
        cancellable = true
    )
    public void lockTransform(@NotNull UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (AchieveToDoMod.isTargetInLockedLandmark(context) ||
            AchieveToDoMod.isAbilityLocked(context.getPlayer(), AbilityType.findToolUsageAbility(context.getItemInHand()))
        ) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }
}

package com.diskree.achievetodo.injection.mixin.main;
import com.diskree.achievetodo.together.AdvancementSync;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class PlayerAdvancementsMixin {
	@Shadow
	private ServerPlayer player;

	@Inject(method = "award", at = @At("RETURN"))
	private void zhbh$shareAwarded(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) {
			AdvancementSync.onAwarded(player, holder, criterion);
		}
	}

	@Inject(method = "revoke", at = @At("RETURN"))
	private void zhbh$shareRevoked(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ()) {
			AdvancementSync.onRevoked(player, holder, criterion);
		}
	}

	/** Teammates receiving a shared advancement get no rewards: only the one who earned it does. */
	@WrapWithCondition(
		method = "award",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/advancements/AdvancementRewards;grant(Lnet/minecraft/server/level/ServerPlayer;)V"
		)
	)
	private boolean zhbh$skipRewardsWhenShared(AdvancementRewards rewards, ServerPlayer player) {
		return !AdvancementSync.isSilent();
	}
}

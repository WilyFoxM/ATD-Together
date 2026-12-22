package com.diskree.achievetodo.injection.mixin.main;

import com.diskree.achievetodo.together.LifeSteal;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.network.chat.Component;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerList.class)
abstract class EventLoginMixin {
    @ModifyReturnValue(method = "canPlayerLogin", at = @At("RETURN"))
    private Component together$elimination(
            Component original, @Local(argsOnly = true) NameAndId player) {
        return original == null ? LifeSteal.denial(player.id()) : original;
    }
}

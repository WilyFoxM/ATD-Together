package com.diskree.achievetodo.injection.mixin.main;

import com.diskree.achievetodo.injection.extension.main.LevelInfoExtension;
import com.diskree.achievetodo.server.Constants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(PrimaryLevelData.class)
public class LevelPropertiesMixin {

    @Shadow
    private LevelSettings settings;

    @Inject(
        method = "setTagData",
        at = @At("RETURN")
    )
    private void saveConfigName(CompoundTag levelNbt, @Nullable UUID singlePlayerUuid, CallbackInfo ci) {
        if (settings instanceof LevelInfoExtension levelInfoExtension) {
            String configName = levelInfoExtension.achievetodo$getConfigName();
            if (configName != null) {
                levelNbt.putString(Constants.NbtKey.LEVEL_CONFIG_NAME, configName);
            }
        }
    }
}

package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.ExternalPack;
import com.diskree.achievetodo.client.InternalPack;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;

@Mixin(PackSelectionScreen.class)
public class PackScreenMixin {

    @Redirect(
        method = "updateList",
        at = @At(
            value = "INVOKE",
            target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V"
        )
    )
    public void hideExternalAndInternalPacks(
        @NotNull Stream<PackSelectionModel.Entry> packs,
        Consumer<PackSelectionModel.Entry> consumer
    ) {
        packs.filter(pack -> {
            String name = pack.getId();
            for (ExternalPack externalPack : ExternalPack.values()) {
                if (name.equals(externalPack.getDatapackName())) {
                    return false;
                }
            }
            for (InternalPack internalPack : InternalPack.values()) {
                if (name.equals(internalPack.getDatapackName())) {
                    return false;
                }
            }
            return true;
        }).forEach(consumer);
    }
}

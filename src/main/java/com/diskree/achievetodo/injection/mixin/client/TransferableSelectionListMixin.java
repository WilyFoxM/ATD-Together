package com.diskree.achievetodo.injection.mixin.client;

import com.diskree.achievetodo.client.ExternalPack;
import com.diskree.achievetodo.client.InternalPack;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.stream.Stream;

@Mixin(TransferableSelectionList.class)
public class TransferableSelectionListMixin {

    @ModifyVariable(
        method = "updateList",
        at = @At("HEAD"),
        argsOnly = true
    )
    public Stream<PackSelectionModel.Entry> hideExternalAndInternalPacks(
        @NotNull Stream<PackSelectionModel.Entry> packs
    ) {
        return packs.filter(pack -> {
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
        });
    }
}

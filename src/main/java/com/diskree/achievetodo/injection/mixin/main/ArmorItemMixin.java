package com.diskree.achievetodo.injection.mixin.main;

import com.diskree.achievetodo.injection.extension.main.ArmorItemExtension;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ArmorItem.class)
public class ArmorItemMixin implements ArmorItemExtension {

    @Unique
    private ArmorMaterial material;

    @Unique
    private ArmorType equipmentType;

    @Override
    public ArmorMaterial achievetodo$getMaterial() {
        return material;
    }

    @Override
    public ArmorType achievetodo$getEquipmentType() {
        return equipmentType;
    }

    @Inject(
        method = "<init>",
        at = @At("TAIL")
    )
    public void saveMaterial(ArmorMaterial material, ArmorType type, Item.Properties settings, CallbackInfo ci) {
        this.material = material;
        this.equipmentType = type;
    }
}

package com.diskree.achievetodo.ability;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.enchantment.Repairable;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.Equippable;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Tool and armor items no longer have dedicated classes, so their material is resolved from item components.
 */
public final class EquipmentMaterials {

    private static final List<ToolMaterial> TOOL_MATERIALS = List.of(
        ToolMaterial.WOOD,
        ToolMaterial.STONE,
        ToolMaterial.COPPER,
        ToolMaterial.IRON,
        ToolMaterial.DIAMOND,
        ToolMaterial.GOLD,
        ToolMaterial.NETHERITE
    );

    private static final List<ArmorMaterial> ARMOR_MATERIALS = List.of(
        ArmorMaterials.LEATHER,
        ArmorMaterials.COPPER,
        ArmorMaterials.CHAINMAIL,
        ArmorMaterials.IRON,
        ArmorMaterials.GOLD,
        ArmorMaterials.DIAMOND,
        ArmorMaterials.TURTLE_SCUTE,
        ArmorMaterials.NETHERITE
    );

    private EquipmentMaterials() {
    }

    public static @Nullable ToolMaterial findToolMaterial(@Nullable DataComponentGetter components) {
        if (components == null) {
            return null;
        }
        if (components.get(DataComponents.TOOL) == null && components.get(DataComponents.WEAPON) == null) {
            return null;
        }
        Repairable repairable = components.get(DataComponents.REPAIRABLE);
        if (repairable == null) {
            return null;
        }
        Optional<TagKey<Item>> repairItems = repairable.items().unwrapKey();
        if (repairItems.isEmpty()) {
            return null;
        }
        for (ToolMaterial material : TOOL_MATERIALS) {
            if (material.repairItems().equals(repairItems.get())) {
                return material;
            }
        }
        return null;
    }

    public static @Nullable ArmorMaterial findArmorMaterial(@Nullable DataComponentGetter components) {
        if (components == null) {
            return null;
        }
        Equippable equippable = components.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) {
            return null;
        }
        Optional<ResourceKey<EquipmentAsset>> assetId = equippable.assetId();
        if (assetId.isEmpty()) {
            return null;
        }
        for (ArmorMaterial material : ARMOR_MATERIALS) {
            if (material.assetId().equals(assetId.get())) {
                return material;
            }
        }
        return null;
    }

    public static @Nullable Item getToolIcon(ToolMaterial material) {
        if (material == ToolMaterial.WOOD) {
            return Items.WOODEN_PICKAXE;
        }
        if (material == ToolMaterial.STONE) {
            return Items.STONE_PICKAXE;
        }
        if (material == ToolMaterial.COPPER) {
            return Items.COPPER_PICKAXE;
        }
        if (material == ToolMaterial.IRON) {
            return Items.IRON_PICKAXE;
        }
        if (material == ToolMaterial.DIAMOND) {
            return Items.DIAMOND_PICKAXE;
        }
        if (material == ToolMaterial.GOLD) {
            return Items.GOLDEN_PICKAXE;
        }
        if (material == ToolMaterial.NETHERITE) {
            return Items.NETHERITE_PICKAXE;
        }
        return null;
    }

    public static @Nullable Item getArmorIcon(ArmorMaterial material) {
        if (material == ArmorMaterials.LEATHER) {
            return Items.LEATHER_CHESTPLATE;
        }
        if (material == ArmorMaterials.COPPER) {
            return Items.COPPER_CHESTPLATE;
        }
        if (material == ArmorMaterials.CHAINMAIL) {
            return Items.CHAINMAIL_CHESTPLATE;
        }
        if (material == ArmorMaterials.IRON) {
            return Items.IRON_CHESTPLATE;
        }
        if (material == ArmorMaterials.GOLD) {
            return Items.GOLDEN_CHESTPLATE;
        }
        if (material == ArmorMaterials.DIAMOND) {
            return Items.DIAMOND_CHESTPLATE;
        }
        if (material == ArmorMaterials.TURTLE_SCUTE) {
            return Items.TURTLE_HELMET;
        }
        if (material == ArmorMaterials.NETHERITE) {
            return Items.NETHERITE_CHESTPLATE;
        }
        return null;
    }
}

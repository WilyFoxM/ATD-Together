package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.ability.AbilityType.*;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;

public record LockedItemTooltip(LockCard card, ClientTooltipComponent original)
        implements TooltipComponent, ClientTooltipComponent {
    private static final Map<Item, AbilityType> DIRECT = new IdentityHashMap<>();

    static {
        // Action, landmark and trade icons generally illustrate an ability rather than gate the
        // item.
        for (var ability : AbilityType.values()) {
            switch (ability.getUnlockToastType()) {
                case ITEM, WEAPON, BLOCK -> DIRECT.put(ability.getIcon(), ability);
                default -> {}
            }
        }
        DIRECT.put(Items.SHIELD, USE_SHIELD);
        DIRECT.put(Items.WATER_BUCKET, USE_WATER_BUCKET);
        DIRECT.put(Items.FIREWORK_ROCKET, GLIDE_WITH_FIREWORKS);

        DIRECT.put(Items.SOUL_CAMPFIRE, USE_CAMPFIRE);
        DIRECT.put(Items.TRIAL_KEY, UNLOCK_VAULT);
        DIRECT.put(Items.OMINOUS_TRIAL_KEY, UNLOCK_VAULT);
    }

    static AbilityType abilityFor(ItemStack stack) {
        var direct = DIRECT.get(stack.getItem());
        if (direct != null) return direct;
        var food = findEatFoodAbility(stack);
        if (food != null) return food;
        var tool = findToolUsageAbility(stack);
        if (tool != null) return tool;
        var armor = findEquipmentEquipAbility(stack);
        if (armor != null) return armor;
        if (stack.is(ItemTags.BOATS) || stack.is(ItemTags.CHEST_BOATS)) return GET_INTO_BOAT;
        if (stack.is(ItemTags.BEDS)) return SLEEP;
        if (stack.is(ItemTags.BUNDLES)) return PUT_IN_BUNDLE;
        if (stack.is(ItemTags.EGGS)) return THROW_EGG;
        if (stack.is(ItemTags.ANVIL)) return OPEN_ANVIL;
        if (stack.is(ItemTags.SHULKER_BOXES)) return OPEN_SHULKER_BOX;
        if (stack.is(ItemTags.FENCE_GATES)) return OPEN_FENCE_GATE;
        if (stack.has(DataComponents.JUKEBOX_PLAYABLE)) return USE_JUKEBOX;
        if (stack.getItem() instanceof BlockItem item) {
            if (item.getBlock() instanceof ChestBlock) return OPEN_CHEST;
            if (item.getBlock() instanceof DoorBlock door && door.type().canOpenByHand())
                return OPEN_DOOR;
            if (item.getBlock() instanceof TrapDoorBlock && !stack.is(Items.IRON_TRAPDOOR))
                return OPEN_TRAPDOOR;
        }
        return null;
    }

    public static Optional<TooltipComponent> attach(
            ItemStack stack, Optional<TooltipComponent> image) {
        if (stack.isEmpty() || AchieveToDoClient.isNotReady()) return image;
        var card = LockCard.current(abilityFor(stack));
        if (card == null) return image;
        return Optional.of(
                new LockedItemTooltip(
                        card, image.map(ClientTooltipComponent::create).orElse(null)));
    }

    @Override
    public int getHeight(Font font) {
        return LockCard.HEIGHT + 2 + (original == null ? 0 : original.getHeight(font));
    }

    @Override
    public int getWidth(Font font) {
        return Math.max(card.width(font), original == null ? 0 : original.getWidth(font));
    }

    @Override
    public boolean showTooltipWithItemInHand() {
        return original != null && original.showTooltipWithItemInHand();
    }

    @Override
    public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
        if (original != null) original.extractText(g, font, x, y + LockCard.HEIGHT + 2);
    }

    @Override
    public void extractImage(
            Font font, int x, int y, int width, int height, GuiGraphicsExtractor g) {
        card.draw(g, font, x, y, width);
        if (original != null)
            original.extractImage(
                    font, x, y + LockCard.HEIGHT + 2, width, height - LockCard.HEIGHT - 2, g);
    }
}

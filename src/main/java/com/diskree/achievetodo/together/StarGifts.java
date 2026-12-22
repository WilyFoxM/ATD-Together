package com.diskree.achievetodo.together;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

public enum StarGifts {
    AMETHYST(Items.AMETHYST_SHARD, 16),
    GOLD(Items.GOLD_BLOCK, 3),
    ECHO(Items.ECHO_SHARD, 1);
    public final Item item;
    public final int amount;

    StarGifts(Item item, int amount) {
        this.item = item;
        this.amount = amount;
    }

    private static int slot(int index, int size) {
        return index == size ? Inventory.SLOT_OFFHAND : index;
    }

    public int count(Inventory inv) {
        int n = 0, size = inv.getNonEquipmentItems().size();
        for (int i = 0; i <= size; i++) {
            var stack = inv.getItem(slot(i, size));
            if (stack.is(item)) n += stack.getCount();
        }
        return n;
    }

    static boolean available(Inventory inv) {
        for (var gift : values()) if (gift.count(inv) < gift.amount) return false;
        return true;
    }

    // Only called on the server thread, after checking the whole recipe.
    static boolean consume(Inventory inv) {
        if (!available(inv)) return false;
        int size = inv.getNonEquipmentItems().size();
        for (var gift : values()) {
            int left = gift.amount;
            for (int i = 0; i <= size && left > 0; i++) {
                int slot = slot(i, size);
                if (inv.getItem(slot).is(gift.item)) left -= inv.removeItem(slot, left).getCount();
            }
        }
        inv.setChanged();
        return true;
    }
}

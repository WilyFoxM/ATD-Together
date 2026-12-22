package com.diskree.achievetodo.together;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Wire order is stable. The trophy flag and model number alone aren't unique in BACAP. */
public enum Relic {
    LIFE("1-UP Life", Items.WARPED_FUNGUS, "Whack-a-mole", false),
    WARDEN("Warden Head", Items.PLAYER_HEAD, "Stealth is Optional", true),
    CATACLYST("The Cataclyst", Items.TNT, "Cataclyst", true),
    MEDAL("Medal of Honor", Items.EMERALD_BLOCK, "Veteran of the Village", true),
    COWBOY("Cowboy Hat", Items.LEATHER_HELMET, "Master Farrier", true),
    MILK("Stale Milk", Items.MILK_BUCKET, "How Did We Get Here?", true),
    STONE("Golden Cobblestone", Items.RAW_GOLD_BLOCK, "Bulldozer", false),
    ICE("Ice Wand", Items.DIAMOND_SHOVEL, "Iceologer Should've Won", false),
    CART("Roller Coaster Cart", Items.MINECART, "On A Rail", false),
    BLADE("Gilded Blade", Items.GOLDEN_SWORD, "A Piglin's Best Friend", false),
    WORMHOLE("Wormhole", Items.ENDER_PEARL, "Subspace Bubble", false),
    BEACON("Baconator", Items.COOKED_PORKCHOP, "Beaconator", false);

    public final String title;
    public final Item item;
    public final String achievement;
    public final boolean feat;

    Relic(String title, Item item, String achievement, boolean feat) {
        this.title = title;
        this.item = item;
        this.achievement = achievement;
        this.feat = feat;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public static boolean valid(int mask) {
        if (mask == LIFE.bit()) return true;
        if (Integer.bitCount(mask) != 2
                || (mask & LIFE.bit()) != 0
                || mask >>> values().length != 0) return false;
        for (var relic : values()) if (relic.feat && (mask & relic.bit()) != 0) return true;
        return false;
    }

    private static boolean key(Component c, String key) {
        return c != null
                && c.getContents() instanceof TranslatableContents t
                && key.equals(t.getKey());
    }

    static Relic match(ItemStack stack) {
        var tag = stack.get(DataComponents.CUSTOM_DATA);
        if (tag == null || !tag.copyTag().getBooleanOr("Trophy", false)) return null;
        var model = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        var lore = stack.get(DataComponents.LORE);
        if (model == null || lore == null || lore.lines().isEmpty()) return null;
        for (var r : values()) {
            if (stack.is(r.item)
                    && Float.valueOf(r == LIFE ? 132f : 131f).equals(model.getFloat(0))
                    && key(stack.get(DataComponents.CUSTOM_NAME), r.title)
                    && key(lore.lines().getLast(), r.achievement)) return r;
        }
        return null;
    }
}

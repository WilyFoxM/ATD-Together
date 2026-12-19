package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.server.Constants;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

public record LockCard(AbilityType ability, int score, int required) {
    private static final int CORAL = 0xffff907e;
    static final int WIDTH = 174, HEIGHT = 37;
    private static final Map<String, AbilityType> MESSAGES = new HashMap<>();

    static {
        for (var a : AbilityType.values()) {
            MESSAGES.put("achievetodo.ability." + a.getName() + ".locked_message", a);
        }
    }

    static LockCard current(AbilityType ability) {
        if (ability == null
                || AchieveToDoClient.isNotReady()
                || !AchieveToDoClient.isAbilityLocked(ability, true)) return null;
        return new LockCard(
                ability,
                AchieveToDoClient.getObtainedAdvancementsCount(),
                AchieveToDoClient.getRequiredAdvancementsCount(ability));
    }

    static AbilityType fromMessage(Component message) {
        return message != null && message.getContents() instanceof TranslatableContents t
                ? MESSAGES.get(t.getKey())
                : null;
    }

    private String title() {
        return ability.getTitle().getString().replace('\n', ' ');
    }

    int width(Font font) {
        return Math.clamp(font.width(title()) + 42, WIDTH, 224);
    }

    void draw(GuiGraphicsExtractor g, Font font, int x, int y, int width) {
        boolean permanent = required == Constants.Progression.PERMANENTLY_LOCKED_FLAG;
        TeamArt.frame(g, x, y, width, HEIGHT, 0xff945347);
        g.fill(x + 3, y + 3, x + 29, y + HEIGHT - 4, 0xff382327);
        lock(g, x + 9, y + 10);
        int left = x + 34;
        int available = width - 41;
        g.text(font, fit(font, title(), available), left, y + (permanent ? 7 : 5), TEXT, false);
        if (permanent) {
            g.text(font, "Закрыто навсегда", left, y + 21, CORAL, false);
            return;
        }
        String counts = score + " / " + required;
        String remaining = "Ещё " + (required - score) + " ◆";
        g.text(font, counts, left, y + 16, MUTED, false);
        g.text(font, remaining, left + available - font.width(remaining), y + 16, CORAL, false);
        TeamArt.meter(g, left, y + 26, available, 6, (float) score / required, 8, GOLD);
    }

    private static void lock(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x + 3, y, x + 11, y + 2, TEXT);
        g.fill(x + 2, y + 2, x + 4, y + 8, MUTED);
        g.fill(x + 10, y + 2, x + 12, y + 8, MUTED);
        g.fill(x, y + 6, x + 14, y + 16, 0xffa64c40);
        g.fill(x + 1, y + 6, x + 13, y + 14, CORAL);
        g.fill(x + 1, y + 6, x + 13, y + 7, 0xffffbf98);
        g.fill(x + 5, y + 8, x + 9, y + 11, 0xff41232a);
        g.fill(x + 6, y + 11, x + 8, y + 13, 0xff41232a);
    }
}

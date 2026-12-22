package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.networking.s2c.RevivalView;
import com.diskree.achievetodo.together.Relic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class Ritual {
    private static final int MINT = 0xff99dbaf, ROSE = 0xffff9283, VIOLET = 0xffd0acfa;
    private final RevivalView view;
    final Relic[] choice = new Relic[2];
    private final ItemStack[] icons = new ItemStack[2];
    private final ItemStack life = new ItemStack(Relic.LIFE.item);
    boolean free;

    Ritual(RevivalView view) {
        this.view = view;
        cycle(0);
        free = !ready() && has(Relic.LIFE);
    }

    private boolean has(Relic r) {
        return (view.mask() & r.bit()) != 0;
    }

    List<Relic> options(int slot) {
        var list = new ArrayList<Relic>();
        for (var r : Relic.values())
            if (r != Relic.LIFE && has(r) && (slot == 0 ? r.feat : r != choice[0])) list.add(r);
        // Preserve a second feat if a common trophy can pay the second slot.
        if (slot == 1) list.sort(java.util.Comparator.comparing(r -> r.feat));
        return list;
    }

    void cycle(int slot) {
        var list = options(slot);
        choice[slot] =
                list.isEmpty() ? null : list.get((list.indexOf(choice[slot]) + 1) % list.size());
        icons[slot] = choice[slot] == null ? null : new ItemStack(choice[slot].item);
        if (slot == 0 && (choice[1] == null || choice[1] == choice[0])) cycle(1);
    }

    int cost() {
        if (free) return Relic.LIFE.bit();
        if (choice[0] == null || choice[1] == null) return 0;
        return choice[0].bit() | choice[1].bit();
    }

    boolean ready() {
        return free ? has(Relic.LIFE) : view.hearts() > 5 && Relic.valid(cost());
    }

    void draw(GuiGraphicsExtractor g, Font font, String target) {
        g.text(font, fit(font, target, 97), 42, 91, TEXT, false);
        g.text(font, "3 ♥  ·  защита 05:00", 170, 91, MINT, false);
        g.fill(19, 107, 301, 108, 0xff58483c);
        if (free) {
            TeamArt.frame(g, 21, 114, 27, 27, has(Relic.LIFE) ? MINT : 0xff67554d);
            g.item(life, 26, 118);
            g.text(font, "1-UP Life", 55, 116, MINT, false);
            g.text(font, "Расходуется только трофей", 55, 129, TEXT, false);
        } else {
            for (int i = 0; i < 2; i++) {
                int left = 18 + 146 * i;
                TeamArt.frame(
                        g,
                        left,
                        113,
                        22,
                        22,
                        choice[i] == null ? 0xff67554d : i == 0 ? GOLD : VIOLET);
                if (icons[i] != null) g.item(icons[i], left + 3, 115);
                else TeamArt.diamond(g, left + 10, 123, MUTED);
            }
        }
        String line =
                free
                        ? (ready()
                                ? "Ваши " + view.hearts() + " ♥ сохранятся"
                                : "Нужен трофей за Whack-a-mole")
                        : view.hearts() <= 5
                                ? "Нужно минимум 6 ♥ · у вас " + view.hearts() + " ♥"
                                : !ready()
                                        ? "Нужны два трофея, один за подвиг"
                                        : "Ваш максимум  ·  "
                                                + view.hearts()
                                                + " ♥  →  "
                                                + (view.hearts() - 5)
                                                + " ♥";
        g.centeredText(font, fit(font, line, 278), 160, 148, ready() ? (free ? MINT : GOLD) : ROSE);
    }

    void tooltip(GuiGraphicsExtractor g, Font font, int x, int y, int mouseX, int mouseY) {
        if (x < 18 || x >= 302 || y < 112 || y > 140) return;
        var lines = new ArrayList<Component>();
        if (free) {
            lines.add(Component.literal("1-UP Life · Whack-a-mole").withColor(MINT & 0xffffff));
            lines.add(Component.literal("Потратьте один трофей вместо сердец и пары наград."));
        } else {
            int slot = x < 160 ? 0 : 1;
            lines.add(
                    Component.literal(slot == 0 ? "Трофей подвига" : "Второй трофей · любой другой")
                            .withColor(GOLD & 0xffffff));
            if (choice[slot] != null) {
                lines.add(Component.literal(choice[slot].title + " · " + choice[slot].achievement));
                if (options(slot).size() > 1)
                    lines.add(Component.literal("Нажмите, чтобы сменить трофей."));
            } else {
                for (var r : Relic.values())
                    if (r != Relic.LIFE && (slot == 0 ? r.feat : r != choice[0]))
                        lines.add(Component.literal(r.title + " · " + r.achievement));
            }
        }
        g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    static void skull(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + 13, y + 10, 0xffeed9bd);
        g.fill(x + 2, y + 9, x + 11, y + 13, 0xffc7aa91);
        for (int i : new int[] {2, 8}) g.fill(x + i, y + 4, x + i + 3, y + 7, 0xff362633);
        for (int i : new int[] {5, 7}) g.fill(x + i, y + 10, x + i + 1, y + 13, 0xff362633);
        g.fill(x + 6, y + 7, x + 7, y + 9, 0xff362633);
    }

    static void halo(GuiGraphicsExtractor g, long age) {
        double a = age / 1300.0;
        float opening = Math.min(1, age / 550f);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6 + a;
            int x = 160 + (int) (Math.cos(angle) * (26 + 20 * opening));
            int y = 90 + (int) (Math.sin(angle) * (9 + 7 * opening));
            TeamArt.diamond(g, x, y, i % 3 == 0 ? GOLD : i % 2 == 0 ? VIOLET : MINT);
        }
        TeamArt.frame(g, 146, 77, 28, 29, MINT);
    }
}

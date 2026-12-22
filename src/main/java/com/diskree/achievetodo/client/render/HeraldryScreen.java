package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.HeraldryArt.*;
import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.together.Crest;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class HeraldryScreen extends Screen {
    private static final int WIDTH = 384, HEIGHT = 294;
    private static final String[] TABS = {"Основа", "Узор", "Символ"};
    private static final String[][] OPTIONS = {
        {"Щит", "Круг", "Кристалл", "Квадрат", "Медальон", "Вымпел"},
        {"Без узора", "Половина", "Перевязь", "Шахматы", "Крест", "Стропило"},
        {
            "Лиса",
            "Ель",
            "Корона",
            "Молния",
            "Месяц",
            "Око",
            "Меч",
            "Череп",
            "Солнце",
            "Якорь",
            "Звезда",
            "Пламя",
            "Сова",
            "Медведь",
            "Кот",
            "Олень",
            "Заяц",
            "Паук",
            "Бабочка",
            "Летучая мышь",
            "Лапа",
            "Краб",
            "Рыба",
            "Змея",
            "Кирка",
            "Секира",
            "Трезубец",
            "Шлем",
            "Нагрудник",
            "Лук",
            "Молот",
            "Ключ",
            "Кубок",
            "Замок",
            "Зелье",
            "Книга",
            "Горы",
            "Волна",
            "Лист",
            "Капля",
            "Цветок",
            "Сердце",
            "Кристалл",
            "Портал",
            "Песочные часы",
            "Компас",
            "Крылья",
            "Башня"
        }
    };
    private static final String[] DYES = {
        "Белый",
        "Оранжевый",
        "Пурпурный",
        "Голубой",
        "Жёлтый",
        "Лаймовый",
        "Розовый",
        "Серый",
        "Светло-серый",
        "Бирюзовый",
        "Фиолетовый",
        "Синий",
        "Коричневый",
        "Зелёный",
        "Красный",
        "Чёрный"
    };
    private static final String[] FRAMES = {
        "Дерево", "Медь", "Железо", "Золото", "Алмаз", "Незерит", "Звёздная", "Серафим"
    };

    private static final int[][] PALETTES = {
        {11, 9, 1},
        {14, 12, 4},
        {15, 10, 3},
        {13, 9, 0},
        {10, 11, 4},
        {11, 15, 7},
        {12, 14, 0},
        {9, 11, 4}
    };
    private static final int[] DEFAULTS = {0, 2, 0};
    // Session-local sample only. Never apply the preview tier to a real team.
    private static int[] savedChoices = DEFAULTS.clone(), savedColors = PALETTES[0].clone();
    private static int savedTier = 3;
    private int[] choices = savedChoices.clone(), colors = savedColors.clone();
    private int tier = savedTier, tab = 2, left, top;
    private float scale;
    private static final String[] SETS = {"Классика", "Существа", "Снаряжение", "Мир"};
    private TeamScreen parent;
    private String name;
    private int page;
    private Button previous, nextPage;
    private int[] pixels;
    private final int[][] samples = new int[6][];
    private final Button[] options = new Button[12];
    private final Button[] dyes = new Button[16];
    private String hover;
    private long changed;

    HeraldryScreen() {
        super(Component.literal("Герб команды"));
    }

    HeraldryScreen(TeamScreen parent, String name, Crest crest) {
        this();
        this.parent = parent;
        this.name = name;
        choices = new int[] {crest.shape(), crest.pattern(), crest.symbol()};
        colors = new int[] {crest.fieldColor(), crest.patternColor(), crest.symbolColor()};
        tier = tierFor(progressCount());
    }

    static int tierFor(int score) {
        return hasSeraph() ? Crest.SERAPH : Crest.tierFor(score);
    }

    @Override
    public void onClose() {
        if (parent == null) super.onClose();
        else minecraft.gui.setScreen(parent);
    }

    private int option(int slot) {
        return tab == 2 ? page * options.length + slot : slot;
    }

    private void turn(int by) {
        page = Math.floorMod(page + by, SETS.length);
        refresh();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (tab != 2 || dy == 0) return false;
        turn(dy < 0 ? 1 : -1);
        return true;
    }

    private Button arrow(int x, int by) {
        String label = by < 0 ? "<" : ">";
        return tile(
                x,
                228,
                24,
                20,
                label,
                () -> turn(by),
                (g, h) -> {
                    border(g, 24, 20, h, false);
                    g.centeredText(font, label, 12, 6, GOLD);
                });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private boolean seraphVisible;

    @Override
    public void tick() {
        super.tick();
        if (parent != null && seraphVisible != hasSeraph()) {
            tier = tierFor(progressCount());
            rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        seraphVisible = parent != null && hasSeraph();
        if (tier == Crest.SERAPH && !seraphVisible) tier = Crest.tierFor(progressCount());
        scale = Math.min(1.3f, Math.min((width - 12f) / WIDTH, (height - 10f) / HEIGHT));
        left = (width - Math.round(scale * WIDTH)) / 2;
        top = (height - Math.round(scale * HEIGHT)) / 2;
        for (int i = 0; i < 3; i++) {
            int index = i;
            tile(
                    158 + 73 * i,
                    54,
                    70,
                    23,
                    TABS[i],
                    () -> {
                        tab = index;
                        refresh();
                    },
                    (g, h) -> {
                        border(g, 70, 23, h, tab == index);
                        g.centeredText(font, TABS[index], 35, 8, tab == index ? GOLD : TEXT);
                    });
        }
        for (int i = 0; i < options.length; i++) {
            int index = i;
            options[i] =
                    tile(
                            166 + i % 6 * 34,
                            86 + i / 6 * 34,
                            30,
                            30,
                            "",
                            () -> {
                                choices[tab] = option(index);
                                refresh();
                            },
                            (g, h) -> {
                                border(g, 30, 30, h, choices[tab] == option(index));
                                if (tab == 2)
                                    icon(
                                            g,
                                            option(index),
                                            5,
                                            5,
                                            option(index) == choices[tab] ? GOLD : TEXT);
                                else draw(g, samples[index], 5, 5, 1);
                            });
        }
        for (int i = 0; i < dyes.length; i++) {
            int index = i;
            dyes[i] =
                    tile(
                            168 + i % 8 * 25,
                            179 + i / 8 * 24,
                            21,
                            21,
                            DYES[i],
                            () -> {
                                colors[tab] = index;
                                refresh();
                            },
                            (g, h) -> {
                                boolean selected = colors[tab] == index;
                                border(g, 21, 21, h, selected);
                                int color = COLORS[index];
                                g.fill(3, 3, 18, 18, color);
                                g.fill(3, 3, 18, 5, shade(color, 44));
                                g.fill(3, 16, 18, 18, shade(color, -39));
                                if (selected) {
                                    g.fill(7, 7, 14, 14, 0xff211821);
                                    TeamArt.diamond(g, 10, 10, GOLD);
                                }
                            });
        }
        int frames = seraphVisible ? FRAMES.length : Crest.SERAPH;
        for (int i = 0; i < frames; i++) {
            int index = i;
            tile(
                    seraphVisible ? 16 + i * 16 : 18 + i * 18,
                    178,
                    16,
                    18,
                    FRAMES[i],
                    () -> {
                        tier = index;
                        refresh();
                    },
                    (g, h) -> {
                        if (tier == index || h) border(g, 16, 18, h, tier == index);
                        TeamArt.diamond(g, 8, 8, METALS[index]);
                    });
        }
        action(10, 83, "Случайный", false, this::randomize);
        action(
                97,
                74,
                "Сбросить",
                false,
                () -> {
                    choices = DEFAULTS.clone();
                    colors = PALETTES[0].clone();
                    tier = parent == null ? 3 : tierFor(progressCount());
                    page = 0;
                    refresh();
                });
        action(202, 72, "Отмена", false, this::onClose);
        action(
                278,
                96,
                "Сохранить",
                true,
                () -> {
                    if (parent != null) {
                        var design =
                                new Crest(
                                        choices[0],
                                        choices[1],
                                        choices[2],
                                        colors[0],
                                        colors[1],
                                        colors[2]);
                        onClose();
                        parent.saveCrest(design);
                        return;
                    }
                    savedChoices = choices.clone();
                    savedColors = colors.clone();
                    savedTier = tier;
                    onClose();
                });
        previous = arrow(166, -1);
        nextPage = arrow(342, 1);
        page = choices[2] / options.length;
        refresh();
    }

    private void randomize() {
        var rng = ThreadLocalRandom.current();
        for (int i = 0; i < 3; i++) choices[i] = rng.nextInt(OPTIONS[i].length);
        colors = PALETTES[rng.nextInt(PALETTES.length)].clone();
        page = choices[2] / options.length;
        refresh();
    }

    private void refresh() {
        previous.visible = nextPage.visible = tab == 2;
        pixels = crest(choices, colors, tier);
        for (int i = 0; i < options.length; i++) {
            var button = options[i];
            button.visible = i < OPTIONS[tab].length;
            if (!button.visible) continue;
            button.setMessage(Component.literal(OPTIONS[tab][option(i)]));
            if (tab != 2) {
                int[] variant = choices.clone();
                variant[tab] = i;
                samples[i] = crest(variant, colors, tier);
            }
        }
        for (var dye : dyes) dye.active = tab != 1 || choices[1] != 0;
        changed = System.nanoTime();
    }

    private void action(int x, int w, String label, boolean primary, Runnable action) {
        addRenderableWidget(
                TeamArt.button(
                        font,
                        left + Math.round(x * scale),
                        top + Math.round(263 * scale),
                        scale,
                        w,
                        label,
                        primary,
                        false,
                        action));
    }

    private interface Painter {
        void paint(GuiGraphicsExtractor g, boolean hovered);
    }

    private Button tile(int x, int y, int w, int h, String label, Runnable press, Painter painter) {
        return addRenderableWidget(
                new Button(
                        left + Math.round(x * scale),
                        top + Math.round(y * scale),
                        Math.round(w * scale),
                        Math.round(h * scale),
                        Component.literal(label),
                        b -> press.run(),
                        supplier -> supplier.get()) {
                    @Override
                    protected void extractContents(
                            GuiGraphicsExtractor g, int mx, int my, float delta) {
                        g.pose().pushMatrix();
                        g.pose().translate(getX(), getY());
                        g.pose().scale(scale, scale);
                        boolean hot = active && isHoveredOrFocused();
                        painter.paint(g, hot);
                        if (!active) g.fill(0, 0, w, h, 0xaa231d22);
                        if (hot) hover = getMessage().getString();
                        g.pose().popMatrix();
                    }
                });
    }

    private static void border(
            GuiGraphicsExtractor g, int w, int h, boolean hot, boolean selected) {
        TeamArt.frame(g, 0, 0, w, h, hot ? TEXT : selected ? GOLD : 0xff695447);
        g.fill(2, 3, w - 2, h - 3, selected ? 0xff693b20 : hot ? 0xff4a3c39 : 0xff211d24);
        if (selected) g.fill(3, h - 4, w - 3, h - 3, GOLD);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        hover = null;
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, WIDTH, HEIGHT);
        TeamArt.banner(g, WIDTH);
        TeamArt.frame(g, 12, 10, 28, 28, 0xffbc864c);
        draw(g, pixels, 16, 13, 1);
        g.text(font, title, 48, 13, GOLD, false);
        g.text(font, parent == null ? "Foxes · Макет" : "Команда · " + name, 48, 26, MUTED, false);
        g.centeredText(font, parent == null ? "Сохранение" : "Текущая рамка", 322, 13, TEXT);
        g.centeredText(
                font,
                parent == null ? "до выхода из игры" : FRAMES[tierFor(progressCount())],
                322,
                26,
                MUTED);

        TeamArt.frame(g, 10, 54, 140, 200, 0xff84603e);
        g.fill(13, 57, 147, 172, 0xff201c28);
        for (int i = 0; i < 6; i++)
            g.fill(13, 124 + i * 8, 147, 132 + i * 8, shade(0xff241e2a, 3 * i));
        draw(g, pixels, 30, 64, 5);
        long age = (System.nanoTime() - changed) / 1000000;
        if (tier >= 6 || age < 430) {
            int phase = (int) (age / 140 % 4);
            TeamArt.diamond(g, 22, 82 + phase, METALS[tier]);
            TeamArt.diamond(g, 137, 142 - phase, TEXT);
        }
        g.fill(14, 172, 146, 173, 0xff684e40);
        g.centeredText(font, "Рамка · " + FRAMES[tier], 80, 204, METALS[tier]);
        g.centeredText(
                font,
                tier == Crest.SERAPH
                        ? "Три хранителя"
                        : tier == 0 ? "С начала игры" : Crest.threshold(tier) + " достижений",
                80,
                219,
                TEXT);
        g.centeredText(
                font,
                parent != null && tier == tierFor(progressCount())
                        ? "Ваша рамка"
                        : "Примерка рамки",
                80,
                236,
                MUTED);

        TeamArt.frame(g, 158, 80, 216, 174, 0xff604f43);
        if (tab != 2) g.centeredText(font, OPTIONS[tab][choices[tab]], 266, 128, GOLD);
        g.fill(166, 155, 366, 156, 0xff55463c);
        g.text(font, "Цвет", 168, 163, MUTED, false);
        String color = dyes[0].active ? DYES[colors[tab]] : "Выберите узор";
        g.text(font, color, 364 - font.width(color), 163, TEXT, false);
        g.pose().popMatrix();
        super.extractRenderState(g, mx, my, delta);
        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        g.centeredText(
                font,
                hover == null
                        ? tab == 2
                                ? SETS[page] + " · " + (page + 1) + " / " + SETS.length
                                : fit(
                                        font,
                                        OPTIONS[0][choices[0]]
                                                + " · "
                                                + OPTIONS[1][choices[1]]
                                                + " · "
                                                + OPTIONS[2][choices[2]],
                                        198)
                        : hover,
                266,
                235,
                GOLD);
        g.pose().popMatrix();
    }
}

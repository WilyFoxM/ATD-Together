package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.networking.c2s.StarConfirm;
import com.diskree.achievetodo.networking.s2c.GriffinCue;
import com.diskree.achievetodo.networking.s2c.StarOffer;
import com.diskree.achievetodo.together.StarGifts;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;

final class OfferingScreen extends Screen {
    private static final int WIDTH = 332, HEIGHT = 226, LILAC = 0xffccb4ff;

    enum Gift {
        AMETHYST(StarGifts.AMETHYST, "Аметист", "Звёздный свет", 0xffbd99f5),
        GOLDEN(StarGifts.GOLD, "Блок золота", "Богатство", GOLD),
        ECHO(StarGifts.ECHO, "Осколок эха", "Память древних", 0xff74ded6);
        final StarGifts required;
        final ItemStack stack;
        final String name, lore;
        final int color;

        Gift(StarGifts required, String name, String lore, int color) {
            this.required = required;
            stack = new ItemStack(required.item, required.amount);
            this.name = name;
            this.lore = lore;
            this.color = color;
        }
    }

    static final Gift[] GIFTS = Gift.values();
    private static final String[] GRIFFIN = {
        "..g...............g..",
        "..gg....g...g....gg..",
        "...gg..gg...gg..gg...",
        ".g..gg..wwwww..gg..g.",
        ".gg..g.wwwwwww.g..gg.",
        "..gg.g.wwwwwgggg.gg..",
        "...ggg.wwdwygggggg...",
        "....gg.wwwggggg.g....",
        "..g..gg.wwgg..g..gg..",
        "...ggggg.www...ggg...",
        ".....gggg.wwwwgg.....",
        ".......gggwwgg.......",
        ".........ggg.........",
        "..........g.........."
    };
    private final ClientLevel world;
    private final GriffinCue cue;
    private final StarOffer offer;
    private final boolean[] placed = {true, true, true};
    private final Button[] slots = new Button[3];
    private Button play;
    private int x, y;
    private float scale;
    private final long opened = System.nanoTime();

    OfferingScreen(ClientLevel world, GriffinCue cue) {
        this(world, cue, null);
    }

    OfferingScreen(ClientLevel world, GriffinCue cue, StarOffer offer) {
        super(Component.literal("Путеводная звезда"));
        this.offer = offer;
        this.world = world;
        this.cue = cue;
    }

    private boolean free() {
        return offer != null && offer.free();
    }

    private int owned(int index) {
        var gift = GIFTS[index].required;
        if (offer == null || free()) return gift.amount;
        return minecraft.player == null ? 0 : gift.count(minecraft.player.getInventory());
    }

    @Override
    public void tick() {
        if (offer == null) return;
        if (minecraft.level != world
                || minecraft.player == null
                || !cue.post().closerToCenterThan(minecraft.player.position(), 7)) {
            onClose();
            return;
        }
        play.active = ready() == 3;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        scale = Math.min(1.35f, Math.min((width - 12f) / WIDTH, (height - 10f) / HEIGHT));
        x = (width - Math.round(WIDTH * scale)) / 2;
        y = (height - Math.round(HEIGHT * scale)) / 2;
        for (int i = 0; i < 3; i++) {
            int index = i;
            slots[i] =
                    addRenderableWidget(
                            new Button(
                                    x + Math.round(scale * (12 + 104 * i)),
                                    y + Math.round(scale * 76),
                                    Math.round(100 * scale),
                                    Math.round(80 * scale),
                                    Component.literal(GIFTS[i].name),
                                    b -> toggle(index),
                                    s -> s.get()) {
                                @Override
                                protected void extractContents(
                                        GuiGraphicsExtractor graphics,
                                        int mouseX,
                                        int mouseY,
                                        float delta) {
                                    graphics.pose().pushMatrix();
                                    graphics.pose().translate(getX(), getY());
                                    graphics.pose().scale(scale, scale);
                                    drawGift(graphics, index, isHoveredOrFocused());
                                    graphics.pose().popMatrix();
                                }
                            });
        }
        play =
                addRenderableWidget(
                        TeamArt.button(
                                font,
                                x + Math.round(scale * 12),
                                y + Math.round(scale * 193),
                                scale,
                                200,
                                free() ? "Повторить бесплатно" : "Начать ритуал",
                                true,
                                false,
                                this::start));
        addRenderableWidget(
                TeamArt.button(
                        font,
                        x + Math.round(scale * 216),
                        y + Math.round(scale * 193),
                        scale,
                        104,
                        "Закрыть",
                        false,
                        false,
                        this::onClose));
        play.active = ready() == 3;
    }

    private void toggle(int i) {
        if (free() || owned(i) < GIFTS[i].required.amount) return;
        placed[i] = !placed[i];
        play.active = ready() == 3;
    }

    private int ready() {
        int count = 0;
        for (int i = 0; i < 3; i++) if (placed[i] && owned(i) >= GIFTS[i].required.amount) count++;
        return count;
    }

    private void start() {
        if (ready() != 3) return;
        onClose();
        if (offer != null) {
            if (minecraft.level == world && ClientPlayNetworking.canSend(StarConfirm.ID))
                ClientPlayNetworking.send(new StarConfirm(offer.token()));
            return;
        }
        if (minecraft.level == world
                && minecraft.player != null
                && cue.post().closerToCenterThan(minecraft.player.position(), GriffinCue.RADIUS))
            StarRitual.start(world, cue);
        else if (minecraft.player != null)
            minecraft.player.sendOverlayMessage(Component.literal("Подойдите ближе к Грифону."));
    }

    private void drawGift(GuiGraphicsExtractor g, int index, boolean hover) {
        Gift gift = GIFTS[index];
        int have = owned(index);
        boolean enough = have >= gift.required.amount;
        boolean filled = placed[index] && enough;
        if (free()) hover = false;
        TeamArt.frame(g, 0, 0, 100, 80, hover ? TEXT : filled ? gift.color : 0xff695860);
        g.fill(3, 4, 97, 46, filled ? 0xff241e30 : 0xff211d22);
        g.fill(34, 8, 66, 40, 0xff121019);
        g.fill(35, 9, 65, 39, filled ? 0xff49394c : 0xff332d37);
        if (filled || !enough) {
            g.pose().pushMatrix();
            g.pose().translate(38, 12);
            g.pose().scale(1.5f, 1.5f);
            g.item(gift.stack, 0, 0);
            g.pose().popMatrix();
        } else {
            g.fill(44, 23, 56, 25, MUTED);
            g.fill(49, 18, 51, 30, MUTED);
        }
        String count =
                free()
                        ? "✓"
                        : offer == null
                                ? "×" + gift.stack.getCount()
                                : Math.min(have, gift.required.amount) + "/" + gift.required.amount;
        g.text(
                font,
                count,
                95 - font.width(count),
                33,
                !enough ? 0xffff8978 : filled ? gift.color : MUTED,
                false);
        center(g, gift.name, 50, 51, filled ? TEXT : MUTED, 94);
        center(
                g,
                free()
                        ? "Принято"
                        : !enough
                                ? "Не хватает"
                                : hover ? (filled ? "Убрать" : "Добавить") : gift.lore,
                50,
                64,
                filled ? gift.color : MUTED,
                94);
    }

    private void center(GuiGraphicsExtractor g, String value, int cx, int top, int tint, int w) {
        String label = fit(font, value, w);
        g.text(font, label, cx - font.width(label) / 2, top, tint, false);
    }

    private void header(GuiGraphicsExtractor g) {
        g.fill(2, 2, WIDTH - 2, 49, 0xff211c33);
        g.fill(2, 45, WIDTH - 2, 49, 0xff3d2c49);
        g.fill(2, 49, WIDTH - 2, 50, 0xff93663c);
        double t = (System.nanoTime() - opened) * 1e-9;
        for (int i = 0; i < 28; i++) {
            int a = 190 + (i * 47) % 133, b = 6 + (i * 27) % 37;
            g.fill(a, b, a + 1, b + 1, Math.sin(t * 2 + i) > .45 ? TEXT : 0xff726286);
        }
        for (int row = 0; row < GRIFFIN.length; row++)
            for (int col = 0; col < GRIFFIN[row].length(); col++) {
                int color =
                        switch (GRIFFIN[row].charAt(col)) {
                            case 'g' -> GOLD;
                            case 'w' -> TEXT;
                            case 'y' -> 0xffff7125;
                            case 'd' -> 0xff130d22;
                            default -> 0;
                        };
                if (color != 0)
                    g.fill(10 + 2 * col, 11 + 2 * row, 12 + 2 * col, 13 + 2 * row, color);
            }
        g.text(font, "Алтарь Грифона", 61, 12, LILAC, false);
        g.text(font, getTitle(), 61, 28, GOLD, false);
        for (int i = 0; i < 64; i++) {
            double a = i * Math.PI / 32 + t * .23;
            int px = 288 + (int) Math.round(20 * Math.cos(a)),
                    py = 25 + (int) Math.round(20 * Math.sin(a));
            g.fill(px, py, px + 1, py + 1, i % 8 == 0 ? GOLD : 0xff8862af);
        }
        for (int i = -14; i <= 14; i++) {
            int n = (int) (4 * Math.pow(1 - Math.abs(i) / 14., 3));
            g.fill(288 - n, 25 + i, 289 + n, 26 + i, GOLD);
            g.fill(288 + i, 25 - n, 289 + i, 26 + n, GOLD);
        }
        g.fill(287, 19, 290, 32, TEXT);
        g.fill(282, 24, 295, 27, TEXT);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, WIDTH, HEIGHT);
        header(g);
        g.text(font, "Подношения", 13, 60, TEXT, false);
        String status = ready() + " / 3";
        g.text(font, status, 319 - font.width(status), 60, play.active ? GOLD : MUTED, false);
        g.fill(92, 64, 279, 65, 0xff614b46);
        center(g, "Звезда укажет команде путь к Ангелу", WIDTH / 2, 161, TEXT, WIDTH - 24);
        center(
                g,
                offer == null
                        ? "Предпросмотр · предметы не расходуются"
                        : free()
                                ? "Дары уже приняты · повтор бесплатный"
                                : "30 минут · дары спишутся при успехе",
                WIDTH / 2,
                176,
                MUTED,
                WIDTH - 24);
        g.pose().popMatrix();
        super.extractRenderState(g, mouseX, mouseY, delta);
        for (int i = 0; i < 3; i++)
            if (slots[i].isHovered()) {
                var gift = GIFTS[i];
                g.setComponentTooltipForNextFrame(
                        font,
                        List.of(
                                gift.stack.getHoverName(),
                                Component.literal(
                                                free()
                                                        ? "Повтор без подношений"
                                                        : owned(i) < gift.required.amount
                                                                ? "В инвентаре: "
                                                                        + owned(i)
                                                                        + " из "
                                                                        + gift.required.amount
                                                                : placed[i]
                                                                        ? "Нажмите, чтобы убрать"
                                                                        : "Нажмите, чтобы добавить")
                                        .withColor(0xe4c6ff)),
                        mouseX,
                        mouseY);
            }
    }
}

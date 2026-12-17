package com.diskree.achievetodo.client.render;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.UUID;
import java.util.function.BooleanSupplier;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

/** Client-only layout preview. Sample players and invitations never enter team state. */
final class TeamPreviewScreen extends Screen {
    private static final int WIDTH = 300, HEIGHT = 214;
    private static final int GREEN = 0xff9edb8a, LINE = 0xff55463c, INSET = 0xff201c1e;
    private static KeyMapping open;
    private final ItemStack boat = new ItemStack(Items.OAK_BOAT);
    private final ItemStack star = new ItemStack(Items.NETHER_STAR);
    private final ItemStack letter = new ItemStack(Items.PAPER);
    private boolean inTeam;
    private int x, y;

    static void register(BooleanSupplier hasTeam) {
        open = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.achievetodo.team_menu",
            InputConstants.KEY_K, KeyMapping.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.consumeClick()) {
                if (client.player != null && client.gui.screen() == null && client.gui.overlay() == null) {
                    client.gui.setScreen(new TeamPreviewScreen(hasTeam.getAsBoolean()));
                }
            }
        });
    }

    private TeamPreviewScreen(boolean inTeam) {
        super(Component.translatable("key.achievetodo.team_menu"));
        this.inTeam = inTeam;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (open.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void init() {
        x = (width - WIDTH) / 2;
        y = (height - HEIGHT) / 2;
        addRenderableWidget(Button.builder(Component.literal("×"), b -> onClose())
            .bounds(x + 270, y + 10, 20, 20).tooltip(Tooltip.create(Component.translatable("gui.close"))).build());
        action(11, inTeam ? "Пригласить" : "Создать команду", true);
        action(153, inTeam ? "Управление" : "Приглашения (1)", false);
        addRenderableWidget(Button.builder(Component.literal(inTeam ? "Показать соло" : "Показать команду"), b -> {
            inTeam = !inTeam;
            rebuildWidgets();
        }).bounds(x + 153, y + 194, 136, 20).build());
    }

    private void action(int left, String label, boolean primary) {
        var button = new Button(x + left, y + 154, 136, 22, Component.literal(label), b -> {}, labelSupplier -> labelSupplier.get()) {
            @Override
            protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
                int l = getX(), t = getY();
                int edge = isHoveredOrFocused() ? TEXT : primary ? 0xffffce80 : 0xff897565;
                g.fill(l, t, l + 136, t + 22, 0xff141214);
                g.fill(l + 1, t + 1, l + 135, t + 20, edge);
                g.fill(l + 2, t + 2, l + 134, t + 19, primary ? GOLD : 0xff43393a);
                g.centeredText(font, getMessage(), l + 68, t + 7, primary ? 0xff321e12 : TEXT);
            }
        };
        button.setTooltip(Tooltip.create(Component.literal("Макет · действие пока недоступно")));
        button.active = false;
        addRenderableWidget(button);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        panel(g, x, y, WIDTH, 186);
        g.fill(x + 3, y + 3, x + 297, y + 38, INSET);
        g.fill(x + 3, y + 38, x + 297, y + 39, LINE);
        if (inTeam) fox(g, x + 13, y + 12);
        else playerFace(g, x + 13, y + 12);
        g.text(font, inTeam ? "Foxes" : "Без команды", x + 37, y + 10, GOLD);
        g.text(font, inTeam ? "Ваша команда" : "Личный прогресс", x + 37, y + 22, MUTED);
        String status = inTeam ? "2 из 3 в сети" : "Соло";
        g.text(font, status, x + 260 - font.width(status), y + 16, inTeam ? GREEN : TEXT);
        g.fill(x + 148, y + 49, x + 149, y + 144, LINE);
        progress(g);
        if (inTeam) roster(g);
        else invitation(g);
        g.centeredText(font, "Макет · " + (inTeam ? "команда" : "соло"), x + 79, y + 200, TEXT);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void progress(GuiGraphicsExtractor g) {
        int l = x + 13;
        g.text(font, inTeam ? "Общий прогресс" : "Мой прогресс", l, y + 49, GOLD);
        g.item(star, l, y + 65);
        g.text(font, "147 достижений", l + 21, y + 69, TEXT);
        g.fill(l, y + 87, l + 123, y + 93, 0xff594b40);
        g.fill(l, y + 87, l + 98, y + 93, GOLD);
        g.fill(l, y + 87, l + 98, y + 88, 0xffffd991);
        g.text(font, "Следующая цель", l, y + 105, MUTED);
        g.fill(l, y + 118, l + 123, y + 145, INSET);
        g.item(boat, l + 5, y + 123);
        g.text(font, "Лодки", l + 27, y + 122, TEXT);
        g.text(font, "Ещё 3 до 150", l + 27, y + 133, GOLD);
    }

    private void playerFace(GuiGraphicsExtractor g, int left, int top) {
        if (minecraft.player != null) {
            PlayerFaceExtractor.extractRenderState(g, minecraft.player.getSkin(), left, top, 16);
        }
    }

    private void roster(GuiGraphicsExtractor g) {
        g.text(font, "Участники", x + 160, y + 49, GOLD);
        member(g, 0, minecraft.player == null ? "Вы" : minecraft.player.getScoreboardName(), "Лидер · вы", true);
        member(g, 1, "FoxBeta", "Участник", true);
        member(g, 2, "Ember", "Не в сети", false);
    }

    private void member(GuiGraphicsExtractor g, int index, String name, String role, boolean online) {
        int l = x + 160, t = y + 63 + index * 28;
        if (index == 0) playerFace(g, l, t + 5);
        else PlayerFaceExtractor.extractRenderState(g, DefaultPlayerSkin.get(new UUID(0, index)), l, t + 5, 16);
        g.text(font, fit(font, name, 95), l + 22, t + 3, online ? TEXT : MUTED);
        g.text(font, role, l + 22, t + 14, index == 0 ? GOLD : MUTED);
        g.fill(l + 121, t + 10, l + 126, t + 15, online ? GREEN : 0xff887e78);
        if (index < 2) g.fill(l, t + 26, l + 127, t + 27, LINE);
    }

    private void invitation(GuiGraphicsExtractor g) {
        int l = x + 160;
        g.text(font, "Приглашения", l, y + 49, GOLD);
        g.fill(l, y + 64, l + 128, y + 96, INSET);
        g.item(letter, l + 5, y + 72);
        g.text(font, "Foxes", l + 27, y + 70, TEXT);
        g.text(font, "От FoxBeta", l + 27, y + 82, MUTED);
        g.text(font, "Играйте вместе,", l, y + 108, TEXT);
        g.text(font, "делитесь прогрессом", l, y + 121, TEXT);
        g.text(font, "и открывайте навыки.", l, y + 134, TEXT);
    }
}

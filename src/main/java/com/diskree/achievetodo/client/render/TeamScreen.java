package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.networking.c2s.TeamRequest;
import com.diskree.achievetodo.networking.c2s.TeamRequest.Action;
import com.diskree.achievetodo.networking.s2c.TeamView;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import com.diskree.achievetodo.together.Team;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class TeamScreen extends Screen {
    private enum Page {
        HOME,
        CREATE,
        RENAME,
        INVITATION,
        PLAYERS,
        MANAGE,
        MEMBER,
        CONFIRM
    }

    private static final int WIDTH = 300, HEIGHT = 214;
    private static final int GREEN = 0xff9edb8a,
            RED = 0xffff8777,
            LINE = 0xff55463c,
            INSET = 0xff201c1e;
    private static final int MANAGE_ROW = 74, ROW_STEP = 25;
    private static KeyMapping open;
    private static int sequence;
    private final ItemStack star = new ItemStack(Items.NETHER_STAR);
    private final ItemStack letter = new ItemStack(Items.PAPER);
    private AbilityType iconFor;
    private ItemStack goalIcon;
    private int x, y, offset, pending, ticks;
    private float scale;
    private TeamView view;
    private Page page = Page.HOME;
    private Person selected;
    private Action confirmation, sent;
    private EditBox input;
    private String draft = "", status = "";
    private int color = MUTED;

    static void register() {
        open =
                KeyMappingHelper.registerKeyMapping(
                        new KeyMapping(
                                "key.achievetodo.team_menu",
                                InputConstants.KEY_K,
                                KeyMapping.Category.MISC));
        ClientPlayNetworking.registerGlobalReceiver(
                TeamView.ID,
                (msg, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            if (ctx.client().gui.screen()
                                                    instanceof TeamScreen screen)
                                                screen.receive(msg);
                                        }));
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    while (open.consumeClick()) {
                        if (client.player != null
                                && client.gui.screen() == null
                                && client.gui.overlay() == null)
                            client.gui.setScreen(new TeamScreen());
                    }
                });
    }

    private TeamScreen() {
        super(Component.translatable("key.achievetodo.team_menu"));
    }

    // Detached view for filming. Never installed as the current screen or sent input.
    private boolean filming;

    static TeamScreen forTrailer(int width, int height) {
        var screen = new TeamScreen();
        screen.filming = true;
        var player = screen.minecraft.player;
        var members =
                java.util.List.of(
                        new Person(player.getUUID(), player.getScoreboardName(), true, true),
                        new Person(new java.util.UUID(0, 2), "Ember", false, true),
                        new Person(new java.util.UUID(0, 4), "Rowan", false, true));
        screen.view =
                new TeamView(
                        0, true, "", "preview", "Foxes", members, "", "", "", java.util.List.of());
        screen.width = width;
        screen.height = height;
        screen.init();
        return screen;
    }

    private boolean joined() {
        return view != null && !view.teamId().isEmpty();
    }

    private boolean self(Person p) {
        return minecraft.player != null && p.id().equals(minecraft.player.getUUID());
    }

    private boolean leader() {
        return view.members().stream().anyMatch(p -> self(p) && p.leader());
    }

    private void send(Action action, String value) {
        ticks = 0;
        if (!ClientPlayNetworking.canSend(TeamRequest.ID)) {
            status = "Обновите мод на сервере";
            color = RED;
            return;
        }
        pending = ++sequence;
        sent = action;
        ClientPlayNetworking.send(
                new TeamRequest(pending, action, joined() ? view.teamId() : "", value));
    }

    private boolean changing() {
        return pending != 0 && sent != Action.VIEW && sent != Action.PLAYERS;
    }

    private void receive(TeamView next) {
        if (next.sequence() != pending) return;
        boolean changed =
                view == null
                        || !view.teamId().equals(next.teamId())
                        || !view.members().equals(next.members())
                        || !view.name().equals(next.name());
        boolean newInvite = view != null && !view.token().equals(next.token());
        boolean redraw = changed || newInvite || !view.candidates().equals(next.candidates());
        boolean submitted = changing();
        pending = 0;
        view = next;
        if (submitted) {
            status = next.message();
            color = next.ok() ? GREEN : RED;
        }
        // Never reuse a confirmation for a replacement invitation.
        boolean reviewingInvite =
                page == Page.INVITATION || (page == Page.CONFIRM && confirmation == Action.ACCEPT);
        if (changed || (submitted && next.ok()) || (reviewingInvite && newInvite)) {
            page = Page.HOME;
            offset = 0;
        }
        if (redraw || submitted) rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (++ticks >= 160 && pending != 0) {
            pending = 0;
            status = "Сервер не ответил. Обновляем данные…";
            color = RED;
            page = Page.HOME;
            rebuildWidgets();
        }
        if (pending == 0
                && ticks >= 60
                && (page == Page.HOME
                        || page == Page.PLAYERS
                        || page == Page.INVITATION
                        || page == Page.MANAGE
                        || page == Page.MEMBER
                        || page == Page.CONFIRM))
            send(page == Page.PLAYERS ? Action.PLAYERS : Action.VIEW, "");
    }

    private void back() {
        navigate(
                switch (page) {
                    case MEMBER, RENAME -> Page.MANAGE;
                    case CONFIRM ->
                            switch (confirmation) {
                                case ACCEPT -> Page.INVITATION;
                                case LEAVE -> Page.MANAGE;
                                default -> Page.MEMBER;
                            };
                    default -> Page.HOME;
                });
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && page != Page.HOME) {
            back();
            return true;
        }
        if (input == null && open.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    private void navigate(Page target) {
        if (changing()) return;
        page = target;
        status = "";
        offset = 0;
        draft = page == Page.RENAME ? view.name() : "";
        if (page == Page.PLAYERS) send(Action.PLAYERS, "");
        rebuildWidgets();
    }

    private void confirm(Action action) {
        confirmation = action;
        navigate(Page.CONFIRM);
    }

    private int scaled(int units) {
        return Math.round(units * scale);
    }

    @Override
    protected void init() {
        scale = Math.min(1.3f, Math.min((width - 12f) / WIDTH, (height - 12f) / HEIGHT));
        x = (width - scaled(WIDTH)) / 2;
        y = (height - scaled(HEIGHT)) / 2;
        input = null;
        addRenderableWidget(
                Button.builder(Component.literal("×"), b -> onClose())
                        .bounds(x + scaled(270), y + scaled(10), scaled(20), scaled(20))
                        .build());
        if (view == null) {
            if (pending == 0) send(Action.VIEW, "");
            return;
        }
        if (page != Page.HOME) button(153, 154, 136, "Назад", false, this::back);
        switch (page) {
            case HOME -> {
                button(
                        132,
                        9,
                        50,
                        "Таймер",
                        false,
                        () -> {
                            var connection = minecraft.getConnection();
                            if (connection != null) connection.sendCommand("together timer");
                            onClose();
                        });
                if (joined()) {
                    boolean full = view.members().size() >= Team.MAX_MEMBERS;
                    button(
                                            11,
                                            154,
                                            136,
                                            full ? "Команда полна" : "Пригласить",
                                            true,
                                            () -> navigate(Page.PLAYERS))
                                    .active =
                            leader() && !full;
                    button(153, 154, 136, "Управление", false, () -> navigate(Page.MANAGE));
                } else {
                    button(11, 154, 136, "Создать команду", true, () -> navigate(Page.CREATE));
                    boolean invited = !view.token().isEmpty();
                    button(
                                            153,
                                            154,
                                            136,
                                            invited ? "Приглашения (1)" : "Приглашения (0)",
                                            false,
                                            () -> navigate(Page.INVITATION))
                                    .active =
                            invited;
                }
            }
            case CREATE, RENAME -> {
                input =
                        addRenderableWidget(
                                new EditBox(
                                        font,
                                        x + scaled(65),
                                        y + scaled(79),
                                        scaled(170),
                                        scaled(21),
                                        Component.literal("Название команды")));
                input.setMaxLength(5);
                input.setValue(draft);
                var submit =
                        button(
                                11,
                                154,
                                136,
                                page == Page.CREATE ? "Создать" : "Сохранить",
                                true,
                                () ->
                                        send(
                                                page == Page.CREATE ? Action.CREATE : Action.RENAME,
                                                draft));
                input.setResponder(
                        value -> {
                            draft = value;
                            submit.active = value.matches("[a-zA-Z]{1,5}");
                        });
                submit.active = draft.matches("[a-zA-Z]{1,5}");
                setInitialFocus(input);
            }
            case INVITATION -> {
                button(11, 154, 136, "Вступить", true, () -> confirm(Action.ACCEPT));
                button(82, 108, 136, "Отклонить", false, () -> send(Action.DECLINE, view.token()));
            }
            case PLAYERS -> {
                int size = view.candidates().size();
                if (offset >= size) offset = 0;
                for (int i = offset; i < Math.min(offset + 4, size); i++) {
                    var p = view.candidates().get(i);
                    button(
                            181,
                            44 + (i - offset) * 26,
                            106,
                            "Пригласить",
                            true,
                            () -> send(Action.INVITE, p.id().toString()));
                }
                if (size > 4) {
                    button(11, 154, 61, "<", false, () -> shift(-4)).active = offset > 0;
                    button(78, 154, 61, ">", false, () -> shift(4)).active = offset + 4 < size;
                }
            }
            case MANAGE -> {
                if (leader()) {
                    button(11, MANAGE_ROW, 136, "Переименовать", true, () -> navigate(Page.RENAME));
                    int row = 0;
                    for (var p : view.members())
                        if (!self(p)) {
                            button(
                                    153,
                                    MANAGE_ROW + row++ * ROW_STEP,
                                    136,
                                    fit(font, p.name(), 124),
                                    false,
                                    () -> {
                                        selected = p;
                                        navigate(Page.MEMBER);
                                    });
                        }
                }
                button(11, 154, 136, "Выйти из команды", false, () -> confirm(Action.LEAVE));
            }
            case MEMBER -> {
                button(11, 87, 136, "Передать лидерство", true, () -> confirm(Action.TRANSFER));
                button(153, 87, 136, "Исключить", false, () -> confirm(Action.KICK));
            }
            case CONFIRM ->
                    button(
                            11,
                            154,
                            136,
                            "Подтвердить",
                            true,
                            () ->
                                    send(
                                            confirmation,
                                            switch (confirmation) {
                                                case ACCEPT -> view.token();
                                                case LEAVE -> "";
                                                default -> selected.id().toString();
                                            }));
        }
    }

    private void shift(int amount) {
        offset += amount;
        rebuildWidgets();
    }

    private Button button(int left, int top, int w, String label, boolean primary, Runnable press) {
        return addRenderableWidget(
                new Button(
                        x + scaled(left),
                        y + scaled(top),
                        scaled(w),
                        scaled(22),
                        Component.literal(label),
                        b -> {
                            if (!changing()) press.run();
                        },
                        supplier -> supplier.get()) {
                    @Override
                    protected void extractContents(
                            GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
                        g.pose().pushMatrix();
                        g.pose().translate(getX(), getY());
                        g.pose().scale(scale, scale);
                        boolean gold = active && primary;
                        boolean hover = active && isHoveredOrFocused();
                        int edge = !active ? LINE : hover ? TEXT : gold ? GOLD : 0xff897565;
                        int amber = hover ? 0xff975415 : 0xff80400e;
                        g.fill(0, 0, w, 22, 0xff141214);
                        g.fill(1, 1, w - 1, 20, edge);
                        g.fill(2, 2, w - 2, 19, !active ? INSET : gold ? amber : 0xff43393a);
                        int labelX = (w - font.width(getMessage())) / 2;
                        g.text(font, getMessage(), labelX, 7, active ? TEXT : 0xffb0a49c, false);
                        g.pose().popMatrix();
                    }
                });
    }

    private String heading() {
        return switch (page) {
            case HOME -> joined() ? view.name() : "Без команды";
            case CREATE -> "Создание команды";
            case RENAME -> "Новое название";
            case INVITATION -> "Приглашение в " + view.inviteTeam();
            case PLAYERS -> "Пригласить игрока";
            case MANAGE -> "Управление";
            case MEMBER -> selected.name();
            case CONFIRM -> "Подтверждение";
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, WIDTH, 186);
        g.fill(3, 3, 297, 38, INSET);
        g.fill(3, 38, 297, 39, LINE);
        if (joined()) fox(g, 13, 12);
        else if (minecraft.player != null)
            PlayerFaceExtractor.extractRenderState(g, minecraft.player.getSkin(), 13, 12, 16);
        g.text(font, fit(font, heading(), 210), 37, 10, GOLD);
        String subtitle =
                joined()
                        ? (page == Page.HOME ? "Ваша команда" : "Команда · " + view.name())
                        : "Личный прогресс";
        g.text(font, subtitle, 37, 22, MUTED);
        if (view != null) drawPage(g);
        String feedback = changing() || (view == null && pending != 0) ? "Загрузка…" : status;
        if (!feedback.isEmpty()) {
            var lines = font.split(Component.literal(feedback), 286);
            for (int i = 0; i < Math.min(2, lines.size()); i++)
                g.centeredText(font, lines.get(i), 150, 191 + i * 11, changing() ? MUTED : color);
        }
        g.pose().popMatrix();
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void drawPage(GuiGraphicsExtractor g) {
        switch (page) {
            case HOME -> {
                String online =
                        joined()
                                ? view.members().stream().filter(Person::online).count()
                                        + " из "
                                        + view.members().size()
                                        + " в сети"
                                : "Соло";
                g.text(font, online, 260 - font.width(online), 16, joined() ? GREEN : TEXT);
                g.fill(148, 49, 149, 144, LINE);
                if (filming) progress(g, 42, 44, 0f, AbilityType.GET_INTO_BOAT);
                else progress(g, progressCount(), threshold(), fraction(), nextAbility());
                if (joined()) {
                    g.text(font, "Участники", 160, 49, GOLD);
                    int row = 0;
                    for (var p : view.members()) {
                        int t = 62 + 22 * row++;
                        face(g, p, 160, t + 2);
                        g.text(
                                font,
                                fit(font, p.name(), 95),
                                182,
                                t + 1,
                                p.online() ? TEXT : MUTED);
                        String role = p.leader() ? "Лидер" : "Участник";
                        g.text(
                                font,
                                role + (self(p) ? " · вы" : p.online() ? "" : " · офлайн"),
                                182,
                                t + 11,
                                p.leader() ? GOLD : MUTED);
                        g.fill(281, t + 8, 286, t + 13, p.online() ? GREEN : 0xff887e78);
                    }
                } else {
                    g.text(font, "Приглашения", 160, 49, GOLD);
                    g.fill(160, 64, 288, 96, INSET);
                    g.item(letter, 165, 72);
                    if (view.token().isEmpty()) g.text(font, "Пока нет", 187, 76, MUTED);
                    else {
                        g.text(font, view.inviteTeam(), 187, 70, TEXT);
                        g.text(font, fit(font, "От " + view.inviter(), 98), 187, 82, MUTED);
                    }
                    g.text(font, "Играйте вместе,", 160, 108, TEXT);
                    g.text(font, "делитесь прогрессом", 160, 121, TEXT);
                    g.text(font, "и открывайте навыки.", 160, 134, TEXT);
                }
            }
            case CREATE, RENAME -> {
                line(g, 56, "От 1 до 5 латинских букв", TEXT);
                line(
                        g,
                        117,
                        page == Page.CREATE
                                ? "Ваши достижения сохранятся"
                                : "Прогресс команды сохранится",
                        MUTED);
            }
            case INVITATION -> {
                line(g, 57, "Вас приглашает " + view.inviter(), GOLD);
                line(g, 78, "Ваш прогресс заменится командным.", TEXT);
            }
            case PLAYERS -> {
                if (view.candidates().isEmpty())
                    line(g, 90, pending == 0 ? "Нет доступных игроков" : "Загрузка…", MUTED);
                for (int i = offset; i < Math.min(offset + 4, view.candidates().size()); i++) {
                    var p = view.candidates().get(i);
                    int t = 47 + (i - offset) * 26;
                    face(g, p, 15, t);
                    g.text(font, fit(font, p.name(), 138), 37, t + 4, TEXT);
                }
            }
            case MANAGE -> {
                if (leader()) {
                    g.fill(149, 46, 150, 146, LINE);
                    g.centeredText(font, "Команда", 79, 46, GOLD);
                    g.centeredText(font, "Участники", 221, 46, GOLD);
                    g.centeredText(font, "Вы лидер команды", 79, 59, MUTED);
                    g.centeredText(
                            font,
                            view.members().size() == 1 ? "Только вы" : "Выберите игрока",
                            221,
                            59,
                            MUTED);
                } else line(g, 87, "Составом управляет лидер команды", MUTED);
            }
            case MEMBER -> line(g, 59, selected.online() ? "В сети" : "Не в сети", MUTED);
            case CONFIRM -> {
                switch (confirmation) {
                    case ACCEPT -> {
                        line(g, 63, "Вступить в " + view.inviteTeam() + "?", GOLD);
                        line(g, 88, "Командные достижения заменят ваши.", RED);
                    }
                    case TRANSFER -> {
                        line(g, 63, "Передать лидерство " + selected.name() + "?", GOLD);
                        line(g, 88, "Вы станете обычным участником.", TEXT);
                    }
                    case LEAVE, KICK -> {
                        boolean leave = confirmation == Action.LEAVE;
                        line(
                                g,
                                54,
                                leave ? "Выйти из команды?" : "Исключить " + selected.name() + "?",
                                GOLD);
                        line(
                                g,
                                77,
                                leave ? "Ваш прогресс сбросится." : "Прогресс игрока сбросится.",
                                RED);
                        line(g, 94, "После выхода час нельзя вступать в команды", TEXT);
                        line(g, 106, "или создавать свою.", TEXT);
                        if (leave && leader())
                            line(
                                    g,
                                    128,
                                    view.members().size() == 1
                                            ? "Пустая команда будет распущена."
                                            : "Лидерство перейдёт старшему участнику.",
                                    MUTED);
                    }
                    default -> throw new IllegalStateException();
                }
            }
        }
    }

    private void line(GuiGraphicsExtractor g, int top, String text, int tint) {
        g.centeredText(font, fit(font, text, 280), 150, top, tint);
    }

    private void face(GuiGraphicsExtractor g, Person p, int left, int top) {
        var connection = minecraft.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(p.id());
        PlayerFaceExtractor.extractRenderState(
                g, info == null ? DefaultPlayerSkin.get(p.id()) : info.getSkin(), left, top, 16);
    }

    private void progress(
            GuiGraphicsExtractor g, int score, int next, float progress, AbilityType target) {
        g.text(font, joined() ? "Общий прогресс" : "Мой прогресс", 13, 49, GOLD);
        g.item(star, 13, 65);
        g.text(font, score < 0 ? "…" : "Достижения · " + score, 34, 69, TEXT);
        g.fill(13, 87, 136, 93, 0xff594b40);
        int right = 13 + Math.round(123 * progress);
        g.fill(13, 87, right, 93, GOLD);
        g.fill(13, 87, right, 88, 0xffffd991);
        g.text(font, "Следующая цель", 13, 105, MUTED);
        g.fill(13, 118, 136, 145, INSET);
        if (target == null) {
            g.text(font, score < 0 ? "Загрузка…" : "Все цели пройдены", 18, 127, TEXT);
        } else {
            if (iconFor != target) {
                iconFor = target;
                var icon = target.getIcon();
                goalIcon = icon == null ? star : new ItemStack(icon);
            }
            g.item(goalIcon, 18, 123);
            g.text(font, fit(font, target.getTitle().getString(), 94), 40, 122, TEXT);
            g.text(font, "Ещё " + (next - score) + " до " + next, 40, 133, GOLD);
        }
    }
}

package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.networking.c2s.TeamRequest;
import com.diskree.achievetodo.networking.c2s.TeamRequest.Action;
import com.diskree.achievetodo.networking.s2c.ContributionView;
import com.diskree.achievetodo.networking.s2c.RevivalView;
import com.diskree.achievetodo.networking.s2c.TeamView;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import com.diskree.achievetodo.together.Crest;
import com.diskree.achievetodo.together.Relic;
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
        ALTAR,
        CREATE,
        RENAME,
        INVITATION,
        PLAYERS,
        MANAGE,
        MEMBER,
        RITUAL,
        OFFER,
        REVIVED,
        CONFIRM
    }

    private static final int WIDTH = 320, HEIGHT = 208;
    private static final int GREEN = 0xff9edb8a,
            RED = 0xffff8777,
            LINE = 0xff55463c,
            INSET = 0xff201c1e;
    private static final int MANAGE_ROW = 80, ROW_STEP = 27;

    private static java.util.function.Supplier<Screen> previewRequested;
    private static KeyMapping open;
    private static int sequence;
    private final ItemStack star = new ItemStack(Items.NETHER_STAR);

    private AbilityType iconFor;
    private ItemStack goalIcon;
    private int x, y, offset, pending, ticks;
    private float scale;
    private TeamView view;
    private ContributionView contributions;
    private RevivalView revival;
    private Ritual ritual;
    private long revivedAt;
    private Page page = Page.HOME;
    private Person selected;
    private Action confirmation, sent;
    private EditBox input;
    private String draft = "", status = "";
    private int color = MUTED;

    static void register() {
        RankingScreen.register();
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
        ClientPlayNetworking.registerGlobalReceiver(
                ContributionView.ID,
                (msg, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            if (ctx.client().gui.screen()
                                                    instanceof TeamScreen screen)
                                                screen.receiveContributions(msg);
                                        }));
        ClientPlayNetworking.registerGlobalReceiver(
                RevivalView.ID,
                (msg, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            if (ctx.client().gui.screen()
                                                    instanceof TeamScreen screen)
                                                screen.receiveRevival(msg);
                                        }));
        ClientTickEvents.END_CLIENT_TICK.register(
                client -> {
                    if (previewRequested != null) {
                        var factory = previewRequested;
                        previewRequested = null;
                        if (client.player != null && client.gui.screen() == null)
                            client.gui.setScreen(factory.get());
                    }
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

    private int altarHearts;
    private boolean atAltar, fromAltar, blessed;

    static void altar(int hearts, boolean used) {
        var client = net.minecraft.client.Minecraft.getInstance();
        if (client.player == null || client.gui.screen() != null) return;
        var screen = new TeamScreen();
        screen.altarHearts = hearts;
        screen.blessed = used;
        screen.atAltar = true;
        screen.fromAltar = true;
        client.gui.setScreen(screen);
    }

    private boolean preview;
    private long opened = System.nanoTime();

    static int previewAltar() {
        return preview(
                () -> {
                    var screen = new TeamScreen();
                    screen.sample(true);
                    screen.fromAltar = true;
                    screen.altarHearts = screen.revival.hearts();
                    screen.page = Page.ALTAR;
                    return screen;
                });
    }

    private boolean canDonate() {
        return preview || fromAltar || (revival != null && revival.remoteRitual());
    }

    private void chooseAlly(Person member) {
        selected = member;
        ritual = new Ritual(revival);
        if (!canDonate()) ritual.free = true;
        navigate(Page.RITUAL);
    }

    static int previewRevival() {
        return preview(
                () -> {
                    var screen = new TeamScreen();
                    screen.sample(true);
                    screen.selected = screen.view.members().get(2);
                    screen.ritual = new Ritual(screen.revival);
                    screen.page = Page.RITUAL;
                    return screen;
                });
    }

    static int preview() {
        return preview(
                () -> {
                    var screen = new TeamScreen();
                    screen.sample(false);
                    return screen;
                });
    }

    static int preview(java.util.function.Supplier<Screen> factory) {
        Trailer.stop();
        stopDemo();
        previewRequested = factory;
        return 1;
    }

    private void sample(boolean inTeam) {
        preview = true;
        revival =
                inTeam
                        ? new RevivalView(
                                0,
                                0,
                                8,
                                Relic.LIFE.bit()
                                        | Relic.WARDEN.bit()
                                        | Relic.MEDAL.bit()
                                        | Relic.STONE.bit()
                                        | Relic.ICE.bit(),
                                java.util.List.of(-1, -1, 0))
                        : null;
        contributions = inTeam ? new ContributionView(0, java.util.List.of(21, 14, 7), 0, 0) : null;
        opened = System.nanoTime();
        var player = minecraft.player;

        var members =
                java.util.List.of(
                        new Person(player.getUUID(), player.getScoreboardName(), true, true),
                        new Person(new java.util.UUID(0, 2), "Ember", false, true),
                        new Person(new java.util.UUID(0, 4), "Rowan", false, false));
        view =
                inTeam
                        ? new TeamView(
                                0,
                                true,
                                "",
                                "preview",
                                "Foxes",
                                members,
                                "",
                                "",
                                "",
                                java.util.List.of(
                                        new Person(new java.util.UUID(0, 5), "Hazel", false, true),
                                        new Person(
                                                new java.util.UUID(0, 6), "NorthWind", false, true),
                                        new Person(new java.util.UUID(0, 7), "Birch", false, true),
                                        new Person(new java.util.UUID(0, 8), "Copper", false, true),
                                        new Person(
                                                new java.util.UUID(0, 9), "Juniper", false, true)))
                        : new TeamView(
                                0,
                                true,
                                "",
                                "",
                                "",
                                java.util.List.of(),
                                "Foxes",
                                "Ember",
                                "sample",
                                java.util.List.of());
    }

    static TeamScreen forTrailer(int width, int height) {
        var screen = new TeamScreen();
        screen.sample(true);
        screen.revival = null;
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
        if (preview) {
            if (action != Action.PLAYERS) {
                status = "Предпросмотр · изменения не сохраняются";
                color = MUTED;
            }
            return;
        }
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

    void saveCrest(Crest crest) {
        send(Action.CREST, crest.encode());
    }

    private void drawCrest(GuiGraphicsExtractor g, int x, int y) {
        if (preview || !hasCrest(view.teamId())) fox(g, x + 2, y + 2);
        else HeraldryArt.draw(g, crestPixels(), x, y, 1);
    }

    private boolean changing() {
        return pending != 0 && sent != Action.VIEW && sent != Action.PLAYERS;
    }

    private void receiveContributions(ContributionView next) {
        if (!preview
                && joined()
                && next.sequence() == view.sequence()
                && next.points().size() == view.members().size()) contributions = next;
    }

    private int delay(int slot) {
        return revival == null || slot < 0 || slot >= revival.delays().size()
                ? -1
                : revival.delays().get(slot);
    }

    private void receiveRevival(RevivalView next) {
        if (preview
                || !joined()
                || view.sequence() != next.sequence()
                || view.members().size() != next.delays().size()) return;
        var old = revival;
        revival = next;
        if (fromAltar) altarHearts = next.hearts();
        if (page == Page.RITUAL || page == Page.OFFER) {
            if (delay(view.members().indexOf(selected)) < 0
                    || old == null
                    || old.start() != next.start()) {
                navigate(fromAltar ? Page.ALTAR : Page.HOME);
                return;
            }
            if (next.hearts() != old.hearts() || next.mask() != old.mask()) {
                chooseAlly(selected);
                status = "Ресурсы изменились. Проверьте стоимость.";
                color = MUTED;
                return;
            }
        }
        if ((page == Page.HOME || page == Page.ALTAR)
                && (old == null
                        || !next.delays().equals(old.delays())
                        || next.hearts() != old.hearts())) rebuildWidgets();
    }

    private void receive(TeamView next) {
        if (preview || next.sequence() != pending) return;
        boolean changed =
                view == null
                        || !view.teamId().equals(next.teamId())
                        || !view.members().equals(next.members())
                        || !view.name().equals(next.name());
        boolean newInvite = view != null && !view.token().equals(next.token());
        boolean redraw = changed || newInvite || !view.candidates().equals(next.candidates());
        boolean submitted = changing();
        pending = 0;
        if (changed) {
            contributions = null;
            revival = null;
        }
        view = next;
        if (submitted) {
            status = next.message();
            color = next.ok() ? GREEN : RED;
        }
        // Never reuse a confirmation for a replacement invitation.
        boolean reviewingInvite =
                page == Page.INVITATION || (page == Page.CONFIRM && confirmation == Action.ACCEPT);
        if (changed || (submitted && next.ok()) || (reviewingInvite && newInvite)) {
            page = fromAltar ? Page.ALTAR : Page.HOME;
            offset = 0;
        }
        if (atAltar) {
            atAltar = false;
            page = Page.ALTAR;
        }
        if (submitted
                && (sent == Action.BLESS
                        || sent == Action.ANGEL_PREVIEW
                        || (fromAltar && sent == Action.REVIVE))
                && next.ok()) {
            onClose();
            return;
        }
        if (submitted && sent == Action.REVIVE && next.ok()) {
            page = Page.REVIVED;
            revivedAt = now();
        }
        if (redraw || submitted) rebuildWidgets();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (preview) return;
        if (++ticks >= 160 && pending != 0) {
            pending = 0;
            status = "Сервер не ответил. Обновляем данные…";
            color = RED;
            page = fromAltar ? Page.ALTAR : Page.HOME;
            rebuildWidgets();
        }
        if (pending == 0
                && ticks >= 60
                && (page == Page.HOME
                        || page == Page.ALTAR
                        || page == Page.PLAYERS
                        || page == Page.INVITATION
                        || page == Page.MANAGE
                        || page == Page.MEMBER
                        || page == Page.RITUAL
                        || page == Page.OFFER
                        || page == Page.CONFIRM))
            send(page == Page.PLAYERS ? Action.PLAYERS : Action.VIEW, "");
    }

    private void back() {
        if (page == Page.ALTAR) {
            onClose();
            return;
        }
        navigate(
                switch (page) {
                    case MEMBER, RENAME -> Page.MANAGE;
                    case OFFER -> Page.RITUAL;
                    case RITUAL, REVIVED -> fromAltar ? Page.ALTAR : Page.HOME;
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
        if (preview && page == Page.HOME && event.key() == InputConstants.KEY_SPACE) {
            status = "";
            sample(!joined());
            rebuildWidgets();
            return true;
        }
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
        scale = Math.min(1.3f, Math.min((width - 12f) / WIDTH, (height - 8f) / (HEIGHT + 24)));
        x = (width - scaled(WIDTH)) / 2;
        y = (height - scaled(HEIGHT + 24)) / 2;
        input = null;
        button(288, 13, 22, "×", false, this::onClose);
        if (view == null) {
            if (pending == 0) send(Action.VIEW, "");
            return;
        }
        // Keep confirmation away from the original Leave and Join click targets.
        if (page != Page.HOME)
            button(
                    page == Page.CONFIRM || page == Page.OFFER ? 10 : 164,
                    176,
                    146,
                    page == Page.ALTAR
                            ? "Закрыть"
                            : page == Page.REVIVED && !fromAltar ? "В команду" : "Назад",
                    false,
                    this::back);
        switch (page) {
            case ALTAR -> {
                boolean canHeal = !blessed && altarHearts > 0 && altarHearts < 10;
                if (!preview && minecraft.player != null && minecraft.player.isCreative())
                    button(
                            10,
                            176,
                            146,
                            "Показать ритуал",
                            true,
                            () -> send(Action.ANGEL_PREVIEW, ""));
                else
                    button(
                                            10,
                                            176,
                                            146,
                                            "Вернуть сердце",
                                            true,
                                            () -> {
                                                if (preview) {
                                                    blessed = true;
                                                    altarHearts++;
                                                    revival =
                                                            new RevivalView(
                                                                    0,
                                                                    0,
                                                                    altarHearts,
                                                                    revival.mask(),
                                                                    revival.delays());
                                                    rebuildWidgets();
                                                } else send(Action.BLESS, "");
                                            })
                                    .active =
                            canHeal;
                int row = 0;
                for (int i = 0; i < view.members().size(); i++) {
                    var member = view.members().get(i);
                    int left = delay(i);
                    if (left < 0 || self(member)) continue;
                    String label =
                            left == 0
                                    ? member.name()
                                    : fit(font, member.name(), 79)
                                            + "  "
                                            + String.format(
                                                    java.util.Locale.ROOT,
                                                    "%02d:%02d",
                                                    left / 60,
                                                    left % 60);
                    button(171, 78 + row++ * 24, 132, label, left == 0, () -> chooseAlly(member))
                                    .active =
                            left == 0;
                }
            }
            case HOME -> {
                button(
                        185,
                        13,
                        51,
                        "Рейтинг",
                        false,
                        () -> {
                            pending = 0;
                            ticks = 60; // Refresh membership as soon as the player returns.
                            minecraft.gui.setScreen(new RankingScreen(this, preview));
                        });
                button(
                        239,
                        13,
                        45,
                        "Таймер",
                        false,
                        () -> {
                            if (preview) return;
                            var connection = minecraft.getConnection();
                            if (connection != null) connection.sendCommand("together timer");
                            onClose();
                        });
                if (joined()) {
                    for (int i = 0; i < view.members().size(); i++) {
                        var member = view.members().get(i);
                        int left = delay(i);
                        if (left < 0 || self(member)) continue;
                        String label =
                                left == 0
                                        ? "Вернуть"
                                        : String.format(
                                                java.util.Locale.ROOT,
                                                "%02d:%02d",
                                                left / 60,
                                                left % 60);
                        button(
                                                246,
                                                73 + i * 23,
                                                59,
                                                label,
                                                true,
                                                () -> {
                                                    chooseAlly(member);
                                                })
                                        .active =
                                left == 0;
                    }
                    boolean full = view.members().size() >= Team.MAX_MEMBERS;
                    button(
                                            10,
                                            176,
                                            146,
                                            full ? "Команда полна" : "Пригласить",
                                            true,
                                            () -> navigate(Page.PLAYERS))
                                    .active =
                            leader() && !full;
                    button(164, 176, 146, "Управление", false, () -> navigate(Page.MANAGE));
                } else {
                    button(10, 176, 146, "Создать команду", true, () -> navigate(Page.CREATE));
                    boolean invited = !view.token().isEmpty();
                    button(
                                            164,
                                            176,
                                            146,
                                            invited ? "Посмотреть" : "Приглашения",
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
                                        x + scaled(75),
                                        y + scaled(92),
                                        scaled(170),
                                        scaled(21),
                                        Component.literal("Название команды")));
                input.setMaxLength(5);
                input.setValue(draft);
                var submit =
                        button(
                                10,
                                176,
                                146,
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
                button(10, 176, 146, "Вступить", true, () -> confirm(Action.ACCEPT));
                button(87, 136, 146, "Отклонить", false, () -> send(Action.DECLINE, view.token()));
            }
            case PLAYERS -> {
                int size = view.candidates().size();
                if (offset >= size) offset = 0;
                for (int i = offset; i < Math.min(offset + 4, size); i++) {
                    var p = view.candidates().get(i);
                    button(
                            194,
                            56 + (i - offset) * ROW_STEP,
                            106,
                            "Пригласить",
                            true,
                            () -> send(Action.INVITE, p.id().toString()));
                }
                if (size > 4) {
                    button(10, 176, 42, "<", false, () -> shift(-4)).active = offset > 0;
                    button(114, 176, 42, ">", false, () -> shift(4)).active = offset + 4 < size;
                }
            }
            case MANAGE -> {
                if (leader()) {
                    button(15, 131, 91, "Переименовать", true, () -> navigate(Page.RENAME));
                    button(
                            108,
                            131,
                            43,
                            "Герб",
                            false,
                            () -> {
                                if (preview) minecraft.gui.setScreen(new HeraldryScreen());
                                else if (hasCrest(view.teamId()))
                                    minecraft.gui.setScreen(
                                            new HeraldryScreen(this, view.name(), currentCrest()));
                                else {
                                    status = "Герб пока недоступен";
                                    color = RED;
                                }
                            });
                    int row = 0;
                    for (var p : view.members())
                        if (!self(p)) {
                            button(
                                    194,
                                    MANAGE_ROW + row++ * ROW_STEP,
                                    108,
                                    fit(font, p.name(), 100),
                                    false,
                                    () -> {
                                        selected = p;
                                        navigate(Page.MEMBER);
                                    });
                        }
                }
                button(10, 176, 146, "Выйти из команды", false, () -> confirm(Action.LEAVE));
            }
            case MEMBER -> {
                button(18, 131, 138, "Передать лидерство", true, () -> confirm(Action.TRANSFER));
                button(164, 131, 138, "Исключить", false, () -> confirm(Action.KICK));
            }
            case RITUAL -> {
                button(
                                        18,
                                        59,
                                        138,
                                        canDonate() ? "Пожертвование" : "У алтаря Ангела",
                                        !ritual.free,
                                        () -> {
                                            ritual.free = false;
                                            rebuildWidgets();
                                        })
                                .active =
                        canDonate();
                button(
                        164,
                        59,
                        138,
                        "1-UP Life",
                        ritual.free,
                        () -> {
                            ritual.free = true;
                            rebuildWidgets();
                        });
                if (!ritual.free) {
                    for (int i = 0; i < 2; i++) {
                        int slot = i;
                        var r = ritual.choice[i];
                        button(
                                                40 + 146 * i,
                                                113,
                                                116,
                                                r == null
                                                        ? (i == 0 ? "Нет подвига" : "Нет трофея")
                                                        : r.title,
                                                false,
                                                () -> {
                                                    ritual.cycle(slot);
                                                    rebuildWidgets();
                                                })
                                        .active =
                                ritual.options(i).size() > 1;
                    }
                }
                button(10, 176, 146, "Продолжить", true, () -> navigate(Page.OFFER)).active =
                        ritual.ready();
            }
            case OFFER ->
                    button(
                            164,
                            176,
                            146,
                            "Возродить",
                            true,
                            () -> {
                                if (preview) {
                                    revivedAt = now();
                                    navigate(Page.REVIVED);
                                } else if (ritual.ready())
                                    send(
                                            Action.REVIVE,
                                            selected.id()
                                                    + "/"
                                                    + revival.start()
                                                    + "/"
                                                    + ritual.cost());
                            });
            case REVIVED -> {
                if (preview) button(10, 176, 146, "Повторить", true, () -> navigate(Page.RITUAL));
            }
            case CONFIRM ->
                    button(
                            164,
                            176,
                            146,
                            switch (confirmation) {
                                case LEAVE -> "Выйти из команды";
                                case KICK -> "Исключить игрока";
                                case TRANSFER -> "Передать лидерство";
                                case ACCEPT -> "Вступить в команду";
                                default -> throw new IllegalStateException();
                            },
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
                TeamArt.button(
                        font,
                        x + scaled(left),
                        y + scaled(top),
                        scale,
                        w,
                        label,
                        primary,
                        primary
                                && (page == Page.OFFER
                                        || (page == Page.CONFIRM
                                                && confirmation != Action.TRANSFER)),
                        () -> {
                            if (!changing()) press.run();
                        }));
    }

    private String heading() {
        return switch (page) {
            case ALTAR -> "Алтарь жизни";
            case HOME -> joined() ? view.name() : "Без команды";
            case CREATE -> "Новая команда";
            case RENAME -> "Название";
            case INVITATION -> "Приглашение";
            case PLAYERS -> "Пригласить";
            case MANAGE -> "Управление";
            case MEMBER -> "Участник";
            case RITUAL -> "Ритуал возрождения";
            case OFFER -> "Подтвердить ритуал";
            case REVIVED -> "Союзник возрождён";
            case CONFIRM -> "Подтвердить";
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, WIDTH, HEIGHT);
        TeamArt.banner(g, WIDTH);
        if (view != null) {
            header(g);
            drawPage(g);
        }
        String feedback = changing() || (view == null && pending != 0) ? "Загрузка…" : status;
        if (preview
                && (page == Page.ALTAR
                        || page == Page.RITUAL
                        || page == Page.OFFER
                        || page == Page.REVIVED)) {
            feedback = "Предпросмотр · ресурсы не расходуются";
            color = MUTED;
        }
        if (!preview && feedback.isEmpty()) drawError(g, font, WIDTH / 2, HEIGHT + 24, WIDTH);
        if (!feedback.isEmpty()) {
            var lines = font.split(Component.literal(feedback), 286);
            for (int i = 0; i < Math.min(2, lines.size()); i++)
                g.centeredText(
                        font,
                        lines.get(i),
                        WIDTH / 2,
                        HEIGHT + 5 + i * 11,
                        changing() ? MUTED : color);
        }
        g.pose().popMatrix();
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (page == Page.RITUAL)
            ritual.tooltip(
                    g,
                    font,
                    (int) ((mouseX - x) / scale),
                    (int) ((mouseY - y) / scale),
                    mouseX,
                    mouseY);
        if (contributions != null
                && joined()
                && (page == Page.HOME || page == Page.MANAGE && !leader())) {
            int mx = (int) Math.floor((mouseX - x) / scale);
            int my = (int) Math.floor((mouseY - y) / scale);
            if (mx >= 169
                    && mx < 305
                    && my >= 55
                    && my < 165
                    && !(page == Page.HOME && mx >= 246 && my >= 73 && delay((my - 73) / 23) >= 0))
                contributionTooltip(g, mouseX, mouseY, my);
        }
    }

    private void contributionTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY, int my) {
        var lines = new java.util.ArrayList<Component>();
        int slot = my < 73 ? -1 : (my - 73) / 23;
        if (slot >= 0 && slot < view.members().size()) {
            var member = view.members().get(slot);
            lines.add(
                    Component.literal(
                                    member.name()
                                            + (delay(slot) >= 0
                                                    ? " · выбыл"
                                                    : member.online() ? " · в сети" : " · офлайн"))
                            .withColor(GOLD & 0xffffff));
            lines.add(
                    Component.literal(
                            "Личный вклад · "
                                    + contributions.points().get(slot)
                                    + " из "
                                    + contributions.total()
                                    + " ("
                                    + contributions.percent(slot)
                                    + "%)"));
        } else if (slot < 0)
            lines.add(
                    Component.literal("Достижения команды · " + contributions.total())
                            .withColor(GOLD & 0xffffff));
        else return;
        if (contributions.former() > 0)
            lines.add(Component.literal("Бывшие участники · " + contributions.former()));
        if (contributions.unknown() > 0)
            lines.add(Component.literal("Без авторства · " + contributions.unknown()));
        lines.add(Component.literal("Зачёт за последнее условие").withColor(MUTED & 0xffffff));
        g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    private void drawPage(GuiGraphicsExtractor g) {
        if (page != Page.HOME && page != Page.MANAGE && page != Page.ALTAR)
            TeamArt.frame(g, 10, 52, 300, 116, LINE);
        switch (page) {
            case ALTAR -> {
                int count =
                        revival == null
                                ? 0
                                : (int) revival.delays().stream().filter(d -> d >= 0).count();
                AltarArt.draw(
                        g,
                        font,
                        altarHearts,
                        blessed,
                        joined(),
                        count,
                        (System.nanoTime() - opened) / 1000000L);
            }
            case HOME -> home(g);
            case CREATE, RENAME -> {
                line(g, 63, "Название команды", GOLD);
                line(g, 77, "От 1 до 5 латинских букв", MUTED);
                TeamArt.frame(g, 71, 88, 178, 30, 0xffbc864c);
                boolean invalid = !draft.isEmpty() && !draft.matches("[a-zA-Z]{1,5}");
                line(
                        g,
                        128,
                        invalid
                                ? "Используйте только буквы A–Z"
                                : page == Page.CREATE
                                        ? "Ваши достижения сохранятся"
                                        : "Прогресс команды сохранится",
                        invalid ? RED : GREEN);
                line(
                        g,
                        145,
                        page == Page.CREATE
                                ? "В команде до " + Team.MAX_MEMBERS + " игроков"
                                : "Сейчас · " + view.name(),
                        MUTED);
            }
            case INVITATION -> {
                invitationIcon(g, 150, 59, true);
                line(g, 84, "Команда " + view.inviteTeam(), GOLD);
                line(g, 99, "Вас приглашает " + view.inviter(), TEXT);
                line(g, 117, "Ваш прогресс заменится командным.", RED);
            }
            case PLAYERS -> players(g);
            case MANAGE -> manage(g);
            case MEMBER -> {
                TeamArt.frame(g, 146, 61, 28, 28, 0xffbc864c);
                face(g, selected, 152, 67);
                line(g, 95, selected.name(), GOLD);
                line(
                        g,
                        110,
                        selected.online() ? "В сети" : "Не в сети",
                        selected.online() ? GREEN : MUTED);
            }
            case RITUAL -> {
                face(g, selected, 20, 87);
                ritual.draw(g, font, selected.name());
            }
            case OFFER -> {
                face(g, selected, 152, 61);
                line(g, 83, selected.name() + "  ·  3 ♥  ·  защита 05:00", GREEN);
                line(
                        g,
                        101,
                        ritual.free ? "Будет потрачен 1-UP Life" : "Вы отдаёте 5 ♥ и два трофея",
                        GOLD);
                line(
                        g,
                        116,
                        ritual.free
                                ? "Ваши сердца сохранятся"
                                : ritual.choice[0].title + "  +  " + ritual.choice[1].title,
                        TEXT);
                line(
                        g,
                        133,
                        ritual.free
                                ? "Останется " + revival.hearts() + " ♥"
                                : "Ваш максимум  ·  "
                                        + revival.hearts()
                                        + " ♥  →  "
                                        + (revival.hearts() - 5)
                                        + " ♥",
                        ritual.free ? GREEN : RED);
                line(g, 149, "Отменить ритуал будет нельзя", MUTED);
            }
            case REVIVED -> {
                Ritual.halo(g, now() - revivedAt);
                face(g, selected, 152, 83);
                line(g, 113, selected.name() + " может вернуться в игру", GOLD);
                line(g, 130, "3 ♥  ·  защита на 5 минут", GREEN);
                line(g, 147, "Следующее возрождение через час", MUTED);
            }
            case CONFIRM -> confirmation(g);
        }
    }

    private void players(GuiGraphicsExtractor g) {
        var candidates = view.candidates();
        if (candidates.isEmpty()) {
            line(g, 105, pending == 0 ? "Нет доступных игроков" : "Загрузка…", MUTED);
            return;
        }
        for (int i = offset; i < Math.min(offset + 4, candidates.size()); i++) {
            var p = candidates.get(i);
            int top = 56 + (i - offset) * ROW_STEP;
            g.fill(16, top, 304, top + 22, INSET);
            face(g, p, 20, top + 3);
            g.text(font, fit(font, p.name(), 142), 43, top + 7, TEXT, false);
        }
        if (candidates.size() > 4)
            g.centeredText(
                    font, (offset / 4 + 1) + " / " + ((candidates.size() + 3) / 4), 83, 183, MUTED);
    }

    private void manage(GuiGraphicsExtractor g) {
        TeamArt.frame(g, 10, 52, 146, 116, LINE);
        TeamArt.frame(g, 164, 52, 146, 116, LINE);
        g.centeredText(font, view.name(), 83, 63, GOLD);
        TeamArt.frame(g, 69, 79, 28, 28, 0xffbc864c);
        drawCrest(g, 73, 82);
        g.centeredText(font, leader() ? "Вы лидер команды" : "Вы участник", 83, 114, TEXT);
        if (!leader()) {
            g.centeredText(font, "Состав меняет лидер", 83, 137, MUTED);
            roster(g);
            return;
        }
        g.text(font, "Участники", 173, 63, GOLD, false);
        if (view.members().size() == 1) {
            g.centeredText(font, "Пока только вы", 237, 105, TEXT);
            return;
        }
        int row = 0;
        for (var p : view.members()) {
            if (self(p)) continue;
            int top = MANAGE_ROW + row++ * ROW_STEP;
            face(g, p, 172, top + 3);
            g.fill(184, top + 15, 189, top + 20, p.online() ? GREEN : 0xff948986);
        }
    }

    private void confirmation(GuiGraphicsExtractor g) {
        String title =
                switch (confirmation) {
                    case ACCEPT -> "Вступить в " + view.inviteTeam() + "?";
                    case TRANSFER -> "Передать лидерство " + selected.name() + "?";
                    case LEAVE -> "Выйти из команды?";
                    case KICK -> "Исключить " + selected.name() + "?";
                    default -> throw new IllegalStateException();
                };
        line(g, 65, title, GOLD);
        g.fill(23, 83, 297, 105, INSET);
        switch (confirmation) {
            case ACCEPT -> {
                line(g, 90, "Командные достижения заменят ваши.", RED);
                line(g, 122, "Приглашение от " + view.inviter(), MUTED);
            }
            case TRANSFER -> {
                line(g, 90, "Вы станете обычным участником.", TEXT);
                line(g, 122, "Новый лидер · " + selected.name(), MUTED);
            }
            case LEAVE, KICK -> {
                boolean leave = confirmation == Action.LEAVE;
                line(g, 90, leave ? "Ваш прогресс сбросится." : "Прогресс игрока сбросится.", RED);
                line(g, 113, "После выхода час нельзя вступать в команды", TEXT);
                line(g, 125, "или создавать свою.", TEXT);
                if (leave && leader())
                    line(
                            g,
                            146,
                            view.members().size() == 1
                                    ? "Пустая команда будет распущена."
                                    : "Лидерство перейдёт старшему участнику.",
                            MUTED);
            }
            default -> throw new IllegalStateException();
        }
    }

    private void line(GuiGraphicsExtractor g, int top, String text, int tint) {
        g.centeredText(font, fit(font, text, 280), WIDTH / 2, top, tint);
    }

    private void face(GuiGraphicsExtractor g, Person p, int left, int top) {
        var connection = minecraft.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(p.id());
        PlayerFaceExtractor.extractRenderState(
                g, info == null ? DefaultPlayerSkin.get(p.id()) : info.getSkin(), left, top, 16);
    }

    private void header(GuiGraphicsExtractor g) {
        TeamArt.frame(g, 12, 10, 28, 28, 0xffbc864c);
        if (fromAltar) g.item(star, 18, 16);
        else if (joined()) drawCrest(g, 16, 13);
        else if (minecraft.player != null)
            PlayerFaceExtractor.extractRenderState(g, minecraft.player.getSkin(), 18, 16, 16);
        g.text(font, heading(), 48, 13, GOLD, false);
        if (page != Page.HOME) {
            String subtitle =
                    page == Page.ALTAR
                            ? "Святыня Ангела"
                            : joined() ? "Команда · " + view.name() : "Без команды";
            g.text(font, subtitle, 48, 26, MUTED, false);
            return;
        }
        String subtitle =
                joined()
                        ? view.members().stream().filter(Person::online).count()
                                + " из "
                                + view.members().size()
                                + " в сети"
                        : "Одиночная игра";
        g.text(font, subtitle, 48, 26, joined() ? GREEN : MUTED, false);
    }

    private void home(GuiGraphicsExtractor g) {
        TeamArt.frame(g, 10, 52, 146, 116, LINE);
        TeamArt.frame(g, 164, 52, 146, 116, LINE);
        if (preview) progress(g, 42, 44, .68f, AbilityType.GET_INTO_BOAT);
        else progress(g, progressCount(), threshold(), fraction(), nextAbility());
        if (joined()) roster(g);
        else invitations(g);
    }

    private void roster(GuiGraphicsExtractor g) {
        g.text(
                font,
                contributions == null ? "Участники" : "Участники · вклад",
                172,
                60,
                GOLD,
                false);
        String size = view.members().size() + " / " + Team.MAX_MEMBERS;
        g.text(font, size, 302 - font.width(size), 60, MUTED, false);
        for (int i = 0; i < Team.MAX_MEMBERS; i++) {
            int t = 73 + i * 23;
            if (i >= view.members().size()) {
                g.fill(169, t, 305, t + 21, INSET);
                g.fill(181, t + 7, 183, t + 14, 0xff907f76);
                g.fill(178, t + 10, 186, t + 12, 0xff907f76);
                g.text(font, "Свободное место", 195, t + 7, 0xffad9e98, false);
                continue;
            }
            var p = view.members().get(i);
            g.fill(169, t, 305, t + 21, self(p) ? 0xff443532 : 0xff342d30);
            g.fill(169, t, 171, t + 21, p.leader() ? GOLD : LINE);
            if (delay(i) >= 0) {
                Ritual.skull(g, 175, t + 4);
                int max = page == Page.HOME ? 49 : 99;
                g.text(font, fit(font, p.name(), max), 195, t + 2, TEXT, false);
                g.text(font, "Выбыл", 195, t + 12, RED, false);
                continue;
            }
            face(g, p, 174, t + 2);
            g.text(font, fit(font, p.name(), 100), 195, t + 2, p.online() ? TEXT : MUTED, false);
            String role = p.leader() ? "Лидер" : "Участник";
            int roleWidth = 100;
            if (contributions != null) {
                String points =
                        contributions.points().get(i) + " · " + contributions.percent(i) + "%";
                int start = 301 - font.width(points);
                g.text(font, points, start, t + 12, GOLD, false);
                roleWidth = start - 198;
            }
            g.text(
                    font,
                    fit(
                            font,
                            role
                                    + (self(p) && contributions == null
                                            ? " · вы"
                                            : !p.online() && contributions == null
                                                    ? " · офлайн"
                                                    : ""),
                            roleWidth),
                    195,
                    t + 12,
                    p.leader() ? GOLD : MUTED,
                    false);
            g.fill(296, t + 4, 301, t + 9, p.online() ? GREEN : 0xff948986);
        }
    }

    private void invitationIcon(GuiGraphicsExtractor g, int x, int y, boolean invited) {
        int[] pixels =
                !invited
                        ? null
                        : preview
                                ? BadgeBook.sample("Foxes", 42)
                                : BadgeBook.named(view.inviteTeam());
        if (pixels == null) TeamArt.letter(g, x, y + 3, invited);
        else BadgeBook.draw(g, pixels, x, y, 20);
    }

    private void invitations(GuiGraphicsExtractor g) {
        boolean invited = !view.token().isEmpty();
        g.text(font, "Приглашения", 172, 60, GOLD, false);
        g.fill(170, 74, 304, 114, INSET);
        invitationIcon(g, 177, 84, invited);
        if (invited) {
            g.text(font, view.inviteTeam(), 204, 84, TEXT, false);
            g.text(font, fit(font, "От " + view.inviter(), 96), 204, 97, MUTED, false);
        } else g.text(font, "Пока пусто", 204, 90, MUTED, false);
        g.centeredText(font, "До " + Team.MAX_MEMBERS + " игроков", 237, 124, TEXT);
        g.centeredText(font, "Достижения и навыки", 237, 139, MUTED);
        g.centeredText(font, "общие для команды", 237, 150, MUTED);
    }

    private void progress(
            GuiGraphicsExtractor g, int score, int next, float progress, AbilityType target) {
        g.text(font, joined() ? "Общий прогресс" : "Мой прогресс", 18, 60, GOLD, false);
        g.item(star, 18, 76);
        g.pose().pushMatrix();
        g.pose().translate(39, 77);
        g.pose().scale(1.5f, 1.5f);
        String value = score < 0 ? "…" : Integer.toString(score);
        g.text(font, value, 0, 0, TEXT, false);
        g.pose().popMatrix();
        g.text(font, "Достижения", 44 + Math.round(font.width(value) * 1.5f), 81, MUTED, false);
        float elapsed = Math.clamp((System.nanoTime() - opened) / 450000000f, 0f, 1f);
        float ease = 1 - (1 - elapsed) * (1 - elapsed) * (1 - elapsed);
        TeamArt.meter(g, 18, 96, 130, 8, score < 0 ? 0 : progress * ease, 8, GOLD);
        g.text(font, "Следующая цель", 18, 112, MUTED, false);
        g.fill(16, 126, 150, 162, INSET);
        if (target == null) {
            g.centeredText(font, score < 0 ? "Загрузка…" : "Все цели пройдены", 83, 140, TEXT);
            return;
        }
        if (iconFor != target) {
            iconFor = target;
            var icon = target.getIcon();
            goalIcon = icon == null ? star : new ItemStack(icon);
        }
        TeamArt.frame(g, 20, 132, 24, 24, 0xff856040);
        g.item(goalIcon, 24, 136);
        g.text(font, fit(font, target.getTitle().getString(), 96), 49, 134, TEXT, false);
        g.text(font, "Ещё " + (next - score) + " до " + next, 49, 147, GOLD, false);
    }
}

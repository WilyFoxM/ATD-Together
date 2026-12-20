package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.networking.c2s.RankingRequest;
import com.diskree.achievetodo.networking.s2c.RankingView;
import com.diskree.achievetodo.networking.s2c.RankingView.Entry;
import com.diskree.achievetodo.networking.s2c.TeamView.Person;
import com.diskree.achievetodo.together.EventSchedule;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;

final class RankingScreen extends Screen {
    private static final int WIDTH = 384, HEIGHT = 286, ROWS = 4;
    private static final int GREEN = 0xff9edb8a, RED = 0xffff8777, LINE = 0xff55463c;
    private static final int SILVER = 0xffc7d6e5, BRONZE = 0xffe69b70;
    private static final int PODIUM = 3;
    private static final int MOVE_MS = 550;
    private static final EventSchedule DEMO_SCHEDULE = new EventSchedule(0, 2312 * 60L);

    private static Entry entry(String name, int points, String... names) {
        var members = new ArrayList<Person>();
        if (names.length == 0) names = new String[] {name};
        for (int i = 0; i < names.length; i++) {
            String nick = names[i];
            members.add(
                    new Person(
                            new UUID(0, nick.hashCode()),
                            nick,
                            i == 0,
                            i == 0 || i < names.length - 1));
        }
        return new Entry(
                new UUID(1, name.hashCode()),
                name,
                points,
                names.length == 1,
                List.copyOf(members));
    }

    private static final Entry ATLAS = entry("Atlas", 320, "Orion", "Sage", "Brook");
    private static final Entry RIVAL = entry("WildF0x", 351);
    private static final List<Entry> SAMPLE =
            List.of(
                    entry("Foxes", 487, "Ember", "Rowan", "Hazel", "Birch"),
                    entry("Owls", 413, "Maple", "Fern", "Willow"),
                    entry("Bears", 398, "Copper", "Honey"),
                    entry("Raven", 372, "Night", "Crow", "Mist", "River"),
                    RIVAL,
                    ATLAS,
                    entry("Storm", 294, "Rain", "Zephyr"),
                    entry("Grove", 273, "Acorn", "Ivy", "Oak"),
                    entry("NorthWind", 262),
                    entry("Waves", 250, "Reef", "Coral"),
                    entry("Flint", 248, "Steel", "Coal", "Ash"),
                    entry("Moon", 236, "Luna", "Eclipse"),
                    entry("Daybreak", 198),
                    entry("Pines", 172, "Spruce", "Fir", "Moss", "Bark"),
                    entry("Snow", 139, "Frost", "Ice"));
    private static int sequence;
    private final int screenId = ++sequence;
    private final TeamScreen parent;
    private final boolean demo;
    private List<Entry> entries = List.of();
    private final Map<UUID, Integer> oldRanks = new HashMap<>();
    private final Map<UUID, Integer> oldScores = new HashMap<>();
    private int revision, ownRank, ticks;
    private EventSchedule schedule;
    private long serverTime, syncedAt, clockSecond = Long.MIN_VALUE;
    private String clockLabel = "";
    private String status = "Загрузка рейтинга…";

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                RankingView.ID,
                (msg, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            var mc = ctx.client();
                                            if (mc.player == null) return;
                                            if (msg.screen() == 0 && mc.gui.screen() == null) {
                                                var screen = new RankingScreen(null, false);
                                                screen.receive(msg);
                                                mc.gui.setScreen(screen);
                                            } else if (mc.gui.screen()
                                                            instanceof RankingScreen screen
                                                    && !screen.demo
                                                    && msg.screen() == screen.screenId) {
                                                screen.receive(msg);
                                            }
                                        }));
    }

    private void receive(RankingView msg) {
        if (msg.revision() == revision) return;
        revision = msg.revision();
        serverTime = msg.now();
        syncedAt = time();
        clockSecond = Long.MIN_VALUE;
        schedule = msg.end() > msg.start() ? new EventSchedule(msg.start(), msg.end()) : null;
        update(msg.entries(), minecraft.player.getUUID());
    }

    private void update(List<Entry> updated, UUID player) {
        oldRanks.clear();
        oldScores.clear();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            oldRanks.put(e.id(), i + 1);
            oldScores.put(e.id(), e.points());
        }
        if (!entries.isEmpty()) moveAt = time();
        entries = updated;
        ownRank = 0;
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (demo
                    ? entry.id().equals(ATLAS.id())
                    : entry.members().stream().anyMatch(p -> p.id().equals(player))) {
                ownRank = i + 1;
                break;
            }
        }
        if (move != null) turn(0);
    }

    private void refresh() {
        if (!ClientPlayNetworking.canSend(RankingRequest.ID)) {
            status = "Обновите мод на сервере";
            return;
        }
        ClientPlayNetworking.send(new RankingRequest(screenId, revision));
    }

    @Override
    public void tick() {
        if (!demo && ++ticks % 100 == 0) {
            if (revision == 0) status = "Сервер не ответил. Повторяем запрос…";
            refresh();
        }
    }

    @Override
    public void onClose() {
        if (parent == null) super.onClose();
        else minecraft.gui.setScreen(parent);
    }

    private int pages() {
        return Math.max(1, Math.ceilDiv(entries.size() - PODIUM, ROWS));
    }

    private int page, x, y;
    private float scale;
    private final long opened = System.nanoTime();
    private long moveAt = -MOVE_MS;
    private boolean passed;
    private Entry hovered;
    private Button previous, next, move;

    RankingScreen() {
        this(null, true);
    }

    RankingScreen(TeamScreen parent, boolean demo) {
        super(Component.literal("Рейтинг ивента"));
        this.parent = parent;
        this.demo = demo;
        if (demo) update(SAMPLE, null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        scale = Math.min(1.3f, Math.min((width - 12f) / WIDTH, (height - 10f) / HEIGHT));
        x = (width - Math.round(WIDTH * scale)) / 2;
        y = (height - Math.round(HEIGHT * scale)) / 2;
        previous = button(10, 36, "<", false, () -> turn(-1));
        next = button(100, 36, ">", false, () -> turn(1));
        move =
                button(
                        146,
                        128,
                        demo ? "Показать обгон" : "Моё место",
                        true,
                        () -> {
                            if (demo) overtake();
                            else turn(Math.max(0, (ownRank - PODIUM - 1) / ROWS) - page);
                        });
        button(284, 90, parent == null ? "Закрыть" : "Назад", false, this::onClose);
        if (!demo && revision == 0) refresh();
        turn(0);
    }

    private Button button(int left, int w, String label, boolean primary, Runnable action) {
        return addRenderableWidget(
                TeamArt.button(
                        font,
                        x + Math.round(scale * left),
                        y + Math.round(scale * 255),
                        scale,
                        w,
                        label,
                        primary,
                        false,
                        action));
    }

    private void turn(int by) {
        page = Math.clamp(page + by, 0, pages() - 1);
        previous.active = page > 0;
        next.active = page < pages() - 1;
        if (!demo) {
            move.active = ownRank > 0;
            return;
        }
        move.setMessage(Component.literal(passed ? "Сбросить" : "Показать обгон"));
    }

    private long time() {
        return (System.nanoTime() - opened) / 1_000_000L;
    }

    private void overtake() {
        if (time() - moveAt < MOVE_MS) return;
        passed = !passed;
        var sample = new ArrayList<>(SAMPLE);
        if (passed) {
            sample.set(4, new Entry(ATLAS.id(), ATLAS.name(), 356, false, ATLAS.members()));
            sample.set(5, RIVAL);
        }
        update(sample, null);
        turn(-page);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
            turn(event.key() == InputConstants.KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (dy == 0) return false;
        turn(dy > 0 ? -1 : 1);
        return true;
    }

    private static float ease(long age, int duration) {
        float t = Math.clamp(age / (float) duration, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int mx = (int) Math.floor((mouseX - x) / scale),
                my = (int) Math.floor((mouseY - y) / scale);
        hovered = null;
        long age = time(), elapsed = age - moveAt;
        if (demo) move.active = elapsed >= MOVE_MS;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        panel(g, 0, 0, WIDTH, HEIGHT);
        TeamArt.banner(g, WIDTH);
        TeamArt.frame(g, 12, 10, 28, 28, 0xffbc864c);
        trophy(g, 18, 16);
        g.text(font, title, 48, 13, GOLD, false);
        int size = entries.size();
        g.text(font, (demo ? "Демо · " : "В рейтинге · ") + size, 48, 26, MUTED, false);
        if (demo || schedule != null) {
            long now = demo ? age / 1000 : serverTime + (age - syncedAt) / 1000;
            var clock = demo ? DEMO_SCHEDULE : schedule;
            boolean upcoming = now < clock.start();
            right(
                    g,
                    upcoming ? "До старта" : now >= clock.end() ? "Ивент" : "До финиша",
                    368,
                    13,
                    MUTED);
            if (clockSecond != now) {
                clockSecond = now;
                clockLabel = clock.clock(now).replace("Старт ", "");
            }
            right(g, clockLabel, 368, 26, TEXT);
        } else if (revision != 0) right(g, "Без таймера", 368, 20, MUTED);
        podium(g, 2, 10, SILVER, mx, my, age);
        podium(g, 3, 258, BRONZE, mx, my, age);
        podium(g, 1, 134, GOLD, mx, my, age);

        TeamArt.frame(g, 10, 119, 364, 99, LINE);
        g.text(font, "#", 22, 124, MUTED, false);
        g.text(font, "Команда / игрок", 56, 124, MUTED, false);
        g.text(font, "Состав", 193, 124, MUTED, false);
        right(g, "Достижения", 362, 124, MUTED);
        int first = PODIUM + page * ROWS;
        if (size <= PODIUM) {
            String hint =
                    !demo && revision == 0
                            ? status
                            : size == 0 ? "Пока нет достижений" : "Все участники на пьедестале";
            g.centeredText(font, hint, WIDTH / 2, 170, MUTED);
        }
        for (int i = first; i < Math.min(size, first + ROWS); i++)
            if (i + 1 != ownRank) drawRow(g, i, first, mx, my, elapsed);
        if (ownRank > first && ownRank <= first + ROWS)
            drawRow(g, ownRank - 1, first, mx, my, elapsed);
        summary(g, mx, my, elapsed);
        g.centeredText(font, (page + 1) + " / " + pages(), 73, 262, TEXT);
        g.pose().popMatrix();
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (hovered != null) tooltip(g, mouseX, mouseY, hovered);
    }

    private int points(Entry e, long elapsed) {
        int from = oldScores.getOrDefault(e.id(), e.points());
        return from + Math.round((e.points() - from) * ease(elapsed, 400));
    }

    private void drawRow(
            GuiGraphicsExtractor g, int index, int first, int mx, int my, long elapsed) {
        Entry e = entries.get(index);
        int rank = index + 1;
        int old = oldRanks.getOrDefault(e.id(), rank);
        int top = 135 + 20 * (index - first);
        if (old > first && old <= first + ROWS)
            top += Math.round(20 * (old - rank) * (1 - ease(elapsed - 150, MOVE_MS - 150)));
        int direction = elapsed >= MOVE_MS && elapsed < 5000 ? Integer.compare(old, rank) : 0;
        row(g, e, rank, points(e, elapsed), top, mx, my, direction);
    }

    private int[] badge(Entry entry) {
        if (entry.solo()) return null;
        return demo ? BadgeBook.sample(entry.name(), entry.points()) : BadgeBook.ranked(entry.id());
    }

    private void podium(
            GuiGraphicsExtractor g, int place, int left, int tint, int mx, int my, long age) {

        boolean winner = place == 1;
        int top = (winner ? 53 : 60) + Math.round(3 * (1 - ease(age - 60L * (place - 1), 320)));
        int h = winner ? 62 : 55;
        int center = left + 58;
        if (entries.size() < place) {
            TeamArt.frame(g, left, top, 116, h, LINE);
            g.centeredText(font, place + " место", center, top + h / 2 - 4, 0xffac9989);
            return;
        }
        Entry e = entries.get(place - 1);
        boolean hot = mx >= left && mx < left + 116 && my >= top && my < top + h;
        if (hot) hovered = e;
        TeamArt.frame(g, left, top, 116, h, hot ? TEXT : tint);
        if (winner) g.fill(left + 3, top + 3, left + 113, top + h - 4, 0xff3d2e25);
        g.fill(left + 6, top + 2, left + 25, top + 17, tint);
        String numeral =
                switch (place) {
                    case 1 -> "I";
                    case 2 -> "II";
                    default -> "III";
                };
        g.text(font, numeral, left + 15 - font.width(numeral) / 2, top + 6, 0xff32262a, false);
        if (winner) {
            crown(g, center - 8, top - 5);
            for (int i = 0; i < 2; i++) {
                long phase = (age + i * 650) % 1300;
                if (phase < 630)
                    TeamArt.diamond(
                            g,
                            center + (i == 0 ? -17 : 17),
                            top + 7 - (int) (phase / 100),
                            phase < 300 ? GOLD : TEXT);
            }
        }
        int base = top + h;
        g.centeredText(font, fit(font, e.name(), 64), center, base - 48, tint);
        if (ownRank == place) TeamArt.diamond(g, left + 104, top + 10, GOLD);
        var pixels = badge(e);
        if (pixels != null) BadgeBook.draw(g, pixels, center - 10, base - 38, 20);
        else faces(g, e, center, base - 36, e.solo() ? 18 : winner ? 16 : 14);
        long elapsed = time() - moveAt;
        if (elapsed >= MOVE_MS && elapsed < 5000)
            drawDirection(
                    g,
                    Integer.compare(oldRanks.getOrDefault(e.id(), place), place),
                    left + 16,
                    top + 25);
        boolean gained = oldScores.getOrDefault(e.id(), e.points()) != e.points() && elapsed < 1250;
        g.centeredText(font, points(e, elapsed) + " ◆", center, base - 15, gained ? GOLD : TEXT);
    }

    private void row(
            GuiGraphicsExtractor g,
            Entry e,
            int rank,
            int score,
            int top,
            int mx,
            int my,
            int direction) {
        boolean hot = mx >= 14 && mx < 370 && my >= top && my < top + 19;
        boolean own = rank == ownRank;
        if (hot) hovered = e;
        int fill = own ? 0xff493525 : rank % 2 == 0 ? 0xff211d20 : 0xff30292c;
        g.fill(14, top, 370, top + 19, hot ? 0xff564238 : fill);
        if (own) {
            g.fill(14, top, 16, top + 19, GOLD);
        }
        if (oldScores.getOrDefault(e.id(), e.points()) != e.points()) {
            int alpha = Math.round(100 * (1 - ease(time() - moveAt - 400, 850)));
            if (alpha > 0) g.fill(313, top + 2, 368, top + 17, (alpha << 24) | 0xffb555);
        }
        g.centeredText(font, "" + rank, 25, top + 6, own ? GOLD : MUTED);
        drawDirection(g, direction, 41, top + 9);
        var pixels = badge(e);
        if (pixels != null) BadgeBook.draw(g, pixels, 55, top + 1, 17);
        g.text(
                font,
                fit(font, e.name(), pixels == null ? 100 : 80),
                pixels == null ? 56 : 76,
                top + 6,
                own ? GOLD : TEXT,
                false);
        if (e.solo()) g.text(font, "Соло", 157, top + 6, MUTED, false);
        faces(g, e, 211, top + (e.solo() ? 1 : 3), e.solo() ? 16 : 12);
        right(g, score + " ◆", 362, top + 6, own ? GOLD : TEXT);
    }

    private static void drawDirection(GuiGraphicsExtractor g, int direction, int x, int y) {
        if (direction != 0) {
            int color = direction > 0 ? GREEN : RED;
            for (int i = 0; i < 4; i++) {
                int yy = y + direction * (i - 2);
                g.fill(x - i, yy, x + i + 1, yy + 1, color);
            }
        }
    }

    private void summary(GuiGraphicsExtractor g, int mx, int my, long elapsed) {
        TeamArt.frame(g, 10, 222, 364, 28, 0xffbc864c);
        int[] pixels = ownRank == 0 ? null : badge(entries.get(ownRank - 1));
        if (pixels != null) BadgeBook.draw(g, pixels, 15, 225, 20);
        else if (ownRank > 0 && entries.get(ownRank - 1).solo())
            faces(g, entries.get(ownRank - 1), 25, 228, 16);
        else fox(g, 17, 228);
        if (ownRank == 0) {
            String hint =
                    revision == 0 ? "Моё место · —" : "Первое достижение откроет место в рейтинге";
            g.text(font, hint, 39, 232, MUTED, false);
            return;
        }
        Entry own = entries.get(ownRank - 1);
        if (mx >= 10 && mx < 374 && my >= 222 && my < 250) hovered = own;
        g.text(
                font,
                fit(font, (own.solo() ? "Вы · " : "Ваша команда · ") + own.name(), 141),
                39,
                226,
                GOLD,
                false);
        g.text(font, ownRank + " место  ·  " + points(own, elapsed) + " ◆", 39, 238, TEXT, false);
        g.fill(186, 226, 187, 245, 0xff67503b);
        if (ownRank == 1) {
            g.text(font, "Вы лидируете", 197, 226, GOLD, false);
            if (entries.size() > 1)
                g.text(
                        font,
                        "Отрыв · " + (own.points() - entries.get(1).points()) + " ◆",
                        197,
                        238,
                        MUTED,
                        false);
            return;
        }
        var target = entries.get(ownRank - 2);
        g.text(font, "До " + (ownRank - 1) + " места", 197, 226, MUTED, false);
        right(g, "+" + (target.points() - own.points() + 1) + " ◆", 362, 226, TEXT);
        if (ownRank > 2) {
            g.text(font, "До 1 места", 197, 238, MUTED, false);
            right(g, "+" + (entries.getFirst().points() - own.points() + 1) + " ◆", 362, 238, GOLD);
        } else g.text(font, fit(font, "Лидер · " + target.name(), 162), 197, 238, MUTED, false);
    }

    private void faces(GuiGraphicsExtractor g, Entry e, int center, int top, int size) {
        int left = center - (e.members().size() * (size + 3) - 3) / 2;
        var connection = demo ? null : minecraft.getConnection();
        for (var member : e.members()) {
            g.fill(left - 1, top - 1, left + size + 1, top + size + 1, 0xff161317);
            var info = connection == null ? null : connection.getPlayerInfo(member.id());
            PlayerFaceExtractor.extractRenderState(
                    g,
                    info == null ? DefaultPlayerSkin.get(member.id()) : info.getSkin(),
                    left,
                    top,
                    size);
            left += size + 3;
        }
    }

    private void tooltip(GuiGraphicsExtractor g, int x, int y, Entry entry) {
        var lines = new ArrayList<Component>();
        lines.add(
                Component.literal((entry.solo() ? "Игрок · " : "Команда · ") + entry.name())
                        .withColor(GOLD & 0xffffff));
        for (var member : entry.members()) {
            var line = Component.literal(member.name()).withColor(TEXT & 0xffffff);
            if (!entry.solo() && member.leader())
                line.append(Component.literal(" · лидер").withColor(GOLD & 0xffffff));
            line.append(
                    Component.literal(member.online() ? " · в сети" : " · офлайн")
                            .withColor(member.online() ? 0x9edb8a : 0xb0a49c));
            lines.add(line);
        }
        g.setComponentTooltipForNextFrame(font, lines, x, y);
    }

    private void right(GuiGraphicsExtractor g, String text, int edge, int top, int tint) {
        g.text(font, text, edge - font.width(text), top, tint, false);
    }

    static void trophy(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y + 1, x + 16, y + 7, GOLD);
        g.fill(x + 1, y + 2, x + 15, y + 6, 0xff2b2528);
        g.fill(x + 3, y, x + 13, y + 8, GOLD);
        g.fill(x + 3, y, x + 13, y + 2, 0xffffe8aa);
        g.fill(x + 4, y + 2, x + 6, y + 7, 0xffffd990);
        g.fill(x + 5, y + 8, x + 11, y + 10, 0xffdf8e39);
        g.fill(x + 7, y + 10, x + 9, y + 13, GOLD);
        g.fill(x + 4, y + 13, x + 12, y + 15, GOLD);
        g.fill(x + 3, y + 15, x + 13, y + 16, 0xff965331);
    }

    static void crown(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y + 5, x + 16, y + 10, GOLD);
        g.fill(x, y + 1, x + 3, y + 6, GOLD);
        g.fill(x + 13, y + 1, x + 16, y + 6, GOLD);
        g.fill(x + 6, y, x + 10, y + 6, 0xffffdb89);
        g.fill(x, y + 9, x + 16, y + 11, 0xffbf7034);
        g.fill(x + 7, y + 6, x + 9, y + 8, 0xff9f4133);
    }
}

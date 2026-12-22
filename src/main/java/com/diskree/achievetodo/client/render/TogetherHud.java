package com.diskree.achievetodo.client.render;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.*;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.injection.mixin.client.BossOverlayAccessor;
import com.diskree.achievetodo.networking.s2c.CrestView;
import com.diskree.achievetodo.networking.s2c.EventCue;
import com.diskree.achievetodo.networking.s2c.TeamBadge;
import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import com.diskree.achievetodo.together.Crest;
import com.diskree.achievetodo.together.Team;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class TogetherHud {
    public static final int TOP_MARGIN = 8;
    static final int GOLD = 0xfff9b555, TEXT = 0xffffefdc, MUTED = 0xffd7c6b7;
    private static int toastGeneration;
    private static final ToastStack.Timing timing = new ToastStack.Timing();
    private static final Path FILE =
            FabricLoader.getInstance().getConfigDir().resolve("atd-together-hud.properties");
    private static final Properties settings = new Properties();
    private static boolean visible = true, right;
    private static int scale = 100;
    private static String team = "";
    private static long cooldownUntil, safeguardUntil;
    private static final int CARD_HEIGHT = 36, COOLDOWN_HEIGHT = 15;
    private static int count = -1, previous, next, milestone, batch;
    private static AbilityType goal;
    private static long awardAt, milestoneAt, demoAt;
    private static String actor = "";
    private static Component title = Component.empty();
    private static int demoStep = -1;
    private static float fill = 0;
    private static long lastFrame, frameAt;
    private static AbilityType blocked;
    private static boolean lockDemo;
    private static long lockedAt, lastAttempt;
    private static AbilityType lastBlocked;
    private static final int LOCK_DURATION = 2600;

    static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    private static java.util.UUID crestTeam;
    private static Crest currentCrest;
    private static int[] cachedPixels;
    private static int cachedTier;

    static boolean hasCrest(String id) {
        return currentCrest != null && crestTeam != null && crestTeam.toString().equals(id);
    }

    static Crest currentCrest() {
        return currentCrest;
    }

    static boolean hasSeraph() {
        return currentCrest != null && BadgeBook.seraph(crestTeam);
    }

    private static void receiveBadge(TeamBadge data) {
        boolean earned =
                data.tier() == Crest.SERAPH
                        && data.id().equals(crestTeam)
                        && BadgeBook.ranked(crestTeam) != null
                        && !hasSeraph();
        BadgeBook.update(data);
        if (earned) frameAt = now();
    }

    static int[] crestPixels() {
        int tier = HeraldryScreen.tierFor(count);
        if (cachedPixels == null || cachedTier != tier) {
            cachedPixels = BadgeBook.pixels(currentCrest, tier);
            cachedTier = tier;
        }
        return cachedPixels;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                CrestView.ID,
                (msg, ctx) ->
                        ctx.client()
                                .execute(
                                        () -> {
                                            crestTeam =
                                                    msg.teamId().isEmpty()
                                                            ? null
                                                            : java.util.UUID.fromString(
                                                                    msg.teamId());
                                            currentCrest = Crest.decode(msg.design());
                                            cachedPixels = null;
                                        }));
        ClientPlayNetworking.registerGlobalReceiver(
                TeamBadge.ID, (msg, ctx) -> ctx.client().execute(() -> receiveBadge(msg)));
        ClientPlayNetworking.registerGlobalReceiver(
                EventCue.ID, (msg, ctx) -> ctx.client().execute(() -> EventCeremony.show(msg)));
        ShrineEffects.register();
        StarCompass.register();
        TeamScreen.register();
        net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback.EVENT.register(
                image -> image instanceof LockedItemTooltip tooltip ? tooltip : null);
        if (Files.isRegularFile(FILE)) {
            try (var in = Files.newBufferedReader(FILE)) {
                settings.load(in);
                scale = Math.clamp(Integer.parseInt(settings.getProperty("scale", "100")), 70, 150);
                right = Boolean.parseBoolean(settings.getProperty("right"));
                visible = Boolean.parseBoolean(settings.getProperty("visible", "true"));
            } catch (Exception ex) {
                AchieveToDoMod.logger.warn("Cannot read HUD preferences", ex);
            }
        }
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                AchieveToDoMod.getIdentifier("together"),
                (graphics, delta) -> draw(graphics));
        ClientPlayNetworking.registerGlobalReceiver(
                TogetherHudPayload.ID, (msg, ctx) -> ctx.client().execute(() -> receive(msg)));
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> {
                    Trailer.stop();
                    count = -1;
                    BadgeBook.clear();
                    currentCrest = null;
                    cachedPixels = null;
                    crestTeam = null;
                    team = "";
                    cooldownUntil = safeguardUntil = 0;
                    goal = null;
                    demoAt = lastFrame = 0;
                    clearEvents();
                });
        ClientCommandRegistrationCallback.EVENT.register(
                (dispatcher, registry) ->
                        dispatcher.register(
                                literal("atdhud")
                                        .then(Trailer.command())
                                        .then(
                                                literal("angel")
                                                        .then(
                                                                literal("awaken")
                                                                        .executes(
                                                                                c ->
                                                                                        AngelAwakening
                                                                                                .preview()))
                                                        .then(
                                                                literal("ritual")
                                                                        .executes(
                                                                                c ->
                                                                                        ShrineEffects
                                                                                                .preview(
                                                                                                        false)))
                                                        .then(
                                                                literal("wrath")
                                                                        .executes(
                                                                                c ->
                                                                                        ShrineEffects
                                                                                                .preview(
                                                                                                        true))))
                                        .then(
                                                literal("start")
                                                        .executes(
                                                                c -> EventCeremony.preview(false)))
                                        .then(
                                                literal("finish")
                                                        .executes(c -> EventCeremony.preview(true)))
                                        .then(literal("menu").executes(c -> TeamScreen.preview()))
                                        .then(
                                                literal("heraldry")
                                                        .executes(
                                                                c ->
                                                                        TeamScreen.preview(
                                                                                HeraldryScreen
                                                                                        ::new)))
                                        .then(
                                                literal("altar")
                                                        .executes(c -> TeamScreen.previewAltar()))
                                        .then(
                                                literal("revive")
                                                        .executes(c -> TeamScreen.previewRevival()))
                                        .then(
                                                literal("ranking")
                                                        .executes(
                                                                c ->
                                                                        TeamScreen.preview(
                                                                                RankingScreen
                                                                                        ::new)))
                                        .then(
                                                literal("lock")
                                                        .executes(
                                                                c -> {
                                                                    Trailer.stop();
                                                                    stopDemo();
                                                                    lockDemo = true;
                                                                    blocked =
                                                                            AbilityType.OPEN_CHEST;
                                                                    lockedAt = now();
                                                                    return 1;
                                                                }))
                                        .then(
                                                literal("demo")
                                                        .executes(
                                                                c -> {
                                                                    Trailer.stop();
                                                                    clearEvents();
                                                                    demoAt = now();
                                                                    demoStep = -1;
                                                                    return 1;
                                                                }))
                                        .then(
                                                literal("stop")
                                                        .executes(
                                                                c -> {
                                                                    demoAt = 0;
                                                                    Trailer.stop();
                                                                    clearEvents();
                                                                    return 1;
                                                                }))
                                        .then(
                                                literal("toggle")
                                                        .executes(
                                                                c -> {
                                                                    visible = !visible;
                                                                    return save();
                                                                }))
                                        .then(
                                                literal("left")
                                                        .executes(
                                                                c -> {
                                                                    right = false;
                                                                    return save();
                                                                }))
                                        .then(
                                                literal("right")
                                                        .executes(
                                                                c -> {
                                                                    right = true;
                                                                    return save();
                                                                }))
                                        .then(
                                                literal("scale")
                                                        .then(
                                                                argument(
                                                                                "percent",
                                                                                IntegerArgumentType
                                                                                        .integer(
                                                                                                70,
                                                                                                150))
                                                                        .executes(
                                                                                c -> {
                                                                                    scale =
                                                                                            IntegerArgumentType
                                                                                                    .getInteger(
                                                                                                            c,
                                                                                                            "percent");
                                                                                    return save();
                                                                                })))));
    }

    private static int save() {
        settings.setProperty("scale", Integer.toString(scale));
        settings.setProperty("visible", Boolean.toString(visible));
        settings.setProperty("right", Boolean.toString(right));
        try (var out = Files.newBufferedWriter(FILE)) {
            settings.store(out, "ATD Together HUD");
        } catch (Exception ex) {
            AchieveToDoMod.logger.warn("Cannot save HUD preferences", ex);
        }
        return 1;
    }

    public static boolean replacesToast(AdvancementHolder holder) {
        if (count < 0) return false;
        String ns = holder.id().getNamespace();
        return AbilityType.findByAdvancement(holder) != null
                || (!team.isEmpty()
                        && (ns.equals("minecraft")
                                || ns.equals("blazeandcave")
                                || (ns.equals("achievetodo")
                                        && holder.id().getPath().startsWith("shrines/")
                                        && !holder.id().getPath().equals("shrines/desecration")))
                        && !holder.id().getPath().startsWith("technical/"));
    }

    static void stopDemo() {
        demoAt = 0;
        clearEvents();
    }

    private static String error = "";
    private static long errorAt;

    private static void clearEvents() {
        EventCeremony.clear();
        error = "";

        blocked = lastBlocked = null;
        lockDemo = false;
        frameAt = awardAt = milestoneAt = 0;
        timing.reset();
        toastGeneration++;
        batch = 0;
    }

    private static void receive(TogetherHudPayload msg) {
        // Receive the duration once. Client and server wall clocks need not agree.
        if (msg.kind().equals("altar")) {
            TeamScreen.altar(msg.total(), msg.earned() != 0);
            return;
        }
        if (msg.kind().equals("safeguard")) {
            safeguardUntil = now() + msg.total();
            return;
        }
        if (msg.kind().equals("team_cooldown")) {
            cooldownUntil = now() + msg.total();
            return;
        }
        if (!msg.kind().equals("progress")) {
            if (Trailer.active()) return;
            if (demoAt != 0) stopDemo();
            String name = msg.actor();
            String heading = "Команда " + msg.team();
            var player = Minecraft.getInstance().player;
            boolean self = player != null && player.getScoreboardName().equals(name);
            String detail = msg.title().getString();
            switch (msg.kind()) {
                case "milestone" -> celebrate(msg.total());
                case "invite" -> invite(name, msg.team());
                case "error" -> {
                    String text = detail.replaceFirst("^◆ ", "");
                    if (!text.equals(error) || now() - errorAt >= 3200) {
                        error = text;
                        errorAt = now();
                        blocked = null;
                        lockDemo = false;
                    }
                    return;
                }
                case "success" -> {
                    String text = detail.replaceFirst("^◆ ", "");
                    int split = text.indexOf(". ");
                    if (split < 0 && Minecraft.getInstance().font.width(text) > 122)
                        split = text.indexOf(' ');
                    social(
                            "success",
                            "",
                            split < 0 ? "Готово" : text.substring(0, split),
                            split < 0 ? text : text.substring(split + 1).strip());
                }
                case "create" -> teamNotice("create", name, heading, "Команда создана", msg.team());
                case "rename" -> teamNotice("rename", "", "Новое название", msg.team(), msg.team());
                case "join" ->
                        teamNotice(
                                "member:" + name,
                                name,
                                heading,
                                self ? "Вы в команде" : "+ " + name,
                                msg.team());
                case "leave", "kick" -> {
                    boolean kicked = msg.kind().equals("kick");
                    String label =
                            self
                                    ? (kicked ? "Вас исключили" : "Вы вышли")
                                    : kicked ? "Исключён" : "Вышел";
                    if (self)
                        social(
                                "member:" + name,
                                name,
                                label + " · " + msg.team(),
                                "Прогресс сброшен");
                    else if (detail.isEmpty())
                        social("member:" + name, name, label + " · " + msg.team(), name);
                    else social("member:" + name, name, "− " + name, "Лидер · " + detail);
                }
                case "leader" ->
                        social(
                                "leader",
                                name,
                                "Новый лидер " + msg.team(),
                                self ? "Теперь это вы" : name);
                case "disband" -> social("disband", "", heading, "Команда распущена");
                default -> {
                    return;
                }
            }
            if (self || msg.kind().equals("success") || msg.kind().equals("create")) error = "";
            return;
        }
        int old = count;
        if (!team.equals(msg.team()) && demoAt == 0) awardAt = milestoneAt = 0;
        boolean gained =
                old >= 0
                        && team.equals(msg.team())
                        && msg.earned() > 0
                        && msg.total() > old
                        && demoAt == 0
                        && !Trailer.active();
        team = msg.team();
        if (!team.isEmpty()) cooldownUntil = 0;
        count = msg.total();
        if (old == count && !gained && goal != null) return;
        previous = 0;
        next = Integer.MAX_VALUE;
        goal = null;
        AbilityType opened = null;
        int n = 0;
        if (!AchieveToDoClient.isNotReady()) {
            for (AbilityType a : AbilityType.values()) {
                int required = AchieveToDoClient.getRequiredAdvancementsCount(a);
                if (required <= 0) continue;
                if (required <= count) {
                    previous = Math.max(previous, required);
                    if (gained && required > old) {
                        opened = a;
                        n++;
                    }
                } else if (required < next) {
                    goal = a;
                    next = required;
                }
            }
        }
        if (!gained) {
            fill = fraction();
            return;
        }
        if (!team.isEmpty()) {
            award(msg.actor(), msg.title(), msg.earned());
            if (!hasSeraph() && Crest.tierFor(count) > Crest.tierFor(old)) frameAt = now();
        }
        if (opened != null) unlock(opened, n);
        if (team.isEmpty()) {
            int reached = Team.milestoneAt(count);
            if (reached > old) celebrate(reached);
        }
    }

    static int progressCount() {
        return count;
    }

    static int threshold() {
        return next;
    }

    static AbilityType nextAbility() {
        return goal;
    }

    static float fraction() {
        return goal == null ? 1f : (float) (count - previous) / (next - previous);
    }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(sound, pitch, .32f));
    }

    private static void award(String name, Component text, int amount) {
        long time = now();
        boolean merge = awardAt != 0 && time - awardAt < 1800;
        if (!merge) play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.24f);
        actor = merge && !actor.equals(name) ? "" : name;
        batch = (merge ? batch : 0) + amount;
        title = text;
        awardAt = time;
    }

    private static void unlock(AbilityType a, int amount) {
        var item = a.getIcon();
        String heading = amount == 1 ? "Способность открыта" : "Открыто · " + amount;
        addNotice(
                "",
                heading,
                a.getTitle().getString(),
                new ItemStack(item == null ? Items.NETHER_STAR : item));
    }

    private static void celebrate(int value) {
        milestoneAt = now();
        milestone = value;
        play(SoundEvents.AMETHYST_BLOCK_CHIME, .85f);
    }

    private static void invite(String name, String teamName) {
        enqueue("invite", Notice.invitation(name, teamName));
    }

    private static void social(String key, String name, String heading, String line) {
        teamNotice(key, name, heading, line, team);
    }

    private static void teamNotice(
            String key, String name, String heading, String line, String team) {
        var toast = new Notice(name, heading, line, ItemStack.EMPTY);
        if (!key.equals("success")) toast.badge = BadgeBook.named(team);
        enqueue(key, toast);
    }

    private static void enqueue(String key, Notice notice) {
        var manager = Minecraft.getInstance().gui.toastManager();
        var current = manager.getToast(Notice.class, key);
        if (current != null
                && current.generation == toastGeneration
                && current.visibility == Toast.Visibility.SHOW) {
            if (!current.heading.equals(notice.heading) || !current.line.equals(notice.line)) {
                current.actor = notice.actor;
                current.badge = notice.badge;
                current.heading = notice.heading;
                current.line = notice.line;
                if (current.duration != 0)
                    current.duration = Math.max(current.duration, current.elapsed + 2200);
            }
            return;
        }
        notice.token = key;
        manager.addToast(notice);
    }

    private static void addNotice(String actor, String heading, String line, ItemStack icon) {
        Minecraft.getInstance().gui.toastManager().addToast(new Notice(actor, heading, line, icon));
    }

    static final class Notice implements Toast {
        private final int generation = toastGeneration;
        private String actor, heading, line;
        private int[] badge;
        private Object token = Toast.NO_TOKEN;
        private long elapsed;

        @Override
        public Object getToken() {
            return token;
        }

        private final ItemStack icon;
        private final boolean invitation;

        static Notice invitation(String actor, String teamName) {
            var toast =
                    new Notice(
                            actor,
                            "Приглашение в " + teamName,
                            "Меню команды · 5 мин",
                            ItemStack.EMPTY,
                            true);
            toast.badge = demoAt != 0 ? BadgeBook.sample(teamName, 250) : BadgeBook.named(teamName);
            return toast;
        }

        private long duration;
        private Visibility visibility = Visibility.SHOW;

        Notice(String actor, String heading, String line, ItemStack icon) {
            this(actor, heading, line, icon, false);
        }

        private Notice(
                String actor, String heading, String line, ItemStack icon, boolean invitation) {
            this.invitation = invitation;
            this.actor = actor;
            this.heading = heading;
            this.line = line;
            this.icon = icon;
        }

        @Override
        public Visibility getWantedVisibility() {
            return visibility;
        }

        @Override
        public void update(ToastManager manager, long elapsed) {
            if (generation != toastGeneration) {
                visibility = Visibility.HIDE;
                return;
            }
            this.elapsed = elapsed;
            if (duration == 0) {
                duration = timing.duration(now(), manager.getNotificationDisplayTimeMultiplier());
                if (icon.isEmpty()) play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
                else play(SoundEvents.PLAYER_LEVELUP, 1.12f);
            }
            if (elapsed >= duration) visibility = Visibility.HIDE;
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor g, Font font, long elapsed) {
            if (generation != toastGeneration) return;
            int accent = invitation ? GOLD : icon.isEmpty() ? 0xffd0b4fa : 0xff9edb8a;
            panel(g, 0, 0, width(), height() - 2);
            TeamArt.frame(g, 4, 3, 25, 25, accent);
            g.text(font, fit(font, heading, width() - 38), 33, 5, accent, false);
            g.text(font, fit(font, line, width() - 38), 33, 17, TEXT, false);
            if (badge != null) BadgeBook.draw(g, badge, 6, 5, 20);
            else if (invitation) TeamArt.letter(g, 6, 8, true);
            else if (!icon.isEmpty()) g.item(icon, 8, 7);
            else {
                var connection = Minecraft.getInstance().getConnection();
                var info =
                        connection == null || actor.isEmpty()
                                ? null
                                : connection.getPlayerInfo(actor);
                if (info != null)
                    PlayerFaceExtractor.extractRenderState(g, info.getSkin(), 8, 7, 16);
                else fox(g, 8, 7);
            }
        }
    }

    private static int bossClearance(Minecraft client, int width, float panelWidth) {
        if (width >= 2 * (panelWidth + 178)) return 0;
        var overlay = (BossOverlayAccessor) client.gui.hud.getBossOverlay();
        int bars = Math.max(demoAt != 0 ? 1 : 0, overlay.together$events().size());
        // Vanilla stops adding rows at one third of the screen.
        int maxRows =
                Math.max(1, Math.ceilDiv(client.getWindow().getGuiScaledHeight() / 3 - 12, 19));
        return bars == 0 ? 0 : TOP_MARGIN + 6 + 19 * Math.min(maxRows, bars);
    }

    public static int toastTop(int width) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return TOP_MARGIN;
        boolean effects = !mc.player.getActiveEffects().isEmpty();
        int top = Math.max(effects ? 56 : TOP_MARGIN, bossClearance(mc, width, 160));
        if ((visible && count >= 0 || demoAt != 0) && !hudHidden(mc)) {
            float zoom = Math.min(scale / 100f, (width - 16) / 150f);
            if (right || width < 172 + 150 * zoom)
                top =
                        Math.max(
                                top,
                                Math.max(
                                                right && effects ? 60 : TOP_MARGIN,
                                                bossClearance(mc, width, 150 * zoom))
                                        + Math.round(
                                                (cardHeight(cooldownSeconds(now())) + 2) * zoom)
                                        + 4);
        }
        return top;
    }

    private static void preview(long time) {
        long age = time - demoAt;
        int step = (int) (age / 3500);
        if (age >= 14000) step = age >= 21000 ? 7 : 4 + (int) Math.min(2, (age - 14000) / 800);
        if (step == demoStep) return;
        demoStep = step;
        switch (step) {
            case 0 -> award("FoxBeta", Component.literal("Горячая штучка"), 1);
            case 1 -> award("", Component.empty(), 4);
            case 2 -> unlock(AbilityType.GET_INTO_BOAT, 1);
            case 3 -> {
                unlock(AbilityType.OPEN_CHEST, 1);
                celebrate(250);
            }
            case 4 -> social("member:FoxBeta", "FoxBeta", "Команда Foxes", "FoxBeta в команде");
            case 5 -> unlock(AbilityType.SPRINT, 1);
            case 6 -> invite("FoxBeta", "Foxes");
            default -> {
                demoAt = 0;
                clearEvents();
            }
        }
    }

    static boolean drawError(
            GuiGraphicsExtractor g, Font font, int center, int bottom, int maxWidth) {
        long age = now() - errorAt;
        if (error.isEmpty() || age >= 3200) return false;
        int width = Math.min(maxWidth, Math.max(136, font.width(error) + 28));
        var lines = font.split(Component.literal(error), width - 28);
        int height = lines.size() * 10 + 10;
        int x = center - width / 2, y = bottom - height;
        TeamArt.frame(g, x, y, width, height, 0xffa65346);
        int mid = y + height / 2;
        g.fill(x + 8, mid - 5, x + 10, mid + 1, 0xffff907e);
        g.fill(x + 8, mid + 3, x + 10, mid + 5, 0xffff907e);
        for (int i = 0; i < lines.size(); i++)
            g.text(font, lines.get(i), x + 18, y + 5 + i * 10, 0xffffa696, false);
        return true;
    }

    public static boolean onLockMessage(Component message) {
        AbilityType ability = LockCard.fromMessage(message);
        if (ability == null || LockCard.current(ability) == null) return false;
        long time = now();
        // Coalesce client/server echoes and held keys, even after the card slides away.
        if (ability != lastBlocked || time - lastAttempt > 450) {
            if (lockDemo || ability != blocked || time - lockedAt >= LOCK_DURATION) {
                lockDemo = false;
                error = "";
                blocked = ability;
                lockedAt = time;
            }
        }
        lastBlocked = ability;
        lastAttempt = time;
        return true;
    }

    private static void drawLock(GuiGraphicsExtractor g, Font font, long time) {
        if (blocked == null) return;
        long age = time - lockedAt;
        var card = lockDemo ? new LockCard(blocked, 12, 20) : LockCard.current(blocked);
        if (age >= LOCK_DURATION || card == null) {
            blocked = null;
            lockDemo = false;
            return;
        }
        boolean reward = awardAt != 0 && time - awardAt < 3100;
        int width = Math.min(g.guiWidth() - 16, card.width(font));
        int y = g.guiHeight() - (reward ? 139 : 116) + slide(age, LOCK_DURATION);
        card.draw(g, font, (g.guiWidth() - width) / 2, y, width);
    }

    private static boolean hudHidden(Minecraft mc) {
        // showDebugScreen() also includes pinned entries such as FPS with F3 closed.
        return mc.gui.hud.isHidden() || mc.debugEntries.isOverlayVisible();
    }

    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof TeamScreen
                || mc.gui.screen() instanceof HeraldryScreen
                || mc.gui.screen() instanceof OfferingScreen
                || mc.gui.screen() instanceof RankingScreen
                || mc.player == null
                || hudHidden(mc)) return;
        long time = now();
        boolean ceremony = mc.gui.screen() == null && EventCeremony.draw(g, mc, time);
        if (demoAt != 0) preview(time);
        boolean demo = demoAt != 0;
        boolean rewardVisible = !ceremony && awardAt != 0 && time - awardAt < 3100;
        if (!drawError(
                g,
                mc.font,
                g.guiWidth() / 2,
                g.guiHeight() - (rewardVisible ? 98 : 73),
                Math.min(300, g.guiWidth() - 16))) drawLock(g, mc.font, time);
        if (ceremony || (!demo && count < 0)) return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        String label = demo ? "Foxes" : team.isEmpty() ? "Соло" : team;
        if (demo
                && ((BossOverlayAccessor) mc.gui.hud.getBossOverlay())
                        .together$events()
                        .isEmpty()) {
            EventRibbon.demo(g, font, time - demoAt);
        }
        boolean showMilestone = milestoneAt != 0 && time - milestoneAt < 3300;
        if (visible || demo) {
            float zoom = Math.min(scale / 100f, (w - 16) / 150f);
            boolean effects = !mc.player.getActiveEffects().isEmpty();
            int x = right ? Math.round(w - 8 - 150 * zoom) : 8;
            int y = Math.max(right && effects ? 60 : TOP_MARGIN, bossClearance(mc, w, 150 * zoom));
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(zoom, zoom);

            String score =
                    (demo
                                    ? switch (demoStep) {
                                        case 0 -> 143;
                                        case 1 -> 147;
                                        case 2 -> 150;
                                        default -> 250;
                                    }
                                    : count)
                            + " ◆";
            float target =
                    demo
                            ? switch (demoStep) {
                                case 0 -> .53f;
                                case 1 -> .80f;
                                default -> 1f;
                            }
                            : fraction();
            fill += (target - fill) * Math.clamp((time - lastFrame) / 145f, 0f, 1f);
            lastFrame = time;
            String hint =
                    demo
                            ? switch (demoStep) {
                                case 0 -> "До лодки · ещё 7";
                                case 1 -> "До лодки · ещё 3";
                                case 2 -> "Лодки открыты";
                                default -> "Веха достигнута";
                            }
                            : goal == null ? "Все пороги пройдены" : goal.getTitle().getString();
            String left = demo || goal == null ? "" : " · ещё " + (next - count);
            progressCard(
                    g,
                    font,
                    demo ? "Foxes · демо" : label,
                    score,
                    fill,
                    hint,
                    left,
                    cooldownSeconds(time));
            pose.popMatrix();
        }
        if (awardAt != 0 && time - awardAt < 3100) {
            String who = actor.isEmpty() ? label : actor;
            String earned = batch == 1 ? title.getString() : "Серия достижений";
            reward(g, font, who + " · " + earned, batch, h - 88 + slide(time - awardAt, 3100));
        }
        if (showMilestone) drawMilestone(g, font, label, milestone, time - milestoneAt);
    }

    static void progressCard(
            GuiGraphicsExtractor g,
            Font font,
            String label,
            String score,
            float value,
            String hint,
            String suffix) {
        progressCard(g, font, label, score, value, hint, suffix, 0);
    }

    private static int cooldownSeconds(long time) {
        if (demoAt != 0 || !team.isEmpty() || cooldownUntil == 0 || time >= cooldownUntil) return 0;
        return (int) Math.ceilDiv(cooldownUntil - time, 1000L);
    }

    private static int cardHeight(int seconds) {
        return CARD_HEIGHT
                + (seconds > 0 ? COOLDOWN_HEIGHT : 0)
                + (safeSeconds() > 0 ? COOLDOWN_HEIGHT : 0)
                + (showStar() ? COOLDOWN_HEIGHT : 0);
    }

    private static boolean showStar() {
        return demoAt == 0 && !Trailer.active() && StarCompass.active();
    }

    private static int safeSeconds() {
        if (demoAt != 0 || Trailer.active()) return 0;
        return (int) Math.max(0, Math.ceilDiv(safeguardUntil - now(), 1000L));
    }

    private static void safeRow(GuiGraphicsExtractor g, Font font, int y, int seconds) {
        g.fill(5, y - 2, 145, y - 1, 0xff58483c);
        TeamArt.shield(g, 7, y, true);
        String timer = clock(seconds);
        int timerX = 144 - font.width(timer);
        g.text(font, fit(font, "Защита сердец", timerX - 27), 22, y + 2, MUTED, false);
        g.text(font, timer, timerX, y + 2, 0xff9edbc8, false);
    }

    static String clock(int seconds) {
        int minutes = seconds / 60, remainder = seconds % 60;
        return (minutes < 10 ? "0" : "") + minutes + ":" + (remainder < 10 ? "0" : "") + remainder;
    }

    private static void cooldownRow(GuiGraphicsExtractor g, Font font, int seconds) {
        int y = CARD_HEIGHT;
        g.fill(5, y - 2, 145, y - 1, 0xff58483c);
        // Pixel hourglass
        g.fill(8, y + 1, 17, y + 2, GOLD);
        g.fill(8, y + 10, 17, y + 11, GOLD);
        for (int i = 0; i < 4; i++) {
            g.fill(9 + i, y + 2 + i, 16 - i, y + 3 + i, i == 0 ? MUTED : GOLD);
            g.fill(9 + i, y + 9 - i, 16 - i, y + 10 - i, i < 2 ? GOLD : 0xff84603e);
        }
        String timer = clock(seconds);
        int timerX = 144 - font.width(timer);
        g.text(font, fit(font, "Смена команды", timerX - 27), 22, y + 2, MUTED, false);
        g.text(font, timer, timerX, y + 2, GOLD, false);
    }

    private static void progressCard(
            GuiGraphicsExtractor g,
            Font font,
            String label,
            String score,
            float value,
            String hint,
            String suffix,
            int seconds) {
        panel(g, 0, 0, 150, cardHeight(seconds));
        if (seconds > 0) cooldownRow(g, font, seconds);
        int safe = safeSeconds();
        if (safe > 0) safeRow(g, font, CARD_HEIGHT + (seconds > 0 ? COOLDOWN_HEIGHT : 0), safe);
        if (showStar())
            StarCompass.draw(
                    g,
                    font,
                    CARD_HEIGHT
                            + (seconds > 0 ? COOLDOWN_HEIGHT : 0)
                            + (safe > 0 ? COOLDOWN_HEIGHT : 0));
        TeamArt.frame(g, 4, 6, 24, 25, 0xffbc864c);
        if (currentCrest != null && !team.isEmpty() && demoAt == 0 && !Trailer.active())
            HeraldryArt.draw(g, crestPixels(), 6, 8, 1);
        else fox(g, 8, 10);
        long age = now() - frameAt;
        if (frameAt != 0
                && age >= 0
                && age < 1800
                && !team.isEmpty()
                && demoAt == 0
                && !Trailer.active()) {
            int tint = HeraldryArt.METALS[HeraldryScreen.tierFor(count)];
            int distance = 10 + (int) (age / 400);
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + age * .003;
                TeamArt.diamond(
                        g,
                        16 + (int) (Math.cos(angle) * distance),
                        18 + (int) (Math.sin(angle) * distance),
                        i % 2 == 0 ? TEXT : tint);
            }
        }
        int scoreX = 144 - font.width(score);
        g.text(font, fit(font, label, scoreX - 35), 31, 5, GOLD, false);
        g.text(font, score, scoreX, 5, TEXT, false);
        TeamArt.meter(g, 31, 15, 113, 6, value, 8, GOLD);
        g.text(font, fit(font, hint, 113 - font.width(suffix)) + suffix, 31, 23, MUTED, false);
    }

    static void reward(GuiGraphicsExtractor g, Font font, String message, int amount, int y) {
        String plus = "+" + amount + " ◆";
        int badge = font.width(plus) + 12;
        String line = fit(font, message, g.guiWidth() - badge - 42);
        int width = font.width(line) + badge + 23;
        int x = (g.guiWidth() - width) / 2;
        panel(g, x, y, width, 21);
        TeamArt.diamond(g, x + 8, y + 10, GOLD);
        g.text(font, line, x + 15, y + 7, TEXT, false);
        int left = x + width - badge - 3;
        g.fill(left, y + 3, x + width - 3, y + 18, 0xff493322);
        g.text(font, plus, left + 6, y + 7, GOLD, false);
    }

    static void drawMilestone(
            GuiGraphicsExtractor g, Font font, String label, int milestone, long age) {
        int w = g.guiWidth();
        int y = g.guiHeight() / 2 - 20 + slide(age, 3300);
        TeamArt.frame(g, w / 2 - 101, y - 21, 202, 48, 0xffbc864c);
        int gap = font.width(label) / 2 + 9;
        for (int side = -1; side <= 1; side += 2) {
            int anchor = w / 2 + side * gap;
            int tip = w / 2 + side * 86;
            g.fill(Math.min(anchor, tip), y - 10, Math.max(anchor, tip), y - 9, 0xff95623f);
            TeamArt.diamond(g, anchor, y - 10, GOLD);
        }
        g.centeredText(font, label, w / 2, y - 14, TEXT);
        int[] pixels =
                demoAt != 0 || Trailer.active()
                        ? BadgeBook.sample("Foxes", milestone)
                        : team.isEmpty() ? null : BadgeBook.named(label);
        if (pixels != null) BadgeBook.draw(g, pixels, w / 2 - 13, y - 44, 26);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w / 2f, y);
        float factor = 1.8f + .18f * (float) Math.sin(Math.PI * Math.min(1, age / 340f));
        String caption = milestone + " достижений";
        factor = Math.min(factor, 184f / font.width(caption));
        pose.scale(factor, factor);
        g.centeredText(font, caption, 0, 0, GOLD);
        pose.popMatrix();
        for (int i = 0; i < 18; i++) {
            double angle = i * Math.PI / 9;
            double radius = .65 + Math.min(1, age / 600.0) * .35;
            int x = w / 2 + (int) (Math.cos(angle) * radius * 107);
            int py = y + (int) (Math.sin(angle) * radius * 33);
            int size = 1 + (int) ((age / 190 + i) % 2);
            g.fill(x, py, x + size, py + size, i % 3 == 0 ? TEXT : GOLD);
        }
    }

    private static int slide(long age, int duration) {
        float t = Math.clamp(Math.min(age, duration - age) / 200f, 0f, 1f);
        return Math.round(8 * (1 - t) * (1 - t));
    }

    static String fit(Font font, String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x, y + 2, x + w, y + h + 2, 0x660c0a0a);
        g.fill(x, y, x + w, y + h, 0xff181519);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xff68584a);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xff282324);
    }

    static void fox(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x + 1, y + 1, x + 5, y + 7, GOLD);
        g.fill(x + 11, y + 1, x + 15, y + 7, GOLD);
        g.fill(x + 1, y + 4, x + 15, y + 11, 0xffed903c);
        g.fill(x + 1, y + 9, x + 15, y + 11, TEXT);
        g.fill(x + 3, y + 11, x + 13, y + 13, TEXT);
        g.fill(x + 6, y + 13, x + 10, y + 15, TEXT);
        g.fill(x + 4, y + 7, x + 6, y + 9, 0xff30222a);
        g.fill(x + 10, y + 7, x + 12, y + 9, 0xff30222a);
        g.fill(x + 7, y + 11, x + 9, y + 13, 0xff30222a);
    }
}

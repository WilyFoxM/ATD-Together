package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.AchieveToDoMod;
import com.diskree.achievetodo.ability.AbilityType;
import com.diskree.achievetodo.client.AchieveToDoClient;
import com.diskree.achievetodo.networking.s2c.TogetherHudPayload;
import com.diskree.achievetodo.together.Team;
import com.mojang.brigadier.arguments.IntegerArgumentType;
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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.*;

public final class TogetherHud {
    static final int GOLD = 0xfff9b555, TEXT = 0xffffefdc, MUTED = 0xffd7c6b7;
    private record Notice(String actor, String heading, String line) {}
    private static final java.util.ArrayDeque<Notice> notices = new java.util.ArrayDeque<>();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("atd-together-hud.properties");
    private static final Properties settings = new Properties();
    private static boolean visible = true, right;
    private static int scale = 100;
    private static String team = "";
    private static int count = -1, previous, next, milestone, batch, unlocked;
    private static AbilityType goal, ability;
    private static ItemStack icon = ItemStack.EMPTY;
    private static long awardAt, unlockAt, milestoneAt, socialAt, demoAt;
    private static String actor = "", socialActor = "", socialTitle = "", socialLine = "";
    private static Component title = Component.empty();
    private static int demoStep = -1;
    private static float fill = 0;
    private static long lastFrame;

    private static long now() { return System.nanoTime() / 1_000_000L; }

    public static void register() {
        TeamScreen.register();
        if (Files.isRegularFile(FILE)) {
            try (var in = Files.newBufferedReader(FILE)) {
                settings.load(in);
                scale = Math.clamp(Integer.parseInt(settings.getProperty("scale", "100")), 70, 150);
                right = Boolean.parseBoolean(settings.getProperty("right"));
                visible = Boolean.parseBoolean(settings.getProperty("visible", "true"));
            } catch (Exception ex) { AchieveToDoMod.logger.warn("Cannot read HUD preferences", ex); }
        }
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, AchieveToDoMod.getIdentifier("together"),
            (graphics, delta) -> draw(graphics));
        ClientPlayNetworking.registerGlobalReceiver(TogetherHudPayload.ID, (msg, ctx) ->
            ctx.client().execute(() -> receive(msg)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            count = -1;
            team = "";
            goal = null;
            demoAt = lastFrame = 0;
            clearEvents();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) ->
            dispatcher.register(literal("atdhud")
                .then(literal("demo").executes(c -> {
                    clearEvents();
                    demoAt = now();
                    demoStep = -1;
                    return 1;
                }))
                .then(literal("stop").executes(c -> { demoAt = 0; clearEvents(); return 1; }))
                .then(literal("toggle").executes(c -> { visible = !visible; return save(); }))
                .then(literal("left").executes(c -> { right = false; return save(); }))
                .then(literal("right").executes(c -> { right = true; return save(); }))
                .then(literal("scale").then(argument("percent", IntegerArgumentType.integer(70, 150))
                    .executes(c -> { scale = IntegerArgumentType.getInteger(c, "percent"); return save(); })))));
    }

    private static int save() {
        settings.setProperty("scale", Integer.toString(scale));
        settings.setProperty("visible", Boolean.toString(visible));
        settings.setProperty("right", Boolean.toString(right));
        try (var out = Files.newBufferedWriter(FILE)) {
            settings.store(out, "ATD Together HUD");
        } catch (Exception ex) { AchieveToDoMod.logger.warn("Cannot save HUD preferences", ex); }
        return 1;
    }

    public static boolean replacesToast(AdvancementHolder holder) {
        if (count < 0) return false;
        String ns = holder.id().getNamespace();
        return AbilityType.findByAdvancement(holder) != null ||
            (!team.isEmpty() && (ns.equals("minecraft") || ns.equals("blazeandcave"))
                && !holder.id().getPath().startsWith("technical/"));
    }

    private static void clearEvents() {
        awardAt = unlockAt = milestoneAt = socialAt = 0;
        notices.clear();
        batch = unlocked = 0;
    }

    private static void receive(TogetherHudPayload msg) {
        if (!msg.kind().equals("progress")) {
            if (demoAt != 0) return;
            String name = msg.actor();
            String heading = "Команда " + msg.team();
            switch (msg.kind()) {
                case "milestone" -> celebrate(msg.total());
                case "invite" -> social(name, "Приглашение в " + msg.team(), "Откройте меню команды");
                case "join" -> social(name, heading, name + " в команде");
                case "leave" -> social(name, "Выход из " + msg.team(), name);
                case "kick" -> social(name, "Исключение из " + msg.team(), name);
                case "leader" -> social(name, "Новый лидер " + msg.team(), name);
                case "disband" -> social("", heading, "Команда распущена");
            }
            return;
        }
        int old = count;
        if (!team.equals(msg.team()) && demoAt == 0) awardAt = unlockAt = milestoneAt = 0;
        boolean gained = old >= 0 && team.equals(msg.team()) && msg.earned() > 0 && msg.total() > old && demoAt == 0;
        team = msg.team();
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
                    if (gained && required > old) { opened = a; n++; }
                } else if (required < next) {
                    goal = a;
                    next = required;
                }
            }
        }
        if (!gained) { fill = fraction(); return; }
        if (!team.isEmpty()) award(msg.actor(), msg.title(), msg.earned());
        if (opened != null) unlock(opened, n);
        if (team.isEmpty()) {
            int reached = Team.milestoneAt(count);
            if (reached > old) celebrate(reached);
        }
    }

    static int progressCount() { return count; }
    static int threshold() { return next; }
    static AbilityType nextAbility() { return goal; }
    static float fraction() { return goal == null ? 1f : (float)(count - previous) / (next - previous); }

    private static void play(SoundEvent sound, float pitch) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, .32f));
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
        long time = now();
        boolean merge = unlockAt != 0 && time - unlockAt < 2200;
        unlocked = (merge ? unlocked : 0) + amount;
        ability = a;
        var item = a.getIcon();
        icon = new ItemStack(item == null ? Items.NETHER_STAR : item);
        unlockAt = milestoneAt != 0 && time - milestoneAt < 300 ? milestoneAt : time;
        if (!merge) play(SoundEvents.PLAYER_LEVELUP, 1.12f);
    }

    private static void celebrate(int value) {
        milestoneAt = now();
        if (unlockAt != 0 && milestoneAt - unlockAt < 300) unlockAt = milestoneAt;
        milestone = value;
        play(SoundEvents.AMETHYST_BLOCK_CHIME, .85f);
    }

    private static void social(String name, String heading, String line) {
        if (notices.size() >= 4) notices.removeFirst();
        notices.addLast(new Notice(name, heading, line));
    }

    private static void preview(long time) {
        int step = (int)((time - demoAt) / 3500);
        if (step == demoStep) return;
        demoStep = step;
        switch (step) {
            case 0 -> award("FoxBeta", Component.literal("Горячая штучка"), 1);
            case 1 -> award("", Component.empty(), 4);
            case 2 -> unlock(AbilityType.GET_INTO_BOAT, 1);
            case 3 -> { unlock(AbilityType.OPEN_CHEST, 1); celebrate(250); }
            case 4 -> social("FoxBeta", "Команда Foxes", "FoxBeta в команде");
            case 5 -> social("FoxBeta", "Приглашение в Foxes", "Откройте меню команды");
            default -> { demoAt = 0; clearEvents(); }
        }
    }

    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof TeamScreen || mc.player == null || mc.gui.hud.isHidden() || mc.getDebugOverlay().showDebugScreen()) return;
        long time = now();
        if (demoAt != 0) preview(time);
        boolean demo = demoAt != 0;
        if (!demo && count < 0) return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight();
        String label = demo ? "Foxes" : team.isEmpty() ? "Соло" : team;
        boolean showMilestone = milestoneAt != 0 && time - milestoneAt < 3300;
        boolean showAbility = unlockAt != 0 && time - unlockAt < 3300
            && (!showMilestone || unlockAt >= milestoneAt - 300);
        boolean centerBusy = showAbility || showMilestone;
        boolean compact = h < 440;
        if (visible || demo) {
            float zoom = Math.min(scale / 100f, (w - 16) / 150f);
            boolean effects = !mc.player.getActiveEffects().isEmpty();
            boolean drawRight = right && !(compact && centerBusy && effects);
            int x = drawRight ? Math.round(w - 8 - 150 * zoom) : 8;
            int y = drawRight && effects ? 60 : 8;
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(zoom, zoom);
            panel(g, 0, 0, 150, 36);
            fox(g, 6, 10);
            String score = (demo ? switch (demoStep) { case 0 -> 143; case 1 -> 147; case 2 -> 150; default -> 250; } : count) + " ◆";
            g.text(font, demo ? "Foxes · демо" : label, 27, 5, GOLD);
            g.text(font, score, 144 - font.width(score), 5, GOLD);
            float target = demo ? switch (demoStep) { case 0 -> .53f; case 1 -> .80f; default -> 1f; } : fraction();
            fill += (target - fill) * Math.clamp((time - lastFrame) / 145f, 0f, 1f);
            lastFrame = time;
            g.fill(27, 16, 144, 19, 0xff594b40);
            g.fill(27, 16, 27 + Math.round(117 * fill), 19, GOLD);
            String hint = demo ? switch (demoStep) {
                case 0 -> "До лодки · ещё 7";
                case 1 -> "До лодки · ещё 3";
                case 2 -> "Лодки открыты";
                default -> "Веха достигнута";
            } : goal == null ? "Все пороги пройдены" : goal.getTitle().getString();
            String left = demo || goal == null ? "" : " · ещё " + (next - count);
            g.text(font, fit(font, hint, 117 - font.width(left)) + left, 27, 23, MUTED);
            pose.popMatrix();
        }
        if (awardAt != 0 && time - awardAt < 3100) {
            String who = actor.isEmpty() ? label : actor;
            String earned = batch == 1 ? title.getString() : "Серия достижений";
            String plus = " +" + batch + " ◆";
            String line = fit(font, who + " · " + earned, w - 34 - font.width(plus));
            int width = font.width(line) + font.width(plus) + 16;
            int x = (w - width) / 2, y = h - 88 + slide(time - awardAt, 3100);
            panel(g, x, y, width, 21);
            g.text(font, line, x + 8, y + 7, TEXT);
            g.text(font, plus, x + width - 8 - font.width(plus), y + 7, GOLD);
        }
        if (centerBusy && compact && socialAt != 0 && time - socialAt < 3400) {
            if (notices.size() < 4) notices.addFirst(new Notice(socialActor, socialTitle, socialLine));
            socialAt = 0;
        }
        if (!(centerBusy && compact) && !notices.isEmpty() && (socialAt == 0 || time - socialAt >= 3400)) {
            var notice = notices.removeFirst();
            socialActor = notice.actor();
            socialTitle = notice.heading();
            socialLine = notice.line();
            socialAt = time;
            play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
        }
        if (socialAt != 0 && time - socialAt < 3400) {
            int x = right ? 8 : w - 166;
            int y = !right && !mc.player.getActiveEffects().isEmpty() ? 60 : 8;
            if (w < 182 + scale * 1.5f) y = Math.max(y, (right && !mc.player.getActiveEffects().isEmpty() ? 67 : 15) + Math.round(scale * .36f));
            y -= slide(time - socialAt, 3400);
            toast(g, font, x, y, socialTitle, socialLine);
            var info = mc.getConnection() == null || socialActor.isEmpty() ? null : mc.getConnection().getPlayerInfo(socialActor);
            if (info != null) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x + 7, y + 8, 16);
            else fox(g, x + 7, y + 8);
        }
        // Share the centre when a single achievement triggers both events.
        int centerY = h / 2 - 20;
        if (showAbility) {
            long age = time - unlockAt;
            String heading = unlocked == 1 ? "Способность открыта" : "Открыто способностей · " + unlocked;
            String name = ability.getTitle().getString();
            if (showMilestone) {
                g.centeredText(font, fit(font, "Открыто · " + name + (unlocked > 1 ? "  +" + (unlocked - 1) : ""), w - 42),
                    w / 2, centerY + 25, TEXT);
            } else {
                float pop = (float)Math.sin(Math.PI * Math.min(1, age / 360f));
                float zoom = Math.min(1.38f + .12f * pop, (w - 28f) / 198f);
                var pose = g.pose();
                pose.pushMatrix();
                pose.translate(w / 2f, centerY + slide(age, 3300));
                pose.scale(zoom, zoom);
                panel(g, -99, -18, 198, 36);
                g.fill(-97, -16, -95, 16, GOLD);
                g.item(icon, -88, -8);
                g.text(font, fit(font, heading, 156), -64, -10, GOLD);
                g.text(font, fit(font, name, 156), -64, 2, TEXT);
                pose.popMatrix();
            }
        }
        if (showMilestone) {
            long age = time - milestoneAt;
            int y = centerY + slide(age, 3300);
            g.centeredText(font, "✦  " + label + "  ✦", w / 2, y - 14, TEXT);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(w / 2f, y);
            float factor = 1.8f + .18f * (float)Math.sin(Math.PI * Math.min(1, age / 340f));
            pose.scale(factor, factor);
            g.centeredText(font, milestone + " достижений", 0, 0, GOLD);
            pose.popMatrix();
            for (int i = 0; i < 18; i++) {
                if (showAbility && i >= 2 && i <= 7) continue;
                double angle = i * Math.PI / 9;
                double radius = .65 + Math.min(1, age / 600.0) * .35;
                int x = w / 2 + (int)(Math.cos(angle) * radius * 107);
                int py = y + (int)(Math.sin(angle) * radius * 33);
                int size = 1 + (int)((age / 190 + i) % 2);
                g.fill(x, py, x + size, py + size, i % 3 == 0 ? TEXT : GOLD);
            }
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

    private static void toast(GuiGraphicsExtractor g, Font font, int x, int y, String heading, String line) {
        panel(g, x, y, 158, 33);
        g.fill(x + 1, y + 2, x + 3, y + 31, GOLD);
        g.text(font, fit(font, heading, 124), x + 28, y + 6, GOLD);
        g.text(font, fit(font, line, 124), x + 28, y + 18, TEXT);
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

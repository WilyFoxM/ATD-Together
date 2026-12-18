package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.Locale;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class Trailer {
    private enum Scene {
        INVITE(9000, 4200),
        TEAM(16000, 5000),
        PROGRESS(24000, 6000),
        STACK(32000, 6600),
        MILESTONE(43000, 3300);
        final int start, duration;

        Scene(int start, int duration) {
            this.start = start;
            this.duration = duration;
        }
    }

    private static Trailer current;
    private final Scene solo;
    private final long started = System.nanoTime();
    private TeamScreen menu;
    private final Notice invitation =
            new Notice("Ember", "Команда Foxes", "Вас пригласили", ItemStack.EMPTY);
    private final Notice[] stack = {
        new Notice("Rowan", "Команда Foxes", "Rowan в игре", ItemStack.EMPTY),
        new Notice("Ember", "Ember · +1 ◆", "Время копать!", new ItemStack(Items.WOODEN_PICKAXE)),
        new Notice("", "Способность открыта", "Лодки", new ItemStack(Items.OAK_BOAT))
    };

    private Trailer(Scene solo) {
        this.solo = solo;
    }

    static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        var root = literal("trailer").executes(c -> start(null));
        for (var scene : Scene.values()) {
            root.then(literal(scene.name().toLowerCase(Locale.ROOT)).executes(c -> start(scene)));
        }
        return root;
    }

    private static int start(Scene scene) {
        stopDemo();
        current = new Trailer(scene);
        return 1;
    }

    static void stop() {
        current = null;
    }

    private long elapsed() {
        return (System.nanoTime() - started) / 1_000_000;
    }

    static boolean active() {
        if (current != null
                && current.elapsed()
                        >= (current.solo == null ? 60000 : current.solo.duration + 5000)) stop();
        return current != null;
    }

    public static boolean filming() {
        var mc = Minecraft.getInstance();
        return active() && mc.player != null && mc.gui.screen() == null && mc.gui.overlay() == null;
    }

    public static boolean render(GuiGraphicsExtractor g) {
        if (!filming()) return false;
        current.draw(g, Minecraft.getInstance().font);
        return true;
    }

    private void draw(GuiGraphicsExtractor g, Font font) {
        long time = elapsed();
        for (var scene : Scene.values()) {
            if (solo != null && solo != scene) continue;
            long age = time - (solo == null ? scene.start : 2500);
            if (age < 0 || age >= scene.duration) continue;
            switch (scene) {
                case INVITE -> toast(g, font, invitation, age, 0);
                case TEAM -> {
                    if (menu == null || menu.width != g.guiWidth() || menu.height != g.guiHeight())
                        menu = TeamScreen.forTrailer(g.guiWidth(), g.guiHeight());
                    menu.extractRenderState(g, -100, -100, 0f);
                }
                case PROGRESS -> progress(g, font, age);
                case STACK -> {
                    for (int i = 0; i < stack.length; i++) {
                        long local = age - i * 1200;
                        float rows = 0;
                        for (int j = i + 1; j < stack.length; j++)
                            rows += ease(age - j * 1200 + 220, 220);
                        toast(g, font, stack[i], local, rows);
                    }
                }
                case MILESTONE -> drawMilestone(g, font, "Foxes", 250, age);
            }
        }
    }

    private static float ease(long age, int duration) {
        float t = Math.clamp(age / (float) duration, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    private static void toast(GuiGraphicsExtractor g, Font font, Notice n, long age, float rows) {
        if (age < 0 || age >= 4200) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(
                g.guiWidth() - Math.round(168 * ease(Math.min(age, 4200 - age), 360)),
                8 + Math.round(34 * rows));
        n.extractRenderState(g, font, age);
        pose.popMatrix();
    }

    private static void progress(GuiGraphicsExtractor g, Font font, long age) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(8, Math.round(-36 + 44 * ease(Math.min(age, 6000 - age), 400)));
        panel(g, 0, 0, 150, 36);
        fox(g, 6, 10);
        g.text(font, "Foxes", 27, 5, GOLD);
        boolean earned = age >= 1800;
        String score = earned ? "43 ◆" : "42 ◆";
        g.text(font, score, 144 - font.width(score), 5, GOLD);
        g.fill(27, 16, 144, 19, 0xff594b40);
        g.fill(27, 16, 27 + Math.round(59 * ease(age - 1800, 650)), 19, GOLD);
        g.text(font, earned ? "До лодки · ещё 1" : "До лодки · ещё 2", 27, 23, MUTED);
        pose.popMatrix();
        if (earned && age < 4900) {
            String line = "Ember · Горячая штучка";
            String plus = "+1 ◆";
            int width = font.width(line) + font.width(plus) + 26;
            int x = (g.guiWidth() - width) / 2;
            int y = g.guiHeight() - Math.round(70 * ease(Math.min(age - 1800, 4900 - age), 380));
            panel(g, x, y, width, 22);
            g.text(font, line, x + 8, y + 7, TEXT);
            g.text(font, plus, x + width - 8 - font.width(plus), y + 7, GOLD);
        }
    }
}

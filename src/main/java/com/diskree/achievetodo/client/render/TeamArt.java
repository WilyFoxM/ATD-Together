package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class TeamArt {
    private TeamArt() {}

    static Button button(
            Font font,
            int x,
            int y,
            float scale,
            int w,
            String label,
            boolean primary,
            boolean danger,
            Runnable press) {
        return new Button(
                x,
                y,
                Math.round(scale * w),
                Math.round(scale * 22),
                Component.literal(fit(font, label, w - 6)),
                b -> press.run(),
                supplier -> supplier.get()) {
            @Override
            protected void extractContents(
                    GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
                g.pose().pushMatrix();
                g.pose().translate(getX(), getY());
                g.pose().scale(scale, scale);
                boolean gold = active && primary && !danger;
                boolean hover = active && isHoveredOrFocused();
                int edge =
                        !active
                                ? 0xff55463c
                                : hover ? TEXT : danger ? 0xffff8777 : gold ? GOLD : 0xff897565;
                int amber = hover ? 0xffa3541c : 0xff813e17;
                int fill = danger ? (hover ? 0xff963e37 : 0xff712e2b) : gold ? amber : 0xff43393a;
                g.fill(0, 0, w, 22, 0xff141214);
                g.fill(1, 1, w - 1, 20, edge);
                g.fill(2, 2, w - 2, 19, active ? fill : 0xff201c1e);
                if (active) {
                    g.fill(2, 2, w - 2, 3, danger ? 0xffbf5b4e : gold ? 0xffdc8938 : 0xff71605b);
                    g.fill(2, 17, w - 2, 19, danger ? 0xff471d1d : gold ? 0xff532812 : 0xff30282c);
                }
                int labelX = (w - font.width(getMessage())) / 2;
                g.text(font, getMessage(), labelX, 7, active ? TEXT : 0xffb0a49c, false);
                g.pose().popMatrix();
            }
        };
    }

    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge) {
        g.fill(x, y, x + w, y + h, 0xff161317);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 2, edge);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 3, 0xff2b2528);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0xff3d3333);
    }

    static void banner(GuiGraphicsExtractor g, int width) {
        var sky = MenuSky.current();
        int offset = (width - 320) / 2;
        g.fill(2, 2, width - 2, 46, sky.color(0xff24202c, 0xff805886, 0xff4199cc));
        g.fill(2, 30, width - 2, 46, sky.color(0xff332838, 0xffde7b68, 0xff79c5e1));
        g.fill(2, 38, width - 2, 46, sky.color(0xff503442, 0xffffc787, 0xffbce7e8));
        g.fill(2, 46, width - 2, 47, 0xff95623f);
        g.pose().pushMatrix();
        g.pose().translate(offset, 0);
        sky.cloud(g, 122, 15);
        sky.cloud(g, 193, 13);
        int disc = sky.color(0xffffc973, 0xffffdb79, 0xffffe275);
        g.fill(170, 9, 180, 23, disc);
        g.fill(168, 11, 182, 21, disc);
        g.fill(170, 11, 180, 17, sky.color(0xffffdf9d, 0xfffff1b3, 0xfffffbd6));
        g.fill(134, 11, 135, 13, sky.stars(0xffebbe84));
        g.fill(154, 8, 155, 9, sky.stars(0xffffe8c1));
        g.fill(190, 14, 195, 15, sky.stars(0xffffca76));
        g.fill(192, 12, 193, 17, sky.stars(0xffffca76));
        g.fill(205, 7, 206, 8, sky.stars(0xffebbe84));
        peak(
                g,
                182,
                19,
                sky.color(0xff775061, 0xffc37258, 0xff85b7bd),
                sky.color(0xff50384c, 0xff75506a, 0xff476e93));
        peak(
                g,
                151,
                16,
                sky.color(0xffab6954, 0xffffad63, 0xffe8f4ec),
                sky.color(0xff5d4050, 0xff875673, 0xff699cb4));
        peak(
                g,
                201,
                23,
                sky.color(0xff8a5860, 0xffe88560, 0xff99c9c4),
                sky.color(0xff50384c, 0xff75506a, 0xff476e93));
        peak(
                g,
                169,
                28,
                sky.color(0xff493344, 0xff774357, 0xff458c81),
                sky.color(0xff382a3d, 0xff523451, 0xff28546a));
        int ink = sky.color(0xff201c26, 0xff372338, 0xff183c45);
        pine(g, 130, 27, ink);
        pine(g, 140, 21, ink);
        pine(g, 156, 30, ink);
        pine(g, 187, 29, ink);
        pine(g, 207, 18, ink);
        pine(g, 214, 28, ink);
        g.pose().popMatrix();
        g.fill(2, 42, width - 2, 46, ink);
        sky.shade(g, width, offset + 116, offset + 231, 46);
        g.fill(4, 4, 7, 11, GOLD);
        g.fill(4, 4, 12, 6, GOLD);
        g.fill(width - 7, 4, width - 4, 11, GOLD);
        g.fill(width - 12, 4, width - 4, 6, GOLD);
    }

    private static void peak(GuiGraphicsExtractor g, int x, int top, int light, int dark) {
        for (int y = top; y < 42; y += 2) {
            int w = (y - top) * 3 / 2 + 2;
            g.fill(x - w, y, x, Math.min(y + 2, 42), dark);
            g.fill(x, y, x + w, Math.min(y + 2, 42), light);
        }
    }

    private static void pine(GuiGraphicsExtractor g, int x, int top, int ink) {
        g.fill(x - 1, top, x + 1, 43, ink);
        for (int i = 1; i <= 4; i++) {
            int y = top + 3 * i;
            g.fill(x - 2 * i, y, x + 2 * i, y + 2, ink);
            g.fill(x - 2 * i + 1, y - 2, x + 2 * i - 1, y, ink);
        }
    }

    static void letter(GuiGraphicsExtractor g, int x, int y, boolean sealed) {
        int paper = sealed ? 0xffffda92 : 0xffb5a499;
        g.fill(x - 1, y - 1, x + 21, y + 15, 0xff100f10);
        g.fill(x, y, x + 20, y + 14, paper);
        for (int i = 0; i < 5; i++) {
            g.fill(x + 2 * i, y + 1 + i, x + 2 * i + 2, y + 3 + i, 0xff79503e);
            g.fill(x + 18 - 2 * i, y + 1 + i, x + 20 - 2 * i, y + 3 + i, 0xff79503e);
        }
        if (sealed) {
            g.fill(x + 7, y + 5, x + 13, y + 11, 0xff9f3c30);
            g.fill(x + 8, y + 5, x + 12, y + 9, 0xffed786b);
        }
    }

    static void meter(
            GuiGraphicsExtractor g,
            int x,
            int y,
            int width,
            int h,
            float value,
            int segments,
            int color) {
        int end = x + 1 + Math.round((width - 2) * Math.clamp(value, 0f, 1f));
        g.fill(x, y, x + width, y + h, 0xff120f13);
        g.fill(x + 1, y + 1, x + width - 1, y + h - 1, 0xff544541);
        if (end > x + 1) {
            g.fill(x + 1, y + 1, end, y + h - 1, color);
            g.fill(x + 1, y + 1, end, y + 2, 0x55fff4bb);
            g.fill(x + 1, y + h - 2, end, y + h - 1, 0x55300f00);
        }
        for (int i = 1; i < segments; i++) {
            int mark = x + (width - 2) * i / segments;
            g.fill(mark, y + 1, mark + 1, y + h - 1, 0x770f0b0c);
        }
    }

    static void shield(GuiGraphicsExtractor g, int x, int y, boolean heart) {
        int edge = 0xff9edbc8;
        g.fill(x, y, x + 11, y + 7, edge);
        g.fill(x + 1, y + 7, x + 10, y + 9, edge);
        g.fill(x + 3, y + 9, x + 8, y + 10, edge);
        g.fill(x + 5, y + 10, x + 6, y + 11, edge);
        g.fill(x + 1, y + 1, x + 10, y + 7, 0xff22413d);
        g.fill(x + 3, y + 7, x + 8, y + 8, 0xff22413d);
        if (heart) {
            g.fill(x + 3, y + 2, x + 5, y + 4, 0xffff8883);
            g.fill(x + 6, y + 2, x + 8, y + 4, 0xffff8883);
            g.fill(x + 3, y + 3, x + 8, y + 5, 0xffff7473);
            g.fill(x + 4, y + 5, x + 7, y + 6, 0xffff7473);
            g.fill(x + 5, y + 6, x + 6, y + 7, 0xffff7473);
        } else g.fill(x + 5, y + 1, x + 9, y + 7, 0xff56897c);
    }

    static void diamond(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 2, y, x + 3, y + 1, color);
        g.fill(x - 1, y - 1, x + 2, y + 2, color);
        g.fill(x, y - 2, x + 1, y + 3, color);
        g.fill(x, y - 1, x + 1, y, 0xffffecc1);
    }
}

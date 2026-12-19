package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.GOLD;

import net.minecraft.client.gui.GuiGraphicsExtractor;

final class TeamArt {
    private TeamArt() {}

    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge) {
        g.fill(x, y, x + w, y + h, 0xff161317);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 2, edge);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 3, 0xff2b2528);
        g.fill(x + 2, y + 2, x + w - 2, y + 3, 0xff3d3333);
    }

    static void banner(GuiGraphicsExtractor g) {
        g.fill(2, 2, 318, 46, 0xff24202c);
        g.fill(2, 30, 318, 46, 0xff332838);
        g.fill(2, 38, 318, 46, 0xff503442);
        g.fill(2, 46, 318, 47, 0xff95623f);
        // Moon and stepped ridges between the crest and controls.
        g.fill(170, 9, 180, 23, 0xffffc973);
        g.fill(168, 11, 182, 21, 0xffffc973);
        g.fill(170, 11, 180, 17, 0xffffdf9d);
        g.fill(134, 11, 135, 13, 0xffebbe84);
        g.fill(154, 8, 155, 9, 0xffffe8c1);
        g.fill(190, 14, 195, 15, 0xffffca76);
        g.fill(192, 12, 193, 17, 0xffffca76);
        g.fill(205, 7, 206, 8, 0xffebbe84);
        peak(g, 182, 19, 0xff775061, 0xff50384c);
        peak(g, 151, 16, 0xffab6954, 0xff5d4050);
        peak(g, 201, 23, 0xff8a5860, 0xff50384c);
        peak(g, 169, 28, 0xff493344, 0xff382a3d);
        pine(g, 130, 27);
        pine(g, 140, 21);
        pine(g, 156, 30);
        pine(g, 187, 29);
        pine(g, 207, 18);
        pine(g, 214, 28);
        g.fill(2, 42, 318, 46, 0xff201c26);
        g.fill(4, 4, 7, 11, GOLD);
        g.fill(4, 4, 12, 6, GOLD);
        g.fill(313, 4, 316, 11, GOLD);
        g.fill(308, 4, 316, 6, GOLD);
    }

    private static void peak(GuiGraphicsExtractor g, int x, int top, int light, int dark) {
        for (int y = top; y < 42; y += 2) {
            int w = (y - top) * 3 / 2 + 2;
            g.fill(x - w, y, x, Math.min(y + 2, 42), dark);
            g.fill(x, y, x + w, Math.min(y + 2, 42), light);
        }
    }

    private static void pine(GuiGraphicsExtractor g, int x, int top) {
        int ink = 0xff201c26;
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

    static void diamond(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x - 2, y, x + 3, y + 1, color);
        g.fill(x - 1, y - 1, x + 2, y + 2, color);
        g.fill(x, y - 2, x + 1, y + 3, color);
        g.fill(x, y - 1, x + 1, y, 0xffffecc1);
    }
}

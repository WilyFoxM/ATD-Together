package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class AltarArt {
    private static final String[] HEART = {
        "..rr...rr..", ".rwwr.rrrr.", "rwwrrrrrrrd", "rwrrrrrrrrd", "rrrrrrrrrdd",
        ".rrrrrrrdd.", "..rrrrrdd..", "...rrrdd...", "....rdd....", ".....d....."
    };

    static void draw(
            GuiGraphicsExtractor g,
            Font font,
            int hearts,
            boolean used,
            boolean team,
            int fallen,
            long age) {
        TeamArt.frame(g, 10, 52, 146, 116, 0xff926538);
        TeamArt.frame(g, 164, 52, 146, 116, 0xff715367);
        g.centeredText(font, "Благословение", 83, 62, GOLD);
        g.centeredText(font, "Воскрешение", 237, 62, 0xffffc6cc);
        int y = 97 + (int) Math.round(2 * Math.sin(age * .003));
        for (int side : new int[] {-1, 1}) {
            for (int feather = 0; feather < 5; feather++) {
                int length = 24 - feather * 4;
                for (int i = 0; i < length; i++) {
                    int x = 83 + side * (12 + i), top = y - 6 + feather * 4 - (i * i / 54);
                    g.fill(x, top, x + 1, top + 3, 0xffbe884b);
                    g.fill(x, top, x + 1, top + 2, feather < 2 ? 0xffffedbf : 0xfff9c97e);
                }
            }
            TeamArt.diamond(g, 83 + side * 47, 96 - y + 98, GOLD);
            g.fill(83 + side * 9, y - 14, 84 + side * 9, y - 11, GOLD);
        }
        g.fill(75, y - 15, 92, y - 14, GOLD);
        g.fill(75, y - 12, 92, y - 11, 0xffffedbf);
        for (int row = 0; row < HEART.length; row++)
            for (int col = 0; col < 11; col++) {
                char pixel = HEART[row].charAt(col);
                if (pixel == '.') continue;
                int x = 72 + col * 2, top = y - 8 + row * 2;
                g.fill(
                        x,
                        top,
                        x + 2,
                        top + 2,
                        pixel == 'w' ? 0xffffddd4 : pixel == 'd' ? 0xffa53e49 : 0xffff7370);
            }
        boolean can = !used && hearts > 0 && hearts < 10;
        String state =
                hearts == 0
                        ? "Ивент не активен"
                        : used
                                ? "Уже получено"
                                : hearts >= 10
                                        ? "Сердца целы"
                                        : hearts + " ♥   →   " + (hearts + 1) + " ♥";
        g.centeredText(font, state, 83, 121, can ? 0xffabedb3 : TEXT);
        g.centeredText(font, "Одно сердце", 83, 139, MUTED);
        g.centeredText(font, "за ивент", 83, 151, MUTED);
        if (fallen == 0) {
            TeamArt.diamond(g, 237, 96, GOLD);
            g.centeredText(font, team ? "Нет выбывших" : "Нужна команда", 237, 112, TEXT);
        }
        g.centeredText(
                font,
                fit(font, fallen == 0 ? "5 ♥ + два трофея" : "3 ♥  ·  защита 05:00", 132),
                237,
                152,
                MUTED);
    }
}

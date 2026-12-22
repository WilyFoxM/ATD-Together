package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.GOLD;

import com.diskree.achievetodo.together.Palette;
import java.util.regex.Pattern;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.BossEvent;

public final class EventRibbon {
    private EventRibbon() {}

    // EventBar sends a random UUID. Check its palette and clock format on existing servers.
    private static final String CLOCK = "(?:[0-9]{2}:[0-9]{2}|(?:[0-9]+д )?[0-9]+ч [0-9]+м)";
    private static final Pattern TITLE =
            Pattern.compile(
                    "Старт "
                            + CLOCK
                            + "|"
                            + CLOCK
                            + "(?:  [|]  PvP [0-4]:[0-5][0-9]:[0-5][0-9])?  [|]  №1 (?:—|.+ [0-9]+ ◆)");

    public static boolean matches(BossEvent event) {
        var name = event.getName();
        var color = name.getStyle().getColor();
        if (event.getOverlay() != BossEvent.BossBarOverlay.PROGRESS
                || color == null
                || color.getValue() != Palette.TEXT) return false;
        return TITLE.matcher(name.getString()).matches();
    }

    // The vanilla overlay draws the formatted title afterwards and advances by 19 pixels.
    public static void draw(
            GuiGraphicsExtractor g,
            int center,
            int y,
            int titleWidth,
            float progress,
            BossEvent.BossBarColor color,
            String title) {
        int start = title.indexOf("№1 [");
        int end = title.indexOf(']', start + 4);
        String team = start >= 0 && end > start + 4 ? title.substring(start + 4, end) : "";
        var pixels =
                team.isEmpty()
                        ? null
                        : title.startsWith("Демо")
                                ? BadgeBook.sample(team, 250)
                                : BadgeBook.named(team);
        int half = Math.max(94, titleWidth / 2 + (pixels == null ? 17 : 24));
        int tint =
                switch (color) {
                    case RED -> 0xffff8777;
                    case GREEN -> 0xff9edb8a;
                    default -> GOLD;
                };
        TeamArt.frame(g, center - half, y - 12, half * 2, 19, 0xff95623f);
        if (title.contains("  PvP ")) TeamArt.shield(g, center - half + 4, y - 12, false);
        else TeamArt.diamond(g, center - half + 8, y - 5, GOLD);
        if (pixels == null) TeamArt.diamond(g, center + half - 9, y - 5, GOLD);
        else {
            TeamArt.frame(g, center + half - 20, y - 12, 20, 19, 0xff95623f);
            BadgeBook.draw(g, pixels, center + half - 17, y - 10, 14);
        }
        TeamArt.meter(
                g,
                center - half + 5,
                y - 1,
                half * 2 - (pixels == null ? 10 : 29),
                5,
                progress,
                12,
                tint);
    }

    static void demo(GuiGraphicsExtractor g, Font font, long age) {
        int seconds = 45 - (int) (age / 1000);
        Component title =
                Palette.text("Демо · 00:" + seconds)
                        .append(Palette.muted("  |  "))
                        .append(Palette.accent("№1 "))
                        .append(Palette.text("[Foxes]"))
                        .append(Palette.accent(" 250 ◆"));
        int center = g.guiWidth() / 2;
        int width = font.width(title);
        draw(
                g,
                center,
                TogetherHud.TOP_MARGIN + 12,
                width,
                seconds / 60f,
                seconds > 30 ? BossEvent.BossBarColor.GREEN : BossEvent.BossBarColor.YELLOW,
                title.getString());
        g.text(font, title, center - width / 2, TogetherHud.TOP_MARGIN + 3, -1);
    }
}

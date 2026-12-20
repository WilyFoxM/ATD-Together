package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.level.GameType;

/** The vanilla tab list still controls visibility and which players are listed. */
public final class TogetherTab {
    private TogetherTab() {}

    private static final int COLUMN = 206;

    private record Row(PlayerInfo player, String team, int score, boolean own, boolean self) {}

    public static boolean draw(GuiGraphicsExtractor g, List<PlayerInfo> players) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || players.isEmpty() || progressCount() < 0) return false;
        var font = mc.font;
        var rows = new ArrayList<Row>(players.size());
        for (var player : players) {
            var group = player.getTeam();
            if (group == null
                    || !group.getName().startsWith("atdt_")
                    || player.getTabListDisplayName() != null) return false;
            String name = group.getPlayerPrefix().getString().trim();
            if (name.startsWith("[") && name.endsWith("]"))
                name = name.substring(1, name.length() - 1);
            String suffix = group.getPlayerSuffix().getString().trim();
            if (suffix.length() < 3 || !suffix.startsWith("<") || !suffix.endsWith(">"))
                return false;
            int points;
            try {
                points = Integer.parseInt(suffix, 1, suffix.length() - 1, 10);
            } catch (NumberFormatException e) {
                return false;
            }
            boolean self = mc.player.getUUID().equals(player.getProfile().id());
            rows.add(new Row(player, name, points, group == mc.player.getTeam(), self));
        }
        rows.sort(
                Comparator.comparing(Row::own)
                        .reversed()
                        .thenComparing(Comparator.comparingInt(Row::score).reversed())
                        .thenComparing(Row::team)
                        .thenComparing(
                                r -> r.player().getProfile().name(),
                                String.CASE_INSENSITIVE_ORDER));
        int columns = Math.ceilDiv(rows.size(), 20);
        int height = g.guiHeight(), width = g.guiWidth();
        int per = Math.ceilDiv(rows.size(), columns);
        int w = columns * COLUMN + 14, h = 34 + per * 17;
        int top = Math.min(68, height / 4);
        float zoom = Math.min(1.1f, Math.min((width - 12f) / w, (height - top - 42f) / h));
        if (zoom < .5f) return false;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(Math.round((width - w * zoom) / 2f), top);
        pose.scale(zoom, zoom);
        TeamArt.frame(g, 0, 0, w, h, 0xffa27249);
        g.fill(3, 3, w - 3, 24, 0xff302533);
        TeamArt.diamond(g, 12, 13, GOLD);
        g.text(font, "ATD · Together", 21, 9, GOLD, false);
        String online = "В сети · " + players.size();
        g.text(font, online, w - 11 - font.width(online), 9, TEXT, false);
        g.fill(6, 23, w - 6, 24, 0xff895d3e);
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int x = 8 + i / per * COLUMN, y = 27 + i % per * 17;
            int accent = r.own() ? GOLD : MUTED;
            g.fill(
                    x,
                    y,
                    x + COLUMN - 2,
                    y + 16,
                    r.self()
                            ? 0xff594029
                            : r.own() ? 0xff42312a : i % 2 == 0 ? 0xff201c23 : 0xff352e31);
            if (r.own()) g.fill(x, y, x + 2, y + 16, GOLD);
            var pixels = BadgeBook.named(r.team());
            if (pixels != null) BadgeBook.draw(g, pixels, x + 4, y + 1, 14);
            else TeamArt.diamond(g, x + 10, y + 8, r.team().isEmpty() ? 0xff897873 : accent);
            g.text(
                    font,
                    fit(font, r.team().isEmpty() ? "Соло" : r.team(), 34),
                    x + 21,
                    y + 4,
                    accent,
                    false);
            var p = r.player();
            PlayerFaceExtractor.extractRenderState(g, p.getSkin(), x + 56, y + 2, 12);
            g.text(
                    font,
                    fit(font, p.getProfile().name(), 85),
                    x + 72,
                    y + 4,
                    p.getGameMode() == GameType.SPECTATOR ? 0xffb3a5a2 : TEXT,
                    false);
            String score = Integer.toString(r.score());
            g.text(font, score, x + 188 - font.width(score), y + 4, GOLD, false);
            int ms = p.getLatency(), bars = ms < 0 ? 0 : ms < 120 ? 3 : ms < 250 ? 2 : 1;
            for (int j = 0; j < 3; j++)
                g.fill(
                        x + 192 + j * 3,
                        y + 9 - j * 3,
                        x + 194 + j * 3,
                        y + 12,
                        j >= bars
                                ? 0xff665953
                                : bars == 3 ? 0xff9edb8a : bars == 2 ? GOLD : 0xffff8777);
        }
        pose.popMatrix();
        return true;
    }
}

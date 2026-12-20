package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;

import com.diskree.achievetodo.networking.s2c.EventCue;
import com.diskree.achievetodo.networking.s2c.EventCue.Phase;
import com.diskree.achievetodo.networking.s2c.EventCue.Place;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.resources.DefaultPlayerSkin;

record EventCeremony(EventCue cue, long began, boolean demo) {
    private static EventCeremony active;

    static void clear() {
        active = null;
    }

    static void show(EventCue cue) {
        active = new EventCeremony(cue, now(), false);
    }

    static int preview(boolean finish) {
        Trailer.stop();
        TogetherHud.stopDemo();
        var cue =
                finish
                        ? new EventCue(
                                Phase.FINISH,
                                0,
                                List.of(
                                        new Place(UUID.randomUUID(), "Foxes", false, 823),
                                        new Place(UUID.randomUUID(), "Owls", false, 781),
                                        new Place(UUID.randomUUID(), "Bears", false, 745)),
                                1,
                                823)
                        : new EventCue(Phase.COUNTDOWN, 5, List.of(), 0, 0);
        active = new EventCeremony(cue, now(), true);
        return 1;
    }

    static boolean draw(GuiGraphicsExtractor g, Minecraft mc, long time) {
        if (active == null) return false;
        long elapsed = time - active.began;
        if (!active.render(g, mc, elapsed)) {
            clear();
            return false;
        }
        return true;
    }

    private boolean render(GuiGraphicsExtractor g, Minecraft mc, long elapsed) {
        boolean finish = cue.phase() == Phase.FINISH;
        boolean countdown = cue.phase() == Phase.COUNTDOWN;
        int seconds = cue.seconds();
        if (demo && countdown) {
            seconds -= (int) (elapsed / 1000);
            countdown = seconds > 0;
            elapsed = countdown ? elapsed % 1000 : elapsed - 5000;
        }
        int duration = finish ? 10000 : countdown ? 1150 : 2600;
        if (elapsed >= duration) return false;
        int width = finish ? 300 : 164, height = finish ? 120 : 42;
        float zoom =
                Math.min(
                        1f,
                        Math.min((g.guiWidth() - 16f) / width, (g.guiHeight() - 100f) / height));
        if (zoom <= 0) return false;
        float slide = 1 - Math.min(1f, Math.min(elapsed, duration - elapsed) / 160f);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(
                Math.round((g.guiWidth() - width * zoom) / 2),
                Math.round((g.guiHeight() - height * zoom - 70) * .4f + slide * slide * 10));
        pose.scale(zoom, zoom);
        TeamArt.frame(g, 0, 0, width, height, 0xffac7745);
        if (finish) podium(g, mc, elapsed);
        else {
            TeamArt.diamond(g, 15, 20, GOLD);
            TeamArt.diamond(g, width - 16, 20, GOLD);
            g.centeredText(mc.font, countdown ? "До старта" : "ATD Together", width / 2, 8, MUTED);
            pose.translate(width / 2f, 20);
            pose.scale(1.5f, 1.5f);
            g.centeredText(mc.font, countdown ? Integer.toString(seconds) : "Старт!", 0, 0, GOLD);
        }
        pose.popMatrix();
        return true;
    }

    private void podium(GuiGraphicsExtractor g, Minecraft mc, long elapsed) {
        g.centeredText(mc.font, "Ивент завершён", 150, 8, GOLD);
        TeamArt.diamond(g, 90, 11, GOLD);
        TeamArt.diamond(g, 209, 11, GOLD);
        if (cue.podium().isEmpty()) g.centeredText(mc.font, "Нет результатов", 150, 54, MUTED);
        for (int i = 0; i < cue.podium().size(); i++) {
            var place = cue.podium().get(i);
            int x = i == 0 ? 150 : i == 1 ? 54 : 246;
            int y =
                    (i == 0 ? 22 : 30)
                            + Math.round(4 * (1 - Math.clamp((elapsed - i * 120) / 240f, 0f, 1f)));
            int color = i == 0 ? GOLD : i == 1 ? 0xffcad8df : 0xffdf9260;
            TeamArt.frame(g, x - 46, y, 92, 98 - y, color);
            if (i == 0) RankingScreen.crown(g, x - 8, y + 5);
            else g.centeredText(mc.font, (i + 1) + " место", x, y + 5, color);
            int size = i == 0 ? 28 : 20;
            int top = y + 16;
            if (place.solo()) {
                var connection = mc.getConnection();
                var info = connection == null ? null : connection.getPlayerInfo(place.id());
                PlayerFaceExtractor.extractRenderState(
                        g,
                        info == null ? DefaultPlayerSkin.get(place.id()) : info.getSkin(),
                        x - size / 2,
                        top,
                        size);
            } else {
                var badge =
                        demo
                                ? BadgeBook.sample(place.name(), place.points())
                                : BadgeBook.ranked(place.id());
                if (badge != null) BadgeBook.draw(g, badge, x - size / 2, top, size);
                else RankingScreen.trophy(g, x - 8, top + 2);
            }
            g.centeredText(mc.font, fit(mc.font, place.name(), 82), x, 72, TEXT);
            g.centeredText(mc.font, place.points() + " ◆", x, 84, color);
        }
        if (cue.rank() > 0)
            g.centeredText(
                    mc.font,
                    "Ваш результат · №" + cue.rank() + " · " + cue.score() + " ◆",
                    150,
                    104,
                    TEXT);
    }
}

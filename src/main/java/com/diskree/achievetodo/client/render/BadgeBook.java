package com.diskree.achievetodo.client.render;

import com.diskree.achievetodo.networking.s2c.TeamBadge;
import com.diskree.achievetodo.together.Crest;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class BadgeBook {
    private BadgeBook() {}

    private record Badge(String name, int tier, int[] pixels) {}

    private static final Map<UUID, Badge> byId = new HashMap<>();
    private static final Map<String, Badge> byName = new HashMap<>();
    private static final Map<String, int[]> samples = new HashMap<>();

    static void update(TeamBadge data) {
        var old = byId.remove(data.id());
        if (old != null) byName.remove(old.name(), old);
        if (data.name().isEmpty()) return;
        var crest = Crest.decode(data.design());
        if (crest == null || data.tier() < 0 || data.tier() >= HeraldryArt.METALS.length) return;
        var badge = new Badge(data.name(), data.tier(), pixels(crest, data.tier()));
        byId.put(data.id(), badge);
        byName.put(data.name(), badge);
    }

    static int[] pixels(Crest c, int tier) {
        return HeraldryArt.crest(
                new int[] {c.shape(), c.pattern(), c.symbol()},
                new int[] {c.fieldColor(), c.patternColor(), c.symbolColor()},
                tier);
    }

    static void clear() {
        byId.clear();
        byName.clear();
    }

    static boolean seraph(UUID team) {
        var badge = byId.get(team);
        return badge != null && badge.tier() == Crest.SERAPH;
    }

    static int[] named(String name) {
        var b = byName.get(name);
        return b == null ? null : b.pixels();
    }

    static int[] ranked(UUID id) {
        var b = byId.get(id);
        return b == null ? null : b.pixels();
    }

    static int[] sample(String name, int points) {
        int tier = Crest.tierFor(points);
        return samples.computeIfAbsent(
                name + "/" + tier,
                key -> {
                    int hash = name.hashCode() & Integer.MAX_VALUE;
                    int symbol =
                            switch (name) {
                                case "Foxes" -> 0;
                                case "Owls" -> 12;
                                case "Bears" -> 13;
                                case "Atlas" -> 45;
                                default -> hash % Crest.SYMBOLS;
                            };
                    return pixels(
                            new Crest(
                                    hash % 6,
                                    1 + hash % 5,
                                    symbol,
                                    11 + hash % 5,
                                    9,
                                    name.equals("Foxes") ? 1 : 4),
                            tier);
                });
    }

    static void draw(GuiGraphicsExtractor g, int[] pixels, int x, int y, int size) {
        if (pixels == null) return;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(size / 20f, size / 20f);
        HeraldryArt.draw(g, pixels, 0, 0, 1);
        pose.popMatrix();
    }
}

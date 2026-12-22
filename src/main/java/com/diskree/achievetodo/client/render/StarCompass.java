package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.TogetherHud.*;
import static java.lang.Math.*;

import com.diskree.achievetodo.networking.s2c.StarGuide;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.world.level.Level;

final class StarCompass {
    private static StarGuide guide;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(
                StarGuide.ID,
                (msg, ctx) -> ctx.client().execute(() -> guide = msg.seconds() > 0 ? msg : null));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> guide = null);
    }

    static boolean active() {
        if (guide == null) return false;
        var p = Minecraft.getInstance().player;
        return p != null
                && p.level().dimension() == Level.OVERWORLD
                && !p.isSpectator()
                && p.isAlive();
    }

    static double angle(int sector, float yaw) {
        return sector * TAU / 32 - toRadians(yaw) - PI / 2;
    }

    static void draw(GuiGraphicsExtractor g, Font font, int y) {
        var msg = guide;
        if (msg == null) return;
        double a = angle(msg.sector(), Minecraft.getInstance().player.getYRot());
        double pulse = .5 + .5 * sin(now() * (msg.band() == 3 ? .012 : .006));
        int color =
                switch (msg.band()) {
                    case 0 -> 0xffc7ac87;
                    case 1 -> GOLD;
                    case 2 -> 0xffffb047 + (int) (pulse * 66) * 256 + (int) (pulse * 90);
                    default -> 0xfffff2b7;
                };
        g.fill(5, y - 2, 145, y - 1, 0xff58483c);
        // A fixed star with a moving gold point. Straight ahead is twelve o'clock.
        int cx = 13, cy = y + 6;
        for (int i = 0; i < 16; i++) {
            double ray = i * TAU / 16;
            int x = cx + (int) round(6 * cos(ray)), h = cy + (int) round(6 * sin(ray));
            g.fill(x, h, x + 1, h + 1, 0xff73604d);
        }
        g.fill(cx - 3, cy, cx + 4, cy + 1, color);
        g.fill(cx, cy - 3, cx + 1, cy + 4, color);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, msg.band() == 3 ? TEXT : color);
        if (msg.band() == 3 && pulse > .5)
            for (int dx : new int[] {-2, 2})
                for (int dy : new int[] {-2, 2})
                    g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, GOLD);
        g.pose().pushMatrix();
        g.pose().translate(cx + .5f, cy + .5f);
        g.pose().rotate((float) a);
        g.fill(-2, -6, 2, -4, GOLD);
        g.fill(-1, -8, 1, -5, TEXT);
        g.pose().popMatrix();
        String timer = clock(msg.seconds());
        int edge = 144 - font.width(timer);
        g.text(font, fit(font, "Путеводная звезда", edge - 26), 23, y + 2, color, false);
        g.text(font, timer, edge, y + 2, TEXT, false);
    }
}

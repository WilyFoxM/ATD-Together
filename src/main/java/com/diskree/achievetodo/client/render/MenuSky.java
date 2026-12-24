package com.diskree.achievetodo.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/** Shared Overworld lighting, including when a menu is opened in another dimension. */
record MenuSky(float light) {
    static MenuSky current() {
        var world = Minecraft.getInstance().level;
        if (world == null) return new MenuSky(0);
        int tick = Math.floorMod(world.getOverworldClockTime(), 24000);
        int fromNoon = Math.min(Math.abs(tick - 6000), 30000 - tick);
        float t = Math.clamp((7000 - fromNoon) / 2000f, 0f, 1f);
        return new MenuSky(t * t * (3 - 2 * t));
    }

    int color(int night, int dusk, int day) {
        return light < .5f
                ? ARGB.srgbLerp(light * 2, night, dusk)
                : ARGB.srgbLerp(light * 2 - 1, dusk, day);
    }

    int stars(int rgb) {
        return Math.round(255 * (1 - light)) << 24 | (rgb & 0xffffff);
    }

    void cloud(GuiGraphicsExtractor g, int x, int y) {
        if (light == 0) return;
        int tint = color(0x00ffcaac, 0xcaffc291, 0xffeffbff);
        g.fill(x, y, x + 23, y + 2, tint);
        g.fill(x + 4, y - 2, x + 18, y, tint);
        g.fill(x + 8, y - 4, x + 14, y - 2, tint);
    }

    // Keep the landscape bright between the labels, with shaded margins behind the text.
    void shade(GuiGraphicsExtractor g, int width, int left, int right, int bottom) {
        if (light == 0) return;
        for (int i = 0; i < 12; i++) {
            int ink = Math.round(198 * light * (12 - i) / 12) << 24 | 0x121628;
            g.fill(i == 0 ? 2 : left + 3 * i, 2, left + 3 * i + 3, bottom, ink);
            if (right < width)
                g.fill(right - 3 * i - 3, 2, i == 0 ? width - 2 : right - 3 * i, bottom, ink);
        }
    }
}

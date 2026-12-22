package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.ShrineGeometry.*;
import static java.lang.Math.*;

import net.minecraft.world.phys.Vec3;

/** Wind gathers at the chest, traces both wing edges, then sheds feathers on the downstroke. */
record EagleAwakening(ShrineGeometry g) {
    private static final int SKY = 0x54dcff, ICE = 0xd4fcff;

    void draw(boolean legacy) {
        double t = g.t(), height = legacy ? 8.82 : 10.8, depth = legacy ? -2.55 : -3.65;
        double flash = g.span(26, 33) * (1 - g.span(33, 50));
        double light = g.span(21, 33) * (1 - g.span(148, 198));
        double gather = g.span(0, 12) * (1 - g.span(32, 55));
        if (gather > 0)
            for (int i = 0; i < 8; i++) {
                Vec3 last = null;
                for (int j = 0; j <= 18; j++) {
                    double u = ease((t - j * .75 - i % 3 * 3) / 34.);
                    var p =
                            polar(10 * (1 - u) + .7, .45 + u * height, i * TAU / 8 + u * 3.2)
                                    .add(0, 0, depth * u);
                    if (last != null) g.stroke(last, p, .09, tint(SKY, gather * (1 - j / 19.)));
                    else g.star(p, .27, ICE, gather);
                    last = p;
                }
            }
        for (int side = -1; side <= 1; side += 2) {
            var eye = new Vec3(side * (legacy ? 1.35 : 1.24), height, depth);
            if (light > 0) {
                g.star(eye, .78 + flash * .83, ICE, light);
                g.eyeFlare(eye, SKY, light * .55, flash * .65);
            }
            if (t > 31 && t < 138) wing(side, height, depth);
        }
        double wave = g.span(80, 134);
        if (wave > 0 && wave < 1) {
            g.ring(1 + wave * 23, .68, .18, SKY, 1 - wave);
            g.ring(1 + wave * 21, .74, .06, ICE, 1 - wave);
        }
        if (t < 80) return;
        for (int i = 0; i < 54; i++) {
            double u = (t - 80 - i % 13 * 1.6) / (72 + i % 7 * 4);
            if (u <= 0 || u >= 1) continue;
            double a = i * 2.4 + u * 1.4;
            var p =
                    polar(
                                    3 + i % 9 + u * 7,
                                    (1 - u) * (8 + i % 11) + .7 + sin(a + t * .12) * .38,
                                    a)
                            .add(0, 0, depth);
            var axis = polar(.35, -.48, a + u * 6);
            var w = axis.cross(g.eye().subtract(p)).normalize().scale(.12);
            double f = sin(u * PI);
            g.quad(p.add(axis), p.add(w), p.subtract(axis), p.subtract(w), tint(ICE, f));
            g.stroke(p.add(axis), p.subtract(axis.scale(1.3)), .036, tint(SKY, f));
        }
    }

    private void wing(int side, double height, double depth) {
        double t = g.t();
        double down = g.span(77, 98), lift = g.span(98, 135);
        double opacity = g.span(31, 53) * (1 - g.span(103, 138));
        var root = new Vec3(side * 2.1, height - 3, depth - 1);
        for (int i = 0; i < 14; i++) {
            double v = i / 13., open = ease((t - 31 - v * 19) / 27.);
            if (open <= 0) continue;
            double beat = ease((t - 77 - 7 * v) / 17.) - .42 * lift;
            double a = .65 + v * .74 - open * (.93 - .29 * v) - beat * .68;
            var shoulder =
                    root.add(side * (2 + v * 5) * open, 3 + v * 6 - down * 3, -v * 3 + down * 3);
            double length = (4 + v * 10) * open;
            var tip = shoulder.add(side * length * cos(a), length * sin(a), open * (2 + v * 3));
            var bend = shoulder.lerp(tip, .54).add(0, 1.4 + v * 1.5, -1.6);
            Vec3 last = shoulder;
            for (int j = 1; j <= 16; j++) {
                double u = j / 16.;
                var point = shoulder.lerp(bend, u).lerp(bend.lerp(tip, u), u);
                double width = .025 + .13 * sin(PI * u);
                g.glow(last, point, width, SKY, opacity * open * .83);
                var edge = new Vec3(0, -width * 4, width * 1.8);
                g.quad(
                        last,
                        point,
                        point.add(edge),
                        last.add(edge),
                        tint(SKY, .26 * opacity * open));
                last = point;
            }
            g.star(tip, .24 + .19 * v, ICE, opacity * open);
        }
    }
}

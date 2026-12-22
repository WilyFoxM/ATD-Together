package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.networking.s2c.ShrineCue.REPAIR;
import static java.lang.Math.*;

import com.diskree.achievetodo.networking.s2c.AngelCue;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;

/** Local coordinates in blocks, origin at the centre of the altar or fracture. */
record ShrineGeometry(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, double t) {
    private static final int GOLD = 0xffac35, WHITE = 0xfff6cf, RED = 0xf71f4a, DARK = 0x480d36;
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final String[] HEART = {
        "..gg...gg..",
        ".grrgggrrg.",
        "grwwrrrrrrg",
        "grwrrrrrrrg",
        "grrrrrrrrdg",
        ".grrrrrrdg.",
        "..grrrrdg..",
        "...grrdg...",
        "....gdg....",
        ".....g....."
    };

    static double ease(double u) {
        u = clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    double span(double start, double end) {
        return ease((t - start) / (end - start));
    }

    static int tint(int rgb, double opacity) {
        return ((int) (clamp(opacity, 0, 1) * 255) << 24) | rgb;
    }

    static Vec3 polar(double r, double y, double a) {
        return new Vec3(r * cos(a), y, r * sin(a));
    }

    private void vertex(Vec3 p, int color) {
        out.addVertex(pose, (float) p.x, (float) p.y, (float) p.z).setColor(color);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        if ((color >>> 24) == 0) return;
        vertex(a, color);
        vertex(b, color);
        vertex(c, color);
        vertex(d, color);
    }

    void stroke(Vec3 a, Vec3 b, double w, int color) {
        Vec3 n = b.subtract(a).cross(eye.subtract(a)).normalize().scale(w / 2);
        quad(a.add(n), a.subtract(n), b.subtract(n), b.add(n), color);
    }

    void glow(Vec3 a, Vec3 b, double w, int rgb, double f) {
        stroke(a, b, w * 3.8, tint(rgb, .14 * f));
        stroke(a, b, w * 1.65, tint(rgb, .58 * f));
        stroke(a, b, w, tint(WHITE, f));
    }

    void ring(double r, double y, double width, int rgb, double f) {
        if (f <= 0 || r <= 0) return;
        int n = 64;
        Vec3 a = polar(r, y, 0), b = polar(r + width, y, 0);
        for (int i = 1; i <= n; i++) {
            double angle = i * TAU / n;
            var c = polar(r, y, angle);
            var d = polar(r + width, y, angle);
            quad(a, b, d, c, tint(rgb, f));
            a = c;
            b = d;
        }
    }

    void seal(double r, double y, double turn, int color, double f) {
        if (f <= 0) return;
        ring(r * .75, y, .025, WHITE, f);
        ring(r * .97, y, .095, color, .48 * f);
        ring(r, y, .032, WHITE, f);
        for (int i = 0; i < 24; i++) {
            double a = turn + i * TAU / 24;
            var p = polar(r * .79, y, a);
            var q = polar(r * (i % 3 == 0 ? 1.13 : .94), y, a);
            var l = polar(r * .88, y, a - .048);
            var h = polar(r * .88, y, a + .048);
            quad(p, l, q, h, tint(i % 3 == 0 ? WHITE : color, f));
            if (i % 3 == 0) {
                var v = polar(r * .75, y, a);
                stroke(v, polar(r * .75, y, a + PI / 2), .034, tint(color, f));
            }
        }
    }

    void star(Vec3 p, double size, int color, double f) {
        Vec3 side = UP.cross(eye.subtract(p)).normalize().scale(size);
        Vec3 high = eye.subtract(p).normalize().cross(side);
        quad(
                p.add(side.scale(.24)),
                p.add(high),
                p.subtract(side.scale(.24)),
                p.subtract(high),
                tint(color, f));
        quad(
                p.add(side),
                p.add(high.scale(.2)),
                p.subtract(side),
                p.subtract(high.scale(.2)),
                tint(WHITE, f));
    }

    void draw(boolean wrath) {
        if (wrath) fracture();
        else ritual();
    }

    private void ritual() {
        double f = span(0, 23) * (1 - span(177, 208));
        double r = 3.45 * (.1 + .9 * span(0, 36)) * (1 - .65 * span(152, 182));
        seal(r, -.43, t * .009, GOLD, f);
        seal(r * .58, .56 + .22 * span(35, 90), -t * .018, GOLD, f * .85);
        // Light spirals converge into the suspended heart.
        double y = .63 + span(37, 114) * 2.12 + sin(t * .102) * .105 + .88 * span(150, 185);
        double flow = span(18, 55) * (1 - span(162, 185));
        if (flow > 0)
            for (int i = 0; i < 6; i++) {
                Vec3 last = null;
                for (int k = 0; k <= 32; k++) {
                    double u = k / 32., a = i * TAU / 6 + t * .04 + u * 2.35;
                    Vec3 p = polar(r * (1 - u * u), .58 + (y - .58) * u, a);
                    if (last != null)
                        stroke(
                                last,
                                p,
                                .045,
                                tint(
                                        i % 2 == 0 ? GOLD : WHITE,
                                        flow * (.35 + .32 * sin(u * 12 - t * .22))));
                    if ((k + 32 - (int) (t * .64) % 32) % 32 == 0) star(p, .16, GOLD, flow);
                    last = p;
                }
            }
        double open = span(98, 145) * (1 - span(180, 204));
        Vec3 center = new Vec3(0, y, 0);
        Vec3 side = UP.cross(eye).normalize();
        if (side.lengthSqr() < .1) side = new Vec3(1, 0, 0);
        if (open > 0) wings(center, side, open);
        double pulse = pow(max(0, cos((t - 85) * TAU / 25)), 6);
        double scale = span(34, 76) * (1 - span(178, 190)) * (1 + .1 * pulse);
        if (scale > 0) heart(center, side, scale);
        double beam = span(174, 184) * (1 - span(199, 226));
        if (beam > 0) {
            var base = new Vec3(0, .52, 0);
            var tip = new Vec3(0, 143 * span(177, 189) + 1, 0);
            glow(base, tip, .45 * beam, GOLD, beam);
            for (int i = 0; i < 12; i++) {
                double a = i * TAU / 12 + t * .03;
                stroke(
                        base.add(polar(.47, 0, a)),
                        tip.add(polar(1.7, 0, a)),
                        .076,
                        tint(WHITE, .65 * beam));
            }
        }
        if (t >= 182) {
            double u = span(182, 222);
            ring(.6 + u * 15, .63, .24, GOLD, 1 - u);
            ring(.5 + u * 14, .71, .075, WHITE, 1 - u);
            for (int i = 0; i < 56; i++) {
                double a = i * 2.4;
                Vec3 end = polar((3 + i % 11) * u, y + u * (i % 17 - 4), a);
                glow(end.lerp(center, .26 * (1 - u)), end, .048, GOLD, 1 - u);
            }
        }
        for (int i = 0; i < 96; i++) {
            double u = (i * .618 + t * .006) % 1;
            double after = span(180, 219);
            star(
                    polar((1 + i % 9 * .43) * (1 + after), .1 + u * 8, i * 2.4 + .55 * u),
                    .05 + .105 * pow(sin(i + t * .09), 4),
                    GOLD,
                    sin(PI * u) * span(0, 40) * (1 - span(209, 240)));
        }
    }

    private void wings(Vec3 c, Vec3 side, double open) {
        var back = UP.cross(side);
        for (int sign : new int[] {-1, 1}) {
            for (int i = 0; i < 15; i++) {
                double u = i / 14.;
                Vec3 axis = side.scale(sign);
                var root =
                        c.add(axis.scale(.38 + u * .44))
                                .add(back.scale(.32))
                                .add(0, .12 - u * .42, 0);
                var joint =
                        c.add(axis.scale((2.9 - 1.6 * u) * open))
                                .add(back.scale(.55))
                                .add(0, (1.9 - 2.25 * u) * open, 0);
                var tip =
                        c.add(axis.scale((5.1 - 3.85 * u) * open))
                                .add(back.scale(1.15 - u * .6))
                                .add(0, (3.25 - 5.22 * u + .2 * sin(t * .097 + u * 3)) * open, 0);
                var down = new Vec3(0, -.225 * open, 0);
                quad(root, joint, joint.add(down), root.add(down), tint(GOLD, .58 * open));
                quad(
                        joint,
                        tip,
                        joint.lerp(tip, .43).add(down),
                        joint.add(down),
                        tint(WHITE, .86 * open));
                stroke(joint, tip, .034, tint(GOLD, open));
                star(tip, .12, WHITE, open);
            }
        }
        ring(1.03 * open, c.y + 1.23, .07, GOLD, open);
        ring(.94 * open, c.y + 1.23, .022, WHITE, open);
    }

    private void heart(Vec3 c, Vec3 side, double scale) {
        double s = .133 * scale;
        Vec3 dx = side.scale(s), dy = UP.scale(s);
        for (int row = 0; row < HEART.length; row++)
            for (int x = 0; x < 11; x++) {
                char pixel = HEART[row].charAt(x);
                if (pixel == '.') continue;
                int rgb =
                        switch (pixel) {
                            case 'g' -> GOLD;
                            case 'w' -> WHITE;
                            case 'd' -> 0xb50c47;
                            default -> row < 4 ? 0xff5264 : 0xf6214b;
                        };
                var p = c.add(dx.scale(x - 5.5)).add(dy.scale(4 - row));
                quad(p, p.add(dx), p.add(dx).add(dy), p.add(dy), tint(rgb, 1));
            }
    }

    private void fracture() {
        double f = 1 - span(56, REPAIR);
        double spread = span(0, 14) * f;
        seal(2.4 * span(0, 16) * f, .04, -t * .032, RED, span(0, 8) * f);
        if (t < 58) {
            for (int i = 0; i < 7; i++) {
                double a = i * TAU / 7;
                var last = Vec3.ZERO;
                for (int k = 1; k <= 12; k++) {
                    double jitter = sin(k * 79 + i * 5 + floor(t / 4) * 9);
                    var next =
                            polar(
                                    (k * .28 + jitter * .33) * spread,
                                    k * .18 + jitter * .5,
                                    a + .15 * jitter);
                    glow(last, next, .039, RED, f * .85);
                    last = next;
                }
            }
        }
        if (t < 23) {
            var last = Vec3.ZERO;
            for (int i = 1; i <= 38; i++) {
                double a = sin(i * 33 + floor(t / 5) * 17) * PI;
                var p = polar(min(i * .27, 2.4), i * 1.65, a);
                glow(last, p, .14, RED, 1 - span(8, 23));
                last = p;
            }
        }
        if (t < REPAIR) {
            // Each fragment returns to its own cell in the original 3x3x3 lattice.
            for (int i = 0; i < 27; i++) {
                Vec3 cell = new Vec3(i % 3 - 1, i / 9 - 1, (i / 3) % 3 - 1).scale(1. / 3);
                double a = i * 2.4 + span(0, REPAIR) * TAU;
                var p =
                        cell.add(
                                polar(
                                        (.95 + (i % 7) * .26) * spread,
                                        spread
                                                * (.7
                                                        + sin(i * 7.2) * 1.46
                                                        + sin(t * .15 + i) * .25),
                                        a));
                double b = spread * (i + t * .09);
                var x = polar(.164, 0, b);
                var z = polar(.164, 0, b + PI / 2);
                var y = UP.scale(.164);
                int edge = tint(i % 3 == 0 ? RED : DARK, spread);
                for (int j = 0; j < 4; j++) {
                    var q = p.add(x).add(z);
                    var v = p.add(z).subtract(x);
                    quad(
                            q.add(y),
                            v.add(y),
                            v.subtract(y),
                            q.subtract(y),
                            tint(j % 2 == 0 ? 0xd4adac : 0x9c707d, .94));
                    stroke(q.add(y), v.add(y), .03, edge);
                    var tmp = x;
                    x = z;
                    z = tmp.reverse();
                }
                for (int sign : new int[] {-1, 1}) {
                    var top = p.add(y.scale(sign));
                    quad(
                            top.add(x).add(z),
                            top.add(x).subtract(z),
                            top.subtract(x).subtract(z),
                            top.subtract(x).add(z),
                            tint(sign == 1 ? WHITE : 0x986878, 1));
                }
            }
        }
        for (int i = 0; i < 62; i++) {
            double u = (i * .618 + t * .014) % 1;
            star(
                    polar((.35 + u * 2.8) * f, u * 4 * f, i * 2.4 - t * .04),
                    .13,
                    RED,
                    sin(PI * u) * f);
        }
        if (t >= REPAIR - 4) {
            double u = span(REPAIR - 4, 100);
            ring(.6 + u * 3, .51, .08, GOLD, 1 - u);
            for (int i = 0; i < 32; i++)
                star(
                        polar(.62 + 3 * u, .6 + u * (i % 7 - 2), i * 2.4),
                        .21 * (1 - u),
                        WHITE,
                        1 - u);
        }
    }

    // V74 coordinates relative to the altar, facing local +Z.
    void angel(double opacity, double wrath, double ritual) {
        if (t < 60)
            for (int i = 0; i < 52; i++) {
                double u = (i * .618 + t * .031) % 1;
                star(
                        polar(1 + (i % 9) * .74, u * 10, i * 2.4 + t * .024),
                        .08 + u * .14,
                        GOLD,
                        sin(PI * u) * span(0, 16) * (1 - span(31, 60)));
            }
        double anger = wrath < 0 ? 0 : ease((AngelCue.BREAK - wrath) / 100);
        double blessing = ritual < 0 ? 0 : ease(ritual / 18) * ease((240 - ritual) / 36);
        double flash = span(27, 31) * (1 - span(31, 57));
        double on = opacity * max(span(28, 36), max(anger, blessing));
        int color = anger > 0 ? RED : blessing > 0 ? WHITE : GOLD;
        if (on > 0) {
            for (int sign : new int[] {-1, 1}) {
                Vec3 p = new Vec3(2.5 * sign, 99, -16.45);
                if (eye.z > -19) eyeFlare(p, color, on, flash + blessing * .55);
            }
        }
        if (t >= 30 && t < 68) {
            double u = (t - 30) / 38;
            for (int i = 0; i < 96; i++) {
                double a = i * TAU / 96;
                var origin = new Vec3(0, 99, -20);
                var p = origin.add(polar(40 * (1 - pow(1 - u, 3)), 0, a));
                var q = origin.add(polar(40 * (1 - pow(1 - u, 3)), 0, a + TAU / 96));
                glow(p, q, .42, GOLD, 1 - u * u);
            }
        }
        double birth = max(span(59, 119), max(anger, blessing));
        if (birth > 0) {
            double rupture = wrath < 0 ? 0 : (1 - pow(1 - clamp(wrath / 21, 0, 1), 3)) * anger;
            double spin = t * .0025 + (ritual < 0 ? 0 : TAU * ease(ritual / 240));
            halo(birth, spin, opacity, color, rupture, wrath);
        }
        if (t >= 105 && t < 212) wingLight();
        if (t > 120) {
            int count = t < 260 ? 68 : 12;
            for (int i = 0; i < count; i++) {
                double u = (i * .618 + (t - 120) / 262) % 1;
                double f =
                        opacity * span(120, 169) * sin(PI * u) * (i < 12 ? 1 : 1 - span(187, 260));
                double a = t * .053 + i * 2.4;
                Vec3 root =
                        new Vec3(
                                (i % 2 == 0 ? 1 : -1) * (3 + i % 41) + sin(a) * 2,
                                109 - u * 109,
                                -14 + cos(a * .45) * 4);
                Vec3 tip = root.add(.73 * cos(a), -1.42, .65 * sin(a));
                var barb = new Vec3(.22 * sin(a), .12, -.22 * cos(a));
                quad(
                        root,
                        root.lerp(tip, .37).add(barb),
                        tip,
                        root.lerp(tip, .54).subtract(barb),
                        tint(WHITE, f));
                stroke(root, tip, .074, tint(GOLD, f));
            }
        }
    }

    void eyeFlare(Vec3 p, int rgb, double f, double power) {
        var toward = eye.subtract(p).normalize();
        var right = UP.cross(toward).normalize();
        var high = toward.cross(right);
        double beat = 1 + .1 * sin(t * .075) + power * .6;
        for (int layer = 5; layer >= 0; layer--) {
            var x = right.scale((1.1 + layer * .52) * beat);
            var y = high.scale((.47 + layer * .42) * beat);
            for (int i = 0; i < 12; i++) {
                double a = i * TAU / 12, b = a + TAU / 12;
                quad(
                        p,
                        p.add(x.scale(cos(a))).add(y.scale(sin(a))),
                        p.add(x.scale(cos(b))).add(y.scale(sin(b))),
                        p,
                        tint(layer == 0 ? WHITE : rgb, f * (layer == 0 ? 1 : .5 / layer)));
            }
        }
        for (int sign : new int[] {-1, 1}) {
            var end = p.add(right.scale(sign * (5.2 + power * 7)));
            quad(p.add(high.scale(.16)), end, p.subtract(high.scale(.16)), p, tint(rgb, .92 * f));
        }
        glow(p.subtract(right.scale(1.35)), p.add(right.scale(1.35)), .34, rgb, f);
    }

    private void halo(
            double birth, double spin, double f, int color, double rupture, double wrath) {
        // Each segment travels along its own arc and returns to the rotating ring.
        for (int i = 0; i < 24; i++) {
            double u = ease((birth * 1.35 - (i % 6) * .07));
            if (u <= 0) continue;
            double a = spin + i * TAU / 24;
            double scatter = rupture * (3 + 2 * sin(17 * i));
            double r = 16 + scatter;
            double y =
                    123 + 5 * (1 - u) + rupture * (sin(i * 31) * 4 - 3 + sin(t * .042 + i) * .75);
            double tilt = rupture * (sin(i * 7) + .3 * cos(t * .02));
            Vec3 base = new Vec3(0, y, -22);
            double strength = u * f;
            for (int k = 0; k < 4; k++) {
                double x = (k - 2) * .064 * u;
                double b = x + .064 * u;
                Vec3 p = base.add(polar(r, x * tilt * 24, a + x));
                Vec3 q = base.add(polar(r, b * tilt * 24, a + b));
                glow(p, q, .31, color, strength);
                stroke(
                        p.add(polar(-1.85, 0, a + x)),
                        q.add(polar(-1.85, 0, a + b)),
                        .16,
                        tint(color, strength));
            }
            Vec3 jewel = base.add(polar(r - 1, 0, a));
            var h = polar(i % 3 == 0 ? 1.52 : .73, 0, a);
            var w = polar(.48, tilt * .62, a + PI / 2);
            quad(
                    jewel.add(h),
                    jewel.add(w),
                    jewel.subtract(h),
                    jewel.subtract(w),
                    tint(i % 3 == 0 ? WHITE : color, strength));
            if (i % 3 == 0) star(jewel.add(h), .88, color, strength);
            if (wrath >= 0 && wrath < 55) {
                double v = wrath / 55;
                var shard = base.add(polar(r + v * (6 + i % 11), -v * v * 24, a + .04));
                star(shard, 1.1 * (1 - v), RED, 1 - v);
                stroke(shard, shard.add(0, 2 * v, 0), .14, tint(RED, 1 - v));
            }
        }
    }

    private void wingLight() {
        for (int sign : new int[] {-1, 1})
            for (int plume = 0; plume < 8; plume++) {
                double progress = (t - 105 - plume * 3) / 56;
                var root = new Vec3(sign * 7, 84, -14);
                var joint = new Vec3(sign * 26, 106 - plume * 2, -23);
                var tip =
                        new Vec3(sign * (39 + plume * 1.86), 129 - plume * 3.4, -32 - plume * 1.25);
                Vec3 last = root;
                for (int k = 1; k <= 32; k++) {
                    double u = k / 32.;
                    var p = root.lerp(joint, u).lerp(joint.lerp(tip, u), u);
                    double intensity = ease((progress - u) * 12) * ease((u - progress + .52) * 2);
                    if (intensity > 0) glow(last, p, .23, GOLD, intensity);
                    last = p;
                }
            }
    }

    void gust() {
        int ice = 0x65eaff;
        double burst = span(0, 12);
        star(Vec3.ZERO, 2.4, ice, 1 - burst);
        ring(.62 + 3.7 * burst, 0, .12, WHITE, 1 - burst);
        ring(.61 + 3.1 * burst, .15, .06, ice, 1 - burst);
        // Curling slipstreams peel away from the impact, each tipped with a split feather.
        for (int i = 0; i < 12; i++) {
            double u = span(i % 4, 36 + i % 4 * 2);
            double alpha = span(0, 4) * (1 - span(16 + i % 4, 42));
            double phase = i * TAU / 12;
            Vec3 last = null;
            for (int j = 0; j <= 12; j++) {
                double v = Math.max(0, u - (12 - j) * .021);
                double angle = phase + v * 5.2;
                double radius = .56 + (1.6 + i % 3 * .45) * sin(v * PI * .72);
                Vec3 point = polar(radius, (v * 3.7 - .85) * (.62 + i % 4 * .19), angle);
                if (last != null) glow(last, point, .036, ice, alpha * j / 12);
                if (j == 12) {
                    Vec3 axis = point.subtract(last).normalize();
                    Vec3 side = polar(.085, 0, angle);
                    Vec3 tip = point.add(axis.scale(.38));
                    Vec3 root = point.subtract(axis.scale(.16));
                    quad(root, point.add(side), tip, point, tint(WHITE, alpha));
                    quad(root, point, tip, point.subtract(side), tint(ice, alpha));
                }
                last = point;
            }
        }
    }

    void wind(double bearing, boolean legacy) {
        int ice = 0x65eaff;
        double strength = span(0, 20) * (1 - span(167, 200));
        double spiral = span(0, 12) * (1 - span(44, 79));
        if (spiral > 0)
            for (int i = 0; i < 5; i++) {
                Vec3 last = null;
                for (int j = 0; j <= 32; j++) {
                    double u = j / 32.;
                    double y = .53 + (legacy ? 8.65 : 10.47) * u * span(0, 38);
                    var p =
                            polar(
                                            (.54 + sin(u * PI) * 1.25) * (1 - u * .48),
                                            y,
                                            t * .105 + u * 5 + i * TAU / 5)
                                    .add(0, 0, -u * u * (legacy ? 3.1 : 3.8));
                    if (last != null) stroke(last, p, .045, tint(ice, spiral * (1 - u * .5)));
                    last = p;
                }
                star(last, .25, ice, spiral);
            }
        double on = span(28, 38) * (1 - span(164, 198));
        if (on > 0)
            for (int sign : new int[] {-1, 1}) {
                var eyePos =
                        legacy
                                ? new Vec3(sign * 1.35, 8.82, -2.55)
                                : new Vec3(sign * 1.24, 10.8, -3.65);
                star(eyePos, .85, ice, on);
                glow(eyePos.add(-.39, 0, 0), eyePos.add(.39, 0, 0), .23, ice, on);
                if (t < 108)
                    for (int feather = 0; feather < 5; feather++) {
                        double step = (t - 30 - feather * 3) / 34.;
                        var a =
                                legacy
                                        ? new Vec3(sign * 1.5, 6.1, -3.3)
                                        : new Vec3(sign * 3, 7, -6);
                        var b =
                                legacy
                                        ? new Vec3(sign * 8.6, 6, -13)
                                        : new Vec3(sign * 8.6, 13, -12);
                        var c =
                                new Vec3(
                                        sign * (2 + feather * (legacy ? .84 : 1)),
                                        legacy ? 19 - feather * .7 : 21.4 - feather * .8,
                                        legacy ? -1 - feather * 2 : -5 - feather * 1.25);
                        Vec3 last = a;
                        for (int k = 1; k <= 32; k++) {
                            double u = k / 32.;
                            var p = a.lerp(b, u).lerp(b.lerp(c, u), u);
                            double f = ease((step - u) * 14) * ease((u - step + .56) * 2);
                            if (f > 0) glow(last, p, .105, ice, f);
                            last = p;
                        }
                    }
            }
        ring(1.72, .56, .05, ice, strength);
        ring(1.87, .56, .022, WHITE, strength);
        for (int i = 0; i < 38; i++) {
            double u = (i * .618 + t * .008) % 1;
            var p = polar(1 + i % 6, 16 * (1 - u), t * .025 + i * 2.4).add(0, 0, -4);
            var v = polar(.21, -.35, t * .085 + i);
            var w = polar(.074, 0, t * .085 + i + PI / 2);
            quad(
                    p.add(v),
                    p.add(w),
                    p.subtract(v),
                    p.subtract(w),
                    tint(WHITE, strength * sin(u * PI)));
        }
        if (!Double.isFinite(bearing) || t < 64) return;
        var axis = polar(1, 0, bearing);
        var side = polar(1, 0, bearing + PI / 2);
        double show = span(64, 84) * (1 - span(173, 200));
        for (int i = 0; i < 3; i++) {
            Vec3 last = null;
            for (int j = 0; j <= 80; j++) {
                double u = j / 80.;
                var p =
                        axis.scale(46 * u)
                                .add(
                                        side.scale(
                                                sin(u * 12 - t * .095 + i * TAU / 3)
                                                        * (.17 + u * 1.8)))
                                .add(0, 1.3 + 24 * ease(u * 1.55) + u * 5, 0);
                double f = show * ease(((t - 64) / 54 - u) * 10) * (1 - u * .65);
                if (last != null && f > 0) {
                    stroke(last, p, .079, tint(ice, f));
                    if ((j + 80 + i * 9 - (int) (t * .85) % 80) % 16 == 0) star(p, .28, WHITE, f);
                }
                last = p;
            }
        }
        // Keep the heading readable even when the trail passes behind the statue.
        for (int i = 0; i < 3; i++) {
            double phase = (t * .019 + i / 3.) % 1;
            Vec3 tip = axis.scale(.85 + phase * 2.7).add(0, .84 + .33 * phase, 0);
            for (int sign : new int[] {-1, 1})
                glow(
                        tip,
                        tip.add(side.scale(sign * .49)).subtract(axis.scale(.64)),
                        .072,
                        ice,
                        show * sin(phase * PI));
        }
    }
}

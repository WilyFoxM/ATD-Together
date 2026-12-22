package com.diskree.achievetodo.client.render;

import static com.diskree.achievetodo.client.render.ShrineGeometry.*;
import static java.lang.Math.*;

import net.minecraft.world.phys.Vec3;

/** NaGaRaT's griffin, in post-relative coordinates. Local +Z faces the approach. */
record GriffinGeometry(ShrineGeometry g) {
    private static final int GOLD = 0xffb534, IVORY = 0xffefb5, INDIGO = 0x7962ff, LILAC = 0xc2a1ff;
    private static final Vec3 HUB = new Vec3(12, 63, -14);
    private static final Vec3 EAST = new Vec3(1, 0, 0),
            UP = new Vec3(0, .8, .6),
            NORMAL = EAST.cross(UP);
    private static final Vec3[] WING = {
        new Vec3(6, 30, 0), new Vec3(10, 36, 0), new Vec3(9, 43, 0), new Vec3(15, 48, 0),
        new Vec3(23, 51, 0), new Vec3(31, 54, 0), new Vec3(37, 58, 0), new Vec3(33, 47, 0),
        new Vec3(27, 39, 0), new Vec3(20, 34, 0), new Vec3(13, 31, 0), new Vec3(6, 30, 0)
    };

    private static final int CRIMSON = 0xff2038;

    void wrath(Vec3 hit, Vec3 feet, boolean statue) {
        double t = g.t();
        double strike = g.span(38, 40) * (1 - g.span(40, 55));
        if (statue) {
            double glare = g.span(0, 5) * (1 - g.span(82, 120));
            for (int sign : new int[] {-1, 1}) {
                var pos = new Vec3(sign * 4.12, 50.75, -5.35);
                g.eyeFlare(pos, CRIMSON, glare, .6 + strike);
            }
            // Sever the constellations along both wings, then scatter their stars.
            for (int side : new int[] {-1, 1}) {
                Vec3 last = null;
                for (int i = 0; i < WING.length; i++) {
                    double u = g.span(5 + i, 52 + i);
                    var point =
                            WING[i].add(
                                    sin(i * 12.3) * u * 9,
                                    -u * u * 24,
                                    -14 + side * (9.55 + u * 7));
                    if (last != null && u < .22) g.glow(last, point, .13, GOLD, 1 - u / .22);
                    if (u < 1) g.star(point, 1.3 * (1 - u), GOLD, 1 - u);
                    last = point;
                }
            }
            for (int i = 0; i < 48; i++) {
                double a = TAU * i / 48;
                double u = g.span(4 + i % 9, 64 + i % 15);
                var dir = radial(EAST, UP, a + u * sin(i * 1.7) * .4);
                var point =
                        HUB.add(dir.scale(18 + u * (8 + i % 9)))
                                .add(0, -u * u * 36, u * sin(i * 4.3) * 12);
                var edge = radial(EAST, UP, a + PI / 2 + u * (i % 9)).scale(1.15);
                if (u < 1) {
                    g.glow(
                            point.subtract(edge),
                            point.add(edge),
                            .13,
                            i % 3 == 0 ? CRIMSON : GOLD,
                            1 - u);
                    g.star(point, .83, IVORY, 1 - u);
                }
            }
        }
        // The real stone stays solid while its fragments reverse course.
        if (t < 41)
            for (int i = 0; i < 34; i++) {
                double u = sin(PI * g.span(0, 40));
                double a = 2.4 * i + u * 1.3;
                var p = hit.add(polar(u * (1 + i % 6 * .36), u * (i % 7 * .43 - .75), a));
                var side = polar(.09, 0, a + PI / 2);
                var high = new Vec3(0, .1 + i % 4 * .035, 0);
                g.quad(
                        p.subtract(side),
                        p.add(high),
                        p.add(side),
                        p.subtract(high),
                        tint(i % 4 == 0 ? GOLD : 0xab8594, .95));
                g.stroke(p, p.lerp(hit, .19), .04, tint(CRIMSON, u));
            }
        if (strike > 0) g.star(hit, 1.28, GOLD, strike);

        double call = g.span(3, 24);
        double fade = 1 - g.span(44, 78);
        var seal = feet.add(0, 3.8, 0);
        for (int i = 0; i < 3; i++) {
            double radius = (i == 0 ? 2.45 : i == 1 ? 1.87 : 1.55) * call;
            Vec3 last = null;
            for (int j = 0; j <= 64; j++) {
                double a = j * TAU / 64 + (i == 1 ? -.033 : .022) * t;
                var point = seal.add(polar(radius, 0, a));
                if (last != null)
                    g.stroke(
                            last, point, i == 0 ? .095 : .055, tint(i == 1 ? GOLD : CRIMSON, fade));
                if (j % 8 == 0 && i == 0) {
                    var tip = seal.add(polar(radius * 1.19, 0, a));
                    g.quad(
                            point,
                            seal.add(polar(radius * .91, 0, a - .065)),
                            tip,
                            seal.add(polar(radius * .91, 0, a + .065)),
                            tint(GOLD, fade));
                    g.glow(
                            point,
                            seal.add(polar(radius, 0, a + PI * .75)),
                            .046,
                            CRIMSON,
                            fade * call);
                }
                last = point;
            }
        }
        if (t >= 26 && t < 73) {
            double drop = g.span(26, 40);
            double f = g.span(26, 32) * (1 - g.span(46, 73));
            var top = feet.add(0, 79, 0);
            var bottom = feet.add(0, 79 * (1 - drop), 0);
            if (g.eye().subtract(feet).multiply(1, 0, 1).lengthSqr() > 3)
                g.glow(top, bottom, .46 + strike * .35, GOLD, f);
            for (int i = 0; i < 9; i++) {
                double a = TAU * i / 9 + t * .073;
                var side = polar(1.15 + strike * .42, 0, a);
                g.glow(
                        top.add(side.scale(2)),
                        bottom.add(side),
                        i % 3 == 0 ? .12 : .062,
                        i % 3 == 0 ? GOLD : CRIMSON,
                        f);
            }
        }
        if (t >= 40) {
            double u = g.span(40, 88);
            for (int i = 0; i < 48; i++) {
                var point =
                        feet.add(
                                polar(
                                        1 + u * (4 + i % 7),
                                        .12 + sin(PI * u) * (i % 9) * .58,
                                        i * 2.4));
                g.star(point, .21 + (i % 3) * .06, i % 3 == 0 ? GOLD : CRIMSON, 1 - u);
            }
        }
    }

    void draw() {
        double t = g.t();
        double pulse = g.span(108, 110) * (1 - g.span(110, 129));
        double awake = g.span(19, 63);
        double calm = g.span(203, 240);
        for (int sign : new int[] {-1, 1}) {
            var eyePos = new Vec3(sign * 4.12, 50.75, -5.35);
            double alpha = awake * (.48 + .07 * sin(t * .06) + pulse * .48);
            if (alpha > 0) g.eyeFlare(eyePos, GOLD, alpha, pulse);
        }
        for (int i = 0; i < 38; i++) {
            double u = (i * .618 + t * .009) % 1;
            var p = polar(1 + (i % 11) * .54, u * (6 + i % 9) - .65, i * 2.4 + t * .012);
            g.star(
                    p,
                    .07 + .11 * u,
                    i % 4 == 0 ? LILAC : GOLD,
                    sin(PI * u) * g.span(0, 20) * (.95 - .55 * calm));
        }
        if (t >= 240) return;
        double charge = g.span(0, 60);
        double sealOpacity = g.span(0, 30) * (1 - g.span(100, 166));
        if (sealOpacity > 0) {
            g.seal(1.3 + 3.4 * charge, -.94, t * .012, GOLD, sealOpacity);
            g.seal(1.1 + 1.6 * charge, -.86, -t * .023, INDIGO, sealOpacity);
        }
        if (t < 60) return;
        double impact = g.span(60, 86);
        if (impact < 1) {
            g.star(new Vec3(0, .8, 0), 3.7 * (1 - impact), IVORY, 1 - impact);
            g.ring(.8 + impact * 16, -.92, .17, GOLD, 1 - impact);
            g.ring(.8 + impact * 14, -.88, .08, LILAC, 1 - impact);
        }
        if (t < 157)
            for (int sign : new int[] {-1, 1}) {
                // The plinth's front edge is at z=-3. Reach the eyes at tick 110.
                Vec3[] path = {
                    new Vec3(0, .56, 0),
                    new Vec3(sign * 3, 2, -2.35),
                    new Vec3(sign * 4, 9, -2.35),
                    new Vec3(sign * 3, 14, -5.7),
                    new Vec3(sign * 3.5, 26, -5.9),
                    new Vec3(sign * 4, 34, -5.7),
                    new Vec3(sign * 3, 42, -7.7),
                    new Vec3(sign * 4.12, 50.75, -5.35)
                };
                double head = 7 * clamp((t - 60) / 50, 0, 1);
                for (int i = 0; i < 7 && i < head; i++) {
                    var end = path[i].lerp(path[i + 1], min(1, head - i));
                    double f = (1 - g.span(110, 157)) * (.4 + .6 * ease(i + 2 - head));
                    g.glow(path[i], end, .16, GOLD, f);
                    g.star(end, i + 1 >= head ? 1.38 : .48, IVORY, f);
                }
            }
        if (t >= 86 && t < 222) {
            for (int side : new int[] {-1, 1}) {
                Vec3 last = null;
                for (int i = 0; i < WING.length; i++) {
                    var point = WING[i].add(0, 0, -14 + side * 9.55);
                    double u = g.span(86 + i * 5, 91 + i * 5);
                    if (u == 0) break;
                    var end = i == 0 ? point : last.lerp(point, u);
                    double f = (1 - g.span(174 + i * 2, 200 + i * 2));
                    if (last != null) g.glow(last, end, .105, i % 3 == 0 ? LILAC : GOLD, f);
                    g.star(end, .68 + 1.0 * (1 - u), GOLD, f * u);
                    last = point;
                }
            }
        }
        if (t >= 140) astrolabe();
    }

    // Preview uses a fixed route. Live rituals receive only an approximate local direction.
    private static final Vec3 BIRTH = new Vec3(0, 5, 1.5);
    private static final Vec3 HORIZON = new Vec3(116, 34, -66);
    private static final int[] DUST = {LILAC, GOLD, 0x65efdb};

    private static Vec3 path(double t, Vec3 horizon) {
        if (t < 160) {
            double u = ease((t - 92) / 68);
            var p = BIRTH.lerp(HUB, u);
            return p.add(0, 0, 24 * sin(u * PI));
        }
        double u = clamp((t - 206) / 88, 0, 1);
        return HUB.lerp(horizon, u * u).add(0, 13 * sin(u * PI), 0);
    }

    void offering(double bearing) {
        var horizon = Double.isFinite(bearing) ? HUB.add(polar(118, -29, bearing)) : HORIZON;
        double t = g.t();
        double pulse = g.span(72, 81) * (1 - g.span(81, 103));
        for (int sign : new int[] {-1, 1})
            g.eyeFlare(new Vec3(sign * 4.12, 50.75, -5.35), GOLD, .48 + .4 * pulse, pulse * .62);
        double light = g.span(0, 25) * (1 - g.span(97, 150));
        if (light > 0) {
            g.seal(3.2, -.91, t * .016, GOLD, light);
            g.seal(2.24, -.84, -t * .032, INDIGO, light);
            for (int i = 0; i < 3; i++) {
                Vec3 last = StarRitual.orbit(i, t);
                for (int j = 1; j <= 16; j++) {
                    var p = StarRitual.orbit(i, max(0, t - j * .5));
                    g.glow(last, p, .058, DUST[i], light * (1 - j / 16.) * (1 - g.span(54, 75)));
                    last = p;
                }
                for (int j = 0; j < 39; j++) {
                    double start = 48 + j * .61, u = g.span(start, start + 25);
                    if (u <= 0 || u >= 1) continue;
                    var point =
                            StarRitual.orbit(i, start)
                                    .lerp(BIRTH, u)
                                    .add(
                                            polar(
                                                    sin(u * PI) * .9,
                                                    sin(u * PI) * .55,
                                                    j * 2.4 + u * 5));
                    g.star(point, .13 + j % 3 * .045, u < .55 ? DUST[i] : GOLD, sin(PI * u));
                }
            }
        }
        if (pulse > 0) g.ring(.25 + 6 * g.span(81, 103), 5, .095, GOLD, pulse);
        if (t >= 104 && t < 252) astrolabe(true);
        if (t >= 68 && t < 306) {
            double f = g.span(68, 84) * (1 - g.span(283, 306));
            Vec3 head = path(t, horizon);
            double size =
                    1.4
                            + 1.6 * pulse
                            + 2.7 * g.span(105, 161)
                            + 3 * g.span(202, 206) * (1 - g.span(206, 225));
            if (t < 164 || t > 205) {
                g.star(head, size, GOLD, f);
                g.star(head, size * .53, IVORY, f);
                for (int strand = 0; strand < 3; strand++) {
                    Vec3 last = head;
                    for (int i = 1; i <= 38; i++) {
                        double u = i / 38.;
                        double past = max(t > 205 ? 206 : 92, t - i * .93);
                        var p = path(past, horizon);
                        double turn = t * .13 - u * 8 + TAU * strand / 3;
                        double r = sin(PI * u) * (t > 205 ? 1.55 : .57);
                        p =
                                p.add(
                                        t > 205
                                                ? new Vec3(0, r * sin(turn), r * cos(turn))
                                                : polar(r, 0, turn));
                        double opacity =
                                f * (1 - u) * (t > 205 ? g.span(206, 215) : g.span(92, 105));
                        g.glow(
                                last,
                                p,
                                (.24 - .18 * u) * (t > 205 ? 2 : 1),
                                strand == 2 ? LILAC : GOLD,
                                opacity);
                        if (i % 4 == 0) g.star(p, .41, IVORY, opacity);
                        last = p;
                    }
                }
            }
        }
        if (t > 221) wingsOfLight();
    }

    private void wingsOfLight() {
        double fade = 1 - g.span(284, 320);
        Vec3 heart = HUB.add(0, 6, 0);
        g.star(heart, 3.8, IVORY, g.span(221, 240) * fade);
        for (int sign : new int[] {-1, 1}) {
            Vec3 last = heart;
            for (int i = 0; i < 10; i++) {
                double u = g.span(221 + i * 4, 228 + i * 4);
                if (u == 0) break;
                Vec3 node =
                        heart.add(sign * (4 + i * 3.35), 3 + sin(i * .33) * 6 + i * 1.35, -i * .58);
                var p = last.lerp(node, u);
                g.glow(last, p, .14, GOLD, fade);
                g.star(p, .9 + .35 * (i % 3), GOLD, fade * u);
                double feather = g.span(231 + i * 4, 246 + i * 4);
                if (feather > 0) {
                    var tip = node.add(sign * (3 + i * .55), -4 - 10 * sin(PI * i / 10), 1);
                    var end = node.lerp(tip, feather);
                    g.stroke(node, end, .16, tint(LILAC, fade * .9));
                    g.star(end, .82, IVORY, feather * fade);
                }
                last = node;
            }
        }
    }

    private static Vec3 radial(Vec3 a, Vec3 b, double angle) {
        return a.scale(cos(angle)).add(b.scale(sin(angle)));
    }

    private void astrolabe() {
        astrolabe(false);
    }

    private void astrolabe(boolean guide) {
        double t = g.t();
        double opening = guide ? g.span(104, 156) : g.span(140, 173),
                align = guide ? g.span(139, 200) : g.span(144, 180);
        double lock =
                guide
                        ? g.span(198, 206) * (1 - g.span(206, 221))
                        : g.span(177, 180) * (1 - g.span(180, 196));
        double fade = guide ? 1 - g.span(211, 252) : 1 - g.span(198, 240);
        double strength = (guide ? g.span(104, 118) : g.span(140, 149)) * fade;
        double radius = 18 * (.06 + .94 * opening);
        double spin = guide ? (1 - align) * 3.2 : (1 - align) * 1.9 + (t - 180) * .002;
        // Two inclined moving armillae settle into a meridian and an ecliptic.
        for (int layer = 0; layer < 3; layer++) {
            double angle = layer == 0 ? 0 : layer == 1 ? spin + PI / 4 : -spin - PI / 4;
            double tilt =
                    layer == 0
                            ? 0
                            : (layer == 1 ? 1 : -1)
                                    * ((guide ? 1.47 : .92) * align + 2.55 * (1 - align));
            Vec3 a = radial(EAST, UP, angle);
            Vec3 b = radial(radial(EAST, UP, angle + PI / 2), NORMAL, tilt);
            double r = radius * (1 - .09 * layer);
            int color = layer == 0 ? GOLD : layer == 1 ? LILAC : INDIGO;
            Vec3 last = HUB.add(a.scale(r));
            for (int i = 1; i <= 96; i++) {
                double phi = TAU * i / 96;
                var ray = radial(a, b, phi);
                var next = HUB.add(ray.scale(r));
                if (layer == 0) {
                    g.glow(last, next, .125, GOLD, strength);
                    g.stroke(
                            last.lerp(HUB, .055),
                            next.lerp(HUB, .055),
                            .079,
                            tint(IVORY, strength));
                    double mark = phi + spin;
                    var direction = radial(a, b, mark);
                    var inner =
                            HUB.add(
                                    direction.scale(
                                            r * (i % 8 == 0 ? .79 : i % 2 == 0 ? .885 : .92)));
                    var outer = HUB.add(direction.scale(r * .95));
                    g.stroke(
                            inner,
                            outer,
                            i % 8 == 0 ? .22 : .102,
                            tint(i % 8 == 0 ? IVORY : GOLD, strength));
                    if (i % 8 == 0) {
                        var tip = HUB.add(direction.scale(r * (i % 24 == 0 ? 1.22 : 1.09)));
                        var tangent = radial(a, b, mark + PI / 2).scale(.52 * opening);
                        g.quad(
                                inner,
                                outer.add(tangent),
                                tip,
                                outer.subtract(tangent),
                                tint(GOLD, strength));
                        g.star(outer, i % 24 == 0 ? 1.45 : .73, IVORY, strength);
                    }
                } else {
                    g.stroke(last, next, .48, tint(color, .26 * strength));
                    g.stroke(last, next, .166, tint(color, strength));
                    if (i % 16 == 0) g.star(next, 1.04, color, strength);
                }
                last = next;
            }
            var planet =
                    HUB.add(
                            radial(a, b, (layer + 1) * PI / 2 + spin * (layer % 2 == 0 ? 2 : -2))
                                    .scale(r));
            g.star(planet, 1.9 + lock, color, strength);
        }
        // Eight-point compass rose. Its long points meet the hour marks as the rings lock.
        for (int i = 0; i < 8; i++) {
            double angle = i * PI / 4 - spin;
            var ray = radial(EAST, UP, angle);
            var edge = radial(EAST, UP, angle + PI / 2).scale(radius * .081);
            var root = HUB.add(ray.scale(radius * .16));
            var tip = HUB.add(ray.scale(radius * (i % 2 == 0 ? .78 : .44)));
            g.quad(HUB, root.add(edge), tip, root, tint(GOLD, strength));
            g.quad(HUB, root, tip, root.subtract(edge), tint(IVORY, strength));
        }
        g.star(HUB, 3.8 + lock * 5, GOLD, strength);
        if (lock > 0)
            g.glow(HUB.subtract(EAST.scale(24)), HUB.add(EAST.scale(24)), .25, IVORY, lock);
        if (!guide && t > 198)
            for (int i = 0; i < 72; i++) {
                double u = g.span(198 + i % 9, 240);
                var ray = radial(EAST, UP, i * 2.4);
                g.star(
                        HUB.add(ray.scale(9 + i % 10 + u * 5)).add(0, u * (5 + i % 13), 0),
                        .48,
                        i % 2 == 0 ? GOLD : LILAC,
                        sin(PI * u));
            }
    }
}

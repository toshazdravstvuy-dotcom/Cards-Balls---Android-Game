package azart.client;


/**
 * Twelve tricks with the deck as pure movement: where the hands are and where each card is at a moment.
 * It knows nothing about the game, so the same picture is drawn from the own eyes and on the model for everybody else.
 * The origin is the middle between the shoulders, the unit is a block.
 */
final class TrickMoves {
    interface Out {
        /**
         * @param id    the same card keeps its number during the whole trick, below 64
         * @param up    from the lower edge of the picture to the upper one
         * @param face  where the face looks
         * @param code  the card as in the deck
         * @param thick 0 for a single card, more for a part of the deck
         */
        void card(int id, V at, V up, V face, int code, double thick);

        void cube(V at, double size, int color);
    }

    static final int COUNT = 12;
    /** Seconds from the beginning to the end. */
    static final double[] TIME = {3.8, 3.4, 3.7, 3.6, 4.2, 3.9, 4.2, 3.9, 4.0, 5.2, 4.9, 4.6};
    static final double TALL = 0.29, WIDE = TALL * 108 / 164, REACH = 0.6, SHOULDER = 0.3;
    private static final double SHEET = 0.0011;
    private static final int GOLD = 0xF0C860, CREAM = 0xF6E8C0, VIOLET = 0x9A86C8, WHITE = 0xFFFFFF;

    /** How a card lies: up along it and out of its face. */
    private record Lie(V up, V face) {
        Lie to(Lie o, double q) {
            if (q <= 0) return this;
            if (q >= 1) return o;
            V u = up.to(o.up, q).norm(), f = face.to(o.face, q);
            return new Lie(u, f.sub(u.mul(f.dot(u))).norm());
        }

        Lie turn(V axis, double a) { return new Lie(up.turn(axis, a), face.turn(axis, a)); }

        /** Around its own long middle. */
        Lie roll(double a) { return new Lie(up, face.turn(up, a)); }

        /** In its own plane. */
        Lie spin(double a) { return new Lie(up.turn(face, a), face); }
    }

    /** 0 is a deck in the hand with the backs up, 1 stands upright with the faces to those in front. */
    private static Lie lie(double q) {
        double a = Math.toRadians(22 + 66 * q);
        return new Lie(new V(0, Math.sin(a), Math.cos(a)), new V(0, -Math.cos(a), Math.sin(a)));
    }

    static double seg(double t, double a, double b) {
        double q = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return q * q * (3 - 2 * q);
    }

    private static double line(double t, double a, double b) { return Math.max(0, Math.min(1, (t - a) / (b - a))); }

    /** Kings, queens and jacks come first, they are the prettiest. */
    private static int code(int i) { return 12 - i / 4 % 13 + 13 * (i % 4); }

    private static V hold(V hand) { return hand.add(0, 0.1, 0.06); }

    private static void pack(Out o, int id, V at, Lie l, double sheets, int code) { if (sheets > 0.5) o.card(id, at, l.up, l.face, code, Math.max(sheets, 1) * SHEET); }

    private static void one(Out o, int id, V at, Lie l, int code) { o.card(id, at, l.up, l.face, code, 0); }

    /** 0 while the arms are on their way from and to the usual place. */
    static double weight(int n, double t) { return seg(t, 0, 0.25) * (1 - seg(t, TIME[n] - 0.25, TIME[n])); }

    // ---- hands ----

    private static final V R = new V(0.16, -0.12, 0.52), L = new V(-0.2, -0.16, 0.5);

    /** From the rest to a place and back. */
    private static V go(V rest, V to, double t, double a, double b, double c, double d) { return rest.to(to, seg(t, a, b) * (1 - seg(t, c, d))); }

    /** Where the right and the left hand want to be. */
    static V[] hands(int n, double t) {
        V r = R, l = L;
        double end = TIME[n];
        switch (n) {
            case 0 -> {
                r = go(R, new V(0.1, -0.08, 0.55), t, 0.2, 0.7, 3.0, 3.5);
                // The left one strokes the fan open and shows it.
                l = L.to(new V(-0.12, 0.12, 0.55), seg(t, 0.4, 0.7) * (1 - seg(t, 1.1, 1.4))).to(new V(-0.5, 0.02, 0.4), seg(t, 1.0, 1.5) * (1 - seg(t, 2.6, 3.0)));
            }
            case 1 -> {
                r = go(R, new V(0.46, 0.2, 0.46), t, 0.1, 0.5, 2.2, 2.7);
                l = go(L, new V(-0.42, -0.14, 0.5), t, 0.1, 0.5, 2.2, 2.6).to(new V(0.0, -0.1, 0.52), seg(t, 2.3, 2.7) * (1 - seg(t, 2.95, 3.3)));
            }
            case 2 -> {
                r = go(R, new V(0.27, 0.36, 0.44), t, 0.1, 0.5, 2.6, 3.0);
                l = go(L, new V(-0.06, -0.24, 0.5), t, 0.1, 0.5, 2.6, 2.9).to(new V(0.0, -0.1, 0.52), seg(t, 2.6, 2.95) * (1 - seg(t, 3.2, 3.5)));
            }
            case 3 -> {
                double w = seg(t, 0.1, 0.5) * (1 - seg(t, 2.9, 3.3)), a = Math.sin(t * 7) * 0.03;
                r = R.to(new V(0.2, -0.04 + a, 0.52), w);
                l = L.to(new V(-0.2, -0.04 - a, 0.52), w);
            }
            case 4 -> {
                double w = seg(t, 0.2, 0.6) * (1 - seg(t, 3.4, 3.8)), far = seg(t, 0.5, 0.8) * (1 - seg(t, 1.9, 2.15)) * 0.07, arch = seg(t, 2.3, 2.55) * (1 - seg(t, 2.6, 3.2)) * 0.04;
                r = R.to(new V(0.13 + far - arch, -0.1, 0.54), w);
                l = L.to(new V(-0.13 - far + arch, -0.1, 0.54), w);
            }
            case 5 -> {
                double toss = seg(t, 1.35, 1.55) - seg(t, 1.55, 1.8);
                r = go(R, new V(0.3, -0.14, 0.48), t, 0.2, 0.6, 3.1, 3.5);
                l = go(L, new V(-0.12, -0.02 + toss * 0.08 + 0.012 * Math.sin(t * 9), 0.56), t, 0.1, 0.5, 3.2, 3.6);
            }
            case 6 -> {
                r = go(R, new V(0.5, 0.0, 0.42), t, 0.2, 0.9, 3.2, 3.7);
                l = go(L, new V(-0.5, 0.0, 0.42), t, 0.2, 0.9, 3.0, 3.5).to(new V(0.05, -0.02, 0.55), seg(t, 0.05, 0.2) * (1 - seg(t, 0.25, 0.6)));
            }
            case 7 -> {
                double w = seg(t, 0.1, 0.45) * (1 - seg(t, 3.2, 3.6)), beat = 0.015 * Math.sin(t * 12) * w;
                r = R.to(new V(0.13, -0.16 + beat, 0.54), w);
                l = L.to(new V(-0.13, -0.16 - beat, 0.54), w);
            }
            case 8 -> {
                double w = seg(t, 0.1, 0.4) * (1 - seg(t, 3.3, 3.7)), flick = 0;
                for (double at : new double[]{0.5, 1.0, 1.5}) flick += seg(t, at - 0.2, at) * (1 - seg(t, at, at + 0.25));
                r = R.to(new V(0.36 - 0.2 * flick, -0.06 + 0.1 * flick, 0.46 + 0.08 * flick), w);
                l = L.to(new V(-0.26, -0.12, 0.5), w);
            }
            case 9 -> {
                double w = seg(t, 0.2, 0.55) * (1 - seg(t, 4.4, 4.8)), a = t / 0.6 * Math.PI * 2;
                r = R.to(new V(0.25 + 0.05 * Math.cos(a), -0.12 + 0.05 * Math.sin(a), 0.5), w);
                l = L.to(new V(-0.25 + 0.05 * Math.cos(a), -0.12 - 0.05 * Math.sin(a), 0.5), w);
            }
            case 10 -> {
                double w = seg(t, 0.3, 1.0) * (1 - seg(t, 3.8, 4.3)), a = Math.sin(t * 3) * 0.05;
                r = R.to(new V(0.62, 0.22 + a, 0.34), w);
                l = L.to(new V(-0.62, 0.22 - a, 0.34), w);
            }
            default -> {
                r = go(R, new V(0.3, -0.14, 0.48), t, 0.2, 0.6, 3.6, 4.1);
                l = L.to(new V(-0.22, -0.06, 0.54), seg(t, 0.1, 0.5) * (1 - seg(t, 1.5, 1.9))).to(new V(-0.42, 0.06, 0.44), seg(t, 1.5, 2.0) * (1 - seg(t, 3.5, 4.0)));
            }
        }
        return new V[]{r, l};
    }

    /** The arm of a model does not bend: the hand comes as near to the place as it can. */
    static V reach(V want, int side) {
        V s = new V(SHOULDER * side, 0, 0);
        return s.add(want.sub(s).norm().mul(REACH));
    }

    // ---- cards ----

    static void cards(int n, double t, V r, V l, Out o) {
        V pr = hold(r), pl = hold(l), mid = pr.to(pl, 0.5);
        Lie base = lie(0);
        switch (n) {
            case 0 -> fan(t, pr, o);
            case 1 -> spring(t, pr, pl, base, o);
            case 2 -> waterfall(t, pr, pl, base, o);
            case 3 -> cut(t, pr, mid, base, o);
            case 4 -> riffle(t, pr, mid, base, o);
            case 5 -> finger(t, pr, pl, base, o);
            case 6 -> ribbon(t, pr, pl, o);
            case 7 -> fountain(t, pr, mid, base, o);
            case 8 -> boomerang(t, pr, base, o);
            case 9 -> juggle(t, pr, pl, base, o);
            case 10 -> tornado(t, pr, base, o);
            default -> vanish(t, pr, pl, base, o);
        }
    }

    private static void fan(double t, V p, Out o) {
        int n = 27;
        double up = seg(t, 0.2, 0.65) * (1 - seg(t, 3.1, 3.5)), open = seg(t, 0.6, 1.15) * (1 - seg(t, 2.75, 3.1));
        // Over the first half the faces are for the own eyes, then for the others.
        Lie l = lie(up).roll(Math.PI * (seg(t, 0.2, 0.65) + seg(t, 1.75, 2.15)));
        V pivot = p.add(l.up.mul(-TALL * 0.34));
        for (int i = 0; i < n; i++) {
            double a = Math.toRadians((i - (n - 1) / 2.0) * 6.3 * open), wave = open * 0.012 * Math.sin(t * 7 - i * 0.5);
            Lie c = l.spin(a);
            V at = pivot.add(c.up.mul(TALL * (0.34 + 0.16 * open) + wave)).add(l.face.mul((i - n / 2.0) * SHEET * 1.6));
            one(o, i, at, c, code(i));
            double light = Math.max(0, 1 - Math.abs(((t - 1.15) * 1.3 + (t > 2.1 ? -1.25 : 0)) * n - i) / 3);
            if (open > 0.9 && light > 0) o.cube(at.add(c.up.mul(TALL * 0.62)), 0.02 * light, i % 2 == 0 ? GOLD : WHITE);
        }
    }

    /** The deck goes from the left hand back to the right one. */
    private static void back(Out o, double q, V pl, V pr, Lie a, Lie b, double sheets) { pack(o, 62, pl.to(pr, q).add(0, 0.05 * Math.sin(Math.PI * q), 0), a.to(b, q), sheets, 51); }

    private static void spring(double t, V pr, V pl, Lie base, Out o) {
        int n = 26, gone = 0, come = 0;
        V way = pl.sub(pr).norm();
        Lie across = new Lie(new V(0, 0.25, 0.97), way.sub(new V(0, 0.25, 0.97).mul(way.dot(new V(0, 0.25, 0.97)))).norm()), hold = base.to(across, seg(t, 0.1, 0.5));
        for (int i = 0; i < n; i++) {
            double q = line(t, 0.55 + i * 0.045, 0.98 + i * 0.045);
            if (q <= 0) continue;
            gone++;
            if (q >= 1) {
                come++;
                continue;
            }
            V at = pr.to(pl, q).add(0, 0.2 * Math.sin(Math.PI * q), 0.1 * Math.sin(Math.PI * q));
            one(o, i, at, across.turn(new V(0, 0, 1), Math.cos(Math.PI * q) * 0.55).spin(0.25 * Math.sin(i * 1.7) * Math.sin(Math.PI * q)), code(i));
        }
        pack(o, 60, pr, hold, 52 - gone * 2, 51);
        back(o, seg(t, 2.6, 2.95), pl, pr, across, base, come * 2);
    }

    private static void waterfall(double t, V pr, V pl, Lie base, Out o) {
        int n = 30, gone = 0, come = 0;
        for (int i = 0; i < n; i++) {
            double q = line(t, 0.6 + i * 0.045, 1.08 + i * 0.045);
            if (q <= 0) continue;
            gone++;
            if (q >= 1) {
                come++;
                continue;
            }
            double w = Math.sin(Math.PI * q);
            V at = pr.to(pl, q * q * 0.7 + q * 0.3).add(0.06 * Math.sin(i * 2.4) * w, 0, 0.05 * Math.cos(i * 2.4) * w);
            one(o, i, at, base.turn(new V(1, 0, 0), Math.PI * 2 * q).roll(0.35 * Math.sin(i * 1.3) * w), code(i));
        }
        pack(o, 60, pr, base, 52 * (1 - gone / (double) n), 51);
        back(o, seg(t, 2.85, 3.2), pl, pr, base, base, 52 * come / (double) n);
    }

    private static void cut(double t, V pr, V mid, Lie base, Out o) {
        double open = seg(t, 0.4, 0.8) * (1 - seg(t, 2.7, 3.05)), a = Math.PI * 4 * seg(t, 0.45, 3.0);
        V c = pr.to(mid.add(0, 0.09, 0), seg(t, 0.1, 0.45) * (1 - seg(t, 3.0, 3.35)));
        double wide = 0.135 * open * (1 + 0.16 * Math.sin(t * 9));
        for (int i = 0; i < 4; i++) {
            double b = a + i * Math.PI / 2;
            V out = new V(Math.cos(b), Math.sin(b), 0);
            Lie l = base.to(new Lie(new V(0, 0.2, 0.98), new V(0, -0.98, 0.2)), open);
            V at = c.add(out.mul(wide)).add(l.face.mul((i - 1.5) * 13 * SHEET * (1 - open)));
            pack(o, 60 + i, at, l.turn(new V(0, 0, 1), a * open + i * Math.PI / 2 * open), 13, new int[]{51, 38, 25, 12}[i]);
        }
        if (open > 0.5) for (int i = 0; i < 6; i++) o.cube(c.add(Math.cos(a * 0.7 + i * 1.047) * 0.05, Math.sin(a * 0.7 + i * 1.047) * 0.05, 0), 0.014 * open, i % 2 == 0 ? GOLD : VIOLET);
    }

    private static void riffle(double t, V pr, V mid, Lie base, Out o) {
        int n = 30;
        double w = seg(t, 0.2, 0.55), far = seg(t, 0.5, 0.8), push = seg(t, 1.95, 2.2), home = seg(t, 3.3, 3.75);
        V c = pr.to(mid.add(0, 0.02, 0.02), w * (1 - home));
        Lie flat = base.to(lie(-0.12), w * (1 - home));
        int[] left = {n / 2, n / 2};
        for (int i = 0; i < n; i++) {
            int s = i % 2 == 0 ? 1 : -1;
            double q = seg(t, 0.95 + i * 0.03, 1.13 + i * 0.03);
            if (q > 0) left[i % 2]--;
            // The bridge: all rise together and come down one after another.
            double arch = seg(t, 2.3, 2.55) * (1 - seg(t, 2.62 + i * 0.018, 2.78 + i * 0.018)), high = (i - n / 2.0) * SHEET * 1.75;
            V pile = c.add(s * 0.055 * (1 - push), high + arch * (0.13 + i * 0.0035), 0), from = c.add(s * 0.2 * far, 0.05 * far + (i / 2 - n / 4.0) * SHEET * 1.75, 0);
            Lie lean = flat.turn(new V(0, 0, 1), s * 0.5 * far);
            V at = from.to(pile, q).add(0, 0.03 * Math.sin(Math.PI * q), 0);
            one(o, i, at, lean.to(flat, q).turn(new V(0, 0, 1), s * arch * 0.5), code(i));
        }
    }

    private static void finger(double t, V pr, V pl, Lie base, Out o) {
        pack(o, 60, pr, base, 50, 51);
        double out = seg(t, 0.25, 0.65), in = seg(t, 3.0, 3.35), toss = line(t, 1.5, 2.15), three = seg(t, 1.6, 2.0) * (1 - seg(t, 2.7, 3.0));
        double a = 24 * (t - 0.4) * out;
        for (int i = 0; i < 3; i++) {
            double tilt = 0.12 + 0.05 * Math.sin(t * 5), b = a * (i == 1 ? -1 : 1);
            V axis = new V(tilt * Math.cos(t * 6), 1, tilt * Math.sin(t * 6)).norm();
            Lie flat = new Lie(new V(0, 0, 1).sub(axis.mul(axis.z())).norm(), axis.mul(-1)).turn(axis, b);
            V at = pl.add(0, 0.05 + 0.4 * 4 * toss * (1 - toss) + i * 0.085 * three, 0);
            V p = pr.to(at, out).add(0, 0.1 * Math.sin(Math.PI * out) * (1 - out), 0).to(pr, in).add(0, 0.12 * Math.sin(Math.PI * in), 0);
            if (i == 0 || three > 0.01) one(o, i, p, base.to(flat, out).to(base, in), new int[]{12, 50, 24}[i]);
        }
    }

    private static void ribbon(double t, V pr, V pl, Out o) {
        int n = 28;
        double up = seg(t, 0.1, 0.5) * (1 - seg(t, 3.5, 3.85)), open = seg(t, 0.35, 1.0) * (1 - seg(t, 3.0, 3.5));
        for (int i = 0; i < n; i++) {
            double s = i / (n - 1.0), q = s * open, w = Math.sin(Math.PI * q);
            // Two waves run through it: there with the faces to the others, back with the faces to the own eyes.
            double flip = seg(t, 1.15 + s * 0.6, 1.55 + s * 0.6) + seg(t, 2.05 + (1 - s) * 0.6, 2.45 + (1 - s) * 0.6);
            double lift = Math.sin(Math.PI * seg(t, 1.15 + s * 0.6, 1.55 + s * 0.6)) + Math.sin(Math.PI * seg(t, 2.05 + (1 - s) * 0.6, 2.45 + (1 - s) * 0.6));
            Lie l = lie(up).roll(Math.PI * (seg(t, 0.1, 0.5) + flip + seg(t, 3.5, 3.85)) + 0.35 * open);
            V at = pr.to(pl, q).add(0, (0.1 * w + 0.07 * lift) * open, 0.1 * w * open).add(l.face.mul((i - n / 2.0) * SHEET * 1.6 * (1 - open)));
            one(o, i, at, l.spin(-0.5 * (q - 0.5) * open), code(i));
            if (lift > 0.8) o.cube(at.add(0, TALL * 0.66, 0), 0.02 * lift, i % 3 == 0 ? WHITE : GOLD);
        }
    }

    private static void fountain(double t, V pr, V mid, Lie base, Out o) {
        int n = 34, air = 0;
        V c = pr.to(mid.add(0, 0.0, 0), seg(t, 0.1, 0.4) * (1 - seg(t, 3.3, 3.65)));
        for (int i = 0; i < n; i++) {
            double q = line(t, 0.5 + i * 0.05, 1.5 + i * 0.05);
            if (q <= 0 || q >= 1) continue;
            air++;
            double a = i * 2.39996 + q * 1.6, wide = 0.24 * Math.sin(Math.PI * q);
            V at = c.add(Math.cos(a) * wide, 0.46 * 4 * q * (1 - q), Math.sin(a) * wide * 0.8);
            one(o, i, at, base.turn(new V(Math.cos(a), 0, Math.sin(a)), Math.PI * 4 * q).spin(q * 5), code(i));
        }
        pack(o, 60, c, base, 52 - air * 1.6, 51);
        for (int i = 0; i < 14; i++) {
            double q = (t * 1.1 + i / 14.0) % 1;
            if (t > 0.6 && t < 3.1) o.cube(c.add(Math.cos(i * 2.4) * 0.3 * q, 0.06 + 0.5 * q - 0.45 * q * q, Math.sin(i * 2.4) * 0.3 * q), 0.016 * (1 - q), i % 2 == 0 ? GOLD : VIOLET);
        }
    }

    private static void boomerang(double t, V p, Lie base, Out o) {
        int air = 0;
        for (int i = 0; i < 3; i++) {
            double q = line(t, 0.5 + i * 0.5, 2.1 + i * 0.5);
            if (q <= 0 || q >= 1) continue;
            air++;
            double a = Math.PI * 2 * (q * 0.75 + 0.25 * q * q), side = i == 1 ? 1 : -1;
            V at = p.add(side * (0.95 + 0.1 * i) * Math.sin(a) * (i == 1 ? 0.9 : 1), 0.12 + (0.3 + i * 0.07) * Math.sin(a / 2), (1.05 + i * 0.15) * (1 - Math.cos(a)));
            double in = Math.min(seg(q, 0, 0.08), 1 - seg(q, 0.92, 1));
            V axis = new V(0.5 * side * Math.sin(a + 0.6), 1, -0.75 + 0.3 * Math.cos(a)).norm();
            Lie flat = new Lie(new V(0, 0, 1).sub(axis.mul(axis.z())).norm(), axis.mul(-1)).turn(axis, side * 34 * q);
            one(o, i, p.to(at, in), base.to(flat, in), new int[]{12, 37, 51}[i]);
        }
        pack(o, 60, p, base, 52 - air, 50);
    }

    private static void juggle(double t, V pr, V pl, Lie base, Out o) {
        double w = seg(t, 0.3, 0.6), home = seg(t, 4.35, 4.75);
        for (int j = 0; j < 3; j++) {
            double f = Math.max(0, (t - 0.6) / 0.9 + j * 2 / 3.0);
            int half = (int) Math.floor(f);
            double q = f - half;
            V a = half % 2 == 0 ? pr : pl, b = half % 2 == 0 ? pl : pr;
            double fly = line(q, 0.24, 1);
            V at = a.to(b, fly).add(0, 0.42 * 4 * fly * (1 - fly), 0.03 * Math.sin(Math.PI * fly) * (half % 2 == 0 ? 1 : -1));
            V rest = pr.add(base.face.mul((j - 1) * 17 * SHEET));
            pack(o, 60 + j, rest.to(at, w).to(rest, home), base.turn(new V(1, 0, 0), Math.PI * 2 * fly * w * (1 - home)), 17, new int[]{51, 25, 12}[j]);
        }
    }

    private static void tornado(double t, V p, Lie base, Out o) {
        int n = 44, air = 0;
        for (int i = 0; i < n; i++) {
            double s = i / (n - 1.0), q = seg(t, 0.4 + s * 0.9, 0.95 + s * 0.9) * (1 - seg(t, 3.2 + s * 0.7, 3.75 + s * 0.7));
            if (q <= 0) continue;
            air++;
            double a = i * 0.62 + t * 4.2, wide = 0.78 + 0.08 * Math.sin(t * 2.4 + i) + 0.18 * s;
            V at = new V(Math.sin(a) * wide, -1.05 + 1.75 * s + 0.05 * Math.sin(t * 5 + i), Math.cos(a) * wide);
            Lie l = new Lie(new V(0.25 * Math.cos(a), 1, -0.25 * Math.sin(a)).norm(), new V(Math.sin(a), 0, Math.cos(a)));
            l = new Lie(l.up, l.face.sub(l.up.mul(l.face.dot(l.up))).norm()).roll(t * 3 + i);
            one(o, i, p.to(at, q), base.to(l, q), code(i));
        }
        pack(o, 60, p, base, 52 - air * 52.0 / n, 51);
        double w = seg(t, 0.8, 1.4) * (1 - seg(t, 3.4, 4.0));
        if (w > 0) for (int i = 0; i < 26; i++) {
            double a = i * 0.9 - t * 3, y = (i / 26.0 + t * 0.35) % 1;
            o.cube(new V(Math.sin(a) * 1.02, -1.1 + 1.9 * y, Math.cos(a) * 1.02), 0.026 * w * Math.sin(Math.PI * y), i % 3 == 0 ? GOLD : i % 3 == 1 ? VIOLET : WHITE);
        }
    }

    private static void vanish(double t, V pr, V pl, Lie base, Out o) {
        double home = seg(t, 3.6, 4.1);
        pack(o, 60, pr, base, 48 + (t < 0.25 ? 4 : 0), 51);
        Lie show = lie(0.95).roll(Math.PI);
        V at = pl.add(0.0, 0.08, 0.02), crown = new V(0, 0.16, 0.6);
        // One ace of apples comes out, falls to pieces and becomes four aces.
        double out = seg(t, 0.25, 0.7);
        if (t < 1.3) one(o, 0, pr.to(at, out).add(0, 0.08 * Math.sin(Math.PI * out), 0), base.to(show, out), 0);
        double go = line(t, 1.3, 2.35);
        if (t >= 1.3 && go < 1) for (int i = 0; i < 6; i++) for (int j = 0; j < 9; j++) {
            double x = (i - 2.5) / 6 * WIDE, y = (j - 4) / 9.0 * TALL, late = 0.35 * (8 - j) / 8 + 0.1 * Math.abs(Math.sin(i * 12.9 + j * 78.2)), q = seg(go, late, late + 0.5), w = Math.sin(Math.PI * q);
            V from = new V(-0.21, 0.13, 0.61).add(x, y, 0), a = new V(Math.cos(i + j * 2.1 + t * 6), Math.sin(i * 1.7 + j + t * 6), Math.sin(i * 3.1 + j * 1.3));
            boolean apple = Math.hypot(i - 2.5, (j - 4) * 0.8) < 1.7;
            o.cube(from.to(crown.add(a.mul(0.05)), q).add(a.mul(0.17 * w)), WIDE / 6 * (1 - 0.35 * q), apple ? (i + j) % 2 == 0 ? 0xF4CE3C : 0xD89418 : (i + j) % 5 == 0 ? 0xE0C890 : CREAM);
        }
        double born = seg(t, 2.25, 2.7);
        if (born > 0) for (int i = 0; i < 4; i++) {
            double open = born * (1 - seg(t, 3.4, 3.65)), a = (i - 1.5) * 0.42 * open;
            // First the own eyes, then everybody.
            Lie l = show.roll(Math.PI * seg(t, 2.95, 3.3)).spin(a);
            V pivot = crown.add(0, -TALL * 0.55, 0);
            one(o, 1 + i, pivot.add(l.up.mul(TALL * 0.55 + 0.03 * Math.sin(t * 6 + i) * open)).add(l.face.mul((i - 1.5) * 0.004)).to(pr, home).add(0, 0.1 * Math.sin(Math.PI * home), 0), l.to(base, home), i * 13);
        }
        double burst = line(t, 2.3, 3.0);
        if (burst > 0 && burst < 1) for (int i = 0; i < 22; i++) {
            double a = i * 2.4, up = Math.sin(i * 1.9);
            o.cube(crown.add(new V(Math.cos(a), up, Math.sin(a) * 0.6).mul(0.5 * Math.sqrt(burst))).add(0, -0.25 * burst * burst, 0), 0.026 * (1 - burst), i % 3 == 0 ? WHITE : i % 3 == 1 ? GOLD : VIOLET);
        }
    }

    private TrickMoves() {}
}

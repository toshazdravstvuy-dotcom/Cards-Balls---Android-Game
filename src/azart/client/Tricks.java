package azart.client;

import azart.engine.Batch;
import azart.engine.Game;
import azart.engine.Gl;
import azart.engine.SoundEvent;
import azart.engine.SoundEvents;

/** Tricks with the deck. The cards do them all by themselves in the air. */
final class Tricks {
    private static final float SW = 14 * 110, SH = 4 * 166;
    private static final int CARDS = 64;
    /** Moments and sounds: r riffle, w whoosh, s snap, m a little bell. */
    private static final String[] CUES = {"0.55r 1.7w 2.75r 3.2s", "0.5r 1.0r 2.6w 2.95s", "0.55r 1.15r 1.7r 3.15s", "0.4s 0.7w 1.4w 2.1w 3.0s", "0.5s 0.95r 1.45r 2.0s 2.55r 3.7s", "0.3s 0.6w 1.5w 2.0m 2.6w 3.3s",
            "0.35r 1.15r 2.05r 3.0r 3.8s", "0.5r 0.9w 1.4r 2.0w 2.6r 3.5s", "0.5w 1.0w 1.5w 2.1s 2.6s 3.1s", "0.6s 0.9w 1.2s 1.8s 2.1w 2.4s 3.0s 3.3w 3.6s 4.6s", "0.4r 1.0w 1.8w 2.6w 3.3r 4.4s", "0.3s 1.3m 1.5w 2.3m 2.4s 3.0w 4.0s"};
    private static int now = -1;
    private static long since;
    private static double heard;

    static void begin(int n) {
        now = n;
        since = System.nanoTime();
        heard = -0.01;
    }

    static void stop() { now = -1; }

    static boolean on() { return now >= 0; }

    private static void cues(double to) {
        for (String c : CUES[now].split(" ")) {
            double at = Double.parseDouble(c.substring(0, c.length() - 1));
            if (at <= heard || at > to) continue;
            SoundEvent s = switch (c.charAt(c.length() - 1)) {
                case 'r' -> new SoundEvent("trick/riffle");
                case 'w' -> new SoundEvent("trick/whoosh");
                case 's' -> new SoundEvent("trick/snap");
                default -> SoundEvents.AMETHYST_BLOCK_CHIME;
            };
            Game.play(s, 0.92f + (float) Math.random() * 0.16f, 0.5f);
        }
        heard = to;
    }

    /** Over the window that has been drawn already. */
    static void draw() {
        if (now < 0) return;
        double t = (System.nanoTime() - since) / 1e9;
        if (t >= TrickMoves.TIME[now]) {
            now = -1;
            return;
        }
        cues(t);
        Batch.flush();
        Gl.clearDepth();
        double aspect = Math.max(0.5, Game.width / (double) Game.height), top = 0.05 * Math.tan(Math.toRadians(19));
        Gl.deep(top * aspect, top, 0.05, 20, 0, 0.14, -2.35);
        Batch.use("entity/cards.png");
        V[] h = TrickMoves.hands(now, t);
        V r = TrickMoves.reach(h[0], 1), l = TrickMoves.reach(h[1], -1);
        Paint p = new Paint();
        TrickMoves.cards(now, t, r, l, p);
        // Behind everything that flies there is a trail of cubes.
        for (int k = 1; k <= 4 && t > k * 0.03; k++) {
            Paint was = new Paint();
            was.blind = true;
            V[] o = TrickMoves.hands(now, t - k * 0.03);
            TrickMoves.cards(now, t - k * 0.03, r.add(o[0].sub(h[0])), l.add(o[1].sub(h[1])), was);
            for (int i = 0; i < CARDS; i++) if (p.at[i] != null && was.at[i] != null && was.at[i].sub(p.at[i]).length() > 0.02 * k)
                for (int side = -1; side <= 1; side += 2) p.cube(was.at[i].add(was.up[i].mul(side * TrickMoves.TALL * 0.45)), 0.022 * (1 - k / 5.0), (i + k) % 2 == 0 ? 0xF0C860 : 0x9A86C8);
        }
        Batch.flush();
    }

    private static final class Paint implements TrickMoves.Out {
        final V[] at = new V[CARDS], up = new V[CARDS];
        /** Only remembers the places. */
        boolean blind;

        private static void corner(V p, float u, float v, int c, float k) {
            // Seen from the front: what is right for the one who shows it is left here.
            Batch.corner((float) -p.x(), (float) p.y(), (float) p.z(), u / SW, v / SH, (c >> 16 & 255) / 255f * k, (c >> 8 & 255) / 255f * k, (c & 255) / 255f * k, 1);
        }

        private static void quad(V a, V b, V c, V d, float u0, float v0, float u1, float v1, int color, float k) {
            corner(a, u0, v0, color, k);
            corner(b, u1, v0, color, k);
            corner(c, u1, v1, color, k);
            corner(d, u0, v1, color, k);
        }

        private static void picture(V p, V right, V up, int code) {
            int c = code < 0 ? 13 : code % 13, r = code < 0 ? 2 : code / 13;
            float u = c * 110 + 1, v = r * 166 + 1;
            quad(p.sub(right).add(up), p.add(right).add(up), p.add(right).sub(up), p.sub(right).sub(up), u, v, u + 108, v + 164, 0xFFFFFF, 1);
        }

        @Override
        public void card(int id, V p, V up, V face, int code, double thick) {
            at[id] = p;
            this.up[id] = up;
            if (blind) return;
            V r = face.cross(up).mul(TrickMoves.WIDE / 2), u = up.mul(TrickMoves.TALL / 2), f = face.mul(Math.max(thick, 0.0008) / 2);
            picture(p.add(f), r, u, code);
            picture(p.sub(f), r.mul(-1), u, -1);
            if (thick <= 0) return;
            V x = r.mul(0.97), y = u.mul(0.97);
            for (int i = -1; i <= 1; i += 2) {
                V o = p.add(x.mul(i));
                plain(o.sub(y).sub(f), o.add(y).sub(f), o.add(y).add(f), o.sub(y).add(f), 0xE6D4A4, 0.85f);
                o = p.add(y.mul(i));
                plain(o.sub(x).sub(f), o.add(x).sub(f), o.add(x).add(f), o.sub(x).add(f), 0xEEDCAE, 0.9f);
            }
        }

        /** The empty cell of the sheet is white. */
        private static void plain(V a, V b, V c, V d, int color, float k) { quad(a, b, c, d, 1470, 540, 1500, 580, color, k); }

        @Override
        public void cube(V p, double size, int color) {
            if (blind || size < 0.002) return;
            double h = size / 2;
            for (int k = 0; k < 3; k++) for (int i = -1; i <= 1; i += 2) {
                V o = k == 0 ? new V(h * i, 0, 0) : k == 1 ? new V(0, h * i, 0) : new V(0, 0, h * i), a = k == 0 ? new V(0, h, 0) : new V(h, 0, 0), c = k == 2 ? new V(0, h, 0) : new V(0, 0, h), q = p.add(o);
                plain(q.sub(a).sub(c), q.add(a).sub(c), q.add(a).add(c), q.sub(a).add(c), color, 1);
            }
        }
    }

    private Tricks() {}
}

package azart.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Balls on a billiard table, in points of its picture: 1280 by 720. The server and the window count the same shot in the same steps,
 * so only the shot itself is sent and not the way of the balls.
 */
public final class Pool {
    public static final double R = 17, LEFT = 74, RIGHT = 1206, TOP = 74, BOTTOM = 646, FAST = 2300;
    public static final double STEP = 1 / 240.0, SPOT_X = 357, FOOT_X = 890, MID_Y = 360;
    public static final double[][] POCKETS = {{66, 66}, {640, 48}, {1214, 66}, {66, 654}, {640, 672}, {1214, 654}};
    /** A ball is gone when its middle is so near to a pocket. */
    private static final double[] MOUTH = {40, 36, 40, 40, 36, 40};
    /** Ends of the cushions: a ball between them is on its way into a pocket. */
    private static final double[][] JAWS = {{118, TOP}, {596, TOP}, {684, TOP}, {1162, TOP}, {118, BOTTOM}, {596, BOTTOM}, {684, BOTTOM}, {1162, BOTTOM}, {LEFT, 118}, {LEFT, 602}, {RIGHT, 118}, {RIGHT, 602}};
    private static final double SLOW = 190, DRAG = 0.34, BOUNCE = 0.8, HIT = 0.95;

    /** Places of all balls, 0 is the white one; the third number tells whether it is still there. */
    public final double[] x = new double[16], y = new double[16], vx = new double[16], vy = new double[16];
    public final boolean[] on = new boolean[16];
    /** What has happened since the shot: the first ball the white one has touched, and those that have fallen, in order. */
    public int first = -1, cushions, hits;
    public double loud;
    public final List<Integer> down = new ArrayList<>();

    public Pool copy() {
        Pool p = new Pool();
        for (int i = 0; i < 16; i++) {
            p.x[i] = x[i];
            p.y[i] = y[i];
            p.on[i] = on[i];
        }
        return p;
    }

    /** Whole numbers for the network: a tenth of a point each. Both sides begin a shot from these. */
    public int[] save() {
        int[] a = new int[32];
        for (int i = 0; i < 16; i++) {
            a[i * 2] = on[i] ? (int) Math.round(x[i] * 10) : -1;
            a[i * 2 + 1] = on[i] ? (int) Math.round(y[i] * 10) : -1;
        }
        return a;
    }

    public static Pool load(int[] a) {
        Pool p = new Pool();
        for (int i = 0; i < 16 && i * 2 + 1 < a.length; i++) {
            p.on[i] = a[i * 2] >= 0;
            p.x[i] = a[i * 2] / 10.0;
            p.y[i] = a[i * 2 + 1] / 10.0;
        }
        return p;
    }

    // ---- racks ----

    private void put(int ball, double px, double py) {
        on[ball] = true;
        x[ball] = px;
        y[ball] = py;
        vx[ball] = vy[ball] = 0;
    }

    /** The triangle: the eight in the middle, one of each kind in the corners behind. */
    public static Pool eight(Random r) {
        List<Integer> full = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7)), half = new ArrayList<>(List.of(9, 10, 11, 12, 13, 14, 15));
        java.util.Collections.shuffle(full, r);
        java.util.Collections.shuffle(half, r);
        int[] at = new int[15];
        at[4] = 8;
        at[10] = full.remove(0);
        at[14] = half.remove(0);
        List<Integer> rest = new ArrayList<>(full);
        rest.addAll(half);
        java.util.Collections.shuffle(rest, r);
        for (int i = 0; i < 15; i++) if (at[i] == 0) at[i] = rest.remove(0);
        return rack(at, new int[]{1, 2, 3, 4, 5}, r);
    }

    /** The diamond: the one in front, the nine in the middle. */
    public static Pool nine(Random r) {
        List<Integer> rest = new ArrayList<>(List.of(2, 3, 4, 5, 6, 7, 8));
        java.util.Collections.shuffle(rest, r);
        int[] at = new int[9];
        for (int i = 0; i < 9; i++) at[i] = i == 0 ? 1 : i == 4 ? 9 : rest.remove(0);
        return rack(at, new int[]{1, 2, 3, 2, 1}, r);
    }

    private static Pool rack(int[] at, int[] rows, Random r) {
        Pool p = new Pool();
        int n = 0;
        double far = R * 2 + 0.6;
        for (int row = 0; row < rows.length; row++) for (int i = 0; i < rows[row]; i++)
            p.put(at[n++], FOOT_X + row * far * 0.8661 + r.nextDouble() * 0.3, MID_Y + (i - (rows[row] - 1) / 2.0) * far + r.nextDouble() * 0.3);
        p.put(0, SPOT_X, MID_Y);
        return p;
    }

    /** Is there room for a ball? */
    public boolean free(double px, double py, int but) {
        if (px < LEFT + R || px > RIGHT - R || py < TOP + R || py > BOTTOM - R) return false;
        for (int i = 0; i < 16; i++) if (i != but && on[i] && sq(x[i] - px) + sq(y[i] - py) < sq(R * 2 + 0.2)) return false;
        for (int i = 0; i < 6; i++) if (sq(POCKETS[i][0] - px) + sq(POCKETS[i][1] - py) < sq(MOUTH[i] + 4)) return false;
        return true;
    }

    /** Puts a ball back on its spot, or as near behind it as there is room. */
    public void spot(int ball) {
        double sx = ball == 0 ? SPOT_X : FOOT_X;
        for (int i = 0; i < 60; i++) for (int s = 1; s >= -1; s -= 2) if (free(sx + i * 6 * s, MID_Y, ball)) {
            put(ball, sx + i * 6 * s, MID_Y);
            return;
        }
        put(ball, sx, MID_Y + R * 3);
    }

    public void place(double px, double py) { put(0, px, py); }

    // ---- motion ----

    private static double sq(double a) { return a * a; }

    /** @param power 0 to 1 */
    public void shoot(double dx, double dy, double power) {
        first = -1;
        cushions = hits = 0;
        down.clear();
        double l = Math.sqrt(dx * dx + dy * dy), v = FAST * Math.max(0.03, Math.min(1, power));
        if (l < 1e-9) return;
        vx[0] = dx / l * v;
        vy[0] = dy / l * v;
    }

    public boolean moves() {
        for (int i = 0; i < 16; i++) if (on[i] && (vx[i] != 0 || vy[i] != 0)) return true;
        return false;
    }

    /** One step of time. The louder the hardest blow in it, the larger {@link #loud}. */
    public void step() {
        loud = 0;
        for (int i = 0; i < 16; i++) {
            if (!on[i] || vx[i] == 0 && vy[i] == 0) continue;
            double v = Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i]), n = v - (SLOW + DRAG * v) * STEP;
            if (n < 4) {
                vx[i] = vy[i] = 0;
                continue;
            }
            vx[i] *= n / v;
            vy[i] *= n / v;
            x[i] += vx[i] * STEP;
            y[i] += vy[i] * STEP;
        }
        for (int i = 0; i < 16; i++) if (on[i]) for (int j = i + 1; j < 16; j++) {
            if (!on[j]) continue;
            double dx = x[j] - x[i], dy = y[j] - y[i], d = dx * dx + dy * dy;
            if (d >= 4 * R * R || d < 1e-9) continue;
            d = Math.sqrt(d);
            dx /= d;
            dy /= d;
            double over = (2 * R - d) / 2 + 1e-6, near = (vx[i] - vx[j]) * dx + (vy[i] - vy[j]) * dy;
            x[i] -= dx * over;
            y[i] -= dy * over;
            x[j] += dx * over;
            y[j] += dy * over;
            if (near <= 0) continue;
            double p = near * (1 + HIT) / 2;
            vx[i] -= p * dx;
            vy[i] -= p * dy;
            vx[j] += p * dx;
            vy[j] += p * dy;
            hits++;
            loud = Math.max(loud, near);
            if (i == 0 && first < 0) first = j;
        }
        for (int i = 0; i < 16; i++) if (on[i]) wall(i);
    }

    private void wall(int i) {
        for (int k = 0; k < 6; k++) if (sq(x[i] - POCKETS[k][0]) + sq(y[i] - POCKETS[k][1]) < sq(MOUTH[k])) {
            fall(i);
            return;
        }
        if (x[i] > LEFT + R && x[i] < RIGHT - R && y[i] > TOP + R && y[i] < BOTTOM - R) return;
        boolean wide = x[i] >= 118 && x[i] <= 596 || x[i] >= 684 && x[i] <= 1162, high = y[i] >= 118 && y[i] <= 602;
        if (wide && y[i] < TOP + R) {
            y[i] = TOP + R;
            if (vy[i] < 0) bounce(i, 0, 1);
        }
        if (wide && y[i] > BOTTOM - R) {
            y[i] = BOTTOM - R;
            if (vy[i] > 0) bounce(i, 0, -1);
        }
        if (high && x[i] < LEFT + R) {
            x[i] = LEFT + R;
            if (vx[i] < 0) bounce(i, 1, 0);
        }
        if (high && x[i] > RIGHT - R) {
            x[i] = RIGHT - R;
            if (vx[i] > 0) bounce(i, -1, 0);
        }
        for (double[] j : JAWS) {
            double dx = x[i] - j[0], dy = y[i] - j[1], d = dx * dx + dy * dy;
            if (d >= R * R || d < 1e-9) continue;
            d = Math.sqrt(d);
            x[i] = j[0] + dx / d * R;
            y[i] = j[1] + dy / d * R;
            if (vx[i] * dx + vy[i] * dy < 0) bounce(i, dx / d, dy / d);
        }
        // Behind the cushions there is nothing but pockets.
        if (x[i] < 52 || x[i] > 1228 || y[i] < 46 || y[i] > 674) fall(i);
    }

    private void bounce(int i, double nx, double ny) {
        double v = vx[i] * nx + vy[i] * ny;
        vx[i] -= v * (1 + BOUNCE) * nx;
        vy[i] -= v * (1 + BOUNCE) * ny;
        cushions++;
        loud = Math.max(loud, -v * 0.6);
    }

    private void fall(int i) {
        on[i] = false;
        vx[i] = vy[i] = 0;
        down.add(i);
        loud = Math.max(loud, 700);
    }

    /** To the end of the shot. @return ticks of the game it takes */
    public int run() {
        int n = 0;
        while (moves() && n < 240 * 25) {
            step();
            n++;
        }
        for (int i = 0; i < 16; i++) vx[i] = vy[i] = 0;
        return n / 12 + 1;
    }

    // ---- the line that helps to aim ----

    /**
     * Where the balls would go. @param far length of the way that is shown
     *
     * @return pieces of lines: whose, from x, from y, to x, to y. 0 is the white ball, otherwise the number of the one it hits
     */
    public List<double[]> line(double dx, double dy, double far) {
        Pool p = copy();
        p.shoot(dx, dy, 0.55);
        List<double[]> l = new ArrayList<>();
        double[] fx = p.x.clone(), fy = p.y.clone(), dirX = p.vx.clone(), dirY = p.vy.clone();
        double left = far, other = far * 0.55;
        int hit = -1;
        for (int n = 0; n < 240 * 8 && (left > 0 || hit >= 0 && other > 0); n++) {
            double ox = p.x[0], oy = p.y[0];
            double bx = hit < 0 ? 0 : p.x[hit], by = hit < 0 ? 0 : p.y[hit];
            p.step();
            if (hit < 0 && p.first >= 0) {
                hit = p.first;
                bx = p.x[hit];
                by = p.y[hit];
                fx[hit] = bx;
                fy[hit] = by;
                dirX[hit] = p.vx[hit];
                dirY[hit] = p.vy[hit];
                left = Math.min(left, far * 0.3);
            }
            if (left > 0 && p.on[0]) {
                left -= Math.sqrt(sq(p.x[0] - ox) + sq(p.y[0] - oy));
                if (turned(p, 0, dirX, dirY) || left <= 0) {
                    l.add(new double[]{0, fx[0], fy[0], p.x[0], p.y[0]});
                    fx[0] = p.x[0];
                    fy[0] = p.y[0];
                    dirX[0] = p.vx[0];
                    dirY[0] = p.vy[0];
                }
            } else if (left > 0) {
                l.add(new double[]{0, fx[0], fy[0], ox, oy});
                left = 0;
            }
            if (hit >= 0 && other > 0) {
                if (!p.on[hit]) {
                    l.add(new double[]{hit, fx[hit], fy[hit], bx, by});
                    other = 0;
                    continue;
                }
                other -= Math.sqrt(sq(p.x[hit] - bx) + sq(p.y[hit] - by));
                if (turned(p, hit, dirX, dirY) || other <= 0) {
                    l.add(new double[]{hit, fx[hit], fy[hit], p.x[hit], p.y[hit]});
                    fx[hit] = p.x[hit];
                    fy[hit] = p.y[hit];
                    dirX[hit] = p.vx[hit];
                    dirY[hit] = p.vy[hit];
                }
            }
            if (!p.moves()) break;
        }
        return l;
    }

    private static boolean turned(Pool p, int i, double[] dx, double[] dy) {
        double a = Math.sqrt(sq(p.vx[i]) + sq(p.vy[i])), b = Math.sqrt(sq(dx[i]) + sq(dy[i]));
        return a > 0 && b > 0 && (p.vx[i] * dx[i] + p.vy[i] * dy[i]) / a / b < 0.9995;
    }

    // ---- the other player ----

    /** @param want balls that may be hit first @param prize how good this end of a shot is */
    public interface Judge { double prize(Pool after); }

    /**
     * Looks for a shot: straight ones into every pocket, then over a cushion, then anything that touches the right ball.
     *
     * @return direction and power
     */
    public double[] think(List<Integer> want, Judge judge, Random r) {
        double[] best = null;
        double most = -1e9;
        List<double[]> tries = new ArrayList<>();
        for (int b : want) for (int k = 0; k < 6; k++) {
            double px = POCKETS[k][0] - x[b], py = POCKETS[k][1] - y[b], d = Math.sqrt(px * px + py * py);
            // The place of the white ball at the moment of the blow.
            double gx = x[b] - px / d * 2 * R, gy = y[b] - py / d * 2 * R, dx = gx - x[0], dy = gy - y[0], l = Math.sqrt(dx * dx + dy * dy);
            if (l < 1 || (dx * px + dy * py) / l / d < 0.12) continue;
            for (double w : new double[]{0.28, 0.45, 0.7}) tries.add(new double[]{dx / l, dy / l, w});
        }
        for (int b : want) {
            // Straight at it, and over each cushion.
            double[][] at = {{x[b], y[b]}, {2 * (LEFT + R) - x[b], y[b]}, {2 * (RIGHT - R) - x[b], y[b]}, {x[b], 2 * (TOP + R) - y[b]}, {x[b], 2 * (BOTTOM - R) - y[b]}};
            for (int i = 0; i < at.length; i++) {
                double dx = at[i][0] - x[0], dy = at[i][1] - y[0], l = Math.sqrt(dx * dx + dy * dy);
                tries.add(new double[]{dx / l, dy / l, 0.3 + 0.12 * Math.min(i, 1) + r.nextDouble() * 0.2});
            }
        }
        if (tries.size() > 260) java.util.Collections.shuffle(tries, r);
        for (int i = 0; i < Math.min(260, tries.size()); i++) {
            double[] t = tries.get(i);
            Pool p = copy();
            p.shoot(t[0], t[1], t[2]);
            p.run();
            double v = judge.prize(p) + r.nextDouble() * 0.3;
            if (v > most) {
                most = v;
                best = t;
            }
        }
        if (best != null) return best;
        double a = r.nextDouble() * Math.PI * 2;
        return new double[]{StrictMath.cos(a), StrictMath.sin(a), 0.5};
    }

    /** A hand that trembles. @param skill 0 to 1 */
    public static double[] miss(double[] shot, double skill, Random r) {
        double a = r.nextGaussian() * (0.0035 + 0.032 * (1 - skill) * (1 - skill)), c = StrictMath.cos(a), s = StrictMath.sin(a);
        return new double[]{shot[0] * c - shot[1] * s, shot[0] * s + shot[1] * c, Math.max(0.08, Math.min(1, shot[2] * (1 + r.nextGaussian() * 0.12 * (1 - skill))))};
    }

    public Pool() {}
}

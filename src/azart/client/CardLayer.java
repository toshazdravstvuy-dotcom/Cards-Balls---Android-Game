package azart.client;

import azart.engine.*;


import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** Cards that fly, slide and turn over with a trail of small squares. Both windows, the tables of the casino and the pocket deck, use it. */
final class CardLayer {
    /** The same cards in three sizes, 656, 328 and 164 pixels high: a small one would twinkle if it were made out of a large one. */
    static final ResourceLocation[] CARDS = {Game.rl("textures/gui/cards.png"), Game.rl("textures/gui/cards_half.png"), Game.rl("textures/gui/cards_quarter.png")};
    /** Cards are drawn on a grid of 108 by 164, around each one there is a border of one. */
    private static final int CW = 108, CH = 164, SHEET_W = 14 * (CW + 2), SHEET_H = 4 * (CH + 2);
    private static final long FLY = 420, FLIP = 460, GONE = 380;
    private static final int GOLD = 0xF0C860, BACK = 0x9A86C8;

    /** A card on its way or at its place. Places are points of the canvas. */
    private static final class Lying {
        int id, code, shown;
        float sx, sy, sa, sh, x, y, a, h;
        long born, flip, gone;
        double lastX, lastY;

        float way(long now) { return smooth((now - born) / (float) FLY); }

        float cx(long now) { return sx + (x - sx) * way(now); }

        float cy(long now) {
            float q = way(now);
            // It rises a little on the way.
            return sy + (y - sy) * q - (float) Math.sin(q * Math.PI) * Math.min(14, Math.abs(x - sx) + Math.abs(y - sy)) * 0.55f;
        }

        float ca(long now) { return sa + (a - sa) * way(now); }

        float ch(long now) { return sh + (h - sh) * way(now); }

        /** Starts a new way from where it is now. */
        void from(long now) {
            float a0 = cx(now), a1 = cy(now), a2 = ca(now), a3 = ch(now);
            sx = a0;
            sy = a1;
            sa = a2;
            sh = a3;
            born = now;
        }
    }

    private static final class Voxel {
        float x, y, vx, vy, size;
        int color;
        long born, life;
    }

    private final List<Lying> cards = new ArrayList<>();
    private final List<Voxel> voxels = new ArrayList<>();
    /** For columns of cards: the suit stands beside the rank, and there are no shadows that would add up. */
    boolean columns;
    private long voxelAt;
    private boolean voxelNow;

    static float smooth(float q) {
        q = Math.max(0, Math.min(1, q));
        return q * q * (3 - 2 * q);
    }

    private static long now() { return System.currentTimeMillis(); }

    boolean has(int id) {
        for (Lying l : cards) if (l.id == id && l.gone == 0) return true;
        return false;
    }

    /**
     * New picture: eight numbers for each card, which are id, code (-1 closed), x, y, angle, height and the place it comes from.
     *
     * @param pull how far cards that are not there any more fly to the exit
     */
    void see(List<float[]> all, float exitX, float exitY, float pull) {
        long now = now();
        Set<Integer> here = new HashSet<>();
        List<Lying> order = new ArrayList<>();
        for (float[] c : all) {
            int id = (int) c[0], code = (int) c[1];
            float x = c[2], y = c[3], a = c[4], h = c[5];
            here.add(id);
            Lying l = null;
            for (Lying o : cards) if (o.id == id && o.gone == 0) l = o;
            if (l == null) {
                l = new Lying();
                l.id = id;
                l.sx = c[6];
                l.sy = c[7];
                l.sa = -140;
                l.sh = h * 0.72f;
                l.shown = -1;
                l.code = code;
                l.born = now;
                // A card that may be seen comes closed as well and is turned at its place.
                l.flip = code >= 0 ? now + FLY - 60 : 0;
            } else {
                if (l.x != x || l.y != y || l.a != a || l.h != h) l.from(now);
                if (l.code != code) {
                    l.code = code;
                    l.flip = l.born == now ? now + 120 : now;
                }
            }
            l.x = x;
            l.y = y;
            l.a = a;
            l.h = h;
            order.add(l);
        }
        for (Lying l : cards) if (!here.contains(l.id)) {
            if (l.gone == 0) {
                l.gone = now;
                l.from(now);
                l.x = l.sx + (exitX - l.sx) * pull;
                l.y = exitY;
                l.a = l.sa + 70;
                l.h = l.sh * 0.8f;
            }
            order.add(0, l);
        }
        cards.clear();
        cards.addAll(order);
    }

    void clear() { cards.clear(); }

    /** This card is in the hand and goes with it at once. */
    void hold(int id, float x, float y) {
        for (Lying l : cards) if (l.id == id && l.gone == 0) {
            l.sx = l.x = x;
            l.sy = l.y = y;
        }
    }

    /** The upper one of these cards under the cursor or -1. */
    int at(double mx, double my, Set<Integer> which) {
        long now = now();
        for (int i = cards.size() - 1; i >= 0; i--) {
            Lying l = cards.get(i);
            if (l.gone != 0 || l.way(now) < 1) continue;
            double t = Math.toRadians(-l.a), dx = mx - l.x, dy = my - l.y, x = dx * Math.cos(t) - dy * Math.sin(t), y = dx * Math.sin(t) + dy * Math.cos(t);
            // A lifted card does not slip away from the cursor.
            if (Math.abs(x) > l.h * CW / CH / 2 || y < -l.h / 2 - (which.contains(l.id) ? 4 : 0) || y > l.h / 2) continue;
            return which.contains(l.id) ? l.id : -1;
        }
        return -1;
    }

    /**
     * @param up   how far a card is lifted, by its id
     * @param glow color of the frame around it with the opacity, or 0
     */
    void draw(GuiGraphics g, IntUnaryOperator up, IntUnaryOperator glow) {
        long now = now();
        // Trails do not depend on the number of frames.
        voxelNow = now - voxelAt > 14;
        if (voxelNow) voxelAt = now;
        for (int i = 0; i < cards.size(); i++) {
            Lying l = cards.get(i);
            card(g, l, now, i, l.gone == 0 ? up.applyAsInt(l.id) : 0, l.gone == 0 ? glow.applyAsInt(l.id) : 0);
        }
        cards.removeIf(l -> l.gone != 0 && now - l.gone > GONE);
    }

    private void card(GuiGraphics g, Lying l, long now, int z, float up, int glow) {
        float x = l.cx(now), y = l.cy(now), a = l.ca(now), h = l.ch(now), w = h * CW / CH, way = l.way(now);
        float q = l.flip == 0 || now < l.flip ? 0 : Math.min(1, (now - l.flip) / (float) FLIP);
        if (l.flip != 0 && q >= 0.5f) l.shown = l.code;
        if (q >= 1) l.flip = 0;
        float turn = smooth(q), wide = Math.abs((float) Math.cos(turn * Math.PI)), lift = (float) Math.sin(turn * Math.PI);
        // The trail of the flight: pale copies made of squares, and squares that stay in the air.
        if (way < 1 && way > 0) {
            for (int i = 1; i <= 4; i++) {
                long was = now - i * 34L;
                if (was < l.born) break;
                ghost(g, l.cx(was), l.cy(was), l.ca(was), w, h, l.gone != 0 && l.shown >= 0 ? 0xE2D4B8 : BACK, 0.30f - i * 0.06f, z);
            }
            if (voxelNow) for (int i = 0; i < 3; i++) voxel(x + rnd(w * 0.45f), y + rnd(h * 0.45f), (float) (l.lastX - x) * 0.18f, (float) (l.lastY - y) * 0.18f + rnd(0.3f), i == 0 ? GOLD : BACK, 460);
        }
        l.lastX = x;
        l.lastY = y;
        float alpha = l.gone == 0 ? 1 : 1 - Math.min(1, (now - l.gone) / (float) GONE);
        g.pose().pushPose();
        g.pose().translate(x, y - lift * 5, 20 + z * 0.4f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(a));
        g.pose().translate(0, -up, 0);
        float big = 1 + lift * 0.12f;
        g.pose().scale(big, big, 1);
        // The trail of the turn: columns of squares where the edge has been a moment ago.
        if (lift > 0.02f) {
            for (int i = 1; i <= 5; i++) {
                float was = smooth(Math.max(0, q - i * 0.05f)), e = Math.abs((float) Math.cos(was * Math.PI)) * w / 2;
                int al = (int) (120 * lift * (1 - i / 6f));
                for (int r = 0; r < 9; r++) {
                    float yy = -h / 2 + (r + 0.5f) * h / 9, s = 1.5f - i * 0.18f, off = ((r + i) % 2) * 0.8f;
                    int col = al << 24 | (r % 3 == 0 ? 0xFFF0C0 : turn < 0.5f ? BACK : GOLD);
                    square(g, -e - off, yy, s, col);
                    square(g, e + off, yy, s, col);
                }
            }
            if (voxelNow) {
                double rad = Math.toRadians(a);
                for (int i = 0; i < 4; i++) {
                    float side = i % 2 == 0 ? 1 : -1, ex = side * wide * w / 2, ey = rnd(h / 2);
                    float gx = (float) (ex * Math.cos(rad) - ey * Math.sin(rad)), gy = (float) (ex * Math.sin(rad) + ey * Math.cos(rad));
                    voxel(x + gx, y + gy - lift * 5, (float) (side * Math.cos(rad)) * (turn < 0.5f ? 0.4f : 0.9f), (float) (side * Math.sin(rad)) * 0.7f - 0.35f, i == 0 ? 0xFFFFFF : turn < 0.5f ? BACK : GOLD, 560);
                }
            }
        }
        g.pose().scale(Math.max(0.03f, wide), 1, 1);
        if (!columns || way < 1) g.fill(Math.round(-w / 2) + 1, Math.round(-h / 2) + 2, Math.round(w / 2) + 1, Math.round(h / 2) + 2, (int) (70 * alpha) << 24);
        if (glow != 0) g.fill(Math.round(-w / 2) - 1, Math.round(-h / 2) - 1, Math.round(w / 2) + 1, Math.round(h / 2) + 1, glow);
        g.setColor(1 - lift * 0.25f, 1 - lift * 0.25f, 1 - lift * 0.2f, alpha);
        face(g, l.shown, w, h);
        if (columns && l.shown >= 0 && l.shown % 13 != 0) {
            // The sign is taken out of the middle of the ace.
            g.pose().pushPose();
            g.pose().translate(-w / 2 + h * 0.255, -h / 2 + h * 0.115, 0.05);
            g.pose().scale(h * 0.15f / 50, h * 0.15f / 50, 1);
            g.blit(CARDS[1], -25, -25, 50, 50, 30f, l.shown / 13 * (CH + 2) + 58f, 50, 50, SHEET_W, SHEET_H);
            g.pose().popPose();
        }
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    /** @param code -1 for the back */
    static void face(GuiGraphics g, int code, float w, float h) {
        int col = code < 0 ? 13 : code % 13, row = code < 0 ? 2 : code / 13;
        float high = h * Canvas.pixels;
        ResourceLocation sheet = CARDS[high > 360 ? 0 : high > 180 ? 1 : 2];
        g.pose().pushPose();
        g.pose().scale(w / CW, h / CH, 1);
        g.blit(sheet, -CW / 2, -CH / 2, CW, CH, col * (CW + 2) + 1f, row * (CH + 2) + 1f, CW, CH, SHEET_W, SHEET_H);
        g.pose().popPose();
    }

    static void square(GuiGraphics g, float x, float y, float s, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-0.5f, -0.5f, 0);
        g.fill(0, 0, 1, 1, color);
        g.pose().popPose();
    }

    private static void ghost(GuiGraphics g, float x, float y, float a, float w, float h, int color, float alpha, int z) {
        if (alpha <= 0.02f) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 15 + z * 0.4f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(a));
        for (int i = 0; i < 5; i++) for (int j = 0; j < 7; j++) if ((i + j) % 2 == 0) square(g, (i - 2) * w / 5, (j - 3) * h / 7, w / 5.6f, (int) (alpha * 255) << 24 | color);
        g.pose().popPose();
    }

    private static float rnd(float r) { return (float) (Math.random() * 2 - 1) * r; }

    private void voxel(float x, float y, float vx, float vy, int color, long life) {
        if (voxels.size() > 500) return;
        Voxel v = new Voxel();
        v.x = x;
        v.y = y;
        v.vx = vx + rnd(0.25f);
        v.vy = vy + rnd(0.25f);
        v.size = 1.2f + (float) Math.random() * 1.4f;
        v.color = color;
        v.born = now();
        v.life = life;
        voxels.add(v);
    }

    /** The squares left in the air, drawn over everything on the table. */
    void trails(GuiGraphics g) {
        long now = now();
        voxels.removeIf(v -> now - v.born >= v.life);
        g.pose().pushPose();
        g.pose().translate(0, 0, 90);
        for (Voxel v : voxels) {
            float q = (now - v.born) / (float) v.life, a = (now - v.born) / 50f;
            square(g, v.x + v.vx * a * (1 - q * 0.4f), v.y + v.vy * a + 0.03f * a * a, v.size * (1 - q * 0.8f), (int) (230 * (1 - q)) << 24 | v.color);
        }
        g.pose().popPose();
    }
}

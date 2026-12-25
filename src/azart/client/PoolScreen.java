package azart.client;

import azart.Stage;
import azart.Sys;
import azart.engine.*;

import azart.game.Pool;
import azart.game.PoolMatch;
import azart.play.Net;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Billiards from above. The cue follows the mouse; with the left button it is drawn back and let go. */
public class PoolScreen extends Screen {
    private static final int W = Canvas.W, H = Canvas.H, TX = 40, TY = 0, TW = 400, TH = 225;
    private static final double S = 400 / 1280.0;
    private static final int GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890;
    private static final int[] COLORS = {0x386E46, 0x824834, 0x785C2C};
    private static final int[] INK = {0xFFF6F0DC, 0xFFF4C020, 0xFF2A62B4, 0xFFE02C30, 0xFF743AA4, 0xFFF47A20, 0xFF2A8A48, 0xFF96302E, 0xFF40404A, 0xFFF4C020, 0xFF2A62B4, 0xFFE02C30, 0xFF743AA4, 0xFFF47A20, 0xFF2A8A48, 0xFF96302E};
    private static final ResourceLocation TABLE = Game.rl("textures/gui/table_pool.png"), BALLS = Game.rl("textures/gui/pool_balls.png"), CUES = Game.rl("textures/gui/pool_cues.png");
    private static final String ID = Game.ID;
    /** How far the mouse goes back for the hardest blow, in points of the window. */
    private static final double PULL = 95;
    /** The cue the player likes; only he sees it. */
    private static int cue;

    private record Btn(double x, double y, double w, double h, Runnable act) {}

    private final List<Btn> buttons = new ArrayList<>();
    private final Canvas canvas = new Canvas();
    private final Help help = new Help();
    private CompoundTag t = new CompoundTag();
    private Pool table = new Pool();
    private int seen;
    private long seenAt, warned, wordAt;
    private double mx, my;
    private Component tip;
    private boolean silent;
    // The shot that is shown.
    private Pool run;
    private long runAt;
    private int done;
    private int[] shot = new int[4];
    private final double[] turned = new double[16];
    // The own shot.
    private double angle, downX, downY;
    private boolean pulling, put = true, sent;
    /** A finger turns the cue on the table; the force is pulled at the right edge. */
    private boolean turning;
    private double turnFrom, turnAngle;
    private static final int PULL_X = 446, PULL_Y = 24, PULL_W = 28, PULL_H = 196;
    /** After which shot the white ball has been put down. */
    private int placed = -1;
    private List<double[]> line = List.of();
    private double lineAngle = 9;

    public PoolScreen() { super(Component.translatable("screen." + ID + ".pool")); }

    private static long now() { return System.currentTimeMillis(); }

    private static Component tr(String key, Object... a) { return Component.translatable("pool." + ID + "." + key, a); }

    private static Component json(String s) {
        Component c = s.isEmpty() ? null : Component.Serializer.fromJson(s);
        return c == null ? Component.empty() : c;
    }

    // ---- news ----

    void see(CompoundTag n) {
        boolean plays = n.contains("balls");
        int word = t.getInt("pw");
        t = n;
        seenAt = now();
        help.see(n.getString("help"), n.getBoolean("new"));
        sent = false;
        if (!plays) {
            run = null;
            seen = 0;
            placed = -1;
            table = Pool.eight(new java.util.Random(8));
            return;
        }
        int shots = n.getInt("shots");
        if (shots > seen && n.getIntArray("before").length == 32) {
            shot = n.getIntArray("shot");
            run = Pool.load(n.getIntArray("before"));
            table = run.copy();
            runAt = seenAt + shot[3] * 50L;
            done = -1;
        } else if (run == null) {
            table = Pool.load(n.getIntArray("balls"));
            put = !n.getBoolean("hand") || placed == shots;
        }
        if (word != n.getInt("pw") || shots > seen) wordAt = seenAt;
        seen = shots;
        lineAngle = 9;
    }

    private boolean playing() { return t.contains("balls"); }

    private boolean mine() { return playing() && run == null && !t.getBoolean("moves") && t.getInt("winner") < 0 && t.getInt("turn") == t.getInt("me") && !sent; }

    private void play(String s, float pitch, float volume) { Game.play(SoundEvent.createVariableRangeEvent(Game.rl("pool." + s)), pitch, volume); }

    private void click() { Game.play(SoundEvents.UI_BUTTON_CLICK, 1, 0.4f); }

    /** The balls go their way in the same steps as on the server. */
    private void roll(long now) {
        if (run == null || now < runAt) return;
        if (done < 0) {
            run.shoot(shot[0] / 1e6, shot[1] / 1e6, shot[2] / 1000.0);
            play("cue", 0.95f + (float) Math.random() * 0.1f, 0.35f + 0.6f * shot[2] / 1000f);
            done = 0;
        }
        int want = (int) Math.min(240 * 25, (now - runAt) * 240 / 1000), fell = run.down.size(), rails = run.cushions;
        double loud = 0;
        while (done < want && run.moves()) {
            double[] ox = run.x.clone(), oy = run.y.clone();
            run.step();
            loud = Math.max(loud, run.loud);
            for (int i = 0; i < 16; i++) turned[i] += (run.x[i] - ox[i] + run.y[i] - oy[i]) * 0.02;
            done++;
        }
        table = run;
        if (run.down.size() > fell) play("pot", 0.95f + (float) Math.random() * 0.1f, 0.8f);
        else if (run.cushions > rails && loud < 500 && loud > 60) play("rail", 0.95f + (float) Math.random() * 0.1f, (float) Math.min(0.7, loud / 900));
        else if (loud > 25) play("hit", 0.92f + (float) Math.random() * 0.16f, (float) Math.min(1, 0.06 + loud / 1100));
        if (run.moves()) return;
        // The word of the server is the last one.
        run = null;
        wordAt = now;
        table = Pool.load(t.getIntArray("balls"));
        put = !t.getBoolean("hand");
        lineAngle = 9;
    }

    // ---- drawing ----

    private static double px(double x) { return TX + x * S; }

    private static double py(double y) { return TY + y * S; }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        canvas.fit();
        mx = canvas.x(mouseX);
        my = canvas.y(mouseY);
        long now = now();
        buttons.clear();
        tip = null;
        roll(now);
        canvas.begin(g);
        g.fill(0, 0, W, H, 0xF0120D0C);
        g.blit(TABLE, TX, TY, TW, TH, 0f, 0f, 1280, 720, 1280, 720);
        balls(g);
        if (playing()) {
            aim(g, now);
            bar(g, now);
            word(g, now);
        } else menu(g);
        help.mark(g, font, 462, 4, mx, my);
        help.draw(g, font, mx, my);
        if (help.open()) buttons.clear();
        else if (tip != null) Canvas.tip(g, font, List.of(tip), mx, my);
        g.pose().popPose();
    }

    private void write(GuiGraphics g, Component c, double x, double y, int color, float scale, int side) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c, side == 0 ? -font.width(c) / 2 : side > 0 ? -font.width(c) : 0, 0, color);
        g.pose().popPose();
    }

    private void fit(GuiGraphics g, Component c, double x, double y, double w, int color, int side) {
        float s = (float) Math.min(1, w / Math.max(1, font.width(c)));
        write(g, c, x, y + 4 - 4 * s, color, s, side);
    }

    private boolean over(double x, double y, double w, double h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | fill);
    }

    private static int light(int c) { return Math.min(255, (c >> 16 & 255) + 34) << 16 | Math.min(255, (c >> 8 & 255) + 34) << 8 | Math.min(255, (c & 255) + 34); }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component c, int color, boolean on, Runnable act) {
        frame(g, x, y, w, h, on ? over(x, y, w, h) ? light(color) : color : 0x2C2622);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        fit(g, c, x + w / 2.0, y + (h - 8) / 2.0, w - 8, on ? 0xFFFFFF : 0x7A6E64, 0);
        if (on) buttons.add(new Btn(x, y, w, h, act));
    }

    /** @param r half of the size */
    private void ball(GuiGraphics g, int i, double x, double y, double r, double turn, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        if (turn != 0) g.pose().mulPose(Axis.ZP.rotation((float) turn));
        g.pose().scale((float) (r / 32), (float) (r / 32), 1);
        g.setColor(1, 1, 1, alpha);
        g.blit(BALLS, -32, -32, 64, 64, i * 64f, 0f, 64, 64, 1024, 64);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private void balls(GuiGraphics g) {
        double r = Pool.R * S;
        for (int i = 0; i < 16; i++) if (table.on[i]) {
            // A shadow of three boxes.
            double x = px(table.x[i]) + 1.2, y = py(table.y[i]) + 1.8;
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.fill(-5, -3, 5, 3, 0x50000000);
            g.fill(-4, -5, 4, 5, 0x38000000);
            g.pose().popPose();
        }
        int[] want = t.getIntArray("want");
        boolean own = mine() && want.length < 15;
        long now = now();
        for (int i = 0; i < 16; i++) if (table.on[i]) {
            double x = px(table.x[i]), y = py(table.y[i]);
            if (own) for (int w : want) if (w == i) ring(g, x, y, r + 1.4 + Math.sin(now / 220.0) * 0.4, 0x90FFE890);
            ball(g, i, x, y, r, run == null ? 0 : turned[i], 1);
        }
    }

    private static void ring(GuiGraphics g, double x, double y, double r, int color) {
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10;
            CardLayer.square(g, (float) (x + Math.cos(a) * r), (float) (y + Math.sin(a) * r), 1, color);
        }
    }

    /** A row of small squares. */
    private static void dots(GuiGraphics g, double x0, double y0, double x1, double y1, int color, double from) {
        double dx = x1 - x0, dy = y1 - y0, l = Math.sqrt(dx * dx + dy * dy);
        for (double d = from; d < l; d += 5) CardLayer.square(g, (float) (x0 + dx / l * d), (float) (y0 + dy / l * d), 1.7f, color);
    }

    // ---- the shot ----

    private double power() {
        if (!pulling) return 0;
        if (Stage.touch) return Math.max(0, Math.min(1, (my - downY) / 120));
        double back = (downX - mx) * Math.cos(angle) + (downY - my) * Math.sin(angle);
        return Math.max(0, Math.min(1, back / PULL));
    }

    private void aim(GuiGraphics g, long now) {
        if (run != null) {
            // The other one aims, or the cue has just struck.
            if (now < runAt + 260) {
                double a = Math.atan2(shot[1], shot[0]), q = (runAt - now) / 50.0 / Math.max(1, shot[3]), back = now > runAt ? -6 * Math.min(1, (now - runAt) / 60.0) : shot[2] / 1000.0 * 60 * Math.sin(Math.PI * Math.min(1, (1 - q) * 1.0)) * (q > 0.12 ? 1 : q / 0.12);
                Pool p = Pool.load(t.getIntArray("before"));
                stick(g, px(p.x[0]), py(p.y[0]), a, back, t.getInt("turn") == t.getInt("me") && shot[3] == 0 ? cue : 1, now > runAt ? 1 - (now - runAt) / 260f : 1);
            }
            return;
        }
        if (!mine() || help.open()) return;
        double cx = px(table.x[0]), cy = py(table.y[0]);
        if (!put) {
            double x = (mx - TX) / S, y = (my - TY) / S;
            boolean ok = table.free(x, y, 0);
            if (over(TX, TY, TW, TH)) {
                table.on[0] = true;
                table.x[0] = Math.max(Pool.LEFT + Pool.R, Math.min(Pool.RIGHT - Pool.R, x));
                table.y[0] = Math.max(Pool.TOP + Pool.R, Math.min(Pool.BOTTOM - Pool.R, y));
                ring(g, px(table.x[0]), py(table.y[0]), 9, ok ? 0xFF80F0A0 : 0xFFFF6050);
            }
            return;
        }
        if (Stage.touch) {
            if (turning) angle = turnAngle + Math.atan2(my - cy, mx - cx) - turnFrom;
            if (angle != lineAngle) angle = Math.atan2(Math.sin(angle), Math.cos(angle));
        } else if (!pulling && over(TX - 20, TY - 20, TW + 40, TH + 25) && Math.hypot(mx - cx, my - cy) > 3) angle = Math.atan2(my - cy, mx - cx);
        double p = power();
        if (angle != lineAngle) {
            lineAngle = angle;
            // For a riddle the line is short, otherwise there would be nothing to guess.
            double a = Math.round(angle * 1e5) / 1e5;
            line = table.line(StrictMath.cos(a), StrictMath.sin(a), t.getInt("mode") == PoolMatch.Mode.TRICK.ordinal() ? 420 : 1700);
        }
        boolean first = true, touched = false;
        for (double[] l : line) {
            int who = (int) l[0];
            if (who != 0 && !touched) {
                touched = true;
                // The place of the white ball at the blow.
                ring(g, px(l[1] - 0), py(l[2]), 6.6, 0x60FFFFFF);
            }
            dots(g, px(l[1]), py(l[2]), px(l[3]), py(l[4]), who == 0 ? 0xD0FFFFFF : 0xC0000000 | INK[who] & 0xFFFFFF, first ? 9 : 3);
            first = false;
        }
        stick(g, cx, cy, angle, p * 60, cue, 1);
        if (Stage.touch) force(g, now, p);
        else if (pulling) {
            // How hard it will be.
            int h = (int) Math.round(180 * p);
            frame(g, 446, 22, 12, 186, 0x1A1412);
            for (int i = 0; i < h; i += 2) g.fill(449, 204 - i, 455, 206 - i, 0xFF000000 | (int) (90 + 165 * i / 180.0) << 16 | (int) (200 - 150 * i / 180.0) << 8 | 60);
            write(g, Component.literal(Math.round(p * 100) + "%"), 452, 212, p > 0.85 ? 0xFF7060 : TEXT, 0.75f, 0);
        }
    }

    /** The place at the right edge where the finger pulls the cue back. */
    private void force(GuiGraphics g, long now, double p) {
        frame(g, PULL_X, PULL_Y, PULL_W, PULL_H, 0x1A1412);
        int h = (int) Math.round((PULL_H - 6) * p);
        for (int i = 0; i < h; i += 2) g.fill(PULL_X + 3, PULL_Y + 3 + i, PULL_X + PULL_W - 3, PULL_Y + 5 + i, 0xFF000000 | (int) (90 + 165.0 * i / PULL_H) << 16 | (int) (200 - 150.0 * i / PULL_H) << 8 | 60);
        // A small cue that goes down with the finger.
        int y = PULL_Y + 5 + (int) Math.round(p * 90), x = PULL_X + PULL_W / 2;
        g.fill(x - 2, y, x + 2, y + 4, 0xFF5A90C0);
        g.fill(x - 2, y + 4, x + 2, y + 8, 0xFFF0E8D8);
        g.fill(x - 3, y + 8, x + 3, y + 60, 0xFFD6A860);
        g.fill(x - 4, y + 60, x + 4, y + 94, 0xFF6A3420);
        if (pulling) write(g, Component.literal(Math.round(p * 100) + "%"), PULL_X - 14, PULL_Y + 4, p > 0.85 ? 0xFF7060 : TEXT, 1, 0);
        else for (int i = 0; i < 3; i++) {
            int a = (int) (90 + 110 * Math.max(0, Math.sin(now / 260.0 - i)));
            for (int j = 0; j < 4; j++) g.fill(x - 5 + j, PULL_Y + PULL_H - 36 + i * 9 + j, x + 5 - j, PULL_Y + PULL_H - 35 + i * 9 + j, a << 24 | 0xF0C860);
        }
    }

    private void stick(GuiGraphics g, double x, double y, double a, double back, int kind, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 20);
        g.pose().mulPose(Axis.ZP.rotation((float) a));
        g.pose().translate(-back - 8, 0, 0);
        float s = 230 / 1136f;
        g.pose().scale(s, s, 1);
        g.setColor(0, 0, 0, 0.3f * alpha);
        g.blit(CUES, -1136, -16, 1136, 48, 0f, kind * 48f, 1136, 48, 1136, 192);
        g.setColor(1, 1, 1, alpha);
        g.blit(CUES, -1136, -24, 1136, 48, 0f, kind * 48f, 1136, 48, 1136, 192);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    // ---- under the table ----

    private void side(GuiGraphics g, int x, boolean own, int side) {
        boolean turn = t.getInt("winner") < 0 && (t.getInt("turn") == t.getInt("me")) == own;
        int mode = t.getInt("mode"), kind = t.getInt(own ? "kind_own" : "kind_foe"), score = t.getInt(own ? "score_own" : "score_foe"), x0 = side < 0 ? x : x - 150;
        frame(g, x0, 229, 150, 37, turn ? 0x3A2A18 : 0x1A1412);
        if (turn) g.fill(x0 + 1, 230, x0 + 149, 231, 0xFFF0C860);
        fit(g, own ? tr("you") : json(t.getString("foe")), side < 0 ? x0 + 6 : x0 + 144, 233, 96, turn ? GOLD : DIM, side);
        if (mode == PoolMatch.Mode.EIGHT.ordinal() && kind != PoolMatch.OPEN) {
            // Balls of this kind that are still on the table.
            int n = 0;
            for (int i = 0; i < 7; i++) {
                int b = (kind == PoolMatch.FULL ? 1 : 9) + i;
                ball(g, b, side < 0 ? x0 + 11 + i * 14 : x0 + 139 - i * 14, 253, 6, 0, table.on[b] ? 1 : 0.16f);
                if (!table.on[b]) n++;
            }
            ball(g, 8, side < 0 ? x0 + 111 : x0 + 39, 253, 6, 0, n == 7 ? 1 : 0.16f);
        } else {
            Component c = mode == PoolMatch.Mode.EIGHT.ordinal() ? tr("open") : mode == PoolMatch.Mode.FREE.ordinal() ? tr("score_of", score, PoolMatch.GOAL) : tr("score", score);
            fit(g, c, side < 0 ? x0 + 6 : x0 + 144, 249, 138, TEXT, side);
        }
    }

    private void bar(GuiGraphics g, long now) {
        int mode = t.getInt("mode");
        boolean trick = mode == PoolMatch.Mode.TRICK.ordinal(), train = mode == PoolMatch.Mode.TRAIN.ordinal();
        if (trick || train) {
            frame(g, 4, 229, 150, 37, 0x1A1412);
            fit(g, tr("mode." + mode), 10, 233, 138, GOLD, -1);
            fit(g, train ? tr("score", t.getInt("score_own")) : tr("level." + t.getInt("level")), 10, 249, 138, TEXT, -1);
            if (train) button(g, 326, 238, 150, 20, tr("stop"), COLORS[1], !t.getBoolean("moves"), () -> Net.act(Net.BUTTON, 0, "60"));
        } else {
            side(g, 4, true, -1);
            side(g, 476, false, 1);
        }
        if (t.getInt("hurry") > 0 && run == null) {
            long left = Math.max(0, t.getInt("hurry") / 20 - (now - seenAt) / 1000);
            write(g, Component.literal(String.valueOf(left)), 20, 200, left < 10 ? 0xFF7060 : DIM, 1.4f, 0);
        }
        // Four cues to choose from.
        button(g, 160, 238, 160, 20, tr("cue." + cue), 0x34261E, true, () -> cue = (cue + 1) % 4);
        if (over(160, 238, 160, 20)) tip = tr("cue_tip");
        // Balls that have gone, on the shelf at the right.
        if (mode != PoolMatch.Mode.EIGHT.ordinal() && !trick) {
            Set<Integer> gone = new TreeSet<>();
            for (int i = 1; i <= (mode == PoolMatch.Mode.NINE.ordinal() ? 9 : 15); i++) if (!table.on[i]) gone.add(i);
            int k = 0;
            for (int i : gone) ball(g, i, Stage.touch ? 14 : 468, 28 + k++ * 12, 5, 0, 1);
        }
    }

    private void word(GuiGraphics g, long now) {
        if (now - warned < 4000) {
            plate(g, tr("sure"), 24, 0xFF7060);
            return;
        }
        if (run != null) return;
        int w = t.getInt("winner");
        if (w >= 0) {
            boolean won = w == t.getInt("me");
            if (t.contains("note")) plate(g, json(t.getString("note")), 116, t.getInt("note_color"));
            plate(g, tr(t.getInt("mode") == PoolMatch.Mode.TRICK.ordinal() ? "word." + PoolMatch.WORDS[won ? 11 : 12] : won ? "won" : "lost"), 96, won ? 0x80F0A0 : 0xFF7060);
            return;
        }
        if (mine() && !put) plate(g, tr(Stage.touch ? "put_touch" : "put"), 8, 0x80F0A0);
        String k = PoolMatch.WORDS[Math.max(0, Math.min(PoolMatch.WORDS.length - 1, t.getInt("pw")))];
        if (!k.isEmpty() && now - wordAt < 2600 && t.getInt("shots") + 1 > 0) plate(g, tr("word." + k), 196, k.startsWith("foul") ? 0xFF7060 : GOLD);
        else if (mine() && put && t.getInt("shots") < 2 && !pulling) plate(g, tr(Stage.touch ? "how_touch" : "how"), 196, TEXT);
    }

    private void plate(GuiGraphics g, Component c, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        int w = Math.min(330, font.width(c) + 14);
        g.fill(240 - w / 2, y, 240 + w / 2, y + 14, 0xD8140E0C);
        fit(g, c, 240, y + 3, w - 8, color, 0);
        g.pose().popPose();
    }

    // ---- before the game ----

    private void menu(GuiGraphics g) {
        int mode = t.getInt("mode"), level = t.getInt("level");
        boolean train = mode == PoolMatch.Mode.TRAIN.ordinal(), trick = mode == PoolMatch.Mode.TRICK.ordinal();
        g.pose().pushPose();
        g.pose().translate(0, 0, 40);
        g.fill(TX, TY, TX + TW, TY + TH, 0x80000000);
        frame(g, 80, 12, 320, 200, 0x1E1613);
        g.fill(81, 13, 399, 34, 0xFF3A2418);
        write(g, title, 92, 20, GOLD, 1, -1);
        for (int i = 0; i < 5; i++) {
            int b = i, y = 44 + i * 24;
            button(g, 90, y, 130, 20, tr("mode." + i), i == mode ? COLORS[0] : 0x34261E, true, () -> Net.act(Net.BUTTON, 0, String.valueOf(40 + b)));
        }
        List<FormattedCharSequence> l = font.split(tr("about." + mode), 158);
        for (int i = 0; i < Math.min(7, l.size()); i++) g.drawString(font, l.get(i), 232, 46 + i * 11, TEXT);
        if (trick) for (int i = 0; i < 2; i++) {
            int b = i;
            button(g, 232 + i * 80, 140, 76, 20, tr("level." + i), i == level ? COLORS[2] : 0x34261E, true, () -> Net.act(Net.BUTTON, 0, String.valueOf(50 + b)));
        }
        else fit(g, train ? tr("with_none") : tr("with_guest"), 311, 146, 158, 0x80D0A0, 0);
        button(g, 150, 180, 180, 22, tr("start"), COLORS[0], true, () -> Net.act(Net.BUTTON, 1, "0"));
        if (t.contains("note")) fit(g, json(t.getString("note")), 240, Sys.WINDOW ? 232 : 244, 300, t.getInt("note_color"), 0);
        // On a phone the songs for this table are chosen right here.
        if (!Sys.WINDOW) button(g, 140, 217, 200, 20, Sys.songs() > 0 ? Component.translatable("azart.songs_n", Sys.songs()) : Component.translatable("azart.songs"), 0x34261E, true, Sys::pickSongs);
        g.pose().popPose();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (help.open() || button == 0) if (help.click(462, 4, mx, my)) {
            click();
            return true;
        }
        if (button == 1 && pulling) {
            pulling = false;
            return true;
        }
        if (button != 0) return true;
        for (Btn b : List.copyOf(buttons)) if (over(b.x, b.y, b.w, b.h)) {
            click();
            b.act.run();
            return true;
        }
        if (azart.Stage.touch) for (Btn b : List.copyOf(buttons)) if (Canvas.near(mx, my, b.x, b.y, b.w, b.h)) {
            click();
            b.act.run();
            return true;
        }
        if (!mine() || !over(0, 0, W, 228)) return true;
        if (!put && Stage.touch) {
            // The ball follows the finger and stays where it is let go.
            turning = true;
            return true;
        }
        if (Stage.touch) {
            if (Canvas.near(mx, my, PULL_X, PULL_Y, PULL_W, PULL_H)) {
                pulling = true;
                downY = my;
                return true;
            }
            // Far from the ball a finger turns the cue very finely.
            turning = true;
            turnFrom = Math.atan2(my - py(table.y[0]), mx - px(table.x[0]));
            turnAngle = angle;
            downX = mx;
            downY = my;
            return true;
        }
        if (!put) return lay();
        pulling = true;
        downX = mx;
        downY = my;
        return true;
    }

    /** The white ball stays where it is. */
    private boolean lay() {
        if (!table.free(table.x[0], table.y[0], 0)) return true;
        put = true;
        placed = seen;
        lineAngle = 9;
        // Both sides know the same tenth of a point.
        table.x[0] = Math.round(table.x[0] * 10) / 10.0;
        table.y[0] = Math.round(table.y[0] * 10) / 10.0;
        Net.act(Net.PLACE, (int) Math.round(table.x[0] * 10), String.valueOf((int) Math.round(table.y[0] * 10)));
        play("hit", 0.8f, 0.3f);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (turning) {
            turning = false;
            if (!mine()) return true;
            if (!put) return over(TX, TY, TW, TH) ? lay() : true;
            // A short touch: the cue looks right there.
            if (Math.hypot(mx - downX, my - downY) < 3) angle = Math.atan2(my - py(table.y[0]), mx - px(table.x[0]));
            return true;
        }
        if (button != 0 || !pulling) return true;
        double p = power();
        pulling = false;
        if (p < 0.03 || !mine()) return true;
        sent = true;
        Net.act(Net.SHOT, (int) Math.round(p * 1000), String.valueOf(Math.round(angle * 1e5)));
        return true;
    }

    @Override
    public void onClose() {
        if (help.open()) {
            help.close();
            return;
        }
        if (playing() && t.getInt("mode") != PoolMatch.Mode.TRAIN.ordinal() && t.getInt("winner") < 0 && now() - warned > 4000) {
            warned = now();
            return;
        }
        super.onClose();
    }

    void shut() {
        silent = true;
        super.onClose();
    }

    @Override
    public void removed() {
        if (!silent) Net.act(Net.LEAVE, 0, "");
        super.removed();
    }

}

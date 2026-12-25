package azart.client;

import azart.engine.*;
import azart.play.Kind;

import azart.game.Roulette;
import azart.game.Slots;
import azart.game.Spin;
import azart.game.Tables;
import azart.play.Net;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Window of all tables. The server says what lies where, here it only moves: cards fly out of the shoe and are turned over with a trail of
 * small squares behind them. Everything is drawn on a canvas of 480 by 270, the picture of the table takes 384 by 216 of it.
 */
public class CasinoScreen extends Screen {
    private static final int W = Canvas.W, H = Canvas.H, TX = 48, TY = 2;
    private static final float S = 0.3f;
    private static final int GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890;
    private static final int[] COLORS = {0x386E46, 0x824834, 0x785C2C};
    private static final ResourceLocation WHEEL = Game.rl("textures/gui/wheel.png"), BASE = Game.rl("textures/gui/wheel_base.png");
    private static final String ID = Game.ID;

    private record Btn(double x, double y, double w, double h, Runnable act) {}

    private final List<Btn> buttons = new ArrayList<>();
    private final CardLayer cards = new CardLayer();
    private final Set<Integer> marked = new HashSet<>();
    private CompoundTag t = new CompoundTag();
    private int spins = -1;
    private long spinAt, warned, seenAt;
    private boolean silent;
    private final Canvas canvas = new Canvas();
    private final Help help = new Help();
    /** Spins of the slot machine, how many reels stand already, and the squares that fly after a win. */
    private int pulls = -1, stood = 3;
    private long pulledAt;
    private double mx, my;
    private Component tip;

    public CasinoScreen() { super(Component.translatable("screen." + ID)); }

    private static long now() { return System.currentTimeMillis(); }

    private Kind kind() { return Kind.values()[Math.max(0, Math.min(Kind.values().length - 1, t.getInt("kind")))]; }

    private static Component tr(String key, Object... a) { return Component.translatable("screen." + ID + "." + key, a); }

    private static Component json(String s) {
        Component c = Component.Serializer.fromJson(s);
        return c == null ? Component.empty() : c;
    }

    // ---- news from the server ----

    void see(CompoundTag tag) {
        long now = now();
        boolean first = t.isEmpty();
        t = tag;
        seenAt = now;
        if (kind() == Kind.ROULETTE) {
            int n = t.getInt("spins");
            if (first) spins = n;
            // Who has come later sees the wheel at rest.
            else if (n != spins) {
                spins = n;
                spinAt = now;
            }
        }
        help.see(t.getString("help"), t.getBoolean("new"));
        if (kind() == Kind.SLOTS) {
            int n = t.getInt("spins");
            if (!first && n != pulls) {
                pulledAt = now;
                stood = 0;
            }
            pulls = n;
        }
        // Cards.
        int[] c = t.getIntArray("cards");
        List<float[]> l = new ArrayList<>();
        boolean poker = kind() == Kind.POKER;
        for (int i = 0; i + 5 < c.length; i += 6) l.add(new float[]{c[i], c[i + 1], px(c[i + 2]), py(c[i + 3]), c[i + 4], c[i + 5] * S, px(poker ? 940 : 1010), py(poker ? 150 : 70)});
        cards.see(l, px(640), py(-90), 0.4f);
        marked.removeIf(id -> !cards.has(id));
        if (t.getIntArray("pick").length == 0) marked.clear();
    }

    private void play(SoundEvent s, float pitch) { Game.play(s, pitch, 0.4f); }

    // ---- drawing ----

    private static float px(double x) { return (float) (TX + x * S); }

    private static float py(double y) { return (float) (TY + y * S); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        canvas.fit();
        mx = canvas.x(mouseX);
        my = canvas.y(mouseY);
        long now = now();
        buttons.clear();
        tip = null;
        canvas.begin(g);
        g.fill(0, 0, W, H, 0xF0120D0C);
        {
boolean machine = kind() == Kind.SLOTS;
            if (machine) g.blit(Game.rl("textures/gui/table_slots.png"), 0, 0, W, H, 0f, 0f, 16, 9, 16, 9);
            else g.blit(Game.rl("textures/gui/table_" + kind().id() + ".png"), TX, TY, 384, 216, 0f, 0f, 1152, 648, 1152, 648);
            if (kind() == Kind.ROULETTE) field(g);
            if (kind() == Kind.SLOTS) slots(g, now);
            hover(g);
            int[] c = t.getIntArray("chips");
            for (int i = 0; i + 2 < c.length; i += 3) stack(g, c[i], px(c[i + 1]), py(c[i + 2]));
            Set<Integer> pick = new HashSet<>();
            for (int id : t.getIntArray("pick")) pick.add(id);
            int at = cards.at(mx, my, pick);
            cards.draw(g, id -> marked.contains(id) ? 7 : id == at ? 2 : 0, id -> 0);
            if (at >= 0) buttons.add(new Btn(0, 0, W, 219, () -> {
                if (!marked.remove(at)) marked.add(at);
            }));
            labels(g);
            cards.trails(g);
            if (kind() == Kind.ROULETTE) wheel(g, now);
            note(g);
            if (!machine) bar(g);
            people(g);
        }
        help.mark(g, font, 462, mark(), mx, my);
        help.draw(g, font, mx, my);
        if (help.open()) buttons.clear();
        else if (tip != null) Canvas.tip(g, font, List.of(tip), mx, kind() == Kind.SLOTS && my > 215 ? 208 : my);
        g.pose().popPose();
    }

    private void write(GuiGraphics g, Component c, float x, float y, int color, float scale, boolean center) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c, center ? -font.width(c) / 2 : 0, 0, color);
        g.pose().popPose();
    }

    /** Smaller when there is no room. */
    private void fit(GuiGraphics g, Component c, float x, float y, float w, int color) {
        float s = Math.min(1, w / Math.max(1, font.width(c)));
        write(g, c, x, y + 4 - 4 * s, color, s, true);
    }

    private boolean over(double x, double y, double w, double h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | fill);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component c, int color, boolean on, Runnable act) {
        boolean hov = on && over(x, y, w, h);
        frame(g, x, y, w, h, on ? hov ? light(color, 34) : color : 0x2C2622);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        fit(g, c, x + w / 2f, y + (h - 8) / 2f, w - 8, on ? 0xFFFFFF : 0x7A6E64);
        if (on) buttons.add(new Btn(x, y, w, h, act));
    }

    private static int light(int c, int by) { return Math.min(255, (c >> 16 & 255) + by) << 16 | Math.min(255, (c >> 8 & 255) + by) << 8 | Math.min(255, (c & 255) + by); }

    // ---- pawns ----

    static void pawn(GuiGraphics g, float x, float y, float size) {
        g.pose().pushPose();
        g.pose().translate(x - size / 2, y - size / 2, 0);
        g.pose().scale(size / 18, size / 18, 1);
        g.blit(Game.rl("textures/gui/pawn.png"), 0, 0, 18, 18, 0f, 0f, 18, 18, 18, 18);
        g.pose().popPose();
    }

    /** One pawn marks a bet, a few of them a bold one. */
    private void stack(GuiGraphics g, int n, float x, float y) {
        int many = n <= 25 ? 1 : n <= 60 ? 2 : n <= 160 ? 3 : 4;
        g.pose().pushPose();
        g.pose().translate(0, 0, 12);
        for (int i = 0; i < many; i++) pawn(g, x + (i - (many - 1) / 2f) * 7, y - 2 + (i % 2) * 2, 15);
        g.pose().popPose();
    }

    private void labels(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        for (Tag i : t.getList("labels", Tag.TAG_COMPOUND)) {
            CompoundTag l = (CompoundTag) i;
            Component c = json(l.getString("s"));
            float s = l.getBoolean("b") ? 1 : 0.7f;
            write(g, c, px(l.getInt("x")), py(l.getInt("y")) - 4 * s, l.getInt("c"), s, true);
        }
        g.pose().popPose();
    }

    // ---- roulette ----

    private static float[] cell(int n) { return n == 0 ? new float[]{px(178), py(359)} : new float[]{px(244.8 + (n - 1) / 3 * 71.6), py(251 + (2 - (n - 1) % 3 + 0.5) * 72)}; }

    private void field(GuiGraphics g) {
        for (int n = 1; n <= 36; n++) {
            float[] at = cell(n);
            int c = Roulette.red(n) ? 0xFFAC2224 : 0xFF1A181C;
            g.pose().pushPose();
            g.pose().translate(at[0], at[1], 0);
            // A round field out of three boxes.
            g.fill(-8, -5, 8, 5, c);
            g.fill(-7, -7, 7, 7, c);
            g.fill(-5, -8, 5, 8, c);
            g.pose().popPose();
            write(g, Component.literal(String.valueOf(n)), at[0] + 0.5f, at[1] - 3.5f, 0xFFF0D0, 1, true);
        }
        write(g, Component.literal("0"), px(178), py(359) - 3.5f, 0x70E090, 1, true);
        for (int i = 0; i < 3; i++) {
            write(g, tr("row"), px(1104), py(287 + 72 * i) - 3.5f, GOLD, 1, true);
            fit(g, tr("dozen" + (i + 1)), px(352 + 286 * i), py(500) - 3.5f, 80, GOLD);
        }
        String[] out = {"low", "even", "red", "black", "odd", "high"};
        for (int i = 0; i < 6; i++) {
            float x = px(281 + 143.2 * i), y = py(566);
            if (i == 2 || i == 3) for (int r = 0; r < 6; r++) {
                int w = (6 - r) * 2;
                g.fill((int) x - w, (int) y - r - 1, (int) x + w, (int) y + r + 1, i == 2 ? 0xFFAC2224 : 0xFF1A181C);
            }
            else fit(g, tr(out[i]), x, y - 3.5f, 38, GOLD);
        }
        int[] h = t.getIntArray("history");
        for (int i = 0; i < h.length && i < 22; i++) write(g, Component.literal(String.valueOf(h[i])), px(289 + 34.2 * (i % 11)), py(i < 11 ? 128 : 201) - 2.5f, h[i] == 0 ? 0x70E090 : Roulette.red(h[i]) ? 0xFF8070 : 0xD8D0C8, 0.66f, true);
        write(g, tr("history"), px(460), py(164) - 2.5f, 0xC8A860, 0.66f, true);
        if (t.contains("mark")) {
            float[] at = cell(t.getInt("mark"));
            float a = 0.5f + 0.5f * (float) Math.sin(now() / 130.0);
            glow(g, at[0], at[1], 10.5f, 10.5f, (int) (110 + 120 * a));
        }
    }

    private static void glow(GuiGraphics g, float x, float y, float w, float h, int alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 5);
        int c = alpha << 24 | 0xFFE070, a = Math.round(w), b = Math.round(h);
        g.fill(-a, -b, a, -b + 2, c);
        g.fill(-a, b - 2, a, b, c);
        g.fill(-a, -b + 2, -a + 2, b - 2, c);
        g.fill(a - 2, -b + 2, a, b - 2, c);
        g.pose().popPose();
    }

    private void wheel(GuiGraphics g, long now) {
        double q = spinAt == 0 ? 1 : (now - spinAt) / (double) Spin.TIME;
        // For the time of the spin the wheel comes to the middle.
        float near = spinAt == 0 ? 0 : CardLayer.smooth((now - spinAt) / 450f) * (1 - CardLayer.smooth((now - spinAt - Spin.TIME - 900) / 450f));
        float x = px(900) + (240 - px(900)) * near, y = py(136) + (108 - py(136)) * near, r = 31 + 65 * near;
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        if (near > 0.01f) g.fill(TX, TY, TX + 384, TY + 216, (int) (150 * near) << 24);
        g.pose().translate(x, y, 0);
        double rotor = spinAt == 0 ? now / 90.0 % 360 : Spin.rotor(q);
        // The wood stands still, the brass with the numbers turns in it.
        for (int i = 0; i < 2; i++) {
            g.pose().pushPose();
            if (i == 1) g.pose().mulPose(Axis.ZP.rotationDegrees((float) rotor));
            g.pose().scale(r / 256, r / 256, 1);
            g.blit(i == 0 ? BASE : WHEEL, -256, -256, 512, 512, 0f, 0f, 1024, 1024, 1024, 1024);
            g.pose().popPose();
        }
        if (spinAt != 0) {
            int n = t.getInt("number");
            // The ball draws a tail of squares behind it.
            for (int i = 9; i >= 0; i--) {
                double at = q - i * 0.0055;
                if (at < 0 || i > 0 && q >= 1) continue;
                double a = Math.toRadians(Spin.ball(at, n) - 90), d = Spin.track(at) * r;
                float s = r * (i == 0 ? 0.075f : 0.06f * (1 - i / 11f));
                float bx = (float) (Math.cos(a) * d), by = (float) (Math.sin(a) * d);
                if (i > 0) CardLayer.square(g, bx, by, s, (int) (170 * (1 - i / 10f)) << 24 | 0xFFE8B0);
                else for (int j = 0; j < 3; j++) {
                    // A ball out of three crossed boxes.
                    g.pose().pushPose();
                    g.pose().translate(bx, by, 0);
                    g.pose().scale(s / 10, s / 10, 1);
                    int wide = 5 - j, high = 3 + j;
                    g.fill(-wide, -high, wide, high, 0xFFF4F0E4);
                    if (j == 2) g.fill(-2, -3, 1, 0, 0xFFFFFFFF);
                    g.pose().popPose();
                }
            }
            if (q >= 1 && near > 0.3f) {
                g.fill(-15, -11, 15, 11, 0xE0140E0C);
                write(g, Component.literal(String.valueOf(n)), 0, -7, n == 0 ? 0x70E090 : Roulette.red(n) ? 0xFF7060 : 0xF0E8E0, 2, true);
            }
        }
        g.pose().popPose();
    }

    // ---- bets ----

    /** The field under the cursor. */
    private String key() {
        double x = (mx - TX) / S, y = (my - TY) / S;
        if (!t.getBoolean("betting") || x < 0 || y < 0 || x >= 1280 || y >= 720) return null;
        return switch (kind()) {
            case ROULETTE -> Roulette.at(x, y);
            case BACCARAT -> Tables.baccaratAt(x, y);
            default -> null;
        };
    }

    private void hover(GuiGraphics g) {
        String key = key();
        if (key == null) return;
        if (kind() == Kind.ROULETTE) {
            for (int n : Roulette.numbers(key)) {
                float[] at = cell(n);
                glow(g, at[0], at[1], 10, 10, 150);
            }
            Component what = Character.isDigit(key.charAt(0)) ? Component.literal(key.replace(",", ", ")) : tr(key.length() == 2 ? key.charAt(0) == 'd' ? "dozen" + key.charAt(1) : "column" + key.charAt(1) : key);
            tip = what;
        } else tip = tr("put_here");
    }

    private void bar(GuiGraphics g) {
        frame(g, 0, 219, W, 51, 0x1A1412);
        var list = t.getList("buttons", Tag.TAG_COMPOUND);
        int n = list.size(), rows = n > 3 ? (n + 1) / 2 : Math.max(1, n), h = 45 / rows, w = n > 3 ? 78 : 158;
        List<FormattedCharSequence> l = font.split(tr("hint." + t.getString("help")), 280);
        for (int i = 0; i < l.size(); i++) g.drawString(font, l.get(i), 16, 245 - l.size() * 6 + i * 12, DIM);
        for (int i = 0; i < n; i++) {
            CompoundTag b = list.getCompound(i);
            int act = b.getInt("a"), x = 314 + (n > 3 ? i % 2 * 80 : 0), y = 222 + (n > 3 ? i / 2 : i) * h;
            // A raise is always the smallest one that is allowed.
            button(g, x, y, w, h - 1, json(b.getString("s")), COLORS[Math.max(0, Math.min(2, b.getInt("c")))], b.getBoolean("on"), () -> Net.act(Net.BUTTON, act == 14 ? marks() : Math.max(1, t.getInt("least")), String.valueOf(act)));
        }
    }

    /** Which of the own five cards are marked, one bit for each. */
    private int marks() {
        int[] own = t.getIntArray("pick");
        int m = 0;
        for (int i = 0; i < own.length; i++) if (marked.contains(own[i])) m |= 1 << i;
        marked.clear();
        return m;
    }

    private void people(GuiGraphics g) {
        var l = t.getList("people", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            CompoundTag p = l.getCompound(i);
            String s = p.getString("s");
            write(g, json(p.getString("n")), 455, 20 + i * 24, s.equals("ready") ? 0x70E0A0 : GOLD, 0.66f, true);
            write(g, tr("state." + s), 455, 28 + i * 24, DIM, 0.66f, true);
        }
        if (t.getInt("hurry") > 0) write(g, tr("time", Math.max(0, t.getInt("hurry") / 20 - (now() - seenAt) / 1000)), 455, 6, 0xFF9060, 0.75f, true);
    }

    private void note(GuiGraphics g) {
        long now = now();
        if (now - warned < 4000) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 130);
            g.fill(100, 3, 380, 17, 0xE0140E0C);
            fit(g, tr("sure"), 240, 6, 270, 0xFF7060);
            g.pose().popPose();
        }
        // The word about the result waits for the ball and for the cards.
        if (!t.contains("note") || kind() == Kind.ROULETTE && spinAt != 0 && now - spinAt < Spin.TIME && !t.getBoolean("turning")) return;
        Component c = json(t.getString("note"));
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        int w = Math.min(300, font.width(c) + 14);
        g.fill(240 - w / 2, 204, 240 + w / 2, 217, 0xD8140E0C);
        fit(g, c, 240, 207, w - 8, t.getInt("note_color"));
        g.pose().popPose();
    }

    // ---- slot machine ----

    /** A thousand with a gap: 12 500. */
    static String sum(long n) {
        StringBuilder s = new StringBuilder(String.valueOf(n));
        for (int i = s.length() - 3; i > (n < 0 ? 1 : 0); i -= 3) s.insert(i, ' ');
        return s.toString();
    }

    /** Pressed "what counts": the list of all symbols lies over the machine. */
    private boolean list;

    private int mark() { return kind() == Kind.SLOTS ? 4 : 201; }

    /** A symbol on its piece of paper. */
    private static void tile(GuiGraphics g, int kind, float x, float y, float w, float h) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w, h, 1);
        g.blit(REEL, 0, 0, 1, 1, kind * 104f, 5f, 104, 86, 1248, 96);
        g.pose().popPose();
    }

    private static final ResourceLocation REEL = Game.rl("textures/gui/reel.png"), LEVER = Game.rl("textures/gui/lever.png");
    /** Middles of the three drums, and the line that counts. */
    private static final float[] DRUM = {147.7f, 239.8f, 328.6f};
    private static final float LINE = 135, ROUND = 56, STEP = 0.8f;

    private void slots(GuiGraphics g, long now) {
        int[] stops = t.getIntArray("stops"), before = t.getIntArray("before");
        if (stops.length < 3 || before.length < 3) return;
        long ms = pulledAt == 0 ? Long.MAX_VALUE / 4 : now - pulledAt;
        int paid = t.getInt("paid");
        boolean rest = ms > Slots.STOP[2] + 80, won = rest && !t.getBoolean("turning") && paid != 0;
        float beat = 0.5f + 0.5f * (float) Math.sin(now / 170.0);
        for (int i = 0; i < 3; i++) {
            boolean turns = ms < Slots.STOP[i];
            double at = turns ? Slots.place(i, before[i], stops[i], ms) : stops[i];
            int near = (int) Math.floor(at);
            for (int j = -2; j <= 3; j++) {
                int k = Slots.at(i, near + j);
                boolean lit = won && j == 0 && counts(paid, i, k);
                // The paper lies on a drum: it is cut into strips, and those at the edges are narrow and dark.
                for (int r = 0; r < 8; r++) {
                    double a = (at - near - j + r / 8.0 - 0.5) * STEP, b = a + STEP / 8;
                    if (b < -1.5 || a > 1.5) continue;
                    float y0 = (float) (LINE + ROUND * Math.sin(Math.max(-1.55, a))), y1 = (float) (LINE + ROUND * Math.sin(Math.min(1.55, b))), c = (float) (0.16 + 0.84 * Math.cos((a + b) / 2));
                    if (won && !lit) c *= 0.55f;
                    else if (lit) c = Math.min(1, c * (0.92f + 0.2f * beat));
                    g.setColor(c, c, c, 1);
                    g.pose().pushPose();
                    g.pose().translate(DRUM[i] - 29, y0, 3);
                    g.pose().scale(58, y1 - y0 + 0.05f, 1);
                    g.blit(REEL, 0, 0, 1, 1, k * 104f, r * 12f, 104, 12, 1248, 96);
                    g.pose().popPose();
                }
            }
            g.setColor(1, 1, 1, 1);
            // A little haste for the eye.
            if (turns && ms > 90) for (int j = 0; j < 7; j++) {
                float y = 82 + (ms * 7 / 10 + j * 47L + i * 13) % 96;
                g.pose().pushPose();
                g.pose().translate(0, 0, 40);
                g.fill((int) DRUM[i] - 25 + j * 8, (int) y, (int) DRUM[i] - 23 + j * 8, (int) y + 11, 0x38FFFFFF);
                g.pose().popPose();
            }
            if (!turns && stood == i) {
                stood++;
                play(SoundEvents.NOTE_BLOCK_HAT, 0.7f + 0.15f * i);
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 42);
            g.fill((int) DRUM[i] - 29, (int) LINE, (int) DRUM[i] + 29, (int) LINE + 1, won ? (int) (120 + 120 * beat) << 24 | 0xFFE070 : 0x50F0C860);
            g.pose().popPose();
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        if (won) coins(g, ms - Slots.STOP[2] - 80, paid);
        // The small window shows what has stopped.
        for (int i = 0; i < 3; i++) if (ms > Slots.STOP[i] && t.getInt("spins") > 0) tile(g, Slots.at(i, stops[i]), 346.4f + i * 13.2f, 34.5f, 10, 9);
        // Two boards: what has come, and what the player hopes for.
        fit(g, won ? word(paid) : tr(rest ? "luck" : "spins_now"), 288, 229.5f, 38, won && beat > 0.5f ? 0xFFFFFF : won ? 0xF0A060 : GOLD);
        int wish = t.getInt("wish");
        boolean came = won && Slots.kind(paid) == wish;
        if (!came || beat > 0.4f) tile(g, wish, 344, 227.2f, 14, 11.6f);
        // The powder turns the reels by itself; each heap is one turn.
        for (int i = 0; i < Math.min(Slots.SPINS, t.getInt("gifts")); i++) tile(g, Slots.POWDER, 31, 72 + i * 16, 17, 14);
        g.pose().popPose();
        lever(g, ms);
        boolean can = t.getBoolean("betting");
        if (can) lamp(g, 193.5f, 225, 0xFFC060, 0.6f + 0.4f * beat);
        if (came) lamp(g, 223.6f, 225, 0x70F0A0, 1);
        knob(g, 178.8f, can, "pull", () -> Net.act(Net.BUTTON, 1, "0"));
        knob(g, 208.4f, !t.getBoolean("turning"), "wish", () -> Net.act(Net.BUTTON, 1, "70"));
        knob(g, 238.2f, true, "list", () -> list = !list);
        if (over(330, 226, 42, 14)) tip = tr("wish_tip");
        if (over(102, 222, 56, 22)) tip = tr("coins_tip");
        buttons.add(new Btn(102, 222, 56, 22, () -> play(SoundEvents.CHAIN_PLACE, 1.2f)));
        if (list) list(g);
    }

    /** One of the round buttons under the reels. */
    private void knob(GuiGraphics g, float x, boolean on, String name, Runnable act) {
        boolean hov = over(x - 13, 222, 26, 26);
        if (hov) tip = Component.translatable("button." + ID + "." + name);
        if (!on) return;
        if (hov) lamp(g, x, 229.5f, 0xFFF0C0, 0.8f);
        buttons.add(new Btn(x - 13, 222, 26, 26, act));
    }

    /** A little light. */
    private static void lamp(GuiGraphics g, float x, float y, int color, float much) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        for (int i = 1; i < 6; i++) CardLayer.square(g, x, y, i * 2.6f, (int) (46 * much) << 24 | color);
        g.pose().popPose();
    }

    private void list(GuiGraphics g) {
        buttons.clear();
        buttons.add(new Btn(0, 0, W, H, () -> list = false));
        tip = null;
        g.pose().pushPose();
        g.pose().translate(0, 0, 135);
        g.fill(0, 0, W, H, 0x90000000);
        frame(g, 96, 26, 288, 186, 0x1E1613);
        g.fill(97, 27, 383, 46, 0xFF3A2418);
        write(g, tr("pays"), 240, 33, GOLD, 1, true);
        int[] order = {Slots.SEVEN, Slots.CROWN, Slots.EMERALD, Slots.CHEST, Slots.COINS, Slots.SHOE, Slots.APPLE, Slots.ROD, Slots.HORN, Slots.MUG, Slots.SKULL, Slots.POWDER};
        for (int i = 0; i < order.length; i++) {
            int x = 104 + i / 6 * 140, y = 52 + i % 6 * 22;
            for (int j = 0; j < 3; j++) tile(g, order[i], x + j * 21, y, 20, 17);
            fit(g, tr("pay." + order[i]), x + 100, y + 5, 70, order[i] == Slots.SEVEN ? 0xF0A060 : TEXT);
        }
        fit(g, tr("wild"), 240, 187, 276, DIM);
        fit(g, tr("pay_mug"), 240, 199, 276, DIM);
        g.pose().popPose();
    }

    /** The name of a win. */
    private static Component word(int paid) {
        int k = Slots.kind(paid);
        return k < 0 ? tr("pay_small") : tr("pay." + k);
    }

    /** Does this symbol of the middle line belong to the win? */
    private static boolean counts(int paid, int reel, int kind) { return paid > 2 || paid < 0 || reel < (paid == 2 ? 2 : 1); }

    /** The handle of the author swings around its lower end. */
    private void lever(GuiGraphics g, long ms) {
        float q = ms < 160 ? ms / 160f : ms < 700 ? 1 - CardLayer.smooth((ms - 160) / 540f) : 0;
        g.pose().pushPose();
        g.pose().translate(410.7, 175, 50);
        g.pose().scale(1, 1 - 1.45f * q, 1);
        g.pose().translate(0, -71.4, 0);
        g.pose().scale(32.1f, 71.4f, 1);
        g.blit(LEVER, 0, 0, 1, 1, 0f, 0f, 1, 1, 1, 1);
        g.pose().popPose();
        if (t.getBoolean("betting")) {
            if (over(410, 104, 34, 76)) tip = Component.translatable("button." + ID + ".pull");
            buttons.add(new Btn(410, 104, 34, 76, () -> Net.act(Net.BUTTON, 1, "0")));
        }
    }

    /** The rarer the win, the more gold flies. */
    private static void coins(GuiGraphics g, long ms, int paid) {
        int n = paid == Slots.JACKPOT ? 150 : paid == Slots.FREE ? 60 : paid < 2 ? 0 : Math.min(120, 14 + paid * 2);
        for (int i = 0; i < n; i++) {
            float s = (ms - (i * 37 % 100) * (n > 100 ? 14 : 5)) / 1000f;
            if (s < 0 || s > 1.8f) continue;
            double a = i * 2.39996, v = 60 + i * 53 % 90;
            float x = (float) (240 + Math.cos(a) * v * 1.4 * s), y = (float) (LINE - Math.abs(Math.sin(a)) * v * 1.5 * s + 130 * s * s);
            if (y > H) continue;
            CardLayer.square(g, x, y, 3.4f * (1 - s / 2.4f), 0xFF000000 | (paid == Slots.FREE ? i % 2 == 0 ? 0xFF7040 : 0xFFE070 : i % 3 == 0 ? 0xFFF4C0 : i % 3 == 1 ? 0xF0C040 : 0xD89020));
        }
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (help.open() || button == 0) if (help.click(462, mark(), mx, my)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            return true;
        }
        if (button == 0) for (Btn b : List.copyOf(buttons)) if (over(b.x, b.y, b.w, b.h)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            b.act.run();
            return true;
        }
        if (azart.Stage.touch && button == 0) for (Btn b : List.copyOf(buttons)) if (Canvas.near(mx, my, b.x, b.y, b.w, b.h)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            b.act.run();
            return true;
        }
        String key = key();
        if (key != null && (button == 0 || button == 1)) {
            play(SoundEvents.CHAIN_PLACE, button == 0 ? 1.7f : 1.2f);
            Net.act(button == 0 ? Net.BET : Net.UNBET, 1, key);
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    private boolean risky() { return kind().table() && !t.getBoolean("betting") && t.getIntArray("chips").length > 0 && !t.contains("mark"); }

    @Override
    public void onClose() {
        if (help.open() || list) {
            help.close();
            list = false;
            return;
        }
        if (risky() && now() - warned > 4000) {
            warned = now();
            return;
        }
        super.onClose();
    }

    /** The server has closed the table. */
    void shut() {
        silent = true;
        super.onClose();
    }

    @Override
    public void removed() {
        // However the window is closed, the table must know.
        if (!silent) Net.act(Net.LEAVE, 0, "");
        super.removed();
    }

}

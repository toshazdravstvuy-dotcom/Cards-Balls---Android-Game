package azart.client;

import azart.engine.*;

import azart.deck.DeckGame;
import azart.deck.Duel;
import azart.play.Net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Games with the pocket deck. There is no table behind them: the camera looks at the other one, own cards are a fan at the bottom. Only the little chests have a cloth. */
public class DeckScreen extends Screen {
    private static final int W = Canvas.W, H = Canvas.H;
    private static final int GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890;
    private static final int[] COLORS = {0x386E46, 0x824834, 0x785C2C};

    private record Btn(double x, double y, double w, double h, Runnable act) {}

    private final CardLayer cards = new CardLayer();
    private final List<Btn> buttons = new ArrayList<>();
    private CompoundTag t = new CompoundTag();
    private final Map<Integer, Integer> allowed = new HashMap<>();
    /** Card that waits for a place on the table, or -1. */
    private int chosen = -1, kind = -1, over;
    private long saidAt, warned, hinted;
    private int said;
    private boolean silent;
    private final Canvas canvas = new Canvas();
    private final Help help = new Help();
    private double mx, my;
    private Component tip;

    public DeckScreen() { super(Component.empty()); }

    static long now() { return System.currentTimeMillis(); }

    private static Component tr(String key, Object... a) { return Component.translatable(Game.ID + ".deck." + key, a); }

    private static Component json(String s) {
        Component c = Component.Serializer.fromJson(s);
        return c == null ? Component.empty() : c;
    }

    // ---- news from the server ----

    void see(CompoundTag tag) {
        t = tag;
        int was = kind;
        kind = t.getInt("kind");
        help.see(t.getString("help"), t.getBoolean("new"));
        if (was != kind) cards.clear();
        // In a long row only the corners are seen.
        cards.columns = kind == Duel.GAME + 6;
        allowed.clear();
        int[] a = t.getIntArray("allowed");
        for (int i = 0; i + 1 < a.length; i += 2) allowed.put(a[i], a[i + 1]);
        if (!allowed.containsKey(chosen)) chosen = -1;
        int[] c = t.getIntArray("cards"), exit = t.getIntArray("exit");
        List<float[]> l = new ArrayList<>();
        for (int i = 0; i + 7 < c.length; i += 8) {
            float[] f = new float[8];
            for (int j = 0; j < 8; j++) f[j] = c[i + j];
            l.add(f);
        }
        if (exit.length == 2) cards.see(l, exit[0], exit[1], 1);
        if (t.getInt("said") != said) {
            said = t.getInt("said");
            saidAt = now();
        }
        over = t.getInt("over");
        if (t.getBoolean("hint")) hinted = now();
    }

    /** The cloth of each game: whose turn it is stands at sx, sy, the buttons at ax, ay, one below another or in a row. */
    private record Cloth(String table, int sx, int sy, int ax, int ay, boolean row) {}

    private static final Cloth[] CLOTHS = {new Cloth("chests", 96, 126, 300, 124, true), new Cloth("durak", 79, 140, 372, 134, false), new Cloth("durak", 79, 140, 372, 134, false), new Cloth("drunkard", 355, 142, 390, 154, false),
            new Cloth("points", 404, 114, 376, 174, false), new Cloth("stoss", 330, 78, 372, 196, false), new Cloth("domino", 66, 236, 392, 228, false), new Cloth("eralash", 134, 172, 372, 134, false)};

    private Cloth cloth() { return CLOTHS[Math.max(0, Math.min(CLOTHS.length - 1, kind - Duel.GAME))]; }

    private void play(SoundEvent s, float pitch) { Game.play(s, pitch, 0.4f); }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        canvas.fit();
        mx = canvas.x(mouseX);
        my = canvas.y(mouseY);
        buttons.clear();
        tip = null;
        renderBackground(g);
        canvas.begin(g);
        game(g);
        help.mark(g, font, 462, 4, mx, my);
        help.draw(g, font, mx, my);
        if (tip != null && !help.open()) Canvas.tip(g, font, List.of(tip), mx, my);
        g.pose().popPose();
    }

    private void game(GuiGraphics g) {
        Cloth on = cloth();
        g.blit(Game.rl("textures/gui/table_" + on.table + ".png"), 0, 0, W, H, 0f, 0f, 16, 9, 16, 9);
        int[] m = t.getIntArray("marks");
        for (int i = 0; i + 4 < m.length; i += 5) g.fill(m[i], m[i + 1], m[i] + m[i + 2], m[i + 1] + m[i + 3], m[i + 4]);
        piles(g);
        slots(g);
        int at = cards.at(mx, my, hand()), pick = allowed.containsKey(at) ? at : -1;
        boolean mine = t.getBoolean("mine") && !allowed.isEmpty();
        float beat = 0.5f + 0.5f * (float) Math.sin(now() / 260.0);
        // Cards that may be played shine a little, the one under the cursor comes out of the fan.
        cards.draw(g, id -> id == chosen ? 16 : id == pick ? 11 : 0, id -> id == chosen ? 0xFFF0C860 : mine && allowed.containsKey(id) ? (int) (60 + 90 * beat) << 24 | 0xF0C860 : 0);
        if (pick >= 0) buttons.add(new Btn(0, 0, W, H, () -> card(pick)));
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        for (Tag i : t.getList("labels", Tag.TAG_COMPOUND)) {
            CompoundTag l = (CompoundTag) i;
            float s = l.getBoolean("b") ? 1 : 0.8f;
            Component c = json(l.getString("s"));
            // Names stand on a little plate: the cloth is full of patterns.
            if (l.getBoolean("n")) {
                int w = Math.round(font.width(c) * s / 2) + 4;
                g.fill(l.getInt("x") - w, l.getInt("y") - 6, l.getInt("x") + w, l.getInt("y") + 5, 0x90100C0A);
            }
            write(g, c, l.getInt("x"), l.getInt("y") - 4 * s, l.getInt("c"), s, true);
        }
        g.pose().popPose();
        int[] p = t.getIntArray("pawns");
        for (int i = 0; i + 1 < p.length; i += 2) CasinoScreen.pawn(g, p[i], p[i + 1], 14);
        cards.trails(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        head(g);
        actions(g);
        word(g);
        if (over != 0) end(g);
        else if (now() - warned < 4000 || now() - hinted < 2500) {
            g.fill(110, 100, 370, 118, 0xF0140E0C);
            fit(g, tr(now() - warned < 4000 ? "sure" : "honest"), 240, 105, 250, 0xFF7060);
        }
        g.pose().popPose();
    }

    /** Own cards lie at the bottom, only they can be under the cursor. */
    private Set<Integer> hand() { return new HashSet<>(allowed.keySet()); }

    private void piles(GuiGraphics g) {
        int[] l = t.getIntArray("piles");
        for (int i = 0; i + 4 < l.length; i += 5) {
            int x = l[i], y = l[i + 1], h = l[i + 2], n = l[i + 3], what = l[i + 4];
            float w = h * 108f / 164;
            boolean hot = what >= 0, hov = hot && over(x - w / 2, y - h / 2f, w, h);
            int high = Math.min(7, 1 + n / 5);
            for (int j = 0; j < high; j++) {
                g.pose().pushPose();
                g.pose().translate(x - j * 0.6f, y - j * 1.1f - (hov && j == high - 1 ? 4 : 0), 1 + j * 0.3f);
                if (hot && j == high - 1) {
                    int a = (int) (90 + 90 * (0.5 + 0.5 * Math.sin(now() / 260.0)));
                    g.fill(Math.round(-w / 2) - 2, Math.round(-h / 2f) - 2, Math.round(w / 2) + 2, Math.round(h / 2f) + 2, a << 24 | 0xF0C860);
                }
                CardLayer.face(g, -1, w, h);
                g.pose().popPose();
            }
            if (hot) buttons.add(new Btn(x - w / 2, y - h / 2f, w, h, () -> Net.act(what, 0, "")));
        }
    }

    /** Places on the table where the chosen card fits. */
    private void slots(GuiGraphics g) {
        int mask = chosen >= 0 ? allowed.getOrDefault(chosen, 0) : 0;
        for (Tag i : t.getList("slots", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) i;
            int bit = s.getInt("bit"), x = s.getInt("x"), y = s.getInt("y");
            boolean fits = (mask >> bit & 1) != 0;
            if (s.contains("s")) {
                g.fill(x - 19, y - 28, x + 19, y + 28, fits ? 0xC0F0C860 : 0x70F0E0C0);
                g.fill(x - 18, y - 27, x + 18, y + 27, 0xB0201612);
                fit(g, json(s.getString("s")), x, y - 4, 34, fits ? GOLD : TEXT);
            } else if (fits) {
                int a = (int) (140 + 100 * Math.sin(now() / 200.0));
                g.fill(x - 18, y - 25, x + 18, y + 25, Math.max(30, a) << 24 | 0xF0C860);
            }
        }
    }

    private void card(int id) {
        int m = allowed.getOrDefault(id, 0);
        if (Integer.bitCount(m) == 1) put(id, Integer.numberOfTrailingZeros(m));
        else chosen = chosen == id ? -1 : id;
    }

    private void put(int id, int bit) {
        chosen = -1;
        allowed.clear();
        Net.act(DeckGame.PLAY, id * 16 + bit, "");
    }

    private void head(GuiGraphics g) {
        Cloth on = cloth();
        if (over != 0) return;
        Component s = json(t.getString("status"));
        boolean mine = t.getBoolean("mine");
        int most = on.sx > 240 && on.sx < 340 ? 182 : 116, sw = Math.min(most, font.width(s)) + 12;
        g.fill(on.sx - sw / 2, on.sy - 7, on.sx + sw / 2, on.sy + 7, mine ? 0xD0284830 : 0x90100C0A);
        fit(g, s, on.sx, on.sy - 4, most, mine ? 0xB0FFC8 : DIM);
    }

    private void actions(GuiGraphics g) {
        ListTag l = t.getList("buttons", Tag.TAG_COMPOUND);
        boolean icons = !l.isEmpty() && l.getCompound(0).getInt("icon") >= 0;
        for (int i = 0; i < l.size(); i++) {
            CompoundTag b = l.getCompound(i);
            int what = b.getInt("a"), n = b.getInt("n");
            boolean on = b.getBoolean("on");
            Component c = json(b.getString("s"));
            Runnable act = () -> Net.act(what, n, "");
            if (icons) {
                // Suits are chosen by their aces.
                int x = 330 + i * 34, y = 126;
                boolean hov = on && over(x - 15, y - 21, 30, 42);
                g.fill(x - 16, y - 23, x + 16, y + 23, on ? hov ? 0xFFFFE8A0 : 0xFFA8803C : 0xFF3A302A);
                g.pose().pushPose();
                g.pose().translate(x, y, 1);
                CardLayer.face(g, b.getInt("icon"), 28, 42);
                if (!on) g.fill(-14, -21, 14, 21, 0xC0181210);
                g.pose().popPose();
                if (over(x - 15, y - 21, 30, 42)) tip = c;
                if (on) buttons.add(new Btn(x - 15, y - 21, 30, 42, act));
            } else if (over != 0) button(g, 105 + i * 92, 150, 86, 20, c, COLORS[b.getInt("c")], on, act);
            else if (cloth().row) button(g, cloth().ax + i * 68, cloth().ay, 64, 20, c, COLORS[b.getInt("c")], on, act);
            else button(g, cloth().ax, cloth().ay + i * 24, 80, 20, c, COLORS[b.getInt("c")], on, act);
        }
    }

    /** A bubble with the last words, under the name of whoever has said them. */
    private void word(GuiGraphics g) {
        long age = now() - saidAt;
        if (!t.contains("word") || age > 3200) return;
        boolean own = t.getBoolean("own");
        int[] at = t.getIntArray("mouth");
        List<FormattedCharSequence> lines = font.split(json(t.getString("word")), 118);
        int w = 0, h = lines.size() * 10 + 6;
        for (FormattedCharSequence s : lines) w = Math.max(w, font.width(s));
        w += 12;
        float grow = CardLayer.smooth(age / 160f);
        int x = Math.max(4, Math.min(476 - w, at[0] - w / 2)), y = own ? at[1] - h : at[1] + 9, tail = Math.max(4, Math.min(w - 12, at[0] - x - 4));
        g.pose().pushPose();
        g.pose().translate(at[0], own ? y + h : y, 5);
        g.pose().scale(grow, grow, 1);
        g.pose().translate(x - at[0], own ? -h : 0, 0);
        g.fill(0, 1, w, h - 1, 0xF0F4E8CC);
        g.fill(1, 0, w - 1, h, 0xF0F4E8CC);
        for (int i = 0; i < 4; i++) {
            if (own) g.fill(tail + i, h + i, tail + 8 - i, h + i + 1, 0xF0F4E8CC);
            else g.fill(tail + i, -i - 1, tail + 8 - i, -i, 0xF0F4E8CC);
        }
        for (int i = 0; i < lines.size(); i++) g.drawString(font, lines.get(i), 6, 4 + i * 10, 0x3A2A1C, false);
        g.pose().popPose();
    }

    private void end(GuiGraphics g) {
        Component c = json(t.getString("status"));
        int color = over == 1 ? 0x80F0A0 : over == 2 ? 0xFF8060 : GOLD, w = Math.round(font.width(c) * 1.8f) + 28;
        g.fill(240 - w / 2, 116, 240 + w / 2, 142, 0xE0140E0C);
        g.fill(240 - w / 2, 116, 240 + w / 2, 117, 0xFF000000 | color);
        g.fill(240 - w / 2, 141, 240 + w / 2, 142, 0xFF000000 | color);
        write(g, c, 240, 122, color, 1.8f, true);
    }

    // ---- small things ----

    private void write(GuiGraphics g, Component c, float x, float y, int color, float scale, boolean center) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c, center ? -font.width(c) / 2 : 0, 0, color);
        g.pose().popPose();
    }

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
        frame(g, x, y, w, h, on ? hov ? light(color) : color : 0x2C2622);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        fit(g, c, x + w / 2f, y + (h - 8) / 2f, w - 8, on ? 0xFFFFFF : 0x7A6E64);
        if (on) buttons.add(new Btn(x, y, w, h, act));
    }

    private static int light(int c) { return Math.min(255, (c >> 16 & 255) + 34) << 16 | Math.min(255, (c >> 8 & 255) + 34) << 8 | Math.min(255, (c & 255) + 34); }

    // ---- input ----

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (help.open() || button == 0) if (help.click(462, 4, mx, my)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            return true;
        }
        if (button == 1) chosen = -1;
        if (button != 0) return super.mouseClicked(x, y, button);
        // A place for the chosen card.
        if (chosen >= 0) for (Tag i : t.getList("slots", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) i;
            if ((allowed.getOrDefault(chosen, 0) >> s.getInt("bit") & 1) == 0 || !over(s.getInt("x") - 24, s.getInt("y") - 28, 48, 56)) continue;
            put(chosen, s.getInt("bit"));
            return true;
        }
        // Later ones lie above, but the cards themselves come last.
        List<Btn> l = List.copyOf(buttons);
        for (int i = l.size() - 1; i >= 0; i--) if (over(l.get(i).x, l.get(i).y, l.get(i).w, l.get(i).h)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            l.get(i).act.run();
            return true;
        }
        if (azart.Stage.touch) for (int i = l.size() - 1; i >= 0; i--) if (Canvas.near(mx, my, l.get(i).x, l.get(i).y, l.get(i).w, l.get(i).h)) {
            play(SoundEvents.UI_BUTTON_CLICK, 1);
            l.get(i).act.run();
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public void onClose() {
        if (help.open()) {
            help.close();
            return;
        }
        // The first press only warns while a game is on.
        if (over == 0 && now() - warned > 4000) {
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
        if (!silent) Net.act(Duel.LEAVE, 0, "");
        super.removed();
    }

}

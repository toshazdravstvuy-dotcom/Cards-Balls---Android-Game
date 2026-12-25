package azart.client;

import azart.deck.Pack.Card;
import azart.deck.Patience;
import azart.engine.Component;
import azart.engine.Game;
import azart.engine.GuiGraphics;
import azart.engine.Screen;
import azart.engine.SoundEvents;
import azart.play.Account;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Solitaires on the cloths of the author. Cards are dragged, or clicked and find their place themselves. */
public final class PatienceScreen extends Screen {
    private static final int W = Canvas.W, H = Canvas.H, GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890, LOW = 250;
    /** Places are remembered, so one may leave and come back to the same cards. */
    private static final Patience[] LAST = new Patience[Patience.Game.values().length];
    private static final int[][] LEVELS = {{1, 3}, {1, 2, 4}, {1}};

    private record Btn(double x, double y, double w, double h, Runnable act) {}

    private final Patience.Game game;
    private final String id;
    private Patience p;
    private final CardLayer cards = new CardLayer();
    private final List<Btn> buttons = new ArrayList<>();
    private final Canvas canvas = new Canvas();
    private final Help help = new Help();
    private double mx, my;
    /** Cards in the hand: from which pile, how many, and where they were taken. */
    private int from = -1, count, upper = -1;
    private double grabX, grabY, downX, downY;
    private boolean dragged;
    private Patience.Move hint;
    private long hintAt, saidAt, wonAt, autoAt;
    private Component said;

    public PatienceScreen(Patience.Game game) {
        super(Component.translatable("azart.game." + game.name().toLowerCase(java.util.Locale.ROOT)));
        this.game = game;
        id = game.name().toLowerCase(java.util.Locale.ROOT);
        cards.columns = true;
        help.see(id, Account.learn(id));
        p = LAST[game.ordinal()];
        if (p == null || p.won()) fresh();
        else see();
    }

    private static long now() { return System.currentTimeMillis(); }

    private static Component tr(String key, Object... a) { return Component.translatable("azart.patience." + key, a); }

    private int level() {
        int l = Account.settings().getInt(id);
        for (int i : LEVELS[game.ordinal()]) if (i == l) return l;
        return LEVELS[game.ordinal()][0];
    }

    private void fresh() {
        p = LAST[game.ordinal()] = new Patience(game, level(), new Random());
        Account.solitaire(id, false);
        cards.clear();
        wonAt = 0;
        hint = null;
        from = upper = -1;
        see();
        play(0.8f);
    }

    private void play(float pitch) { Game.play(SoundEvents.BOOK_PAGE_TURN, pitch + (float) Math.random() * 0.2f, 0.5f); }

    // ---- places on the cloth ----

    private int high() { return game == Patience.Game.KLONDIKE ? 60 : game == Patience.Game.SPIDER ? 46 : 57; }

    private double wide() { return high() * 108 / 164.0; }

    private double x(int pile) {
        return switch (game) {
            case KLONDIKE -> pile < 2 ? 81 + pile * 53 : pile < 6 ? 240 + (pile - 2) * 53 : 81 + (pile - 6) * 53;
            case SPIDER -> pile == 0 ? 65 : pile < 9 ? 143 + (pile - 1) * 39 : 65 + (pile - 9) * 39;
            default -> pile < 4 ? 65 + pile * 46.2 : pile < 8 ? 277 + (pile - 4) * 46.2 : 65 + (pile - 8) * 50;
        };
    }

    private double y(int pile) {
        boolean column = p.piles.get(pile).place == Patience.Place.COLUMN;
        return switch (game) {
            case KLONDIKE -> column ? 126 + high() / 2.0 : 79;
            case SPIDER -> column ? 115 + high() / 2.0 : 73;
            default -> column ? 125 + high() / 2.0 : 78;
        };
    }

    /** Middle of a card of this pile. */
    private double[] at(int pile, int card) {
        Patience.Pile q = p.piles.get(pile);
        double x = x(pile), y = y(pile);
        int n = q.cards.size();
        switch (q.place) {
            case COLUMN -> {
                double open = game == Patience.Game.SPIDER ? 11 : 14, shut = game == Patience.Game.SPIDER ? 5 : 6, all = q.shut * shut + Math.max(0, n - 1 - q.shut) * open, room = LOW - y - high() / 2.0, k = all > room ? room / all : 1;
                y += (Math.min(card, q.shut) * shut + Math.max(0, card - q.shut) * open) * k;
            }
            case WASTE -> { if (p.level == 3) x += Math.max(0, card - Math.max(0, n - 3)) * 13; }
            case STOCK -> {
                double up = game == Patience.Game.SPIDER ? card / 10 * 2 : card / 8 * 0.8;
                x += up;
                y -= up;
            }
            default -> {}
        }
        return new double[]{x, y};
    }

    /** All cards go to their places; the pile that has got something is drawn over the others. */
    private void see() {
        List<float[]> l = new ArrayList<>();
        int n = p.piles.size();
        for (int k = 0; k <= n; k++) {
            int i = k == n ? upper : k;
            if (i < 0 || k < n && k == upper) continue;
            Patience.Pile q = p.piles.get(i);
            for (int j = 0; j < q.cards.size(); j++) if (i != from || j < q.cards.size() - count) l.add(card(i, j));
        }
        if (from >= 0) for (int j = p.piles.get(from).cards.size() - count; j < p.piles.get(from).cards.size(); j++) l.add(card(from, j));
        cards.see(l, 240, -80, 1);
    }

    private float[] card(int pile, int j) {
        Patience.Pile q = p.piles.get(pile);
        Card c = q.cards.get(j);
        double[] a = at(pile, j);
        return new float[]{c.id(), j < q.shut ? -1 : c.code(), (float) a[0], (float) a[1], 0, high(), 240, -40};
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        canvas.fit();
        mx = canvas.x(mouseX);
        my = canvas.y(mouseY);
        buttons.clear();
        long now = now();
        renderBackground(g);
        canvas.begin(g);
        g.blit(Game.rl("textures/gui/table_" + id + ".png"), 0, 0, W, H, 0f, 0f, 16, 9, 16, 9);
        if (from >= 0) {
            if (Math.abs(mx - downX) + Math.abs(my - downY) > 3) dragged = true;
            if (dragged) for (int j = 0; j < count; j++) {
                Patience.Pile q = p.piles.get(from);
                cards.hold(q.cards.get(q.cards.size() - count + j).id(), (float) (mx + grabX), (float) (my + grabY + j * (game == Patience.Game.SPIDER ? 11 : 14)));
            }
        } else if (wonAt == 0 && now - autoAt > 110 && p.easy()) {
            autoAt = now;
            if (p.send()) moved(-1);
        }
        boolean shows = hint != null && now - hintAt < 1800;
        int beat = (int) (130 + 110 * Math.sin(now / 130.0));
        if (shows && hint.count() == 0) mark(g, 0, beat);
        else if (shows && p.piles.get(hint.to()).cards.isEmpty()) mark(g, hint.to(), beat);
        cards.draw(g, i -> 0, i -> shows && hinted(i) ? beat << 24 | 0xF0C860 : 0);
        cards.trails(g);
        if (wonAt > 0) jump(g, now - wonAt - 700);
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        bar(g);
        if (wonAt > 0) {
            Component c = tr("won");
            int w = Math.round(font.width(c) * 1.8f) + 28;
            g.fill(240 - w / 2, 104, 240 + w / 2, 130, 0xE0140E0C);
            g.fill(240 - w / 2, 104, 240 + w / 2, 105, 0xFF80F0A0);
            g.fill(240 - w / 2, 129, 240 + w / 2, 130, 0xFF80F0A0);
            write(g, c, 240, 110, 0x80F0A0, 1.8f, true);
            button(g, 195, 136, 90, 20, tr("again"), 0x386E46, this::fresh);
        } else if (said != null && now - saidAt < 2600) {
            int w = font.width(said) + 16;
            g.fill(240 - w / 2, 108, 240 + w / 2, 122, 0xE0140E0C);
            write(g, said, 240, 111, GOLD, 1, true);
        }
        g.pose().popPose();
        help.mark(g, font, 463, 1, mx, my);
        help.draw(g, font, mx, my);
        if (help.open()) buttons.clear();
        g.pose().popPose();
    }

    private boolean hinted(int card) {
        if (hint.count() == 0) return false;
        Patience.Pile a = p.piles.get(hint.from()), b = p.piles.get(hint.to());
        for (int j = Math.max(0, a.cards.size() - hint.count()); j < a.cards.size(); j++) if (a.cards.get(j).id() == card) return true;
        return b.top() != null && b.top().id() == card;
    }

    private void mark(GuiGraphics g, int pile, int alpha) {
        int w = (int) Math.round(wide() / 2) + 2, h = high() / 2 + 2, x = (int) Math.round(x(pile)), y = (int) Math.round(y(pile));
        g.pose().pushPose();
        g.pose().translate(0, 0, pile == 0 && game != Patience.Game.FREECELL ? 90 : 5);
        g.fill(x - w, y - h, x + w, y - h + 2, alpha << 24 | 0xF0C860);
        g.fill(x - w, y + h - 2, x + w, y + h, alpha << 24 | 0xF0C860);
        g.fill(x - w, y - h, x - w + 2, y + h, alpha << 24 | 0xF0C860);
        g.fill(x + w - 2, y - h, x + w, y + h, alpha << 24 | 0xF0C860);
        g.pose().popPose();
    }

    /** It has come out: cards jump down from their homes one after another. */
    private void jump(GuiGraphics g, long ms) {
        int k = 0;
        for (int r = 12; r >= 0; r--) for (int i = 0; i < p.piles.size(); i++) {
            Patience.Pile q = p.piles.get(i);
            if (q.place != Patience.Place.HOME || q.cards.size() <= 12 - r) continue;
            double t = (ms - k++ * 120) / 1000.0;
            if (t < 0 || t > 6) continue;
            double x = x(i) + ((k * 37 % 11) - 5.4) * 24 * t, y = y(i), v = -40 - k * 53 % 60, left = t, floor = LOW + 12 - high() / 2.0;
            for (int b = 0; b < 12 && left > 0; b++) {
                double hit = (-v + Math.sqrt(v * v + 2 * 420 * Math.max(0, floor - y))) / 420, d = Math.min(left, hit);
                y += v * d + 210 * d * d;
                v = d == hit ? -(v + 420 * d) * 0.72 : v;
                left -= d;
            }
            g.pose().pushPose();
            g.pose().translate(x, y, 100 + k * 0.1);
            CardLayer.face(g, q.cards.get(q.cards.size() - 1 - (12 - r)).code(), (float) wide(), high());
            g.pose().popPose();
        }
    }

    private void bar(GuiGraphics g) {
        button(g, 70, 1, 62, 13, tr("new"), 0x6A2A20, () -> {
            if (p.moves > 0 && wonAt == 0 && now() - saidAt > 2600) say(tr("sure"));
            else fresh();
        });
        button(g, 135, 1, 62, 13, tr("undo"), 0x3A281E, () -> {
            if (wonAt == 0 && p.undo()) moved(-1);
        });
        button(g, 200, 1, 62, 13, tr("hint"), 0x3A281E, this::hint);
        int[] l = LEVELS[game.ordinal()];
        if (l.length > 1) button(g, 265, 1, 98, 13, tr(id + "." + level()), 0x4A3A20, () -> {
            int i = 0;
            while (l[i] != level()) i++;
            Account.settings().putInt(id, l[(i + 1) % l.length]);
            fresh();
        });
        write(g, tr("moves", p.moves), 372, 4, TEXT, 1, false);
    }

    private void say(Component c) {
        said = c;
        saidAt = now();
    }

    private void hint() {
        if (wonAt > 0) return;
        hint = p.hint();
        hintAt = now();
        if (hint == null) say(tr("stuck"));
    }

    private void write(GuiGraphics g, Component c, float x, float y, int color, float scale, boolean center) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c, center ? -font.width(c) / 2 : 0, 0, color);
        g.pose().popPose();
    }

    private boolean over(double x, double y, double w, double h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component c, int color, Runnable act) {
        int l = over(x, y, w, h) ? 0x222222 : 0;
        g.fill(x, y, x + w, y + h, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | color + l);
        float s = Math.min(1, (w - 6f) / Math.max(1, font.width(c)));
        write(g, c, x + w / 2f, y + (h - 8) / 2f + 0.5f + 4 - 4 * s, 0xFFFFFF, s, true);
        buttons.add(new Btn(x, y, w, h, act));
    }

    // ---- moves ----

    private void moved(int to) {
        upper = to;
        hint = null;
        see();
        play(1);
        if (p.won() && wonAt == 0) {
            wonAt = now();
            Account.solitaire(id, true);
            Game.play(SoundEvents.PLAYER_LEVELUP, 1.1f, 0.6f);
        }
    }

    /** The upper card under the cursor: its pile, and how many lie from it to the top. */
    private int[] find() {
        double w = wide() / 2, h = high() / 2.0;
        for (int i = 0; i < p.piles.size(); i++) for (int j = p.piles.get(i).cards.size() - 1; j >= 0; j--) {
            double[] a = at(i, j);
            if (Math.abs(mx - a[0]) <= w && Math.abs(my - a[1]) <= h) return new int[]{i, p.piles.get(i).cards.size() - j};
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (button != 0 || from >= 0) return false;
        if (help.click(463, 1, mx, my)) return click();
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
        if (wonAt > 0) return true;
        if (game != Patience.Game.FREECELL && over(x(0) - wide() / 2 - 2, y(0) - high() / 2.0 - 8, wide() + 14, high() + 12)) {
            if (p.deal()) moved(game == Patience.Game.KLONDIKE ? 1 : -1);
            else if (!p.piles.get(0).cards.isEmpty()) say(tr("fill"));
            return true;
        }
        int[] f = find();
        if (f == null || !p.takes(f[0], f[1])) return true;
        from = f[0];
        count = f[1];
        dragged = false;
        downX = mx;
        downY = my;
        double[] a = at(from, p.piles.get(from).cards.size() - count);
        grabX = a[0] - mx;
        grabY = a[1] - my;
        see();
        return true;
    }

    private boolean click() {
        Game.play(SoundEvents.UI_BUTTON_CLICK, 1, 0.4f);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button != 0 || from < 0) return false;
        mx = canvas.x(x);
        my = canvas.y(y);
        int a = from, n = count, to = -1;
        if (!dragged) to = p.best(a, n);
        else {
            // The place that lies nearest to the card in the hand.
            double near = 1e9, cx = mx + grabX, cy = my + grabY;
            for (int i = 0; i < p.piles.size(); i++) {
                if (!p.can(a, i, n)) continue;
                Patience.Pile q = p.piles.get(i);
                double[] b = at(i, Math.max(0, q.cards.size() - 1));
                double dx = Math.abs(cx - b[0]), dy = Math.abs(cy - b[1]);
                if (dx < wide() * 0.9 && (dy < high() * 0.9 || q.place == Patience.Place.COLUMN && cy > y(i) - high() * 0.6) && dx < near) {
                    near = dx;
                    to = i;
                }
            }
        }
        from = -1;
        if (to >= 0 && p.move(a, to, n)) moved(to);
        else {
            upper = a;
            see();
        }
        return true;
    }

    @Override
    public void onClose() {
        if (help.open()) help.close();
        else super.onClose();
    }
}

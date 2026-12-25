package azart.deck;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What one of the two sees. Places are points of a canvas of 480 by 270. */
public final class Board {
    public static final int GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890, GREEN = 0x70E0A0, RED = 0xFF7060;
    public static final int HAND = 74, SMALL = 28;

    /** A text of the game, its arguments may be texts too. */
    public record Text(String key, Object... args) {}

    public record Label(Text text, int x, int y, int color, boolean big) {}

    /** @param icon code of a card shown on it, or -1 */
    public record Button(int what, int n, Text text, int color, boolean on, int icon) {}

    /** A place on the table where a chosen card may be put. */
    public record Slot(int bit, int x, int y, Text text) {}

    /** A heap of closed cards. */
    public record Pile(int x, int y, int h, int count, int what) {}

    /** Eight numbers for each card: id, code (-1 closed), x, y, angle, height, and where it comes from. */
    public final List<int[]> cards = new ArrayList<>();
    public final Map<Integer, Integer> allowed = new HashMap<>();
    public final List<Label> labels = new ArrayList<>();
    public final List<Button> buttons = new ArrayList<>();
    public final List<Slot> slots = new ArrayList<>();
    public final List<Pile> piles = new ArrayList<>();
    /** Points of the score, drawn as pawns. */
    public final List<int[]> pawns = new ArrayList<>();
    /** Where vanished cards go. */
    public int[] exit = {240, -60};
    /** Where the words of each one appear. */
    public final int[][] mouths = {{92, 200}, {240, 60}, {240, 60}, {240, 60}};
    /** Small boxes with a color of their own: x, y, width, height, color. */
    public final List<int[]> marks = new ArrayList<>();
    public Text status;
    public boolean mine;

    public void card(Pack.Card c, boolean open, double x, double y, double angle, int h, int fx, int fy) {
        cards.add(new int[]{c.id(), open ? c.code() : -1, (int) Math.round(x), (int) Math.round(y), (int) Math.round(angle), h, fx, fy});
    }

    /** Own cards at the bottom, open. */
    public void hand(List<Pack.Card> l, int y, int fx, int fy) { fan(l, true, 240, y, HAND, 300, Math.min(l.size() <= 7 ? 8 : 6.5, 54.0 / Math.max(1, l.size() - 1)), fx, fy, 1); }

    /** The middle of the place of somebody in the upper row. @param k 1 is the first one to the left of the hero */
    public static int seat(int k, int n) { return n == 2 ? 240 : n == 3 ? k == 1 ? 150 : 330 : 110 + (k - 1) * 130; }

    /** Cards of another one in a row: only the backs. */
    public void row(List<Pack.Card> l, int x, int y, int h, int wide, int fx, int fy) {
        double step = Math.min(h * 0.55, (wide - h * 0.66) / Math.max(1, l.size() - 1));
        for (int i = 0; i < l.size(); i++) card(l.get(i), false, x + (i - (l.size() - 1) / 2.0) * step, y, 0, h, fx, fy);
    }

    /** A name, green while its owner thinks. */
    public void name(int seat, String text, int x, int y, boolean moves) {
        mouths[seat] = new int[]{x, y};
        labels.add(new Label(new Text("@" + text), x, y, moves ? GREEN : GOLD, false));
    }

    private void fan(List<Pack.Card> l, boolean open, int x, int y, int h, int radius, double step, int fx, int fy, int dir) {
        for (int i = 0; i < l.size(); i++) {
            double a = (i - (l.size() - 1) / 2.0) * step, t = Math.toRadians(a);
            card(l.get(i), open, x + radius * Math.sin(t), y + dir * radius * (1 - Math.cos(t)), a * dir, h, fx, fy);
        }
    }

    public void label(Text t, int x, int y, int color, boolean big) { labels.add(new Label(t, x, y, color, big)); }

    public void button(int what, int n, String key, int color) { buttons.add(new Button(what, n, new Text("deck.button." + key), color, true, -1)); }

    public void status(boolean mine, String key, Object... args) {
        this.mine = mine;
        status = new Text("deck.status." + key, args);
    }
}

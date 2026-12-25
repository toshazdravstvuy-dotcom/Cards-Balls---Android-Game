package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Dominoes with cards: a row for each suit grows from the seven to both sides. Whoever has no fitting card draws one, and then passes. */
final class Domino extends DeckGame {
    private static final int MIDDLE = 6;
    private final int hand;
    private final List<List<Card>> hands = lists(n);
    private final List<Card> laid = new ArrayList<>();
    private final List<Card> stock;
    /** The lowest and the highest rank of each row, from the ace to the king. The sevens lie there from the start. */
    private final int[] low = {6, 6, 6, 6}, high = {6, 6, 6, 6};
    private int now, given, passed;
    /** This turn a card has already been drawn. */
    private boolean drawn;

    Domino(Random r, int first, int n) {
        super(r, n);
        hand = 12 - n;
        stock = Pack.shuffled(r, false);
        for (Card c : new ArrayList<>(stock)) if (c.rank() == MIDDLE) {
            stock.remove(c);
            laid.add(c);
        }
        now = first < 0 ? r.nextInt(n) : first;
        pause = 14;
    }

    private boolean fits(Card c) { return c.rank() == low[c.suit()] - 1 || c.rank() == high[c.suit()] + 1; }

    private boolean can(int side) {
        for (Card c : hands.get(side)) if (fits(c)) return true;
        return false;
    }

    @Override
    public int turn() { return given < hand * n ? -1 : now; }

    @Override
    public void step() {
        hands.get(given++ % n).add(stock.remove(0));
        pause = given < hand * n ? 2 : 10;
    }

    private void next() {
        now = (now + 1) % n;
        drawn = false;
        pause = 6;
    }

    @Override
    public boolean act(int side, int what, int m) {
        if (side != turn()) return false;
        List<Card> own = hands.get(side);
        if (what == PLAY) {
            Card c = find(own, m / 16);
            if (c == null || !fits(c)) return false;
            own.remove(c);
            laid.add(c);
            low[c.suit()] = Math.min(low[c.suit()], c.rank());
            high[c.suit()] = Math.max(high[c.suit()], c.rank());
            passed = 0;
            if (own.isEmpty()) winner = side;
            else next();
            return true;
        }
        if (can(side)) return false;
        if (what == HIT && !drawn && !stock.isEmpty()) {
            own.add(stock.remove(0));
            drawn = true;
            // Nothing again: the turn is over by itself.
            if (can(side)) pause = 6;
            else {
                say(side, "pass");
                next();
            }
            return true;
        }
        if (what != STAND || !drawn && !stock.isEmpty()) return false;
        say(side, "pass");
        passed++;
        // It cannot happen while cards are in the hands, but nobody should wait forever.
        if (passed > 2 * n) winner = DRAW;
        else next();
        return true;
    }

    @Override
    public void bot(int side, Style s) {
        Card best = null;
        double worth = -1e9;
        for (Card c : hands.get(side)) if (fits(c)) {
            // Good is what opens the way for own cards, bad what opens it only for the other one.
            double w = r.nextDouble() * (1.2 - s.skill()) * 6;
            int dir = c.rank() < MIDDLE ? -1 : 1, mine = 0;
            for (Card o : hands.get(side)) if (o != c && o.suit() == c.suit() && (o.rank() - c.rank()) * dir > 0) {
                mine++;
                w += Math.abs(o.rank() - MIDDLE) * 0.6;
            }
            boolean end = c.rank() == 0 || c.rank() == 12;
            if (mine == 0 && !end) w -= 3;
            if (w > worth) {
                worth = w;
                best = c;
            }
        }
        if (best != null) act(side, PLAY, best.id() * 16 + 7);
        else act(side, !drawn && !stock.isEmpty() ? HIT : STAND, 0);
    }

    @Override
    public void show(int side, Board b) {
        int px = 55, py = 68;
        boolean me = turn() == side, stuck = me && !can(side);
        if (!stock.isEmpty()) {
            b.piles.add(new Board.Pile(px, py, 44, stock.size(), stuck && !drawn ? HIT : -1));
            b.label(new Text("deck.count", stock.size()), px, py + 30, Board.DIM, false);
        }
        b.exit = new int[]{240, -40};
        for (int k = 1; k < n; k++) {
            int s = (side + k) % n, x = n == 2 ? 240 : n == 3 ? 60 + k * 120 : 40 + k * 100;
            b.row(hands.get(s), x, 29, 26, n == 2 ? 140 : 92, px, py);
            b.name(s, names[s] + ": " + hands.get(s).size(), x, 8, turn() == s);
        }
        for (Card c : laid) b.card(c, true, 97.2 + c.rank() * 27.14, 69.3 + c.suit() * 43.93, 0, 37, 240, 135);
        List<Card> own = new ArrayList<>(hands.get(side));
        own.sort(Comparator.comparingInt(Card::suit).thenComparingInt(Card::rank));
        double step = Math.min(30, 230.0 / Math.max(1, own.size() - 1));
        for (int i = 0; i < own.size(); i++) b.card(own.get(i), true, 240 + (i - (own.size() - 1) / 2.0) * step, me && fits(own.get(i)) ? 239 : 247, 0, 54, px, py);
        if (me) for (Card c : own) if (fits(c)) b.allowed.put(c.id(), 1 << 7);
        if (turn() < 0) b.status(false, "deal");
        else b.status(me, !me ? "lays" : !stuck ? "lay" : !drawn && !stock.isEmpty() ? "draw" : "nothing");
        if (!stuck) return;
        if (!drawn && !stock.isEmpty()) b.button(HIT, 0, "draw", 0);
        else b.button(STAND, 0, "pass", 1);
    }
}

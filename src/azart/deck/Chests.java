package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** "Little chests": ask for a rank, then guess the suits, four of a kind make a chest. */
public final class Chests extends DeckGame {
    private enum Phase { DRAW, ASK, ANSWER, SUIT, REPLY }

    private static final int HAND = 6, REFILL = 4;
    private final List<List<Card>> hands = lists(n);
    private final List<List<Card>> chests = lists(n);
    private final List<Card> stock;
    private final List<Integer> draws = new ArrayList<>();
    /** What everybody has heard about the ranks of each: 1 he has it, -1 he has not. */
    private final int[][] known = new int[n][13];
    private Phase phase = Phase.DRAW;
    private int asker, asked, rank, suit, tried;

    public Chests(Random r, int first, int n) {
        super(r, n);
        stock = Pack.shuffled(r, true);
        asker = first < 0 ? r.nextInt(n) : first;
        for (int i = 0; i < HAND * n; i++) draws.add(i % n);
        pause = 14;
    }

    /** The next one around the table who still has cards. */
    private int after(int side) {
        for (int k = 1; k < n; k++) if (!hands.get((side + k) % n).isEmpty()) return (side + k) % n;
        return (side + 1) % n;
    }

    private List<Card> of(int side, int rank) {
        List<Card> l = new ArrayList<>();
        for (Card c : hands.get(side)) if (c.rank() == rank) l.add(c);
        return l;
    }

    private void take(int side, Card c) {
        hands.get(side).add(c);
        List<Card> same = of(side, c.rank());
        if (same.size() < 4) return;
        hands.get(side).removeAll(same);
        same.sort(Comparator.comparingInt(Card::suit));
        chests.get(side).addAll(same);
        for (int[] k : known) k[c.rank()] = -1;
        say(side, "chest", name(c.rank()));
        pause = 20;
    }

    private static Text name(int rank) { return new Text("deck.ranks." + rank); }

    @Override
    public int turn() {
        return switch (phase) {
            case DRAW -> -1;
            case ASK, SUIT -> asker;
            case ANSWER, REPLY -> asked;
        };
    }

    @Override
    public void step() {
        if (!draws.isEmpty() && !stock.isEmpty()) {
            int s = draws.remove(0);
            pause = 5;
            // A new card may be of any rank.
            for (int i = 0; i < 13; i++) if (known[s][i] < 0) known[s][i] = 0;
            take(s, stock.remove(0));
            return;
        }
        draws.clear();
        int all = 0, best = 0;
        for (int i = 0; i < n; i++) {
            all += chests.get(i).size();
            if (chests.get(i).size() > chests.get(best).size()) best = i;
        }
        if (all == 36) {
            int equal = 0;
            for (List<Card> c : chests) if (c.size() == chests.get(best).size()) equal++;
            winner = equal > 1 && chests.get(0).size() == chests.get(best).size() ? DRAW : best;
            return;
        }
        if (hands.get(asker).isEmpty()) {
            if (stock.isEmpty()) asker = after(asker);
            else for (int i = 0; i < REFILL; i++) draws.add(asker);
            return;
        }
        if (hands.get(after(asker)).isEmpty()) {
            // Nobody is left to be asked: the others draw first.
            for (int k = 1; k < n; k++) for (int i = 0; i < REFILL; i++) draws.add((asker + k) % n);
            return;
        }
        phase = Phase.ASK;
        pause = 4;
    }

    private void miss() {
        draws.add(asker);
        asker = asked;
        phase = Phase.DRAW;
        pause = 16;
    }

    @Override
    public boolean act(int side, int what, int m) {
        if (side != turn()) return false;
        switch (phase) {
            case ASK -> {
                Card c = what == PLAY ? find(hands.get(side), m / 16) : null;
                int to = (side + 1 + m % 16) % n;
                if (c == null || m % 16 >= n - 1 || hands.get(to).isEmpty()) return false;
                asked = to;
                rank = c.rank();
                tried = 0;
                for (Card o : of(side, rank)) tried |= 1 << o.suit();
                known[side][rank] = 1;
                say(side, "ask", name(rank));
                phase = Phase.ANSWER;
                pause = 10;
                return true;
            }
            case ANSWER -> {
                boolean has = !of(side, rank).isEmpty();
                // Only the truth is said at this table.
                if (what != (has ? HAVE : NONE)) return false;
                say(side, has ? "have" : "none");
                known[side][rank] = has ? 1 : -1;
                if (has) {
                    phase = Phase.SUIT;
                    pause = 10;
                } else {
                    miss();
                }
                return true;
            }
            case SUIT -> {
                if (what != SUIT || m < 0 || m > 3 || (tried >> m & 1) != 0) return false;
                suit = m;
                say(side, "suit", new Text("deck.suit." + m));
                phase = Phase.REPLY;
                pause = 10;
                return true;
            }
            case REPLY -> {
                Card hit = null;
                for (Card c : of(side, rank)) if (c.suit() == suit) hit = c;
                if (what != (hit != null ? HAVE : NONE)) return false;
                say(side, hit != null ? "yes" : "no");
                pause = 12;
                tried |= 1 << suit;
                if (hit == null) {
                    miss();
                    return true;
                }
                hands.get(side).remove(hit);
                take(asker, hit);
                if (of(side, rank).isEmpty()) {
                    // All of them are found, he may ask again.
                    known[side][rank] = -1;
                    phase = Phase.DRAW;
                } else phase = Phase.SUIT;
                return true;
            }
            default -> { return false; }
        }
    }

    @Override
    public void bot(int side, Style s) {
        switch (phase) {
            case ASK -> {
                Card best = null;
                int whom = 0;
                double worth = -1e9;
                for (int k = 0; k < n - 1; k++) if (!hands.get((side + 1 + k) % n).isEmpty()) for (Card c : hands.get(side)) {
                    double w = r.nextDouble() * (2 - s.skill()) + of(side, c.rank()).size() * s.skill();
                    if (r.nextDouble() < s.memory()) w += known[(side + 1 + k) % n][c.rank()] * 6;
                    if (w > worth) {
                        worth = w;
                        best = c;
                        whom = k;
                    }
                }
                act(side, PLAY, best.id() * 16 + whom);
            }
            case ANSWER -> act(side, of(side, rank).isEmpty() ? NONE : HAVE, 0);
            case SUIT -> {
                List<Integer> free = new ArrayList<>();
                for (int i = 0; i < 4; i++) if ((tried >> i & 1) == 0) free.add(i);
                act(side, SUIT, free.get(r.nextInt(free.size())));
            }
            case REPLY -> {
                boolean has = false;
                for (Card c : of(side, rank)) has |= c.suit() == suit;
                act(side, has ? HAVE : NONE, 0);
            }
            default -> {}
        }
    }

    @Override
    public void show(int side, Board b) {
        int px = 216, py = 134;
        if (!stock.isEmpty()) b.piles.add(new Board.Pile(px, py, 43, stock.size(), -1));
        b.label(new Text("deck.count", stock.size()), 190, 141, Board.DIM, false);
        // Every chest has its own place: the upper row belongs to all the others together.
        int up = 0;
        for (int k = 0; k < n; k++) {
            int s = (side + k) % n, x = Board.seat(Math.max(1, k), n);
            List<Card> l = chests.get(s);
            for (int i = 0; i < l.size(); i++) {
                int at = k == 0 ? i / 4 : up + i / 4;
                b.card(l.get(i), true, 104.4 + Math.min(8, at) * 38.2 + i % 4 * 1.5, (k == 0 ? 221 : 45.5) + i % 4, 0, 42, px, py);
            }
            if (k == 0) {
                b.label(new Text("deck.count", l.size() / 4), 74, 215, Board.GOLD, true);
                continue;
            }
            up += l.size() / 4;
            b.row(hands.get(s), x, 93, 26, n == 2 ? 130 : 100, px, py);
            b.name(s, names[s] + ": " + l.size() / 4, x, 75, turn() == s);
            if (n > 2 && phase == Phase.ASK && turn() == side && !hands.get(s).isEmpty()) b.slots.add(new Board.Slot(k - 1, x, 93, null));
        }
        if (phase != Phase.DRAW && phase != Phase.ASK) b.label(name(rank), 264, 135, Board.GOLD, false);
        List<Card> l = new ArrayList<>(hands.get(side));
        l.sort(Comparator.comparingInt(Card::might).thenComparingInt(Card::suit));
        double step = Math.min(36, 290.0 / Math.max(1, l.size() - 1));
        for (int i = 0; i < l.size(); i++) b.card(l.get(i), true, 240 + (i - (l.size() - 1) / 2.0) * step, 178, 0, 52, px, py);
        boolean me = turn() == side;
        switch (phase) {
            case DRAW -> b.status(false, "deal");
            case ASK -> b.status(me, me ? n > 2 ? "ask_whom" : "ask" : "asks");
            case ANSWER -> b.status(me, me ? "answer" : "answers", name(rank));
            case SUIT -> b.status(me, me ? "suit" : "suits", name(rank));
            case REPLY -> b.status(me, me ? "reply" : "answers", name(rank), new Text("deck.suit." + suit));
        }
        if (!me) return;
        if (phase == Phase.ASK) for (Card c : l) {
            int m = 0;
            for (int k = 1; k < n; k++) if (!hands.get((side + k) % n).isEmpty()) m |= 1 << k - 1;
            b.allowed.put(c.id(), m);
        }
        else if (phase == Phase.SUIT) {
            for (int i = 0; i < 4; i++) b.buttons.add(new Board.Button(SUIT, i, new Text("deck.suit." + i), 2, (tried >> i & 1) == 0, i * 13));
        } else if (phase == Phase.ANSWER) {
            b.button(HAVE, 0, "have", 0);
            b.button(NONE, 0, "none", 1);
        } else {
            b.button(HAVE, 0, "yes", 0);
            b.button(NONE, 0, "no", 1);
        }
    }
}

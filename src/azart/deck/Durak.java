package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/** "Fool" for two to four with 36 cards: the plain one with throwing in, or the one where an attack may be passed on. */
public final class Durak extends DeckGame {
    private enum Phase { DRAW, ATTACK, DEFEND, TAKING }

    public final boolean passing;
    private final List<List<Card>> hands = lists(n);
    private final List<Card> stock;
    private final Card trump;
    /** Attacking card and the one that has beaten it or null. */
    private final List<Card[]> table = new ArrayList<>();
    private final Deque<Integer> draws = new ArrayDeque<>();
    private Phase phase = Phase.DRAW;
    /** Whoever has said that he adds nothing more, one bit for each. */
    private int attacker, defender, cap, beaten, enough;

    public Durak(Random r, boolean passing, int first, int n) {
        super(r, n);
        this.passing = passing;
        stock = Pack.shuffled(r, true);
        trump = stock.get(stock.size() - 1);
        attacker = first;
        for (int i = 0; i < 6 * n; i++) draws.add(i % n);
        pause = 14;
    }

    /** The next one to the left who still has cards. */
    private int after(int side) {
        for (int k = 1; k < n; k++) if (!hands.get((side + k) % n).isEmpty()) return (side + k) % n;
        return side;
    }

    private int power(Card c) { return c.might() + (c.suit() == trump.suit() ? 100 : 0); }

    private boolean beats(Card by, Card what) { return by.suit() == what.suit() ? by.might() > what.might() : by.suit() == trump.suit(); }

    private boolean covered() {
        for (Card[] c : table) if (c[1] == null) return false;
        return true;
    }

    private boolean onTable(int rank) {
        for (Card[] t : table) for (Card c : t) if (c != null && c.rank() == rank) return true;
        return false;
    }

    /** Places where the card may go now, one bit for each. */
    int allowed(int side, Card c) {
        if (phase == Phase.ATTACK || phase == Phase.TAKING) return side != defender && table.size() < cap && (table.isEmpty() ? side == attacker : onTable(c.rank())) ? 1 << 7 : 0;
        if (phase != Phase.DEFEND || side != defender) return 0;
        int m = 0;
        boolean clean = true;
        for (int i = 0; i < table.size(); i++) {
            if (table.get(i)[1] != null) clean = false;
            else if (beats(c, table.get(i)[0])) m |= 1 << i;
        }
        // Who passes on needs a neighbour with enough cards.
        if (passing && clean && table.get(0)[0].rank() == c.rank() && hands.get(after(side)).size() > table.size()) m |= 1 << 6;
        return m;
    }

    private boolean can(int side) {
        for (Card c : hands.get(side)) if (allowed(side, c) != 0) return true;
        return false;
    }

    @Override
    public int turn() {
        return switch (phase) {
            case DRAW -> -1;
            case DEFEND -> defender;
            default -> {
                if (table.isEmpty()) yield attacker;
                // First the attacker may add, then the others around the table.
                for (int k = 0; k < n; k++) {
                    int s = (attacker + k) % n;
                    if (s != defender && (enough >> s & 1) == 0 && can(s)) yield s;
                }
                yield -1;
            }
        };
    }

    @Override
    public void step() {
        if (phase != Phase.DRAW) {
            finish();
            return;
        }
        if (!draws.isEmpty() && !stock.isEmpty()) {
            hands.get(draws.poll()).add(stock.remove(0));
            pause = n == 2 ? 4 : 3;
            return;
        }
        draws.clear();
        int alive = 0, one = 0;
        for (int s = 0; s < n; s++) if (!hands.get(s).isEmpty()) {
            alive++;
            one = s;
        }
        if (alive == 0) {
            winner = DRAW;
            return;
        }
        if (alive == 1) {
            loser = one;
            winner = one == 0 ? 1 : 0;
            return;
        }
        // The hero is out and cannot be the fool any more, the others need not be watched.
        if (hands.get(0).isEmpty()) {
            winner = 0;
            return;
        }
        if (attacker < 0) {
            // The lowest trump begins.
            int best = 999;
            attacker = r.nextInt(n);
            for (int s = 0; s < n; s++) for (Card c : hands.get(s)) if (c.suit() == trump.suit() && c.might() < best) {
                best = c.might();
                attacker = s;
            }
        }
        if (hands.get(attacker).isEmpty()) attacker = after(attacker);
        defender = after(attacker);
        cap = Math.min(6, hands.get(defender).size());
        enough = 0;
        phase = Phase.ATTACK;
        pause = 6;
    }

    private void finish() {
        boolean taken = phase == Phase.TAKING;
        for (Card[] t : table) for (Card c : t) if (c != null) {
            if (taken) hands.get(defender).add(c);
            else beaten++;
        }
        table.clear();
        // The one who has been attacked draws last.
        for (int k = 0; k <= n; k++) {
            int s = k == n ? defender : (attacker + k) % n;
            if (k < n && s == defender) continue;
            for (int i = hands.get(s).size(); i < 6; i++) draws.add(s);
        }
        attacker = taken ? (defender + 1) % n : defender;
        phase = Phase.DRAW;
        pause = 14;
    }

    @Override
    public boolean act(int side, int what, int m) {
        if (side != turn()) return false;
        if (what == TAKE && phase == Phase.DEFEND) {
            phase = Phase.TAKING;
            enough = 0;
            say(side, "take");
            pause = 8;
            return true;
        }
        if (what == DONE && !table.isEmpty() && phase != Phase.DEFEND) {
            enough |= 1 << side;
            say(side, phase == Phase.TAKING ? "enough" : "beaten");
            if (turn() < 0) finish();
            else pause = 6;
            return true;
        }
        if (what != PLAY || m < 0) return false;
        Card c = find(hands.get(side), m / 16);
        int at = m % 16;
        if (c == null || at > 7 || (allowed(side, c) >> at & 1) == 0) return false;
        hands.get(side).remove(c);
        enough = 0;
        pause = 9;
        if (at < 6) {
            table.get(at)[1] = c;
            if (covered()) phase = Phase.ATTACK;
        } else {
            table.add(new Card[]{c, null});
            if (at == 6) {
                attacker = side;
                defender = after(side);
                cap = Math.min(6, hands.get(defender).size());
                say(side, "pass_on");
            } else if (phase == Phase.ATTACK) phase = Phase.DEFEND;
        }
        return true;
    }

    // ---- a bot ----

    @Override
    public void bot(int side, Style s) {
        List<Card> own = new ArrayList<>(hands.get(side));
        own.sort(Comparator.comparingInt(this::power));
        boolean clever = r.nextDouble() < s.skill(), late = stock.isEmpty();
        if (phase == Phase.DEFEND) {
            defend(side, s, own, clever, late);
            return;
        }
        Card best = null;
        double worth = 1e9;
        for (Card c : own) {
            if (allowed(side, c) == 0) continue;
            double w = power(c);
            if (!clever) w = w * 0.3 + r.nextInt(40 + (int) (160 * (1 - s.skill())));
            else {
                int same = 0;
                for (Card o : own) if (o.rank() == c.rank()) same++;
                if (table.isEmpty()) w -= same * 1.6;
                // At the end everybody who counts knows the other hand.
                if (late && s.memory() > r.nextDouble()) {
                    boolean stops = false;
                    for (Card o : hands.get(defender)) stops |= beats(o, c);
                    if (!stops) w -= 60;
                }
            }
            if (w < worth) {
                worth = w;
                best = c;
            }
        }
        if (best == null) {
            act(side, DONE, 0);
            return;
        }
        // Trumps and high cards are not thrown in for nothing.
        double most = late ? 200 : phase == Phase.TAKING ? 9 + s.bold() * 3 : 12 + s.bold();
        if (table.isEmpty() || power(best) <= most || !clever && r.nextDouble() < s.bold() * 0.3) act(side, PLAY, best.id() * 16 + 7);
        else act(side, DONE, 0);
    }

    private void defend(int side, Style s, List<Card> own, boolean clever, boolean late) {
        for (Card c : own) if ((allowed(side, c) >> 6 & 1) != 0 && (c.suit() != trump.suit() || late) && (clever || r.nextInt(3) == 0)) {
            act(side, PLAY, c.id() * 16 + 6);
            return;
        }
        // The price of beating everything that lies open.
        List<Card> left = new ArrayList<>(own);
        int price = 0, first = -1;
        Card with = null;
        for (int i = 0; i < table.size(); i++) {
            if (table.get(i)[1] != null) continue;
            Card by = null;
            for (Card c : left) if (beats(c, table.get(i)[0])) {
                by = c;
                // Who does not think takes the first one that fits.
                if (clever || r.nextBoolean()) break;
            }
            if (by == null) {
                act(side, TAKE, 0);
                return;
            }
            left.remove(by);
            price += by.suit() == trump.suit() ? by.might() : 0;
            if (first < 0) {
                first = i;
                with = by;
            }
        }
        if (clever && !late && price > 20 + s.bold() * 10 && table.size() < 3) act(side, TAKE, 0);
        else act(side, PLAY, with.id() * 16 + first);
    }

    // ---- the picture ----

    @Override
    public void show(int side, Board b) {
        int px = 77, py = 87;
        if (stock.size() > 1) b.piles.add(new Board.Pile(px, py, 46, stock.size() - 1, -1));
        if (!stock.isEmpty()) {
            b.card(trump, true, px + 20, py + 4, 90, 46, px, py);
            b.label(new Text("deck.count", stock.size()), px, py + 34, Board.DIM, false);
        } else b.label(new Text("deck.trump", new Text("deck.suit." + trump.suit())), px + 8, py, Board.GOLD, false);
        if (beaten > 0) b.piles.add(new Board.Pile(403, 90, 46, beaten, -1));
        b.exit = new int[]{403, 90};
        for (int k = 1; k < n; k++) {
            int o = (side + k) % n, x = Board.seat(k, n);
            b.row(hands.get(o), x, 44, 30, n == 2 ? 130 : 104, px, py);
            b.name(o, names[o], x, 22, turn() == o);
            if (phase != Phase.DRAW && o == defender) b.marks.add(new int[]{x - 16, 62, 32, 2, 0xFFF0C860});
        }
        boolean pass = false;
        List<Card> own = new ArrayList<>(hands.get(side));
        own.sort(Comparator.comparingInt((Card c) -> c.suit() == trump.suit() ? 4 : c.suit()).thenComparingInt(Card::might));
        if (turn() == side) for (Card c : own) {
            int m = allowed(side, c);
            if (m != 0) b.allowed.put(c.id(), m);
            pass |= (m >> 6 & 1) != 0;
        }
        for (int i = 0; i < table.size() + (pass ? 1 : 0); i++) {
            int x = 200 + i % 3 * 40, y = 108 + i / 3 * 53;
            if (i == table.size()) {
                b.slots.add(new Board.Slot(6, x, y, new Text("deck.button.pass_on")));
                continue;
            }
            Card[] t = table.get(i);
            b.card(t[0], true, x - 3, y - 3, -2, 44, 240, 42);
            if (t[1] != null) b.card(t[1], true, x + 5, y + 5, 8, 44, 240, 42);
            else b.slots.add(new Board.Slot(i, x - 3, y - 3, null));
        }
        b.hand(own, 232, px, py);
        boolean me = turn() == side;
        if (phase == Phase.DRAW || turn() < 0) b.status(false, "deal");
        else if (phase == Phase.DEFEND) b.status(me, me ? "beat" : "beats");
        else if (phase == Phase.TAKING) b.status(me, me ? "add_more" : "adds");
        else b.status(me, me ? table.isEmpty() ? "attack" : "throw_in" : "attacks");
        if (!me) return;
        if (phase == Phase.DEFEND) b.button(TAKE, 0, "take", 1);
        else if (!table.isEmpty()) b.button(DONE, 0, phase == Phase.TAKING ? "enough" : "beaten", 0);
    }
}

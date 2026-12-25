package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** "Drunkard": both open the upper card, the higher one takes, equal ones make a dispute. Only the six beats the ace. */
public final class Drunkard extends DeckGame {
    private static final int MOST = 150;
    private final List<List<Card>> piles = lists(n);
    /** What lies on the table, closed cards of a dispute too. */
    private final List<List<Card>> laid = lists(n), closed = lists(n);
    /** Who opens a card now, and who has done it. */
    private final boolean[] plays = new boolean[n], ready = new boolean[n];
    private boolean auto;
    private int rounds, last = -1;

    public Drunkard(Random r, int n) {
        super(r, n);
        List<Card> all = Pack.shuffled(r, true);
        for (int i = 0; i < all.size(); i++) piles.get(i % n).add(all.get(i));
        java.util.Arrays.fill(plays, true);
        pause = 16;
    }

    /** All open at the same time, only the hero is waited for. */
    @Override
    public int turn() { return plays[0] && !ready[0] && !auto ? 0 : -1; }

    private void open(int s) {
        laid.get(s).add(piles.get(s).remove(0));
        ready[s] = true;
        pause = Math.max(pause, 5);
    }

    /** Who lets the cards run by themselves does not want to wait. */
    private int quick(int ticks) { return auto ? ticks / 2 : ticks; }

    private Card top(int s) { return laid.get(s).get(laid.get(s).size() - 1); }

    /** The highest cards of those who play now. A six on the table is stronger than an ace. */
    private List<Integer> best() {
        boolean ace = false;
        for (int s = 0; s < n; s++) ace |= plays[s] && top(s).rank() == 0;
        List<Integer> l = new ArrayList<>();
        int most = 0;
        for (int s = 0; s < n; s++) if (plays[s]) {
            int w = ace && top(s).rank() == 5 ? 15 : top(s).might();
            if (w > most) l.clear();
            if (w >= most) l.add(s);
            most = Math.max(most, w);
        }
        return l;
    }

    @Override
    public void step() {
        boolean opened = false;
        for (int s = 0; s < n; s++) if (plays[s] && !ready[s]) {
            open(s);
            opened = true;
        }
        if (opened) {
            pause = quick(12);
            return;
        }
        List<Integer> top = best();
        if (top.size() > 1) {
            if (last != 90) {
                last = 90;
                say(top.get(0), "dispute");
                pause = 18;
                return;
            }
            last = -1;
            // Who has nothing to argue with gives in.
            List<Integer> rich = new ArrayList<>();
            for (int s : top) if (!piles.get(s).isEmpty()) rich.add(s);
            if (rich.isEmpty()) {
                if (n == 2) winner = DRAW;
                else take(top.get(r.nextInt(top.size())));
                return;
            }
            for (int s = 0; s < n; s++) {
                plays[s] = rich.contains(s);
                ready[s] = false;
                if (!plays[s] || rich.size() < 2 || piles.get(s).size() < 2) continue;
                Card c = piles.get(s).remove(0);
                laid.get(s).add(c);
                closed.get(s).add(c);
            }
            if (rich.size() == 1) take(rich.get(0));
            pause = 12;
            return;
        }
        int w = top.get(0);
        if (last != w) {
            // First everybody sees who takes.
            last = w;
            if (laid.get(w).size() > 1) say(w, "mine");
            pause = quick(18);
            return;
        }
        take(w);
    }

    private void take(int w) {
        last = -1;
        List<Card> all = new ArrayList<>();
        for (List<Card> l : laid) all.addAll(l);
        Collections.shuffle(all, r);
        piles.get(w).addAll(all);
        int alive = 0, most = 0;
        for (int s = 0; s < n; s++) {
            laid.get(s).clear();
            closed.get(s).clear();
            ready[s] = false;
            plays[s] = !piles.get(s).isEmpty();
            if (plays[s]) alive++;
            if (piles.get(s).size() > piles.get(most).size()) most = s;
        }
        taker = w;
        pause = quick(10);
        rounds++;
        if (alive == 1 || !plays[0]) winner = w;
        else if (rounds >= MOST) winner = most;
    }

    private int taker = -1;

    @Override
    public boolean act(int side, int what, int m) {
        if (what == AUTO) {
            auto = !auto;
            return true;
        }
        if (what != FLIP || side != turn()) return false;
        open(side);
        return true;
    }

    @Override
    public void bot(int side, Style s) {}

    private int[] pile(int k) { return k == 0 ? new int[]{348, 215} : n == 2 ? new int[]{131, 54} : new int[]{Board.seat(k, n) - 48, 56}; }

    @Override
    public void show(int side, Board b) {
        for (int k = 0; k < n; k++) {
            int s = (side + k) % n, m = piles.get(s).size(), x = pile(k)[0], y = pile(k)[1], h = k == 0 || n == 2 ? 56 : 44, cx = k == 0 ? 240 : Board.seat(k, n);
            if (m > 0) b.piles.add(new Board.Pile(x, y, h, m, k == 0 && turn() == side ? FLIP : -1));
            // For two the number of cards stands in the ring beside the pile.
            if (k == 0) b.label(new Text("deck.count", m), 175, 229, Board.TEXT, true);
            else {
                b.name(s, names[s] + ": " + m, n == 2 ? 304 : cx, n == 2 ? 68 : 26, false);
                if (n == 2) b.label(new Text("deck.count", m), 304, 41, Board.TEXT, true);
            }
            List<Card> l = laid.get(s);
            for (int i = 0; i < l.size(); i++) {
                boolean shut = closed.get(s).contains(l.get(i));
                b.card(l.get(i), !shut, cx + (k == 0 ? -1 : 1) * i * 13, k == 0 ? 177 : 93, i == 0 ? 0 : k == 0 ? -4 : 5, k == 0 || n == 2 ? 54 : 50, x, y);
            }
        }
        b.exit = pile(taker < 0 ? 0 : (taker - side + n) % n);
        if (turn() == side) b.status(true, "flip");
        else if (last == 90) b.status(false, "dispute");
        else b.status(false, "compare");
        b.button(AUTO, 0, auto ? "auto_off" : "auto", 2);
    }
}

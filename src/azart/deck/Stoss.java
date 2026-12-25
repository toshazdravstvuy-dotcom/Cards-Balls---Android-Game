package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Classic faro, "stoss". One picks a card and lays it closed, the banker deals pairs: the right card is his, the left one belongs to the other.
 * If the rank falls to the right or on both sides, the bank wins, if to the left, the other one. A bent corner makes the round worth two points.
 */
public final class Stoss extends DeckGame {
    private enum Phase { PICK, READY, RIGHT, LEFT, NEXT }

    private static final int POINTS = 5;
    private final int[] score = new int[2];
    private final List<Card> right = new ArrayList<>(), left = new ArrayList<>();
    private List<Card> stock, book;
    private Card pick;
    private Phase phase = Phase.PICK;
    private int bank, given, won = -1;
    private boolean bent;

    public Stoss(Random r, int first, int n) {
        super(r, 2);
        bank = first < 0 ? 1 : 1 - first;
        fresh();
        pause = 12;
    }

    private void fresh() {
        stock = new ArrayList<>();
        for (Card c : Pack.shuffled(r, false)) stock.add(new Card(c.id() + given, c.code()));
        // The other one picks from a deck of his own.
        book = new ArrayList<>();
        int suit = r.nextInt(4);
        for (int i = 0; i < 13; i++) book.add(new Card(given + 53 + i, suit * 13 + (i + 1) % 13));
        given += 66;
        pick = null;
        bent = false;
        right.clear();
        left.clear();
        won = -1;
        phase = Phase.PICK;
    }

    @Override
    public int turn() { return phase == Phase.PICK ? 1 - bank : phase == Phase.READY ? bank : -1; }

    @Override
    public void step() {
        switch (phase) {
            case RIGHT -> {
                right.add(stock.remove(0));
                phase = Phase.LEFT;
                pause = 11;
            }
            case LEFT -> {
                left.add(stock.remove(0));
                boolean a = right.get(right.size() - 1).rank() == pick.rank(), b = left.get(left.size() - 1).rank() == pick.rank();
                if (a || b) {
                    won = a ? bank : 1 - bank;
                    score[won] += bent ? 2 : 1;
                    phase = Phase.NEXT;
                    pause = 70;
                } else {
                    phase = Phase.RIGHT;
                    pause = 15;
                }
            }
            default -> {
                if (score[won] >= POINTS) {
                    winner = won;
                    return;
                }
                bank = 1 - bank;
                fresh();
                pause = 14;
            }
        }
    }

    @Override
    public boolean act(int side, int what, int n) {
        if (side != turn()) return false;
        if (phase == Phase.READY) {
            if (what != DEAL) return false;
            phase = Phase.RIGHT;
            say(side, "deal");
            pause = 6;
            return true;
        }
        if (what == BEND) {
            bent = !bent;
            return true;
        }
        Card c = what == PLAY ? find(book, n / 16) : null;
        if (c == null) return false;
        pick = c;
        book.remove(c);
        say(side, bent ? "bent" : "picked");
        phase = Phase.READY;
        pause = 12;
        return true;
    }

    @Override
    public void bot(int side, Style s) {
        if (phase == Phase.READY) {
            act(side, DEAL, 0);
            return;
        }
        // The bold ones bend the corner, the clever ones when they are behind.
        if (r.nextDouble() < s.bold() * 0.5 || score[side] + 1 < score[1 - side] && r.nextDouble() < s.skill()) act(side, BEND, 0);
        act(side, PLAY, book.get(r.nextInt(book.size())).id() * 16 + 7);
    }

    @Override
    public void show(int side, Board b) {
        int px = 145, py = 68;
        boolean banker = bank == side;
        if (!stock.isEmpty()) b.piles.add(new Board.Pile(px, py, 46, stock.size(), -1));
        // Only the last three pairs stay on the table.
        for (int k = 0; k < 2; k++) {
            List<Card> l = k == 0 ? right : left;
            for (int i = Math.max(0, l.size() - 3); i < l.size(); i++) b.card(l.get(i), true, k == 0 ? 122 : 83, (k == 0 ? 130 : 136) - (l.size() - 1 - i) * 3, (l.size() - 1 - i) * 3, 46, px, py);
        }
        b.exit = new int[]{145, 68};
        b.name(1 - side, names[1 - side], 212, 50, turn() == 1 - side);
        if (pick != null) b.card(pick, won >= 0 || !banker, 142, 204, bent ? 9 : 0, 46, 142, 204);
        // Every rank has a place of its own on the cloth.
        for (int i = 0; i < book.size(); i++) {
            Card c = book.get(i);
            int n = c.rank();
            // The other one keeps his in the hand: a gap on the cloth would tell which card is gone.
            if (banker) b.card(c, false, 262 + i * 13, 52, 0, 30, 262, 52);
            else b.card(c, true, n < 6 ? 209.5 + n * 38.5 : 190 + (n - 6) * 38.5, n < 6 ? 107.5 : 162.5, 0, 45, px, py);
            if (!banker && pick == null && turn() == side) b.allowed.put(c.id(), 1 << 7);
        }
        if (bent && pick != null) b.label(new Text("deck.bent"), 142, 236, Board.GOLD, false);
        for (int k = 0; k < 2; k++) {
            b.label(new Text(k == 0 ? "deck.you" : "deck.he"), 46, k == 0 ? 210 : 191, Board.DIM, false);
            for (int i = 0; i < score[k == 0 ? side : 1 - side] && i < POINTS; i++) b.pawns.add(new int[]{66 + i * 11, k == 0 ? 217 : 191});
        }
        b.label(new Text(banker ? "deck.bank_own" : "deck.bank_his"), 104, 171, Board.DIM, false);
        boolean me = turn() == side;
        if (phase == Phase.NEXT) b.status(won == side, won == side ? "round_won" : "round_lost");
        else if (phase == Phase.PICK) b.status(me, me ? "pick" : "picks");
        else if (phase == Phase.READY) b.status(me, me ? "ready" : "readies");
        else b.status(false, "dealing");
        if (!me) return;
        if (phase == Phase.PICK) b.button(BEND, 0, bent ? "unbend" : "bend", bent ? 0 : 2);
        else b.button(DEAL, 0, "deal", 0);
    }
}

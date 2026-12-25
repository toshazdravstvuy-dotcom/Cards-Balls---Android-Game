package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** "Twenty-one points" with 36 cards: jack 2, queen 3, king 4, ace 11, two aces win at once. The bank changes hands, three rounds win. */
public final class Points extends DeckGame {
    private enum Phase { DRAW, PLAYER, SHOW, NEXT }

    private static final int WINS = 3;
    private final List<List<Card>> hands = lists(n);
    private final int[] score = new int[n];
    private List<Card> stock;
    private Phase phase = Phase.DRAW;
    private int bank, now, dealt, won = -1, given;
    private boolean open;

    public Points(Random r, int first, int n) {
        super(r, n);
        // The one who begins plays against the bank.
        bank = first < 0 ? r.nextInt(n) : (first + n - 1) % n;
        stock = numbered();
        pause = 14;
    }

    /** Every round has a new deck, the numbers of the cards go on. */
    private List<Card> numbered() {
        List<Card> l = new ArrayList<>();
        for (Card c : Pack.shuffled(r, true)) l.add(new Card(c.id() + given, c.code()));
        given += 36;
        return l;
    }

    static int sum(List<Card> l) {
        int n = 0;
        for (Card c : l) n += c.rank() == 0 ? 11 : c.rank() >= 10 ? c.rank() - 8 : c.rank() + 1;
        return n;
    }

    static boolean golden(List<Card> l) { return l.size() == 2 && l.get(0).rank() == 0 && l.get(1).rank() == 0; }

    private int worth(int side) {
        int s = sum(hands.get(side));
        return golden(hands.get(side)) ? 99 : s > 21 ? 0 : s;
    }

    /** After the bank the cards are opened; it need not draw when all the others have too much. */
    private void next() {
        boolean fine = false;
        for (int s = 0; s < n; s++) fine |= s != bank && worth(s) > 0;
        if (now == bank) phase = Phase.SHOW;
        else now = (now + 1) % n;
        if (now == bank && !fine) phase = Phase.SHOW;
    }

    @Override
    public int turn() { return phase == Phase.PLAYER ? now : -1; }

    @Override
    public void step() {
        switch (phase) {
            case DRAW -> {
                if (dealt < 2 * n) {
                    hands.get((bank + 1 + dealt++) % n).add(stock.remove(0));
                    pause = 9;
                } else {
                    phase = Phase.PLAYER;
                    for (List<Card> l : hands) if (golden(l)) phase = Phase.SHOW;
                    // The bank comes last.
                    now = (bank + 1) % n;
                    pause = 12;
                }
            }
            case SHOW -> {
                open = true;
                // The bank takes equal ones, among the others the first who has them.
                won = bank;
                for (int k = 0, best = worth(bank); k < n; k++) if (worth((bank + k) % n) > best) best = worth(won = (bank + k) % n);
                score[won]++;
                phase = Phase.NEXT;
                pause = 64;
            }
            default -> {
                if (score[won] >= WINS) {
                    winner = won;
                    return;
                }
                for (List<Card> l : hands) l.clear();
                stock = numbered();
                bank = (bank + 1) % n;
                dealt = 0;
                won = -1;
                open = false;
                phase = Phase.DRAW;
                pause = 14;
            }
        }
    }

    @Override
    public boolean act(int side, int what, int m) {
        if (side != turn()) return false;
        if (what == HIT) {
            hands.get(side).add(stock.remove(0));
            say(side, "more");
            pause = 14;
            if (sum(hands.get(side)) > 21) next();
            return true;
        }
        if (what != STAND) return false;
        say(side, "stop");
        next();
        pause = 12;
        return true;
    }

    @Override
    public void bot(int side, Style s) {
        int most = (int) Math.round(15.6 + (1 - s.skill()) * (s.bold() - 0.4) * 5);
        act(side, sum(hands.get(side)) < most ? HIT : STAND, 0);
    }

    @Override
    public void show(int side, Board b) {
        int px = 69, py = 133;
        b.piles.add(new Board.Pile(px, py, 54, stock.size(), -1));
        b.exit = new int[]{410, 135};
        List<Card> own = hands.get(side);
        for (int k = 1; k < n; k++) {
            int s = (side + k) % n, x = Board.seat(k, n), h = n == 2 ? 54 : 44;
            List<Card> his = hands.get(s);
            double wide = Math.min(n == 2 ? 48 : 34, (n == 2 ? 150.0 : 72) / Math.max(1, his.size() - 1));
            for (int i = 0; i < his.size(); i++) b.card(his.get(i), open, x + (i - (his.size() - 1) / 2.0) * wide, 69, 0, h, px, py);
            b.name(s, names[s] + ": " + score[s] + (s == bank ? " *" : ""), x, 33, turn() == s);
            if (open) b.label(new Text("deck.count", sum(his)), x, 101, sum(his) > 21 ? Board.RED : Board.TEXT, true);
        }
        // Five places are drawn on the cloth; whoever has more holds them as a fan.
        int[][] at = {{141, 187, 16}, {190, 198, 7}, {240, 202, 0}, {290, 198, -7}, {339, 187, -16}};
        int from = Math.max(0, (5 - own.size()) / 2);
        for (int i = 0; i < own.size(); i++) {
            double k = i - (own.size() - 1) / 2.0;
            if (own.size() <= 5) b.card(own.get(i), true, at[from + i][0], at[from + i][1], at[from + i][2], 54, px, py);
            else b.card(own.get(i), true, 240 + k * 34, 194 - k * k * 0.8, -k * 4, 54, px, py);
        }
        b.label(new Text("deck.score", score[side], WINS), 74, 188, Board.GOLD, false);
        b.label(new Text(bank == side ? "deck.bank_own" : "deck.bank_star"), 74, 200, Board.DIM, false);
        if (!own.isEmpty()) b.label(new Text("deck.points", sum(own)), 240, 238, sum(own) > 21 ? Board.RED : Board.TEXT, true);
        boolean me = turn() == side;
        if (phase == Phase.NEXT) b.status(won == side, golden(hands.get(won)) ? won == side ? "golden" : "golden_his" : won == side ? "round_won" : "round_lost");
        else if (turn() < 0) b.status(false, "deal");
        else b.status(me, me ? "more" : "mores");
        if (!me) return;
        b.button(HIT, 0, "hit", 0);
        b.button(STAND, 0, "stand", 1);
    }
}

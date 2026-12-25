package azart.deck;

import azart.deck.Board.Text;
import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** An old relative of whist: four at the table, two against two, thirteen tricks. The last card of the dealer shows the trump suit. */
final class Eralash extends DeckGame {
    private enum Phase { DEAL, PLAY, TAKE, NEXT }

    static final int GOAL = 5;
    private final List<List<Card>> hands = lists(4);
    private final Card[] trick = new Card[4];
    private final int[] tricks = new int[4], score = new int[2];
    /** Which pair has taken each ace, -1 when it has not been played. */
    private final int[] aces = new int[4];
    private List<Card> stock = List.of();
    private Card trump;
    private Phase phase = Phase.DEAL;
    private int dealer, now, lead, laid, taker = -1, given, gain;

    Eralash(Random r, int first) {
        super(r, 4);
        dealer = first < 0 ? r.nextInt(4) : (first + 3) % 4;
        fresh();
    }

    private void fresh() {
        stock = new ArrayList<>();
        for (Card c : Pack.shuffled(r, false)) stock.add(new Card(c.id() + given, c.code()));
        given += 60;
        trump = stock.get(51);
        java.util.Arrays.fill(tricks, 0);
        java.util.Arrays.fill(aces, -1);
        phase = Phase.DEAL;
        taker = -1;
        pause = 14;
    }

    private int power(Card c) { return c.might() + (c.suit() == trump.suit() ? 200 : c.suit() == trick[lead].suit() ? 100 : 0); }

    /** Who would take what lies there now. */
    private int best() {
        int b = lead;
        for (int k = 0; k < laid; k++) if (power(trick[(lead + k) % 4]) > power(trick[b])) b = (lead + k) % 4;
        return b;
    }

    private boolean may(int side, Card c) {
        if (laid == 0 || c.suit() == trick[lead].suit()) return true;
        for (Card o : hands.get(side)) if (o.suit() == trick[lead].suit()) return false;
        return true;
    }

    @Override
    public int turn() { return phase == Phase.PLAY ? now : -1; }

    @Override
    public void step() {
        switch (phase) {
            case DEAL -> {
                if (!stock.isEmpty()) {
                    for (int k = 1; k <= 4; k++) hands.get((dealer + k) % 4).add(stock.remove(0));
                    pause = 3;
                    return;
                }
                now = lead = (dealer + 1) % 4;
                laid = 0;
                phase = Phase.PLAY;
                pause = 10;
            }
            case TAKE -> {
                taker = best();
                tricks[taker]++;
                for (int i = 0; i < 4; i++) {
                    if (trick[i].rank() == 0) aces[trick[i].suit()] = taker % 2;
                    trick[i] = null;
                }
                laid = 0;
                now = lead = taker;
                pause = 8;
                phase = hands.get(0).isEmpty() ? Phase.NEXT : Phase.PLAY;
                if (phase == Phase.PLAY) return;
                // Every trick over six is a point, three aces are another one and four aces two.
                int ours = tricks[0] + tricks[2], a = 0;
                for (int i : aces) if (i == 0) a++;
                int pair = ours > 6 ? 0 : 1;
                gain = pair == 0 ? ours - 6 : 7 - ours;
                score[pair] += gain;
                if (a > 2) score[0] += a - 2;
                if (a < 2) score[1] += 2 - a;
                pause = 90;
            }
            default -> {
                boolean us = score[0] >= GOAL, them = score[1] >= GOAL;
                if ((us || them) && score[0] != score[1]) {
                    winner = score[0] > score[1] ? 0 : 1;
                    return;
                }
                dealer = (dealer + 1) % 4;
                fresh();
            }
        }
    }

    @Override
    public boolean act(int side, int what, int m) {
        if (side != turn() || what != PLAY) return false;
        Card c = find(hands.get(side), m / 16);
        if (c == null || !may(side, c)) return false;
        hands.get(side).remove(c);
        trick[side] = c;
        laid++;
        now = (now + 1) % 4;
        pause = 6;
        if (laid == 4) {
            phase = Phase.TAKE;
            pause = 26;
        }
        return true;
    }

    // ---- a bot ----

    @Override
    public void bot(int side, Style s) {
        List<Card> own = new ArrayList<>();
        for (Card c : hands.get(side)) if (may(side, c)) own.add(c);
        own.sort(Comparator.comparingInt((Card c) -> c.might() + (c.suit() == trump.suit() ? 20 : 0)));
        Card c = r.nextDouble() > s.skill() ? own.get(r.nextInt(own.size())) : laid == 0 ? first(side, own) : answer(side, own);
        act(side, PLAY, c.id() * 16 + 7);
    }

    private Card first(int side, List<Card> own) {
        int trumps = 0;
        for (Card c : own) if (c.suit() == trump.suit()) trumps++;
        Card high = own.get(own.size() - 1);
        // Many trumps: they are taken away from the others first.
        if (trumps > 4 && high.suit() == trump.suit()) return high;
        for (Card c : own) if (c.rank() == 0 && c.suit() != trump.suit()) return c;
        // Otherwise a low card of the longest suit: the partner may take it.
        Card best = own.get(0);
        int most = -1;
        for (Card c : own) {
            int same = 0;
            for (Card o : own) if (o.suit() == c.suit()) same++;
            if (c.suit() != trump.suit() && same > most) {
                most = same;
                best = c;
            }
        }
        return best;
    }

    private Card answer(int side, List<Card> own) {
        int b = best();
        boolean friend = (b + 2) % 4 == side, last = laid == 3;
        Card low = own.get(0);
        // The partner takes it already, and nobody will spoil it.
        if (friend && (last || trick[b].might() > 12 || power(trick[b]) > 200)) return low;
        Card win = null;
        for (Card c : own) if (power(c) > power(trick[b])) {
            // The last one takes with the smallest card, the third one with a high one.
            if (win == null || laid == 2 && c.suit() == trick[lead].suit() && c.suit() != trump.suit()) win = c;
        }
        if (win == null) return low;
        // The second one does not hurry, unless it is an ace or a trump.
        if (laid == 1 && win.suit() == trick[lead].suit() && win.might() < 14 && own.get(own.size() - 1).might() < 14) return low;
        if (laid == 1 && own.get(own.size() - 1).rank() == 0) return own.get(own.size() - 1);
        return win;
    }

    // ---- the picture ----

    @Override
    public void show(int side, Board b) {
        int px = 110, py = 98;
        if (!stock.isEmpty()) b.piles.add(new Board.Pile(px, py, 35, stock.size(), -1));
        else b.cards.add(new int[]{given + 1000, trump.code(), px, py, 0, 35, px, py});
        int[][] mine = {{322, 209, 90}, {65, 207, 0}, {158, 61, 90}, {415, 63, 0}}, ring = {{312, 232}, {42, 198}, {147, 38}, {438, 72}}, at = {{240, 175, 0}, {189, 135, 90}, {240, 95, 0}, {291, 135, 90}}, from = {{240, 240}, {50, 135}, {240, 47}, {430, 135}}, name = {{0, 0}, {50, 78}, {240, 18}, {430, 192}};
        for (int s = 0; s < 4; s++) {
            if (trick[s] != null) b.card(trick[s], true, at[s][0], at[s][1], at[s][2], 38, from[s][0], from[s][1]);
            if (tricks[s] > 0) b.cards.add(new int[]{given + 1001 + s, -1, mine[s][0], mine[s][1], mine[s][2], 32, at[s][0], at[s][1]});
            b.label(new Text("deck.count", tricks[s]), ring[s][0], ring[s][1], Board.TEXT, false);
            List<Card> l = hands.get(s);
            if (s == 2) b.row(l, 240, 47, 34, 112, px, py);
            else if (s != 0) for (int i = 0; i < l.size(); i++) b.card(l.get(i), false, from[s][0], 135 + (i - (l.size() - 1) / 2.0) * 5.6, s == 1 ? 90 : -90, 34, px, py);
            if (s > 0) b.name(s, names[s], name[s][0], name[s][1], turn() == s);
        }
        // Tricks of each pair together.
        b.label(new Text("deck.count", tricks[0] + tricks[2]), 332, 232, Board.GREEN, false);
        b.label(new Text("deck.count", tricks[0] + tricks[2]), 168, 38, Board.GREEN, false);
        if (taker >= 0) b.exit = new int[]{mine[taker][0], mine[taker][1]};
        for (int k = 0; k < 2; k++) for (int i = 0; i < GOAL; i++) b.marks.add(new int[]{160 + i * 5, 83 + k * 7, 3, 5, i < score[k] ? k == 0 ? 0xFF70E0A0 : 0xFFFF7060 : 0xFF3A5A40});
        b.label(new Text("deck.us"), 148, 86, Board.GREEN, false);
        b.label(new Text("deck.them"), 148, 93, Board.RED, false);
        for (int i = 0; i < 4; i++) if (aces[i] >= 0) b.marks.add(new int[]{new int[]{139, 151, 164, 176}[i], 101, 10, 14, aces[i] == 0 ? 0x9070E0A0 : 0x90FF7060});
        int[][] suits = {{216, 113}, {264, 113}, {216, 157}, {264, 157}};
        b.marks.add(new int[]{suits[trump.suit()][0] - 7, suits[trump.suit()][1] - 7, 14, 14, 0x60F0C860});
        List<Card> own = new ArrayList<>(hands.get(side));
        own.sort(Comparator.comparingInt((Card c) -> c.suit() == trump.suit() ? 4 : c.suit()).thenComparingInt(Card::might));
        double wide = (own.size() - 1) * 15, mid = Math.min(240, 300 - wide / 2 - 18);
        boolean me = turn() == side;
        for (int i = 0; i < own.size(); i++) b.card(own.get(i), true, mid + i * 15 - wide / 2, me && may(side, own.get(i)) ? 222 : 230, 0, 54, px, py);
        if (me) for (Card c : own) if (may(side, c)) b.allowed.put(c.id(), 1 << 7);
        if (phase == Phase.NEXT) b.status(tricks[0] + tricks[2] > 6, tricks[0] + tricks[2] > 6 ? "pair_won" : "pair_lost", gain);
        else if (phase == Phase.DEAL) b.status(false, "deal");
        else if (phase == Phase.TAKE) b.status(false, "trick");
        else b.status(me, !me ? "lays" : laid == 0 ? "lead" : "follow");
    }
}

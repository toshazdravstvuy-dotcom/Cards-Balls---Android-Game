package azart.play;

import azart.engine.*;

import azart.game.Hands;
import azart.game.Tables;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everybody plays against the dealer, one after another. Cards of the others stay closed until the end. */
final class BlackjackRoom extends Room {
    private static final String BOX = "box";
    /** Boxes of the table from the middle one: the hero always sits there, the others around him. */
    private static final int[][] SEATS = {{640, 578, 0}, {480, 555, 14}, {799, 555, -14}, {338, 486, 33}, {942, 486, -33}};

    private static final class Hand {
        final List<Held> cards = new ArrayList<>();
        int bet;
        boolean done, split;
        /** What came back, -1 before the end. */
        int paid = -1;

        List<Integer> faces() {
            List<Integer> out = new ArrayList<>();
            for (Held h : cards) out.add(h.card);
            return out;
        }

        int points() { return Tables.points(faces()); }
    }

    private final Map<Guest, List<Hand>> hands = new HashMap<>();
    private final List<Held> dealer = new ArrayList<>();
    private List<Integer> deck = List.of();
    private Guest turn;
    private boolean shown;

    BlackjackRoom() { super(Kind.BLACKJACK); }

    @Override
    boolean field(String key) { return key.equals(BOX); }

    private void deal(List<Held> to, boolean open) {
        to.add(new Held(Hands.draw(deck), open));
        sound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.3f);
    }

    @Override
    void start() {
        deck = Hands.deck(6, r);
        shown = false;
        for (Guest g : guests) if (g.playing) {
            Hand h = new Hand();
            h.bet = g.staked();
            hands.put(g, new ArrayList<>(List.of(h)));
        }
        for (int i = 0; i < 2; i++) {
            for (Guest g : guests) if (g.playing) step(8, () -> { if (hands.containsKey(g)) deal(hands.get(g).get(0).cards, false); });
            boolean open = i == 0;
            step(8, () -> deal(dealer, open));
        }
        step(16, () -> {
            // The dealer looks under his closed card: with blackjack nobody moves.
            List<Integer> his = faces(dealer);
            if (Tables.natural(his)) for (List<Hand> l : hands.values()) for (Hand h : l) h.done = true;
            next();
        });
    }

    private static List<Integer> faces(List<Held> l) {
        List<Integer> out = new ArrayList<>();
        for (Held h : l) out.add(h.card);
        return out;
    }

    private static Hand active(List<Hand> l) {
        if (l != null) for (Hand h : l) if (!h.done) return h;
        return null;
    }

    /** The turn goes to the next hand that is not finished, after all of them to the dealer. */
    private void next() {
        for (Guest g : guests) {
            List<Hand> l = hands.get(g);
            if (l == null) continue;
            for (Hand h : l) if (h.points() >= 21) h.done = true;
            if (active(l) == null) continue;
            turn = g;
            if (g.p.bot() != null) step(16 + r.nextInt(12), () -> think(g));
            return;
        }
        turn = null;
        hurry = 0;
        step(18, () -> {
            for (Held h : dealer) h.open = true;
            sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.8f);
            boolean anybody = false;
            for (List<Hand> l : hands.values()) for (Hand h : l) anybody |= h.points() <= 21 && !(Tables.natural(h.faces()) && !h.split);
            draws(anybody);
        });
    }

    /** A bot plays by the usual rules, a weak one sometimes takes one card too many. */
    private void think(Guest g) {
        Hand h = active(hands.get(g));
        if (h == null || turn != g) return;
        int p = h.points(), up = Math.min(10, dealer.get(0).card % 13 + 1);
        boolean more = p < 12 || p < 17 && (up > 6 || up == 1);
        if (r.nextDouble() > g.p.bot().style().skill()) more = p < 15 + r.nextInt(4);
        if (more) deal(h.cards, false);
        else h.done = true;
        step(10, this::next);
    }

    private void draws(boolean anybody) {
        if (anybody && Tables.points(faces(dealer)) < 17) step(20, () -> {
            deal(dealer, true);
            draws(true);
        });
        else {
            step(18, this::finish);
            step(110, this::open);
        }
    }

    private void finish() {
        shown = true;
        List<Integer> his = faces(dealer);
        for (Guest g : guests) {
            List<Hand> l = hands.get(g);
            if (l == null) continue;
            int paid = 0, staked = 0;
            for (Hand h : l) {
                h.paid = Tables.blackjack(h.faces(), his, h.bet, h.split);
                paid += h.paid;
                staked += h.bet;
                if (Tables.natural(h.faces()) && !h.split) award(g, "blackjack");
            }
            pay(g, staked, paid);
        }
    }

    @Override
    void open() {
        super.open();
        hands.clear();
        dealer.clear();
        turn = null;
        shown = false;
    }

    private boolean canDouble(Guest g, Hand h) { return h.cards.size() == 2 && chips(g) >= h.bet; }

    private boolean canSplit(Guest g, Hand h) {
        return canDouble(g, h) && hands.get(g).size() == 1 && Math.min(10, h.cards.get(0).card % 13 + 1) == Math.min(10, h.cards.get(1).card % 13 + 1);
    }

    @Override
    void press(Guest g, int button, int n) {
        if (betting || busy() || turn != g) return;
        List<Hand> l = hands.get(g);
        Hand h = active(l);
        if (h == null) return;
        switch (button) {
            case HIT -> deal(h.cards, false);
            case STAND -> h.done = true;
            case DOUBLE -> {
                if (!canDouble(g, h) || !stake(g, h.bet)) return;
                g.bets.merge(BOX, h.bet, Integer::sum);
                h.bet *= 2;
                deal(h.cards, false);
                h.done = true;
            }
            case SPLIT -> {
                if (!canSplit(g, h) || !stake(g, h.bet)) return;
                g.bets.merge(BOX, h.bet, Integer::sum);
                Hand o = new Hand();
                o.bet = h.bet;
                o.split = h.split = true;
                o.cards.add(h.cards.remove(1));
                l.add(o);
                step(8, () -> deal(h.cards, false));
                step(8, () -> {
                    deal(o.cards, false);
                    next();
                });
                return;
            }
            default -> { return; }
        }
        step(12, this::next);
    }

    @Override
    void late() {
        Hand h = turn == null ? null : active(hands.get(turn));
        if (h != null) h.done = true;
        next();
    }

    @Override
    void gaveUp(Guest g) {
        super.gaveUp(g);
        hands.remove(g);
        if (turn == g && !busy()) step(4, this::next);
    }

    @Override
    void see(Guest g, View v) {
        for (int i = 0; i < dealer.size(); i++) v.card(dealer.get(i), dealer.get(i).open, 640 + (i - (dealer.size() - 1) / 2.0) * (dealer.size() > 4 ? 52 : 74), 130, 0, 104);
        if (!dealer.isEmpty()) {
            boolean all = dealer.stream().allMatch(h -> h.open);
            v.label(all ? text("points", Tables.points(faces(dealer))) : text("points_hidden", Tables.points(List.of(dealer.get(0).card))), 640, 246, View.GOLD, true);
        }
        List<Guest> around = new ArrayList<>(List.of(g));
        for (Guest o : guests) if (o != g) around.add(o);
        for (int s = 0; s < around.size() && s < SEATS.length; s++) {
            Guest o = around.get(s);
            boolean me = o == g;
            int[] at = SEATS[s];
            List<Hand> l = hands.get(o);
            if (!me) v.label(o.p.getDisplayName(), at[0], at[1] + 86, o == turn ? View.GREEN : View.DIM, false);
            int all = o.staked();
            if (l == null) {
                v.chips(all, at[0], 452 - Math.abs(at[0] - 640) / 8.0);
                continue;
            }
            Hand now = active(l);
            for (int k = 0; k < l.size(); k++) {
                Hand h = l.get(k);
                double x = at[0] + (l.size() == 1 ? 0 : (k == 0 ? -1 : 1) * (me ? 95 : 34)), step = me ? h.cards.size() > 4 ? 32 : 46 : 20;
                for (int i = 0; i < h.cards.size(); i++) v.card(h.cards.get(i), me || shown, x + (i - (h.cards.size() - 1) / 2.0) * step, at[1] - (me ? 6 : 0), at[2], me ? 138 : 88);
                v.chips(h.bet, x, (me ? 455 : 452) - Math.abs(at[0] - 640) / 8.0);
                if (me) {
                    int p = h.points();
                    v.label(shown && h.paid >= 0 ? text(h.paid > h.bet ? "hand_won" : h.paid == h.bet ? "hand_even" : p > 21 ? "hand_bust" : "hand_lost", p) : text("points", p), x, 656, h == now && turn == g || shown && h.paid > h.bet ? View.GREEN : p > 21 ? View.RED : View.TEXT, true);
                } else if (shown) v.label(text("points", h.points()), x, at[1] + 104, View.TEXT, false);
            }
        }
        if (betting) {
            if (g.staked() == 0) v.label(text("place_here"), 640, 345, View.TEXT, false);
            betButtons(g, v, "deal");
        } else if (turn == g && !busy()) {
            Hand h = active(hands.get(g));
            if (h == null) return;
            v.button(HIT, "hit", 0, true);
            v.button(STAND, "stand", 1, true);
            v.button(DOUBLE, "double", 2, canDouble(g, h));
            if (canSplit(g, h)) v.button(SPLIT, "split", 2, true);
        } else if (turn != null && turn != g) v.note(text("moves", turn.p.getDisplayName()), View.DIM);
    }
}

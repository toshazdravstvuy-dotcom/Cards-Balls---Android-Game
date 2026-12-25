package azart.play;

import azart.engine.*;

import azart.game.Hands;
import azart.game.Poker;
import azart.game.Tables;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Three kinds of poker at one table: Texas hold'em and five cards against the illagers and friends, casino hold'em against the dealer. */
final class PokerRoom extends Room {
    private static final int NONE = -1, TEXAS = 0, HOUSE = 1, DRAW = 2;
    private static final String ANTE = "ante";
    /** Places on the table from the hero clockwise. */
    private static final int[][] SEATS = {{640, 530, 0}, {382, 519, 12}, {226, 345, 90}, {1053, 345, -90}, {897, 519, -12}, {640, 165, 0}}, NAMES = {{640, 648}, {300, 612}, {150, 448}, {1130, 448}, {985, 612}, {440, 140}}, CHIPS = {{785, 470}, {452, 450}, {322, 345}, {958, 345}, {828, 450}, {790, 290}};

    int variant = NONE;
    /** With the hero. */
    int players = 4;
    private int wait;
    private int blind = 10, button;
    private boolean shown;
    // Texas and five cards.
    private Poker game;
    private final List<Guest> who = new ArrayList<>();
    private final List<List<Held>> held = new ArrayList<>();
    private final List<Held> board = new ArrayList<>();
    /** How many cards have been dealt so far. */
    private int dealt;
    // Against the dealer.
    private final Map<Guest, List<Held>> own = new HashMap<>();
    private final Map<Guest, Integer> decided = new HashMap<>();
    private final List<Held> house = new ArrayList<>();
    private List<Integer> deck = List.of();

    PokerRoom() { super(Kind.POKER); }

    @Override
    String rules() { return variant == 0 ? "texas" : variant == 1 ? "house" : "five"; }

    @Override
    boolean field(String key) { return variant == HOUSE && key.equals(ANTE); }

    @Override
    boolean stands(Guest g) { return variant == HOUSE ? g.staked() > 0 : g.ready && chips(g) >= blind; }

    @Override
    boolean enough(Guest g, int n) {
        if (variant == NONE) return false;
        if (variant == HOUSE) return true;
        return true;
    }

    @Override
    void press(Guest g, int b, int n) {
        if (betting) {
            if (b >= VARIANT && b < VARIANT + 3 && variant == NONE) variant = b - VARIANT;
            return;
        }
        if (variant == HOUSE) {
            decide(g, b);
            return;
        }
        if (busy() || game == null || who.get(game.turn) != g || !g.playing) return;
        if (game.stage == Poker.Stage.EXCHANGE) {
            if (b == CHANGE) change(n);
            return;
        }
        if (game.stage != Poker.Stage.BET) return;
        switch (b) {
            case FOLD -> game.fold();
            case CALL -> put(g, () -> game.call());
            case RAISE -> put(g, () -> game.raise(n));
            default -> { return; }
        }
        moved();
    }

    // ---- Texas and five cards ----

    /** Chips the game takes from the seat leave the account at once. */
    private void put(Guest g, Runnable move) {
        Poker.Seat s = game.seats.get(who.indexOf(g));
        int was = s.stack;
        move.run();
        take(g, was - s.stack);
    }

    private void take(Guest g, int n) {
        if (n > 0 && stake(g, n)) g.bets.merge(ANTE, n, Integer::sum);
        if (n > 0) sound(SoundEvents.CHAIN_PLACE, 0.7f, 1.5f);
    }

    @Override
    void start() {
        shown = false;
        dealt = 0;
        if (variant == HOUSE) {
            startHouse();
            return;
        }
        who.clear();
        held.clear();
        board.clear();
        List<Poker.Seat> seats = new ArrayList<>();
        for (Guest g : guests) if (g.playing) {
            who.add(g);
            seats.add(new Poker.Seat(null, blind * 100));
        }
        List<Poker.Style> styles = new ArrayList<>(List.of(Poker.Style.values()));
        java.util.Collections.shuffle(styles, r);
        while (seats.size() < players) {
            who.add(null);
            seats.add(new Poker.Seat(styles.remove(0), blind * 100));
        }
        int[] was = seats.stream().mapToInt(s -> s.stack).toArray();
        game = new Poker(seats, variant == DRAW, blind, button++, r);
        game.slip = new double[]{0.3, 0.12, 0}[Bot.level()];
        for (int i = 0; i < seats.size(); i++) {
            if (who.get(i) != null) take(who.get(i), was[i] - seats.get(i).stack);
            List<Held> l = new ArrayList<>();
            for (int c : seats.get(i).cards) l.add(new Held(c));
            held.add(l);
        }
        int all = seats.size() * seats.get(0).cards.length;
        for (int i = 0; i < all; i++) step(4, () -> {
            dealt++;
            sound(SoundEvents.BOOK_PAGE_TURN, 0.6f, 1.4f);
        });
        step(10, this::moved);
    }

    /** What comes after a move: the next one, open cards or the end. */
    private void moved() {
        hurry = 0;
        switch (game.stage) {
            case STREET -> step(18, () -> {
                int n = game.street();
                for (int i = board.size(); i < game.board.size(); i++) {
                    Held h = new Held(game.board.get(i));
                    board.add(h);
                    // It is laid face down and then turned.
                    step(i == game.board.size() - n ? 9 : 5, () -> {
                        h.open = true;
                        sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.9f);
                    });
                }
                step(12, this::moved);
            });
            case SHOW -> {
                int alive = 0;
                for (Poker.Seat s : game.seats) if (!s.folded) alive++;
                boolean open = alive > 1;
                step(open ? 22 : 10, () -> {
                    shown = open;
                    if (open) sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.8f);
                });
                step(open ? 46 : 6, this::finish);
                step(120, this::open);
            }
            default -> {
                Guest g = who.get(game.turn);
                if (g == null || !guests.contains(g)) step(g == null ? 18 + r.nextInt(18) : 1, () -> {
                    // He has left: his hand is thrown away as soon as there are bets again.
                    if (g != null && game.stage == Poker.Stage.EXCHANGE) game.exchange(0);
                    else if (g != null) game.fold();
                    else if (game.stage == Poker.Stage.EXCHANGE) {
                        int[] was = game.seats.get(game.turn).cards.clone();
                        int i = game.turn;
                        game.bot();
                        renew(i, was);
                    } else {
                        game.bot();
                        sound(SoundEvents.CHAIN_PLACE, 0.6f, 1.4f);
                    }
                    moved();
                });
            }
        }
    }

    private void change(int marks) {
        int i = game.turn;
        int[] was = game.seats.get(i).cards.clone();
        game.exchange(marks & 31);
        renew(i, was);
        moved();
    }

    /** New cards in place of those thrown away. */
    private void renew(int seat, int[] was) {
        int[] now = game.seats.get(seat).cards;
        for (int k = 0; k < now.length; k++) if (now[k] != was[k]) held.get(seat).set(k, new Held(now[k]));
        sound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.2f);
    }

    private void finish() {
        game.settle();
        for (int i = 0; i < who.size(); i++) {
            Guest g = who.get(i);
            if (g == null || !guests.contains(g)) continue;
            Poker.Seat s = game.seats.get(i);
            if (!s.folded && s.won > 0 && shown) {
                int kind = Hands.kind(game.score(i));
                if (kind >= Hands.STRAIGHT_FLUSH) award(g, "royal");
            }
            pay(g, g.staked(), s.won);
        }
        sound(SoundEvents.CHAIN_PLACE, 1, 1.2f);
    }

    @Override
    void late() {
        if (game == null || variant == HOUSE) return;
        if (game.stage == Poker.Stage.EXCHANGE) {
            change(0);
            return;
        }
        if (game.toCall(game.turn) == 0) game.call();
        else game.fold();
        moved();
    }

    @Override
    void gaveUp(Guest g) {
        super.gaveUp(g);
        own.remove(g);
        decided.remove(g);
        if (variant == HOUSE) {
            // Those who are left may have been waiting only for him.
            step(2, () -> { if (!betting && house.size() == 2 && !shown) everybody(); });
            return;
        }
        int i = who.indexOf(g);
        if (i < 0 || game == null || busy()) return;
        if (game.turn == i && (game.stage == Poker.Stage.BET || game.stage == Poker.Stage.EXCHANGE)) {
            if (game.stage == Poker.Stage.EXCHANGE) change(0);
            else {
                game.fold();
                moved();
            }
        }
    }

    // ---- casino hold'em ----

    private void startHouse() {
        deck = Hands.deck(1, r);
        own.clear();
        decided.clear();
        house.clear();
        board.clear();
        for (int i = 0; i < 2; i++) {
            for (Guest g : guests) if (g.playing) step(7, () -> { if (guests.contains(g)) deal(own.computeIfAbsent(g, k -> new ArrayList<>()), false); });
            step(7, () -> deal(house, false));
        }
        for (int i = 0; i < 3; i++) step(7, () -> deal(board, false));
        for (int i = 0; i < 3; i++) {
            int k = i;
            step(k == 0 ? 14 : 6, () -> turn(board.get(k)));
        }
    }

    private void deal(List<Held> to, boolean open) {
        to.add(new Held(Hands.draw(deck), open));
        sound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.3f);
    }

    private void turn(Held h) {
        h.open = true;
        sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.9f);
    }

    private void decide(Guest g, int b) {
        if (busy() || shown || !g.playing || decided.containsKey(g) || !own.containsKey(g)) return;
        int ante = g.staked();
        if (b == FOLD) decided.put(g, 0);
        else if (b == CALL && stake(g, ante * 2)) {
            decided.put(g, ante);
            g.bets.merge(ANTE, ante * 2, Integer::sum);
        } else return;
        everybody();
    }

    private void everybody() {
        boolean any = false;
        for (Guest g : own.keySet()) {
            if (!decided.containsKey(g)) return;
            any |= decided.get(g) > 0;
        }
        if (!any) {
            step(14, this::finishHouse);
            step(70, this::open);
            return;
        }
        for (int i = 0; i < 2; i++) {
            step(16, () -> deal(board, false));
            step(12, () -> turn(board.get(board.size() - 1)));
        }
        step(24, () -> {
            shown = true;
            for (Held h : house) h.open = true;
            sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.8f);
        });
        step(30, this::finishHouse);
        step(130, this::open);
    }

    /** Casino hold'em: the bots decide one after another. */
    @Override
    void idle() {
        if (variant != HOUSE || betting || shown || house.size() < 2) return;
        for (Guest g : guests) if (g.p.bot() != null && own.containsKey(g) && !decided.containsKey(g)) {
            if (++wait < 16) return;
            wait = 0;
            boolean good = Hands.kind(score(own.get(g), true)) > 0;
            for (Held h : own.get(g)) good |= h.card % 13 == 0 || h.card % 13 > 9;
            decide(g, good || r.nextDouble() > g.p.bot().style().skill() ? CALL : FOLD);
            show();
            return;
        }
    }

    private int score(List<Held> hand, boolean openOnly) {
        int[] all = new int[7];
        int n = 0;
        for (Held h : hand) all[n++] = h.card;
        for (Held h : board) if (!openOnly || h.open) all[n++] = h.card;
        return Hands.score(all, n);
    }

    private void finishHouse() {
        for (Guest g : guests) {
            if (!decided.containsKey(g)) continue;
            int ante = decided.get(g), mine = ante > 0 ? score(own.get(g), false) : 0;
            if (ante > 0 && Hands.kind(mine) >= Hands.STRAIGHT_FLUSH) award(g, "royal");
            pay(g, g.staked(), ante > 0 ? Tables.casino(mine, score(house, false), ante) : 0);
        }
    }

    // ---- both ----

    @Override
    void open() {
        super.open();
        game = null;
        who.clear();
        held.clear();
        board.clear();
        own.clear();
        decided.clear();
        house.clear();
        shown = false;
    }

    private static Component name(int score) { return text("hand." + Hands.NAMES[Hands.kind(score)]); }

    @Override
    void see(Guest g, View v) {
        v.t.putInt("variant", variant);
        for (int i = 0; i < board.size(); i++) v.card(board.get(i), board.get(i).open, 521 + 59.5 * i, 361, 0, 86);
        if (variant == NONE) {
            v.label(text("choose_poker"), 640, 250, View.GOLD, true);
            v.button(VARIANT + TEXAS, "texas", 0, true);
            v.button(VARIANT + HOUSE, "house", 0, true);
            v.button(VARIANT + DRAW, "five", 0, true);
            return;
        }
        if (betting) {
            v.label(text("poker_" + variant), 640, 250, View.GOLD, true);
            if (variant != HOUSE) v.label(text("blind_hint"), 640, 470, View.DIM, false);
            else v.label(text("ante_hint"), 640, 470, View.DIM, false);
            v.chips(g.staked(), 640, 540);
            betButtons(g, v, "deal");
            return;
        }
        if (variant == HOUSE) seeHouse(g, v);
        else if (game != null) seeGame(g, v);
    }

    private void seeGame(Guest g, View v) {
        int n = game.seats.size(), me = Math.max(0, who.indexOf(g)), size = variant == DRAW ? 5 : 2;
        for (int k = 0; k < n; k++) {
            // Two sit opposite each other, three and four around the table.
            int i = (me + k) % n, place = n == 2 ? k * 5 : n == 3 ? new int[]{0, 2, 3}[k] : new int[]{0, 2, 5, 3}[k];
            Poker.Seat s = game.seats.get(i);
            int[] at = SEATS[place];
            boolean mine = who.get(i) == g;
            double a = Math.toRadians(at[2]), step = mine ? size == 5 ? 70 : 92 : size == 5 ? 25 : 46;
            for (int c = 0; c < size; c++) {
                // Cards come round by round.
                if (c * n + i >= dealt) continue;
                Held h = held.get(i).get(c);
                double off = (c - (size - 1) / 2.0) * step;
                if (s.folded && !mine) continue;
                v.card(h, mine || shown && !s.folded, at[0] + Math.cos(a) * off, at[1] + Math.sin(a) * off, at[2], mine ? 140 : 80);
                if (mine && !s.folded && game.stage == Poker.Stage.EXCHANGE && game.turn == i && !busy()) v.pick(h);
            }
            v.chips(s.bet, CHIPS[place][0], CHIPS[place][1]);
            boolean moves = game.turn == i && (game.stage == Poker.Stage.BET || game.stage == Poker.Stage.EXCHANGE);
            Component name = who.get(i) != null ? who.get(i).p.getDisplayName() : Component.translatable("azart.bot." + s.style.ordinal());
            Component did = s.won > 0 ? text("takes", s.won) : s.folded ? text("did.fold") : shown ? name(game.score(i)) : s.did.isEmpty() ? Component.empty() : text("did." + s.did, s.by);
            if (!mine) {
                v.label(name, NAMES[place][0], NAMES[place][1], moves ? View.GREEN : View.GOLD, false);
                v.label(did, NAMES[place][0], NAMES[place][1] + 24, s.won > 0 ? View.GREEN : View.TEXT, false);
            } else if (dealt >= n * size) v.label(s.folded ? text("did.fold") : name(size == 5 || !board.isEmpty() ? openScore(i) : pairOnly(s.cards)), 640, 628, View.GREEN, false);
        }
        int i = who.indexOf(g);
        if (i < 0 || busy() || game.turn != i || !g.playing) return;
        if (game.stage == Poker.Stage.EXCHANGE) {
            v.note(text("mark_cards"), View.GOLD);
            v.button(CHANGE, "change", 0, true);
        } else if (game.stage == Poker.Stage.BET) {
            int call = game.toCall(i);
            v.t.putInt("least", game.least(i));
            v.t.putInt("most", game.seats.get(i).stack);
            v.button(RAISE, "raise", 0, game.seats.get(i).stack > call);
            v.button(CALL, call == 0 ? "check" : "call", 2, true, call);
            v.button(FOLD, "fold", 1, true);
        }
    }

    /** The hand with the cards that are open already. */
    private int openScore(int i) {
        if (variant == DRAW) return game.score(i);
        return score(held.get(i), true);
    }

    private static int pairOnly(int[] c) { return Hands.score(c, c.length); }

    private void seeHouse(Guest g, View v) {
        for (int i = 0; i < house.size(); i++) v.card(house.get(i), house.get(i).open, 604 + 72 * i, 170, 0, 96);
        List<Guest> around = new ArrayList<>(List.of(g));
        for (Guest o : guests) if (o != g) around.add(o);
        int[] places = around.size() == 3 ? new int[]{0, 2, 3} : around.size() == 2 ? new int[]{0, 2} : new int[]{0, 2, 4, 3};
        for (int k = 0; k < around.size(); k++) {
            Guest o = around.get(k);
            int s = places[k];
            List<Held> l = own.get(o);
            boolean me = o == g;
            int[] at = SEATS[s];
            double a = Math.toRadians(at[2]);
            if (l != null) for (int c = 0; c < l.size(); c++) {
                double off = (c - 0.5) * (me ? 92 : 46);
                v.card(l.get(c), me || shown && decided.getOrDefault(o, 0) > 0, at[0] + Math.cos(a) * off, at[1] + Math.sin(a) * off, at[2], me ? 140 : 80);
            }
            v.chips(o.staked(), CHIPS[s][0], CHIPS[s][1]);
            if (!me) {
                v.label(o.p.getDisplayName(), NAMES[s][0], NAMES[s][1], View.GOLD, false);
                if (decided.containsKey(o)) v.label(text(decided.get(o) > 0 ? "did.in" : "did.fold"), NAMES[s][0], NAMES[s][1] + 24, View.TEXT, false);
            } else if (l != null && l.size() == 2) v.label(name(score(l, true)), 640, 628, View.GREEN, false);
        }
        if (shown) v.label(Tables.qualifies(score(house, false)) ? text("dealer_has", name(score(house, false))) : text("dealer_out"), 640, 262, View.GOLD, true);
        if (busy() || shown || !g.playing || decided.containsKey(g) || house.size() < 2) return;
        int two = g.staked() * 2;
        v.button(CALL, "play_on", 0, chips(g) >= two, two);
        v.button(FOLD, "fold", 1, true);
    }
}

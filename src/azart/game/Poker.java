package azart.game;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** One hand of poker for up to five: Texas hold'em or five cards with one exchange. Knows nothing about the game around it. */
public final class Poker {
    public enum Style { SLY, SILENT, BULLY, ROOKIE }

    public enum Stage { BET, STREET, EXCHANGE, SHOW }

    public static final class Seat {
        /** Null for a living player. */
        public final Style style;
        public int stack, bet, total, won;
        public boolean folded, acted, changed;
        public int[] cards;
        /** Last thing done, for the label: fold, check, call, raise, all_in, change. */
        public String did = "";
        public int by;

        public Seat(Style style, int stack) {
            this.style = style;
            this.stack = stack;
        }

        public boolean allIn() { return stack == 0 && !folded; }
    }

    public final List<Seat> seats;
    public final boolean draw;
    public final int blind;
    public final List<Integer> board = new ArrayList<>();
    public Stage stage = Stage.BET;
    public int turn, high, raise, round;
    /** How much a bot may be wrong about its cards. */
    public double slip;
    private final int button;
    private final List<Integer> deck;
    private final Random r;

    /** @param blind the big blind, or the ante of everybody in the game with an exchange */
    public Poker(List<Seat> seats, boolean draw, int blind, int button, Random r) {
        this.seats = seats;
        this.draw = draw;
        this.blind = blind;
        this.button = button % seats.size();
        this.r = r;
        deck = Hands.deck(1, r);
        for (Seat s : seats) {
            s.cards = new int[draw ? 5 : 2];
            for (int i = 0; i < s.cards.length; i++) s.cards[i] = Hands.draw(deck);
        }
        raise = blind;
        if (draw) {
            for (Seat s : seats) {
                pay(s, blind);
                s.total = s.bet;
                s.bet = 0;
            }
            turn = this.button;
            next();
        } else {
            int small = seats.size() == 2 ? this.button : after(this.button), big = after(small);
            pay(seats.get(small), Math.max(1, blind / 2));
            pay(seats.get(big), blind);
            high = blind;
            turn = big;
            next();
        }
    }

    private int after(int i) { return (i + 1) % seats.size(); }

    private static void pay(Seat s, int n) {
        n = Math.min(n, s.stack);
        s.stack -= n;
        s.bet += n;
    }

    public int pot() {
        int n = 0;
        for (Seat s : seats) n += s.bet + s.total;
        return n;
    }

    public int toCall(int i) { return Math.min(seats.get(i).stack, Math.max(0, high - seats.get(i).bet)); }

    /** The smallest sum for a raise of this seat, counted in chips it puts now; its whole stack when that is less. */
    public int least(int i) { return Math.min(seats.get(i).stack, high - seats.get(i).bet + raise); }

    private int alive() {
        int n = 0;
        for (Seat s : seats) if (!s.folded) n++;
        return n;
    }

    /** Moves the turn to the next one who has to answer, or ends the round of bets. */
    private void next() {
        if (alive() == 1) {
            gather();
            stage = Stage.SHOW;
            return;
        }
        for (int k = 0, i = after(turn); k < seats.size(); k++, i = after(i)) {
            Seat s = seats.get(i);
            if (s.folded || s.stack == 0 || s.acted && s.bet == high) continue;
            // Nobody is left to answer him.
            if (s.bet >= high && lonely(i)) continue;
            turn = i;
            return;
        }
        gather();
        round++;
        stage = round == (draw ? 2 : 4) ? Stage.SHOW : draw ? Stage.EXCHANGE : Stage.STREET;
        if (stage == Stage.EXCHANGE) {
            turn = button;
            exchanged();
        }
    }

    private boolean lonely(int me) {
        for (int i = 0; i < seats.size(); i++) if (i != me && !seats.get(i).folded && seats.get(i).stack > 0) return false;
        return true;
    }

    private void gather() {
        for (Seat s : seats) {
            s.total += s.bet;
            s.bet = 0;
            s.acted = false;
        }
        high = 0;
        raise = blind;
    }

    public void fold() {
        Seat s = seats.get(turn);
        s.folded = true;
        s.did = "fold";
        next();
    }

    /** Checks or calls. */
    public void call() {
        Seat s = seats.get(turn);
        int n = toCall(turn);
        pay(s, n);
        s.acted = true;
        s.did = n == 0 ? "check" : s.stack == 0 ? "all_in" : "call";
        s.by = n;
        next();
    }

    /** @param n chips put on the table now, the call included */
    public void raise(int n) {
        Seat s = seats.get(turn);
        n = Math.max(least(turn), Math.min(n, s.stack));
        if (s.bet + n <= high) {
            call();
            return;
        }
        pay(s, n);
        raise = Math.max(raise, s.bet - high);
        high = s.bet;
        s.acted = true;
        s.did = s.stack == 0 ? "all_in" : "raise";
        s.by = s.bet;
        next();
    }

    /** Next open cards: three, one and one. @return how many were laid */
    public int street() {
        if (stage != Stage.STREET) return 0;
        int n = board.isEmpty() ? 3 : 1;
        for (int i = 0; i < n; i++) board.add(Hands.draw(deck));
        stage = Stage.BET;
        turn = button;
        next();
        return n;
    }

    /** Throws away the marked cards and takes new ones. */
    public void exchange(int marks) {
        if (stage != Stage.EXCHANGE) return;
        Seat s = seats.get(turn);
        int n = 0;
        for (int i = 0; i < 5; i++) if ((marks >> i & 1) != 0) {
            s.cards[i] = Hands.draw(deck);
            n++;
        }
        s.changed = true;
        s.did = "change";
        s.by = n;
        exchanged();
    }

    private void exchanged() {
        for (int k = 0, i = after(turn); k < seats.size(); k++, i = after(i)) if (!seats.get(i).folded && !seats.get(i).changed) {
            turn = i;
            return;
        }
        stage = Stage.BET;
        turn = button;
        next();
    }

    public int score(int i) {
        Seat s = seats.get(i);
        int[] all = Arrays.copyOf(s.cards, s.cards.length + board.size());
        for (int k = 0; k < board.size(); k++) all[s.cards.length + k] = board.get(k);
        return Hands.score(all, all.length);
    }

    /** Pays the pot out, the side ones too. Chips go to {@link Seat#won} and to the stack. */
    public void settle() {
        int[] in = new int[seats.size()];
        for (int i = 0; i < in.length; i++) in[i] = seats.get(i).total;
        while (true) {
            int least = Integer.MAX_VALUE, pot = 0, best = -1;
            for (int i = 0; i < in.length; i++) if (in[i] > 0) least = Math.min(least, in[i]);
            if (least == Integer.MAX_VALUE) return;
            List<Integer> win = new ArrayList<>();
            for (int i = 0; i < in.length; i++) {
                if (in[i] == 0) continue;
                in[i] -= least;
                pot += least;
                if (seats.get(i).folded) continue;
                int s = alive() == 1 ? 0 : score(i);
                if (s > best) {
                    best = s;
                    win.clear();
                }
                if (s == best) win.add(i);
            }
            // Everybody who had paid for this part has folded: it goes to the last one left.
            if (win.isEmpty()) for (int i = 0; i < in.length; i++) if (!seats.get(i).folded) win.add(i);
            for (int k = 0; k < win.size(); k++) {
                Seat s = seats.get(win.get(k));
                int n = pot / win.size() + (k < pot % win.size() ? 1 : 0);
                s.won += n;
                s.stack += n;
            }
        }
    }

    // ---- those who are not players ----

    /** Chance to win against the others who are still in, by playing the rest of the hand many times. */
    double chance(int me) {
        Seat s = seats.get(me);
        int others = Math.min(3, alive() - 1), wins = 0, n = 220;
        List<Integer> rest = new ArrayList<>();
        for (int c = 0; c < 52; c++) {
            boolean known = board.contains(c);
            for (int k : s.cards) known |= k == c;
            if (!known) rest.add(c);
        }
        int[] all = new int[7];
        double sum = 0;
        for (int t = 0; t < n; t++) {
            int size = rest.size(), missing = draw ? 0 : 5 - board.size();
            int[] table = new int[5];
            for (int i = 0; i < board.size(); i++) table[i] = board.get(i);
            for (int i = 0; i < missing; i++) table[board.size() + i] = pick(rest, --size);
            int mine = value(s.cards, table, all), better = 0, same = 0;
            for (int o = 0; o < others; o++) {
                int[] his = new int[s.cards.length];
                for (int i = 0; i < his.length; i++) his[i] = pick(rest, --size);
                int v = value(his, table, all);
                if (v > mine) better++;
                else if (v == mine) same++;
            }
            if (better == 0) sum += 1.0 / (1 + same);
        }
        return sum / n;
    }

    /** A random card out of the first ones, moved behind them. */
    private int pick(List<Integer> rest, int last) {
        int i = r.nextInt(last + 1), c = rest.get(i);
        rest.set(i, rest.get(last));
        rest.set(last, c);
        return c;
    }

    private int value(int[] own, int[] table, int[] all) {
        System.arraycopy(own, 0, all, 0, own.length);
        if (draw) return Hands.score(all, 5);
        System.arraycopy(table, 0, all, 2, 5);
        return Hands.score(all, 7);
    }

    /** The one whose turn it is moves by himself. */
    public void bot() {
        Seat s = seats.get(turn);
        if (stage == Stage.EXCHANGE) {
            exchange(keep(s.cards));
            return;
        }
        Style st = s.style == null ? Style.ROOKIE : s.style;
        int call = toCall(turn), pot = pot();
        double win = chance(turn), price = call / (double) Math.max(1, pot + call), luck = r.nextDouble();
        win = Math.max(0, Math.min(1, win + (r.nextDouble() - 0.5) * 2 * slip));
        // Before the exchange everybody hopes for more.
        if (draw && round == 0) win = win * 0.8 + 0.12;
        double fear = switch (st) {
            case SLY -> 0.02;
            case SILENT -> 0.08;
            case BULLY -> -0.06;
            case ROOKIE -> -0.10;
        }, bluff = switch (st) {
            case SLY -> 0.10;
            case SILENT -> 0.02;
            case BULLY -> 0.16;
            case ROOKIE -> 0.04;
        }, strong = switch (st) {
            case SLY -> 0.58;
            case SILENT -> 0.70;
            case BULLY -> 0.52;
            case ROOKIE -> 0.76;
        };
        int players = Math.min(3, alive() - 1);
        // A fair share is smaller when there are more hands.
        double need = strong - 0.09 * (players - 1);
        boolean calm = call > s.stack / 2 && win < need + 0.12;
        if (win > need && luck < 0.8 && s.stack > call || luck < bluff && call <= blind * 2 && !calm && s.stack > call) {
            int size = (int) (pot * (win > need + 0.15 ? 0.75 : 0.45)) / Math.max(1, blind) * blind;
            // Nobody raises without end.
            if (high < blind * 24 || win > need + 0.2) {
                raise(call + Math.max(raise, size));
                return;
            }
        }
        if (call == 0 || win > price + fear && !(calm && win < 0.45)) call();
        else fold();
    }

    /** Which cards to change: everything outside of pairs, or one that spoils a straight or a flush. */
    static int keep(int[] c) {
        int score = Hands.score(c, 5), kind = Hands.kind(score);
        if (kind >= Hands.STRAIGHT) return 0;
        int marks = 0;
        for (int i = 0; i < 5; i++) {
            int same = 0;
            for (int j = 0; j < 5; j++) if (c[j] % 13 == c[i] % 13) same++;
            if (same == 1) marks |= 1 << i;
        }
        if (kind != Hands.HIGH) return marks;
        for (int i = 0; i < 5; i++) {
            int suit = c[i == 0 ? 1 : 0] / 13;
            boolean flush = true;
            for (int j = 0; j < 5; j++) if (j != i && c[j] / 13 != suit) flush = false;
            if (flush) return 1 << i;
        }
        // The two highest stay.
        marks = 31;
        for (int k = 0; k < 2; k++) {
            int best = -1;
            for (int i = 0; i < 5; i++) if ((marks >> i & 1) != 0 && (best < 0 || Hands.rank(c[i]) > Hands.rank(c[best]))) best = i;
            marks &= ~(1 << best);
        }
        return marks;
    }
}

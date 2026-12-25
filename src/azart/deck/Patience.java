package azart.deck;

import azart.deck.Pack.Card;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Three solitaires. Piles are lists, the last card is the upper one. It knows nothing about windows. */
public final class Patience {
    public enum Game { KLONDIKE, SPIDER, FREECELL }

    /** What a pile is for. */
    public enum Place { STOCK, WASTE, CELL, HOME, COLUMN }

    public static final class Pile {
        public final Place place;
        public final List<Card> cards = new ArrayList<>();
        /** How many cards from below are closed. */
        public int shut;

        Pile(Place place) { this.place = place; }

        public Card top() { return cards.isEmpty() ? null : cards.get(cards.size() - 1); }
    }

    /** A move: so many upper cards from one pile to another. From the stock to itself means a deal. */
    public record Move(int from, int to, int count) {}

    public final Game game;
    /** Klondike: cards at once, 1 or 3. Spider: suits, 1, 2 or 4. */
    public final int level;
    public final List<Pile> piles = new ArrayList<>();
    public int moves;
    private final List<int[][]> past = new ArrayList<>();
    private final List<Card> all = new ArrayList<>();

    public Patience(Game game, int level, Random r) {
        this.game = game;
        this.level = level;
        int packs = game == Game.SPIDER ? 2 : 1;
        List<Integer> codes = new ArrayList<>();
        for (int i = 0; i < 52 * packs; i++) codes.add(game == Game.SPIDER ? (level == 1 ? 3 : level == 2 ? i / 13 % 2 * 2 + 1 : i / 13 % 4) * 13 + i % 13 : i);
        Collections.shuffle(codes, r);
        for (int i = 0; i < codes.size(); i++) all.add(new Card(i, codes.get(i)));
        int next = 0;
        switch (game) {
            case KLONDIKE -> {
                add(Place.STOCK, 1);
                add(Place.WASTE, 1);
                add(Place.HOME, 4);
                add(Place.COLUMN, 7);
                for (int i = 0; i < 7; i++) {
                    for (int j = 0; j <= i; j++) piles.get(6 + i).cards.add(all.get(next++));
                    piles.get(6 + i).shut = i;
                }
            }
            case SPIDER -> {
                add(Place.STOCK, 1);
                add(Place.HOME, 8);
                add(Place.COLUMN, 10);
                for (int i = 0; i < 54; i++) piles.get(9 + i % 10).cards.add(all.get(next++));
                for (int i = 0; i < 10; i++) piles.get(9 + i).shut = piles.get(9 + i).cards.size() - 1;
            }
            default -> {
                add(Place.CELL, 4);
                add(Place.HOME, 4);
                add(Place.COLUMN, 8);
                for (; next < 52; next++) piles.get(8 + next % 8).cards.add(all.get(next));
            }
        }
        if (game != Game.FREECELL) {
            piles.get(0).cards.addAll(all.subList(next, all.size()));
            piles.get(0).shut = piles.get(0).cards.size();
        }
    }

    private void add(Place p, int n) { for (int i = 0; i < n; i++) piles.add(new Pile(p)); }

    // ---- the rules ----

    private static boolean red(Card c) { return c.suit() < 2; }

    /** Does the upper one belong on the lower one in a column? */
    private boolean fits(Card lower, Card upper) { return lower.rank() == upper.rank() + 1 && (game == Game.SPIDER || red(lower) != red(upper)); }

    /** Do these cards go together? In the spider only those of one suit do. */
    private boolean row(List<Card> l) {
        for (int i = 1; i < l.size(); i++) if (!fits(l.get(i - 1), l.get(i)) || game == Game.SPIDER && l.get(i).suit() != l.get(i - 1).suit()) return false;
        return true;
    }

    private int empty(Place p, int but) {
        int n = 0;
        for (int i = 0; i < piles.size(); i++) if (i != but && piles.get(i).place == p && piles.get(i).cards.isEmpty()) n++;
        return n;
    }

    /** Can so many upper cards of this pile be taken at all? */
    public boolean takes(int from, int count) {
        Pile p = piles.get(from);
        int n = p.cards.size();
        if (count < 1 || count > n - p.shut || p.place == Place.STOCK || p.place == Place.HOME && game == Game.SPIDER) return false;
        if (p.place != Place.COLUMN) return count == 1;
        return row(p.cards.subList(n - count, n)) && (game != Game.FREECELL || count <= (empty(Place.CELL, -1) + 1) << empty(Place.COLUMN, from));
    }

    public boolean can(int from, int to, int count) {
        if (from == to || !takes(from, count)) return false;
        Pile p = piles.get(from), q = piles.get(to);
        Card c = p.cards.get(p.cards.size() - count), top = q.top();
        return switch (q.place) {
            case CELL -> count == 1 && top == null;
            case HOME -> game != Game.SPIDER && count == 1 && (top == null ? c.rank() == 0 && home(c) == to : top.suit() == c.suit() && c.rank() == top.rank() + 1);
            case COLUMN -> top == null ? (game != Game.KLONDIKE || c.rank() == 12) && (game != Game.FREECELL || count <= (empty(Place.CELL, -1) + 1) << empty(Place.COLUMN, to)) : fits(top, c);
            default -> false;
        };
    }

    /** Every suit has a home with its picture. */
    private int home(Card c) { return (game == Game.KLONDIKE ? 2 : 4) + c.suit(); }

    // ---- moves ----

    private void remember() {
        int[][] s = new int[piles.size()][];
        for (int i = 0; i < s.length; i++) {
            Pile p = piles.get(i);
            s[i] = new int[p.cards.size() + 1];
            s[i][0] = p.shut;
            for (int j = 0; j < p.cards.size(); j++) s[i][j + 1] = p.cards.get(j).id();
        }
        past.add(s);
        moves++;
    }

    public boolean undo() {
        if (past.isEmpty()) return false;
        int[][] s = past.remove(past.size() - 1);
        for (int i = 0; i < s.length; i++) {
            Pile p = piles.get(i);
            p.cards.clear();
            p.shut = s[i][0];
            for (int j = 1; j < s[i].length; j++) p.cards.add(all.get(s[i][j]));
        }
        moves++;
        return true;
    }

    public boolean move(int from, int to, int count) {
        if (!can(from, to, count)) return false;
        remember();
        List<Card> l = piles.get(from).cards, part = l.subList(l.size() - count, l.size());
        piles.get(to).cards.addAll(part);
        part.clear();
        settle();
        return true;
    }

    /** Upper cards are opened, whole suits of the spider go home. */
    private void settle() {
        for (Pile p : piles) {
            if (p.place != Place.COLUMN) continue;
            int n = p.cards.size();
            if (game == Game.SPIDER && n - p.shut >= 13 && p.cards.get(n - 13).rank() == 12 && row(p.cards.subList(n - 13, n))) {
                for (Pile h : piles) if (h.place == Place.HOME && h.cards.isEmpty()) {
                    // The ace lies above.
                    h.cards.addAll(p.cards.subList(n - 13, n));
                    break;
                }
                p.cards.subList(n - 13, n).clear();
            }
            if (p.shut > 0 && p.shut >= p.cards.size()) p.shut = p.cards.size() - 1;
        }
    }

    /** A click on the stock. @return false when nothing can be dealt */
    public boolean deal() {
        if (game == Game.FREECELL) return false;
        Pile stock = piles.get(0);
        if (game == Game.SPIDER) {
            // All columns must have a card before new ones come.
            if (stock.cards.isEmpty() || empty(Place.COLUMN, -1) > 0) return false;
            remember();
            for (int i = 0; i < 10 && !stock.cards.isEmpty(); i++) piles.get(9 + i).cards.add(stock.cards.remove(stock.cards.size() - 1));
            stock.shut = stock.cards.size();
            settle();
            return true;
        }
        Pile waste = piles.get(1);
        if (stock.cards.isEmpty() && waste.cards.isEmpty()) return false;
        remember();
        if (stock.cards.isEmpty()) {
            Collections.reverse(waste.cards);
            stock.cards.addAll(waste.cards);
            waste.cards.clear();
        } else for (int i = 0; i < level && !stock.cards.isEmpty(); i++) waste.cards.add(stock.cards.remove(stock.cards.size() - 1));
        stock.shut = stock.cards.size();
        return true;
    }

    // ---- help ----

    /** Where a clicked card wants to go: home, to a fitting card, to an empty place. */
    public int best(int from, int count) {
        int found = -1, worth = 0;
        for (int i = 0; i < piles.size(); i++) {
            if (!can(from, i, count)) continue;
            Pile q = piles.get(i);
            Card c = piles.get(from).cards.get(piles.get(from).cards.size() - count);
            boolean whole = count == piles.get(from).cards.size() && piles.get(from).place == Place.COLUMN;
            int w = q.place == Place.HOME ? 5 : q.place == Place.CELL ? 1 : q.cards.isEmpty() ? whole ? 0 : 2 : q.top().suit() == c.suit() ? 4 : 3;
            if (w > worth) {
                worth = w;
                found = i;
            }
        }
        return found;
    }

    /** A move that brings something, or null. The deal comes last. */
    public Move hint() {
        Move good = null;
        int worth = 0;
        for (int i = 0; i < piles.size(); i++) {
            Pile p = piles.get(i);
            if (p.place == Place.HOME || p.place == Place.STOCK) continue;
            for (int n = 1; n <= p.cards.size() - p.shut && takes(i, n); n++) for (int j = 0; j < piles.size(); j++) {
                if (!can(i, j, n)) continue;
                Pile q = piles.get(j);
                int left = p.cards.size() - n;
                boolean opens = p.place == Place.COLUMN && left > 0 && left == p.shut, all = left == p.shut || p.place != Place.COLUMN, clears = p.place == Place.COLUMN && left == 0;
                int w = 0;
                if (q.place == Place.HOME) w = 9;
                else if (q.place == Place.COLUMN && !q.cards.isEmpty()) {
                    boolean suit = q.top().suit() == p.cards.get(left).suit();
                    // Only a part of a row is moved when it finds its own suit.
                    boolean torn = left > p.shut && fits(p.cards.get(left - 1), p.cards.get(left)) && (game != Game.SPIDER || p.cards.get(left - 1).suit() == p.cards.get(left).suit());
                    if (!torn) w = opens ? 8 : clears ? 6 : all ? 5 : game == Game.SPIDER ? suit ? 7 : 2 : 4;
                } else if (q.place == Place.COLUMN) w = clears ? 0 : opens ? 5 : p.place == Place.WASTE ? 4 : 1;
                else if (q.place == Place.CELL) w = 1;
                if (w > worth) {
                    worth = w;
                    good = new Move(i, j, n);
                }
            }
        }
        if (good != null && worth > 1) return good;
        if (game != Game.FREECELL && (!piles.get(0).cards.isEmpty() || game == Game.KLONDIKE && !piles.get(1).cards.isEmpty())) return new Move(0, 0, 0);
        return good;
    }

    /** Everything is open and in order: the rest goes home by itself. */
    public boolean easy() {
        if (game == Game.SPIDER || won()) return false;
        for (Pile p : piles) {
            if (p.shut > 0 || p.place == Place.WASTE && p.cards.size() > 1) return false;
            if (p.place == Place.COLUMN && !row(p.cards)) return false;
        }
        return true;
    }

    /** One card goes home. */
    public boolean send() {
        for (int i = 0; i < piles.size(); i++) if (piles.get(i).place != Place.HOME) for (int j = 0; j < piles.size(); j++) if (piles.get(j).place == Place.HOME && can(i, j, 1)) return move(i, j, 1);
        return false;
    }

    public boolean won() {
        int n = 0;
        for (Pile p : piles) if (p.place == Place.HOME) n += p.cards.size();
        return n == all.size();
    }

    public int size() { return all.size(); }
}

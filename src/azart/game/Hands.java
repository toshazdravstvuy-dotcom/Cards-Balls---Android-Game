package azart.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Cards are numbers 0..51: suit * 13 + rank, rank 0 is an ace and 12 a king. Here poker hands are compared. */
public final class Hands {
    public static final int HIGH = 0, PAIR = 1, TWO_PAIR = 2, SET = 3, STRAIGHT = 4, FLUSH = 5, FULL = 6, FOUR = 7, STRAIGHT_FLUSH = 8, ROYAL = 9;
    public static final String[] NAMES = {"high", "pair", "two_pair", "set", "straight", "flush", "full", "four", "straight_flush", "royal"};

    /** 2..14, an ace is the highest. */
    public static int rank(int card) { return card % 13 == 0 ? 14 : card % 13 + 1; }

    public static List<Integer> deck(int packs, Random r) {
        List<Integer> d = new ArrayList<>(packs * 52);
        for (int p = 0; p < packs; p++) for (int i = 0; i < 52; i++) d.add(i);
        Collections.shuffle(d, r);
        return d;
    }

    public static int draw(List<Integer> deck) { return deck.remove(deck.size() - 1); }

    public static int kind(int score) { return score >> 20; }

    /** Strength of the best five of up to seven cards: a bigger number wins, equal ones split the pot. */
    public static int score(int[] cards, int n) {
        int[] count = new int[15], suits = new int[4], masks = new int[4];
        int all = 0;
        for (int i = 0; i < n; i++) {
            int r = rank(cards[i]), s = cards[i] / 13;
            count[r]++;
            suits[s]++;
            masks[s] |= 1 << r;
            all |= 1 << r;
        }
        for (int s = 0; s < 4; s++) if (suits[s] >= 5) {
            int top = straight(masks[s]);
            if (top > 0) return (top == 14 ? ROYAL : STRAIGHT_FLUSH) << 20 | top << 16;
        }
        int four = 0, three = 0, pair = 0, second = 0;
        for (int r = 14; r >= 2; r--) {
            if (count[r] == 4 && four == 0) four = r;
            else if (count[r] == 3 && three == 0) three = r;
            else if (count[r] >= 2) {
                if (pair == 0) pair = r;
                else if (second == 0) second = r;
            }
        }
        if (four > 0) return FOUR << 20 | four << 16 | kickers(all & ~(1 << four), 1) >> 4;
        if (three > 0 && pair > 0) return FULL << 20 | three << 16 | pair << 12;
        for (int s = 0; s < 4; s++) if (suits[s] >= 5) return FLUSH << 20 | kickers(masks[s], 5);
        int top = straight(all);
        if (top > 0) return STRAIGHT << 20 | top << 16;
        if (three > 0) return SET << 20 | three << 16 | kickers(all & ~(1 << three), 2) >> 4;
        if (second > 0) return TWO_PAIR << 20 | pair << 16 | second << 12 | kickers(all & ~(1 << pair) & ~(1 << second), 1) >> 8;
        if (pair > 0) return PAIR << 20 | pair << 16 | kickers(all & ~(1 << pair), 3) >> 4;
        return kickers(all, 5);
    }

    /** The highest ranks one after another, the first in the bits 16..19. */
    private static int kickers(int mask, int n) {
        int out = 0;
        for (int r = 14, at = 16; r >= 2 && n > 0; r--) if ((mask >> r & 1) != 0) {
            out |= r << at;
            at -= 4;
            n--;
        }
        return out;
    }

    private static int straight(int mask) {
        // An ace also stands before a two.
        if ((mask >> 14 & 1) != 0) mask |= 2;
        for (int top = 14; top >= 5; top--) if ((mask >> top - 4 & 31) == 31) return top;
        return 0;
    }

    private Hands() {}
}

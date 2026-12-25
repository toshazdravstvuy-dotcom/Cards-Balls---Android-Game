package azart.game;

import java.util.Random;

/** Three reels of a slot machine. The window and the server know the same strips, only the places where they stop go over the network. */
public final class Slots {
    /** In the order of the picture. */
    public static final int APPLE = 0, ROD = 1, HORN = 2, POWDER = 3, CHEST = 4, EMERALD = 5, SHOE = 6, SEVEN = 7, MUG = 8, SKULL = 9, COINS = 10, CROWN = 11, KINDS = 12;
    /** Three in a row are worth so much. The sevens are the jackpot, and the powder turns the reels by itself. */
    public static final int[] PAYS = {12, 8, 6, 0, 40, 80, 15, 0, 5, 4, 22, 150};
    public static final int JACKPOT = -1, FREE = -2, SPINS = 7, SIZE = 36;
    private static final int[] MANY = {3, 3, 3, 4, 3, 2, 3, 2, 5, 3, 3, 2}, LUCK = {5, 5, 5, 3, 4, 3, 4, 1, 5, 3, 4, 2};
    /** Milliseconds until a reel stands still, and ticks until all of them do. */
    public static final long[] STOP = {1000, 1550, 2150};
    public static final int TICKS = 45;
    private static final int[][] STRIPS = new int[3][SIZE];

    static {
        for (int reel = 0; reel < 3; reel++) {
            int[] left = MANY.clone();
            Random r = new Random(77 + reel);
            int before = -1;
            for (int i = 0; i < SIZE; i++) {
                int sum = 0, k = -1;
                for (int n : left) sum += n;
                // Equal ones do not stand side by side while there is a choice.
                for (int a = 0; a < 30; a++) {
                    int at = r.nextInt(sum);
                    for (k = 0; at >= left[k]; k++) at -= left[k];
                    if (k != before) break;
                }
                left[k]--;
                STRIPS[reel][i] = before = k;
            }
        }
    }

    public static int at(int reel, int place) { return STRIPS[reel][Math.floorMod(place, SIZE)]; }

    /** @return bets paid for the middle line, {@link #JACKPOT} or {@link #FREE} */
    public static int pay(int a, int b, int c) {
        if (a == SEVEN && b == SEVEN && c == SEVEN) return JACKPOT;
        if (a == POWDER && b == POWDER && c == POWDER) return FREE;
        if (a == SKULL && b == SKULL && c == SKULL) return PAYS[SKULL];
        // The crown takes the place of anything but sevens, powder and skulls.
        int k = -1;
        boolean same = true;
        for (int s : new int[]{a, b, c}) if (s != CROWN) {
            same &= k < 0 || k == s;
            k = s;
        }
        if (k < 0) return PAYS[CROWN];
        if (same && k != SEVEN && k != POWDER && k != SKULL) return PAYS[k];
        if (a == MUG && (b == MUG || b == CROWN) || a == CROWN && b == MUG) return 2;
        return a == MUG ? 1 : 0;
    }

    /** Which three symbols a win consists of, -1 for smaller ones. */
    public static int kind(int paid) {
        if (paid == JACKPOT) return SEVEN;
        if (paid == FREE) return POWDER;
        for (int k = 0; k < KINDS; k++) if (PAYS[k] == paid && k != SEVEN && k != POWDER) return k;
        return -1;
    }

    /** Where the reels stop. Every fifth time three equal ones come: it is played for fun, not for money. */
    public static int[] spin(Random r) {
        int[] s = {r.nextInt(SIZE), r.nextInt(SIZE), r.nextInt(SIZE)};
        if (r.nextInt(5) > 0) return s;
        int sum = 0, k = 0;
        for (int i : LUCK) sum += i;
        for (int at = r.nextInt(sum); at >= LUCK[k]; k++) at -= LUCK[k];
        for (int i = 0; i < 3; i++) while (at(i, s[i]) != k) s[i]++;
        for (int i = 0; i < 3; i++) s[i] %= SIZE;
        return s;
    }

    /** Where the reel is after so many milliseconds, in symbols; it stops with a small jump back. */
    public static double place(int reel, int from, int to, long ms) {
        double q = Math.max(0, Math.min(1, ms / (double) STOP[reel])), way = Math.floorMod(to - from, SIZE) + SIZE * (1 + reel);
        double e = 1 - Math.pow(1 - q, 2.2);
        return from + way * e + 0.35 * Math.sin(Math.PI * Math.max(0, (q - 0.8) / 0.2)) * (q < 1 ? 1 : 0);
    }

    private Slots() {}
}

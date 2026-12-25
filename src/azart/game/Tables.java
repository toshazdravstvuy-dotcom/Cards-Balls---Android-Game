package azart.game;

import java.util.List;

/** Rules of blackjack, baccarat and casino hold'em. */
public final class Tables {
    // ---- blackjack ----

    /** Points of a hand; an ace is 11 while there is room for it. */
    public static int points(List<Integer> hand) {
        int n = 0, aces = 0;
        for (int c : hand) {
            int r = c % 13 + 1;
            n += r == 1 ? 11 : Math.min(10, r);
            if (r == 1) aces++;
        }
        while (n > 21 && aces-- > 0) n -= 10;
        return n;
    }

    public static boolean natural(List<Integer> hand) { return hand.size() == 2 && points(hand) == 21; }

    /** What comes back for a finished hand, the bet itself included. */
    public static int blackjack(List<Integer> hand, List<Integer> dealer, int bet, boolean split) {
        int me = points(hand), he = points(dealer);
        boolean mine = natural(hand) && !split, his = natural(dealer);
        if (mine) return his ? bet : bet + bet * 3 / 2;
        if (me > 21 || his) return 0;
        return he > 21 || me > he ? bet * 2 : me == he ? bet : 0;
    }

    // ---- baccarat ----

    /** The last digit of the sum: tens and pictures count nothing. */
    public static int baccarat(List<Integer> hand) {
        int n = 0;
        for (int c : hand) n += Math.min(10, c % 13 + 1) % 10;
        return n % 10;
    }

    public static boolean playerDraws(List<Integer> player, List<Integer> banker) { return baccarat(player) <= 5 && baccarat(banker) < 8; }

    /** @param player his hand after the third card, if there was one */
    public static boolean bankerDraws(List<Integer> player, List<Integer> banker) {
        int b = baccarat(banker);
        if (player.size() == 2) return b <= 5 && baccarat(player) < 8;
        int third = Math.min(10, player.get(2) % 13 + 1) % 10;
        return switch (b) {
            case 0, 1, 2 -> true;
            case 3 -> third != 8;
            case 4 -> third >= 2 && third <= 7;
            case 5 -> third >= 4 && third <= 7;
            case 6 -> third == 6 || third == 7;
            default -> false;
        };
    }

    public static final List<String> BACCARAT = List.of("player", "banker", "tie", "player_pair", "banker_pair");

    /** What comes back for a bet, the bet itself included. */
    public static int baccarat(String on, int bet, List<Integer> player, List<Integer> banker) {
        int p = baccarat(player), b = baccarat(banker);
        return switch (on) {
            case "player" -> p > b ? bet * 2 : p == b ? bet : 0;
            // The house keeps five of every hundred from the banker, and at least one chip.
            case "banker" -> b > p ? bet * 2 - Math.max(1, bet / 20) : p == b ? bet : 0;
            case "tie" -> p == b ? bet * 9 : 0;
            case "player_pair" -> player.get(0) % 13 == player.get(1) % 13 ? bet * 12 : 0;
            case "banker_pair" -> banker.get(0) % 13 == banker.get(1) % 13 ? bet * 12 : 0;
            default -> 0;
        };
    }

    /** Fields of the baccarat table in the picture of 1280 by 720, null outside of them. */
    public static String baccaratAt(double x, double y) {
        if (x >= 480 && x <= 800) return y >= 386 && y < 446 ? "tie" : y >= 446 && y < 514 ? "banker" : y >= 514 && y < 618 ? "player" : null;
        if (y >= 440 && y < 612 && x >= 200 && x < 480) return "player_pair";
        if (y >= 440 && y < 612 && x > 800 && x <= 1080) return "banker_pair";
        return null;
    }

    public static double[] baccaratPlace(String on) {
        return switch (on) {
            case "tie" -> new double[]{640, 414};
            case "banker" -> new double[]{640, 482};
            case "player" -> new double[]{640, 578};
            case "player_pair" -> new double[]{372, 540};
            default -> new double[]{908, 540};
        };
    }

    // ---- casino hold'em ----

    /** How many antes are paid for a winning hand of this kind. */
    public static int ante(int kind) {
        return switch (kind) {
            case Hands.ROYAL -> 100;
            case Hands.STRAIGHT_FLUSH -> 20;
            case Hands.FOUR -> 10;
            case Hands.FULL -> 3;
            case Hands.FLUSH -> 2;
            default -> 1;
        };
    }

    /** The dealer plays with a pair of fours or better. */
    public static boolean qualifies(int score) { return Hands.kind(score) > Hands.PAIR || Hands.kind(score) == Hands.PAIR && (score >> 16 & 15) >= 4; }

    /** What comes back when the hero has called: ante and a call of two antes are on the table. */
    public static int casino(int mine, int dealer, int ante) {
        if (!qualifies(dealer)) return ante * 3 + ante * ante(Hands.kind(mine));
        if (mine > dealer) return ante * 3 + ante * ante(Hands.kind(mine)) + ante * 2;
        return mine == dealer ? ante * 3 : 0;
    }

    private Tables() {}
}

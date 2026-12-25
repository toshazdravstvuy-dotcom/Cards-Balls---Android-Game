package azart.deck;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Cards of the pocket deck. The code is suit * 13 + rank, rank 0 is the ace and 12 the king, as on the picture with the cards. */
public final class Pack {
    /** One card. The number stays with it for the whole game, so that the window can follow it. */
    public record Card(int id, int code) {
        public int rank() { return code % 13; }

        public int suit() { return code / 13; }

        /** Strength: 2 to 10, jack 11, queen 12, king 13, ace 14. */
        public int might() { return rank() == 0 ? 14 : rank() + 1; }
    }

    /** @param small 36 cards from the six up instead of 52 */
    public static List<Card> shuffled(Random r, boolean small) {
        List<Integer> codes = new ArrayList<>();
        for (int c = 0; c < 52; c++) if (!small || c % 13 == 0 || c % 13 >= 5) codes.add(c);
        Collections.shuffle(codes, r);
        // Numbers are given after the shuffle and say nothing about the cards.
        List<Card> all = new ArrayList<>();
        for (int i = 0; i < codes.size(); i++) all.add(new Card(i + 1, codes.get(i)));
        return all;
    }

    private Pack() {}
}

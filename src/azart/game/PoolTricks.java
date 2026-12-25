package azart.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Riddles of the house: one shot has to send every ball down. Each of them has been solved by the same physics, and each can be turned over in two ways. */
public final class PoolTricks {
    /** How often the bet comes back for one and for two balls. */
    public static final int[] PAYS = {2, 4};

    /** How many balls, then number and place of each; 0 is the white one. */
    private static final int[][] ALL = {
            {1, 0, 735, 198, 1, 317, 423},
            {1, 0, 1035, 266, 1, 416, 257},
            {1, 0, 366, 164, 1, 120, 335},
            {1, 0, 1023, 340, 1, 926, 454},
            {1, 0, 197, 230, 1, 728, 310},
            {1, 0, 554, 248, 1, 1083, 492},
            {1, 0, 819, 138, 1, 854, 496},
            {1, 0, 529, 178, 1, 224, 457},
            {2, 0, 330, 122, 1, 470, 142, 3, 483, 264},
            {2, 0, 725, 176, 1, 929, 132, 3, 840, 228},
            {2, 0, 464, 357, 1, 672, 562, 3, 611, 525},
            {2, 0, 338, 351, 1, 403, 369, 3, 443, 267},
            {2, 0, 431, 432, 1, 642, 140, 3, 633, 192},
            {2, 0, 425, 584, 1, 542, 441, 3, 473, 561},
            {2, 0, 524, 141, 1, 639, 216, 3, 535, 226},
            {2, 0, 416, 291, 1, 356, 417, 3, 475, 507}
    };

    /** @param level 0 or 1 */
    public static Pool pick(int level, Random r) {
        List<int[]> l = new ArrayList<>();
        for (int[] a : ALL) if (a[0] == level + 1) l.add(a);
        int[] a = l.get(r.nextInt(l.size()));
        boolean over = r.nextBoolean(), side = r.nextBoolean();
        Pool p = new Pool();
        for (int i = 1; i + 2 < a.length; i += 3) {
            p.on[a[i]] = true;
            p.x[a[i]] = side ? 1280 - a[i + 1] : a[i + 1];
            p.y[a[i]] = over ? 720 - a[i + 2] : a[i + 2];
        }
        return p;
    }

    private PoolTricks() {}
}

package azart.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Rules of billiards for two, or for one who trains. */
public final class PoolMatch {
    public enum Mode { EIGHT, NINE, FREE, TRAIN, TRICK }

    /** Kinds in eight-ball. */
    public static final int OPEN = 0, FULL = 1, HALF = 2;
    /** What the last shot was; the names are keys of texts. */
    public static final String[] WORDS = {"", "break", "pot", "miss", "foul_white", "foul_none", "foul_wrong", "groups", "win", "lose", "respot", "trick_yes", "trick_no"};
    /** Balls needed in a free game. */
    public static final int GOAL = 8;

    public final Mode mode;
    public Pool table;
    public int turn, winner = -1, shots, word = 1;
    /** Kind of the first player; the other has the other one. */
    public int group;
    public final int[] score = new int[2];
    /** The white ball may be put anywhere. */
    public boolean hand;
    private final Random r;

    public PoolMatch(Mode mode, Random r, int first) {
        this.mode = mode;
        this.r = r;
        turn = first;
        table = mode == Mode.NINE ? Pool.nine(r) : Pool.eight(r);
    }

    /** A riddle: balls lie so that one shot sends all of them down. */
    public PoolMatch(Pool riddle, Random r) {
        mode = Mode.TRICK;
        this.r = r;
        table = riddle.copy();
        word = 0;
    }

    public int kind(int who) { return group == OPEN ? OPEN : who == 0 ? group : 3 - group; }

    private static boolean of(int kind, int ball) { return kind == FULL ? ball >= 1 && ball <= 7 : kind == HALF && ball >= 9; }

    public int left(int kind) {
        int n = 0;
        for (int i = 1; i < 16; i++) if (table.on[i] && of(kind, i)) n++;
        return n;
    }

    /** Balls this one may touch first. */
    public List<Integer> want(int who) {
        List<Integer> l = new ArrayList<>();
        for (int i = 1; i < 16; i++) if (table.on[i]) {
            if (mode == Mode.NINE) {
                l.add(i);
                return l;
            }
            if (mode != Mode.EIGHT || (kind(who) == OPEN ? i != 8 : of(kind(who), i))) l.add(i);
        }
        if (l.isEmpty() && table.on[8]) l.add(8);
        return l;
    }

    /** @return whether the place is free and the ball lies there now */
    public boolean place(double x, double y) {
        if (!hand || !table.free(x, y, 0)) return false;
        table.place(x, y);
        return true;
    }

    /** One shot. @return ticks until everything rests */
    public int shoot(double dx, double dy, double power) {
        boolean opening = shots == 0;
        int me = turn, mine = kind(me);
        List<Integer> want = want(me);
        boolean eight = mode == Mode.EIGHT && want.size() == 1 && want.get(0) == 8;
        // Both sides count from the same rounded places.
        table = Pool.load(table.save());
        table.shoot(dx, dy, power);
        int time = table.run();
        shots++;
        hand = false;
        List<Integer> down = new ArrayList<>(table.down);
        boolean white = down.remove((Integer) 0);
        if (mode == Mode.TRICK) {
            boolean all = !white;
            for (int i = 1; i < 16; i++) all &= !table.on[i];
            winner = all ? 0 : 1;
            word = all ? 11 : 12;
            return time;
        }
        int foul = white ? 4 : table.first < 0 ? 5 : mode != Mode.TRAIN && mode != Mode.FREE && !want.contains(table.first) && !opening ? 6 : 0;
        boolean again = false;
        word = down.isEmpty() ? opening ? 1 : 3 : 2;
        switch (mode) {
            case EIGHT -> {
                if (down.contains(8)) {
                    if (opening) {
                        table.spot(8);
                        word = 10;
                    } else {
                        winner = foul == 0 && eight ? me : 1 - me;
                        word = winner == me ? 8 : 9;
                        if (white) table.spot(0);
                        return time;
                    }
                }
                if (group == OPEN && foul == 0 && !opening) for (int b : down) if (b != 8) {
                    int k = b < 8 ? FULL : HALF;
                    group = me == 0 ? k : 3 - k;
                    word = 7;
                    break;
                }
                for (int b : down) again |= b != 8 && (mine == OPEN || of(mine, b));
                score[0] = kind(0) == OPEN ? 0 : 7 - left(kind(0));
                score[1] = kind(1) == OPEN ? 0 : 7 - left(kind(1));
            }
            case NINE -> {
                if (down.contains(9)) {
                    if (foul == 0) {
                        winner = me;
                        word = 8;
                        return time;
                    }
                    table.spot(9);
                }
                again = !down.isEmpty();
                if (foul == 0) score[me] += down.size();
            }
            case FREE -> {
                if (foul == 0) score[me] += down.size();
                else for (int b : down) table.spot(b);
                again = !down.isEmpty();
                if (score[me] >= GOAL) {
                    winner = me;
                    word = 8;
                    return time;
                }
            }
            default -> {
                score[0] += down.size();
                again = true;
                boolean any = false;
                for (int i = 1; i < 16; i++) any |= table.on[i];
                if (!any) {
                    table = Pool.eight(r);
                    white = false;
                    shots = 0;
                }
            }
        }
        if (foul != 0) {
            word = foul;
            if (white) table.spot(0);
            hand = true;
            if (mode != Mode.TRAIN) turn = 1 - me;
        } else if (!again) turn = 1 - me;
        return time;
    }

    /** What a mob would do. */
    public double[] think(double skill) {
        List<Integer> want = want(turn);
        if (shots == 0) return Pool.miss(new double[]{Pool.FOOT_X - table.x[0], Pool.MID_Y - table.y[0] + r.nextDouble() * 6 - 3, 0.9 + r.nextDouble() * 0.1}, 0.9, r);
        int mine = kind(turn);
        double[] s = table.think(want, p -> {
            double v = p.down.contains(0) ? -6 : 0;
            if (!want.contains(p.first)) v -= 5;
            for (int b : p.down) if (b != 0) v += mode == Mode.EIGHT ? b == 8 ? want.contains(8) ? 9 : -20 : mine == OPEN || of(mine, b) ? 3 : -1.5 : mode == Mode.NINE && b == 9 ? 9 : 3;
            return v;
        }, r);
        return Pool.miss(s, skill, r);
    }

    /** With the white ball in the hand a mob tries a few places. */
    public void settle() {
        if (!hand) return;
        List<Integer> want = want(turn);
        if (want.isEmpty()) return;
        for (int i = 0; i < 40; i++) {
            int b = want.get(r.nextInt(want.size())), k = r.nextInt(6);
            double px = Pool.POCKETS[k][0] - table.x[b], py = Pool.POCKETS[k][1] - table.y[b], d = Math.sqrt(px * px + py * py), far = 90 + r.nextInt(160);
            if (place(table.x[b] - px / d * far, table.y[b] - py / d * far)) return;
        }
    }
}

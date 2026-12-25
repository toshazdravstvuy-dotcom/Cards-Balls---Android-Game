package azart.play;

import azart.engine.*;

import azart.game.Pool;
import azart.game.PoolMatch;
import azart.game.PoolTricks;

/** A billiard table: against a guest of the house, against another player, alone, or a riddle for chips. */
final class PoolRoom extends Room {
    /** Buttons of the menu: five games, then two levels of the riddles. */
    static final int GAME = 40, LEVEL = 50, GIVE = 60;
    /** Time for a move, and how long a mob aims, in ticks. */
    private static final int MOVE = 20 * 60, AIM = 26;
    private static final double ONE = 1e6;

    private PoolMatch.Mode mode = PoolMatch.Mode.EIGHT;
    private PoolMatch match;
    private final int stake = Room.ONE;
    private int level, shots;
    /** Last shot: what was before it, direction and power. */
    private int[] before = new int[0], shot = new int[4];
    /** Balls roll, or somebody aims. */
    private boolean rolling;
    private double skill;
    /** The two players in the order of the match; the second is null against a mob. */
    private Guest one, two;

    PoolRoom() { super(Kind.POOL); }

    @Override
    int seats() { return 2; }

    @Override
    boolean needsDealer() { return false; }

    @Override
    boolean field(String key) { return false; }

    @Override
    String rules() { return "pool"; }

    private boolean solo() { return mode == PoolMatch.Mode.TRAIN || mode == PoolMatch.Mode.TRICK; }

    // ---- before the game ----

    @Override
    boolean enough(Guest g, int n) {
        if (mode != PoolMatch.Mode.TRAIN) g.bets.put("pool", Room.ONE);
        return true;
    }

    @Override
    boolean stands(Guest g) { return mode == PoolMatch.Mode.TRAIN || g.staked() > 0; }

    @Override
    void press(Guest g, int b, int n) {
        if (betting) {
            for (Guest o : guests) if (o.ready) return;
            if (b >= GAME && b < GAME + PoolMatch.Mode.values().length) mode = PoolMatch.Mode.values()[b - GAME];
            if (b >= LEVEL && b < LEVEL + PoolTricks.PAYS.length) level = b - LEVEL;
        } else if (b == GIVE && mode == PoolMatch.Mode.TRAIN && !rolling) finish(-1);
    }

    @Override
    void start() {
        one = guests.get(0);
        two = guests.size() > 1 ? guests.get(1) : null;
        shots = 0;
        before = new int[0];
        if (mode == PoolMatch.Mode.TRICK) match = new PoolMatch(PoolTricks.pick(level, r), r);
        else match = new PoolMatch(mode, r, solo() ? 0 : r.nextInt(2));
        if (two == null && !solo()) {
            skill = Bot.cue();
        }
        sound(SoundEvents.WOOD_PLACE, 0.7f, 1.4f);
        turn();
    }

    // ---- the game ----

    private Guest mover() { return match.turn == 0 ? one : two; }

    private void turn() {
        rolling = false;
        hurry = mode == PoolMatch.Mode.TRAIN ? 0 : MOVE;
        if (mover() != null) return;
        hurry = 0;
        rolling = true;
        // He looks at the table first; what he has chosen is seen while he aims.
        step(14 + r.nextInt(16), () -> {
            if (match == null) return;
            match.settle();
            double[] s = match.think(skill);
            blow(s[0], s[1], s[2], AIM);
        });
    }

    private void blow(double dx, double dy, double power, int aim) {
        double l = Math.sqrt(dx * dx + dy * dy);
        if (l < 1e-9) return;
        shot = new int[]{(int) Math.round(dx / l * ONE), (int) Math.round(dy / l * ONE), (int) Math.round(Math.max(0.03, Math.min(1, power)) * 1000), aim};
        before = match.table.save();
        shots++;
        rolling = true;
        hurry = 0;
        int time = match.shoot(shot[0] / ONE, shot[1] / ONE, shot[2] / 1000.0);
        step(aim + time + 8, this::rest);
    }

    /** Everything lies still again. */
    private void rest() {
        if (match == null) return;
        if (match.winner >= 0) {
            finish(match.winner);
            return;
        }
        turn();
    }

    @Override
    void shot(Guest g, int n, String key) {
        if (betting || rolling || match == null || mover() != g) return;
        try {
            double a = Integer.parseInt(key) / 1e5;
            blow(StrictMath.cos(a), StrictMath.sin(a), n / 1000.0, 0);
        } catch (NumberFormatException e) {
            // Not a shot.
        }
    }

    @Override
    void place(Guest g, int n, String key) {
        if (betting || rolling || match == null || mover() != g) return;
        try {
            match.place(n / 10.0, Integer.parseInt(key) / 10.0);
        } catch (NumberFormatException e) {
            // Not a place.
        }
    }

    @Override
    void late() {
        if (match == null || solo() && mode != PoolMatch.Mode.TRICK) return;
        if (mode == PoolMatch.Mode.TRICK) {
            finish(1);
            return;
        }
        match.turn = 1 - match.turn;
        match.hand = true;
        match.word = 3;
        turn();
    }

    /** @param winner 0 or 1, -1 when it was only practice */
    private void finish(int winner) {
        rolling = true;
        hurry = 0;
        if (mode == PoolMatch.Mode.TRICK) pay(one, stake, winner == 0 ? stake * PoolTricks.PAYS[level] : 0);
        else if (winner >= 0) {
            if (one != null && one.playing) pay(one, stake, winner == 0 ? stake * 2 : 0);
            if (two != null && two.playing) pay(two, stake, winner == 1 ? stake * 2 : 0);
            Guest best = winner == 0 ? one : two;
            if (best != null) award(best, "pool_win");
        }
        if (winner >= 0) sound(winner == 0 || two != null ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS, 0.7f, winner == 0 ? 1.3f : 0.8f);
        step(winner < 0 ? 1 : 70, this::over);
    }

    private void over() {
        match = null;
        rolling = false;
        shots = 0;
        before = new int[0];
        one = two = null;
        open();
    }

    /** Who goes away loses, and the other one has won. */
    @Override
    void gaveUp(Guest g) {
               if (match == null || g.staked() < 1) return;
        super.gaveUp(g);
        Guest o = g == one ? two : one;
        g.playing = false;
        if (o != null && o != g && o.playing && o.staked() > 0) {
            pay(o, stake, stake * 2);
            o.playing = false;
        }
        match.winner = g == one ? 1 : 0;
        rolling = true;
        hurry = 0;
        step(50, this::over);
    }

    @Override
    void see(Guest g, View v) {
        v.t.putInt("mode", mode.ordinal());
        v.t.putInt("level", level);
        if (match == null) return;
        int me = g == two ? 1 : 0;
        v.t.putInt("me", me);
        v.t.putInt("turn", match.turn);
        v.t.putInt("winner", match.winner);
        v.t.putInt("pw", match.word);
        v.t.putInt("kind_own", match.kind(me));
        v.t.putInt("kind_foe", match.kind(1 - me));
        v.t.putInt("score_own", match.score[me]);
        v.t.putInt("score_foe", match.score[1 - me]);
        v.t.putBoolean("hand", match.hand);
        v.t.putBoolean("moves", rolling);
        v.t.putInt("shots", shots);
        v.t.putIntArray("shot", shot.clone());
        v.t.putIntArray("before", before.clone());
        v.t.putIntArray("balls", match.table.save());
        v.t.putIntArray("want", match.winner >= 0 || solo() ? new int[0] : match.want(match.turn).stream().mapToInt(i -> i).toArray());
        Component foeName = two == null ? Component.translatable("azart.bot") : (g == one ? two : one).p.getDisplayName();
        v.t.putString("foe", Component.Serializer.toJson(foeName));
    }
}

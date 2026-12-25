package azart.play;

import azart.engine.*;

import azart.game.Roulette;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One wheel for everybody at the table. */
final class RouletteRoom extends Room {
    /** Ticks the wheel turns; the window counts the same time. */
    private static final int TURN = 140;
    private final List<Integer> history = new ArrayList<>();
    private int number = -1, spins;
    private boolean turning;

    RouletteRoom() { super(Kind.ROULETTE); }

    @Override
    boolean field(String key) { return key.length() < 12 && !Roulette.numbers(key).isEmpty(); }

    @Override
    void start() {
        number = r.nextInt(37);
        spins++;
        turning = true;
        sound(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1, 0.7f);
        step(TURN, this::land);
        step(90, this::open);
    }

    private void land() {
        turning = false;
        history.add(0, number);
        if (history.size() > 22) history.remove(22);
        for (Guest g : guests) {
            if (!g.playing) continue;
            int paid = 0;
            for (Map.Entry<String, Integer> e : g.bets.entrySet()) if (Roulette.numbers(e.getKey()).contains(number)) {
                paid += e.getValue() * (Roulette.odds(e.getKey()) + 1);
                if (Roulette.numbers(e.getKey()).size() == 1) award(g, number == 0 ? "zero" : "straight_up");
            }
            pay(g, g.staked(), paid);
        }
        sound(SoundEvents.NOTE_BLOCK_BELL, 1, 1.2f);
    }

    @Override
    void see(Guest g, View v) {
        v.t.putInt("spins", spins);
        v.t.putInt("number", number);
        v.t.putBoolean("turning", turning);
        v.t.putIntArray("history", history.stream().mapToInt(i -> i).toArray());
        // While the result is shown, winning chips of the round stay where they were.
        Map<String, Integer> on = !betting && !turning ? g.last : g.bets;
        for (Map.Entry<String, Integer> e : on.entrySet()) {
            if (!betting && !turning && !Roulette.numbers(e.getKey()).contains(number)) continue;
            double[] at = Roulette.place(e.getKey());
            v.chips(e.getValue(), at[0], at[1]);
        }
        if (betting) betButtons(g, v, "spin");
        if (!betting && !turning) v.t.putInt("mark", number);
        if (turning) v.note(text("spinning"), View.GOLD);
    }
}

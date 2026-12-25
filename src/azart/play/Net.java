package azart.play;

import azart.client.Windows;
import azart.deck.Duel;
import azart.engine.CompoundTag;
import azart.engine.Game;

/** What the tables tell their windows, and what the windows ask of the tables. */
public final class Net {
    /** A bet, a bet taken back, a button, the end, a shot, the white ball. */
    public static final int BET = 0, UNBET = 1, BUTTON = 2, LEAVE = 3, SHOT = 5, PLACE = 6;

    /** A game has just begun and has no window yet. Later news never open one: it may have been closed a moment ago. */
    public static boolean opens;

    /** What the last game still wanted to say does not matter any more. */
    public static void open() {
        Game.forget();
        opens = true;
    }

    public static void see(CompoundTag t) { Game.later(() -> Windows.see(t)); }

    public static void act(int what, int n, String key) {
        Game.later(() -> {
            if (what >= Duel.FIRST) Duel.act(what, n);
            else Room.act(what, n, key);
        });
    }

    private Net() {}
}

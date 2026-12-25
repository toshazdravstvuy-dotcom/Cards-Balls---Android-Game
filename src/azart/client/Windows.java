package azart.client;

import azart.deck.Duel;
import azart.engine.CompoundTag;
import azart.engine.Game;
import azart.engine.Screen;
import azart.play.Kind;
import azart.play.Net;

/** Opens the window that belongs to a table. */
public final class Windows {
    public static void see(CompoundTag t) {
        int kind = t.getInt("kind");
        if (Net.opens && kind >= 0) {
            Net.opens = false;
            Screen s = kind >= Duel.GAME ? new DeckScreen() : kind == Kind.POOL.ordinal() ? new PoolScreen() : new CasinoScreen();
            Game.setScreen(s);
        }
        if (Game.screen instanceof DeckScreen s) {
            if (kind == Duel.CLOSED) s.shut();
            else if (kind >= Duel.GAME) s.see(t);
        } else if (Game.screen instanceof PoolScreen s && kind == Kind.POOL.ordinal()) s.see(t);
        else if (Game.screen instanceof CasinoScreen s && kind >= 0 && kind < Kind.POOL.ordinal()) s.see(t);
    }

    private Windows() {}
}

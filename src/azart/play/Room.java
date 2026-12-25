package azart.play;

import azart.deck.Duel;
import azart.engine.CompoundTag;
import azart.engine.Component;
import azart.engine.Game;
import azart.engine.SoundEvent;


import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A table with people around it. It lives while somebody sits there. */
public abstract class Room {
    /** Buttons. */
    static final int MAIN = 0, WIPE = 1, REPEAT = 2, FOLD = 10, CALL = 11, RAISE = 12, CHANGE = 14, HIT = 20, STAND = 21, DOUBLE = 22, SPLIT = 23, VARIANT = 30, OTHER = 33;
    /** The table where the player sits, or null. */
    private static Room now;

    /** One who sits at the table. */
    static class Guest {
        final Player p;
        final Map<String, Integer> bets = new LinkedHashMap<>(), last = new LinkedHashMap<>();
        boolean ready, playing;
        /** What the last round has brought. */
        int net;
        boolean told;

        Guest(Player p) { this.p = p; }

        int staked() {
            int n = 0;
            for (int i : bets.values()) n += i;
            return n;
        }
    }

    private record Step(int ticks, Runnable run) {}

    final Kind kind;
    final Random r = new Random();
    final List<Guest> guests = new ArrayList<>();
    private final Deque<Step> steps = new ArrayDeque<>();
    private int wait;
    /** Bets are open; otherwise the round goes on. */
    boolean betting = true;
    /** Ticks left for a move, 0 when nobody is hurried. */
    int hurry;

    Room(Kind kind) { this.kind = kind; }

    // ---- to come and to go ----

    /** @param poker 0 to 2, which poker it is, otherwise it does not matter; @param players how many sit there, where bots can play */
    public static void sit(Kind kind, int poker, int players) {
        leave();
        Duel.leave();
        Room room = switch (kind) {
            case ROULETTE -> new RouletteRoom();
            case BLACKJACK -> new BlackjackRoom();
            case BACCARAT -> new BaccaratRoom();
            case POKER -> new PokerRoom();
            case SLOTS -> new SlotRoom();
            case POOL -> new PoolRoom();
        };
        if (room instanceof PokerRoom t) {
            t.variant = poker;
            t.players = players;
        }
        now = room;
        Net.open();
        room.guests.add(new Guest(Player.ME));
        // Against the dealer the bots play beside the hero.
        if (kind == Kind.BLACKJACK || kind == Kind.POKER && poker == 1) for (Bot b : Bot.some(room.r, players - 1)) room.guests.add(new Guest(Player.bot(b)));
        room.show();
    }

    /** The player stands up, and whoever closes the game does so as well. */
    public static void leave() { if (now != null) now.leave(now.guests.get(0)); }

    // ---- bets are only a sign of what somebody hopes for ----

    /** Every bet is the same. The number is for the rules inside and is never shown. */
    static final int ONE = 25;
    private static final int PLENTY = 1_000_000;

    int chips(Guest g) { return PLENTY; }

    boolean stake(Guest g, int n) { return true; }

    void back(Guest g, int n) {}

    void award(Guest g, String id) {}

    /** A table where one only guesses, and plays nothing himself. */
    private boolean guess() { return kind == Kind.ROULETTE || kind == Kind.BACCARAT; }

    int seats() { return 1; }

    boolean needsDealer() { return true; }

    /** Which rules belong to this table. */
    String rules() { return kind.id(); }

    /** Chips that are on the table right now. */
    void refund(Guest g) {
        back(g, g.staked());
        g.bets.clear();
    }

    private void leave(Guest g) {
        if (betting || !g.playing) refund(g);
        else gaveUp(g);
        guests.clear();
        now = null;
        Account.save();
    }

    /** Somebody stands up in the middle of a round: his chips stay. */
    void gaveUp(Guest g) {
        if (g.staked() > 0 && g.p == Player.ME) Account.count(kind, -1);
        g.bets.clear();
    }

    // ---- bets ----

    /** Whether there is such a field. */
    abstract boolean field(String key);

    private void bet(Guest g, String key, int n) {
        if (!betting || g.ready || !field(key)) return;
        // The second click takes the pawn away again.
        if (g.bets.remove(key) == null && g.bets.size() < 40) g.bets.put(key, ONE);
    }

    private void unbet(Guest g, String key) {
        if (!betting || g.ready) return;
        Integer n = g.bets.remove(key);
        if (n != null) back(g, n);
    }

    /** The round begins when everybody has pressed the button and somebody has bet. */
    void begin() {
        if (!betting || guests.isEmpty()) return;
        boolean any = false;
        for (Guest g : guests) {
            if (!g.ready) return;
            any |= stands(g);
        }
        if (!any) {
            for (Guest g : guests) g.ready = false;
            return;
        }
        betting = false;
        for (Guest g : guests) {
            g.playing = stands(g);
            g.ready = false;
            g.told = false;
            g.net = 0;
            g.last.clear();
            g.last.putAll(g.bets);
        }
        start();
    }

    /** Whether this one takes part in the round. */
    boolean stands(Guest g) { return g.staked() > 0; }

    abstract void start();

    /** The round is over, bets are open again. */
    void open() {
        betting = true;
        hurry = 0;
        for (Guest g : guests) g.playing = false;
        Account.save();
    }

    void pay(Guest g, int staked, int paid) {
        // Where one guesses, one right pawn is enough.
        g.net = paid == staked ? 0 : guess() && paid > 0 ? 1 : paid - staked;
        if (staked > 0 && g.p == Player.ME) Account.count(kind, g.net);
        g.bets.clear();
        g.told = true;
    }

    // ---- moves ----

    static void act(int what, int n, String key) {
        Room room = now;
        if (room == null) return;
        Guest g = room.guests.get(0);
        switch (what) {
            case Net.LEAVE -> {
                room.leave(g);
                return;
            }
            case Net.BET -> room.bet(g, key, n);
            case Net.UNBET -> room.unbet(g, key);
            case Net.BUTTON -> {
                int b;
                try {
                    b = Integer.parseInt(key);
                } catch (NumberFormatException e) {
                    return;
                }
                if (room.betting && b == MAIN) {
                    if (!room.enough(g, n)) return;
                    // There is only one thing to hope for here, and the bots are always ready.
                    for (Guest o : room.guests) {
                        if (room.kind == Kind.BLACKJACK) o.bets.put("box", ONE);
                        if (room.field("ante")) o.bets.put("ante", ONE);
                        o.ready = true;
                    }
                    room.begin();
                } else if (room.betting && b == WIPE) {
                    if (!g.ready) room.refund(g);
                } else if (room.betting && b == REPEAT) {
                    if (!g.ready && g.bets.isEmpty()) for (Map.Entry<String, Integer> e : new LinkedHashMap<>(g.last).entrySet()) room.bet(g, e.getKey(), e.getValue());
                } else room.press(g, b, n);
            }
            case Net.SHOT -> room.shot(g, n, key);
            case Net.PLACE -> room.place(g, n, key);
            default -> { return; }
        }
        if (now == room) room.show();
    }

    /** Whether the main button may be pressed. @param n the number chosen in the window */
    boolean enough(Guest g, int n) { return true; }

    void press(Guest g, int button, int n) {}

    /** Billiards: the blow of the cue, and the place of the white ball. */
    void shot(Guest g, int n, String key) {}

    void place(Guest g, int n, String key) {}

    // ---- time ----

    void step(int wait, Runnable run) { steps.add(new Step(wait, run)); }

    boolean busy() { return !steps.isEmpty(); }

    void sound(SoundEvent s, float volume, float pitch) { Game.play(s, pitch, volume * 0.8f); }

    /** Every tick when nothing is planned. */
    void idle() {}

    /** Nobody has moved in time. */
    void late() {}

    /** Twenty times a second. */
    public static void tick() { if (now != null) now.time(); }

    private void time() {
        if (!steps.isEmpty()) {
            if (++wait >= steps.peek().ticks) {
                wait = 0;
                steps.poll().run.run();
                show();
            }
            return;
        }
        if (hurry > 0 && --hurry == 0) {
            late();
            show();
        }
        idle();
    }

    // ---- what is seen ----

    void show() {
        if (!guests.isEmpty()) {
            // Only the hero looks at the table.
            Guest g = guests.get(0);
            View v = new View();
            v.t.putInt("kind", kind.ordinal());
            v.t.putBoolean("betting", betting && !g.ready);
            if (hurry > 0) v.t.putInt("hurry", hurry);
            see(g, v);
            v.t.putString("help", rules());
            if (Account.learn(rules())) v.t.putBoolean("new", true);
            if (betting && g.ready) v.note(text("waiting"), View.GOLD);
            else if (g.told && kind != Kind.SLOTS && !v.t.contains("note")) v.note(text((g.net > 0 ? "won" : g.net < 0 ? "lost" : "even") + (guess() ? "_guess" : "")), g.net > 0 ? View.GREEN : g.net < 0 ? View.RED : View.GOLD);
            Net.see(v.done());
        }
    }

    abstract void see(Guest g, View v);

    static Component text(String key, Object... args) { return Component.translatable("table." + Game.ID + "." + key, args); }

    /** Buttons of a table with open bets. */
    void betButtons(Guest g, View v, String main) {
        v.button(MAIN, g.ready ? "wait" : main, 0, true);
        if (g.ready) return;
        if (!guess()) return;
        if (!g.bets.isEmpty()) v.button(WIPE, "wipe", 1, true);
        else if (!g.last.isEmpty()) v.button(REPEAT, "repeat", 2, true);
    }
}

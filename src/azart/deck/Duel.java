package azart.deck;

import azart.engine.CompoundTag;
import azart.engine.Component;
import azart.engine.Game;
import azart.engine.ListTag;
import azart.engine.SoundEvent;
import azart.engine.SoundEvents;
import azart.play.Account;
import azart.play.Net;
import azart.play.Bot;
import azart.play.Room;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A game of cards: the player against one, two or three bots. */
public final class Duel {
    /** Messages of the window from {@link #FIRST} on belong here. */
    public static final int FIRST = 20, CHOOSE = 20, LEAVE = 21, AGAIN = 22, MENU = 23;
    /** Kinds of the window: closed, and the games themselves. */
    public static final int CLOSED = -2, GAME = 11;
    public static final String[] NAMES = {"chests", "durak", "durak_pass", "drunkard", "points", "stoss", "domino", "eralash"};
    private static final int ME = 0;
    /** The game that goes on, or null. */
    private static Duel now;

    /** The bots, from the left of the player around the table. */
    private final Bot[] bots;
    private final int players;
    private final int kind;
    private final Random r = new Random();
    private DeckGame game;
    private int think, said, sayer;
    private Component word;
    private boolean over;

    private Duel(int kind, int players) {
        this.kind = kind;
        this.players = players;
        bots = Bot.some(r, players - 1);
        begin(-1);
    }

    /** Some games are only for two or only for four. */
    public static boolean choice(int kind) { return !NAMES[kind].equals("stoss") && !NAMES[kind].equals("eralash"); }

    private static Component text(String key, Object... args) { return Component.translatable(Game.ID + "." + key, args); }

    public static void start(int kind, int players) {
        Room.leave();
        now = new Duel(kind, NAMES[kind].equals("stoss") ? 2 : NAMES[kind].equals("eralash") ? 4 : players);
        Net.open();
        now.show();
    }

    private void begin(int first) {
        game = DeckGame.create(kind, r, first, players);
        game.names[0] = Component.translatable("azart.you").getString();
        for (int i = 0; i < bots.length; i++) game.names[i + 1] = bots[i].name();
        over = false;
        think = 20;
    }

    // ---- the end ----

    /** The player closes the game. */
    public static void leave() { now = null; }

    private static void shut() {
        now = null;
        Account.save();
        CompoundTag t = new CompoundTag();
        t.putInt("kind", CLOSED);
        Net.see(t);
    }

    private void finish() {
        over = true;
        int w = game.winner;
        Game.play(w == ME ? SoundEvents.PLAYER_LEVELUP : SoundEvents.NOTE_BLOCK_BASS, w == ME ? 1.1f : 0.8f, 0.6f);
        Account.duel(NAMES[kind], w);
    }

    // ---- moves ----

    public static void act(int what, int n) {
        Duel d = now;
        if (d == null) return;
        int side = ME;
        if (what == LEAVE) {
            now = null;
            Account.save();
            return;
        }
        if (what == MENU) {
            if (d.over) shut();
            return;
        }
        if (what == AGAIN) {
            if (!d.over) return;
            int w = d.game.winner, l = d.game.loser;
            // The fool is attacked first, in the other games the one after the winner begins.
            d.begin(l >= 0 ? (l + d.players - 1) % d.players : w < 0 ? -1 : (w + 1) % d.players);
            d.show();
            return;
        }
        if (d.over || d.game.pause > 0 && what != DeckGame.AUTO) return;
        if (!d.game.act(side, what, n)) {
            // In the little chests everybody tells the truth.
            if (what != DeckGame.HAVE && what != DeckGame.NONE) return;
            CompoundTag t = d.picture(side);
            t.putBoolean("hint", true);
            Net.see(t);
            return;
        }
        d.moved();
    }

    private void moved() {
        int slow = players > 2 ? 11 : 18;
        think = slow + r.nextInt(slow);
        for (DeckGame.Word x : game.words) {
            word = component(x.text());
            sayer = x.side();
            said++;
        }
        game.words.clear();
        Game.play(SoundEvents.BOOK_PAGE_TURN, 0.95f + r.nextFloat() * 0.3f, 0.5f);
        if (game.winner != DeckGame.GOING) finish();
        show();
    }

    /** Twenty times a second. */
    public static void tick() { if (now != null) now.time(); }

    private void time() {
        if (over) return;
        if (game.pause > 0) {
            game.pause--;
            // Buttons and lights come when the cards have come to rest.
            if (game.pause == 0) show();
            return;
        }
        int side = game.turn();
        if (side < 0) {
            game.step();
            moved();
        } else if (side != ME && --think <= 0) {
            game.bot(side, bots[side - 1].style());
            moved();
        }
    }

    // ---- the picture ----

    private static Component component(Board.Text t) {
        // Names are not in the language file.
        if (t.key().startsWith("@")) return Component.literal(t.key().substring(1));
        Object[] a = new Object[t.args().length];
        for (int i = 0; i < a.length; i++) a[i] = t.args()[i] instanceof Board.Text o ? component(o) : t.args()[i];
        return text(t.key(), a);
    }

    private static String json(Board.Text t) { return component(t).getString(); }

    private void show() { Net.see(picture(ME)); }

    CompoundTag picture(int side) {
        Board b = new Board();
        game.show(side, b);
        CompoundTag t = new CompoundTag();
        t.putInt("kind", GAME + kind);
        t.putString("help", NAMES[kind]);
        if (Account.learn(NAMES[kind])) t.putBoolean("new", true);
        t.putInt("players", players);
        boolean still = !over && game.pause > 0;
        List<Integer> l = new ArrayList<>();
        for (int[] c : b.cards) for (int i : c) l.add(i);
        t.putIntArray("cards", numbers(l));
        t.putIntArray("exit", b.exit);
        l.clear();
        if (!still && !over) for (Map.Entry<Integer, Integer> e : b.allowed.entrySet()) l.addAll(List.of(e.getKey(), e.getValue()));
        t.putIntArray("allowed", numbers(l));
        l.clear();
        for (Board.Pile i : b.piles) l.addAll(List.of(i.x(), i.y(), i.h(), i.count(), still || over ? -1 : i.what()));
        t.putIntArray("piles", numbers(l));
        l.clear();
        for (int[] i : b.pawns) l.addAll(List.of(i[0], i[1]));
        t.putIntArray("pawns", numbers(l));
        l.clear();
        for (int[] i : b.marks) for (int k : i) l.add(k);
        t.putIntArray("marks", numbers(l));
        ListTag labels = new ListTag(), slots = new ListTag(), buttons = new ListTag();
        for (Board.Label i : b.labels) {
            CompoundTag o = new CompoundTag();
            o.putString("s", json(i.text()));
            o.putInt("x", i.x());
            o.putInt("y", i.y());
            o.putInt("c", i.color());
            o.putBoolean("b", i.big());
            o.putBoolean("n", i.text().key().startsWith("@"));
            labels.add(o);
        }
        if (!over) for (Board.Slot i : b.slots) {
            CompoundTag o = new CompoundTag();
            o.putInt("bit", i.bit());
            o.putInt("x", i.x());
            o.putInt("y", i.y());
            if (i.text() != null) o.putString("s", json(i.text()));
            slots.add(o);
        }
        if (over) {
            buttons.add(button(AGAIN, 0, new Board.Text("deck.button.again"), 0, true, -1));
            buttons.add(button(MENU, 0, new Board.Text("deck.button.menu"), 2, true, -1));
        } else for (Board.Button i : b.buttons) buttons.add(button(i.what(), i.n(), i.text(), i.color(), i.on() && (!still || i.what() == DeckGame.AUTO), i.icon()));
        t.put("labels", labels);
        t.put("slots", slots);
        t.put("buttons", buttons);
        t.putString("status", over ? json(new Board.Text("deck.over." + (game.winner < 0 ? "draw" : game.winner == side ? "won" : "lost"))) : json(b.status));
        t.putInt("over", !over ? 0 : game.winner < 0 ? 3 : game.winner == side ? 1 : 2);
        t.putBoolean("mine", b.mine && !still);
        if (word != null) {
            t.putString("word", word.getString());
            t.putInt("said", said);
            t.putBoolean("own", sayer == side);
            t.putIntArray("mouth", b.mouths[sayer]);
        }
        return t;
    }

    private static CompoundTag button(int what, int n, Board.Text s, int color, boolean on, int icon) {
        CompoundTag o = new CompoundTag();
        o.putInt("a", what);
        o.putInt("n", n);
        o.putString("s", json(s));
        o.putInt("c", color);
        o.putBoolean("on", on);
        o.putInt("icon", icon);
        return o;
    }

    private static int[] numbers(List<Integer> l) { return l.stream().mapToInt(i -> i).toArray(); }
}

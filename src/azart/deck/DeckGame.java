package azart.deck;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Rules of one game for two to four. It knows nothing about windows, so it can be played thousands of times in a test. The hero is always 0, the others sit clockwise from him. */
public abstract class DeckGame {
    public static final int GOING = -2, DRAW = -1;
    /** Moves. A card is played as id * 16 + the place: 0 to 5 beat this card, 6 pass on, 7 simply play. */
    public static final int PLAY = 100, DONE = 101, TAKE = 102, ASK = 103, HAVE = 104, NONE = 105, SUIT = 106, HIT = 107, STAND = 108, BEND = 109, DEAL = 110, FLIP = 111, AUTO = 112;

    /** Something said aloud by one side. */
    public record Word(int side, Board.Text text) {}

    protected final Random r;
    /** How many play. */
    protected final int n;
    /** What they are called. */
    public String[] names = {"", "", "", ""};
    /** Who has been left with the cards, when there is such a one. */
    public int loser = -1;
    public int winner = GOING;
    /** Ticks for the eyes before the next move. */
    public int pause;
    public final List<Word> words = new ArrayList<>();

    protected DeckGame(Random r, int n) {
        this.r = r;
        this.n = n;
    }

    protected static <T> List<List<T>> lists(int n) {
        List<List<T>> l = new ArrayList<>();
        for (int i = 0; i < n; i++) l.add(new ArrayList<>());
        return l;
    }

    /** Who has to move, -1 when the game goes on by itself. */
    public abstract int turn();

    /** Goes on by itself. */
    public abstract void step();

    /** @return false when it is not allowed */
    public abstract boolean act(int side, int what, int n);

    public abstract void bot(int side, Style s);

    public abstract void show(int side, Board b);

    protected void say(int side, String key, Object... args) { words.add(new Word(side, new Board.Text("deck.say." + key, args))); }

    protected static Pack.Card find(List<Pack.Card> l, int id) {
        for (Pack.Card c : l) if (c.id() == id) return c;
        return null;
    }

    /** @param kind number in the list of games, see Duel.NAMES */
    public static DeckGame create(int kind, Random r, int first, int n) {
        return switch (kind) {
            case 0 -> new Chests(r, first, n);
            case 1 -> new Durak(r, false, first, n);
            case 2 -> new Durak(r, true, first, n);
            case 3 -> new Drunkard(r, n);
            case 4 -> new Points(r, first, n);
            case 5 -> new Stoss(r, first, n);
            case 6 -> new Domino(r, first, n);
            default -> new Eralash(r, first);
        };
    }
}

package azart.play;

import azart.engine.CompoundTag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/** Numbers and settings of the player. They are kept in a file of the user, not in the folder of the game. */
public final class Account {
    private static CompoundTag d = new CompoundTag();

    private static Path file() {
        String own = System.getProperty("azart.save"), app = System.getenv("APPDATA");
        if (own != null) return Paths.get(own);
        return app != null ? Paths.get(app, "Azarting", "save.txt") : Paths.get(System.getProperty("user.home"), ".azarting", "save.txt");
    }

    public static Path folder() { return file().toAbsolutePath().getParent(); }

    public static void load() {
        try {
            if (Files.exists(file())) d = CompoundTag.read(new String(Files.readAllBytes(file()), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            System.err.println("the save was not read: " + e);
        }
        for (String k : new String[]{"stats", "known", "set"}) if (!d.contains(k)) d.put(k, new CompoundTag());
    }

    /** First a new file, then it takes the place of the old one: a cut wire spoils nothing. */
    public static void save() {
        try {
            Path to = file(), fresh = to.resolveSibling("save.new");
            Files.createDirectories(to.getParent());
            Files.write(fresh, d.text().getBytes(StandardCharsets.UTF_8));
            Files.move(fresh, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            System.err.println("the save was not written: " + e);
        }
    }

    public static CompoundTag settings() { return d.getCompound("set"); }

    public static CompoundTag stats() { return d.getCompound("stats"); }

    /** Everything from the beginning, only the settings stay. */
    public static void reset() {
        CompoundTag set = settings(), known = d.getCompound("known");
        d = new CompoundTag();
        d.put("set", set);
        d.put("known", known);
        d.put("stats", new CompoundTag());
        save();
    }

    /** End of a round at a table. @param net above zero is a win, below it a loss */
    static void count(Kind kind, int net) {
        CompoundTag s = stats();
        more("rounds", 1);
        more("at_" + kind.id(), 1);
        if (net > 0) {
            more("wins", 1);
            more("won_" + kind.id(), 1);
            s.putInt("streak", s.getInt("streak") + 1);
            s.putInt("row", Math.max(s.getInt("row"), s.getInt("streak")));
        } else if (net < 0) s.putInt("streak", 0);
    }

    static void more(String key, int n) { stats().putInt(key, stats().getInt(key) + n); }

    /** A game of cards is over. @param winner 0 is the player */
    public static void duel(String game, int winner) {
        more("deck", 1);
        more("at_" + game, 1);
        if (winner == 0) {
            more("deck_won", 1);
            more("won_" + game, 1);
        }
        save();
    }

    /** @return whether this game is new for the player: then its rules are shown by themselves */
    public static boolean learn(String game) {
        CompoundTag k = d.getCompound("known");
        if (k.getBoolean(game)) return false;
        k.putBoolean(game, true);
        return true;
    }

    /** A solitaire has been begun, or has come out. */
    public static void solitaire(String game, boolean won) {
        more(won ? "solved" : "patience", 1);
        more(won ? "won_" + game : "at_" + game, 1);
        save();
    }

    private Account() {}
}

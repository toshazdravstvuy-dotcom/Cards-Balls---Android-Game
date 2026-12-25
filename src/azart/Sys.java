package azart;

import java.io.File;

/** What the menu may ask of the phone. */
public final class Sys {
    /** On a phone the game always fills the whole screen. */
    public static final boolean WINDOW = false;
    static Main main;

    public static boolean full() { return true; }

    public static void toggle() {}

    public static void quit() { if (main != null) main.quit(); }

    /** Opens the files of the phone: the chosen songs play in billiards. */
    public static void pickSongs() { if (main != null) main.pick(); }

    private static int count = -1;

    public static int songs() {
        if (count < 0) {
            File[] l = azart.engine.Sounds.songs == null ? null : azart.engine.Sounds.songs.listFiles();
            count = l == null ? 0 : l.length;
        }
        return count;
    }

    static void recount() { count = -1; }

    private Sys() {}
}

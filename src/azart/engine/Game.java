package azart.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;

/** What is open right now, and what has to be done before the next frame. */
public final class Game {
    public static final String ID = "dark_oak_casino";
    /** Size of the window in real pixels. */
    public static int width = 1280, height = 720;
    public static Font font;
    public static Screen screen;
    /** The window that opens when all the others are closed. */
    public static Supplier<Screen> home;
    private static final Deque<Runnable> LATER = new ArrayDeque<>();

    public static ResourceLocation rl(String path) { return new ResourceLocation(path.replace("textures/", "")); }

    /** The table and its window talk to each other through this queue, never in the middle of a click or a frame. */
    public static void later(Runnable r) { LATER.add(r); }

    public static void forget() { LATER.clear(); }

    public static void work() { for (int n = LATER.size(); n > 0 && !LATER.isEmpty(); n--) LATER.poll().run(); }

    public static void setScreen(Screen s) {
        Screen was = screen;
        screen = s == null ? home.get() : s;
        screen.open(width, height, font);
        if (was != null && was != screen) was.removed();
    }

    public static void resize(int w, int h) {
        width = Math.max(1, w);
        height = Math.max(1, h);
        if (screen != null) screen.open(width, height, font);
    }

    public static void play(SoundEvent s, float pitch, float volume) { Sounds.play(s, volume, pitch); }

    private Game() {}
}

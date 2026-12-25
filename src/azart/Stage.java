package azart;

import azart.client.MenuScreen;
import azart.client.PoolScreen;
import azart.deck.Duel;
import azart.engine.Batch;
import azart.engine.Font;
import azart.engine.Game;
import azart.engine.Gl;
import azart.engine.GuiGraphics;
import azart.engine.Lang;
import azart.engine.Sounds;
import azart.play.Account;
import azart.play.Room;

/** The part of the game that is the same on a computer and on a phone: its clock, its frame, and what the hand does. */
public final class Stage {
    private static final long TICK = 50_000_000;
    /** Played with a finger, not with a mouse. */
    public static boolean touch = Boolean.getBoolean("azart.touch");
    private static double mx = touch ? -10000 : 0, my = mx;
    private static long last, left;
    // A finger has no way to point before it presses. So the game first draws a frame with the finger at its place, and only then the press comes.
    private static boolean down, up;
    private static double nextX, nextY;

    /** Before there is a window. */
    static void load() {
        Account.load();
        Lang.load(Account.settings().getString("lang").equals("en") ? "en" : "ru");
    }

    /** When it can already be drawn and heard. */
    static void start(int w, int h) {
        if (Account.settings().contains("music")) Sounds.musicVolume = Account.settings().getFloat("music");
        if (Account.settings().contains("sound")) Sounds.volume = Account.settings().getFloat("sound");
        Game.font = new Font();
        Game.home = MenuScreen::new;
        Game.resize(w, h);
        Game.setScreen(null);
    }

    /** Whoever closes the game in the middle of a round has stood up from the table. */
    static void leave() {
        Room.leave();
        Duel.leave();
        Account.save();
    }

    /** Lets the clock of the game catch up. After a long stop it does not run to catch up. */
    static void clock() {
        long now = System.nanoTime();
        if (last != 0) left = Math.min(left + now - last, 5 * TICK);
        last = now;
        for (; left >= TICK; left -= TICK) tick();
    }

    static void tick() {
        Room.tick();
        Duel.tick();
        Sounds.room(Game.screen instanceof PoolScreen ? "billard" : "");
        Sounds.tick();
    }

    static void frame() {
        Game.work();
        Gl.viewport(Game.width, Game.height);
        Gl.clear(0.05f, 0.035f, 0.03f);
        Batch.begin();
        Game.screen.render(new GuiGraphics(Game.width, Game.height), (int) mx, (int) my, 1);
        Batch.flush();
        if (Game.screen instanceof MenuScreen s) s.over();
        else if (touch) arrow();
        Batch.flush();
        if (!down) return;
        down = false;
        Game.screen.mouseClicked(mx, my, 0);
        mx = nextX;
        my = nextY;
        if (up) lift();
    }

    // ---- a mouse ----

    static void mouse(double x, double y) {
        mx = x;
        my = y;
    }

    static void press(int button) { Game.screen.mouseClicked(mx, my, button); }

    static void release(int button) { Game.screen.mouseReleased(mx, my, button); }

    static void wheel(double by) { Game.screen.mouseScrolled(mx, my, by); }

    static void back() { Game.screen.onClose(); }

    // ---- a finger ----

    /** Size of a point, then the place of the arrow back. It lies at the empty edge if there is one. */
    private static float k, ax, ay;

    private static void arrow() {
        k = Math.min(Game.width / 480f, Game.height / 270f);
        float edge = (Game.width - 480 * k) / 2;
        ax = Math.max(2 * k, edge - 26 * k);
        ay = 5 * k;
        GuiGraphics g = new GuiGraphics(Game.width, Game.height);
        g.pose().translate(ax, ay, 0);
        g.pose().scale(k, k, 1);
        boolean hov = over(mx, my);
        g.fill(0, 0, 22, 18, 0xFF7A562C);
        g.fill(1, 1, 21, 17, hov ? 0xFF8A6A34 : 0xFF34261E);
        for (int i = 0; i < 6; i++) g.fill(5 + i, 8 - i, 6 + i, 10 + i, 0xFFF0C860);
        g.fill(11, 7, 17, 11, 0xFFF0C860);
    }

    private static boolean over(double x, double y) { return k > 0 && x < ax + 26 * k && y < ay + 24 * k; }

    static void fingerDown(double x, double y) {
        if (!(Game.screen instanceof MenuScreen) && over(x, y)) {
            Game.play(azart.engine.SoundEvents.UI_BUTTON_CLICK, 1, 0.4f);
            back();
            return;
        }
        mx = nextX = x;
        my = nextY = y;
        down = true;
        up = false;
    }

    static void fingerMove(double x, double y) {
        if (mx < -9000 && !down) return;
        nextX = x;
        nextY = y;
        if (!down) mouse(x, y);
    }

    static void fingerUp() {
        if (mx < -9000 && !down) return;
        up = true;
        if (!down) lift();
    }

    /** Nothing stays lit where the finger has been. */
    private static void lift() {
        up = false;
        Game.screen.mouseReleased(mx, my, 0);
        mx = my = -10000;
    }

    private Stage() {}
}

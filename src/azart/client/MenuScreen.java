package azart.client;

import azart.Stage;
import azart.Sys;
import azart.deck.Duel;
import azart.deck.Patience;
import azart.engine.CompoundTag;
import azart.engine.Component;
import azart.engine.FormattedCharSequence;
import azart.engine.Game;
import azart.engine.GuiGraphics;
import azart.engine.Lang;
import azart.engine.Screen;
import azart.engine.SoundEvents;
import azart.engine.Sounds;
import azart.play.Account;
import azart.play.Bot;
import azart.play.Kind;
import azart.play.Room;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The menu over the picture of the house: games, how many play, tricks, numbers and settings. */
public final class MenuScreen extends Screen {
    private static final int W = Canvas.W, H = Canvas.H, GOLD = 0xF0C860, TEXT = 0xF0E0C0, DIM = 0xB8A890;

    private enum Page { MAIN, GAMES, MORE, PLAYERS, TRICKS, STATS, SETTINGS, ABOUT }

    /** All games, and those that have games inside. */
    private static final String[] GAMES = {"durak_all", "poker_all", "patience_all", "eralash", "chests", "drunkard", "points", "stoss", "domino", "roulette", "blackjack", "baccarat", "slots", "pool"};
    private static final Map<String, String[]> MORE = Map.of("durak_all", new String[]{"durak", "durak_pass"}, "poker_all", new String[]{"texas", "five", "house"}, "patience_all", new String[]{"klondike", "spider", "freecell"});
    /** Lanterns and candles of the picture: x, y and size of the glow in its own pixels. */
    private static final int[][] LIGHTS = {{375, 195, 74}, {967, 195, 74}, {102, 352, 62}, {1242, 352, 62}, {190, 358, 40}, {1153, 358, 40}, {489, 358, 40}, {852, 358, 40}, {1003, 692, 66}, {247, 236, 78}, {1096, 236, 78}, {359, 286, 54}, {985, 286, 54}};
    /** After a game its page is open again. */
    private static Page page = Page.MAIN;
    private static String more = "durak_all", chosen = "durak";

    private record Btn(double x, double y, double w, double h, Runnable act) {}

    private final List<Btn> buttons = new ArrayList<>();
    private final Canvas canvas = new Canvas();
    private double mx, my;
    private Component tip;
    /** A slider that is held: 0 music, 1 sounds. */
    private int held = -1;
    private long asked;

    public MenuScreen() { super(Component.literal("Shattered Chunks")); }

    private static long now() { return System.currentTimeMillis(); }

    private static Component tr(String key, Object... a) { return Component.translatable("azart." + key, a); }

    private static void go(Page p) {
        page = p;
        Tricks.stop();
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        canvas.fit();
        mx = canvas.x(mouseX);
        my = canvas.y(mouseY);
        buttons.clear();
        tip = null;
        if (held >= 0) slide(held);
        renderBackground(g);
        canvas.begin(g);
        picture(g, "gui/menu", 0, 0, W, H, 1);
        for (int i = 0; i < LIGHTS.length; i++) {
            double t = now() / 1000.0 + i * 7.3;
            glow(g, LIGHTS[i][0] / 2.8f, LIGHTS[i][1] / 2.8f, LIGHTS[i][2] / 2.8f, 0xFFB040, (float) (0.62 + 0.2 * Math.sin(t * 2.1) + 0.12 * Math.sin(t * 5.7) + 0.06 * Math.sin(t * 13)));
        }
        if (page != Page.MAIN) g.fill(0, 0, W, H, page == Page.TRICKS ? 0x90080504 : page == Page.GAMES || page == Page.STATS ? 0xB4080504 : 0xD4080504);
        switch (page) {
            case MAIN -> main(g);
            case GAMES -> games(g);
            case MORE -> more(g);
            case PLAYERS -> players(g);
            case TRICKS -> tricks(g);
            case STATS -> stats(g);
            case SETTINGS -> settings(g);
            case ABOUT -> about(g);
        }
        if (tip != null) Canvas.tip(g, font, List.of(tip), mx, my);
        g.pose().popPose();
    }

    /** Called when everything flat has been drawn. */
    public void over() { if (page == Page.TRICKS) Tricks.draw(); }

    private static void glow(GuiGraphics g, float x, float y, float r, int color, float much) {
        for (int i = 1; i <= 9; i++) round(g, x, y, r * i / 9, (int) (9 * much) << 24 | color);
    }

    /** A disc of flat strips. */
    private static void round(GuiGraphics g, float x, float y, float r, int color) {
        int n = 9;
        for (int i = 0; i < n; i++) {
            float a = -1 + 2f * i / n, m = a + 1f / n, w = (float) Math.sqrt(Math.max(0, 1 - m * m)) * r;
            g.pose().pushPose();
            g.pose().translate(x - w, y + a * r, 0);
            g.pose().scale(2 * w, 2 * r / n, 1);
            g.fill(0, 0, 1, 1, color);
            g.pose().popPose();
        }
    }

    private static void picture(GuiGraphics g, String name, float x, float y, float w, float h, float light) {
        g.setColor(light, light, light, 1);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w, h, 1);
        g.blit(Game.rl("textures/" + name + ".png"), 0, 0, 1, 1, 0f, 0f, 1, 1, 1, 1);
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    private void main(GuiGraphics g) {
        // The golden button is a part of the picture.
        if (over(184, 161, 112, 38)) {
            float k = (float) (0.75 + 0.25 * Math.sin(now() / 160.0));
            for (int i = 0; i < 4; i++) g.fill(187 - i, 164 - i, 294 + i, 197 + i, (int) (20 * k) << 24 | 0xFFF0B0);
        }
        buttons.add(new Btn(184, 161, 112, 38, () -> go(Page.GAMES)));
        if (!Lang.code.equals("ru")) {
            g.fill(196, 169, 284, 188, 0xFFC07818);
            write(g, tr("menu.play"), 240, 172, 0xFFF4D0, 1.6f, true);
        }
        Page[] to = {Page.TRICKS, Page.STATS, Page.SETTINGS, Page.ABOUT};
        String[] names = {"tricks", "stats", "settings", "about", "exit"};
        for (int i = 0; i < names.length; i++) {
            int n = i;
            plank(g, 11 + i * 93, 240, 86, 25, tr("menu." + names[i]), true, n == 4 ? Sys::quit : () -> go(to[n]));
        }
    }

    /** A little wooden button with words. */
    private void plank(GuiGraphics g, float x, float y, float w, float h, Component c, boolean on, Runnable act) {
        boolean hov = over(x, y, w, h);
        picture(g, "btn/plank", x, y, w, h, hov ? 1.35f : on ? 1 : 0.55f);
        fit(g, c, x + w / 2, y + h / 2 - 4, w - 14, hov ? 0xFFFFFF : on ? 0xF0D090 : DIM);
        buttons.add(new Btn(x, y, w, h, act));
    }

    /** A button of the author. In other languages it is a plank with words. */
    private void wooden(GuiGraphics g, String name, Component c, float x, float y, float w, float h, Component about, Runnable act) {
        boolean hov = over(x, y, w, h);
        float grow = hov ? 1.05f : 1, ww = w * grow, hh = h * grow, xx = x + (w - ww) / 2, yy = y + (h - hh) / 2;
        boolean own = Lang.code.equals("ru");
        picture(g, own ? "btn/" + name : "btn/plank", xx, yy, ww, hh, hov ? 1.3f : 1);
        if (!own) {
            float s = Math.min(h / 30, (w - 24) / Math.max(1, font.width(c)));
            write(g, c, x + w / 2, y + h / 2 - 4 * s, hov ? 0xFFFFFF : 0xF0D090, s, true);
        }
        if (hov && about != null) tip = about;
        buttons.add(new Btn(x, y, w, h, act));
    }

    private void head(GuiGraphics g, String name, Component c, float y, float w, float h) {
        if (name != null && Lang.code.equals("ru")) picture(g, "btn/" + name, 240 - w / 2, y, w, h, 1);
        else write(g, c, 240, y + 2, GOLD, 1.4f, true);
    }

    private void back(GuiGraphics g, Page to) { plank(g, 8, 7, 66, 19, tr("back"), true, () -> go(to)); }

    private void games(GuiGraphics g) {
        back(g, Page.MAIN);
        for (int i = 0; i < GAMES.length; i++) {
            String n = GAMES[i];
            boolean last = i >= 12, tall = n.equals("chests") || n.equals("stoss");
            float x = last ? 101 + (i - 12) * 146 : 28 + i % 3 * 146, y = 38 + i / 3 * 45;
            wooden(g, n, tr("game." + n), tall ? x + 10 : x, tall ? y - 2 : y, tall ? 112 : 132, tall ? 43 : 38, tr("game." + n + ".about"), () -> open(n));
        }
        // What the game is about stands above, so that it hides nothing.
        if (tip == null) head(g, null, tr("games"), 12, 0, 0);
        else fit(g, tip, 274, 14, 380, TEXT);
        tip = null;
    }

    private void open(String n) {
        if (MORE.containsKey(n)) {
            more = n;
            go(Page.MORE);
            return;
        }
        chosen = n;
        if (List.of("stoss", "eralash", "pool", "roulette", "baccarat", "slots", "klondike", "spider", "freecell").contains(n)) start(2);
        else go(Page.PLAYERS);
    }

    private void more(GuiGraphics g) {
        back(g, Page.GAMES);
        head(g, "head_" + more.replace("_all", ""), tr("game." + more), 78, 250, 15.4f);
        String[] l = MORE.get(more);
        float w = 140, h = l.length == 2 ? 36.5f : 54;
        if (l.length == 2) w = 190;
        if (l.length == 2) h = 49;
        for (int i = 0; i < l.length; i++) {
            String n = l[i];
            wooden(g, n, tr("game." + n), 240 + (i - (l.length - 1) / 2f) * (w + 12) - w / 2, 108, w, h, null, () -> open(n));
            float x = 240 + (i - (l.length - 1) / 2f) * (w + 12);
            int y = (int) (118 + h);
            for (FormattedCharSequence s : font.split(tr("game." + n + ".about"), (int) w - 6)) {
                g.drawString(font, s, (int) x - font.width(s) / 2, y, TEXT);
                y += 11;
            }
        }
    }

    private void players(GuiGraphics g) {
        boolean inside = false;
        for (String[] l : MORE.values()) inside |= List.of(l).contains(chosen);
        back(g, inside ? Page.MORE : Page.GAMES);
        write(g, tr("game." + chosen), 240, 46, GOLD, 2, true);
        fit(g, tr("game." + chosen + ".about"), 240, 70, 440, TEXT);
        head(g, "head_players", tr("players"), 98, 187, 14.6f);
        for (int i = 2; i <= 4; i++) {
            int n = i;
            wooden(g, "players" + n, tr("players." + n), 21 + (i - 2) * 150, 118, 138, 53, null, () -> start(n));
        }
        level(g, 240, 196);
    }

    /** How strong the bots are. */
    private void level(GuiGraphics g, int x, int y) {
        fit(g, tr("bots"), x, y, 200, DIM);
        for (int i = 0; i < 3; i++) {
            int n = i;
            plank(g, x - 126 + i * 85, y + 13, 82, 22, tr("bots." + i), Bot.level() == i, () -> {
                Bot.level(n);
                Account.save();
            });
        }
    }

    /** @param n how many play, together with the one at the computer */
    private static void start(int n) {
        Tricks.stop();
        for (int i = 0; i < Duel.NAMES.length; i++) if (Duel.NAMES[i].equals(chosen)) {
            Duel.start(i, n);
            return;
        }
        for (Patience.Game p : Patience.Game.values()) if (p.name().toLowerCase(Locale.ROOT).equals(chosen)) {
            Game.setScreen(new PatienceScreen(p));
            return;
        }
        switch (chosen) {
            case "texas" -> Room.sit(Kind.POKER, 0, n);
            case "house" -> Room.sit(Kind.POKER, 1, n);
            case "five" -> Room.sit(Kind.POKER, 2, n);
            default -> Room.sit(Kind.valueOf(chosen.toUpperCase(Locale.ROOT)), 0, n);
        }
    }

    private void panel(GuiGraphics g, int x, int y, int w, int h, Component name) {
        frame(g, x, y, w, h, 0x1E1613);
        g.fill(x + 1, y + 1, x + w - 1, y + 22, 0xFF3A2418);
        write(g, name, x + 10, y + 8, GOLD, 1, false);
        button(g, x + w - 62, y + 4, 58, 15, tr("back"), 0x34261E, () -> go(Page.MAIN));
    }

    private void tricks(GuiGraphics g) {
        back(g, Page.MAIN);
        for (int i = 0; i < TrickMoves.COUNT; i++) {
            int n = i;
            plank(g, 22 + i % 4 * 111, 188 + i / 4 * 26, 103, 24, tr("trick." + i), true, () -> Tricks.begin(n));
        }
        if (!Tricks.on()) write(g, tr("tricks_hint"), 240, 172, TEXT, 1, true);
    }

    private void row(GuiGraphics g, int x, int y, int w, int i, Component name, String value, int color) {
        if (i % 2 == 0) g.fill(x, y - 3, x + w, y + 11, 0x20FFFFFF);
        write(g, name, x + 4, y, TEXT, 1, false);
        write(g, Component.literal(value), x + w - 4 - font.width(value), y, color, 1, false);
    }

    private void stats(GuiGraphics g) {
        panel(g, 30, 12, 420, 246, tr("menu.stats"));
        CompoundTag s = Account.stats();
        int rounds = s.getInt("rounds"), wins = s.getInt("wins"), deck = s.getInt("deck"), won = s.getInt("deck_won"), solo = s.getInt("patience"), solved = s.getInt("solved");
        write(g, tr("stat.tables"), 135, 40, GOLD, 1, true);
        row(g, 38, 54, 196, 0, tr("stat.rounds"), String.valueOf(rounds), GOLD);
        row(g, 38, 69, 196, 1, tr("stat.wins"), wins + " (" + percent(wins, rounds) + ")", GOLD);
        row(g, 38, 84, 196, 2, tr("stat.row"), String.valueOf(s.getInt("row")), GOLD);
        write(g, tr("stat.patience"), 135, 108, GOLD, 1, true);
        row(g, 38, 122, 196, 0, tr("stat.dealt"), String.valueOf(solo), GOLD);
        row(g, 38, 137, 196, 1, tr("stat.solved"), solved + " (" + percent(solved, solo) + ")", GOLD);
        for (Patience.Game p : Patience.Game.values()) {
            String k = p.name().toLowerCase(Locale.ROOT);
            row(g, 38, 152 + p.ordinal() * 15, 196, p.ordinal(), tr("game." + k), String.valueOf(s.getInt("won_" + k)), TEXT);
        }
        String loved = "";
        int most = 0;
        for (String[] all : new String[][]{Duel.NAMES, {"poker", "blackjack", "baccarat", "roulette", "slots", "pool", "klondike", "spider", "freecell"}}) for (String k : all) if (s.getInt("at_" + k) > most) {
            most = s.getInt("at_" + k);
            loved = k;
        }
        row(g, 38, 207, 196, 1, tr("stat.loved"), "", GOLD);
        Component name = loved.isEmpty() ? Component.literal("-") : tr("game." + loved);
        write(g, name, 230 - font.width(name), 207, GOLD, 1, false);
        write(g, tr("stat.deck"), 345, 40, GOLD, 1, true);
        row(g, 246, 54, 196, 0, tr("stat.rounds"), String.valueOf(deck), GOLD);
        row(g, 246, 69, 196, 1, tr("stat.wins"), won + " (" + percent(won, deck) + ")", GOLD);
        for (int i = 0; i < Duel.NAMES.length; i++) row(g, 246, 88 + i * 15, 196, i, tr("game." + Duel.NAMES[i]), s.getInt("won_" + Duel.NAMES[i]) + " / " + s.getInt("at_" + Duel.NAMES[i]), TEXT);
        boolean sure = now() - asked < 4000;
        button(g, 150, 232, 180, 18, tr(sure ? "reset_sure" : "reset"), sure ? 0x8A2A20 : 0x34261E, () -> {
            if (now() - asked < 4000) {
                asked = 0;
                Account.reset();
            } else asked = now();
        });
    }

    private static String percent(int n, int all) { return (all == 0 ? 0 : Math.round(n * 100f / all)) + "%"; }

    private void settings(GuiGraphics g) {
        panel(g, 100, 28, 280, 216, tr("menu.settings"));
        slider(g, 0, 64, tr("set.music"), Sounds.musicVolume);
        slider(g, 1, 94, tr("set.sound"), Sounds.volume);
        write(g, tr(Sys.WINDOW ? "set.screen" : "set.songs"), 114, 124, TEXT, 1, false);
        if (!Sys.WINDOW) button(g, 220, 119, 146, 18, Sys.songs() > 0 ? tr("set.songs_n", Sys.songs()) : tr("set.songs_none"), 0x34261E, Sys::pickSongs);
        else button(g, 220, 119, 146, 18, tr(Sys.full() ? "set.full" : "set.window"), 0x34261E, Sys::toggle);
        write(g, tr("set.language"), 114, 149, TEXT, 1, false);
        button(g, 220, 144, 146, 18, tr("set.lang"), 0x34261E, () -> {
            Lang.load(Lang.code.equals("ru") ? "en" : "ru");
            Account.settings().putString("lang", Lang.code);
            Account.save();
        });
        level(g, 240, 173);
        if (Sys.WINDOW) write(g, tr("set.keys"), 240, 226, DIM, 1, true);
    }

    private void slider(GuiGraphics g, int n, int y, Component name, float v) {
        write(g, name, 114, y, TEXT, 1, false);
        frame(g, 220, y - 2, 116, 11, 0x120D0C);
        g.fill(222, y, 222 + Math.round(112 * v), y + 7, 0xFFB8862E);
        int x = 222 + Math.round(112 * v);
        g.fill(x - 3, y - 5, x + 3, y + 12, 0xFF7A562C);
        g.fill(x - 2, y - 4, x + 2, y + 11, 0xFFF0C860);
        write(g, Component.literal(Math.round(v * 100) + "%"), 366 - font.width(Math.round(v * 100) + "%"), y, GOLD, 1, false);
    }

    private void slide(int n) {
        float v = (float) Math.max(0, Math.min(1, (mx - 222) / 112));
        v = Math.round(v * 20) / 20f;
        if (n == 0) Sounds.musicVolume = v;
        else Sounds.volume = v;
    }

    private void about(GuiGraphics g) {
        panel(g, 60, 24, 360, 222, tr("menu.about"));
        int y = 56;
        for (String s : tr("about").getString().split("\n")) {
            for (FormattedCharSequence l : font.split(Component.literal(s), 336)) {
                g.drawString(font, l, 72, y, TEXT);
                y += 11;
            }
            y += 5;
        }
    }

    // ---- small things ----

    private void write(GuiGraphics g, Component c, float x, float y, int color, float scale, boolean center) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, c, center ? -font.width(c) / 2 : 0, 0, color);
        g.pose().popPose();
    }

    private void fit(GuiGraphics g, Component c, float x, float y, float w, int color) {
        float s = Math.min(1, w / Math.max(1, font.width(c)));
        write(g, c, x, y + 4 - 4 * s, color, s, true);
    }

    private boolean over(double x, double y, double w, double h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000 | fill);
    }

    private static int light(int c) { return Math.min(255, (c >> 16 & 255) + 34) << 16 | Math.min(255, (c >> 8 & 255) + 34) << 8 | Math.min(255, (c & 255) + 34); }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component c, int color, Runnable act) {
        frame(g, x, y, w, h, over(x, y, w, h) ? light(color) : color);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        fit(g, c, x + w / 2f, y + (h - 8) / 2f, w - 8, 0xFFFFFF);
        buttons.add(new Btn(x, y, w, h, act));
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        mx = canvas.x(x);
        my = canvas.y(y);
        if (button != 0) return false;
        if (page == Page.SETTINGS) for (int i = 0; i < 2; i++) if (over(214, 58 + i * 30, 130, 20)) {
            held = i;
            return true;
        }
        for (Btn b : List.copyOf(buttons)) if (over(b.x, b.y, b.w, b.h)) {
            Game.play(SoundEvents.UI_BUTTON_CLICK, 1, 0.4f);
            b.act.run();
            return true;
        }
        if (azart.Stage.touch) for (Btn b : List.copyOf(buttons)) if (Canvas.near(mx, my, b.x, b.y, b.w, b.h)) {
            Game.play(SoundEvents.UI_BUTTON_CLICK, 1, 0.4f);
            b.act.run();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (held < 0) return false;
        held = -1;
        Account.settings().putFloat("music", Sounds.musicVolume);
        Account.settings().putFloat("sound", Sounds.volume);
        Account.save();
        Game.play(SoundEvents.UI_BUTTON_CLICK, 1, 0.4f);
        return true;
    }

    /** Is there nothing to go back to? */
    public static boolean first() { return page == Page.MAIN; }

    /** Escape goes one page back, but never out of the game. */
    @Override
    public void onClose() {
        boolean inside = false;
        for (String[] l : MORE.values()) inside |= List.of(l).contains(chosen);
        go(page == Page.PLAYERS ? inside ? Page.MORE : Page.GAMES : page == Page.MORE ? Page.GAMES : Page.MAIN);
    }
}

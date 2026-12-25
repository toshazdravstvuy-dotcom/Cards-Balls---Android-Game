package azart.play;

import azart.deck.Style;
import azart.engine.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** One of those who play when no people are there. @param n which of the names is his */
public record Bot(int n, Style style) {
    private static final int NAMES = 6;

    /** 0 weak, 1 usual, 2 strong; from the settings. */
    public static int level() { return Account.settings().contains("bots") ? Math.max(0, Math.min(2, Account.settings().getInt("bots"))) : 1; }

    public static void level(int l) { Account.settings().putInt("bots", Math.floorMod(l, 3)); }

    /** Different ones, each a little bolder or more careful than the others. */
    public static Bot[] some(Random r, int count) {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < NAMES; i++) all.add(i);
        Collections.shuffle(all, r);
        double skill = new double[]{0.35, 0.68, 0.96}[level()], memory = new double[]{0.2, 0.6, 0.98}[level()];
        Bot[] l = new Bot[count];
        for (int i = 0; i < count; i++) l[i] = new Bot(all.get(i), new Style("bot", skill, memory, 0.25 + all.get(i) * 0.12, 18));
        return l;
    }

    /** How well they hold a cue. */
    static double cue() { return new double[]{0.45, 0.65, 0.86}[level()]; }

    public String name() { return Component.translatable("azart.bot." + n).getString(); }
}

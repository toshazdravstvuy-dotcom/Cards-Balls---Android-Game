package azart.client;

import azart.engine.*;


import java.util.ArrayList;
import java.util.List;

/** Rules of the game in three short pages. They open by themselves the first time and later with the question mark. */
final class Help {
    private static final int PAGES = 3, X = 80, Y = 34, W = 320, H = 170;
    private String game = "";
    private int page = -1;

    boolean open() { return page >= 0; }

    /** @param fresh the player sits at this game for the first time */
    void see(String game, boolean fresh) {
        this.game = game;
        if (fresh) page = 0;
        if (game.isEmpty()) page = -1;
    }

    void close() { page = -1; }

    private static boolean over(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

    /** The question mark, 14 by 14. */
    void mark(GuiGraphics g, Font f, int x, int y, double mx, double my) {
        if (game.isEmpty() || open()) return;
        boolean hov = over(mx, my, x, y, 14, 14);
        g.pose().pushPose();
        g.pose().translate(0, 0, 140);
        g.fill(x, y, x + 14, y + 14, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + 13, y + 13, hov ? 0xFF8A6A34 : 0xFF34261E);
        g.drawString(f, "?", x + 5, y + 3, hov ? 0xFFFFFF : 0xF0C860);
        g.pose().popPose();
    }

    void draw(GuiGraphics g, Font f, double mx, double my) {
        if (!open()) return;
        String key = Game.ID + ".help." + game + ".";
        g.pose().pushPose();
        g.pose().translate(0, 0, 320);
        g.fill(0, 0, Canvas.W, Canvas.H, 0xB0000000);
        g.fill(X, Y, X + W, Y + H, 0xFFD6A44A);
        g.fill(X + 1, Y + 1, X + W - 1, Y + H - 1, 0xFF7A562C);
        g.fill(X + 3, Y + 3, X + W - 3, Y + H - 3, 0xFF1E1613);
        g.fill(X + 3, Y + 3, X + W - 3, Y + 22, 0xFF3A2418);
        Component name = Component.translatable("azart.game." + game);
        g.drawString(f, name, X + 12, Y + 9, 0xF0C860);
        Component at = Component.translatable(Game.ID + ".help.page." + page);
        g.drawString(f, at, X + W - 12 - f.width(at), Y + 9, 0xB8A890);
        // Each line of the text is a point of its own.
        List<FormattedCharSequence> l = new ArrayList<>();
        List<Integer> dots = new ArrayList<>();
        for (String s : Component.translatable(key + page).getString().split("\n")) {
            dots.add(l.size());
            l.addAll(f.split(Component.literal(s), W - 36));
        }
        float s = Math.min(1, 112f / Math.max(1, l.size() * 11 + dots.size() * 3));
        g.pose().pushPose();
        g.pose().translate(X + 12, Y + 29, 0);
        g.pose().scale(s, s, 1);
        int y = 0;
        for (int i = 0; i < l.size(); i++) {
            if (dots.contains(i)) {
                y += i == 0 ? 0 : 3;
                g.fill(0, y + 2, 4, y + 6, 0xFFF0C860);
            }
            g.drawString(f, l.get(i), 10, y, 0xF0E0C0);
            y += 11;
        }
        g.pose().popPose();
        for (int i = 0; i < 2; i++) {
            boolean on = i == 1 || page > 0;
            int x = i == 0 ? X + 12 : X + W - 112;
            g.fill(x, Y + H - 25, x + 100, Y + H - 8, 0xFF7A562C);
            g.fill(x + 1, Y + H - 24, x + 99, Y + H - 9, !on ? 0xFF2C2622 : over(mx, my, x, Y + H - 25, 100, 17) ? 0xFF5A9068 : i == 0 ? 0xFF34261E : 0xFF386E46);
            Component c = Component.translatable(Game.ID + ".help." + (i == 0 ? "back" : page == PAGES - 1 ? "done" : "next"));
            g.drawString(f, c, x + 50 - f.width(c) / 2, Y + H - 20, on ? 0xFFFFFF : 0x7A6E64);
        }
        g.pose().popPose();
    }

    /** @return whether the click belonged to the rules */
    boolean click(int markX, int markY, double mx, double my) {
        if (!open()) {
            if (game.isEmpty() || !Canvas.near(mx, my, markX, markY, 14, 14)) return false;
            page = 0;
            return true;
        }
        if (Canvas.near(mx, my, X + 12, Y + H - 25, 100, 17)) page = Math.max(0, page - 1);
        else if (Canvas.near(mx, my, X + W - 112, Y + H - 25, 100, 17)) page = page == PAGES - 1 ? -1 : page + 1;
        else if (!over(mx, my, X, Y, W, H)) page = -1;
        return true;
    }
}

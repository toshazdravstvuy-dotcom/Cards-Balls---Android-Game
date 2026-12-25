package azart.client;

import azart.engine.*;


import java.util.ArrayList;
import java.util.List;

/**
 * The picture of every game: 480 by 270 points that always fill the window. It is counted in real pixels,
 * so the size of the interface in the settings of the game changes nothing.
 */
final class Canvas {
    static final int W = 480, H = 270;
    /** Real pixels in one point. */
    static float pixels = 4;

    /** One point in units of the interface, then the left and the upper edge. */
    float k = 1, ox, oy;

    void fit() {
        pixels = Math.max(0.1f, Math.min(Game.width / (float) W, Game.height / (float) H));
        k = pixels;
        ox = (Game.width - W * pixels) / 2;
        oy = (Game.height - H * pixels) / 2;
    }

    double x(double mouse) { return (mouse - ox) / k; }

    double y(double mouse) { return (mouse - oy) / k; }

    void begin(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(k, k, 1);
    }

    /** A finger is thick: it may miss a small button by a little. */
    static boolean near(double mx, double my, double x, double y, double w, double h) {
        double m = azart.Stage.touch ? 5 : 0;
        return mx >= x - m && mx < x + w + m && my >= y - m && my < y + h + m;
    }

    /** Only this part of the picture is drawn until the end of the clip. */
    void clip(GuiGraphics g, float x0, float y0, float x1, float y1) { g.enableScissor(Math.round(ox + x0 * k), Math.round(oy + y0 * k), Math.round(ox + x1 * k), Math.round(oy + y1 * k)); }

    /** A hint at the cursor, as large as everything else here. */
    static void tip(GuiGraphics g, Font font, List<Component> text, double mx, double my) {
        List<FormattedCharSequence> l = new ArrayList<>();
        for (Component c : text) l.addAll(font.split(c, 200));
        int w = 0, h = l.size() * 10 + 6;
        for (FormattedCharSequence s : l) w = Math.max(w, font.width(s));
        w += 8;
        int x = (int) mx + 9, y = (int) my - 12;
        if (x + w > W - 3) x = (int) mx - w - 5;
        x = Math.max(3, Math.min(W - 3 - w, x));
        y = Math.max(3, Math.min(H - 3 - h, y));
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + w, y + h, 0xFF7A562C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF140E0C);
        for (int i = 0; i < l.size(); i++) g.drawString(font, l.get(i), x + 4, y + 4 + i * 10, 0xF0E0C0);
        g.pose().popPose();
    }
}

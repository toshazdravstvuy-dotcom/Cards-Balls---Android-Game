package azart.engine;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The letters: points on a grid, seven high, each as wide as it needs. */
public final class Font {
    private static final int CELL_W = 8, CELL_H = 12, ROW = 20;
    private final int[] at = new int[0x2700], wide = new int[0x2700];
    private int rows = 1;

    public Font() {
        Arrays.fill(at, -1);
        for (String l : new String(Files.read("font.txt"), StandardCharsets.UTF_8).split("\n")) {
            String[] p = l.trim().split(" ");
            int c = Integer.parseInt(p[0]);
            if (c >= at.length) continue;
            at[c] = Integer.parseInt(p[1]);
            wide[c] = Integer.parseInt(p[2]);
        }
        rows = 9;
    }

    private int step(char c) { return c < at.length && at[c] >= 0 ? wide[c] + 1 : 4; }

    public int width(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += step(s.charAt(i));
        return w;
    }

    public int width(Component c) { return width(c.text()); }

    public int width(FormattedCharSequence c) { return width(c.text()); }

    /** Cuts between words, a word that is too long inside. */
    public List<FormattedCharSequence> split(Component c, int most) {
        List<FormattedCharSequence> out = new ArrayList<>();
        for (String par : c.text().split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : par.split(" ")) {
                if (line.length() > 0 && width(line + " " + word) > most) {
                    out.add(new FormattedCharSequence(line.toString()));
                    line.setLength(0);
                }
                if (line.length() > 0) line.append(' ');
                line.append(word);
                while (width(line.toString()) > most && line.length() > 1) {
                    int n = line.length() - 1;
                    while (n > 1 && width(line.substring(0, n)) > most) n--;
                    out.add(new FormattedCharSequence(line.substring(0, n)));
                    line.delete(0, n);
                }
            }
            out.add(new FormattedCharSequence(line.toString()));
        }
        return out;
    }

    /** @param color with its alpha */
    void draw(PoseStack p, String s, float x, float y, float z, int color) {
        Batch.use("font.png");
        float a = (color >>> 24) / 255f, r = (color >> 16 & 255) / 255f * a, g = (color >> 8 & 255) / 255f * a, b = (color & 255) / 255f * a;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < at.length && at[c] >= 0) {
                int w = wide[c];
                float u0 = (at[c] % ROW * CELL_W + 0.5f) / (ROW * CELL_W), u1 = (at[c] % ROW * CELL_W + w + 1.5f) / (ROW * CELL_W);
                float v0 = (at[c] / ROW) / (float) rows, v1 = (at[c] / ROW + 1) / (float) rows, x0 = x - 0.5f, x1 = x + w + 0.5f, y0 = y - 2, y1 = y + CELL_H - 2;
                Batch.corner(p.x(x0, y0, z), p.y(x0, y0, z), p.z(x0, y0, z), u0, v0, r, g, b, a);
                Batch.corner(p.x(x1, y0, z), p.y(x1, y0, z), p.z(x1, y0, z), u1, v0, r, g, b, a);
                Batch.corner(p.x(x1, y1, z), p.y(x1, y1, z), p.z(x1, y1, z), u1, v1, r, g, b, a);
                Batch.corner(p.x(x0, y1, z), p.y(x0, y1, z), p.z(x0, y1, z), u0, v1, r, g, b, a);
            }
            x += step(c);
        }
    }
}

package azart.game;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** European roulette with one zero. A bet is a word: numbers through commas ("17", "17,20"), or red, black, odd, even, low, high, d1..d3, c1..c3. */
public final class Roulette {
    public static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};
    private static final long RED = 1L << 1 | 1L << 3 | 1L << 5 | 1L << 7 | 1L << 9 | 1L << 12 | 1L << 14 | 1L << 16 | 1L << 18 | 1L << 19 | 1L << 21 | 1L << 23 | 1L << 25 | 1L << 27 | 1L << 30 | 1L << 32 | 1L << 34 | 1L << 36;
    // The field in the picture of 1280 by 720.
    private static final double X = 209, Y = 251, CW = 71.6, CH = 72;

    public static boolean red(int n) { return (RED >> n & 1) != 0; }

    /** Numbers of a bet, empty when there is no such bet. */
    public static List<Integer> numbers(String bet) {
        List<Integer> out = new ArrayList<>();
        switch (bet) {
            case "red", "black", "odd", "even", "low", "high", "d1", "d2", "d3", "c1", "c2", "c3" -> {
                for (int n = 1; n <= 36; n++) if (switch (bet) {
                    case "red" -> red(n);
                    case "black" -> !red(n);
                    case "odd" -> n % 2 == 1;
                    case "even" -> n % 2 == 0;
                    case "low" -> n <= 18;
                    case "high" -> n > 18;
                    default -> bet.charAt(0) == 'd' ? (n - 1) / 12 == bet.charAt(1) - '1' : (n - 1) % 3 == bet.charAt(1) - '1';
                }) out.add(n);
            }
            default -> {
                for (String s : bet.split(",")) {
                    if (!s.matches("\\d{1,2}")) return List.of();
                    int n = Integer.parseInt(s);
                    if (n > 36 || out.contains(n)) return List.of();
                    out.add(n);
                }
                Collections.sort(out);
                if (!neighbours(out)) return List.of();
            }
        }
        return out;
    }

    /** Whether one chip can cover exactly these numbers. */
    private static boolean neighbours(List<Integer> n) {
        if (n.isEmpty()) return false;
        if (n.size() == 1) return true;
        if (n.get(0) == 0) return n.equals(List.of(0, 1)) || n.equals(List.of(0, 2)) || n.equals(List.of(0, 3)) || n.equals(List.of(0, 1, 2)) || n.equals(List.of(0, 2, 3)) || n.equals(List.of(0, 1, 2, 3));
        int a = n.get(0);
        boolean first = (a - 1) % 3 == 0;
        return switch (n.size()) {
            case 2 -> n.get(1) == a + 3 || n.get(1) == a + 1 && a % 3 != 0;
            case 3 -> first && n.get(1) == a + 1 && n.get(2) == a + 2;
            case 4 -> a % 3 != 0 && n.get(1) == a + 1 && n.get(2) == a + 3 && n.get(3) == a + 4;
            case 6 -> first && n.get(5) == a + 5;
            default -> false;
        };
    }

    /** What is paid for one chip besides the chip itself. */
    public static int odds(String bet) {
        int n = numbers(bet).size();
        return n == 0 ? 0 : 36 / n - 1;
    }

    private static int cell(int column, int row) { return column * 3 + 3 - row; }

    /** The bet under a point of the picture, null when there is none. */
    public static String at(double x, double y) {
        if (x >= 138 && x < X - 10 && y >= Y && y < Y + CH * 3) return "0";
        double u = (x - X) / CW, v = (y - Y) / CH;
        if (v >= 0 && v < 3 && u >= 12 && u < 13) return "c" + (3 - (int) v);
        if (y >= 467 + 10 && y < 532 && u >= 0 && u < 12) return "d" + (1 + (int) (u / 4));
        if (y >= 532 && y < 598 && u >= 0 && u < 12) return List.of("low", "even", "red", "black", "odd", "high").get((int) (u / 2));
        if (u < -0.15 || u >= 12 || v < 0 || y >= 467 + 10) return null;
        int c = Math.max(0, (int) u), r = Math.min(2, (int) v);
        double fu = u - c, fv = v - r;
        List<Integer> columns = new ArrayList<>(), rows = new ArrayList<>();
        boolean zero = c == 0 && fu < 0.2, street = r == 2 && fv > 0.8;
        if (fu < 0.2 && c > 0) columns.add(c - 1);
        columns.add(c);
        if (fu > 0.8 && c < 11) columns.add(c + 1);
        if (street) rows.addAll(List.of(0, 1, 2));
        else {
            if (fv < 0.2 && r > 0) rows.add(r - 1);
            rows.add(r);
            if (fv > 0.8 && r < 2) rows.add(r + 1);
        }
        List<Integer> n = new ArrayList<>();
        if (zero) n.add(0);
        for (int i : columns) for (int j : rows) n.add(cell(i, j));
        Collections.sort(n);
        return name(n);
    }

    private static String name(List<Integer> n) {
        StringBuilder b = new StringBuilder();
        for (int i : n) b.append(b.length() == 0 ? "" : ",").append(i);
        return b.toString();
    }

    /** Where the chip of a bet lies in the picture. */
    public static double[] place(String bet) {
        switch (bet.charAt(0)) {
            case 'c' -> { return new double[]{X + 12.5 * CW, Y + (3 - (bet.charAt(1) - '0') + 0.5) * CH}; }
            case 'd' -> { return new double[]{X + (4 * (bet.charAt(1) - '1') + 2) * CW, 500}; }
            default -> {}
        }
        int outside = List.of("low", "even", "red", "black", "odd", "high").indexOf(bet);
        if (outside >= 0) return new double[]{X + (outside * 2 + 1) * CW, 566};
        List<Integer> n = numbers(bet);
        if (n.isEmpty()) return new double[]{0, 0};
        double x = 0, y = 0;
        int k = 0;
        for (int i : n) if (i > 0) {
            x += X + ((i - 1) / 3 + 0.5) * CW;
            y += Y + (2 - (i - 1) % 3 + 0.5) * CH;
            k++;
        }
        if (k == 0) return new double[]{178, 359};
        x /= k;
        y /= k;
        if (n.get(0) == 0) return new double[]{X, n.size() == 4 ? 467 : y};
        return new double[]{x, n.size() == 3 || n.size() == 6 ? 467 : y};
    }

    private Roulette() {}
}

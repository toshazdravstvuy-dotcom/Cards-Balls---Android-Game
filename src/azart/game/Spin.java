package azart.game;

/** Movement of the wheel and the ball. The window and the wheel in the world use the same one. Angles are degrees clockwise from the top. */
public final class Spin {
    /** Milliseconds from the push to the moment the ball lies still. */
    public static final long TIME = 6600;
    private static final double LAND = 0.84;
    /** Where the ball lies: the small pockets under the numbers. */
    private static final double REST = 0.478;

    /** @param t 0 at the push, 1 at the end and later */
    public static double rotor(double t) {
        t = clamp(t);
        return 620 * (1 - (1 - t) * (1 - t));
    }

    public static double pocket(int number) {
        for (int i = 0; i < Roulette.WHEEL.length; i++) if (Roulette.WHEEL[i] == number) return i * 360.0 / Roulette.WHEEL.length;
        return 0;
    }

    /** The ball runs against the wheel, slows down and falls into its pocket. */
    public static double ball(double t, int number) {
        t = clamp(t);
        double left = 1 - Math.min(1, t / LAND);
        return rotor(t) + pocket(number) - 360 * 7 * left * left * left;
    }

    /** Distance of the ball from the middle in parts of the radius: from the outer track down to the pockets with two jumps. */
    public static double track(double t) {
        t = clamp(t);
        double fall = Math.min(1, Math.max(0, (t - 0.55) / (LAND - 0.55)));
        double r = REST + (0.78 - REST) * (1 - fall * fall);
        if (t > LAND) {
            double k = (t - LAND) / (1 - LAND);
            r += 0.09 * Math.abs(Math.sin(k * Math.PI * 2)) * (1 - k) * (1 - k);
        }
        return r;
    }

    private static double clamp(double t) { return Math.max(0, Math.min(1, t)); }

    private Spin() {}
}

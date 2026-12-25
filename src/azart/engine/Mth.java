package azart.engine;

public final class Mth {
    public static float lerp(float q, float a, float b) { return a + q * (b - a); }

    public static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }

    public static int clamp(int v, int a, int b) { return Math.max(a, Math.min(b, v)); }

    public static float clamp(float v, float a, float b) { return Math.max(a, Math.min(b, v)); }

    public static float sin(float a) { return (float) Math.sin(a); }

    public static float cos(float a) { return (float) Math.cos(a); }

    private Mth() {}
}

package azart.engine;

import java.util.ArrayDeque;
import java.util.Deque;

/** Three rows of four numbers, one upon another. */
public final class PoseStack {
    private float[] m = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0};
    private final Deque<float[]> all = new ArrayDeque<>();

    public void pushPose() { all.push(m.clone()); }

    public void popPose() { m = all.pop(); }

    public void translate(double x, double y, double z) { for (int r = 0; r < 12; r += 4) m[r + 3] += (float) (m[r] * x + m[r + 1] * y + m[r + 2] * z); }

    public void scale(float x, float y, float z) {
        for (int r = 0; r < 12; r += 4) {
            m[r] *= x;
            m[r + 1] *= y;
            m[r + 2] *= z;
        }
    }

    public void mulPose(Axis.Turn t) {
        float c = (float) Math.cos(t.angle()), s = (float) Math.sin(t.angle());
        int a = t.axis() == Axis.XP ? 1 : 0, b = t.axis() == Axis.ZP ? 1 : 2;
        if (t.axis() == Axis.YP) s = -s;
        for (int r = 0; r < 12; r += 4) {
            float p = m[r + a], q = m[r + b];
            m[r + a] = p * c + q * s;
            m[r + b] = q * c - p * s;
        }
    }

    public float x(double x, double y, double z) { return (float) (m[0] * x + m[1] * y + m[2] * z + m[3]); }

    public float y(double x, double y, double z) { return (float) (m[4] * x + m[5] * y + m[6] * z + m[7]); }

    public float z(double x, double y, double z) { return (float) (m[8] * x + m[9] * y + m[10] * z + m[11]); }

    /** A direction, not a place. @return its length is kept only without scaling */
    public float[] turn(double x, double y, double z) { return new float[]{(float) (m[0] * x + m[1] * y + m[2] * z), (float) (m[4] * x + m[5] * y + m[6] * z), (float) (m[8] * x + m[9] * y + m[10] * z)}; }
}

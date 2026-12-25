package azart.engine;

/** A turn around one of the axes. */
public enum Axis {
    XP, YP, ZP;

    public record Turn(Axis axis, float angle) {}

    public Turn rotation(float a) { return new Turn(this, a); }

    public Turn rotationDegrees(float a) { return new Turn(this, (float) Math.toRadians(a)); }
}

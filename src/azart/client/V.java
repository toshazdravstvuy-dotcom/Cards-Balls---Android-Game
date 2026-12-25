package azart.client;


/** A point or a direction: x to the right of the one who shows the trick, y up, z ahead of him. */
record V(double x, double y, double z) {
    static final V ZERO = new V(0, 0, 0);

    V add(V o) { return new V(x + o.x, y + o.y, z + o.z); }

    V add(double a, double b, double c) { return new V(x + a, y + b, z + c); }

    V sub(V o) { return new V(x - o.x, y - o.y, z - o.z); }

    V mul(double k) { return new V(x * k, y * k, z * k); }

    double dot(V o) { return x * o.x + y * o.y + z * o.z; }

    V cross(V o) { return new V(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }

    double length() { return Math.sqrt(dot(this)); }

    V norm() {
        double l = length();
        return l < 1e-9 ? new V(0, 1, 0) : mul(1 / l);
    }

    V to(V o, double q) { return new V(x + (o.x - x) * q, y + (o.y - y) * q, z + (o.z - z) * q); }

    /** Turned around an axis of length one. */
    V turn(V axis, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return mul(c).add(axis.cross(this).mul(s)).add(axis.mul(axis.dot(this) * (1 - c)));
    }
}

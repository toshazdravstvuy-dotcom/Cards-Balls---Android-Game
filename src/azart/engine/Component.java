package azart.engine;

/** A piece of text: plain, or a key of the language file with something put into it. It is resolved at once. */
public record Component(String text) {
    public static Component literal(String s) { return new Component(s); }

    public static Component empty() { return new Component(""); }

    /** Knows %s, %1$s and %%. */
    public static Component translatable(String key, Object... args) {
        String s = Lang.get(key);
        StringBuilder o = new StringBuilder();
        int next = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '%' || i + 1 >= s.length()) {
                o.append(c);
                continue;
            }
            char d = s.charAt(i + 1);
            if (d == '%') {
                o.append('%');
                i++;
            } else if (d == 's' || d == 'd') {
                if (next < args.length) o.append(args[next]);
                next++;
                i++;
            } else if (Character.isDigit(d) && i + 3 < s.length() && s.charAt(i + 2) == '$') {
                int n = d - '1';
                if (n >= 0 && n < args.length) o.append(args[n]);
                i += 3;
            } else o.append(c);
        }
        return new Component(o.toString());
    }

    public String getString() { return text; }

    @Override
    public String toString() { return text; }

    /** The windows get their texts ready made. */
    public static final class Serializer {
        public static String toJson(Component c) { return c.text; }

        public static Component fromJson(String s) { return new Component(s); }
    }
}

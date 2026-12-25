package azart.engine;

import java.util.LinkedHashMap;
import java.util.Map;

/** Named values: the picture of a table for its window, and what is kept between two evenings. */
public final class CompoundTag implements Tag {
    private final Map<String, Object> m = new LinkedHashMap<>();

    public boolean isEmpty() { return m.isEmpty(); }

    public boolean contains(String k) { return m.containsKey(k); }

    public void remove(String k) { m.remove(k); }

    private Number n(String k) { return m.get(k) instanceof Number i ? i : 0; }

    public int getInt(String k) { return n(k).intValue(); }

    public long getLong(String k) { return n(k).longValue(); }

    public float getFloat(String k) { return n(k).floatValue(); }

    public boolean getBoolean(String k) { return n(k).intValue() != 0; }

    public String getString(String k) { return m.get(k) instanceof String s ? s : ""; }

    public int[] getIntArray(String k) { return m.get(k) instanceof int[] a ? a : new int[0]; }

    public CompoundTag getCompound(String k) { return m.get(k) instanceof CompoundTag t ? t : new CompoundTag(); }

    public ListTag getList(String k, int type) { return m.get(k) instanceof ListTag l ? l : new ListTag(); }

    public void putInt(String k, int v) { m.put(k, v); }

    public void putLong(String k, long v) { m.put(k, v); }

    public void putFloat(String k, float v) { m.put(k, v); }

    public void putBoolean(String k, boolean v) { m.put(k, v ? 1 : 0); }

    public void putString(String k, String v) { m.put(k, v); }

    public void putIntArray(String k, int[] v) { m.put(k, v); }

    public void put(String k, Tag v) { m.put(k, v); }

    // ---- the file: one line for a value, a path of names before it ----

    private void write(StringBuilder o, String path) {
        for (Map.Entry<String, Object> e : m.entrySet()) {
            String p = path + e.getKey();
            Object v = e.getValue();
            if (v instanceof CompoundTag t) t.write(o, p + "/");
            else if (v instanceof Float f) o.append(p).append("=f").append(f).append('\n');
            else if (v instanceof Number n) o.append(p).append("=n").append(n).append('\n');
            else if (v instanceof String s) o.append(p).append("=s").append(s.replace("\n", " ")).append('\n');
        }
    }

    public String text() {
        StringBuilder o = new StringBuilder();
        write(o, "");
        return o.toString();
    }

    /** Lines that cannot be read are left out: a spoiled file must not stop the game. */
    public static CompoundTag read(String text) {
        CompoundTag all = new CompoundTag();
        for (String l : text.split("\n")) {
            int i = l.indexOf('=');
            if (i < 1 || i + 1 >= l.length()) continue;
            String[] path = l.substring(0, i).split("/");
            String v = l.substring(i + 2).trim();
            CompoundTag t = all;
            for (int j = 0; j < path.length - 1; j++) {
                if (!t.contains(path[j])) t.put(path[j], new CompoundTag());
                t = t.getCompound(path[j]);
            }
            String k = path[path.length - 1];
            try {
                switch (l.charAt(i + 1)) {
                    case 'f' -> t.putFloat(k, Float.parseFloat(v));
                    case 'n' -> t.putLong(k, Long.parseLong(v));
                    case 's' -> t.putString(k, v);
                    default -> {}
                }
            } catch (NumberFormatException e) {
                // Left out.
            }
        }
        return all;
    }
}

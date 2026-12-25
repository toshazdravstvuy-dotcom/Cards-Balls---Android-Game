package azart.engine;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Lines of the game in the chosen language. */
public final class Lang {
    private static Map<String, String> now = new HashMap<>();
    public static String code = "ru";

    public static void load(String language) {
        code = language;
        Map<String, String> m = new HashMap<>();
        for (String l : new String(Files.read("lang/" + language + ".txt"), StandardCharsets.UTF_8).split("\n")) {
            int i = l.indexOf('=');
            if (i > 0) m.put(l.substring(0, i), l.substring(i + 1).replace("\\n", "\n"));
        }
        // On a phone some lines speak of a finger.
        if (azart.Stage.touch) for (String k : m.keySet().toArray(new String[0])) if (k.startsWith("touch.")) m.put(k.substring(6), m.get(k));
        now = m;
    }

    public static boolean has(String key) { return now.containsKey(key); }

    public static String get(String key) { 
        String s = now.get(key);
        if (s == null && System.getProperty("azart.test") != null) System.out.println("NO TEXT " + key);
        return s == null ? key : s;
    }

    private Lang() {}
}

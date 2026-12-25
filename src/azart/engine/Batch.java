package azart.engine;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/** Everything on the screen is made of quads. Those with the same picture go to the card together. Colors are multiplied by their alpha. */
public final class Batch {
    private static final int MOST = 8192;
    private static final FloatBuffer PLACE = ByteBuffer.allocateDirect(MOST * 4 * 20).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private static final ByteBuffer COLOR = ByteBuffer.allocateDirect(MOST * 16).order(ByteOrder.nativeOrder());
    private static final Map<String, Integer> PICTURES = new HashMap<>();
    /** Pictures that are pixels on purpose stay sharp, all the others are smooth. */
    private static final java.util.Set<String> SMOOTH = java.util.Set.of("font.png", "gui/cards.png", "gui/cards_half.png", "gui/cards_quarter.png", "gui/pool_balls.png", "gui/pool_cues.png", "gui/table_baccarat.png", "gui/table_blackjack.png",
            "gui/table_chests.png", "gui/table_poker.png", "gui/table_pool.png", "gui/table_roulette.png", "gui/wheel.png", "gui/wheel_base.png", "gui/reel.png", "gui/lever.png", "gui/menu.png", "gui/table_slots.png", "gui/table_eralash.png", "entity/cards.png");
    private static int count, bound = -1;

    public static void begin() {
        Gl.begin();
        bound = -1;
    }

    /** The card has lost all pictures: they are read again. */
    public static void forget() {
        PICTURES.clear();
        bound = -1;
        ((Buffer) PLACE).clear();
        ((Buffer) COLOR).clear();
        count = 0;
    }

    /** @return the number of the picture, read when it is asked for the first time */
    public static int picture(String path) {
        Integer old = PICTURES.get(path);
        if (old != null) return old;
        flush();
        int id = Gl.texture(path, SMOOTH.contains(path) || path.startsWith("btn/") || path.startsWith("gui/table_"), path.startsWith("hall/"));
        bound = id;
        PICTURES.put(path, id);
        return id;
    }

    public static void use(String path) {
        int id = picture(path);
        if (id == bound) return;
        flush();
        bound = id;
        Gl.bind(id);
    }

    /** One corner; four of them are a quad. Red, green and blue are already multiplied by the alpha. */
    public static void corner(float x, float y, float z, float u, float v, float r, float g, float b, float a) {
        PLACE.put(x).put(y).put(z).put(u).put(v);
        COLOR.put(b(r)).put(b(g)).put(b(b)).put(b(a));
        if (++count == MOST * 4) flush();
    }

    private static byte b(float v) { return (byte) (v <= 0 ? 0 : v >= 1 ? 255 : (int) (v * 255 + 0.5f)); }

    public static void flush() {
        if (count == 0) return;
        ((Buffer) PLACE).flip();
        ((Buffer) COLOR).flip();
        Gl.quads(PLACE, COLOR, count);
        ((Buffer) PLACE).clear();
        ((Buffer) COLOR).clear();
        count = 0;
    }

    private Batch() {}
}

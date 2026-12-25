package azart.play;

import azart.engine.*;


import java.util.ArrayList;
import java.util.List;

/** Everything one player sees on a table. Places are points of the picture of 1280 by 720. */
final class View {
    static final int GOLD = 0xF0C860, TEXT = 0xE8DCC4, DIM = 0xB8A890, GREEN = 0x70E0A0, RED = 0xF07060;
    final CompoundTag t = new CompoundTag();
    private final List<Integer> cards = new ArrayList<>(), chips = new ArrayList<>(), pick = new ArrayList<>();
    private final ListTag labels = new ListTag(), buttons = new ListTag(), people = new ListTag();

    /** @param open whether this player may see the face; the number of a closed card is not sent at all */
    void card(Held c, boolean open, double x, double y, double angle, int height) {
        cards.addAll(List.of(c.id, open ? c.card : -1, (int) x, (int) y, (int) angle, height));
    }

    /** This card may be marked for the exchange. */
    void pick(Held c) { pick.add(c.id); }

    void chips(int n, double x, double y) { if (n > 0) chips.addAll(List.of(n, (int) x, (int) y)); }

    void label(Component c, double x, double y, int color, boolean big) {
        CompoundTag l = new CompoundTag();
        l.putString("s", Component.Serializer.toJson(c));
        l.putInt("x", (int) x);
        l.putInt("y", (int) y);
        l.putInt("c", color);
        l.putBoolean("b", big);
        labels.add(l);
    }

    /** @param color 0 green, 1 red, 2 gold */
    void button(int act, String key, int color, boolean on, Object... args) {
        CompoundTag b = new CompoundTag();
        b.putInt("a", act);
        b.putString("s", Component.Serializer.toJson(Component.translatable("button.dark_oak_casino." + key, args)));
        b.putInt("c", color);
        b.putBoolean("on", on);
        buttons.add(b);
    }

    void person(Component name, String state) {
        CompoundTag b = new CompoundTag();
        b.putString("n", Component.Serializer.toJson(name));
        b.putString("s", state);
        people.add(b);
    }

    void note(Component c, int color) {
        t.putString("note", Component.Serializer.toJson(c));
        t.putInt("note_color", color);
    }

    CompoundTag done() {
        t.putIntArray("cards", cards.stream().mapToInt(i -> i).toArray());
        t.putIntArray("chips", chips.stream().mapToInt(i -> i).toArray());
        t.putIntArray("pick", pick.stream().mapToInt(i -> i).toArray());
        t.put("labels", labels);
        t.put("buttons", buttons);
        t.put("people", people);
        return t;
    }
}

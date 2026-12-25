package azart.play;

import azart.engine.*;

import azart.game.Hands;
import azart.game.Tables;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Two hands for all bets. Cards come face down and are turned one after another. */
final class BaccaratRoom extends Room {
    private final List<Held> player = new ArrayList<>(), banker = new ArrayList<>();
    private List<Integer> deck = List.of();
    private boolean over;

    BaccaratRoom() { super(Kind.BACCARAT); }

    @Override
    boolean field(String key) { return Tables.BACCARAT.contains(key); }

    private static List<Integer> faces(List<Held> hand) {
        List<Integer> out = new ArrayList<>();
        for (Held h : hand) out.add(h.card);
        return out;
    }

    private void deal(List<Held> to) {
        to.add(new Held(Hands.draw(deck)));
        sound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.3f);
    }

    private void turn(List<Held> hand, int i) {
        hand.get(i).open = true;
        sound(SoundEvents.BOOK_PAGE_TURN, 1, 0.9f);
    }

    @Override
    void start() {
        deck = Hands.deck(8, r);
        over = false;
        for (int i = 0; i < 2; i++) {
            step(i == 0 ? 4 : 9, () -> deal(player));
            step(9, () -> deal(banker));
        }
        step(16, () -> turn(player, 0));
        step(9, () -> turn(player, 1));
        step(14, () -> turn(banker, 0));
        step(9, () -> {
            turn(banker, 1);
            third();
        });
    }

    private void third() {
        List<Integer> p = faces(player), b = faces(banker);
        if (Tables.playerDraws(p, b)) {
            step(18, () -> deal(player));
            step(14, () -> {
                turn(player, 2);
                bankers();
            });
        } else bankers();
    }

    private void bankers() {
        List<Integer> p = faces(player), b = faces(banker);
        if (Tables.bankerDraws(p, b)) {
            step(18, () -> deal(banker));
            step(14, () -> turn(banker, 2));
        }
        step(22, this::finish);
        step(100, this::open);
    }

    private void finish() {
        over = true;
        List<Integer> p = faces(player), b = faces(banker);
        for (Guest g : guests) {
            if (!g.playing) continue;
            int paid = 0;
            for (Map.Entry<String, Integer> e : g.bets.entrySet()) paid += Tables.baccarat(e.getKey(), e.getValue(), p, b);
            if (g.bets.containsKey("tie") && Tables.baccarat(p) == Tables.baccarat(b)) award(g, "tie");
            pay(g, g.staked(), paid);
        }
    }

    @Override
    void open() {
        super.open();
        over = false;
        player.clear();
        banker.clear();
    }

    private static int shown(List<Held> hand) {
        List<Integer> open = new ArrayList<>();
        for (Held h : hand) if (h.open) open.add(h.card);
        return open.isEmpty() ? -1 : Tables.baccarat(open);
    }

    @Override
    void see(Guest g, View v) {
        for (int i = 0; i < player.size(); i++) v.card(player.get(i), player.get(i).open, i == 2 ? 292 : 350 + i * 84, i == 2 ? 200 : 178, i == 2 ? -90 : 0, 118);
        for (int i = 0; i < banker.size(); i++) v.card(banker.get(i), banker.get(i).open, i == 2 ? 988 : 846 + i * 84, i == 2 ? 200 : 178, i == 2 ? 90 : 0, 118);
        int p = shown(player), b = shown(banker);
        v.label(p < 0 ? text("bac_player") : text("bac_player_n", p), 392, 92, View.GREEN, true);
        v.label(b < 0 ? text("bac_banker") : text("bac_banker_n", b), 888, 92, View.RED, true);
        if (over) v.label(text(p > b ? "bac_player_won" : b > p ? "bac_banker_won" : "bac_tie_won"), 640, 293, View.GOLD, true);
        for (Map.Entry<String, Integer> e : g.bets.entrySet()) {
            double[] at = Tables.baccaratPlace(e.getKey());
            boolean pair = e.getKey().endsWith("pair");
            v.chips(e.getValue(), at[0] + (pair ? 0 : 130), at[1] - (pair ? 44 : 0));
        }
        for (String s : Tables.BACCARAT) {
            double[] at = Tables.baccaratPlace(s);
            v.label(text("bet_" + s), at[0], at[1], View.GOLD, !s.endsWith("pair"));
        }
        if (betting) betButtons(g, v, "deal");
    }
}

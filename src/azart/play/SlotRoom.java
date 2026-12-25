package azart.play;

import azart.engine.*;

import azart.game.Slots;

/** A slot machine: one player, one lever, no dealer. */
final class SlotRoom extends Room {
    static final int WISH = 70;
    private final int[] stops = {3, 11, 20}, before = {3, 11, 20};
    private int spins, free, stake = ONE;
    private boolean turning, gift;
    /** What the player hopes for: this is the whole bet. */
    private int wish = Slots.SEVEN;
    /** What the last spin has paid, in bets, see {@link Slots#pay}. */
    private int paid;

    SlotRoom() { super(Kind.SLOTS); }

    @Override
    int seats() { return 1; }

    @Override
    boolean needsDealer() { return false; }

    @Override
    boolean field(String key) { return false; }

    @Override
    boolean enough(Guest g, int n) {
        if (free == 0) g.bets.put("spin", ONE);
        return true;
    }

    @Override
    boolean stands(Guest g) { return free > 0 || g.staked() > 0; }

    @Override
    void start() {
        gift = free > 0;
        if (gift) free--;
        int[] to = Slots.spin(r);
        for (int i = 0; i < 3; i++) {
            before[i] = stops[i];
            stops[i] = to[i];
        }
        spins++;
        turning = true;
        sound(SoundEvents.LEVER_CLICK, 0.8f, 0.7f);
        step(Slots.TICKS, this::land);
        step(12, this::open);
    }

    @Override
    void press(Guest g, int button, int n) { if (button == WISH && !turning) wish = (wish + 1) % Slots.KINDS; }

    private int line(int i) { return Slots.at(i, stops[i]); }

    private void land() {
        if (!turning) return;
        turning = false;
        paid = Slots.pay(line(0), line(1), line(2));
        for (Guest g : guests) finish(g);
    }

    private void finish(Guest g) {
        int back;
        if (paid == Slots.JACKPOT) {
            back = stake * 1000;
            award(g, "jackpot");
            sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 2, 1);
        } else if (paid == Slots.FREE) {
            free += Slots.SPINS;
            back = gift ? 0 : stake;
            sound(SoundEvents.TNT_PRIMED, 1, 1.2f);
        } else {
            back = stake * paid;
            if (paid > 1) sound(SoundEvents.NOTE_BLOCK_BELL, 1, paid >= 20 ? 1.6f : 1.2f);
        }
        if (Slots.kind(paid) == wish) sound(SoundEvents.PLAYER_LEVELUP, 1, 1.1f);
        pay(g, g.staked(), back);
    }

    /** After the dynamite the machine turns by itself. */
    @Override
    void open() {
        super.open();
        if (free > 0) step(18, () -> {
            if (guests.isEmpty() || !betting) return;
            guests.get(0).ready = true;
            begin();
        });
    }

    /** Who goes away while the reels turn gets what they show. */
    @Override
    void gaveUp(Guest g) {
        if (turning) {
            turning = false;
            paid = Slots.pay(line(0), line(1), line(2));
            finish(g);
        }
    }

    @Override
    void see(Guest g, View v) {
        v.t.putInt("spins", spins);
        v.t.putIntArray("stops", stops.clone());
        v.t.putIntArray("before", before.clone());
        v.t.putBoolean("turning", turning);
        v.t.putInt("gifts", free);
        v.t.putInt("wish", wish);
        v.t.putInt("paid", turning || spins == 0 ? 0 : paid);
        if (betting) v.button(MAIN, free > 0 ? "free_spin" : "pull", free > 0 ? 2 : 0, true);
        if (turning || spins == 0) return;
        if (Slots.kind(paid) == wish) v.note(text("wish"), View.GREEN);
        else if (paid == Slots.FREE) v.note(text("free"), View.GOLD);
        else if (paid == Slots.JACKPOT) v.note(text("jackpot"), View.GOLD);
    }
}

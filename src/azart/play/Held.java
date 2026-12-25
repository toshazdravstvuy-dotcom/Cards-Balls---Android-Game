package azart.play;


/** A card on the table. The number of its own lets the window follow it from place to place without knowing its face. */
final class Held {
    private static int last;
    final int id = ++last, card;
    /** Turned face up for everybody. */
    boolean open;

    Held(int card) { this.card = card; }

    Held(int card, boolean open) {
        this.card = card;
        this.open = open;
    }
}

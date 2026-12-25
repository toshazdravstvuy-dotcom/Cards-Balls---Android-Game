package azart.play;

/** The tables. */
public enum Kind {
    ROULETTE("roulette_table"), POKER("poker_table"), BLACKJACK("blackjack_table"), BACCARAT("baccarat_table"), SLOTS("slot_machine"), POOL("billiard_table");

    public final String block;

    Kind(String block) { this.block = block; }

    public String id() { return name().toLowerCase(java.util.Locale.ROOT); }

    /** A gaming table with a dealer. */
    public boolean table() { return ordinal() < 4; }
}

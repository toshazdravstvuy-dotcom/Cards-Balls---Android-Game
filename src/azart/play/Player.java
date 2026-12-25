package azart.play;

import azart.engine.Component;

/** Who sits at a table: the one at the computer, or a bot. */
record Player(Bot bot) {
    static final Player ME = new Player(null);

    static Player bot(Bot b) { return new Player(b); }

    Component getDisplayName() { return bot == null ? Component.translatable("azart.you") : Component.literal(bot.name()); }
}

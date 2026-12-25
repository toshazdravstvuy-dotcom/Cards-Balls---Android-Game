package azart.deck;

/**
 * How somebody plays.
 *
 * @param skill  0 to 1, how often the best move is found
 * @param memory 0 to 1, how much of the seen cards is remembered
 * @param bold   0 to 1, love of risk
 * @param slow   ticks of thought
 */
public record Style(String id, double skill, double memory, double bold, int slow) {}

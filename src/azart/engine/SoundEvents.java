package azart.engine;

/** Sounds of the tables. All of them were made for this game. */
public final class SoundEvents {
    public static final SoundEvent BOOK_PAGE_TURN = new SoundEvent("card"), CHAIN_PLACE = new SoundEvent("chips"), UI_BUTTON_CLICK = new SoundEvent("click"), PLAYER_LEVELUP = new SoundEvent("win"), NOTE_BLOCK_HAT = new SoundEvent("hat"),
            NOTE_BLOCK_BELL = new SoundEvent("bell"), NOTE_BLOCK_BASS = new SoundEvent("bass"), UI_TOAST_CHALLENGE_COMPLETE = new SoundEvent("jackpot"), UI_CARTOGRAPHY_TABLE_TAKE_RESULT = new SoundEvent("wheel"), LEVER_CLICK = new SoundEvent("lever"),
            TNT_PRIMED = new SoundEvent("fuse"), WOOD_PLACE = new SoundEvent("wood"), GLASS_PLACE = new SoundEvent("glass"), GENERIC_DRINK = new SoundEvent("drink"), WOOL_HIT = new SoundEvent("cloth"), GENERIC_SMALL_FALL = new SoundEvent("thud"),
            AMETHYST_BLOCK_CHIME = new SoundEvent("chime");

    private SoundEvents() {}
}

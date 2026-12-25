package azart.engine;

/** A sound by its place under res/sounds, without the end of the name. */
public record SoundEvent(String path) {
    public static SoundEvent createVariableRangeEvent(ResourceLocation r) { return new SoundEvent(r.path().replace('.', '/')); }
}

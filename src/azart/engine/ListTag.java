package azart.engine;

import java.util.ArrayList;

public final class ListTag extends ArrayList<Tag> implements Tag {
    public CompoundTag getCompound(int i) { return i < size() && get(i) instanceof CompoundTag t ? t : new CompoundTag(); }
}

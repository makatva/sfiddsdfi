package hub.quot736.serverrack.item;

import net.minecraft.world.item.Item;

/** A CPU, RAM stick or drive. The meaning of value depends on the kind. */
public final class ServerPartItem extends Item {
    public enum Kind { CPU, RAM, DRIVE }

    private final Kind kind;
    private final int value;

    public ServerPartItem(Properties properties, Kind kind, int value) {
        super(properties);
        this.kind = kind;
        this.value = value;
    }

    public Kind kind() { return this.kind; }

    /** CPU: milliseconds between requests. RAM: characters. Drive: records. */
    public int value() { return this.value; }
}

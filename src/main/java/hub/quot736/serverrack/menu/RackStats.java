package hub.quot736.serverrack.menu;

import hub.quot736.serverrack.item.ServerPartItem;
import net.minecraft.world.Container;

public record RackStats(int cooldown, int textLimit, int records) {
    public static final int MAX_TEXT = 8000;
    public static final int MAX_RECORDS = 100_000;

    public static RackStats of(Container parts) {
        int cooldown = -1;
        int text = 0;
        int records = 0;
        boolean creative = false;
        for (int i = 0; i < parts.getContainerSize(); i++) {
            if (parts.getItem(i).getItem() instanceof ServerPartItem part) {
                creative |= net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(part).getPath()
                        .endsWith("creative");
                switch (part.kind()) {
                    case CPU -> cooldown = cooldown < 0 ? part.value() : Math.min(cooldown, part.value());
                    case RAM -> text = Math.min(MAX_TEXT, text + part.value());
                    case DRIVE -> records = Math.min(MAX_RECORDS, records + part.value());
                }
            }
        }
        // Any creative part removes the storage limit.
        if (creative && records > 0) records = Integer.MAX_VALUE;
        return new RackStats(cooldown, text, records);
    }

    /** How many domains the rack can host: RAM and disk set the base, a fast CPU doubles it. */
    public int sites() {
        if (this.records == Integer.MAX_VALUE) return Integer.MAX_VALUE;
        int base = Math.max(1, Math.min(this.textLimit / 1000, this.records / 64));
        return Math.min(64, this.cooldown <= 500 ? base * 2 : base);
    }

    /** A server needs at least one CPU, one RAM stick and one drive. */
    public boolean ready() {
        return this.cooldown >= 0 && this.textLimit > 0 && this.records > 0;
    }
}

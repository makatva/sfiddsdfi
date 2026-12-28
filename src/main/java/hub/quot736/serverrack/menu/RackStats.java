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
        for (int i = 0; i < parts.getContainerSize(); i++) {
            if (parts.getItem(i).getItem() instanceof ServerPartItem part) {
                switch (part.kind()) {
                    case CPU -> cooldown = cooldown < 0 ? part.value() : Math.min(cooldown, part.value());
                    case RAM -> text = Math.min(MAX_TEXT, text + part.value());
                    case DRIVE -> records = Math.min(MAX_RECORDS, records + part.value());
                }
            }
        }
        return new RackStats(cooldown, text, records);
    }

    /** A server needs at least one CPU, one RAM stick and one drive. */
    public boolean ready() {
        return this.cooldown >= 0 && this.textLimit > 0 && this.records > 0;
    }
}

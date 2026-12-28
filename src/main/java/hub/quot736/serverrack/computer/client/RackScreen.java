package hub.quot736.serverrack.computer.client;

import hub.quot736.serverrack.menu.RackMenu;
import hub.quot736.serverrack.menu.RackStats;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public final class RackScreen extends AbstractContainerScreen<RackMenu> {
    public RackScreen(RackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, 176, 166);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(this.leftPos, this.topPos, this.leftPos + 176, this.topPos + 166, 0xFFC6C6C6);
        for (Slot slot : this.menu.slots) {
            int x = this.leftPos + slot.x;
            int y = this.topPos + slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
            graphics.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        super.extractLabels(graphics, mouseX, mouseY);
        RackStats stats = this.menu.stats();
        graphics.text(this.font, "CPU", 27, 15, 0xFF404040, false);
        graphics.text(this.font, "RAM", 56, 15, 0xFF404040, false);
        graphics.text(this.font, "HDD / SSD", 87, 15, 0xFF404040, false);
        Component line = stats.ready()
                ? Component.translatable("screen.server_rack_bridge.stats",
                        stats.records(), stats.textLimit(), stats.cooldown())
                : Component.translatable("screen.server_rack_bridge.need_parts");
        graphics.text(this.font, line, 8, 48, stats.ready() ? 0xFF1F5F1F : 0xFF8F1F1F, false);
    }
}

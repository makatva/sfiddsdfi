package hub.quot736.serverrack.menu;

import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** Read-only menu without slots; the text is sent once, when it opens. */
public final class TerminalMenu extends AbstractContainerMenu {
    private final @Nullable BlockEntity terminal;
    public final String text;

    public TerminalMenu(int id, @Nullable BlockEntity terminal, String text) {
        super(ModBlocks.TERMINAL_MENU.get(), id);
        this.terminal = terminal;
        this.text = text;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.terminal == null || Container.stillValidBlockEntity(this.terminal, player);
    }
}

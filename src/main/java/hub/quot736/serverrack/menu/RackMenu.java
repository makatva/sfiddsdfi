package hub.quot736.serverrack.menu;

import hub.quot736.serverrack.item.ServerPartItem;
import hub.quot736.serverrack.registry.ModBlocks;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class RackMenu extends AbstractContainerMenu {
    public static final int SIZE = 7;
    private final Container parts;

    public RackMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(SIZE));
    }

    public RackMenu(int id, Inventory inventory, Container parts) {
        super(ModBlocks.RACK_MENU.get(), id);
        this.parts = parts;
        for (int i = 0; i < SIZE; i++) {
            ServerPartItem.Kind kind = kindOf(i);
            this.addSlot(new Slot(parts, i, 26 + i * 20, 24) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof ServerPartItem part && part.kind() == kind;
                }

                @Override
                public int getMaxStackSize() { return 1; }
            });
        }
        this.addStandardInventorySlots(inventory, 8, 84);
    }

    /** Slot 0: CPU, slots 1-2: RAM, slots 3-6: drives. */
    public static ServerPartItem.Kind kindOf(int slot) {
        if (slot == 0) return ServerPartItem.Kind.CPU;
        return slot < 3 ? ServerPartItem.Kind.RAM : ServerPartItem.Kind.DRIVE;
    }

    public RackStats stats() { return RackStats.of(this.parts); }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        boolean moved = index < SIZE
                ? this.moveItemStackTo(stack, SIZE, this.slots.size(), true)
                : this.moveItemStackTo(stack, 0, SIZE, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.parts.stillValid(player);
    }
}

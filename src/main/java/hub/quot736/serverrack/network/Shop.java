package hub.quot736.serverrack.network;

import hub.quot736.serverrack.access.Orgs;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity;
import hub.quot736.serverrack.blockentity.ServerRackBlockEntity.Message;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;

/** Payments in valuables: iron $1, gold $5, diamond $10, netherite $25. */
public final class Shop {
    private static final int[] VALUES = {1, 5, 10, 25};

    private static Item[] coins() {
        return new Item[] {Items.IRON_INGOT, Items.GOLD_INGOT, Items.DIAMOND, Items.NETHERITE_INGOT};
    }

    /** Takes exactly the price from the inventory, preferring large coins. Null if that is impossible. */
    private static int[] take(ServerPlayer player, int price) {
        var inventory = player.getInventory();
        Item[] items = coins();
        int[] have = new int[4];
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            for (int c = 0; c < 4; c++) if (stack.is(items[c])) have[c] += stack.getCount();
        }
        int[] used = null;
        search:
        for (int n = Math.min(have[3], price / 25); n >= 0; n--) {
            for (int d = Math.min(have[2], (price - n * 25) / 10); d >= 0; d--) {
                for (int g = Math.min(have[1], (price - n * 25 - d * 10) / 5); g >= 0; g--) {
                    int iron = price - n * 25 - d * 10 - g * 5;
                    if (iron <= have[0]) {
                        used = new int[] {iron, g, d, n};
                        break search;
                    }
                }
            }
        }
        if (used == null) return null;
        int[] left = used.clone();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            for (int c = 0; c < 4; c++) {
                if (left[c] > 0 && stack.is(items[c])) {
                    int amount = Math.min(left[c], stack.getCount());
                    stack.shrink(amount);
                    left[c] -= amount;
                    break;
                }
            }
        }
        inventory.setChanged();
        return used;
    }

    private static void deliver(ServerPlayer player, List<Integer> counts) {
        Item[] items = coins();
        for (int c = 0; c < 4; c++) {
            for (int left = counts.get(c); left > 0; left -= 64) {
                ItemStack stack = new ItemStack(items[c], Math.min(64, left));
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
        }
    }

    private static void payOwner(MinecraftServer server, String owner) {
        ServerPlayer online = server.getPlayerList().getPlayerByName(owner);
        if (online == null) return;
        List<Integer> coins = Orgs.takePayout(server, owner);
        if (coins != null) deliver(online, coins);
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            payOwner(player.level().getServer(), player.getName().getString());
        }
    }

    /** kind is "buy" or "rent". Returns the text shown on the result page. */
    static String pay(ServerPlayer buyer, ServerRackBlockEntity rack, String kind, int price, String item, String contact) {
        MinecraftServer server = buyer.level().getServer();
        List<String> org = Orgs.get(server, rack.owner());
        if (org.size() < 2) return "У сайта нет компании-владельца";
        int[] paid = take(buyer, price);
        if (paid == null) return "Не хватает точной суммы $" + price + " слитками и алмазами";
        String owner = org.get(1);
        Orgs.addPayout(server, owner, paid);
        String note = buyer.getName().getString() + (kind.equals("rent") ? " арендовал: " : " купил: ")
                + item + " за $" + price + " (" + rack.owner() + "). Связь: " + contact;
        rack.addMessage(new Message(System.currentTimeMillis(), "shop", owner, "mail", note));
        ServerPlayer online = server.getPlayerList().getPlayerByName(owner);
        if (online != null) online.sendSystemMessage(Component.literal(note));
        payOwner(server, owner);
        return "Оплачено: " + item + " за $" + price;
    }
}
